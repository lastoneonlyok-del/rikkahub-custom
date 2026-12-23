package me.rerere.rikkahub.data.ai

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import me.rerere.ai.agent.AgentHooks
import me.rerere.ai.agent.AgentRequest
import me.rerere.ai.agent.RetryPolicy
import me.rerere.ai.agent.StepRequest
import me.rerere.ai.agent.expandNotices
import me.rerere.ai.agent.withRetry
import me.rerere.ai.core.MessageRole
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.core.Tool
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.ui.SceneEventType
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.ui.limitContext
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.prompts.buildEconomyPrompt
import me.rerere.rikkahub.data.ai.prompts.buildFeelingMeterPrompt
import me.rerere.rikkahub.data.ai.prompts.buildMemoryPrompt
import me.rerere.rikkahub.data.ai.prompts.buildMultiCharacterPrompt
import me.rerere.rikkahub.data.ai.prompts.buildNaturalHumanPrompt
import me.rerere.rikkahub.data.ai.prompts.buildRoleplayThinkingPrompt
import me.rerere.rikkahub.data.ai.prompts.buildSingleCharacterTurnPrompt
import me.rerere.rikkahub.data.ai.prompts.buildUserProfilePrompt
import me.rerere.rikkahub.data.model.formatUsd
import me.rerere.rikkahub.data.ai.tools.ChatToolFactory
import me.rerere.rikkahub.data.ai.transformers.Base64ImageToLocalFileTransformer
import me.rerere.rikkahub.data.ai.transformers.DocumentAsPromptTransformer
import me.rerere.rikkahub.data.ai.transformers.InputMessageTransformer
import me.rerere.rikkahub.data.ai.transformers.MultiCharacterTransformer
import me.rerere.rikkahub.data.ai.transformers.OcrTransformer
import me.rerere.rikkahub.data.ai.transformers.OutputMessageTransformer
import me.rerere.rikkahub.data.ai.transformers.PlaceholderTransformer
import me.rerere.rikkahub.data.ai.transformers.PromptInjectionTransformer
import me.rerere.rikkahub.data.ai.transformers.RegexOutputTransformer
import me.rerere.rikkahub.data.ai.transformers.RoleplayThinkingTransformer
import me.rerere.rikkahub.data.ai.transformers.TemplateTransformer
import me.rerere.rikkahub.data.ai.transformers.ThinkTagTransformer
import me.rerere.rikkahub.data.ai.transformers.TimeReminderTransformer
import me.rerere.rikkahub.data.ai.transformers.WorkspaceReminderTransformer
import me.rerere.rikkahub.data.ai.transformers.onGenerationFinish
import me.rerere.rikkahub.data.ai.transformers.transformMultiCharacterTags
import me.rerere.rikkahub.data.ai.transformers.transformRoleplayThinkingTags
import me.rerere.rikkahub.data.ai.transformers.transformThinkTags
import me.rerere.rikkahub.data.ai.transformers.transforms
import me.rerere.rikkahub.data.ai.transformers.visualTransforms
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.MemoryFile
import me.rerere.rikkahub.data.model.ROLEPLAY_MIN_OUTPUT_TOKENS
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.SceneReplyTarget
import me.rerere.rikkahub.data.model.getAssistantOf
import me.rerere.rikkahub.data.model.getChatModelOf
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.data.repository.WorkspaceRepository
import me.rerere.rikkahub.data.repository.memoryId
import kotlin.time.Clock
import kotlin.uuid.Uuid

private const val TAG = "ChatRequestFactory"

/**
 * 一轮对话的请求上下文，按会话固定的配置解析一次。
 *
 * 正常对话和压缩用同一份上下文组装请求，系统提示词、工具定义、参数和 sessionId 都相同，
 * 压缩请求的前缀才能和上一轮对话一致，命中提示词缓存。
 */
class ChatTurnContext(
    val settings: Settings,
    val assistant: Assistant,
    val model: Model,
    val providerSetting: ProviderSetting,
    val conversationId: Uuid,
    val conversationSystemPrompt: String?,
    val workspaceCwd: String?,
    val memories: List<MemoryFile>,
    val tools: List<Tool>,
    val sceneReplyTarget: SceneReplyTarget = SceneReplyTarget.Auto,
    val isSkipTurn: Boolean = false,
    /** When non-null, this turn is a dedicated separate AI call strictly for this side character. */
    val activeSideCharacter: RoleplayCharacter? = null,
    /** When true in multi-char mode, this turn is strictly for the Main Character (no multi-speaker cramming). */
    val isDedicatedCharacterTurn: Boolean = false,
    /** 1-based position in the current sequential multi-character round. */
    val turnPosition: Int = 1,
    /** Total number of characters speaking sequentially in this round. */
    val totalTurnsInSequence: Int = 1,
    /** Names of characters who ALREADY spoke earlier in this exact sequential round. */
    val previousSpeakersThisRound: List<String> = emptyList(),
)

/** 把会话变成发给模型的请求：系统提示词、上下文裁剪、输入输出转换都在这里 */
class ChatRequestFactory(
    private val context: Context,
    private val providerManager: ProviderManager,
    private val usageRecorder: UsageRecorder,
    private val chatToolFactory: ChatToolFactory,
    private val memoryRepository: MemoryRepository,
    templateTransformer: TemplateTransformer,
    workspaceRepository: WorkspaceRepository,
) {
    private val inputTransformers: List<InputMessageTransformer> = listOf(
        TimeReminderTransformer,
        PromptInjectionTransformer,
        PlaceholderTransformer,
        DocumentAsPromptTransformer,
        OcrTransformer,
        templateTransformer,
        WorkspaceReminderTransformer(workspaceRepository),
    )

    private val outputTransformers: List<OutputMessageTransformer> = listOf(
        RoleplayThinkingTransformer,
        MultiCharacterTransformer,
        ThinkTagTransformer,
        Base64ImageToLocalFileTransformer,
        RegexOutputTransformer,
    )

    /** 解析本轮的助手、模型、记忆和工具；MCP 服务名不合法时抛出 InvalidMcpServerNamesException */
    suspend fun createContext(
        settings: Settings,
        conversation: Conversation,
        sceneReplyTarget: SceneReplyTarget = SceneReplyTarget.Auto,
        isSkipTurn: Boolean = false,
        activeSideCharacter: RoleplayCharacter? = null,
        isDedicatedCharacterTurn: Boolean = false,
        turnPosition: Int = 1,
        totalTurnsInSequence: Int = 1,
        previousSpeakersThisRound: List<String> = emptyList(),
    ): ChatTurnContext {
        // 模型、思考级别、搜索、工具等以会话上固定的配置为准
        val assistant = settings.getAssistantOf(conversation)
        val mainModel = settings.getChatModelOf(conversation)
            ?: throw IllegalStateException("No chat model selected")
        // Use the side character's own assigned AI model if set, otherwise fall back to Main Character's model
        val resolvedModel = activeSideCharacter?.modelId?.let { settings.findModelById(it) } ?: mainModel
        val provider = resolvedModel.findProvider(settings.providers)
            ?: mainModel.findProvider(settings.providers)
            ?: error("Provider not found")
        val resolvedMemories = when {
            activeSideCharacter != null -> {
                if (activeSideCharacter.enableMemory) {
                    memoryRepository.getFiles(activeSideCharacter.memoryKey)
                } else {
                    emptyList()
                }
            }
            assistant.enableMemory -> memoryRepository.getFiles(assistant.memoryId)
            else -> emptyList()
        }
        val resolvedTools = if (activeSideCharacter != null) {
            emptyList()
        } else {
            chatToolFactory.createTools(
                settings = settings,
                assistant = assistant,
                model = resolvedModel,
                conversationId = conversation.id,
                workspaceCwd = conversation.workspaceCwd,
            )
        }
        return ChatTurnContext(
            settings = settings,
            assistant = assistant,
            model = resolvedModel,
            providerSetting = provider,
            conversationId = conversation.id,
            conversationSystemPrompt = conversation.customSystemPrompt,
            workspaceCwd = conversation.workspaceCwd,
            memories = resolvedMemories,
            tools = resolvedTools,
            sceneReplyTarget = sceneReplyTarget,
            isSkipTurn = isSkipTurn,
            activeSideCharacter = activeSideCharacter,
            isDedicatedCharacterTurn = isDedicatedCharacterTurn || activeSideCharacter != null,
            turnPosition = turnPosition,
            totalTurnsInSequence = totalTurnsInSequence,
            previousSpeakersThisRound = previousSpeakersThisRound,
        )
    }

    /**
     * 本轮交给 runAgent 的请求和钩子。[messages] 的最后一条是助手消息时从它继续，否则新建一条助手消息。
     * [processingStatus] 用来显示 OCR 这类输入转换的进度；[takePendingParts] 取出要在请求模型前写进助手消息的通知。
     * [pauseAfterTools] 在一批工具执行完之后调用，返回 true 时这次运行以 Paused 结束。
     */
    fun createAgent(
        turn: ChatTurnContext,
        messages: List<UIMessage>,
        processingStatus: MutableStateFlow<String?>,
        takePendingParts: suspend () -> List<UIMessagePart> = { emptyList() },
        pauseAfterTools: (UIMessage) -> Boolean = { false },
    ): Pair<AgentRequest, AgentHooks> {
        val request = AgentRequest(
            provider = usageRecorder.wrap(
                providerManager.getProviderByType(turn.providerSetting),
                UsageTag(UsageSource.CHAT, turn.assistant.id, turn.conversationId),
            ),
            providerSetting = turn.providerSetting,
            messages = messages,
            tools = turn.tools,
            stream = turn.assistant.streamOutput,
            retry = turn.settings.retryPolicy(),
            forceNewMessage = turn.isSkipTurn || turn.isDedicatedCharacterTurn || turn.sceneReplyTarget != SceneReplyTarget.Auto,
        )
        val hooks = object : AgentHooks {
            override suspend fun prepareStep(messages: List<UIMessage>): StepRequest {
                Log.i(TAG, "prepareStep: ${turn.model.id}")
                return buildStep(turn, messages, processingStatus)
            }

            override suspend fun previewStep(message: UIMessage, newPartsFrom: Int) =
                message.transformNewParts(newPartsFrom) {
                    it.visualTransforms(outputTransformers, context, turn.model, turn.assistant, turn.settings)
                }

            override suspend fun finishStep(message: UIMessage, newPartsFrom: Int) =
                message.transformNewParts(newPartsFrom) {
                    it.transforms(outputTransformers, context, turn.model, turn.assistant, turn.settings)
                        .visualTransforms(outputTransformers, context, turn.model, turn.assistant, turn.settings)
                        .onGenerationFinish(outputTransformers, context, turn.model, turn.assistant, turn.settings)
                }

            override suspend fun pendingParts() = takePendingParts()

            override suspend fun shouldPause(message: UIMessage) = pauseAfterTools(message)
        }
        return request to hooks
    }

    /**
     * 生成压缩摘要。
     *
     * 请求按正常对话组装（系统提示词、工具定义、参数和 sessionId 都相同），只在末尾追加压缩指令，
     * 前缀与上一轮对话一致，可以命中提示词缓存，模型也能看到工具调用和结果。
     * 工具定义必须保留：它属于请求前缀，去掉或改动 tool_choice 都会让缓存失效。
     */
    suspend fun generateCompressionSummary(
        turn: ChatTurnContext,
        messages: List<UIMessage>,
        compressPrompt: String,
    ): String {
        // 组装请求要把全部历史过一遍输入转换器，长对话要算好几秒：不能放在调用方的主线程上，
        // 这段纯计算里也检查不到取消。放进独立的协程，调用方取消时 await 立刻返回、不用等它算完；
        // 没算完的那份同时被取消，在下一个挂起点停下，最迟在发出请求之前
        val work = CoroutineScope(Dispatchers.IO).async { requestCompressionSummary(turn, messages, compressPrompt) }
        return try {
            work.await()
        } finally {
            work.cancel()
        }
    }

    private suspend fun requestCompressionSummary(
        turn: ChatTurnContext,
        messages: List<UIMessage>,
        compressPrompt: String,
    ): String {
        val (requestMessages, params) = buildStep(turn, messages)
        // 压缩指令不经过输入转换器，模板转换器会把其中的花括号当成模板语法
        val result = withRetry(
            policy = turn.settings.retryPolicy(),
            onRetry = { Log.w(TAG, "Compression request failed, retrying in ${it.delay}", it.cause) },
        ) {
            usageRecorder.wrap(
                providerManager.getProviderByType(turn.providerSetting),
                UsageTag(UsageSource.COMPRESSION, turn.assistant.id, turn.conversationId),
            ).generateText(
                providerSetting = turn.providerSetting,
                messages = requestMessages + UIMessage.user(compressPrompt),
                // 助手的输出上限是给聊天回复定的，结构化摘要写不完会被截断；max_tokens 不属于请求前缀，改了不影响缓存
                params = params.copy(maxTokens = null),
            )
        }
        val summary = result.message.compressionSummaryOrNull()
            ?: error(context.getString(R.string.chat_page_compress_tool_call_response))
        return summary.ifBlank { error("Failed to generate compressed summary") }
    }

    /** 一步请求实际发出的消息和参数；正常对话和压缩共用，二者的请求前缀必须一致才能命中提示词缓存 */
    private suspend fun buildStep(
        turn: ChatTurnContext,
        messages: List<UIMessage>,
        processingStatus: MutableStateFlow<String?> = MutableStateFlow(null),
    ): StepRequest {
        val assistant = turn.assistant
        val sideChar = turn.activeSideCharacter
        val isDedicated = turn.isDedicatedCharacterTurn
        val limitedHistory = messages.limitContext(assistant.contextMessageLimit).withContinuationHint()
        val isMultiChar = assistant.enableMultiCharacter
        val economyEnabled = turn.settings.userProfile.enableMoneySystem && assistant.enableMoneySystem
        val needsTimeline = isMultiChar ||
            economyEnabled ||
            assistant.enableFeelingMeter ||
            assistant.enableNaturalHumanMode ||
            assistant.sceneLocations.isNotEmpty() ||
            assistant.startingLocation.isNotBlank() ||
            assistant.defaultEnvironmentNote.isNotBlank()
        val timeline = if (needsTimeline) {
            computeSceneTimeline(
                messages = limitedHistory,
                characters = assistant.characters,
                startingLocation = assistant.startingLocation,
                defaultEnvironmentNote = assistant.defaultEnvironmentNote,
                knownLocations = assistant.sceneLocations,
                mainCharacterName = assistant.name,
                userStartingMoney = turn.settings.userProfile.moneyBalance,
                userInfiniteMoney = turn.settings.userProfile.infiniteMoney,
                userDisplayName = turn.settings.userProfile.preferredCallName,
                mainStartingMoney = assistant.mainCharacterMoney,
                mainCharacterGreed = assistant.mainCharacterGreed,
            )
        } else {
            null
        }
        val latestUserMessage = limitedHistory.lastOrNull { it.role == MessageRole.USER }
        val justSpokenByUserAsName = if (isMultiChar && latestUserMessage != null && !turn.isSkipTurn) {
            latestUserMessage.speakerName?.takeIf { it.isNotBlank() }
        } else {
            null
        }
        val justSpokenByUserAsIsMain = isMultiChar && latestUserMessage?.speakerIsMainCharacter == true && !turn.isSkipTurn

        // Effective inner-thoughts flag per speaking character
        val enableThinkingForTurn = if (sideChar != null) {
            assistant.enableRoleplayThinking && sideChar.enableInnerThoughts
        } else {
            assistant.enableRoleplayThinking
        }
        val effectiveFilterTarget = if (sideChar != null) {
            SceneReplyTarget.SpecificCharacter(sideChar.id)
        } else {
            turn.sceneReplyTarget
        }

        val requestMessages = buildList {
            val system = buildString {
                if (sideChar == null) {
                    val effectiveSystemPrompt =
                        if (assistant.allowConversationSystemPrompt && !turn.conversationSystemPrompt.isNullOrBlank()) {
                            turn.conversationSystemPrompt
                        } else {
                            assistant.systemPrompt
                        }
                    if (effectiveSystemPrompt.isNotBlank()) {
                        append(effectiveSystemPrompt)
                    }
                }

                // User Profile ("My Data") — shared naturally with Main, ALL side characters, and regular assistants!
                val userProfileBlock = buildUserProfilePrompt(
                    profile = turn.settings.userProfile,
                    isSideCharacter = sideChar != null,
                    characterName = sideChar?.name ?: assistant.name,
                )
                if (userProfileBlock.isNotBlank()) {
                    if (isNotEmpty()) appendLine()
                    append(userProfileBlock)
                }

                // Private isolated memory (Main Character OR this side character's own memory!)
                if (turn.memories.isNotEmpty() && (sideChar?.enableMemory == true || (sideChar == null && assistant.enableMemory))) {
                    if (isNotEmpty()) appendLine()
                    append(buildMemoryPrompt(turn.memories))
                }

                // Sequential single-character AI turn prompt (clean, zero multi-speaker cramming!)
                if (isMultiChar && timeline != null && isDedicated) {
                    if (isNotEmpty()) appendLine()
                    val enabledOthers = assistant.characters.filter {
                        it.enabled && timeline.isPresent(it) && (sideChar == null || it.id != sideChar.id)
                    }
                    val awayChars = assistant.characters.filter { it.enabled && !timeline.isPresent(it) }
                    append(
                        buildSingleCharacterTurnPrompt(
                            speakerName = sideChar?.name ?: assistant.name,
                            isMainCharacter = sideChar == null,
                            mainCharacterName = assistant.name,
                            character = sideChar,
                            otherPresentNames = enabledOthers.map { it.name },
                            awayCharacters = awayChars,
                            timeline = timeline,
                            totalHistoryMessages = limitedHistory.size,
                            autoGenerateCharacters = assistant.autoGenerateCharacters,
                            enableInnerThoughts = enableThinkingForTurn,
                            justSpokenByUserAsName = justSpokenByUserAsName,
                            isSkipTurn = turn.isSkipTurn,
                            turnPosition = turn.turnPosition,
                            totalTurnsInSequence = turn.totalTurnsInSequence,
                            previousSpeakersThisRound = turn.previousSpeakersThisRound,
                        )
                    )
                } else if (isMultiChar && timeline != null) {
                    if (isNotEmpty()) appendLine()
                    append(
                        buildMultiCharacterPrompt(
                            mainCharacterName = assistant.name,
                            characters = assistant.characters,
                            timeline = timeline,
                            totalHistoryMessages = limitedHistory.size,
                            autoGenerateCharacters = assistant.autoGenerateCharacters,
                            justSpokenByUserAsName = justSpokenByUserAsName,
                            justSpokenByUserAsIsMain = justSpokenByUserAsIsMain,
                            replyTarget = turn.sceneReplyTarget,
                            isSkipTurn = turn.isSkipTurn,
                            enableRoleplayThinking = enableThinkingForTurn,
                        )
                    )
                }

                // Live Environment, Surroundings & Real Room Positions (injected for Main AND every side character!)
                if (timeline != null) {
                    val envSection = me.rerere.rikkahub.data.ai.prompts.buildEnvironmentAwarenessSection(
                        timeline = timeline,
                        mainCharacterName = assistant.name,
                        characters = assistant.characters,
                        knownLocations = assistant.sceneLocations,
                        speakerName = sideChar?.name ?: assistant.name,
                    )
                    if (envSection.isNotBlank()) {
                        if (isNotEmpty()) appendLine()
                        append(envSection)
                    }
                }

                // Money, Wallet Balances & Realistic Greed System (injected for Main AND every side character!)
                if (timeline != null && economyEnabled) {
                    val econBlock = buildEconomyPrompt(
                        assistant = assistant,
                        userProfile = turn.settings.userProfile,
                        timeline = timeline,
                        speakerSideCharacter = sideChar,
                    )
                    if (econBlock.isNotBlank()) {
                        if (isNotEmpty()) appendLine()
                        append(econBlock)
                    }
                }

                // Natural Human Feeling & Acts — deep human realism & full in-character immersion!
                if (assistant.enableNaturalHumanMode) {
                    val humanBlock = buildNaturalHumanPrompt(
                        assistant = assistant,
                        characterName = sideChar?.name ?: assistant.name,
                        isMainCharacter = sideChar == null,
                    )
                    if (humanBlock.isNotBlank()) {
                        if (isNotEmpty()) appendLine()
                        append(humanBlock)
                    }
                }

                // Live Real-Time Feeling & Body-State Meter (injected for Main AND every side character!)
                if (assistant.enableFeelingMeter && timeline != null) {
                    val speakerNameForMeter = sideChar?.name ?: assistant.name
                    val currentFeelings = if (sideChar != null) {
                        timeline.feelingsOf(sideChar)
                    } else {
                        timeline.feelingsOfMain(assistant.name, assistant.mainCharacterGreed)
                    }
                    val meterBlock = buildFeelingMeterPrompt(
                        characterName = speakerNameForMeter,
                        currentFeelings = currentFeelings,
                    )
                    if (meterBlock.isNotBlank()) {
                        if (isNotEmpty()) appendLine()
                        append(meterBlock)
                    }
                }

                // Dynamic Roleplay Inner Thinking prompt for THIS exact speaking character
                if (enableThinkingForTurn) {
                    if (isNotEmpty()) appendLine()
                    val thinkingSpeakerName = sideChar?.name ?: assistant.name
                    append(
                        buildRoleplayThinkingPrompt(
                            customDetail = assistant.roleplayThinkingPrompt,
                            characterName = thinkingSpeakerName,
                        )
                    )
                }

                // 工具prompt (Main Character only)
                turn.tools.forEach { tool ->
                    appendLine()
                    append(tool.systemPrompt(turn.model, messages))
                }

                if (enableThinkingForTurn || assistant.enableFeelingMeter) {
                    appendLine()
                    val speakerLabel = sideChar?.name ?: assistant.name.ifBlank { "Character" }
                    append("[REQUIRED OUTPUT CHECKLIST: Write $speakerLabel's FULL, rich, complete in-character reply first (do NOT stop early or cut short).")
                    if (enableThinkingForTurn) {
                        append(" Then finish with <rp_thinking speaker=\"$speakerLabel\">...</rp_thinking> containing dynamic mood snapshot + detailed inner thoughts.")
                    }
                    if (assistant.enableFeelingMeter) {
                        append(" End with ONE compact hidden <feelings speaker=\"$speakerLabel\" ... /> tag updating changed feelings (0-100).")
                    }
                    append("]")
                }
            }
            if (system.isNotBlank()) {
                add(UIMessage.system(prompt = system).copy(isSynthetic = true))
            }
            val hasSceneEvents = limitedHistory.any { msg -> msg.parts.any { it is UIMessagePart.SceneEvent } }
            val preparedHistory = if (timeline != null && (isMultiChar || hasSceneEvents)) {
                prepareMultiCharacterHistory(
                    history = limitedHistory,
                    timeline = timeline,
                    assistant = assistant,
                    replyTarget = effectiveFilterTarget,
                    userDisplayName = turn.settings.userProfile.takeIf { it.enabled }?.preferredCallName.orEmpty(),
                ).normalizeForStrictProviders(
                    ensureTrailingUserTurn = turn.isSkipTurn || turn.isDedicatedCharacterTurn,
                    trailingUserCue = buildString {
                        val speakerLabel = sideChar?.name ?: assistant.name.ifBlank { "Character" }
                        append("[Respond NOW as $speakerLabel with a FULL, rich, brand-new, detailed reply")
                        if (turn.previousSpeakersThisRound.isNotEmpty()) {
                            append(" reacting to the user AND everything just spoken by ${turn.previousSpeakersThisRound.joinToString(", ")}")
                        }
                        append(". Do NOT repeat any earlier message or earlier inner thoughts.")
                        if (enableThinkingForTurn) {
                            append(" ALWAYS finish with a detailed <rp_thinking speaker=\"$speakerLabel\">...</rp_thinking> block at the very end.")
                        }
                        append("]")
                    },
                )
            } else {
                limitedHistory
            }
            addAll(preparedHistory)
        }.transforms(
            transformers = inputTransformers,
            context = context,
            model = turn.model,
            assistant = assistant,
            settings = turn.settings,
            processingStatus = processingStatus,
            workspaceCwd = turn.workspaceCwd,
        ).expandNotices()

        // Lift low maxTokens caps when Roleplay Thinking / multi-character is active so replies never cut in half!
        val configuredMaxTokens = sideChar?.maxTokens ?: assistant.maxTokens
        val effectiveMaxTokens = when {
            configuredMaxTokens == null -> null
            enableThinkingForTurn || isMultiChar -> maxOf(configuredMaxTokens, ROLEPLAY_MIN_OUTPUT_TOKENS)
            else -> configuredMaxTokens
        }

        val params = TextGenerationParams(
            model = turn.model,
            temperature = assistant.temperature,
            topP = assistant.topP,
            maxTokens = effectiveMaxTokens,
            tools = turn.tools,
            reasoningLevel = assistant.reasoningLevel,
            customHeaders = buildList {
                addAll(assistant.customHeaders)
                addAll(turn.model.customHeaders)
            },
            customBody = buildList {
                addAll(assistant.customBodies)
                addAll(turn.model.customBodies)
            },
            sessionId = if (sideChar != null) "${turn.conversationId}:${sideChar.id}" else turn.conversationId.toString(),
        )
        return StepRequest(requestMessages, params)
    }

    /**
     * Generates and updates a side character's private persistent memory inside [MemoryRepository]
     * using **that character's own assigned AI model** (or Main Character's model if Default).
     * Reads ONLY messages the character actually witnessed.
     */
    suspend fun updateCharacterMemory(
        settings: Settings,
        conversation: Conversation,
        character: RoleplayCharacter,
    ): Result<String> = runCatching {
        val assistant = settings.getAssistantOf(conversation)
        val mainModel = settings.getChatModelOf(conversation) ?: error("No chat model selected")
        val model = character.modelId?.let { settings.findModelById(it) } ?: mainModel
        val providerSetting = model.findProvider(settings.providers)
            ?: mainModel.findProvider(settings.providers)
            ?: error("Provider not found")

        val messages = conversation.currentMessages
        val userLabel = settings.userProfile.takeIf { it.enabled }?.preferredCallName?.ifBlank { "User" } ?: "User"
        val timeline = computeSceneTimeline(
            messages = messages,
            characters = assistant.characters,
            startingLocation = assistant.startingLocation,
            defaultEnvironmentNote = assistant.defaultEnvironmentNote,
            knownLocations = assistant.sceneLocations,
            mainCharacterName = assistant.name,
            userStartingMoney = settings.userProfile.moneyBalance,
            userInfiniteMoney = settings.userProfile.infiniteMoney,
            userDisplayName = settings.userProfile.preferredCallName,
            mainStartingMoney = assistant.mainCharacterMoney,
        )
        val witnessed = messages.filterIndexed { index, _ -> timeline.heardMessage(character, index) }
        if (witnessed.isEmpty()) {
            return@runCatching memoryRepository.getFile(character.memoryKey, "/memory.md")?.body.orEmpty()
        }
        val existingMemory = memoryRepository.getFile(character.memoryKey, "/memory.md")?.body.orEmpty()
        val transcript = witnessed.takeLast(24).joinToString("\n") { msg ->
            val eventsText = msg.parts.filterIsInstance<UIMessagePart.SceneEvent>()
                .filter { it.eventType != SceneEventType.FEELINGS }
                .joinToString(" | ") { ev ->
                when (ev.eventType) {
                    SceneEventType.MONEY ->
                        "[Money] ${ev.moneyFromName} gave ${formatUsd(ev.moneyAmount)} to ${ev.moneyToName}${if (ev.moneyNote.isNotBlank()) " (${ev.moneyNote})" else ""}"
                    SceneEventType.LOCATION ->
                        "[Location] ${if (ev.characterName.isNotBlank()) "${ev.characterName} moved to " else "Moved to "}${ev.locationName}"
                    SceneEventType.DOOR ->
                        "[Door] ${ev.locationName.ifBlank { "Room" }} (${ev.doorAction.ifBlank { ev.doorState }}): ${ev.description}"
                    SceneEventType.JOIN -> "[Entered] ${ev.characterName}: ${ev.description}"
                    SceneEventType.LEAVE -> "[Left] ${ev.characterName}: ${ev.description}"
                    SceneEventType.NARRATION -> "[Scene] ${ev.description}"
                    SceneEventType.FEELINGS -> ""
                }
            }
            val body = msg.toText().take(400).trim()
            val combined = listOf(eventsText, body).filter { it.isNotBlank() }.joinToString(" — ")
            val who = when {
                !msg.speakerName.isNullOrBlank() -> msg.speakerName
                msg.role == MessageRole.USER -> userLabel
                else -> assistant.name.ifBlank { "Main Character" }
            }
            "$who: $combined"
        }

        val prompt = buildString {
            appendLine("You maintain the private, in-character long-term memory for **${character.name}** (${character.age}, ${character.relationship}).")
            appendLine("Update their memory notes based ONLY on what they personally witnessed below.")
            appendLine("Keep concise, factual bullet points covering: key facts learned, feelings/impressions about $userLabel & other characters, money received/owed/spent, rooms/locations visited, promises, secrets, conflicts, and ongoing events.")
            appendLine("Do NOT invent things outside the witnessed transcript. Return ONLY the updated Markdown bullet list.")
            if (existingMemory.isNotBlank()) {
                appendLine()
                appendLine("Existing memory notes:")
                appendLine(existingMemory)
            }
            appendLine()
            appendLine("Witnessed conversation:")
            appendLine(transcript)
        }

        val response = usageRecorder.wrap(
            providerManager.getProviderByType(providerSetting),
            UsageTag(UsageSource.MEMORY, assistant.id, conversation.id),
        ).generateText(
            providerSetting = providerSetting,
            messages = listOf(UIMessage.user(prompt)),
            params = backgroundTextGenerationParams(model, conversation.id),
        )
        val updated = response.message.toText().trim()
        if (updated.isNotBlank()) {
            memoryRepository.writeFile(
                assistantId = character.memoryKey,
                path = "/memory.md",
                content = "---\ntitle: ${character.name}'s Memory\ndescription: Private witnessed memories for ${character.name}\n---\n$updated",
                ifVersion = null,
            )
        }
        updated
    }
}

private const val CONTINUATION_HINT =
    "The conversation history before this point was replaced by the summary above. " +
        "If a task was in progress, continue it from where it left off: do not reply to the summary itself, " +
        "and do not ask the user to repeat anything."

/**
 * 检查点后面不是用户消息时（一轮中途压缩，后面直接是助手的回复或什么都没有），告诉模型接着干活，
 * 否则它会把摘要当成用户发来的内容去回应。
 *
 * 按"后面不是用户消息"而不是"在末尾"判断：这一轮之后的请求里检查点仍然带着这段话，前缀不变，不影响提示词缓存。
 */
internal fun List<UIMessage>.withContinuationHint(): List<UIMessage> {
    val index = indexOfLast { it.isContextCheckpoint }
    if (index < 0 || getOrNull(index + 1)?.role == MessageRole.USER) return this
    val checkpoint = this[index]
    return toMutableList().also {
        it[index] = checkpoint.copy(parts = checkpoint.parts + UIMessagePart.Text(CONTINUATION_HINT))
    }
}

/**
 * 取出压缩请求回复里的摘要正文。
 *
 * 指令要求不调用工具，模型仍可能发起调用。这时附带的文本只是"我先看看文件"之类的说明，
 * 当成摘要保存会让之后的请求丢掉全部历史，所以返回 null 交给调用方报错。
 * 压缩请求不经过输出转换器，正文开头的 <think> 思考内容也要在这里剥掉，否则会存进摘要。
 */
internal fun UIMessage.compressionSummaryOrNull(): String? {
    if (getTools().isNotEmpty()) return null
    return listOf(this)
        .transformRoleplayThinkingTags(now = Clock.System.now(), generationFinished = true)
        .transformMultiCharacterTags(mainCharacterName = "", knownCharacters = emptyList(), generationFinished = true)
        .transformThinkTags(now = Clock.System.now(), generationFinished = true)
        .single()
        .toText()
        .trim()
}

/**
 * 输出转换只处理这一步新生成的 part：之前步骤的内容已经处理过，再处理一遍会让正则这类改写叠加，
 * 也能让每一步开头的 <think> 都被识别出来。
 */
internal suspend fun UIMessage.transformNewParts(
    newPartsFrom: Int,
    transform: suspend (List<UIMessage>) -> List<UIMessage>,
): UIMessage {
    val transformed = transform(listOf(copy(parts = parts.drop(newPartsFrom)))).single()
    return transformed.copy(parts = parts.take(newPartsFrom) + transformed.parts)
}

/** 标题、建议、记忆整理这类后台请求的参数：只带模型自己的自定义请求头和请求体 */
internal fun backgroundTextGenerationParams(
    model: Model,
    sessionId: Uuid,
    reasoningLevel: ReasoningLevel = ReasoningLevel.AUTO,
): TextGenerationParams = TextGenerationParams(
    model = model,
    reasoningLevel = reasoningLevel,
    customHeaders = model.customHeaders,
    customBody = model.customBodies,
    sessionId = sessionId.toString(),
)

internal fun Settings.retryPolicy() =
    if (networkSetting.enableAutoRetry) RetryPolicy.NETWORK else RetryPolicy.NONE

/**
 * Formats conversation history for multi-character roleplay with strict knowledge isolation.
 * - Converts `SceneEvent` and `CharacterMessage` parts into explicit tagged text so API providers
 *   understand who entered, left, and spoke.
 * - When the user played as a character (e.g., Father), labels the message as that character's own
 *   turn (`[Father (Age 48)]: ...`) rather than an anonymous user turn.
 * - When [replyTarget] is a specific side character, **physically removes** history lines that
 *   character did NOT witness so it is impossible to leak unknown secrets.
 */
internal fun prepareMultiCharacterHistory(
    history: List<UIMessage>,
    timeline: SceneTimelineState,
    assistant: Assistant,
    replyTarget: SceneReplyTarget = SceneReplyTarget.Auto,
    userDisplayName: String = "",
): List<UIMessage> {
    val mainName = assistant.name.trim().ifBlank { "Main Character" }
    val resolvedUserLabel = userDisplayName.trim().ifBlank { "User" }
    val targetChar = (replyTarget as? SceneReplyTarget.SpecificCharacter)?.let { target ->
        assistant.characters.firstOrNull { it.id == target.characterId }
    }
    val byId = assistant.characters.associateBy { it.id }

    return history.mapIndexedNotNull { index, msg ->
        // Strict physical history filtering when replying specifically as one side character
        if (targetChar != null && !timeline.heardMessage(targetChar, index)) {
            return@mapIndexedNotNull null
        }

        val presentNames = buildList {
            add(mainName)
            timeline.presentIdsAtMessage.getOrNull(index).orEmpty().forEach { id ->
                byId[id]?.name?.takeIf { it.isNotBlank() }?.let(::add)
            }
            timeline.presentNamesAtMessage.getOrNull(index).orEmpty().forEach { lower ->
                if (none { it.equals(lower, ignoreCase = true) }) {
                    val matched = assistant.characters.firstOrNull { it.name.trim().equals(lower, ignoreCase = true) }
                    add(matched?.name ?: lower.replaceFirstChar { it.uppercase() })
                }
            }
        }.distinct()
        val heardTag = if (targetChar == null && presentNames.size > 1) {
            "[Msg #${index + 1} | Heard by: ${presentNames.joinToString(", ")}]"
        } else {
            "[Msg #${index + 1}]"
        }

        val hasStructuredMcParts = msg.parts.any {
            it is UIMessagePart.CharacterMessage ||
                (it is UIMessagePart.SceneEvent && it.eventType != SceneEventType.FEELINGS)
        }
        val isPureFeelingsTelemetry = msg.parts.isNotEmpty() &&
            msg.parts.all { it is UIMessagePart.SceneEvent && it.eventType == SceneEventType.FEELINGS }
        if (isPureFeelingsTelemetry) {
            return@mapIndexedNotNull null
        }
        val hasImpersonatedSpeaker = !msg.speakerName.isNullOrBlank()

        if (!hasStructuredMcParts && !hasImpersonatedSpeaker && targetChar != null) {
            return@mapIndexedNotNull msg
        }

        val formattedText = buildString {
            if (hasImpersonatedSpeaker) {
                val agePart = if (msg.speakerAge.isNotBlank()) " (Age ${msg.speakerAge})" else ""
                val roleLabel = if (msg.speakerIsMainCharacter) "main" else "side"
                val content = msg.toText()
                append("$heardTag [${msg.speakerName}$agePart | $roleLabel]: $content")
            } else if (hasStructuredMcParts) {
                append(heardTag)
                msg.parts.forEach { part ->
                    when (part) {
                        is UIMessagePart.SceneEvent -> {
                            if (part.eventType == SceneEventType.FEELINGS) {
                                // Silent telemetry only — live readings are injected cleanly in the system prompt
                            } else {
                                appendLine()
                                val label = when (part.eventType) {
                                    SceneEventType.JOIN -> "${part.characterName} entered the scene"
                                    SceneEventType.LEAVE -> "${part.characterName} left the scene"
                                    SceneEventType.NARRATION -> "Scene"
                                    SceneEventType.LOCATION -> buildString {
                                        if (part.characterName.isNotBlank()) append("${part.characterName} moved to ")
                                        else append("Scene moved to ")
                                        append(part.locationName.ifBlank { "new location" })
                                        val extras = listOf(part.timeOfDay, part.lighting, part.weather, part.doorState.takeIf { it.isNotBlank() }?.let { "Door: $it" }.orEmpty())
                                            .filter { it.isNotBlank() }
                                        if (extras.isNotEmpty()) append(" (${extras.joinToString(", ")})")
                                    }
                                    SceneEventType.MONEY -> buildString {
                                        append("Money Transfer: ")
                                        append(part.moneyFromName.ifBlank { "Someone" })
                                        append(" gave ")
                                        append(formatUsd(part.moneyAmount))
                                        append(" to ")
                                        append(part.moneyToName.ifBlank { "someone" })
                                        if (part.moneyNote.isNotBlank()) append(" (${part.moneyNote})")
                                    }
                                    SceneEventType.DOOR -> buildString {
                                        val room = part.locationName.ifBlank { "Room" }
                                        val act = when {
                                            part.doorLocked == true || part.doorAction == "lock" -> "Door LOCKED"
                                            part.doorLocked == false || part.doorAction == "unlock" -> "Door UNLOCKED"
                                            part.doorAction == "knock" -> "Knocked on Door"
                                            part.doorAction == "open" -> "Door Opened"
                                            part.doorAction == "close" -> "Door Closed"
                                            else -> "Door (${part.doorState.ifBlank { part.doorAction }})"
                                        }
                                        append("$act — $room")
                                        if (part.characterName.isNotBlank()) append(" by ${part.characterName}")
                                    }
                                    SceneEventType.FEELINGS -> ""
                                }
                                val agePart = if (part.characterAge.isNotBlank()) " (Age ${part.characterAge})" else ""
                                append("[Scene Event — $label$agePart]: ${part.description}")
                            }
                        }

                        is UIMessagePart.CharacterMessage -> {
                            appendLine()
                            val roleLabel = if (part.isMainCharacter) "main" else "side"
                            val agePart = if (part.speakerAge.isNotBlank()) " (Age ${part.speakerAge})" else ""
                            append("[${part.speakerName}$agePart | $roleLabel]: ${part.text}")
                        }

                        is UIMessagePart.Text -> if (part.text.isNotBlank()) {
                            appendLine()
                            append(part.text)
                        }

                        else -> Unit
                    }
                }
            } else {
                val speakerLabel = if (msg.role == MessageRole.USER) resolvedUserLabel else mainName
                append("$heardTag [$speakerLabel]: ${msg.toText()}")
            }
        }

        val preservedMedia = msg.parts.filter {
            it is UIMessagePart.Image || it is UIMessagePart.Audio || it is UIMessagePart.Video ||
                it is UIMessagePart.Document || it is UIMessagePart.Reasoning
        }
        msg.copy(
            parts = preservedMedia + UIMessagePart.Text(formattedText),
            isSynthetic = true,
        )
    }
}

/**
 * Normalizes a multi-character history list so **every** LLM provider (OpenAI, Claude, Gemini,
 * DeepSeek, OpenRouter, Grok, local proxies) accepts it with ZERO HTTP 400 role-order errors:
 * 1. Guarantees the list never starts with an `ASSISTANT` message (prepends a scene-start user message).
 * 2. Merges consecutive same-role messages cleanly into alternating `USER` / `ASSISTANT` turns.
 * 3. Appends [trailingUserCue] when the last turn is `ASSISTANT` (or when [ensureTrailingUserTurn] is set).
 */
internal fun List<UIMessage>.normalizeForStrictProviders(
    ensureTrailingUserTurn: Boolean = false,
    trailingUserCue: String = "[Continue the scene in character.]",
): List<UIMessage> {
    if (isEmpty()) {
        return if (ensureTrailingUserTurn) {
            listOf(UIMessage.user(trailingUserCue).copy(isSynthetic = true))
        } else {
            emptyList()
        }
    }

    val merged = mutableListOf<UIMessage>()
    for (msg in this) {
        val last = merged.lastOrNull()
        if (last != null && last.role == msg.role && (msg.role == MessageRole.USER || msg.role == MessageRole.ASSISTANT)) {
            val combinedText = listOf(last.toText(), msg.toText())
                .filter { it.isNotBlank() }
                .joinToString("\n\n")
            val combinedMedia = (last.parts + msg.parts).filter {
                it !is UIMessagePart.Text &&
                    it !is UIMessagePart.CharacterMessage &&
                    it !is UIMessagePart.SceneEvent &&
                    it !is UIMessagePart.RoleplayThinking
            }
            merged[merged.lastIndex] = last.copy(
                parts = combinedMedia + UIMessagePart.Text(combinedText),
                isSynthetic = true,
            )
        } else {
            merged.add(msg)
        }
    }

    // Strict providers (Claude/Gemini/proxies) reject requests whose first non-system message is ASSISTANT
    if (merged.firstOrNull()?.role == MessageRole.ASSISTANT) {
        merged.add(0, UIMessage.user("[Scene in progress — react naturally in character.]").copy(isSynthetic = true))
    }

    if (ensureTrailingUserTurn && merged.lastOrNull()?.role != MessageRole.USER) {
        merged.add(UIMessage.user(trailingUserCue).copy(isSynthetic = true))
    } else if (ensureTrailingUserTurn && merged.lastOrNull()?.role == MessageRole.USER) {
        val last = merged.last()
        val combined = listOf(last.toText(), trailingUserCue).filter { it.isNotBlank() }.joinToString("\n\n")
        val media = last.parts.filter { it !is UIMessagePart.Text }
        merged[merged.lastIndex] = last.copy(parts = media + UIMessagePart.Text(combined), isSynthetic = true)
    }

    return merged
}

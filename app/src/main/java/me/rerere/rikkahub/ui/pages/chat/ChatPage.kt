package me.rerere.rikkahub.ui.pages.chat

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowDpSize
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ui.components.RikkaConfirmDialog
import me.rerere.ui.toast.ToastType
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ProviderSetting
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.FavouriteCircle
import me.rerere.hugeicons.stroke.LeftToRightListBullet
import me.rerere.hugeicons.stroke.Menu03
import me.rerere.hugeicons.stroke.MessageAdd01
import me.rerere.hugeicons.stroke.MoneyBag02
import me.rerere.hugeicons.stroke.MoreVertical
import me.rerere.hugeicons.stroke.Pin
import me.rerere.hugeicons.stroke.Share04
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.computeSceneTimeline
import me.rerere.rikkahub.data.datastore.ChatScrollMode
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.datastore.getSelectedASRProvider
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.SceneReplyTarget
import me.rerere.rikkahub.data.model.SceneSpeakerTarget
import me.rerere.rikkahub.ui.pages.assistant.detail.RoleplayCharacterEditorSheet
import me.rerere.rikkahub.data.repository.WorkspaceRepository
import me.rerere.rikkahub.service.BackgroundShellStatus
import me.rerere.rikkahub.service.ChatError
import me.rerere.rikkahub.service.SessionActivity
import me.rerere.rikkahub.ui.components.ai.BackgroundTasksSheet
import me.rerere.rikkahub.ui.components.ai.ChatAttachmentPickerActions
import me.rerere.rikkahub.ui.components.ai.ChatFeelingMeterOverlay
import me.rerere.rikkahub.ui.components.ai.ChatInput
import me.rerere.rikkahub.ui.components.ai.ChatTopBarCapsule
import me.rerere.rikkahub.ui.components.ai.FilesPicker
import me.rerere.rikkahub.data.model.formatUsdCompact
import me.rerere.rikkahub.ui.components.ai.SceneCastSheet
import me.rerere.rikkahub.ui.components.ai.SceneEnvironmentSheet
import me.rerere.rikkahub.ui.components.ai.SceneMoneySheet
import me.rerere.rikkahub.ui.components.ai.ScenePresenceSheet
import me.rerere.rikkahub.ui.components.ai.SearchMode
import me.rerere.rikkahub.ui.components.ai.SpeakAsPickerSheet
import me.rerere.rikkahub.ui.components.ai.completion.WorkspaceCompletionProvider
import me.rerere.rikkahub.ui.components.ai.rememberChatAttachmentPickerActions
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.context.Navigator
import me.rerere.rikkahub.ui.hooks.ChatInputState
import me.rerere.rikkahub.ui.hooks.EditStateContent
import me.rerere.rikkahub.ui.hooks.useEditState
import me.rerere.rikkahub.ui.pages.home.isHomeTwoPane
import me.rerere.rikkahub.utils.base64Decode
import me.rerere.rikkahub.utils.navigateToChatPage
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import kotlin.uuid.Uuid

@Composable
fun ChatPage(id: Uuid, text: String?, files: List<Uri>, nodeId: Uuid? = null, assistantId: Uuid? = null) {
    val vm: ChatVM = koinViewModel(
        parameters = {
            parametersOf(id.toString(), assistantId?.toString())
        }
    )
    val navController = LocalNavController.current
    val scope = rememberCoroutineScope()

    val setting by vm.settings.collectAsStateWithLifecycle()
    val conversation by vm.conversation.collectAsStateWithLifecycle()
    val loadingJob by vm.conversationJob.collectAsStateWithLifecycle()
    val processingStatus by vm.processingStatus.collectAsStateWithLifecycle()
    val currentChatModel by vm.currentChatModel.collectAsStateWithLifecycle()
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val errors by vm.errors.collectAsStateWithLifecycle()

    // 新会话发出第一条消息前，跟随抽屉当前选中的文件夹（#2133）
    val drawerVm: ChatDrawerVM = koinViewModel(viewModelStoreOwner = LocalContext.current as ComponentActivity)
    val selectedFolderId by drawerVm.selectedFolderId.collectAsStateWithLifecycle()
    // IM 模式没有抽屉，新会话不归入任何文件夹
    val imMode = navController.isImMode
    LaunchedEffect(selectedFolderId, imMode) {
        vm.updateDraftFolder(if (imMode) null else selectedFolderId)
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // Handle back press when drawer is open
    // IM 模式不显示抽屉：从打开的抽屉进设置再开启 IM 模式时，恢复出的抽屉状态仍是打开的，不能拦截返回
    BackHandler(enabled = !imMode && drawerState.isOpen) {
        scope.launch {
            drawerState.close()
        }
    }

    // Clear input focus so popup transitions cannot reopen the keyboard.
    LaunchedEffect(drawerState.isOpen) {
        if (drawerState.isOpen) {
            focusManager.clearFocus(force = true)
            softwareKeyboardController?.hide()
        }
    }

    val windowAdaptiveInfo = currentWindowDpSize()
    val isBigScreen =
        windowAdaptiveInfo.width > windowAdaptiveInfo.height && windowAdaptiveInfo.width >= 1100.dp

    // 进入大屏（永久抽屉）模式时重置抽屉状态为关闭，
    // 避免从横屏旋转回竖屏后，模态抽屉残留为打开状态且无法关闭（#1304）
    LaunchedEffect(isBigScreen) {
        if (isBigScreen && drawerState.isOpen) {
            drawerState.close()
        }
    }

    val startVoiceMode = rememberVoiceModeStarter(vm, setting)

    val inputState = vm.inputState

    // 处理传入的 files 和 text 参数，和草稿的先后由 VM 决定
    LaunchedEffect(files, text) {
        vm.applyIncomingContent(files, text?.base64Decode())
    }

    val chatListState = rememberLazyListState()
    LaunchedEffect(nodeId, conversation.messageNodes.size) {
        if (!vm.chatListInitialized && conversation.messageNodes.isNotEmpty()) {
            if (nodeId != null) {
                val index = conversation.messageNodes.indexOfFirst { it.id == nodeId }
                if (index >= 0) {
                    chatListState.scrollToItem(index)
                }
            } else {
                chatListState.requestScrollToItem(conversation.currentMessages.size + 5)
            }
            vm.chatListInitialized = true
        }
    }

    when {
        // IM 模式下聊天页是从 Home 推进来的二级页面，不带抽屉；宽屏时它在首页右侧，不需要返回按钮
        imMode -> {
            ChatPageContent(
                onStartVoiceMode = startVoiceMode,
                inputState = inputState,
                loadingJob = loadingJob,
                processingStatus = processingStatus,
                setting = setting,
                conversation = conversation,
                drawerState = drawerState,
                navController = navController,
                vm = vm,
                chatListState = chatListState,
                assistant = assistant,
                currentChatModel = currentChatModel,
                bigScreen = isHomeTwoPane(),
                imMode = true,
                errors = errors,
                onDismissError = { vm.dismissError(it) },
                onClearAllErrors = { vm.clearAllErrors() },
            )
        }

        isBigScreen -> {
            PermanentNavigationDrawer(
                drawerContent = {
                    ChatDrawerContent(
                        navController = navController,
                        current = conversation,
                        vm = vm,
                        settings = setting
                    )
                }
            ) {
                ChatPageContent(
                    onStartVoiceMode = startVoiceMode,
                    inputState = inputState,
                    loadingJob = loadingJob,
                    processingStatus = processingStatus,
                    setting = setting,
                    conversation = conversation,
                    drawerState = drawerState,
                    navController = navController,
                    vm = vm,
                    chatListState = chatListState,
                    assistant = assistant,
                    currentChatModel = currentChatModel,
                    bigScreen = true,
                    errors = errors,
                    onDismissError = { vm.dismissError(it) },
                    onClearAllErrors = { vm.clearAllErrors() },
                )
            }
        }

        else -> {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ChatDrawerContent(
                        navController = navController,
                        current = conversation,
                        vm = vm,
                        settings = setting
                    )
                }
            ) {
                ChatPageContent(
                    onStartVoiceMode = startVoiceMode,
                    inputState = inputState,
                    loadingJob = loadingJob,
                    processingStatus = processingStatus,
                    setting = setting,
                    conversation = conversation,
                    drawerState = drawerState,
                    navController = navController,
                    vm = vm,
                    chatListState = chatListState,
                    assistant = assistant,
                    currentChatModel = currentChatModel,
                    bigScreen = false,
                    errors = errors,
                    onDismissError = { vm.dismissError(it) },
                    onClearAllErrors = { vm.clearAllErrors() },
                )
            }
            BackHandler(drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }
        }
    }
}

@Composable
private fun ChatPageContent(
    onStartVoiceMode: () -> Unit,
    inputState: ChatInputState,
    loadingJob: Job?,
    processingStatus: String? = null,
    setting: Settings,
    bigScreen: Boolean,
    imMode: Boolean = false,
    conversation: Conversation,
    drawerState: DrawerState,
    navController: Navigator,
    vm: ChatVM,
    chatListState: LazyListState,
    assistant: Assistant,
    currentChatModel: Model?,
    errors: List<ChatError>,
    onDismissError: (Uuid) -> Unit,
    onClearAllErrors: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val workspaceRepository: WorkspaceRepository = koinInject()
    val sessionActivity by vm.sessionActivity.collectAsStateWithLifecycle()

    var previewMode by rememberSaveable { mutableStateOf(false) }
    val selectionState = rememberChatSelectionState()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showEnvironmentSheet by remember { mutableStateOf(false) }
    var showMoneySheet by remember { mutableStateOf(false) }
    var feelingMeterExpanded by rememberSaveable(conversation.id.toString()) { mutableStateOf(false) }
    var moneySheetRecipientId by remember { mutableStateOf<Uuid?>(null) }
    var moneySheetRecipientMain by remember { mutableStateOf(false) }

    val sharedSceneTimeline = remember(
        conversation.messageNodes,
        assistant.characters,
        assistant.enableMultiCharacter,
        assistant.startingLocation,
        assistant.defaultEnvironmentNote,
        assistant.sceneLocations,
        assistant.name,
        assistant.mainCharacterGreed,
        setting.userProfile.moneyBalance,
        setting.userProfile.infiniteMoney,
        setting.userProfile.preferredCallName,
        assistant.mainCharacterMoney,
        assistant.enableMoneySystem,
        assistant.enableFeelingMeter,
        assistant.enableNaturalHumanMode,
        setting.userProfile.enableMoneySystem,
    ) {
        val economyOn = setting.userProfile.enableMoneySystem && assistant.enableMoneySystem
        if (assistant.enableMultiCharacter ||
            economyOn ||
            assistant.enableFeelingMeter ||
            assistant.enableNaturalHumanMode ||
            assistant.sceneLocations.isNotEmpty() ||
            assistant.startingLocation.isNotBlank()
        ) {
            computeSceneTimeline(
                messages = conversation.currentMessages,
                characters = assistant.characters,
                startingLocation = assistant.startingLocation,
                defaultEnvironmentNote = assistant.defaultEnvironmentNote,
                knownLocations = assistant.sceneLocations,
                mainCharacterName = assistant.name,
                userStartingMoney = setting.userProfile.moneyBalance,
                userInfiniteMoney = setting.userProfile.infiniteMoney,
                userDisplayName = setting.userProfile.preferredCallName,
                mainStartingMoney = assistant.mainCharacterMoney,
                mainCharacterGreed = assistant.mainCharacterGreed,
            )
        } else null
    }
    val hazeState = rememberHazeState()
    var showFilesSheet by remember { mutableStateOf(false) }
    val attachmentPickerActions = rememberChatAttachmentPickerActions(
        inputState = inputState,
        setting = setting,
        onAttachmentAdded = { showFilesSheet = false },
    )
    val allowAudioVideoAttachments =
        currentChatModel?.findProvider(setting.providers) is ProviderSetting.Google

    val completionProviders = remember(assistant.workspaceId, conversation.workspaceCwd, workspaceRepository) {
        assistant.workspaceId?.let { workspaceId ->
            listOf(
                WorkspaceCompletionProvider(
                    workspaceId = workspaceId.toString(),
                    repository = workspaceRepository,
                    currentCwd = conversation.workspaceCwd,
                )
            )
        }.orEmpty()
    }

    // 列表滚到标题栏下面时才显示胶囊背景，空页面或在顶部时按钮直接浮在背景上
    // 概览页有自己的列表，切过去后跟着它判断
    val previewListState = rememberLazyListState()
    val chatScrollAnchor = remember(setting.displaySetting.chatScrollMode) {
        ChatScrollAnchorState(followReply = setting.displaySetting.chatScrollMode == ChatScrollMode.FOLLOW_REPLY)
    }
    val listScrolledUnderTopBar by remember(chatListState, previewListState) {
        derivedStateOf {
            if (previewMode) previewListState.canScrollBackward else chatListState.canScrollBackward
        }
    }

    TTSAutoPlay(vm = vm, setting = setting, conversation = conversation)

    BackHandler(previewMode) {
        previewMode = false
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        AssistantBackground(setting = setting, modifier = Modifier.hazeSource(hazeState))
        Scaffold(
            topBar = {
                TopBar(
                    settings = setting,
                    assistant = assistant,
                    chatModel = currentChatModel,
                    conversation = conversation,
                    bigScreen = bigScreen,
                    drawerState = drawerState,
                    onBack = if (imMode && !bigScreen) navController::popBackStack else null,
                    hazeState = hazeState,
                    showCapsuleBackground = listScrolledUnderTopBar,
                    onNewChat = {
                        navigateToChatPage(navController)
                    },
                    onShowOverview = {
                        selectionState.selecting = false
                        previewMode = true
                    },
                    onOpenEnvironment = if (assistant.enableMultiCharacter || assistant.enableRoleplayThinking || assistant.enableNaturalHumanMode || assistant.sceneLocations.isNotEmpty()) {
                        { showEnvironmentSheet = true }
                    } else null,
                    onToggleFeelingMeter = if (assistant.enableFeelingMeter && sharedSceneTimeline != null) {
                        { feelingMeterExpanded = !feelingMeterExpanded }
                    } else null,
                    onOpenMoney = if (setting.userProfile.enableMoneySystem && assistant.enableMoneySystem) {
                        {
                            moneySheetRecipientId = null
                            moneySheetRecipientMain = false
                            showMoneySheet = true
                        }
                    } else null,
                    onExport = {
                        // 跟消息上的分享一样进入多选，默认全选，用户可以再挑
                        previewMode = false
                        selectionState.start(conversation.messageNodes.map { it.id })
                    },
                    onDelete = {
                        showDeleteConfirm = true
                    },
                    onUpdateTitle = {
                        vm.updateTitle(it)
                    }
                )
            },
            bottomBar = {
                val messageQueue by vm.messageQueue.collectAsStateWithLifecycle()
                val voiceState by vm.voiceSession.state.collectAsStateWithLifecycle()
                val backgroundTasks by vm.backgroundTasks.collectAsStateWithLifecycle()
                var showBackgroundTasks by remember { mutableStateOf(false) }
                var speakAs by remember(conversation.id) { mutableStateOf<SceneSpeakerTarget>(SceneSpeakerTarget.User) }
                var autoReplyWhenImpersonating by remember(conversation.id) { mutableStateOf(true) }
                var showCastSheet by remember { mutableStateOf(false) }
                var showPresenceSheet by remember { mutableStateOf(false) }
                var showSpeakAsSheet by remember { mutableStateOf(false) }
                var editingCastCharacter by remember { mutableStateOf<RoleplayCharacter?>(null) }
                val allSkipOverrides by vm.skipOverrides.collectAsStateWithLifecycle()
                val conversationSkipOverrides = allSkipOverrides[conversation.id]

                // Keep selected character synced if edited/deleted in Prompt tab
                val resolvedSpeakAs = when (val current = speakAs) {
                    is SceneSpeakerTarget.Character -> {
                        val latest = assistant.characters.firstOrNull { it.id == current.character.id && it.enabled }
                        if (latest != null) SceneSpeakerTarget.Character(latest) else SceneSpeakerTarget.User
                    }
                    else -> current
                }
                val sceneTimeline = sharedSceneTimeline
                val currentLocationLabel = sceneTimeline?.currentEnvironment?.currentLocation.orEmpty()
                val currentDoorLocked = sceneTimeline?.currentEnvironment?.isRoomLocked() == true
                val currentMoneyLabel = if (setting.userProfile.enableMoneySystem && assistant.enableMoneySystem && sceneTimeline != null) {
                    formatUsdCompact(
                        amount = sceneTimeline.balanceOfUser(setting.userProfile.moneyBalance),
                        isInfinite = setting.userProfile.infiniteMoney,
                    )
                } else ""
                val speakAsWillEnter = resolvedSpeakAs is SceneSpeakerTarget.Character &&
                    sceneTimeline != null && !sceneTimeline.isPresent(resolvedSpeakAs.character)
                val activeCastCount = remember(sceneTimeline, assistant.characters) {
                    if (sceneTimeline == null) 0
                    else assistant.characters.count { it.enabled && sceneTimeline.isPresent(it) }
                }

                if (showBackgroundTasks) {
                    BackgroundTasksSheet(
                        tasks = backgroundTasks,
                        onStop = vm::stopBackgroundTask,
                        onDismiss = { showBackgroundTasks = false },
                    )
                }
                if (showEnvironmentSheet) {
                    SceneEnvironmentSheet(
                        assistant = assistant,
                        messages = conversation.currentMessages,
                        onUpdateAssistant = vm::updateAssistant,
                        onToggleDoorLock = { room, locked ->
                            vm.handleToggleRoomDoorLock(roomName = room, locked = locked)
                        },
                        onApplyEnvironment = { loc, movedChar, movedMain, moveWithCast, details, time, lighting, weather, atmosphere, sounds, door, desc ->
                            vm.handleUpdateSceneEnvironment(
                                locationName = loc,
                                movedCharacter = movedChar,
                                movedMainCharacter = movedMain,
                                moveWithCast = moveWithCast,
                                locationDetails = details,
                                timeOfDay = time,
                                lighting = lighting,
                                weather = weather,
                                atmosphere = atmosphere,
                                ambientSounds = sounds,
                                doorState = door,
                                description = desc,
                            )
                        },
                        onDismiss = { showEnvironmentSheet = false },
                    )
                }
                if (showMoneySheet) {
                    SceneMoneySheet(
                        assistant = assistant,
                        userProfile = setting.userProfile,
                        messages = conversation.currentMessages,
                        initialRecipientId = moneySheetRecipientId,
                        initialRecipientIsMain = moneySheetRecipientMain,
                        onUpdateAssistant = vm::updateAssistant,
                        onUpdateUserProfile = { updated ->
                            vm.updateSettings { it.copy(userProfile = updated) }
                        },
                        onTransferMoney = { fromName, toName, amt, note, fromChar, toChar, toIsMain, react ->
                            vm.handleTransferMoney(
                                fromName = fromName,
                                toName = toName,
                                amount = amt,
                                note = note,
                                fromCharacter = fromChar,
                                toCharacter = toChar,
                                toIsMainCharacter = toIsMain,
                                reactAfter = react,
                            )
                        },
                        onDismiss = { showMoneySheet = false },
                    )
                }
                if (showCastSheet) {
                    SceneCastSheet(
                        assistant = assistant,
                        messages = conversation.currentMessages,
                        userProfile = setting.userProfile,
                        skipMainNext = conversationSkipOverrides?.skipMain == true,
                        skippedCharacterIds = conversationSkipOverrides?.skippedCharacterIds.orEmpty(),
                        onToggleMainMute = {
                            vm.updateAssistant(assistant.copy(mainCharacterMuted = !assistant.mainCharacterMuted))
                        },
                        onToggleCharacterMute = { ch ->
                            vm.updateAssistant(
                                assistant.copy(
                                    characters = assistant.characters.map {
                                        if (it.id == ch.id) it.copy(isMuted = !it.isMuted) else it
                                    }
                                )
                            )
                        },
                        onToggleSkipMainNext = { vm.toggleSkipMainNext() },
                        onToggleSkipCharacterNext = { ch -> vm.toggleSkipCharacterNext(ch.id) },
                        onInsertSceneEvent = { type, character ->
                            vm.handleInsertSceneEvent(type, character)
                        },
                        onSelectSpeakAs = { target ->
                            speakAs = target
                        },
                        onSkipTurn = { replyTarget ->
                            vm.handleSkipTurn(replyTarget)
                        },
                        onEditCharacter = { ch ->
                            editingCastCharacter = ch
                        },
                        onOpenEnvironment = { showEnvironmentSheet = true },
                        onGiveMoney = if (setting.userProfile.enableMoneySystem && assistant.enableMoneySystem) {
                            { ch, isMain ->
                                moneySheetRecipientId = ch?.id
                                moneySheetRecipientMain = isMain
                                showMoneySheet = true
                            }
                        } else null,
                        onDismiss = { showCastSheet = false },
                    )
                }
                editingCastCharacter?.let { target ->
                    RoleplayCharacterEditorSheet(
                        initial = target,
                        isNew = false,
                        settings = setting,
                        onGenerateMemory = { ch -> vm.updateCharacterMemory(ch) },
                        onSave = { updated ->
                            vm.updateAssistant(
                                assistant.copy(
                                    characters = assistant.characters.map {
                                        if (it.id == updated.id) updated else it
                                    }
                                )
                            )
                            editingCastCharacter = null
                        },
                        onDelete = {
                            vm.updateAssistant(
                                assistant.copy(
                                    characters = assistant.characters.filterNot { it.id == target.id }
                                )
                            )
                            editingCastCharacter = null
                        },
                        onDismiss = { editingCastCharacter = null },
                    )
                }
                if (showPresenceSheet) {
                    ScenePresenceSheet(
                        assistant = assistant,
                        messages = conversation.currentMessages,
                        onBringIn = { chars, speakAfter ->
                            vm.handleBringCharactersIn(chars, speakAfter)
                        },
                        onBringToLockedDoor = { chars, unlockAndEnter, speakAfter ->
                            vm.handleBringCharactersToLockedDoor(chars, unlockAndEnter, speakAfter)
                        },
                        onSendOut = { chars, sayGoodbye ->
                            vm.handleSendCharactersOut(chars, sayGoodbye)
                        },
                        onDismiss = { showPresenceSheet = false },
                    )
                }
                if (showSpeakAsSheet) {
                    SpeakAsPickerSheet(
                        assistant = assistant,
                        messages = conversation.currentMessages,
                        currentSpeaker = resolvedSpeakAs,
                        autoReply = autoReplyWhenImpersonating,
                        onAutoReplyChange = { autoReplyWhenImpersonating = it },
                        onSelect = { target -> speakAs = target },
                        onDismiss = { showSpeakAsSheet = false },
                    )
                }
                ChatInput(
                    onStartVoiceMode = onStartVoiceMode,
                    voiceState = voiceState,
                    onStopVoiceMode = vm.voiceSession::stop,
                    speakAs = resolvedSpeakAs,
                    speakAsWillEnterScene = speakAsWillEnter,
                    activeCastCount = activeCastCount,
                    onSpeakAsClick = { showSpeakAsSheet = true },
                    onCastClick = { showCastSheet = true },
                    onInOutClick = { showPresenceSheet = true },
                    currentLocationLabel = currentLocationLabel,
                    onEnvironmentClick = { showEnvironmentSheet = true },
                    isDoorLocked = currentDoorLocked,
                    onToggleDoorLock = {
                        vm.handleToggleRoomDoorLock(
                            roomName = currentLocationLabel.ifBlank { "My Room" },
                            locked = !currentDoorLocked,
                        )
                    },
                    currentMoneyLabel = currentMoneyLabel,
                    onMoneyClick = {
                        moneySheetRecipientId = null
                        moneySheetRecipientMain = false
                        showMoneySheet = true
                    },
                    onSkipTurnClick = {
                        if (currentChatModel == null) {
                            toaster.show("Please select a model first", type = ToastType.Error)
                        } else {
                            vm.handleSkipTurn(SceneReplyTarget.Auto)
                        }
                    },
                    state = inputState,
                    messageQueue = messageQueue,
                    onRemoveQueuedMessage = vm::removeQueuedMessage,
                    onBeginEditQueuedMessage = vm::beginEditQueuedMessage,
                    onFinishEditQueuedMessage = vm::finishEditQueuedMessage,
                    onResumeMessageQueue = vm::resumeMessageQueue,
                    runningBackgroundTasks = backgroundTasks.count { it.status == BackgroundShellStatus.RUNNING },
                    onShowBackgroundTasks = { showBackgroundTasks = true },
                    loading = loadingJob != null,
                    settings = setting,
                    assistant = assistant,
                    chatModel = currentChatModel,
                    hazeState = hazeState,
                    completionProviders = completionProviders,
                    onCancelClick = {
                        vm.stopGeneration()
                    },
                    onSendClick = {
                        if (currentChatModel == null) {
                            toaster.show("请先选择模型", type = ToastType.Error)
                            return@ChatInput
                        }
                        if (inputState.isEditing()) {
                            vm.handleMessageEdit(
                                parts = inputState.getContents(),
                                messageId = inputState.editingMessage!!,
                            )
                        } else {
                            chatScrollAnchor.anchorNextUserMessage(conversation.messageNodes)
                            if (assistant.enableMultiCharacter && resolvedSpeakAs !is SceneSpeakerTarget.User) {
                                vm.handleMessageSendAsSpeaker(
                                    content = inputState.getContents(),
                                    speaker = resolvedSpeakAs,
                                    answer = autoReplyWhenImpersonating,
                                )
                            } else {
                                vm.handleMessageSend(inputState.getContents())
                            }
                        }
                        inputState.clearInput()
                    },
                    onLongSendClick = {
                        if (inputState.isEditing()) {
                            vm.handleMessageEdit(
                                parts = inputState.getContents(),
                                messageId = inputState.editingMessage!!,
                            )
                        } else {
                            chatScrollAnchor.anchorNextUserMessage(conversation.messageNodes)
                            if (assistant.enableMultiCharacter && resolvedSpeakAs !is SceneSpeakerTarget.User) {
                                vm.handleMessageSendAsSpeaker(
                                    content = inputState.getContents(),
                                    speaker = resolvedSpeakAs,
                                    answer = false,
                                )
                            } else {
                                vm.handleMessageSend(content = inputState.getContents(), answer = false)
                            }
                        }
                        inputState.clearInput()
                    },
                    onUpdateChatModel = vm::setChatModel,
                    onUpdateAssistant = vm::updateAssistant,
                    onMoreClick = {
                        showFilesSheet = true
                    },
                )
            },
            containerColor = Color.Transparent,
        ) { innerPadding ->
            val showFeelingHud = assistant.enableFeelingMeter && sharedSceneTimeline != null && !previewMode
            val layoutDir = LocalLayoutDirection.current
            val chatListPadding = if (showFeelingHud) {
                PaddingValues(
                    start = innerPadding.calculateStartPadding(layoutDir),
                    top = innerPadding.calculateTopPadding() + 36.dp,
                    end = innerPadding.calculateEndPadding(layoutDir),
                    bottom = innerPadding.calculateBottomPadding(),
                )
            } else {
                innerPadding
            }
            Box(modifier = Modifier.fillMaxSize()) {
                ChatList(
                    innerPadding = chatListPadding,
                    conversation = conversation,
                    state = chatListState,
                    previewListState = previewListState,
                    selectionState = selectionState,
                    scrollAnchor = chatScrollAnchor,
                    loading = loadingJob != null,
                    compressing = sessionActivity == SessionActivity.Compressing,
                    processingStatus = processingStatus,
                    previewMode = previewMode,
                    onPreviewModeChange = { previewMode = it },
                    settings = setting,
                    hazeState = hazeState,
                    errors = errors,
                    onDismissError = onDismissError,
                    onClearAllErrors = onClearAllErrors,
                    onRegenerate = {
                        chatScrollAnchor.anchorTurnOf(conversation.messageNodes, it.id)
                        vm.regenerateAtMessage(it)
                    },
                    onEdit = {
                        inputState.editingMessage = it.id
                        inputState.setContents(it.parts)
                    },
                    onForkMessage = {
                        scope.launch {
                            val fork = vm.forkMessage(message = it)
                            navigateToChatPage(navController, chatId = fork.id)
                        }
                    },
                    onDelete = {
                        if (loadingJob != null) {
                            vm.showDeleteBlockedWhileGeneratingError()
                        } else {
                            vm.deleteMessage(it)
                        }
                    },
                    onUpdateMessage = { newNode ->
                        vm.selectMessageNode(newNode.id, newNode.selectIndex)
                    },
                    onClickSuggestion = { suggestion ->
                        inputState.exitEditing()
                        inputState.setMessageText(suggestion)
                    },
                    onTranslate = { message, locale ->
                        vm.translateMessage(message, locale)
                    },
                    onClearTranslation = { message ->
                        vm.clearTranslationField(message.id)
                    },
                    onJumpToMessage = { index ->
                        previewMode = false
                        scope.launch {
                            chatListState.requestScrollToItem(index)
                        }
                    },
                    onToolApproval = { toolCallId, approved, reason ->
                        vm.handleToolApproval(toolCallId, approved, reason)
                    },
                    onToolAnswer = { toolCallId, answer ->
                        vm.handleToolAnswer(toolCallId, answer)
                    },
                    onToggleFavorite = { node ->
                        vm.toggleMessageFavorite(node)
                    },
                    onConversationSystemPromptChange = { newPrompt ->
                        vm.updateConversationSystemPrompt(newPrompt)
                    },
                )

                // Semi-transparent live Feeling Meter HUD floating right below the TopAppBar chat title
                if (showFeelingHud) {
                    ChatFeelingMeterOverlay(
                        assistant = assistant,
                        timeline = sharedSceneTimeline!!,
                        expanded = feelingMeterExpanded,
                        onExpandedChange = { feelingMeterExpanded = it },
                        onAdjustFeeling = { charName, charId, data ->
                            vm.handleUpdateCharacterFeelings(
                                characterName = charName,
                                characterId = charId,
                                feelingsData = data,
                            )
                        },
                        onToggleDoorLock = { room, locked ->
                            vm.handleToggleRoomDoorLock(roomName = room, locked = locked)
                        },
                        onOpenEnvironment = { showEnvironmentSheet = true },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = innerPadding.calculateTopPadding() + 2.dp),
                    )
                }
            }
        }

        RikkaConfirmDialog(
            show = showDeleteConfirm,
            title = stringResource(R.string.confirm_delete),
            confirmText = stringResource(R.string.delete),
            dismissText = stringResource(R.string.cancel),
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    vm.deleteConversation(conversation).join()
                    // IM 模式删完回到会话列表，经典模式开一个新会话
                    if (imMode) navController.popBackStack() else navigateToChatPage(navController)
                }
            },
            onDismiss = { showDeleteConfirm = false },
            text = { Text(stringResource(R.string.chat_page_delete_conversation_confirm)) },
        )

        if (showFilesSheet) {
            ChatFilesPickerSheet(
                inputState = inputState,
                setting = setting,
                conversation = conversation,
                assistant = assistant,
                chatModel = currentChatModel,
                vm = vm,
                attachmentPickerActions = attachmentPickerActions,
                onStartVoiceMode = onStartVoiceMode,
                onDismiss = { showFilesSheet = false },
            )
        }
    }
}

@Composable
private fun ChatFilesPickerSheet(
    inputState: ChatInputState,
    setting: Settings,
    conversation: Conversation,
    assistant: Assistant,
    chatModel: Model?,
    vm: ChatVM,
    attachmentPickerActions: ChatAttachmentPickerActions,
    onStartVoiceMode: () -> Unit,
    onDismiss: () -> Unit,
) {
    val voiceState by vm.voiceSession.state.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showCompressDialog by remember { mutableStateOf(false) }

    fun dismissAll() {
        showCompressDialog = false
        onDismiss()
    }

    val filesSheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    ModalBottomSheet(
        sheetState = filesSheetState,
        onDismissRequest = { dismissAll() },
    ) {
        FilesPicker(
            conversation = conversation,
            state = inputState,
            assistant = assistant,
            chatModel = chatModel,
            mcpManager = vm.mcpManager,
            onCompressContext = vm::handleCompressContext,
            onUpdateAssistant = vm::updateAssistant,
            onUpdateWorkspaceCwd = vm::updateWorkspaceCwd,
            onUpdateSearchMode = { mode ->
                vm.updateSearch(
                    enableWebSearch = mode == SearchMode.LOCAL,
                    builtInSearch = mode == SearchMode.BUILT_IN,
                )
            },
            onUpdateSearchService = { index ->
                vm.updateSettings { it.copy(searchServiceSelected = index) }
            },
            showCompressDialog = showCompressDialog,
            onShowCompressDialogChange = { showCompressDialog = it },
            onDismiss = { dismissAll() },
            onTakePic = attachmentPickerActions.onTakePicture,
            onPickImage = attachmentPickerActions.onPickImage,
            onPickVideo = attachmentPickerActions.onPickVideo,
            onPickAudio = attachmentPickerActions.onPickAudio,
            onPickFile = attachmentPickerActions.onPickFile,
            onSketch = attachmentPickerActions.onSketch,
            onStartVoiceMode = if (
                setting.getSelectedASRProvider()?.supportsServerVadVoiceMode == true &&
                voiceState.phase == VoicePhase.Off
            ) {
                {
                    dismissAll()
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    onStartVoiceMode()
                }
            } else null,
        )
    }
}

@Composable
private fun TopBar(
    settings: Settings,
    assistant: Assistant,
    chatModel: Model?,
    conversation: Conversation,
    drawerState: DrawerState,
    bigScreen: Boolean,
    onBack: (() -> Unit)?,
    hazeState: HazeState,
    showCapsuleBackground: Boolean,
    onNewChat: () -> Unit,
    onShowOverview: () -> Unit,
    onOpenEnvironment: (() -> Unit)? = null,
    onToggleFeelingMeter: (() -> Unit)? = null,
    onOpenMoney: (() -> Unit)? = null,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onUpdateTitle: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val titleState = useEditState<String> {
        onUpdateTitle(it)
    }

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        navigationIcon = {
            if (onBack != null) {
                ChatTopBarCapsule(
                    hazeState = hazeState,
                    displaySetting = settings.displaySetting,
                    showBackground = showCapsuleBackground,
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(HugeIcons.ArrowLeft01, stringResource(R.string.back))
                    }
                }
            } else if (!bigScreen) {
                ChatTopBarCapsule(
                    hazeState = hazeState,
                    displaySetting = settings.displaySetting,
                    showBackground = showCapsuleBackground,
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                ) {
                    IconButton(
                        onClick = {
                            scope.launch { drawerState.open() }
                        }
                    ) {
                        Icon(HugeIcons.Menu03, stringResource(R.string.chat_page_open_conversation_list))
                    }
                }
            }
        },
        title = {
            val editTitleWarning = stringResource(R.string.chat_page_edit_title_warning)
            Surface(
                onClick = {
                    if (conversation.messageNodes.isNotEmpty()) {
                        titleState.open(conversation.title)
                    } else {
                        toaster.show(editTitleWarning, type = ToastType.Warning)
                    }
                },
                color = Color.Transparent,
            ) {
                Column {
                    val provider = chatModel?.findProvider(providers = settings.providers, checkOverwrite = false)
                    Text(
                        text = conversation.title.ifBlank { stringResource(R.string.chat_page_new_chat) },
                        maxLines = 1,
                        style = MaterialTheme.typography.bodyMedium,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (chatModel != null && provider != null) {
                        Text(
                            text = "${assistant.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }} / ${chatModel.displayName} (${provider.name})",
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            color = LocalContentColor.current.copy(0.65f),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 8.sp,
                            )
                        )
                    }
                }
            }
        },
        actions = {
            ChatTopBarCapsule(
                hazeState = hazeState,
                displaySetting = settings.displaySetting,
                showBackground = showCapsuleBackground,
                modifier = Modifier.padding(start = 4.dp, end = 8.dp),
            ) {
                IconButton(
                    onClick = {
                        onNewChat()
                    }
                ) {
                    Icon(HugeIcons.MessageAdd01, stringResource(R.string.chat_page_new_conversation))
                }
                ChatPageMenu(
                    enabled = conversation.messageNodes.isNotEmpty(),
                    onShowOverview = onShowOverview,
                    onOpenEnvironment = onOpenEnvironment,
                    onToggleFeelingMeter = onToggleFeelingMeter,
                    onOpenMoney = onOpenMoney,
                    onExport = onExport,
                    onDelete = onDelete,
                )
            }
        },
    )
    titleState.EditStateContent { title, onUpdate ->
        AlertDialog(
            onDismissRequest = {
                titleState.dismiss()
            },
            title = {
                Text(stringResource(R.string.chat_page_edit_title))
            },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = onUpdate,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        titleState.confirm()
                    }
                ) {
                    Text(stringResource(R.string.chat_page_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        titleState.dismiss()
                    }
                ) {
                    Text(stringResource(R.string.chat_page_cancel))
                }
            }
        )
    }
}

// 顶栏右侧的会话菜单；空对话没有内容可概览、导出或删除，菜单项全部置灰
@Composable
private fun ChatPageMenu(
    enabled: Boolean,
    onShowOverview: () -> Unit,
    onOpenEnvironment: (() -> Unit)? = null,
    onToggleFeelingMeter: (() -> Unit)? = null,
    onOpenMoney: (() -> Unit)? = null,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    @Composable
    fun MenuItem(
        text: String,
        icon: ImageVector,
        index: Int,
        count: Int,
        destructive: Boolean = false,
        onClick: () -> Unit,
    ) {
        DropdownMenuItem(
            text = { Text(text) },
            onClick = {
                expanded = false
                onClick()
            },
            shape = MenuDefaults.itemShape(index = index, count = count).shape,
            leadingIcon = { Icon(icon, contentDescription = null) },
            enabled = enabled ||
                text == stringResource(R.string.scene_env_menu_item) ||
                text == stringResource(R.string.scene_money_menu_item) ||
                text == stringResource(R.string.scene_feelings_menu_item),
            colors = if (destructive) {
                val errorColor = MaterialTheme.colorScheme.error
                MenuDefaults.itemColors(textColor = errorColor, leadingIconColor = errorColor)
            } else {
                MenuDefaults.itemColors()
            },
        )
    }

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(HugeIcons.MoreVertical, stringResource(R.string.more_options))
        }
        DropdownMenuPopup(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(index = 0, count = 2)) {
                val topCount = 2 +
                    (if (onToggleFeelingMeter != null) 1 else 0) +
                    (if (onOpenEnvironment != null) 1 else 0) +
                    (if (onOpenMoney != null) 1 else 0)
                var nextIdx = 0
                MenuItem(
                    text = stringResource(R.string.chat_page_conversation_map),
                    icon = HugeIcons.LeftToRightListBullet,
                    index = nextIdx++,
                    count = topCount,
                    onClick = onShowOverview,
                )
                if (onToggleFeelingMeter != null) {
                    MenuItem(
                        text = stringResource(R.string.scene_feelings_menu_item),
                        icon = HugeIcons.FavouriteCircle,
                        index = nextIdx++,
                        count = topCount,
                        onClick = onToggleFeelingMeter,
                    )
                }
                if (onOpenEnvironment != null) {
                    MenuItem(
                        text = stringResource(R.string.scene_env_menu_item),
                        icon = HugeIcons.Pin,
                        index = nextIdx++,
                        count = topCount,
                        onClick = onOpenEnvironment,
                    )
                }
                if (onOpenMoney != null) {
                    MenuItem(
                        text = stringResource(R.string.scene_money_menu_item),
                        icon = HugeIcons.MoneyBag02,
                        index = nextIdx++,
                        count = topCount,
                        onClick = onOpenMoney,
                    )
                }
                MenuItem(
                    text = stringResource(R.string.export_title),
                    icon = HugeIcons.Share04,
                    index = nextIdx,
                    count = topCount,
                    onClick = onExport,
                )
            }
            Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            DropdownMenuGroup(shapes = MenuDefaults.groupShape(index = 1, count = 2)) {
                MenuItem(
                    text = stringResource(R.string.delete),
                    icon = HugeIcons.Delete01,
                    index = 0,
                    count = 1,
                    destructive = true,
                    onClick = onDelete,
                )
            }
        }
    }
}

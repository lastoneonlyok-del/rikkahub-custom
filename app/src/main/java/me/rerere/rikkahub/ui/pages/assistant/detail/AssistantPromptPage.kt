package me.rerere.rikkahub.ui.pages.assistant.detail

import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.AiBrain01
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.UserCircle
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.FavouriteCircle
import me.rerere.hugeicons.stroke.MoneyBag02
import me.rerere.hugeicons.stroke.Pin
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.Tick01
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.transformers.DefaultPlaceholderProvider
import me.rerere.rikkahub.data.ai.transformers.TemplateTransformer
import me.rerere.rikkahub.data.ai.transformers.TransformerContext
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.AssistantRegex
import me.rerere.rikkahub.data.model.MoneyGreedLevel
import me.rerere.rikkahub.data.model.NaturalHumanIntensity
import me.rerere.rikkahub.data.model.SceneLocation
import me.rerere.rikkahub.data.model.defaultHomeLocations
import me.rerere.rikkahub.data.model.formatUsd
import me.rerere.rikkahub.data.model.parseUsdInput
import me.rerere.rikkahub.ui.components.ai.SceneLocationEditorSheet
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.defaultAccentColorIndex
import me.rerere.rikkahub.data.model.toMessageNode
import me.rerere.rikkahub.ui.components.message.ChatMessage
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.ItemAction
import me.rerere.rikkahub.ui.components.ui.ItemActionMenu
import me.rerere.rikkahub.ui.components.ui.Tag
import me.rerere.rikkahub.ui.components.ui.TextArea
import me.rerere.rikkahub.ui.components.ui.cardGroupItemShape
import me.rerere.rikkahub.ui.components.ui.longPressReorder
import me.rerere.rikkahub.ui.components.ui.switchItem
import me.rerere.rikkahub.ui.theme.ChatFontProvider
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.ui.theme.JetbrainsMono
import me.rerere.rikkahub.utils.UiState
import me.rerere.rikkahub.utils.insertAtCursor
import me.rerere.rikkahub.utils.onError
import me.rerere.rikkahub.utils.onSuccess
import me.rerere.ui.components.RikkaConfirmDialog
import me.rerere.ui.components.Select
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import sh.calvin.reorderable.ReorderableColumn
import kotlin.uuid.Uuid

@Composable
fun AssistantPromptPage(id: String) {
    val vm: AssistantDetailVM = koinViewModel(
        parameters = {
            parametersOf(id)
        }
    )
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(stringResource(R.string.assistant_page_tab_prompt))
                },
                navigationIcon = {
                    BackButton()
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        AssistantPromptContent(
            innerPadding = innerPadding,
            assistant = assistant,
            settings = settings,
            onUpdate = { vm.update(it) }
        )
    }
}

@Composable
private fun AssistantPromptContent(
    innerPadding: PaddingValues,
    assistant: Assistant,
    settings: Settings,
    onUpdate: (Assistant) -> Unit
) {
    val context = LocalContext.current
    val templateTransformer = koinInject<TemplateTransformer>()
    val currentAssistant by rememberUpdatedState(assistant)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CardGroup {
            formItem {
                // 不使用 rememberTextFieldState：它会把整段文本和撤销历史写进 saved state，
                // 提示词过大时切后台会触发 TransactionTooLargeException。
                // 内容已通过 onUpdate 持久化，无需再走 saved state。
                val systemPromptValue = remember {
                    TextFieldState(initialText = assistant.systemPrompt)
                }
                LaunchedEffect(Unit) {
                    snapshotFlow { systemPromptValue.text.toString() }.collect { text ->
                        if (text != currentAssistant.systemPrompt) {
                            onUpdate(
                                currentAssistant.copy(
                                    systemPrompt = text
                                )
                            )
                        }
                    }
                }

                TextArea(
                    state = systemPromptValue,
                    label = stringResource(R.string.assistant_page_system_prompt),
                    minLines = 5,
                    maxLines = 10
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.assistant_page_available_variables),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        DefaultPlaceholderProvider.placeholders.forEach { (k, info) ->
                            Tag(
                                onClick = {
                                    systemPromptValue.insertAtCursor("{{$k}}")
                                }
                            ) {
                                info.displayName()
                                Text(": {{$k}}")
                            }
                        }
                    }
                }
            }
            switchItem(
                checked = assistant.allowConversationSystemPrompt,
                onCheckedChange = {
                    onUpdate(
                        assistant.copy(
                            allowConversationSystemPrompt = it
                        )
                    )
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_allow_conversation_system_prompt_desc))
                },
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_allow_conversation_system_prompt))
                },
            )
        }

        // Natural Human Feeling & Acts + Live Transparent Feeling Meter Section
        val humanColorScheme = MaterialTheme.colorScheme
        CardGroup {
            switchItem(
                checked = assistant.enableNaturalHumanMode,
                onCheckedChange = { enabled ->
                    onUpdate(
                        assistant.copy(
                            enableNaturalHumanMode = enabled,
                            enableFeelingMeter = if (enabled) true else assistant.enableFeelingMeter,
                        )
                    )
                },
                leadingContent = {
                    CardGroupIcon(
                        icon = HugeIcons.FavouriteCircle,
                        containerColor = humanColorScheme.primaryContainer,
                        contentColor = humanColorScheme.onPrimaryContainer,
                    )
                },
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_natural_human_mode))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_natural_human_mode_desc))
                },
            )
            if (assistant.enableNaturalHumanMode) {
                formItem(
                    headlineContent = { Text("Realism & Immersion Depth") },
                    supportingContent = { Text(assistant.naturalHumanIntensity.description) },
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NaturalHumanIntensity.entries.forEach { level ->
                            val selected = assistant.naturalHumanIntensity == level
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdate(assistant.copy(naturalHumanIntensity = level)) },
                                label = { Text(level.label) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = assistant.naturalHumanCustomNote,
                        onValueChange = { onUpdate(assistant.copy(naturalHumanCustomNote = it)) },
                        label = { Text("Extra Human Realism & Acting Notes (optional)") },
                        placeholder = { Text("e.g., Speak casually with hesitations, react strongly to tone, privacy, and locked doors…") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val humanPresets = listOf(
                        "Natural pauses & speech" to "Use real human speech—contractions, pauses, sighs, interruptions, and unfinished thoughts.",
                        "Body language & senses" to "Express feelings through physical tells (blushing, heartbeat, voice tone, posture, warmth/chills).",
                        "Emotional carry-over" to "Keep emotional momentum across messages—anger, fear, shyness, or affection shift gradually.",
                        "Subtext & hidden motives" to "Blend spoken words with unspoken subtext, jealousy, pride, or hidden cravings.",
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        humanPresets.forEach { (label, snippet) ->
                            Tag(
                                onClick = {
                                    val cur = assistant.naturalHumanCustomNote.trim()
                                    val next = if (cur.isEmpty()) snippet else "$cur\n- $snippet"
                                    onUpdate(assistant.copy(naturalHumanCustomNote = next))
                                }
                            ) {
                                Text("+ $label")
                            }
                        }
                    }
                }
            }
            switchItem(
                checked = assistant.enableFeelingMeter,
                onCheckedChange = { enabled ->
                    onUpdate(assistant.copy(enableFeelingMeter = enabled))
                },
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_feeling_meter))
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_feeling_meter_desc))
                },
            )
        }

        CardGroup {
            switchItem(
                checked = assistant.enableRoleplayThinking,
                onCheckedChange = { enabled ->
                    onUpdate(
                        assistant.copy(
                            enableRoleplayThinking = enabled
                        )
                    )
                },
                leadingContent = {
                    CardGroupIcon(
                        icon = HugeIcons.AiBrain01,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_roleplay_thinking_desc))
                },
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_roleplay_thinking))
                },
            )
            if (assistant.enableRoleplayThinking) {
                formItem(
                    headlineContent = {
                        Text(stringResource(R.string.assistant_page_roleplay_thinking_detail_title))
                    },
                    supportingContent = {
                        Text(stringResource(R.string.assistant_page_roleplay_thinking_detail_desc))
                    },
                    trailingContent = {
                        if (assistant.roleplayThinkingPrompt.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    onUpdate(assistant.copy(roleplayThinkingPrompt = ""))
                                }
                            ) {
                                Icon(
                                    imageVector = HugeIcons.Refresh03,
                                    contentDescription = null,
                                )
                            }
                        }
                    },
                ) {
                    val roleplayPromptState = remember(assistant.id) {
                        TextFieldState(initialText = assistant.roleplayThinkingPrompt)
                    }
                    LaunchedEffect(assistant.roleplayThinkingPrompt) {
                        if (assistant.roleplayThinkingPrompt.isEmpty() && roleplayPromptState.text.isNotEmpty()) {
                            roleplayPromptState.edit { replace(0, length, "") }
                        }
                    }
                    LaunchedEffect(assistant.id) {
                        snapshotFlow { roleplayPromptState.text.toString() }.collect { text ->
                            if (text != currentAssistant.roleplayThinkingPrompt) {
                                onUpdate(
                                    currentAssistant.copy(
                                        roleplayThinkingPrompt = text
                                    )
                                )
                            }
                        }
                    }

                    TextArea(
                        state = roleplayPromptState,
                        label = stringResource(R.string.assistant_page_roleplay_thinking_detail_label),
                        placeholder = stringResource(R.string.assistant_page_roleplay_thinking_detail_placeholder),
                        minLines = 4,
                        maxLines = 8,
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.assistant_page_roleplay_thinking_quick_focus),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val quickPresets = listOf(
                            stringResource(R.string.assistant_page_roleplay_thinking_preset_user) to
                                "- Reflect deeply on what you genuinely think and feel about the user right now.\n",
                            stringResource(R.string.assistant_page_roleplay_thinking_preset_env) to
                                "- Describe rich sensory details of the surrounding environment, lighting, sounds, and physical distance.\n",
                            stringResource(R.string.assistant_page_roleplay_thinking_preset_emotions) to
                                "- Reveal unspoken emotions, hesitations, and hidden intentions behind your outward expression.\n",
                            stringResource(R.string.assistant_page_roleplay_thinking_preset_relationship) to
                                "- Track how your trust, affection, curiosity, or tension toward the user is shifting in this moment.\n",
                            stringResource(R.string.assistant_page_roleplay_thinking_preset_beats) to
                                "- Break down every separate action, gesture, and shift in the scene as its own detailed inner-thought beat.\n",
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            quickPresets.forEach { (label, snippet) ->
                                Tag(
                                    onClick = {
                                        roleplayPromptState.insertAtCursor(snippet)
                                    }
                                ) {
                                    Text("+ $label")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Characters & Multi-Character Scene Cast Section
        var editingCharacter by remember { mutableStateOf<RoleplayCharacter?>(null) }
        var isNewCharacter by remember { mutableStateOf(false) }
        val promptColorScheme = MaterialTheme.colorScheme

        CardGroup {
            switchItem(
                checked = assistant.enableMultiCharacter,
                onCheckedChange = { enabled ->
                    onUpdate(assistant.copy(enableMultiCharacter = enabled))
                },
                leadingContent = {
                    CardGroupIcon(
                        icon = HugeIcons.UserCircle,
                        containerColor = promptColorScheme.secondaryContainer,
                        contentColor = promptColorScheme.onSecondaryContainer,
                    )
                },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_multi_character_desc))
                },
                headlineContent = {
                    Text(stringResource(R.string.assistant_page_multi_character))
                },
            )
            if (assistant.enableMultiCharacter) {
                switchItem(
                    checked = assistant.autoGenerateCharacters,
                    onCheckedChange = { enabled ->
                        onUpdate(assistant.copy(autoGenerateCharacters = enabled))
                    },
                    supportingContent = {
                        Text(stringResource(R.string.assistant_page_auto_gen_characters_desc))
                    },
                    headlineContent = {
                        Text(stringResource(R.string.assistant_page_auto_gen_characters))
                    },
                )
                assistant.characters.fastForEachIndexed { index, ch ->
                    val palette = roleplayCharacterPalette(ch.accentColorIndex, promptColorScheme)
                    item(
                        onClick = {
                            isNewCharacter = false
                            editingCharacter = ch
                        },
                        leadingContent = {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = ch.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.accent,
                                )
                            }
                        },
                        headlineContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = ch.displayLabel.ifBlank { stringResource(R.string.extension_content_unnamed) },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (ch.isAutoGenerated) {
                                    Tag {
                                        Text(stringResource(R.string.assistant_page_character_auto_badge))
                                    }
                                }
                            }
                        },
                        supportingContent = {
                            val summary = buildString {
                                if (ch.relationship.isNotBlank()) append(ch.relationship)
                                if (assistant.enableMoneySystem) {
                                    if (isNotEmpty()) append(" · ")
                                    append("${formatUsd(ch.moneyBalance)} (${ch.greedLevel.shortBadge})")
                                }
                                if (ch.prompt.isNotBlank()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(ch.prompt.replace("\n", " ").take(45))
                                }
                            }.ifBlank { stringResource(R.string.assistant_page_character_tap_to_edit) }
                            Text(summary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        },
                        trailingContent = {
                            Switch(
                                checked = ch.enabled,
                                onCheckedChange = { enabled ->
                                    onUpdate(
                                        assistant.copy(
                                            characters = assistant.characters.mapIndexed { i, item ->
                                                if (i == index) item.copy(enabled = enabled) else item
                                            }
                                        )
                                    )
                                }
                            )
                        },
                    )
                }
                formItem {
                    TextButton(
                        onClick = {
                            isNewCharacter = true
                            editingCharacter = RoleplayCharacter(
                                accentColorIndex = assistant.characters.size % 6,
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Add01,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.assistant_page_character_add))
                    }
                }
            }
        }

        editingCharacter?.let { target ->
            RoleplayCharacterEditorSheet(
                initial = target,
                isNew = isNewCharacter,
                settings = settings,
                onSave = { updated ->
                    val withColor = if (isNewCharacter && updated.accentColorIndex == 0 && updated.name.isNotBlank()) {
                        updated.copy(accentColorIndex = defaultAccentColorIndex(updated.name))
                    } else {
                        updated
                    }
                    val nextList = if (isNewCharacter) {
                        assistant.characters + withColor
                    } else {
                        assistant.characters.map { if (it.id == withColor.id) withColor else it }
                    }
                    onUpdate(assistant.copy(characters = nextList))
                    editingCharacter = null
                },
                onDelete = if (!isNewCharacter) {
                    {
                        onUpdate(assistant.copy(characters = assistant.characters.filterNot { it.id == target.id }))
                        editingCharacter = null
                    }
                } else null,
                onDismiss = { editingCharacter = null },
            )
        }

        // Environment, Surroundings & Starting Room Map Section
        var editingLocation by remember { mutableStateOf<SceneLocation?>(null) }
        var isNewLocation by remember { mutableStateOf(false) }
        val envColorScheme = MaterialTheme.colorScheme

        CardGroup {
            item(
                leadingContent = {
                    CardGroupIcon(
                        icon = HugeIcons.Pin,
                        containerColor = envColorScheme.tertiaryContainer,
                        contentColor = envColorScheme.onTertiaryContainer,
                    )
                },
                headlineContent = {
                    Text("Environment & Room Map")
                },
                supportingContent = {
                    Text(
                        if (assistant.startingLocation.isNotBlank()) {
                            "Start: ${assistant.startingLocation} · ${assistant.sceneLocations.size} locations configured"
                        } else {
                            "Set starting location (Front Door, Inside House, My Room, Rida's Room, Bathroom…) & surroundings"
                        }
                    )
                },
                onClick = {
                    if (assistant.sceneLocations.isEmpty()) {
                        onUpdate(
                            assistant.copy(
                                sceneLocations = defaultHomeLocations(),
                                startingLocation = assistant.startingLocation.ifBlank { "Inside House" },
                            )
                        )
                    }
                },
            )
            formItem {
                OutlinedTextField(
                    value = assistant.startingLocation,
                    onValueChange = { onUpdate(assistant.copy(startingLocation = it)) },
                    label = { Text("Default Starting Location") },
                    placeholder = { Text("e.g., Front Door, Inside House, My Room") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            formItem {
                OutlinedTextField(
                    value = assistant.defaultEnvironmentNote,
                    onValueChange = { onUpdate(assistant.copy(defaultEnvironmentNote = it)) },
                    label = { Text("Default Surroundings / Atmosphere Note") },
                    placeholder = { Text("e.g., Quiet evening inside the house, soft lights, rain outside") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            assistant.sceneLocations.fastForEach { loc ->
                item(
                    onClick = {
                        isNewLocation = false
                        editingLocation = loc
                    },
                    headlineContent = {
                        Text(if (loc.defaultLocked) "🔒 ${loc.name}" else loc.name)
                    },
                    supportingContent = {
                        val lockHint = when {
                            loc.defaultLocked -> " · Starts Locked"
                            loc.hasLock -> " · Lockable"
                            else -> ""
                        }
                        val tempHint = loc.temperature.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                        Text(
                            "${loc.soundPrivacy.label} · ${loc.category}$lockHint$tempHint${if (loc.description.isNotBlank()) " · ${loc.description.take(40)}" else ""}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
            formItem {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (assistant.sceneLocations.isEmpty()) {
                        TextButton(
                            onClick = {
                                onUpdate(
                                    assistant.copy(
                                        sceneLocations = defaultHomeLocations(),
                                        startingLocation = assistant.startingLocation.ifBlank { "Inside House" },
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Load Home Rooms")
                        }
                    }
                    TextButton(
                        onClick = {
                            isNewLocation = true
                            editingLocation = SceneLocation()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Add01,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Add Location")
                    }
                }
            }
        }

        editingLocation?.let { target ->
            SceneLocationEditorSheet(
                initial = target,
                isNew = isNewLocation,
                onSave = { updated ->
                    val nextList = if (isNewLocation) {
                        assistant.sceneLocations + updated
                    } else {
                        assistant.sceneLocations.map { if (it.id == updated.id) updated else it }
                    }
                    onUpdate(assistant.copy(sceneLocations = nextList))
                    editingLocation = null
                },
                onDelete = if (!isNewLocation) {
                    {
                        onUpdate(assistant.copy(sceneLocations = assistant.sceneLocations.filterNot { it.id == target.id }))
                        editingLocation = null
                    }
                } else null,
                onDismiss = { editingLocation = null },
            )
        }

        // Main Character Money & Greed Section
        val moneyColorScheme = MaterialTheme.colorScheme
        var mainMoneyText by remember(assistant.id, assistant.mainCharacterMoney) {
            mutableStateOf(
                if (assistant.mainCharacterMoney % 1.0 == 0.0) assistant.mainCharacterMoney.toLong().toString()
                else assistant.mainCharacterMoney.toString()
            )
        }
        CardGroup {
            switchItem(
                checked = assistant.enableMoneySystem,
                onCheckedChange = { enabled ->
                    onUpdate(assistant.copy(enableMoneySystem = enabled))
                },
                leadingContent = {
                    CardGroupIcon(
                        icon = HugeIcons.MoneyBag02,
                        containerColor = moneyColorScheme.secondaryContainer,
                        contentColor = moneyColorScheme.onSecondaryContainer,
                    )
                },
                headlineContent = { Text("Money & Greed System ($)") },
                supportingContent = {
                    Text(
                        if (assistant.enableMoneySystem) {
                            "${assistant.name.ifBlank { "Main Character" }}: ${formatUsd(assistant.mainCharacterMoney)} · ${assistant.mainCharacterGreed.shortBadge}"
                        } else {
                            "Disabled for this assistant"
                        }
                    )
                },
            )
            if (assistant.enableMoneySystem) {
                formItem {
                    OutlinedTextField(
                        value = mainMoneyText,
                        onValueChange = { raw ->
                            mainMoneyText = raw
                            parseUsdInput(raw)?.let { parsed ->
                                onUpdate(assistant.copy(mainCharacterMoney = parsed))
                            }
                        },
                        label = { Text("${assistant.name.ifBlank { "Main Character" }}'s Starting Money (USD $)") },
                        prefix = { Text("$") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        MoneyGreedLevel.entries.forEach { level ->
                            FilterChip(
                                selected = assistant.mainCharacterGreed == level,
                                onClick = { onUpdate(assistant.copy(mainCharacterGreed = level)) },
                                label = { Text(level.shortBadge) },
                            )
                        }
                    }
                    Text(
                        text = assistant.mainCharacterGreed.ruleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = moneyColorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = assistant.mainCharacterMoneyNote,
                        onValueChange = { onUpdate(assistant.copy(mainCharacterMoneyNote = it)) },
                        label = { Text("Money Habits, Desires & Greed Notes") },
                        placeholder = { Text("e.g., Saves carefully, secretly loves luxury gifts, hates owing money") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        CardGroup {
            formItem(
                headlineContent = { Text(stringResource(R.string.assistant_page_message_template)) },
                supportingContent = {
                    Text(stringResource(R.string.assistant_page_message_template_desc))
                    Text(buildAnnotatedString {
                        append(stringResource(R.string.assistant_page_template_variables_label))
                        append(" ")
                        append(stringResource(R.string.assistant_page_template_variable_role))
                        append(": ")
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                            append("{{ role }}")
                        }
                        append(", ")
                        append(stringResource(R.string.assistant_page_template_variable_message))
                        append(": ")
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                            append("{{ message }}")
                        }
                        append(", ")
                        append(stringResource(R.string.assistant_page_template_variable_time))
                        append(": ")
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                            append("{{ time }}")
                        }
                        append(", ")
                        append(stringResource(R.string.assistant_page_template_variable_date))
                        append(": ")
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                            append("{{ date }}")
                        }
                    })
                },
                trailingContent = {
                    IconButton(
                        onClick = {
                            onUpdate(assistant.copy(messageTemplate = "{{ message }}"))
                        },
                        enabled = assistant.messageTemplate != "{{ message }}",
                    ) {
                        Icon(
                            imageVector = HugeIcons.Refresh03,
                            contentDescription = null,
                        )
                    }
                },
            ) {
                val missingMessage = "{{ message }}" !in assistant.messageTemplate
                OutlinedTextField(
                    value = assistant.messageTemplate,
                    onValueChange = {
                        onUpdate(
                            assistant.copy(
                                messageTemplate = it
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5,
                    maxLines = 15,
                    isError = missingMessage,
                    supportingText = if (missingMessage) {
                        { Text(stringResource(R.string.assistant_page_message_template_missing_message)) }
                    } else null,
                    textStyle = LocalTextStyle.current.copy(
                        fontSize = 12.sp,
                        fontFamily = JetbrainsMono,
                        lineHeight = 16.sp
                    )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.assistant_page_template_preview),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val rawMessages = listOf(
                        UIMessage.user("你好啊"),
                        UIMessage.assistant("你好，有什么我可以帮你的吗？"),
                    )
                    val preview by produceState<UiState<List<UIMessage>>>(
                        UiState.Success(rawMessages),
                        assistant
                    ) {
                        value = runCatching {
                            UiState.Success(
                                templateTransformer.transform(
                                    ctx = TransformerContext(
                                        context = context,
                                        model = Model(modelId = "gpt-4o", displayName = "GPT-4o"),
                                        assistant = assistant,
                                        settings = settings
                                    ),
                                    messages = rawMessages
                                )
                            )
                        }.getOrElse {
                            UiState.Error(it)
                        }
                    }
                    preview.onError {
                        Text(
                            text = it.message ?: it.javaClass.name,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    preview.onSuccess {
                        ChatFontProvider(displaySetting = settings.displaySetting) {
                            it.fastForEach { message ->
                                ChatMessage(
                                    node = message.toMessageNode(),
                                    onFork = {},
                                    onRegenerate = {},
                                    onEdit = {},
                                    onShare = {},
                                    onDelete = {},
                                    onUpdate = {},
                                    lastMessage = false,
                                )
                            }
                        }
                    }
                }
            }
        }

        SectionHeader(
            title = stringResource(R.string.assistant_page_preset_messages),
            description = stringResource(R.string.assistant_page_preset_messages_desc),
            action = {
                SectionAddButton(
                    onClick = {
                        val lastRole = assistant.presetMessages.lastOrNull()?.role ?: MessageRole.ASSISTANT
                        val nextRole = when (lastRole) {
                            MessageRole.USER -> MessageRole.ASSISTANT
                            MessageRole.ASSISTANT -> MessageRole.USER
                            else -> MessageRole.USER
                        }
                        onUpdate(
                            assistant.copy(
                                presetMessages = assistant.presetMessages + UIMessage(
                                    role = nextRole,
                                    parts = listOf(UIMessagePart.Text(""))
                                )
                            )
                        )
                    }
                )
            },
        )
        CardGroup {
            assistant.presetMessages.fastForEachIndexed { index, presetMessage ->
                formItem {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Select(
                            options = listOf(MessageRole.USER, MessageRole.ASSISTANT),
                            selectedOption = presetMessage.role,
                            onOptionSelected = { role ->
                                onUpdate(
                                    assistant.copy(
                                        presetMessages = assistant.presetMessages.mapIndexed { i, msg ->
                                            if (i == index) {
                                                msg.copy(role = role)
                                            } else {
                                                msg
                                            }
                                        }
                                    )
                                )
                            },
                            modifier = Modifier.width(180.dp)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = {
                                onUpdate(
                                    assistant.copy(
                                        presetMessages = assistant.presetMessages.filterIndexed { i, _ ->
                                            i != index
                                        }
                                    )
                                )
                            }
                        ) {
                            Icon(HugeIcons.Cancel01, stringResource(R.string.delete))
                        }
                    }
                    OutlinedTextField(
                        value = presetMessage.toText(),
                        onValueChange = { text ->
                            onUpdate(
                                assistant.copy(
                                    presetMessages = assistant.presetMessages.mapIndexed { i, msg ->
                                        if (i == index) {
                                            msg.copy(parts = listOf(UIMessagePart.Text(text)))
                                        } else {
                                            msg
                                        }
                                    }
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 6
                    )
                }
            }
        }

        SectionHeader(
            title = stringResource(R.string.assistant_page_regex_title),
            description = stringResource(R.string.assistant_page_regex_desc),
            action = {
                SectionAddButton(
                    onClick = {
                        onUpdate(
                            assistant.copy(
                                regexes = assistant.regexes + AssistantRegex(
                                    id = Uuid.random()
                                )
                            )
                        )
                    }
                )
            },
        )
        var expandedIds by remember { mutableStateOf(emptySet<Uuid>()) }
        ReorderableColumn(
            list = assistant.regexes,
            onSettle = { fromIndex, toIndex ->
                val regexes = assistant.regexes.toMutableList().apply {
                    add(toIndex, removeAt(fromIndex))
                }
                onUpdate(assistant.copy(regexes = regexes))
            },
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) { index, regex, isDragging ->
            key(regex.id) {
                ReorderableItem(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val expanded = regex.id in expandedIds
                    AssistantRegexCard(
                        regex = regex,
                        onUpdate = onUpdate,
                        assistant = assistant,
                        index = index,
                        shape = cardGroupItemShape(index, assistant.regexes.size),
                        expanded = expanded,
                        onExpandedChange = {
                            expandedIds = if (it) expandedIds + regex.id else expandedIds - regex.id
                        },
                        // 展开后内部是输入框，长按拖拽会与文本选择冲突
                        modifier = longPressReorder(
                            isDragging = isDragging,
                            enabled = !expanded && assistant.regexes.size > 1,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantRegexCard(
    regex: AssistantRegex,
    onUpdate: (Assistant) -> Unit,
    assistant: Assistant,
    index: Int,
    shape: Shape,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = CustomColors.listItemColors.containerColor,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onExpandedChange(!expanded) }
                    .padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val arrowRotation by animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                )
                Icon(
                    imageVector = HugeIcons.ArrowDown01,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .rotate(arrowRotation)
                )
                Text(
                    text = regex.name.ifBlank { stringResource(R.string.extension_content_unnamed) },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = regex.enabled,
                    onCheckedChange = { enabled ->
                        onUpdate(
                            assistant.copy(
                                regexes = assistant.regexes.mapIndexed { i, reg ->
                                    if (i == index) {
                                        reg.copy(enabled = enabled)
                                    } else {
                                        reg
                                    }
                                }
                            )
                        )
                    },
                    modifier = Modifier.padding(start = 8.dp)
                )
                ItemActionMenu(
                    actions = listOf(
                        ItemAction(
                            text = stringResource(R.string.delete),
                            icon = HugeIcons.Delete01,
                            destructive = true,
                            onClick = { showDeleteDialog = true },
                        ),
                    )
                )
            }

            if (expanded) {
                Column(
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = regex.name,
                        onValueChange = { name ->
                            onUpdate(
                                assistant.copy(
                                    regexes = assistant.regexes.mapIndexed { i, reg ->
                                        if (i == index) {
                                            reg.copy(name = name)
                                        } else {
                                            reg
                                        }
                                    }
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.assistant_page_regex_name)) }
                    )

                    OutlinedTextField(
                        value = regex.findRegex,
                        onValueChange = { findRegex ->
                            onUpdate(
                                assistant.copy(
                                    regexes = assistant.regexes.mapIndexed { i, reg ->
                                        if (i == index) {
                                            reg.copy(findRegex = findRegex.trim())
                                        } else {
                                            reg
                                        }
                                    }
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.assistant_page_regex_find_regex)) },
                        placeholder = { Text("e.g., \\b\\w+@\\w+\\.\\w+\\b") },
                    )

                    OutlinedTextField(
                        value = regex.replaceString,
                        onValueChange = { replaceString ->
                            onUpdate(
                                assistant.copy(
                                    regexes = assistant.regexes.mapIndexed { i, reg ->
                                        if (i == index) {
                                            reg.copy(replaceString = replaceString)
                                        } else {
                                            reg
                                        }
                                    }
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.assistant_page_regex_replace_string)) },
                        placeholder = { Text("e.g., [EMAIL]") }
                    )

                    Text(
                        text = stringResource(R.string.assistant_page_regex_affecting_scopes),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistantAffectScope.entries.forEach { scope ->
                            val selected = scope in regex.affectingScope
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val newScopes = if (selected) {
                                        regex.affectingScope - scope
                                    } else {
                                        regex.affectingScope + scope
                                    }
                                    onUpdate(
                                        assistant.copy(
                                            regexes = assistant.regexes.mapIndexed { i, reg ->
                                                if (i == index) {
                                                    reg.copy(affectingScope = newScopes)
                                                } else {
                                                    reg
                                                }
                                            }
                                        )
                                    )
                                },
                                label = {
                                    Text(scope.name.lowercase().replaceFirstChar { it.uppercase() })
                                },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = HugeIcons.Tick01,
                                            contentDescription = null,
                                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                                        )
                                    }
                                } else null,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.assistant_page_regex_visual_only),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = regex.visualOnly,
                            onCheckedChange = { visualOnly ->
                                onUpdate(
                                    assistant.copy(
                                        regexes = assistant.regexes.mapIndexed { i, reg ->
                                            if (i == index) {
                                                reg.copy(visualOnly = visualOnly)
                                            } else {
                                                reg
                                            }
                                        }
                                    )
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    RikkaConfirmDialog(
        show = showDeleteDialog,
        title = stringResource(R.string.confirm_delete),
        confirmText = stringResource(R.string.delete),
        dismissText = stringResource(R.string.cancel),
        onConfirm = {
            showDeleteDialog = false
            onUpdate(assistant.copy(regexes = assistant.regexes.filter { it.id != regex.id }))
        },
        onDismiss = { showDeleteDialog = false },
    ) {
        Text(stringResource(R.string.common_delete_confirm_message, regex.name))
    }
}

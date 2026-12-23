package me.rerere.rikkahub.ui.components.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.ai.ui.SceneEventType
import me.rerere.ai.ui.UIMessage
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Forward02
import me.rerere.hugeicons.stroke.Login03
import me.rerere.hugeicons.stroke.Logout03
import me.rerere.hugeicons.stroke.MoneyBag02
import me.rerere.hugeicons.stroke.Pause
import me.rerere.hugeicons.stroke.Pin
import me.rerere.hugeicons.stroke.Play
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.hugeicons.stroke.UserCircle
import me.rerere.hugeicons.stroke.VolumeHigh
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.SceneTimelineState
import me.rerere.rikkahub.data.ai.computeSceneTimeline
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.SceneReplyTarget
import me.rerere.rikkahub.data.model.SceneSpeakerTarget
import me.rerere.rikkahub.data.model.UserProfile
import me.rerere.rikkahub.data.model.formatUsd
import me.rerere.rikkahub.ui.pages.assistant.detail.roleplayCharacterPalette

/**
 * Modal bottom sheet for managing the live Scene Cast:
 * - See who is **In Scene Right Now** vs **Away / Outside**
 * - Inspect each character's exact **Memory Scope** (how many / which messages they heard)
 * - One-tap **Bring In**, **Leave**, **Speak As**, or **Ask to Reply**
 * - One-tap **Skip / Let Characters Talk (Auto)** or **Main Character Only**
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SceneCastSheet(
    assistant: Assistant,
    messages: List<UIMessage>,
    userProfile: UserProfile = UserProfile(),
    skipMainNext: Boolean = false,
    skippedCharacterIds: Set<kotlin.uuid.Uuid> = emptySet(),
    onToggleMainMute: () -> Unit = {},
    onToggleCharacterMute: (RoleplayCharacter) -> Unit = {},
    onToggleSkipMainNext: () -> Unit = {},
    onToggleSkipCharacterNext: (RoleplayCharacter) -> Unit = {},
    onInsertSceneEvent: (SceneEventType, RoleplayCharacter?) -> Unit,
    onSelectSpeakAs: (SceneSpeakerTarget) -> Unit,
    onSkipTurn: (SceneReplyTarget) -> Unit,
    onEditCharacter: ((RoleplayCharacter) -> Unit)? = null,
    onOpenEnvironment: (() -> Unit)? = null,
    onGiveMoney: ((RoleplayCharacter?, Boolean) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val economyOn = userProfile.enableMoneySystem && assistant.enableMoneySystem
    val timeline = remember(
        messages,
        assistant.characters,
        assistant.startingLocation,
        assistant.defaultEnvironmentNote,
        assistant.sceneLocations,
        assistant.name,
        userProfile.moneyBalance,
        userProfile.infiniteMoney,
        userProfile.preferredCallName,
        assistant.mainCharacterMoney,
    ) {
        computeSceneTimeline(
            messages = messages,
            characters = assistant.characters,
            startingLocation = assistant.startingLocation,
            defaultEnvironmentNote = assistant.defaultEnvironmentNote,
            knownLocations = assistant.sceneLocations,
            mainCharacterName = assistant.name,
            userStartingMoney = userProfile.moneyBalance,
            userInfiniteMoney = userProfile.infiniteMoney,
            userDisplayName = userProfile.preferredCallName,
            mainStartingMoney = assistant.mainCharacterMoney,
        )
    }
    val enabledChars = remember(assistant.characters) {
        assistant.characters.filter { it.enabled }
    }
    val presentChars = enabledChars.filter { timeline.isPresent(it) }
    val awayChars = enabledChars.filterNot { timeline.isPresent(it) }
    val mainName = assistant.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.scene_cast_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            )

            // Quick Skip / Advance Scene / Environment actions
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onSkipTurn(SceneReplyTarget.Auto)
                    }
                ) {
                    Icon(HugeIcons.Play, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.scene_skip_turn_auto))
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSkipTurn(SceneReplyTarget.MainOnly)
                    }
                ) {
                    Text(stringResource(R.string.scene_skip_turn_main))
                }
                if (onOpenEnvironment != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenEnvironment()
                        }
                    ) {
                        Icon(HugeIcons.Pin, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(timeline.currentEnvironment.currentLocation.ifBlank { stringResource(R.string.scene_env_button) })
                    }
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Main Character controls (Mute / Skip Next / Speak Now / Current Room)
            MainCastCard(
                name = mainName,
                location = timeline.locationOf(mainName),
                moneyText = if (economyOn) formatUsd(timeline.balanceOfMain(mainName, assistant.mainCharacterMoney)) else null,
                greedBadge = if (economyOn) assistant.mainCharacterGreed.shortBadge else null,
                isMuted = assistant.mainCharacterMuted,
                isSkippedNext = skipMainNext,
                onToggleMute = onToggleMainMute,
                onToggleSkipNext = onToggleSkipMainNext,
                onSpeakNow = {
                    onDismiss()
                    onSkipTurn(SceneReplyTarget.MainOnly)
                },
                onSpeakAs = {
                    onSelectSpeakAs(SceneSpeakerTarget.MainCharacter)
                    onDismiss()
                },
                onGiveMoney = onGiveMoney?.let { give ->
                    {
                        onDismiss()
                        give(null, true)
                    }
                },
            )

            if (enabledChars.isEmpty()) {
                Text(
                    text = "No side characters added yet. Add them in Assistant → Prompt tab, or turn on Auto-Generate Characters so the AI introduces them automatically!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            if (presentChars.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.scene_cast_in_scene),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.primary,
                )
                presentChars.forEach { ch ->
                    SceneCastCharacterCard(
                        character = ch,
                        timeline = timeline,
                        isPresent = true,
                        showMoney = economyOn,
                        isSkippedNext = ch.id in skippedCharacterIds,
                        onGiveMoney = onGiveMoney?.let { give ->
                            {
                                onDismiss()
                                give(ch, false)
                            }
                        },
                        onTogglePresence = {
                            onInsertSceneEvent(SceneEventType.LEAVE, ch)
                        },
                        onToggleMute = { onToggleCharacterMute(ch) },
                        onToggleSkipNext = { onToggleSkipCharacterNext(ch) },
                        onSpeakAs = {
                            onSelectSpeakAs(SceneSpeakerTarget.Character(ch))
                            onDismiss()
                        },
                        onAskReply = {
                            onDismiss()
                            onSkipTurn(SceneReplyTarget.SpecificCharacter(ch.id))
                        },
                        onEditProfile = onEditCharacter?.let { edit ->
                            {
                                onDismiss()
                                edit(ch)
                            }
                        },
                    )
                }
            }

            if (awayChars.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.scene_cast_away),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurfaceVariant,
                )
                awayChars.forEach { ch ->
                    SceneCastCharacterCard(
                        character = ch,
                        timeline = timeline,
                        isPresent = false,
                        showMoney = economyOn,
                        isSkippedNext = ch.id in skippedCharacterIds,
                        onGiveMoney = onGiveMoney?.let { give ->
                            {
                                onDismiss()
                                give(ch, false)
                            }
                        },
                        onTogglePresence = {
                            onInsertSceneEvent(SceneEventType.JOIN, ch)
                        },
                        onToggleMute = { onToggleCharacterMute(ch) },
                        onToggleSkipNext = { onToggleSkipCharacterNext(ch) },
                        onSpeakAs = {
                            onSelectSpeakAs(SceneSpeakerTarget.Character(ch))
                            onDismiss()
                        },
                        onAskReply = {
                            onDismiss()
                            onSkipTurn(SceneReplyTarget.SpecificCharacter(ch.id))
                        },
                        onEditProfile = onEditCharacter?.let { edit ->
                            {
                                onDismiss()
                                edit(ch)
                            }
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainCastCard(
    name: String,
    location: String,
    moneyText: String? = null,
    greedBadge: String? = null,
    isMuted: Boolean,
    isSkippedNext: Boolean,
    onToggleMute: () -> Unit,
    onToggleSkipNext: () -> Unit,
    onSpeakNow: () -> Unit,
    onSpeakAs: () -> Unit,
    onGiveMoney: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.primaryContainer.copy(alpha = if (isMuted) 0.25f else 0.45f),
        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(cs.primary.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "M",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.primary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "$name (Main)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        if (isMuted) {
                            StatusBadge(stringResource(R.string.scene_cast_muted_badge), cs.error)
                        }
                        if (isSkippedNext) {
                            StatusBadge(stringResource(R.string.scene_cast_skipped_badge), cs.tertiary)
                        }
                        if (!moneyText.isNullOrBlank()) {
                            StatusBadge(moneyText, Color(0xFF2E7D32))
                        }
                        if (!greedBadge.isNullOrBlank()) {
                            StatusBadge(greedBadge, cs.secondary)
                        }
                    }
                    Text(
                        text = buildString {
                            append("Always in scene · hears everything")
                            if (location.isNotBlank()) append(" · At $location")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AssistChip(
                    onClick = onToggleMute,
                    label = { Text(stringResource(if (isMuted) R.string.scene_cast_unmute else R.string.scene_cast_mute)) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isMuted) HugeIcons.VolumeHigh else HugeIcons.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                )
                AssistChip(
                    onClick = onToggleSkipNext,
                    label = { Text(if (isSkippedNext) "Unskip" else stringResource(R.string.scene_cast_skip_next)) },
                    leadingIcon = {
                        Icon(HugeIcons.Forward02, null, modifier = Modifier.size(14.dp))
                    },
                )
                AssistChip(
                    onClick = onSpeakNow,
                    label = { Text(stringResource(R.string.scene_cast_speak_now)) },
                    leadingIcon = {
                        Icon(HugeIcons.Play, null, modifier = Modifier.size(14.dp))
                    },
                )
                AssistChip(
                    onClick = onSpeakAs,
                    label = { Text(stringResource(R.string.scene_cast_speak_as)) },
                    leadingIcon = {
                        Icon(HugeIcons.UserCircle, null, modifier = Modifier.size(14.dp))
                    },
                )
                if (onGiveMoney != null) {
                    AssistChip(
                        onClick = onGiveMoney,
                        label = { Text("Give $") },
                        leadingIcon = {
                            Icon(HugeIcons.MoneyBag02, null, modifier = Modifier.size(14.dp), tint = Color(0xFF2E7D32))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(text: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.16f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = tint,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SceneCastCharacterCard(
    character: RoleplayCharacter,
    timeline: SceneTimelineState,
    isPresent: Boolean,
    showMoney: Boolean = false,
    isSkippedNext: Boolean = false,
    onTogglePresence: () -> Unit,
    onToggleMute: () -> Unit = {},
    onToggleSkipNext: () -> Unit = {},
    onSpeakAs: () -> Unit,
    onAskReply: () -> Unit,
    onEditProfile: (() -> Unit)? = null,
    onGiveMoney: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val pal = roleplayCharacterPalette(character.accentColorIndex, cs)
    val heardCount = timeline.heardCount(character)
    val rangesText = timeline.formatHeardRanges(character)
    val charLocation = timeline.locationOf(character)
    val inDifferentRoom = charLocation.isNotBlank() && !timeline.isInCurrentRoom(character)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = pal.container.copy(alpha = if (isPresent && !character.isMuted) 0.85f else 0.42f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isPresent) pal.accent.copy(alpha = if (character.isMuted) 0.25f else 0.45f) else cs.outlineVariant.copy(alpha = 0.4f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(pal.accent.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = character.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = pal.accent,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            character.isMuted -> cs.error
                                            isPresent -> Color(0xFF34A853)
                                            else -> cs.outline
                                        }
                                    ),
                            )
                            Text(
                                text = character.displayLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (character.isMuted) {
                            StatusBadge(stringResource(R.string.scene_cast_muted_badge), cs.error)
                        }
                        if (isSkippedNext) {
                            StatusBadge(stringResource(R.string.scene_cast_skipped_badge), cs.tertiary)
                        }
                        if (charLocation.isNotBlank()) {
                            StatusBadge(
                                text = charLocation,
                                tint = if (inDifferentRoom) cs.secondary else pal.accent,
                            )
                        }
                        if (showMoney) {
                            StatusBadge(
                                text = formatUsd(timeline.balanceOf(character)),
                                tint = Color(0xFF2E7D32),
                            )
                            StatusBadge(
                                text = character.greedLevel.shortBadge,
                                tint = cs.tertiary,
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            if (heardCount > 0) {
                                append("${stringResource(R.string.scene_cast_heard_count, heardCount)} ($rangesText)")
                            } else {
                                append(stringResource(R.string.scene_cast_unaware_note))
                            }
                            if (character.isMuted) append(" · Still listens, stays quiet")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AssistChip(
                    onClick = onTogglePresence,
                    label = {
                        Text(
                            stringResource(
                                if (isPresent) R.string.scene_cast_make_leave else R.string.scene_cast_bring_in
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isPresent) HugeIcons.Logout03 else HugeIcons.Login03,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                )
                AssistChip(
                    onClick = onToggleMute,
                    label = {
                        Text(stringResource(if (character.isMuted) R.string.scene_cast_unmute else R.string.scene_cast_mute))
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (character.isMuted) HugeIcons.VolumeHigh else HugeIcons.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                )
                if (isPresent) {
                    AssistChip(
                        onClick = onToggleSkipNext,
                        label = { Text(if (isSkippedNext) "Unskip" else stringResource(R.string.scene_cast_skip_next)) },
                        leadingIcon = {
                            Icon(HugeIcons.Forward02, null, modifier = Modifier.size(14.dp))
                        },
                    )
                }
                AssistChip(
                    onClick = onAskReply,
                    label = { Text(stringResource(R.string.scene_cast_speak_now)) },
                    leadingIcon = {
                        Icon(HugeIcons.Play, null, modifier = Modifier.size(14.dp))
                    },
                )
                AssistChip(
                    onClick = onSpeakAs,
                    label = { Text(stringResource(R.string.scene_cast_speak_as)) },
                    leadingIcon = {
                        Icon(HugeIcons.UserCircle, null, modifier = Modifier.size(14.dp))
                    },
                )
                if (onEditProfile != null) {
                    AssistChip(
                        onClick = onEditProfile,
                        label = { Text("Profile / AI / Memory") },
                    )
                }
                if (onGiveMoney != null) {
                    AssistChip(
                        onClick = onGiveMoney,
                        label = { Text("Give $") },
                        leadingIcon = {
                            Icon(HugeIcons.MoneyBag02, null, modifier = Modifier.size(14.dp), tint = Color(0xFF2E7D32))
                        },
                    )
                }
            }
        }
    }
}

/**
 * Picker sheet letting the user choose who they are speaking as in the chat input bar:
 * You, Main Character, any created/auto-generated Side Character, or Narrator.
 * Includes the `Auto-reply after send` toggle so users can chain multiple characters before AI answers.
 */
@Composable
fun SpeakAsPickerSheet(
    assistant: Assistant,
    messages: List<UIMessage>,
    currentSpeaker: SceneSpeakerTarget,
    autoReply: Boolean,
    onAutoReplyChange: (Boolean) -> Unit,
    onSelect: (SceneSpeakerTarget) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val timeline = remember(messages, assistant.characters) {
        computeSceneTimeline(messages, assistant.characters)
    }
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Speak As Character",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            )

            // Auto-reply toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onAutoReplyChange(!autoReply) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.scene_speak_as_auto_reply),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        )
                        Text(
                            text = stringResource(R.string.scene_speak_as_auto_reply_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Switch(checked = autoReply, onCheckedChange = onAutoReplyChange)
                }
            }

            SpeakAsRow(
                label = stringResource(R.string.scene_speak_as_you),
                subtitle = "Normal user message",
                badge = null,
                accentColor = cs.primary,
                selected = currentSpeaker is SceneSpeakerTarget.User,
                onClick = {
                    onSelect(SceneSpeakerTarget.User)
                    onDismiss()
                },
            )

            val mainName = assistant.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }
            SpeakAsRow(
                label = mainName,
                subtitle = "Main Character · Other present characters will reply",
                badge = "Main",
                accentColor = cs.tertiary,
                selected = currentSpeaker is SceneSpeakerTarget.MainCharacter,
                onClick = {
                    onSelect(SceneSpeakerTarget.MainCharacter)
                    onDismiss()
                },
            )

            assistant.characters.filter { it.enabled }.forEach { ch ->
                val pal = roleplayCharacterPalette(ch.accentColorIndex, cs)
                val isPresent = timeline.isPresent(ch)
                val selected = (currentSpeaker as? SceneSpeakerTarget.Character)?.character?.id == ch.id
                SpeakAsRow(
                    label = ch.displayLabel,
                    subtitle = if (isPresent) {
                        "In scene · Main & other characters will answer"
                    } else {
                        "Away · Auto-enters scene when you send"
                    },
                    badge = if (isPresent) null else stringResource(R.string.scene_speak_as_will_enter),
                    accentColor = pal.accent,
                    selected = selected,
                    onClick = {
                        onSelect(SceneSpeakerTarget.Character(ch))
                        onDismiss()
                    },
                )
            }

            SpeakAsRow(
                label = stringResource(R.string.scene_speak_as_narrator),
                subtitle = "Insert a scene event or time jump",
                badge = null,
                accentColor = cs.secondary,
                selected = currentSpeaker is SceneSpeakerTarget.Narrator,
                onClick = {
                    onSelect(SceneSpeakerTarget.Narrator)
                    onDismiss()
                },
            )
        }
    }
}

@Composable
private fun SpeakAsRow(
    label: String,
    subtitle: String,
    badge: String?,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accentColor.copy(alpha = 0.14f) else cs.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 0.5.dp,
            color = if (selected) accentColor.copy(alpha = 0.65f) else cs.outlineVariant.copy(alpha = 0.4f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (badge == null && label == "Narrator") HugeIcons.Sparkles else HugeIcons.UserCircle,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = accentColor,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!badge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accentColor.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = HugeIcons.Tick01,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = accentColor,
                )
            }
        }
    }
}

/**
 * Fast, dedicated multi-select sheet letting the user bring ANY character(s) **Come In**
 * (with optional immediate entrance line) or send ANY present character(s) **Come Out / Leave**
 * (with optional goodbye first) right from the chat bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScenePresenceSheet(
    assistant: Assistant,
    messages: List<UIMessage>,
    onBringIn: (characters: List<RoleplayCharacter>, speakAfter: Boolean) -> Unit,
    onBringToLockedDoor: ((characters: List<RoleplayCharacter>, unlockAndEnter: Boolean, speakAfter: Boolean) -> Unit)? = null,
    onSendOut: (characters: List<RoleplayCharacter>, sayGoodbyeFirst: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val timeline = remember(
        messages,
        assistant.characters,
        assistant.startingLocation,
        assistant.sceneLocations,
        assistant.name,
    ) {
        computeSceneTimeline(
            messages = messages,
            characters = assistant.characters,
            startingLocation = assistant.startingLocation,
            defaultEnvironmentNote = assistant.defaultEnvironmentNote,
            knownLocations = assistant.sceneLocations,
            mainCharacterName = assistant.name,
        )
    }
    val roomIsLocked = timeline.currentEnvironment.isRoomLocked()
    val currentRoomLabel = timeline.currentEnvironment.currentLocation.ifBlank { "Current Room" }
    val enabledChars = remember(assistant.characters) {
        assistant.characters.filter { it.enabled }
    }
    val presentChars = enabledChars.filter { timeline.isPresent(it) }
    val awayChars = enabledChars.filterNot { timeline.isPresent(it) }

    var selectedToJoin by remember { mutableStateOf(emptySet<kotlin.uuid.Uuid>()) }
    var selectedToLeave by remember { mutableStateOf(emptySet<kotlin.uuid.Uuid>()) }

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.scene_in_out_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            )

            if (roomIsLocked) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFD32F2F).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color(0xFFD32F2F).copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "🔒 $currentRoomLabel Door is Locked from Inside",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFFD32F2F),
                        )
                        Text(
                            text = "Incoming characters cannot walk straight in—send them to knock & react outside the locked door, or unlock the door to let them in.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }

            if (enabledChars.isEmpty()) {
                Text(
                    text = "No characters yet. Add characters in Assistant → Prompt tab first, or enable Auto-Generate Characters.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            }

            // COME IN section (away characters)
            if (awayChars.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.scene_cast_away),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.primary,
                )
                awayChars.forEach { ch ->
                    val pal = roleplayCharacterPalette(ch.accentColorIndex, cs)
                    val checked = ch.id in selectedToJoin
                    SpeakAsRow(
                        label = ch.displayLabel,
                        subtitle = ch.relationship.ifBlank { "Tap to select & bring into chat" },
                        badge = if (checked) "In" else null,
                        accentColor = pal.accent,
                        selected = checked,
                        onClick = {
                            selectedToJoin = if (checked) selectedToJoin - ch.id else selectedToJoin + ch.id
                        },
                    )
                }
                val chosenJoin = awayChars.filter { it.id in selectedToJoin }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (roomIsLocked && onBringToLockedDoor != null) {
                        FilledTonalButton(
                            enabled = chosenJoin.isNotEmpty(),
                            onClick = {
                                onDismiss()
                                onBringToLockedDoor(chosenJoin, false, true)
                            },
                        ) {
                            Text("🚪 Knock Outside Locked Door (${chosenJoin.size})")
                        }
                        OutlinedButton(
                            enabled = chosenJoin.isNotEmpty(),
                            onClick = {
                                onDismiss()
                                onBringToLockedDoor(chosenJoin, true, true)
                            },
                        ) {
                            Text("🔓 Unlock & Let In (${chosenJoin.size})")
                        }
                    } else {
                        FilledTonalButton(
                            enabled = chosenJoin.isNotEmpty(),
                            onClick = {
                                onDismiss()
                                onBringIn(chosenJoin, true)
                            },
                        ) {
                            Icon(HugeIcons.Login03, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.scene_in_out_bring_in_speak, chosenJoin.size))
                        }
                        OutlinedButton(
                            enabled = chosenJoin.isNotEmpty(),
                            onClick = {
                                onDismiss()
                                onBringIn(chosenJoin, false)
                            },
                        ) {
                            Text(stringResource(R.string.scene_in_out_bring_in_action, chosenJoin.size))
                        }
                    }
                }
            }

            if (awayChars.isNotEmpty() && presentChars.isNotEmpty()) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
            }

            // COME OUT section (present characters)
            if (presentChars.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.scene_cast_in_scene),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.secondary,
                )
                presentChars.forEach { ch ->
                    val pal = roleplayCharacterPalette(ch.accentColorIndex, cs)
                    val checked = ch.id in selectedToLeave
                    SpeakAsRow(
                        label = ch.displayLabel,
                        subtitle = stringResource(R.string.scene_cast_heard_count, timeline.heardCount(ch)),
                        badge = if (checked) "Out" else null,
                        accentColor = pal.accent,
                        selected = checked,
                        onClick = {
                            selectedToLeave = if (checked) selectedToLeave - ch.id else selectedToLeave + ch.id
                        },
                    )
                }
                val chosenLeave = presentChars.filter { it.id in selectedToLeave }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilledTonalButton(
                        enabled = chosenLeave.isNotEmpty(),
                        onClick = {
                            onDismiss()
                            onSendOut(chosenLeave, false)
                        },
                    ) {
                        Icon(HugeIcons.Logout03, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.scene_in_out_leave_action, chosenLeave.size))
                    }
                    OutlinedButton(
                        enabled = chosenLeave.isNotEmpty(),
                        onClick = {
                            onDismiss()
                            onSendOut(chosenLeave, true)
                        },
                    ) {
                        Text(stringResource(R.string.scene_in_out_leave_bye, chosenLeave.size))
                    }
                }
            }
        }
    }
}

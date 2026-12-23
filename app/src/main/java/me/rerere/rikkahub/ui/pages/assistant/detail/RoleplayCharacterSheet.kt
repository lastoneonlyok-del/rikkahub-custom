package me.rerere.rikkahub.ui.pages.assistant.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.ai.provider.ModelType
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.Brain02
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.model.ROLEPLAY_CHARACTER_ACCENT_COUNT
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.repository.MemoryRepository
import org.koin.compose.koinInject
import kotlin.uuid.Uuid

data class CharacterAccentPalette(
    val container: Color,
    val content: Color,
    val accent: Color,
)

/**
 * Six harmonious, theme-aware accent palettes for side characters so every character's
 * bubble, border stripe, avatar, and card remain visually distinct from both User and Main Character.
 */
fun roleplayCharacterPalette(index: Int, cs: ColorScheme): CharacterAccentPalette {
    val safe = ((index % ROLEPLAY_CHARACTER_ACCENT_COUNT) + ROLEPLAY_CHARACTER_ACCENT_COUNT) % ROLEPLAY_CHARACTER_ACCENT_COUNT
    return when (safe) {
        0 -> CharacterAccentPalette(
            container = lerp(cs.secondaryContainer, cs.surfaceContainerHigh, 0.25f),
            content = cs.onSecondaryContainer,
            accent = cs.secondary,
        )
        1 -> CharacterAccentPalette(
            container = lerp(cs.tertiaryContainer, cs.surfaceContainerHigh, 0.20f),
            content = cs.onTertiaryContainer,
            accent = cs.tertiary,
        )
        2 -> {
            val rose = Color(0xFFD16D82)
            CharacterAccentPalette(
                container = lerp(cs.surfaceContainerHigh, rose, 0.20f),
                content = cs.onSurface,
                accent = rose,
            )
        }
        3 -> {
            val teal = Color(0xFF3A9D8F)
            CharacterAccentPalette(
                container = lerp(cs.surfaceContainerHigh, teal, 0.20f),
                content = cs.onSurface,
                accent = teal,
            )
        }
        4 -> {
            val amber = Color(0xFFD4943A)
            CharacterAccentPalette(
                container = lerp(cs.surfaceContainerHigh, amber, 0.22f),
                content = cs.onSurface,
                accent = amber,
            )
        }
        else -> {
            val indigo = Color(0xFF6B7FD7)
            CharacterAccentPalette(
                container = lerp(cs.surfaceContainerHigh, indigo, 0.20f),
                content = cs.onSurface,
                accent = indigo,
            )
        }
    }
}

/**
 * Full Character Profile Editor Sheet:
 * - Name, Age, Relationship, Accent Color
 * - Character Prompt / Personality / Speech Style
 * - **Separate AI Model selector** (`Default` = same as Main Character, or pick ANY model in Settings!)
 * - **Private Character Memory** (isolated per-character persistent memory stored in [MemoryRepository])
 * - **Enable Inner Thoughts** toggle
 * - Entry Condition, Leave Condition, Allow Auto-Enter toggle
 */
@Composable
fun RoleplayCharacterEditorSheet(
    initial: RoleplayCharacter,
    isNew: Boolean,
    settings: Settings? = null,
    onGenerateMemory: (suspend (RoleplayCharacter) -> Result<String>)? = null,
    onSave: (RoleplayCharacter) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val memoryRepository: MemoryRepository = koinInject()
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var age by remember(initial.id) { mutableStateOf(initial.age) }
    var relationship by remember(initial.id) { mutableStateOf(initial.relationship) }
    var prompt by remember(initial.id) { mutableStateOf(initial.prompt) }
    var entryCondition by remember(initial.id) { mutableStateOf(initial.entryCondition) }
    var leaveCondition by remember(initial.id) { mutableStateOf(initial.leaveCondition) }
    var accentIndex by remember(initial.id) { mutableIntStateOf(initial.accentColorIndex) }
    var allowAutoEnter by remember(initial.id) { mutableStateOf(initial.allowAutoEnter) }
    var isMuted by remember(initial.id) { mutableStateOf(initial.isMuted) }
    var homeLocation by remember(initial.id) { mutableStateOf(initial.homeLocation) }
    var moneyText by remember(initial.id) {
        mutableStateOf(
            if (initial.moneyBalance % 1.0 == 0.0) initial.moneyBalance.toLong().toString()
            else initial.moneyBalance.toString()
        )
    }
    var greedLevel by remember(initial.id) { mutableStateOf(initial.greedLevel) }
    var moneyNote by remember(initial.id) { mutableStateOf(initial.moneyNote) }
    var selectedModelId by remember(initial.id) { mutableStateOf<Uuid?>(initial.modelId) }
    var enableMemory by remember(initial.id) { mutableStateOf(initial.enableMemory) }
    var enableInnerThoughts by remember(initial.id) { mutableStateOf(initial.enableInnerThoughts) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }

    // Private character memory loaded directly from MemoryRepository
    val memoryFiles by memoryRepository.getFilesFlow(initial.memoryKey).collectAsState(initial = emptyList())
    var memoryDraft by remember(initial.id) { mutableStateOf("") }
    var memoryLoaded by remember(initial.id) { mutableStateOf(false) }
    var generatingMemory by remember { mutableStateOf(false) }
    var memoryStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(memoryFiles, memoryLoaded) {
        if (!memoryLoaded && memoryFiles.isNotEmpty()) {
            memoryDraft = memoryFiles.firstOrNull { it.path == "/memory.md" }?.body
                ?: memoryFiles.first().body
            memoryLoaded = true
        }
    }

    val availableModels = remember(settings?.providers) {
        settings?.providers
            ?.filter { it.enabled }
            ?.flatMap { provider ->
                provider.models
                    .filter { it.type == ModelType.CHAT }
                    .map { model -> model to provider.name }
            }
            .orEmpty()
    }
    val selectedModelLabel = remember(selectedModelId, availableModels) {
        if (selectedModelId == null) {
            "Default (Same as Main Character)"
        } else {
            availableModels.firstOrNull { it.first.id == selectedModelId }
                ?.let { "${it.first.displayName} (${it.second})" }
                ?: "Default (Model not found)"
        }
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isNew) {
                        stringResource(R.string.assistant_page_character_add)
                    } else {
                        stringResource(R.string.assistant_page_character_edit)
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                if (onDelete != null && !isNew) {
                    TextButton(onClick = onDelete) {
                        Icon(
                            imageVector = HugeIcons.Delete01,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = colorScheme.error,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.delete),
                            color = colorScheme.error,
                        )
                    }
                }
            }

            // Name & Age row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.assistant_page_character_name)) },
                    placeholder = { Text("e.g. Father, Sarah") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = age,
                    onValueChange = { age = it },
                    label = { Text(stringResource(R.string.assistant_page_character_age)) },
                    placeholder = { Text("48") },
                    singleLine = true,
                    modifier = Modifier.width(96.dp),
                )
            }

            OutlinedTextField(
                value = relationship,
                onValueChange = { relationship = it },
                label = { Text(stringResource(R.string.assistant_page_character_relationship)) },
                placeholder = { Text("e.g. Main character's father, Best friend") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Separate AI Model Picker per character
            if (availableModels.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.assistant_page_character_ai_model),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { modelDropdownExpanded = true },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = HugeIcons.Sparkles,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = colorScheme.primary,
                                )
                                Text(
                                    text = selectedModelLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = HugeIcons.ArrowDown01,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = modelDropdownExpanded,
                            onDismissRequest = { modelDropdownExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Default (Same as Main Character)") },
                                onClick = {
                                    selectedModelId = null
                                    modelDropdownExpanded = false
                                },
                                trailingIcon = if (selectedModelId == null) {
                                    { Icon(HugeIcons.Tick01, null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                            availableModels.forEach { (model, providerName) ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(model.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                providerName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedModelId = model.id
                                        modelDropdownExpanded = false
                                    },
                                    trailingIcon = if (selectedModelId == model.id) {
                                        { Icon(HugeIcons.Tick01, null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                )
                            }
                        }
                    }
                }
            }

            // Accent color picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.assistant_page_character_color),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(ROLEPLAY_CHARACTER_ACCENT_COUNT) { idx ->
                        val pal = roleplayCharacterPalette(idx, colorScheme)
                        val selected = accentIndex == idx
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(pal.accent.copy(alpha = 0.85f))
                                .border(
                                    border = BorderStroke(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) colorScheme.onSurface else Color.Transparent,
                                    ),
                                    shape = CircleShape,
                                )
                                .clickable { accentIndex = idx },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = HugeIcons.Tick01,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text(stringResource(R.string.assistant_page_character_prompt)) },
                placeholder = { Text("Personality, tone, way of speaking, backstory, rules, secrets…") },
                minLines = 3,
                maxLines = 7,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = entryCondition,
                onValueChange = { entryCondition = it },
                label = { Text(stringResource(R.string.assistant_page_character_entry_condition)) },
                placeholder = { Text("e.g. When home, late night, or tension comes up — or anytime naturally") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = leaveCondition,
                onValueChange = { leaveCondition = it },
                label = { Text(stringResource(R.string.assistant_page_character_leave_condition)) },
                placeholder = { Text("e.g. After checking in, receiving a call, or heading to work") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            // Toggles: Inner Thoughts & Auto Enter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { enableInnerThoughts = !enableInnerThoughts }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.assistant_page_character_inner_thoughts),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    )
                    Text(
                        text = stringResource(R.string.assistant_page_character_inner_thoughts_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enableInnerThoughts, onCheckedChange = { enableInnerThoughts = it })
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { allowAutoEnter = !allowAutoEnter }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.assistant_page_character_allow_auto_enter),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    )
                    Text(
                        text = stringResource(R.string.assistant_page_character_allow_auto_enter_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = allowAutoEnter, onCheckedChange = { allowAutoEnter = it })
            }

            // Mute toggle & Default Room
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isMuted = !isMuted }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mute Character (Silent Listener)",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    )
                    Text(
                        text = "Still stays in the scene and hears everything, but stays quiet during auto turns.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = isMuted, onCheckedChange = { isMuted = it })
            }

            OutlinedTextField(
                value = homeLocation,
                onValueChange = { homeLocation = it },
                label = { Text("Default Starting Room / Location") },
                placeholder = { Text("e.g., Rida's Room, Front Door, Inside House") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Money & Greed section
            Text(
                text = "Money & Greed ($)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            OutlinedTextField(
                value = moneyText,
                onValueChange = { moneyText = it },
                label = { Text("Starting Money (USD $)") },
                prefix = { Text("$") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Money Attitude / Greed Level", style = MaterialTheme.typography.labelMedium)
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                me.rerere.rikkahub.data.model.MoneyGreedLevel.entries.forEach { level ->
                    androidx.compose.material3.FilterChip(
                        selected = greedLevel == level,
                        onClick = { greedLevel = level },
                        label = { Text(level.shortBadge) },
                    )
                }
            }
            Text(
                text = greedLevel.ruleText,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = moneyNote,
                onValueChange = { moneyNote = it },
                label = { Text("Money Habits, Desires & What They'd Do for Cash") },
                placeholder = { Text("e.g., Loves luxury gifts, owes rent, easily tempted by big cash") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Private Character Memory section
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { enableMemory = !enableMemory }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = HugeIcons.Brain02,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.assistant_page_character_memory),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    )
                    Text(
                        text = stringResource(R.string.assistant_page_character_memory_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = enableMemory, onCheckedChange = { enableMemory = it })
            }

            if (enableMemory && !isNew) {
                OutlinedTextField(
                    value = memoryDraft,
                    onValueChange = { memoryDraft = it },
                    label = { Text("Saved Private Memories") },
                    placeholder = { Text("- Facts, impressions, promises, and feelings this character remembers…") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (memoryStatus != null) {
                        Text(
                            text = memoryStatus!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (onGenerateMemory != null) {
                        OutlinedButton(
                            enabled = !generatingMemory,
                            onClick = {
                                generatingMemory = true
                                memoryStatus = "Updating memory…"
                                scope.launch {
                                    onGenerateMemory(
                                        initial.copy(
                                            name = name.trim(),
                                            age = age.trim(),
                                            relationship = relationship.trim(),
                                            prompt = prompt.trim(),
                                            modelId = selectedModelId,
                                        )
                                    ).onSuccess { text ->
                                        memoryDraft = text
                                        memoryStatus = "Memory updated!"
                                    }.onFailure { err ->
                                        memoryStatus = err.message ?: "Failed to update memory"
                                    }
                                    generatingMemory = false
                                }
                            },
                        ) {
                            Text(if (generatingMemory) "Updating…" else "Update from Chat")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                OutlinedButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val savedChar = initial.copy(
                            name = name.trim(),
                            age = age.trim(),
                            relationship = relationship.trim(),
                            prompt = prompt.trim(),
                            entryCondition = entryCondition.trim(),
                            leaveCondition = leaveCondition.trim(),
                            accentColorIndex = accentIndex,
                            allowAutoEnter = allowAutoEnter,
                            isMuted = isMuted,
                            homeLocation = homeLocation.trim(),
                            moneyBalance = me.rerere.rikkahub.data.model.parseUsdInput(moneyText) ?: initial.moneyBalance,
                            greedLevel = greedLevel,
                            moneyNote = moneyNote.trim(),
                            modelId = selectedModelId,
                            enableMemory = enableMemory,
                            enableInnerThoughts = enableInnerThoughts,
                        )
                        if (!isNew && enableMemory) {
                            scope.launch {
                                if (memoryDraft.isBlank()) {
                                    memoryRepository.deleteFile(savedChar.memoryKey, "/memory.md", null)
                                } else {
                                    memoryRepository.writeFile(
                                        assistantId = savedChar.memoryKey,
                                        path = "/memory.md",
                                        content = "---\ntitle: ${savedChar.name}'s Memory\ndescription: Private witnessed memories for ${savedChar.name}\n---\n${memoryDraft.trim()}",
                                        ifVersion = null,
                                    )
                                }
                            }
                        }
                        onSave(savedChar)
                    },
                ) {
                    Text(stringResource(R.string.chat_page_save))
                }
            }
        }
    }
}

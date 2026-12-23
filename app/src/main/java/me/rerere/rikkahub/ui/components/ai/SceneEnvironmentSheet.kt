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
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.ai.ui.UIMessage
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Earth
import me.rerere.hugeicons.stroke.Eye
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.Pin
import me.rerere.hugeicons.stroke.Route01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.computeSceneTimeline
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.LocationPrivacy
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.SceneLocation
import me.rerere.rikkahub.data.model.defaultHomeLocations
import me.rerere.rikkahub.ui.pages.assistant.detail.roleplayCharacterPalette
import kotlin.uuid.Uuid

private sealed interface EnvMoveTarget {
    data object AllTogether : EnvMoveTarget
    data object JustMe : EnvMoveTarget
    data object MainCharacter : EnvMoveTarget
    data class SideCharacter(val character: RoleplayCharacter) : EnvMoveTarget
}

private val TIME_PRESETS = listOf("Morning", "Afternoon", "Evening", "Night", "Late Night")
private val DOOR_PRESETS = listOf("Open", "Slightly Open", "Closed", "Locked")
private val WEATHER_PRESETS = listOf("Clear", "Cloudy", "Rainy", "Windy", "Storm", "Hot", "Cold")
private val ATMOSPHERE_PRESETS = listOf("Quiet", "Cozy", "Tense", "Lively", "Eerie", "Warm", "Private")

/**
 * Dedicated non-intrusive bottom sheet for managing the live **Environment, Surroundings & Real Room Map**:
 * - Shows your exact current room, lighting, time, door state, privacy rule, ambient sounds, and who is in each room
 * - Lets you move yourself, everyone together, or ANY specific character to any room (Front Door, Inside House,
 *   My Room, Rida's Room, Bathroom, Hallway, Kitchen, Outside, or custom rooms)
 * - Lets you add, edit, delete custom locations or load the one-tap Home preset pack
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SceneEnvironmentSheet(
    assistant: Assistant,
    messages: List<UIMessage>,
    onUpdateAssistant: (Assistant) -> Unit,
    onToggleDoorLock: ((roomName: String, locked: Boolean) -> Unit)? = null,
    onApplyEnvironment: (
        locationName: String,
        movedCharacter: RoleplayCharacter?,
        movedMainCharacter: Boolean,
        moveWithCast: Boolean,
        locationDetails: String,
        timeOfDay: String,
        lighting: String,
        weather: String,
        atmosphere: String,
        ambientSounds: String,
        doorState: String,
        description: String,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val timeline = remember(
        messages,
        assistant.characters,
        assistant.startingLocation,
        assistant.defaultEnvironmentNote,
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
    val env = timeline.currentEnvironment
    val locations = assistant.sceneLocations
    val mainName = assistant.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }
    val enabledChars = assistant.characters.filter { it.enabled }

    var moveTarget by remember { mutableStateOf<EnvMoveTarget>(EnvMoveTarget.AllTogether) }
    var selectedLocation by remember { mutableStateOf(env.currentLocation) }
    var timeOfDay by remember { mutableStateOf(env.timeOfDay) }
    var doorState by remember { mutableStateOf(env.doorState) }
    var weather by remember { mutableStateOf(env.weather) }
    var lighting by remember { mutableStateOf(env.lighting) }
    var atmosphere by remember { mutableStateOf(env.atmosphere) }
    var ambientSounds by remember { mutableStateOf(env.ambientSounds) }
    var locationDetails by remember { mutableStateOf(env.description) }
    var actionNote by remember { mutableStateOf("") }

    var editingLocation by remember { mutableStateOf<SceneLocation?>(null) }
    var isNewLocation by remember { mutableStateOf(false) }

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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(HugeIcons.Earth, null, tint = cs.primary, modifier = Modifier.size(22.dp))
                    Text(
                        text = stringResource(R.string.scene_env_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
                if (locations.isEmpty()) {
                    TextButton(
                        onClick = {
                            val defaults = defaultHomeLocations()
                            onUpdateAssistant(
                                assistant.copy(
                                    sceneLocations = defaults,
                                    startingLocation = assistant.startingLocation.ifBlank { "Inside House" },
                                )
                            )
                            if (selectedLocation.isBlank()) selectedLocation = "Inside House"
                        }
                    ) {
                        Text(stringResource(R.string.scene_env_load_home_preset))
                    }
                }
            }

            // Live current snapshot + real character positions
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.tertiaryContainer.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, cs.tertiary.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(HugeIcons.Pin, null, tint = cs.tertiary, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (env.currentLocation.isNotBlank()) {
                                "Right Now: ${env.currentLocation}"
                            } else {
                                "No starting location set yet"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSurface,
                        )
                    }
                    val activeLocDef = locations.firstOrNull {
                        env.currentLocation.isNotBlank() && it.name.equals(env.currentLocation, ignoreCase = true)
                    }
                    if (activeLocDef != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(HugeIcons.Eye, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(13.dp))
                            Text(
                                text = "${activeLocDef.soundPrivacy.label} · ${activeLocDef.category}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                    val summaryBits = listOf(
                        env.timeOfDay,
                        env.weather,
                        env.lighting,
                        env.doorState.takeIf { it.isNotBlank() }?.let { "Door: $it" }.orEmpty(),
                        env.atmosphere,
                    ).filter { it.isNotBlank() }
                    if (summaryBits.isNotEmpty()) {
                        Text(
                            text = summaryBits.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    // Character room badges
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (env.currentLocation.isNotBlank()) {
                            PositionPill("You", env.currentLocation, cs.primary)
                        }
                        if (assistant.enableMultiCharacter) {
                            val mainLoc = timeline.locationOf(mainName).ifBlank { "Unset" }
                            PositionPill(mainName, mainLoc, cs.tertiary)
                            enabledChars.forEach { ch ->
                                val pal = roleplayCharacterPalette(ch.accentColorIndex, cs)
                                val chLoc = timeline.locationOf(ch).ifBlank { "Unset" }
                                PositionPill(ch.name, chLoc, pal.accent)
                            }
                        }
                    }
                }
            }

            // Quick Room Door Lock / Unlock Control Card
            val activeRoomName = env.currentLocation.ifBlank { selectedLocation.ifBlank { "My Room" } }
            val activeRoomLock = env.lockStateOf(activeRoomName)
            val lockAccent = if (activeRoomLock.locked) androidx.compose.ui.graphics.Color(0xFFD32F2F) else cs.primary
            if (onToggleDoorLock != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (activeRoomLock.locked) {
                        androidx.compose.ui.graphics.Color(0xFFD32F2F).copy(alpha = 0.12f)
                    } else {
                        cs.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        width = if (activeRoomLock.locked) 1.2.dp else 0.7.dp,
                        color = if (activeRoomLock.locked) lockAccent.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Key01,
                            contentDescription = null,
                            tint = lockAccent,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeRoomLock.locked) {
                                    "🔒 $activeRoomName Door is LOCKED"
                                } else {
                                    "🔓 $activeRoomName Door is Unlocked"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (activeRoomLock.locked) lockAccent else cs.onSurface,
                            )
                            Text(
                                text = if (activeRoomLock.locked) {
                                    "Locked from inside${if (activeRoomLock.lockedBy.isNotBlank()) " by ${activeRoomLock.lockedBy}" else ""}. Nobody outside can walk in—they must knock or wait."
                                } else {
                                    "Lock the door from inside so other characters know it's locked and act realistically."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                val nextLocked = !activeRoomLock.locked
                                onToggleDoorLock(activeRoomName, nextLocked)
                                doorState = if (nextLocked) "Locked" else "Unlocked"
                            },
                        ) {
                            Text(if (activeRoomLock.locked) "Unlock" else "Lock")
                        }
                    }
                }
            }

            // Who is moving?
            Text(
                text = "Who Moves?",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = cs.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = moveTarget is EnvMoveTarget.AllTogether,
                    onClick = { moveTarget = EnvMoveTarget.AllTogether },
                    label = { Text("Together") },
                )
                FilterChip(
                    selected = moveTarget is EnvMoveTarget.JustMe,
                    onClick = { moveTarget = EnvMoveTarget.JustMe },
                    label = { Text("Just Me") },
                )
                if (assistant.enableMultiCharacter) {
                    FilterChip(
                        selected = moveTarget is EnvMoveTarget.MainCharacter,
                        onClick = { moveTarget = EnvMoveTarget.MainCharacter },
                        label = { Text(mainName) },
                    )
                    enabledChars.forEach { ch ->
                        FilterChip(
                            selected = (moveTarget as? EnvMoveTarget.SideCharacter)?.character?.id == ch.id,
                            onClick = { moveTarget = EnvMoveTarget.SideCharacter(ch) },
                            label = { Text(ch.name) },
                        )
                    }
                }
            }

            // Locations / Rooms Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.scene_env_locations),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (locations.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                val existingNames = locations.map { it.name.trim().lowercase() }.toSet()
                                val missing = defaultHomeLocations().filter { it.name.trim().lowercase() !in existingNames }
                                if (missing.isNotEmpty()) {
                                    onUpdateAssistant(assistant.copy(sceneLocations = locations + missing))
                                }
                            }
                        ) {
                            Text("+ Home Rooms")
                        }
                    }
                    TextButton(
                        onClick = {
                            isNewLocation = true
                            editingLocation = SceneLocation()
                        }
                    ) {
                        Icon(HugeIcons.Add01, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            }

            if (locations.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Load preset rooms (Front Door, Inside House, Hallway, Kitchen, My Room, Rida's Room, Bathroom, Outside) or add your own custom places.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = {
                                val defaults = defaultHomeLocations()
                                onUpdateAssistant(
                                    assistant.copy(
                                        sceneLocations = defaults,
                                        startingLocation = assistant.startingLocation.ifBlank { "Inside House" },
                                    )
                                )
                                if (selectedLocation.isBlank()) selectedLocation = "Inside House"
                            }
                        ) {
                            Icon(HugeIcons.Route01, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.scene_env_load_home_preset))
                        }
                    }
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    locations.forEach { loc ->
                        val isSelected = selectedLocation.equals(loc.name, ignoreCase = true)
                        val isCurrent = env.currentLocation.equals(loc.name, ignoreCase = true)
                        val occupants = buildList {
                            if (isCurrent) add("You")
                            if (assistant.enableMultiCharacter && timeline.locationOf(mainName).equals(loc.name, true)) {
                                add(mainName)
                            }
                            enabledChars.filter { timeline.locationOf(it).equals(loc.name, true) }.forEach {
                                add(it.name)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isSelected -> cs.primaryContainer
                                isCurrent -> cs.tertiaryContainer.copy(alpha = 0.55f)
                                else -> cs.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 0.8.dp,
                                color = if (isSelected) cs.primary else cs.outlineVariant.copy(alpha = 0.5f),
                            ),
                            modifier = Modifier.clickable {
                                selectedLocation = loc.name
                                locationDetails = loc.description
                                if (loc.lighting.isNotBlank()) lighting = loc.lighting
                            },
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val locLocked = env.isRoomLocked(loc.name)
                                    Text(
                                        text = if (locLocked) "🔒 ${loc.name}" else loc.name,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isSelected) cs.onPrimaryContainer else cs.onSurface,
                                    )
                                    Text(
                                        text = "Edit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.primary,
                                        modifier = Modifier.clickable {
                                            isNewLocation = false
                                            editingLocation = loc
                                        },
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append(loc.soundPrivacy.label)
                                        if (occupants.isNotEmpty()) append(" · ${occupants.joinToString(", ")}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Custom location input
            OutlinedTextField(
                value = selectedLocation,
                onValueChange = { selectedLocation = it },
                label = { Text("Location / Room Name") },
                placeholder = { Text("e.g., Front Door, My Room, Rida's Room, Bathroom") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

            // Time of Day
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(HugeIcons.Clock01, null, modifier = Modifier.size(15.dp), tint = cs.onSurfaceVariant)
                Text("Time of Day", style = MaterialTheme.typography.labelMedium)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TIME_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = timeOfDay.equals(preset, ignoreCase = true),
                        onClick = { timeOfDay = if (timeOfDay.equals(preset, true)) "" else preset },
                        label = { Text(preset) },
                    )
                }
            }

            // Door State
            Text("Door State", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DOOR_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = doorState.equals(preset, ignoreCase = true),
                        onClick = { doorState = if (doorState.equals(preset, true)) "" else preset },
                        label = { Text(preset) },
                    )
                }
            }

            // Weather
            Text("Weather Outside", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                WEATHER_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = weather.equals(preset, ignoreCase = true),
                        onClick = { weather = if (weather.equals(preset, true)) "" else preset },
                        label = { Text(preset) },
                    )
                }
            }

            // Atmosphere
            Text("Atmosphere / Vibe", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ATMOSPHERE_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = atmosphere.equals(preset, ignoreCase = true),
                        onClick = { atmosphere = if (atmosphere.equals(preset, true)) "" else preset },
                        label = { Text(preset) },
                    )
                }
            }

            OutlinedTextField(
                value = lighting,
                onValueChange = { lighting = it },
                label = { Text("Lighting") },
                placeholder = { Text("e.g., Dim bedside lamp, dark hallway, sunlight") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = ambientSounds,
                onValueChange = { ambientSounds = it },
                label = { Text("Ambient Sounds") },
                placeholder = { Text("e.g., Rain on window, TV downstairs, fan humming") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = locationDetails,
                onValueChange = { locationDetails = it },
                label = { Text("Room / Surroundings Details") },
                placeholder = { Text("Furniture, distance, objects, who can see what...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = actionNote,
                onValueChange = { actionNote = it },
                label = { Text("Optional Movement / Scene Note") },
                placeholder = { Text("e.g., Walked quietly into My Room and shut the door.") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = {
                        val movedChar = (moveTarget as? EnvMoveTarget.SideCharacter)?.character
                        val movedMain = moveTarget is EnvMoveTarget.MainCharacter
                        val moveWithCast = moveTarget is EnvMoveTarget.AllTogether
                        onApplyEnvironment(
                            selectedLocation.trim(),
                            movedChar,
                            movedMain,
                            moveWithCast,
                            locationDetails.trim(),
                            timeOfDay.trim(),
                            lighting.trim(),
                            weather.trim(),
                            atmosphere.trim(),
                            ambientSounds.trim(),
                            doorState.trim(),
                            actionNote.trim(),
                        )
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.scene_env_apply))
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
                    locations + updated
                } else {
                    locations.map { if (it.id == updated.id) updated else it }
                }
                onUpdateAssistant(assistant.copy(sceneLocations = nextList))
                selectedLocation = updated.name
                editingLocation = null
            },
            onDelete = if (!isNewLocation) {
                {
                    onUpdateAssistant(assistant.copy(sceneLocations = locations.filterNot { it.id == target.id }))
                    editingLocation = null
                }
            } else null,
            onDismiss = { editingLocation = null },
        )
    }
}

@Composable
private fun PositionPill(name: String, location: String, accent: androidx.compose.ui.graphics.Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(0.6.dp, accent.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(
                text = "$name: $location",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SceneLocationEditorSheet(
    initial: SceneLocation,
    isNew: Boolean,
    onSave: (SceneLocation) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var category by remember(initial.id) { mutableStateOf(initial.category) }
    var description by remember(initial.id) { mutableStateOf(initial.description) }
    var lighting by remember(initial.id) { mutableStateOf(initial.lighting) }
    var objects by remember(initial.id) { mutableStateOf(initial.objectsAndDetails) }
    var connectedText by remember(initial.id) { mutableStateOf(initial.connectedTo.joinToString(", ")) }
    var privacy by remember(initial.id) { mutableStateOf(initial.soundPrivacy) }
    var hasLock by remember(initial.id) { mutableStateOf(initial.hasLock) }
    var defaultLocked by remember(initial.id) { mutableStateOf(initial.defaultLocked) }
    var temperature by remember(initial.id) { mutableStateOf(initial.temperature) }
    var keyHoldersText by remember(initial.id) { mutableStateOf(initial.keyHolders.joinToString(", ")) }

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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isNew) "Add Location" else "Edit Location",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                if (onDelete != null && !isNew) {
                    TextButton(onClick = onDelete) {
                        Icon(HugeIcons.Delete01, null, tint = cs.error, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.delete), color = cs.error)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Room / Place Name") },
                    placeholder = { Text("e.g., Rida's Room") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f),
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Type") },
                    placeholder = { Text("Bedroom") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Text("Sound & Privacy Level", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LocationPrivacy.entries.forEach { level ->
                    FilterChip(
                        selected = privacy == level,
                        onClick = { privacy = level },
                        label = { Text(level.label) },
                    )
                }
            }
            Text(
                text = privacy.ruleText,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Layout & Surroundings") },
                placeholder = { Text("What this place looks like, feels like, doors, windows...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = objects,
                onValueChange = { objects = it },
                label = { Text("Objects & Details") },
                placeholder = { Text("e.g., Bed, locked drawer, mirror, sink, towel rack") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = lighting,
                onValueChange = { lighting = it },
                label = { Text("Default Lighting") },
                placeholder = { Text("e.g., Warm bedside lamp") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = connectedText,
                onValueChange = { connectedText = it },
                label = { Text("Connected Rooms (comma-separated)") },
                placeholder = { Text("e.g., Hallway, Bathroom") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = temperature,
                onValueChange = { temperature = it },
                label = { Text("Room Temperature / Feel (optional)") },
                placeholder = { Text("e.g., Cozy, Cold, Warm, Hot, Steamy") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Lockable Door", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                            Text(
                                "Allow locking this room door from inside",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        Switch(checked = hasLock, onCheckedChange = { hasLock = it })
                    }
                    if (hasLock) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Start Locked by Default", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                Text(
                                    "Door begins locked when a new chat starts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            Switch(checked = defaultLocked, onCheckedChange = { defaultLocked = it })
                        }
                        OutlinedTextField(
                            value = keyHoldersText,
                            onValueChange = { keyHoldersText = it },
                            label = { Text("Spare Key Holders (optional, comma-separated)") },
                            placeholder = { Text("Leave blank so nobody outside has a key") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val connected = connectedText.split(",")
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                        val keys = keyHoldersText.split(",")
                            .map { it.trim() }
                            .filter { it.isNotBlank() }
                        onSave(
                            initial.copy(
                                name = name.trim(),
                                category = category.trim().ifBlank { "Indoor" },
                                description = description.trim(),
                                lighting = lighting.trim(),
                                objectsAndDetails = objects.trim(),
                                connectedTo = connected,
                                soundPrivacy = privacy,
                                hasLock = hasLock,
                                defaultLocked = hasLock && defaultLocked,
                                temperature = temperature.trim(),
                                keyHolders = if (hasLock) keys else emptyList(),
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.chat_page_save))
                }
            }
        }
    }
}

package me.rerere.rikkahub.ui.components.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.Pin
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.SlidersHorizontal
import me.rerere.hugeicons.stroke.View
import me.rerere.rikkahub.data.ai.SceneTimelineState
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.CharacterFeelingsState
import me.rerere.rikkahub.data.model.FeelingCategory
import me.rerere.rikkahub.data.model.FeelingType
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.defaultFeelingsForCharacter
import me.rerere.rikkahub.data.model.encodeFeelingsData
import me.rerere.rikkahub.ui.pages.assistant.detail.roleplayCharacterPalette
import kotlin.math.abs

private enum class MeterFilterTab(val label: String) {
    ACTIVE("Live Top"),
    ALL("All (20)"),
    EMOTIONS("Emotions"),
    SENSATIONS("Body & Senses"),
    DESIRES("Desire & Ego"),
}

private val GLASS_OPACITY_LEVELS = listOf(
    0.42f to "Clear",
    0.64f to "Glass",
    0.84f to "Frosted",
)

/**
 * Top-bar translucent Feeling Meter HUD + expandable transparent floating panel.
 *
 * Sits right below the ChatPage top bar (where the character/chat title is written) so the user
 * can watch every character's emotions, sensations, and desires increase and decrease in real time
 * **while seeing their live chat right through the transparent panel!**
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatFeelingMeterOverlay(
    assistant: Assistant,
    timeline: SceneTimelineState,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onAdjustFeeling: (characterName: String, characterId: String?, feelingsData: String) -> Unit,
    onToggleDoorLock: (roomName: String, locked: Boolean) -> Unit,
    onOpenEnvironment: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val mainName = assistant.name.ifBlank { "Character" }
    val enabledSideChars = remember(assistant.characters) {
        assistant.characters.filter { it.enabled }
    }
    var selectedCharacterKey by rememberSaveable(assistant.id.toString()) {
        mutableStateOf("__main__")
    }
    var selectedTab by rememberSaveable { mutableStateOf(MeterFilterTab.ACTIVE) }
    var glassLevelIdx by rememberSaveable { mutableIntStateOf(1) } // Default: Glass 64%
    var tuneMode by rememberSaveable { mutableStateOf(false) }

    val selectedSideChar: RoleplayCharacter? = remember(selectedCharacterKey, enabledSideChars) {
        if (selectedCharacterKey == "__main__") null
        else enabledSideChars.firstOrNull { it.id.toString() == selectedCharacterKey }
    }
    val activeFeelings: CharacterFeelingsState = remember(
        timeline,
        selectedSideChar,
        mainName,
        assistant.mainCharacterGreed,
    ) {
        if (selectedSideChar != null) {
            timeline.feelingsOf(selectedSideChar)
        } else {
            timeline.feelingsOfMain(mainName, assistant.mainCharacterGreed)
        }
    }
    val topFeelings = remember(activeFeelings) { activeFeelings.topActiveFeelings(limit = 3) }
    val env = timeline.currentEnvironment
    val currentRoom = env.currentLocation
    val isDoorLocked = env.isRoomLocked()
    val (panelAlpha, glassLabel) = GLASS_OPACITY_LEVELS[glassLevelIdx % GLASS_OPACITY_LEVELS.size]

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 1. Compact translucent live strip directly beneath the Chat TopBar title
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = cs.surfaceContainerHigh.copy(alpha = if (expanded) 0.78f else 0.56f),
            border = BorderStroke(
                width = 0.8.dp,
                color = if (expanded) cs.primary.copy(alpha = 0.50f) else cs.outlineVariant.copy(alpha = 0.45f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onExpandedChange(!expanded) },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Live indicator dot + active character short label
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF22C55E)),
                )
                Text(
                    text = activeFeelings.characterName,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.55f, fill = false),
                )

                // Scrollable live top feeling pills
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    topFeelings.forEach { (feeling, value) ->
                        val accent = Color(feeling.colorHex)
                        val delta = activeFeelings.deltaOf(feeling)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(0.6.dp, accent.copy(alpha = 0.36f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(text = feeling.emoji, fontSize = 10.sp)
                                Text(
                                    text = "${feeling.label} $value%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = cs.onSurface,
                                    maxLines = 1,
                                )
                                if (delta != 0) {
                                    Text(
                                        text = if (delta > 0) "▲" else "▼",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = if (delta > 0) Color(0xFF16A34A) else Color(0xFFDC2626),
                                    )
                                }
                            }
                        }
                    }
                    if (isDoorLocked) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFFD32F2F).copy(alpha = 0.18f),
                            border = BorderStroke(0.6.dp, Color(0xFFD32F2F).copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = "🔒 Locked",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color(0xFFD32F2F),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1,
                            )
                        }
                    }
                }

                Icon(
                    imageVector = if (expanded) HugeIcons.ArrowUp01 else HugeIcons.ArrowDown01,
                    contentDescription = "Toggle Feeling Meter",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // 2. Semi-Transparent Floating Live Feeling Meter Panel (see chat right behind it!)
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = cs.surfaceContainer.copy(alpha = panelAlpha),
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Header row: title + transparency toggle + Tune toggle + close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "Live Feeling Meter",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = cs.onSurface,
                                maxLines = 1,
                            )
                            if (assistant.enableNaturalHumanMode) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = cs.primaryContainer.copy(alpha = 0.72f),
                                ) {
                                    Text(
                                        text = "Real Human",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = cs.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // Glass opacity cycler
                            MiniHudChip(
                                label = glassLabel,
                                icon = HugeIcons.View,
                                active = false,
                                onClick = {
                                    glassLevelIdx = (glassLevelIdx + 1) % GLASS_OPACITY_LEVELS.size
                                },
                            )
                            // Manual +/- tuning toggle
                            MiniHudChip(
                                label = if (tuneMode) "Done" else "Tune",
                                icon = HugeIcons.SlidersHorizontal,
                                active = tuneMode,
                                onClick = { tuneMode = !tuneMode },
                            )
                            // Close button
                            Surface(
                                shape = CircleShape,
                                color = cs.surfaceContainerHighest.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .size(26.dp)
                                    .clickable { onExpandedChange(false) },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = HugeIcons.Cancel01,
                                        contentDescription = "Close",
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Character Switcher Pills (when multi-character cast has side characters)
                    if (assistant.enableMultiCharacter && enabledSideChars.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val isMainSel = selectedSideChar == null
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isMainSel) cs.primary.copy(alpha = 0.22f) else cs.surfaceContainerHighest.copy(alpha = 0.50f),
                                border = BorderStroke(
                                    0.8.dp,
                                    if (isMainSel) cs.primary else cs.outlineVariant.copy(alpha = 0.4f),
                                ),
                                modifier = Modifier.clickable { selectedCharacterKey = "__main__" },
                            ) {
                                Text(
                                    text = mainName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isMainSel) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (isMainSel) cs.primary else cs.onSurface,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                            enabledSideChars.forEach { ch ->
                                val pal = roleplayCharacterPalette(ch.accentColorIndex, cs)
                                val isSel = selectedSideChar?.id == ch.id
                                val isPresent = timeline.isPresent(ch)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isSel) pal.accent.copy(alpha = 0.22f) else cs.surfaceContainerHighest.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (isSel) pal.accent else cs.outlineVariant.copy(alpha = 0.35f),
                                    ),
                                    modifier = Modifier.clickable { selectedCharacterKey = ch.id.toString() },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(if (isPresent) Color(0xFF22C55E) else cs.outline),
                                        )
                                        Text(
                                            text = ch.name,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (isSel) pal.accent else cs.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Category filter chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        MeterFilterTab.entries.forEach { tab ->
                            val active = selectedTab == tab
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) cs.secondaryContainer.copy(alpha = 0.85f) else cs.surfaceContainerHighest.copy(alpha = 0.45f),
                                border = BorderStroke(
                                    0.7.dp,
                                    if (active) cs.secondary.copy(alpha = 0.55f) else Color.Transparent,
                                ),
                                modifier = Modifier.clickable { selectedTab = tab },
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    color = if (active) cs.onSecondaryContainer else cs.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }

                    // Live Feeling Meters Grid (2 columns, scrollable with max height so chat remains visible below!)
                    val visibleFeelings = remember(selectedTab, activeFeelings) {
                        when (selectedTab) {
                            MeterFilterTab.ACTIVE -> {
                                val sorted = FeelingType.entries.sortedWith(
                                    compareByDescending<FeelingType> { activeFeelings.valueOf(it) }
                                        .thenByDescending { abs(activeFeelings.deltaOf(it)) }
                                )
                                val nonTrivial = sorted.filter {
                                    activeFeelings.valueOf(it) >= 15 || activeFeelings.deltaOf(it) != 0
                                }
                                (if (nonTrivial.size >= 6) nonTrivial else sorted.take(10))
                            }
                            MeterFilterTab.ALL -> FeelingType.entries.toList()
                            MeterFilterTab.EMOTIONS -> FeelingType.entries.filter { it.category == FeelingCategory.EMOTIONS }
                            MeterFilterTab.SENSATIONS -> FeelingType.entries.filter { it.category == FeelingCategory.SENSATIONS }
                            MeterFilterTab.DESIRES -> FeelingType.entries.filter { it.category == FeelingCategory.DESIRES }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        visibleFeelings.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                pair.forEach { feeling ->
                                    FeelingMeterCell(
                                        feeling = feeling,
                                        value = activeFeelings.valueOf(feeling),
                                        delta = activeFeelings.deltaOf(feeling),
                                        tuneMode = tuneMode,
                                        onDelta = { step ->
                                            val nextVal = (activeFeelings.valueOf(feeling) + step).coerceIn(0, 100)
                                            onAdjustFeeling(
                                                activeFeelings.characterName,
                                                selectedSideChar?.id?.toString(),
                                                encodeFeelingsData(mapOf(feeling to nextVal.toString())),
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // Footer bar: Room + One-tap Door Lock + Reset button (in Tune mode)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = cs.surfaceContainerHighest.copy(alpha = 0.62f),
                                modifier = Modifier.clickable(onClick = onOpenEnvironment),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(HugeIcons.Pin, null, tint = cs.primary, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = currentRoom.ifBlank { "Set Room" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            val lockBg by animateColorAsState(
                                targetValue = if (isDoorLocked) {
                                    Color(0xFFD32F2F).copy(alpha = 0.22f)
                                } else {
                                    cs.surfaceContainerHighest.copy(alpha = 0.62f)
                                },
                                label = "lockBg",
                            )
                            val lockFg = if (isDoorLocked) Color(0xFFD32F2F) else cs.onSurface
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = lockBg,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (isDoorLocked) Color(0xFFD32F2F).copy(alpha = 0.55f) else cs.outlineVariant.copy(alpha = 0.45f),
                                ),
                                modifier = Modifier.clickable {
                                    onToggleDoorLock(currentRoom.ifBlank { "My Room" }, !isDoorLocked)
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(HugeIcons.Key01, null, tint = lockFg, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = if (isDoorLocked) "🔒 Door Locked" else "🔓 Lock Door",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = lockFg,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        if (tuneMode) {
                            MiniHudChip(
                                label = "Reset",
                                icon = HugeIcons.Refresh03,
                                active = false,
                                onClick = {
                                    val greed = selectedSideChar?.greedLevel ?: assistant.mainCharacterGreed
                                    val defaults = defaultFeelingsForCharacter(greed)
                                        .mapValues { it.value.toString() }
                                    onAdjustFeeling(
                                        activeFeelings.characterName,
                                        selectedSideChar?.id?.toString(),
                                        encodeFeelingsData(defaults),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeelingMeterCell(
    feeling: FeelingType,
    value: Int,
    delta: Int,
    tuneMode: Boolean,
    onDelta: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val accent = Color(feeling.colorHex)
    val animatedFraction by animateFloatAsState(
        targetValue = (value / 100f).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "feelingProgress_${feeling.key}",
    )

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surface.copy(alpha = 0.56f),
        border = BorderStroke(
            width = if (value >= 65) 1.dp else 0.6.dp,
            color = if (value >= 65) accent.copy(alpha = 0.55f) else cs.outlineVariant.copy(alpha = 0.35f),
        ),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = feeling.emoji, fontSize = 11.sp)
                    Text(
                        text = feeling.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (delta != 0) {
                        Text(
                            text = if (delta > 0) "+$delta" else "$delta",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (delta > 0) Color(0xFF16A34A) else Color(0xFFDC2626),
                        )
                    }
                    Text(
                        text = "$value%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (value >= 60) accent else cs.onSurfaceVariant,
                    )
                }
            }

            // Smooth animated real-time fill bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(cs.surfaceContainerHighest.copy(alpha = 0.72f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(accent.copy(alpha = 0.72f), accent),
                            )
                        ),
                )
            }

            if (tuneMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TuneStepChip("-15", onClick = { onDelta(-15) })
                    TuneStepChip("-5", onClick = { onDelta(-5) })
                    TuneStepChip("+5", onClick = { onDelta(5) })
                    TuneStepChip("+15", onClick = { onDelta(15) })
                }
            }
        }
    }
}

@Composable
private fun TuneStepChip(label: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = cs.surfaceContainerHighest.copy(alpha = 0.85f),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
            color = cs.onSurface,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun MiniHudChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) cs.primary.copy(alpha = 0.22f) else cs.surfaceContainerHighest.copy(alpha = 0.62f),
        border = BorderStroke(0.6.dp, if (active) cs.primary else cs.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) cs.primary else cs.onSurfaceVariant,
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (active) cs.primary else cs.onSurface,
            )
        }
    }
}

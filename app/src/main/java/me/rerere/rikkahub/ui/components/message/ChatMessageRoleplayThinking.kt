package me.rerere.rikkahub.ui.components.message

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import me.rerere.ai.ui.UIMessagePart
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AiBrain01
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.BubbleChat
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.Eye
import me.rerere.hugeicons.stroke.Favourite
import me.rerere.hugeicons.stroke.Idea01
import me.rerere.hugeicons.stroke.InLove
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.MessageQuestion
import me.rerere.hugeicons.stroke.MoneyBag02
import me.rerere.hugeicons.stroke.Moon02
import me.rerere.hugeicons.stroke.MusicNote03
import me.rerere.hugeicons.stroke.Pin
import me.rerere.hugeicons.stroke.Route01
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.Sun01
import me.rerere.hugeicons.stroke.Touch01
import me.rerere.hugeicons.stroke.UserCircle
import me.rerere.hugeicons.stroke.Zap
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.replaceRegexes
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock
import me.rerere.rikkahub.ui.components.richtext.SelectableContent
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.modifier.shimmer
import me.rerere.rikkahub.utils.writeClipboardText
import kotlin.time.Clock
import kotlin.time.DurationUnit

/**
 * Incremented by the chat list whenever the user sends a new message.
 * Any open [ChatMessageRoleplayThinking] panel observes changes to this counter and
 * automatically minimizes itself so older thoughts stay tidy while the new reply generates.
 */
val LocalRoleplayThinkingCollapseVersion = compositionLocalOf { 0 }

private val RoleplayPanelShape = RoundedCornerShape(
    topStart = 12.dp,
    topEnd = 12.dp,
    bottomEnd = 20.dp,
    bottomStart = 20.dp,
)

internal data class RoleplayThinkingStateChip(
    val label: String,
    val value: String,
)

internal data class RoleplayThinkingSection(
    val title: String?,
    val body: String,
)

internal data class RoleplayThinkingParsed(
    val moodBadge: String? = null,
    val stateChips: List<RoleplayThinkingStateChip> = emptyList(),
    val sections: List<RoleplayThinkingSection> = emptyList(),
    val previewLine: String? = null,
)

private val BOLD_SECTION_LINE_REGEX = Regex(
    "^\\s*(?:[-*•]\\s*)?(?:\\d+\\.\\s*)?\\*\\*([^*\\n]{2,72})\\*\\*\\s*[:：\\-—]?\\s*(.*)$"
)
private val BOLD_COLON_INSIDE_REGEX = Regex(
    "^\\s*(?:[-*•]\\s*)?(?:\\d+\\.\\s*)?\\*\\*([^*\\n]{2,72})[:：]\\*\\*\\s*(.*)$"
)
private val HEADING_SECTION_LINE_REGEX = Regex(
    "^\\s*#{1,4}\\s+(.{2,72})$"
)
private val INLINE_KV_REGEX = Regex(
    "^\\s*(?:[-*•]\\s*)?(?:\\*\\*)?([A-Za-z][A-Za-z0-9 &/'-]{1,22})(?:\\*\\*)?\\s*[:：]\\s*(?:\\*\\*)?(.{1,48}?)(?:\\*\\*)?\\s*$"
)
private val MOOD_KEYS = setOf("mood", "emotion", "emotions", "feeling", "feelings", "state")

/**
 * Parses a dynamic roleplay inner-thinking block into:
 * - an optional [RoleplayThinkingParsed.moodBadge] extracted from the state snapshot line,
 * - dynamic [RoleplayThinkingParsed.stateChips] (Focus, Vibe, Trust, Tension, etc.),
 * - as many titled [RoleplayThinkingSection] beats as the response actually produced, and
 * - a short [RoleplayThinkingParsed.previewLine] for when the panel is minimized.
 */
internal fun parseRoleplayThinkingContent(content: String): RoleplayThinkingParsed {
    val trimmed = content.trim()
    if (trimmed.isEmpty()) return RoleplayThinkingParsed()

    val lines = trimmed.lines().toMutableList()
    var moodBadge: String? = null
    val stateChips = mutableListOf<RoleplayThinkingStateChip>()

    // Check leading non-empty lines for a dynamic pipe-separated snapshot like:
    // "**Mood**: Guarded → Softening | **Focus**: Their smile | **Trust**: Growing"
    val firstContentIdx = lines.indexOfFirst { it.isNotBlank() }
    if (firstContentIdx >= 0) {
        val candidate = lines[firstContentIdx].trim()
            .removePrefix("- ")
            .removePrefix("* ")
            .removePrefix("• ")
        if (candidate.contains('|')) {
            val segments = candidate.split('|').map { it.trim() }.filter { it.isNotEmpty() }
            val parsedPairs = segments.mapNotNull { seg ->
                INLINE_KV_REGEX.matchEntire(seg)?.let { m ->
                    val label = m.groupValues[1].trim()
                    val value = m.groupValues[2].trim().trim('"', '*')
                    if (label.isNotEmpty() && value.isNotEmpty()) {
                        RoleplayThinkingStateChip(label, value)
                    } else null
                }
            }
            if (parsedPairs.size >= 2 && parsedPairs.size == segments.size) {
                parsedPairs.forEach { chip ->
                    if (moodBadge == null && chip.label.lowercase() in MOOD_KEYS) {
                        moodBadge = chip.value
                    } else {
                        stateChips.add(chip)
                    }
                }
                lines.removeAt(firstContentIdx)
            }
        }
    }

    val bodyText = lines.joinToString("\n").trim()
    val sections = parseRoleplayThinkingSections(bodyText).toMutableList()

    // Also allow a standalone first short section titled "Mood" to promote into the header badge
    if (moodBadge == null && sections.size > 1) {
        val first = sections.first()
        val firstTitleLower = first.title?.lowercase()
        if (firstTitleLower != null && firstTitleLower in MOOD_KEYS && first.body.length in 1..40 && '\n' !in first.body) {
            moodBadge = first.body.trim().trim('"', '*')
            sections.removeAt(0)
        }
    }

    val previewLine = sections
        .firstNotNullOfOrNull { sec ->
            sec.body.lineSequence()
                .map { it.trim().removePrefix("- ").removePrefix("* ").replace("**", "") }
                .firstOrNull { it.isNotBlank() }
        }
        ?.let { if (it.length > 88) it.take(87).trimEnd() + "…" else it }

    return RoleplayThinkingParsed(
        moodBadge = moodBadge,
        stateChips = stateChips,
        sections = sections,
        previewLine = previewLine,
    )
}

/**
 * Splits structured inner thinking Markdown into titled sections (e.g.
 * `- **Checking the Door**: ...` or `### What Your Voice Made Me Feel`) so each beat
 * can display its own contextual icon and color accent. Falls back to a single untitled
 * section for plain prose.
 */
internal fun parseRoleplayThinkingSections(content: String): List<RoleplayThinkingSection> {
    val lines = content.trim().lines()
    if (lines.isEmpty() || content.isBlank()) return emptyList()

    val sections = mutableListOf<RoleplayThinkingSection>()
    var currentTitle: String? = null
    val currentBody = StringBuilder()

    fun flush() {
        val body = currentBody.toString().trim()
        if (currentTitle != null || body.isNotEmpty()) {
            sections.add(RoleplayThinkingSection(title = currentTitle, body = body))
        }
        currentTitle = null
        currentBody.clear()
    }

    for (line in lines) {
        val colonInsideMatch = BOLD_COLON_INSIDE_REGEX.matchEntire(line)
        val boldMatch = if (colonInsideMatch == null) BOLD_SECTION_LINE_REGEX.matchEntire(line) else null
        val headingMatch = if (colonInsideMatch == null && boldMatch == null) {
            HEADING_SECTION_LINE_REGEX.matchEntire(line)
        } else {
            null
        }

        when {
            colonInsideMatch != null -> {
                flush()
                currentTitle = colonInsideMatch.groupValues[1].trim()
                val rest = colonInsideMatch.groupValues[2].trim()
                if (rest.isNotEmpty()) currentBody.append(rest)
            }

            boldMatch != null -> {
                flush()
                currentTitle = boldMatch.groupValues[1].trim().trimEnd(':', '：', '-', '—').trim()
                val rest = boldMatch.groupValues[2].trim()
                if (rest.isNotEmpty()) currentBody.append(rest)
            }

            headingMatch != null -> {
                flush()
                currentTitle = headingMatch.groupValues[1].trim()
                    .removePrefix("**")
                    .removeSuffix("**")
                    .trimEnd(':', '：')
                    .trim()
            }

            else -> {
                if (currentBody.isNotEmpty()) currentBody.append('\n')
                currentBody.append(line)
            }
        }
    }
    flush()

    // If no titled sections were detected, keep original content intact as a single untitled block
    if (sections.none { it.title != null }) {
        return listOf(RoleplayThinkingSection(title = null, body = content.trim()))
    }
    return sections
}

private enum class ThinkingAccentKind {
    USER,
    EMOTION,
    ENVIRONMENT,
    ACTION,
    MEMORY,
    CONFLICT,
    DIALOGUE,
    IMPULSE,
    NIGHT,
    DAY,
    MUSIC,
    DEFAULT,
}

private data class ThinkingSectionStyle(
    val icon: ImageVector,
    val accent: ThinkingAccentKind,
)

private fun styleForThinkingSection(title: String): ThinkingSectionStyle {
    val lower = title.lowercase()
    return when {
        listOf(
            "money", "cash", "dollar", "greed", "price", "cost", "pay", "paid",
            "gift", "bribe", "loan", "debt", "wallet", "rich", "broke", "afford",
            "tip", "spend", "buy", "earn", "profit", "deal",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.MoneyBag02, ThinkingAccentKind.CONFLICT)

        listOf(
            "room", "location", "bathroom", "hallway", "kitchen", "door", "house",
            "outside", "upstairs", "downstairs", "place", "where", "distance",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.Pin, ThinkingAccentKind.ENVIRONMENT)

        listOf(
            "secret", "hide", "hidden", "locked", "key", "drawer", "password", "mystery",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.Key01, ThinkingAccentKind.CONFLICT)

        listOf(
            "lie", "lying", "doubt", "fear", "worry", "conflict", "hesit", "nervous",
            "guard", "suspici", "question", "wonder", "confus", "torn", "afraid",
            "truth", "mask", "unspoken",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.MessageQuestion, ThinkingAccentKind.CONFLICT)

        listOf(
            "memory", "remember", "recall", "past", "promise", "before", "ago",
            "history", "flashback", "used to", "yesterday", "years", "childhood",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.Clock01, ThinkingAccentKind.MEMORY)

        listOf(
            "music", "song", "melody", "hum", "sing", "lyrics",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.MusicNote03, ThinkingAccentKind.MUSIC)

        listOf(
            "sleep", "dream", "moon", "midnight", "shadow", "darkness", "silence",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.Moon02, ThinkingAccentKind.NIGHT)

        listOf(
            "morning", "sunlight", "sunrise", "daylight", "bright", "hope", "sun ",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.Sun01, ThinkingAccentKind.DAY)

        listOf(
            "blush", "love", "crush", "flirt", "heart race", "butterfl", "romantic",
            "kiss", "adore", "tender", "shy",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.InLove, ThinkingAccentKind.EMOTION)

        listOf(
            "emotion", "mood", "feel", "heart", "affect", "trust", "bond",
            "relat", "jealous", "hurt", "relief", "reliev", "soft", "care",
            "miss", "attach", "warmth", "guilt", "shame", "pride", "ache",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.Favourite, ThinkingAccentKind.EMOTION)

        listOf(
            "about you", "about the user", "about me", "your ", "their ", "them",
            "impression", "user", "toward you", "reading you", "watching you",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.UserCircle, ThinkingAccentKind.USER)

        listOf(
            "subtext", "unsaid", "almost said", "dialogue", "reply", "answer",
            "tone", "voice", "teas", "joke", "words", "spoken",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.BubbleChat, ThinkingAccentKind.DIALOGUE)

        listOf(
            "environment", "observ", "scene", "surround", "sense", "sensory",
            "setting", "atmosph", "room", "rain", "night", "light", "sound",
            "smell", "scent", "air", "window", "weather", "street", "sky", "quiet",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.Eye, ThinkingAccentKind.ENVIRONMENT)

        listOf(
            "touch", "hand", "hold", "grab", "hug", "brush", "reach", "finger",
            "gesture", "drink", "tea", "coffee", "phone", "object",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.Touch01, ThinkingAccentKind.ACTION)

        listOf(
            "action", "move", "step", "check", "walk", "turn", "body", "physical",
            "distance", "door", "sit", "stand", "look", "glanc", "smile", "nod",
            "did", "doing", "open", "close", "decid", "choice", "plan", "next",
            "route", "path",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.Route01, ThinkingAccentKind.ACTION)

        listOf(
            "impulse", "strategy", "goal", "intent", "want", "desire", "motive",
            "should", "thought", "mind", "inner", "reflect", "realiz", "think",
            "reason", "why i",
        ).any { it in lower } -> ThinkingSectionStyle(HugeIcons.Idea01, ThinkingAccentKind.IMPULSE)

        else -> ThinkingSectionStyle(HugeIcons.Sparkles, ThinkingAccentKind.DEFAULT)
    }
}

@Composable
private fun accentColorsFor(kind: ThinkingAccentKind): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    return when (kind) {
        ThinkingAccentKind.USER ->
            cs.primaryContainer.copy(alpha = 0.85f) to cs.onPrimaryContainer

        ThinkingAccentKind.EMOTION ->
            lerp(cs.tertiaryContainer, cs.errorContainer, 0.48f).copy(alpha = 0.9f) to
                lerp(cs.onTertiaryContainer, cs.onErrorContainer, 0.48f)

        ThinkingAccentKind.ENVIRONMENT,
        ThinkingAccentKind.NIGHT,
        ThinkingAccentKind.MUSIC ->
            cs.secondaryContainer.copy(alpha = 0.9f) to cs.onSecondaryContainer

        ThinkingAccentKind.CONFLICT ->
            lerp(cs.errorContainer, cs.secondaryContainer, 0.35f).copy(alpha = 0.88f) to
                lerp(cs.onErrorContainer, cs.onSecondaryContainer, 0.35f)

        ThinkingAccentKind.MEMORY ->
            lerp(cs.primaryContainer, cs.secondaryContainer, 0.5f).copy(alpha = 0.88f) to
                lerp(cs.onPrimaryContainer, cs.onSecondaryContainer, 0.5f)

        ThinkingAccentKind.DIALOGUE ->
            lerp(cs.primaryContainer, cs.tertiaryContainer, 0.4f).copy(alpha = 0.88f) to
                lerp(cs.onPrimaryContainer, cs.onTertiaryContainer, 0.4f)

        ThinkingAccentKind.ACTION,
        ThinkingAccentKind.DAY,
        ThinkingAccentKind.IMPULSE,
        ThinkingAccentKind.DEFAULT ->
            cs.tertiaryContainer.copy(alpha = 0.9f) to cs.onTertiaryContainer
    }
}

private fun iconForStateChip(label: String): ImageVector {
    val lower = label.lowercase()
    return when {
        listOf("money", "cash", "greed", "wallet", "price", "debt", "wealth").any { it in lower } ->
            HugeIcons.MoneyBag02

        listOf("room", "location", "place", "door", "where", "position").any { it in lower } ->
            HugeIcons.Pin

        listOf("trust", "heart", "love", "affect", "bond", "warm", "mood", "feel").any { it in lower } ->
            HugeIcons.Favourite

        listOf("focus", "attent", "watch", "eye", "scene", "vibe").any { it in lower } ->
            HugeIcons.Eye

        listOf("tension", "energy", "urgenc", "pulse", "action").any { it in lower } ->
            HugeIcons.Zap

        listOf("suspic", "secret", "conflict", "doubt", "guard").any { it in lower } ->
            HugeIcons.MessageQuestion

        listOf("distanc", "user", "toward").any { it in lower } ->
            HugeIcons.UserCircle

        listOf("time", "memory", "past").any { it in lower } ->
            HugeIcons.Clock01

        else -> HugeIcons.Sparkles
    }
}

/**
 * Dedicated dynamic Roleplay Inner Thinking panel displayed below the main direct message.
 * Adapts to each response with:
 * - a dynamic Mood badge extracted from the character's current reply,
 * - dynamic State Chips (Focus, Vibe, Trust, Tension, etc.) that change every turn,
 * - a connected vertical timeline of as many (or as few) titled thought beats as the scene needs,
 * - per-section contextual icons and harmonious Material 3 color tints,
 * - a live preview line + beat count when minimized, and
 * - automatic collapse whenever the user sends the next message.
 */
@Composable
fun ChatMessageRoleplayThinking(
    thinking: UIMessagePart.RoleplayThinking,
    assistant: Assistant?,
    modifier: Modifier = Modifier,
    initialExpanded: Boolean = true,
    showCopyButton: Boolean = true,
) {
    val context = LocalContext.current
    val toaster = if (showCopyButton) LocalToaster.current else null
    val collapseVersion = LocalRoleplayThinkingCollapseVersion.current
    val settings = LocalSettings.current.displaySetting
    val colorScheme = MaterialTheme.colorScheme
    val motionScheme = MaterialTheme.motionScheme

    val loading = thinking.finishedAt == null
    var expanded by remember(thinking.createdAt) { mutableStateOf(initialExpanded) }
    var lastSeenCollapseVersion by remember(thinking.createdAt) { mutableIntStateOf(collapseVersion) }

    // Automatically minimize any open thoughts panel whenever the user sends a new message
    LaunchedEffect(collapseVersion) {
        if (collapseVersion != lastSeenCollapseVersion) {
            lastSeenCollapseVersion = collapseVersion
            expanded = false
        }
    }

    var duration by remember(thinking.createdAt) {
        mutableStateOf(
            thinking.finishedAt?.let { it - thinking.createdAt }
                ?: (Clock.System.now() - thinking.createdAt)
        )
    }

    LaunchedEffect(loading, thinking.finishedAt) {
        if (loading) {
            while (isActive) {
                duration = (thinking.finishedAt ?: Clock.System.now()) - thinking.createdAt
                delay(100)
            }
        } else {
            thinking.finishedAt?.let { duration = it - thinking.createdAt }
        }
    }

    val displayText = remember(thinking.thinking, assistant) {
        thinking.thinking.replaceRegexes(
            assistant = assistant,
            scope = AssistantAffectScope.ASSISTANT,
            visual = true,
        )
    }
    val parsed = remember(displayText) {
        parseRoleplayThinkingContent(displayText)
    }

    // Subtle dynamic panel tint subtly distinct from main message bubble,
    // softly nudged by the current mood so each reply feels alive.
    val moodTintTarget = remember(parsed.moodBadge, colorScheme) {
        val lower = parsed.moodBadge?.lowercase().orEmpty()
        when {
            listOf("warm", "love", "soft", "tender", "happy", "affection", "shy", "blush", "relief").any { it in lower } ->
                lerp(colorScheme.tertiaryContainer, colorScheme.errorContainer, 0.30f)

            listOf("tense", "angry", "cold", "hurt", "fear", "worry", "anxious", "conflict", "guard").any { it in lower } ->
                lerp(colorScheme.secondaryContainer, colorScheme.errorContainer, 0.22f)

            listOf("curious", "playful", "teas", "amused", "bright", "excited", "hope").any { it in lower } ->
                lerp(colorScheme.primaryContainer, colorScheme.tertiaryContainer, 0.55f)

            listOf("calm", "quiet", "peace", "nostalg", "melanchol", "thoughtful").any { it in lower } ->
                lerp(colorScheme.secondaryContainer, colorScheme.tertiaryContainer, 0.50f)

            else -> colorScheme.tertiaryContainer
        }
    }

    val panelColor = lerp(
        start = colorScheme.surfaceContainerHigh,
        stop = moodTintTarget,
        fraction = 0.38f,
    ).copy(alpha = settings.bubbleOpacity)
    val borderColor = lerp(colorScheme.tertiary, colorScheme.primary, 0.25f).copy(alpha = 0.32f)
    val headerIconContainerColor = moodTintTarget.copy(alpha = 0.92f)
    val headerIconTint = lerp(colorScheme.onTertiaryContainer, colorScheme.onSurface, 0.12f)
    val titleColor = lerp(colorScheme.onSurface, colorScheme.onTertiaryContainer, 0.45f)
    val bodyColor = lerp(colorScheme.onSurfaceVariant, colorScheme.onTertiaryContainer, 0.22f)
    val timelineRailColor = colorScheme.tertiary.copy(alpha = 0.26f)

    val chatFontFamily = LocalTextStyle.current.fontFamily
    val bodyMedium = MaterialTheme.typography.bodyMedium
    val thinkingTextStyle = bodyMedium.copy(
        fontSize = bodyMedium.fontSize * settings.fontSizeRatio * 0.93f,
        lineHeight = bodyMedium.lineHeight * settings.fontSizeRatio * 0.97f,
        fontFamily = chatFontFamily,
        color = bodyColor,
    )

    val titleText = when {
        loading -> stringResource(R.string.roleplay_thinking_panel_thinking)
        !thinking.speakerName.isNullOrBlank() ->
            stringResource(R.string.roleplay_thinking_panel_title_speaker, thinking.speakerName!!)
        assistant != null && assistant.name.isNotBlank() ->
            stringResource(R.string.roleplay_thinking_panel_title_named, assistant.name)
        else -> stringResource(R.string.roleplay_thinking_panel_title)
    }
    val copiedToast = stringResource(R.string.roleplay_thinking_panel_copied)
    val seconds = duration.toDouble(DurationUnit.SECONDS).toFloat()
    val titledCount = parsed.sections.count { !it.title.isNullOrBlank() }

    val metaSummary = buildList {
        if (titledCount > 0) {
            add(
                if (titledCount == 1) {
                    stringResource(R.string.roleplay_thinking_panel_beat_single)
                } else {
                    stringResource(R.string.roleplay_thinking_panel_beats_plural, titledCount)
                }
            )
        }
        if (seconds >= 0.1f) {
            add(stringResource(R.string.roleplay_thinking_panel_seconds, seconds))
        }
    }.joinToString(" · ")

    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "roleplay_thinking_chevron",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .animateContentSize(motionScheme.defaultSpatialSpec()),
        shape = RoleplayPanelShape,
        color = panelColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row with thinking icon, title, dynamic mood badge, meta summary, copy & expand
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(headerIconContainerColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HugeIcons.AiBrain01,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = headerIconTint,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = chatFontFamily,
                            ),
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .shimmer(isLoading = loading),
                        )
                        if (!parsed.moodBadge.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = headerIconContainerColor,
                                border = BorderStroke(0.5.dp, borderColor),
                            ) {
                                Text(
                                    text = parsed.moodBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Medium,
                                        fontFamily = chatFontFamily,
                                    ),
                                    color = headerIconTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        } else {
                            Icon(
                                imageVector = HugeIcons.Sparkles,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(13.dp)
                                    .shimmer(isLoading = loading),
                                tint = colorScheme.tertiary,
                            )
                        }
                    }

                    // Dynamic subtitle: beat count + duration, plus teaser snippet when minimized
                    val subtitleText = when {
                        !expanded && !parsed.previewLine.isNullOrBlank() && metaSummary.isNotBlank() ->
                            "$metaSummary · ${parsed.previewLine}"
                        !expanded && !parsed.previewLine.isNullOrBlank() ->
                            parsed.previewLine
                        else -> metaSummary
                    }
                    if (subtitleText.isNotBlank()) {
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = chatFontFamily),
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.shimmer(isLoading = loading),
                        )
                    }
                }

                if (showCopyButton && !loading && thinking.thinking.isNotBlank()) {
                    IconButton(
                        onClick = {
                            context.writeClipboardText(thinking.thinking)
                            toaster?.show(message = copiedToast)
                        },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Copy01,
                            contentDescription = stringResource(R.string.copy),
                            modifier = Modifier.size(15.dp),
                            tint = colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Icon(
                    imageVector = HugeIcons.ArrowDown01,
                    contentDescription = null,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(arrowRotation),
                    tint = colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(
                visible = expanded && thinking.thinking.isNotBlank(),
                enter = expandVertically(motionScheme.defaultSpatialSpec()) +
                    fadeIn(motionScheme.defaultEffectsSpec()),
                exit = shrinkVertically(motionScheme.fastSpatialSpec()) +
                    fadeOut(motionScheme.fastEffectsSpec()),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        color = colorScheme.tertiary.copy(alpha = 0.16f),
                    )

                    // Dynamic state snapshot chips (only shown when AI emits them)
                    if (parsed.stateChips.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            parsed.stateChips.fastForEach { chip ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
                                    border = BorderStroke(0.5.dp, borderColor.copy(alpha = 0.55f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = iconForStateChip(chip.label),
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = headerIconTint.copy(alpha = 0.85f),
                                        )
                                        Text(
                                            text = "${chip.label}: ",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = chatFontFamily,
                                            ),
                                            color = titleColor,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = chip.value,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = chatFontFamily),
                                            color = bodyColor,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    CompositionLocalProvider(LocalContentColor provides bodyColor) {
                        SelectableContent {
                            val showTimeline = parsed.sections.size > 1 && parsed.sections.any { !it.title.isNullOrBlank() }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 12.dp,
                                        end = 12.dp,
                                        top = if (parsed.stateChips.isNotEmpty()) 2.dp else 10.dp,
                                        bottom = 12.dp,
                                    ),
                            ) {
                                parsed.sections.fastForEachIndexed { index, section ->
                                    RoleplayThinkingSectionBlock(
                                        section = section,
                                        titleColor = titleColor,
                                        railColor = timelineRailColor,
                                        showTimeline = showTimeline,
                                        isLast = index == parsed.sections.lastIndex,
                                        textStyle = thinkingTextStyle,
                                        streaming = loading && index == parsed.sections.lastIndex,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleplayThinkingSectionBlock(
    section: RoleplayThinkingSection,
    titleColor: Color,
    railColor: Color,
    showTimeline: Boolean,
    isLast: Boolean,
    textStyle: TextStyle,
    streaming: Boolean,
) {
    val sectionStyle = remember(section.title) {
        section.title?.let(::styleForThinkingSection)
            ?: ThinkingSectionStyle(HugeIcons.Sparkles, ThinkingAccentKind.DEFAULT)
    }
    val (iconBg, iconTint) = accentColorsFor(sectionStyle.accent)

    if (!showTimeline) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (isLast) 0.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!section.title.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.padding(horizontal = 2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(iconBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = sectionStyle.icon,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = iconTint,
                        )
                    }
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = textStyle.fontFamily,
                        ),
                        color = titleColor,
                    )
                }
            }
            if (section.body.isNotBlank()) {
                MarkdownBlock(
                    content = section.body,
                    style = textStyle,
                    streaming = streaming,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }

    // Connected vertical thought timeline for multi-beat responses (uses drawBehind instead of
    // IntrinsicSize.Min so tall multi-paragraph BetterText thoughts never clip vertically).
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                if (!isLast) {
                    val centerX = 12.dp.toPx()
                    val startY = 27.dp.toPx()
                    val endY = (size.height - 3.dp.toPx()).coerceAtLeast(startY)
                    if (endY > startY) {
                        drawLine(
                            color = railColor,
                            start = Offset(centerX, startY),
                            end = Offset(centerX, endY),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            },
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = sectionStyle.icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = iconTint,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 0.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!section.title.isNullOrBlank()) {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = textStyle.fontFamily,
                    ),
                    color = titleColor,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (section.body.isNotBlank()) {
                MarkdownBlock(
                    content = section.body,
                    style = textStyle,
                    streaming = streaming,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

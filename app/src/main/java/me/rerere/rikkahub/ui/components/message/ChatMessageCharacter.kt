package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.defaultAccentColorIndex
import me.rerere.rikkahub.data.model.replaceRegexes
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock
import me.rerere.rikkahub.ui.components.richtext.SelectableContent
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.pages.assistant.detail.roleplayCharacterPalette

/** Live computed USD wallet balances keyed by lowercased character name (or `"user"`). */
val LocalWalletBalances = compositionLocalOf<Map<String, Double>> { emptyMap() }

private val SideCharacterBubbleShape = RoundedCornerShape(
    topStart = 18.dp,
    topEnd = 6.dp,
    bottomStart = 18.dp,
    bottomEnd = 18.dp,
)

private val MainCharacterBubbleShape = RoundedCornerShape(
    topStart = 6.dp,
    topEnd = 20.dp,
    bottomStart = 20.dp,
    bottomEnd = 20.dp,
)

/**
 * Renders an individual character's message box inside a multi-character scene.
 * - **Main Character** (`isMainCharacter == true`): Left-aligned standard assistant surface.
 * - **Side Characters** (`isMainCharacter == false`, e.g., Father, Ali, Sarah): Right-aligned
 *   **opposite** the Main Character, styled as a visually distinct outlined tinted card with
 *   a vertical colored accent bar, initial avatar, and `Name · Age` badge so it never looks
 *   like the User bubble OR the Main Character bubble.
 */
@Composable
fun ChatMessageCharacterCard(
    speakerName: String,
    speakerAge: String,
    text: String,
    isMainCharacter: Boolean,
    assistant: Assistant?,
    modifier: Modifier = Modifier,
    streaming: Boolean = false,
    speakerId: String? = null,
    modelBadge: String? = null,
    moneyBadge: String? = null,
    onClickCitation: (String) -> Unit = {},
    onClick: (() -> Unit)? = null,
) {
    val settings = LocalSettings.current.displaySetting
    val colorScheme = MaterialTheme.colorScheme

    val displayText = remember(text, assistant) {
        text.replaceRegexes(
            assistant = assistant,
            scope = AssistantAffectScope.ASSISTANT,
            visual = true,
        )
    }

    if (isMainCharacter) {
        // Main character stays left-aligned with standard bubble styling
        Column(
            modifier = modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (settings.showAssistantBubble) {
                Surface(
                    shape = MainCharacterBubbleShape,
                    color = colorScheme.surfaceContainerHigh.copy(alpha = settings.bubbleOpacity),
                    modifier = Modifier
                        .padding(end = 28.dp)
                        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
                ) {
                    Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                        SelectableContent {
                            MarkdownBlock(
                                content = displayText,
                                streaming = streaming,
                                onClickCitation = onClickCitation,
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
                ) {
                    SelectableContent {
                        MarkdownBlock(
                            content = displayText,
                            streaming = streaming,
                            onClickCitation = onClickCitation,
                        )
                    }
                }
            }
        }
        return
    }

    // Resolve side character's stable accent palette
    val matchedChar = remember(speakerId, speakerName, assistant?.characters) {
        assistant?.characters?.firstOrNull { ch ->
            (speakerId != null && ch.id.toString() == speakerId) ||
                ch.name.trim().equals(speakerName.trim(), ignoreCase = true)
        }
    }
    val accentIndex = matchedChar?.accentColorIndex ?: defaultAccentColorIndex(speakerName)
    val palette = roleplayCharacterPalette(accentIndex, colorScheme)
    val resolvedAge = speakerAge.ifBlank { matchedChar?.age.orEmpty() }
    val label = buildString {
        append(speakerName)
        if (resolvedAge.isNotBlank()) append(" · $resolvedAge")
        if (!moneyBadge.isNullOrBlank()) append(" · $moneyBadge")
        if (!modelBadge.isNullOrBlank()) append(" · $modelBadge")
    }

    // Opposite side (Right-aligned) with completely distinct outlined card + accent stripe
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 32.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Speaker badge header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.accent.copy(alpha = 0.16f),
                border = BorderStroke(0.6.dp, palette.accent.copy(alpha = 0.40f)),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.24f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = speakerName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.accent,
                )
            }
        }

        Surface(
            shape = SideCharacterBubbleShape,
            color = palette.container.copy(alpha = settings.bubbleOpacity),
            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.42f)),
            modifier = Modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        ) {
            // Draw the distinctive 4dp accent bar directly via drawBehind instead of IntrinsicSize.Min
            // so long multi-paragraph BetterText replies never get visually clipped or cut off.
            val stripeColor = palette.accent.copy(alpha = 0.85f)
            Box(
                modifier = Modifier
                    .drawBehind {
                        val stripeWidth = 4.dp.toPx()
                        drawRect(
                            color = stripeColor,
                            topLeft = Offset(size.width - stripeWidth, 0f),
                            size = Size(stripeWidth, size.height),
                        )
                    }
                    .padding(start = 10.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides palette.content) {
                    SelectableContent {
                        MarkdownBlock(
                            content = displayText,
                            streaming = streaming,
                            onClickCitation = onClickCitation,
                        )
                    }
                }
            }
        }
    }
}

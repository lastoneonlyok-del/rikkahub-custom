package me.rerere.rikkahub.ui.components.message

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.rerere.ai.ui.SceneEventType
import me.rerere.ai.ui.UIMessagePart
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.Login03
import me.rerere.hugeicons.stroke.Logout03
import me.rerere.hugeicons.stroke.MoneyBag02
import me.rerere.hugeicons.stroke.Pin
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.formatUsd

/**
 * Centered sleek scene transition divider rendered inside the chat timeline when a character
 * enters (`JOIN`), leaves (`LEAVE`), or a narrator cue (`NARRATION`) occurs.
 */
@Composable
fun ChatMessageSceneEventDivider(
    event: UIMessagePart.SceneEvent,
    modifier: Modifier = Modifier,
) {
    // Silent live telemetry events update the top Feeling Meter HUD without cluttering chat messages
    if (event.eventType == SceneEventType.FEELINGS) return

    val colorScheme = MaterialTheme.colorScheme
    val isDoorLocked = event.doorLocked == true || event.doorAction.equals("lock", ignoreCase = true)
    val (icon, containerColor, contentColor, borderColor) = when (event.eventType) {
        SceneEventType.JOIN -> Quadruple(
            HugeIcons.Login03,
            colorScheme.primaryContainer.copy(alpha = 0.55f),
            colorScheme.onPrimaryContainer,
            colorScheme.primary.copy(alpha = 0.30f),
        )

        SceneEventType.LEAVE -> Quadruple(
            HugeIcons.Logout03,
            colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
            colorScheme.onSurfaceVariant,
            colorScheme.outlineVariant.copy(alpha = 0.6f),
        )

        SceneEventType.NARRATION -> Quadruple(
            HugeIcons.Sparkles,
            colorScheme.secondaryContainer.copy(alpha = 0.45f),
            colorScheme.onSecondaryContainer,
            colorScheme.secondary.copy(alpha = 0.25f),
        )

        SceneEventType.LOCATION -> Quadruple(
            HugeIcons.Pin,
            colorScheme.tertiaryContainer.copy(alpha = 0.62f),
            colorScheme.onTertiaryContainer,
            colorScheme.tertiary.copy(alpha = 0.32f),
        )

        SceneEventType.MONEY -> Quadruple(
            HugeIcons.MoneyBag02,
            androidx.compose.ui.graphics.Color(0xFF1B5E20).copy(alpha = 0.16f),
            androidx.compose.ui.graphics.Color(0xFF2E7D32),
            androidx.compose.ui.graphics.Color(0xFF2E7D32).copy(alpha = 0.38f),
        )

        SceneEventType.DOOR -> if (isDoorLocked) {
            Quadruple(
                HugeIcons.Key01,
                androidx.compose.ui.graphics.Color(0xFFB71C1C).copy(alpha = 0.15f),
                androidx.compose.ui.graphics.Color(0xFFD32F2F),
                androidx.compose.ui.graphics.Color(0xFFD32F2F).copy(alpha = 0.42f),
            )
        } else {
            Quadruple(
                HugeIcons.Key01,
                colorScheme.tertiaryContainer.copy(alpha = 0.58f),
                colorScheme.onTertiaryContainer,
                colorScheme.tertiary.copy(alpha = 0.36f),
            )
        }

        SceneEventType.FEELINGS -> Quadruple(
            HugeIcons.Sparkles,
            colorScheme.surfaceContainerHigh,
            colorScheme.onSurfaceVariant,
            colorScheme.outlineVariant,
        )
    }

    val title = when (event.eventType) {
        SceneEventType.JOIN -> {
            val label = if (event.characterAge.isNotBlank()) {
                "${event.characterName} · ${event.characterAge}"
            } else {
                event.characterName
            }
            stringResource(R.string.scene_event_joined, label)
        }

        SceneEventType.LEAVE -> stringResource(R.string.scene_event_left, event.characterName)
        SceneEventType.NARRATION -> ""
        SceneEventType.LOCATION -> buildString {
            if (event.characterName.isNotBlank()) {
                append("${event.characterName} → ")
            }
            append(event.locationName.ifBlank { "Environment Updated" })
            val meta = listOf(
                event.timeOfDay,
                event.doorState.takeIf { it.isNotBlank() }?.let { "Door: $it" }.orEmpty(),
            ).filter { it.isNotBlank() }
            if (meta.isNotEmpty()) append(" · ${meta.joinToString(" · ")}")
        }
        SceneEventType.MONEY -> buildString {
            val from = event.moneyFromName.ifBlank { "Someone" }
            val to = event.moneyToName.ifBlank { "someone" }
            append("$from → $to · ${formatUsd(event.moneyAmount)}")
            if (event.moneyNote.isNotBlank()) append(" (${event.moneyNote})")
        }
        SceneEventType.DOOR -> buildString {
            val room = event.locationName.ifBlank { "Room" }
            when {
                isDoorLocked -> append("🔒 $room · Door Locked")
                event.doorAction.equals("knock", ignoreCase = true) ->
                    append("🚪 ${event.characterName.ifBlank { "Someone" }} knocked on $room")
                event.doorLocked == false || event.doorAction.equals("unlock", ignoreCase = true) ->
                    append("🔓 $room · Door Unlocked")
                event.doorAction.equals("open", ignoreCase = true) ->
                    append("🚪 $room · Door Opened")
                else -> append("🚪 $room · ${event.doorState.ifBlank { "Door Updated" }}")
            }
            if (isDoorLocked && event.characterName.isNotBlank()) {
                append(" (${event.characterName})")
            }
        }
        SceneEventType.FEELINGS -> ""
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                color = borderColor,
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = containerColor,
                border = BorderStroke(0.8.dp, borderColor),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = contentColor,
                    )
                    Text(
                        text = title.ifBlank { event.description },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = contentColor,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                color = borderColor,
            )
        }
        if (title.isNotBlank() && event.description.isNotBlank()) {
            Text(
                text = event.description,
                style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

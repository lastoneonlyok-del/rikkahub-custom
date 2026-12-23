package me.rerere.rikkahub.data.ai.transformers

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import kotlin.time.Clock
import kotlin.time.Instant

private val SUPPORTED_OPEN_TAGS = listOf(
    "<rp_thinking>",
    "<rp-thinking>",
    "<roleplay_thinking>",
    "<rp_thought>",
    "<inner_thoughts>",
    "<inner_thinking>",
    "<character_thoughts>",
)

private val SUPPORTED_CLOSE_TAGS = listOf(
    "</rp_thinking>",
    "</rp-thinking>",
    "</roleplay_thinking>",
    "</rp_thought>",
    "</inner_thoughts>",
    "</inner_thinking>",
    "</character_thoughts>",
)

// Matches `<rp_thinking speaker="Name">...</rp_thinking>` (and common model variants) with optional speaker attr.
// Also stops cleanly before `<feelings` or `<scene_event` if an unclosed thinking block occurs during streaming.
private val ROLEPLAY_THINKING_REGEX = Regex(
    pattern = "<(rp_thinking|rp-thinking|roleplay_thinking|rp_thought|inner_thoughts|inner_thinking|character_thoughts)(?:\\s+speaker\\s*=\\s*\"([^\"]+)\")?[^>]*>([\\s\\S]*?)(</\\1>|(?=<(?:feelings|feeling_meter|feelings_update|scene_event)\\b)|$)",
    options = setOf(RegexOption.IGNORE_CASE),
)

// Detects stray orphaned opening/closing tags in case a model forgets a matching tag
private val STRAY_TAG_REGEX = Regex(
    pattern = "</?(?:rp_thinking|rp-thinking|roleplay_thinking|rp_thought|inner_thoughts|inner_thinking|character_thoughts)[^>]*>",
    options = setOf(RegexOption.IGNORE_CASE),
)

// Detects leaked snapshot metadata lines that the model mistakenly emitted OUTSIDE `<rp_thinking>`, e.g.:
// "Mood: Slightly nervous | Focus: Their smile | Trust: 64%"
// "**Mood**: Guarded → Softening"
// "**Mood**: Slightly shy"
private val LEAKED_SNAPSHOT_PIPE_REGEX = Regex(
    pattern = "^\\s*(?:[-*•]\\s*)?(?:\\*\\*)?(?:mood|emotion|emotions|feeling|feelings|vibe|state|focus|trust|tension|energy|distance|suspicion|heart|conflict)(?:\\*\\*)?\\s*[:：].*\\|.*(?:mood|vibe|focus|trust|tension|energy|distance|suspicion|heart|conflict|state|emotion|feeling).*$",
    options = setOf(RegexOption.IGNORE_CASE),
)

private val LEAKED_SNAPSHOT_SINGLE_REGEX = Regex(
    pattern = "^\\s*(?:[-*•]\\s*)?(?:\\*\\*)?(?:mood|vibe|inner\\s*mood|current\\s*mood|emotional\\s*state)(?:\\*\\*)?\\s*[:：]\\s*(.+)$",
    options = setOf(RegexOption.IGNORE_CASE),
)

// Partial leaked prefix while streaming (e.g., "Mood: Sl" or "**Mood") so it doesn't flicker in chat
private val PARTIAL_LEAKED_PREFIX_REGEX = Regex(
    pattern = "^\\s*(?:[-*•]\\s*)?(?:\\*\\*)?(?:m(?:o(?:o(?:d)?)?)?|v(?:i(?:b(?:e)?)?)?)(?:\\*\\*)?\\s*[:：]?[^\\n]{0,40}$",
    options = setOf(RegexOption.IGNORE_CASE),
)

/**
 * Extracts `<rp_thinking>...</rp_thinking>` (and compatible variants) from assistant responses
 * into dedicated [UIMessagePart.RoleplayThinking] parts placed AFTER the direct reply.
 *
 * Also defends against models that accidentally leak `Mood: ... | Focus: ...` snapshot lines
 * or stray closing tags outside `<rp_thinking>` by cleanly moving leaked snapshot metadata
 * into the thinking panel and removing it from the main chat message.
 */
object RoleplayThinkingTransformer : OutputMessageTransformer {
    override suspend fun visualTransform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        return messages.transformRoleplayThinkingTags(
            now = Clock.System.now(),
            generationFinished = false,
            expectRoleplayThinking = ctx.assistant.enableRoleplayThinking,
        )
    }

    override suspend fun onGenerationFinish(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        return messages.transformRoleplayThinkingTags(
            now = Clock.System.now(),
            generationFinished = true,
            expectRoleplayThinking = ctx.assistant.enableRoleplayThinking,
        )
    }
}

internal fun List<UIMessage>.transformRoleplayThinkingTags(
    now: Instant,
    generationFinished: Boolean,
    expectRoleplayThinking: Boolean = false,
): List<UIMessage> = map { message ->
    if (message.role != MessageRole.ASSISTANT) {
        return@map message
    }

    val finalizedParts = if (generationFinished) {
        message.parts.map { part ->
            if (part is UIMessagePart.RoleplayThinking && part.finishedAt == null) {
                part.copy(finishedAt = now)
            } else {
                part
            }
        }
    } else {
        message.parts
    }

    val alreadyHasRoleplayThinking = finalizedParts.any { it is UIMessagePart.RoleplayThinking }
    val defaultCreatedAt = message.createdAt.toInstant(timeZone = TimeZone.currentSystemDefault())

    val outputParts = mutableListOf<UIMessagePart>()
    val extractedThinkingParts = mutableListOf<UIMessagePart.RoleplayThinking>()
    val leakedSnapshotLines = mutableListOf<String>()
    var modified = finalizedParts !== message.parts

    for (part in finalizedParts) {
        if (part is UIMessagePart.RoleplayThinking) {
            extractedThinkingParts.add(part)
            continue
        }
        if (part !is UIMessagePart.Text) {
            outputParts.add(part)
            continue
        }

        val original = part.text
        var working = original

        // 1. Extract explicit <rp_thinking>...</rp_thinking> blocks (always parse new tags even if another exists)
        val matches = ROLEPLAY_THINKING_REGEX.findAll(working).toList()
        if (matches.isNotEmpty()) {
            modified = true
            val sb = StringBuilder()
            var cursor = 0
            for (match in matches) {
                if (match.range.first > cursor) {
                    sb.append(working, cursor, match.range.first)
                }
                cursor = match.range.last + 1

                val speakerAttr = match.groups[2]?.value?.trim()?.takeIf { it.isNotEmpty() }
                val rawThinking = match.groupValues[3]
                val closingTag = match.groups[4]?.value.orEmpty()
                val hasClosingTag = closingTag.startsWith("</")
                val cleanedThinking = if (!hasClosingTag && !generationFinished) {
                    stripTrailingPartialCloseTag(rawThinking).trim()
                } else {
                    rawThinking.trim()
                }
                if (cleanedThinking.isNotEmpty() || !hasClosingTag) {
                    extractedThinkingParts.add(
                        UIMessagePart.RoleplayThinking(
                            thinking = cleanedThinking,
                            createdAt = defaultCreatedAt,
                            finishedAt = if (generationFinished || hasClosingTag) now else null,
                            speakerName = speakerAttr,
                        )
                    )
                }
            }
            if (cursor < working.length) {
                sb.append(working, cursor, working.length)
            }
            working = sb.toString()
        }

        // 2. Strip any stray orphaned opening/closing tags
        if (STRAY_TAG_REGEX.containsMatchIn(working)) {
            working = STRAY_TAG_REGEX.replace(working, "")
            modified = true
        }

        // 3. Detect and relocate leaked Mood/snapshot lines ONLY when roleplay thinking is active
        //    OR when a line clearly matches the pipe-separated snapshot format.
        val lines = working.lines()
        val keptLines = mutableListOf<String>()
        for ((idx, line) in lines.withIndex()) {
            val isPipeSnapshot = LEAKED_SNAPSHOT_PIPE_REGEX.matches(line)
            val isSingleMoodLeak = expectRoleplayThinking && LEAKED_SNAPSHOT_SINGLE_REGEX.matches(line) &&
                !isDialogueLine(line)
            val isLastStreamingPartialMood = !generationFinished && expectRoleplayThinking &&
                idx == lines.lastIndex &&
                PARTIAL_LEAKED_PREFIX_REGEX.matches(line) &&
                (line.contains(':') || line.startsWith("Mood", ignoreCase = true) || line.startsWith("**Mood", ignoreCase = true))

            when {
                isPipeSnapshot || isSingleMoodLeak -> {
                    leakedSnapshotLines.add(line.trim())
                    modified = true
                }
                isLastStreamingPartialMood -> {
                    // Hold back incomplete leaked "Mood: ..." prefix while streaming
                    modified = true
                }
                else -> keptLines.add(line)
            }
        }
        working = keptLines.joinToString("\n")

        // 4. While streaming, hide an incomplete trailing opening tag (e.g. "Hello!\n<rp_th")
        if (!generationFinished && expectRoleplayThinking) {
            val stripped = stripTrailingPartialOpenTag(working)
            if (stripped != working) {
                working = stripped
                modified = true
            }
        }

        val cleanedText = working.trim()
        if (cleanedText != original.trim() || original != working) {
            modified = true
        }
        if (cleanedText.isNotEmpty()) {
            outputParts.add(part.copy(text = cleanedText))
        }
    }

    // Merge any leaked snapshot lines into the thinking panel (or create one so info isn't lost!)
    if (leakedSnapshotLines.isNotEmpty()) {
        val leakedHeader = leakedSnapshotLines.joinToString("\n")
        if (extractedThinkingParts.isNotEmpty()) {
            val last = extractedThinkingParts.last()
            val merged = if (last.thinking.contains(leakedHeader)) {
                last.thinking
            } else if (last.thinking.isBlank()) {
                leakedHeader
            } else {
                "$leakedHeader\n${last.thinking}"
            }
            extractedThinkingParts[extractedThinkingParts.lastIndex] = last.copy(thinking = merged)
        } else {
            extractedThinkingParts.add(
                UIMessagePart.RoleplayThinking(
                    thinking = leakedHeader,
                    createdAt = defaultCreatedAt,
                    finishedAt = if (generationFinished) now else null,
                )
            )
        }
    }

    if (!modified) {
        return@map message
    }

    // Place direct reply content FIRST, and RoleplayThinking AFTER it (at the bottom)
    message.copy(
        parts = outputParts + extractedThinkingParts
    )
}

/** Avoid accidentally stripping real spoken dialogue like `"Mood: you're smiling!"`. */
private fun isDialogueLine(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed.startsWith("\"") || trimmed.startsWith("“") || trimmed.startsWith("'")
}

private fun stripTrailingPartialOpenTag(text: String): String {
    val lastLt = text.lastIndexOf('<')
    if (lastLt < 0) return text
    val suffix = text.substring(lastLt).lowercase()
    val isPartialOpen = SUPPORTED_OPEN_TAGS.any { tag ->
        suffix.length < tag.length && tag.startsWith(suffix)
    }
    return if (isPartialOpen) text.substring(0, lastLt) else text
}

private fun stripTrailingPartialCloseTag(content: String): String {
    val lastLt = content.lastIndexOf('<')
    if (lastLt < 0) return content
    val suffix = content.substring(lastLt).lowercase()
    val isPartialClose = SUPPORTED_CLOSE_TAGS.any { tag ->
        suffix.length < tag.length && tag.startsWith(suffix)
    }
    return if (isPartialClose) content.substring(0, lastLt) else content
}

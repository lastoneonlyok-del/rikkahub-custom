package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.SceneEventType
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.FeelingType
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.encodeFeelingsData

// Matches `<feelings ... />` or `<feelings ...>...</feelings>` (also `<feeling_meter ... />`)
private val FEELINGS_TAG_REGEX = Regex(
    pattern = "<(?:feelings|feeling_meter|feelings_update)(\\s+[^>]*)?(?:/>|>([\\s\\S]*?)</(?:feelings|feeling_meter|feelings_update)>)",
    options = setOf(RegexOption.IGNORE_CASE),
)

// Lookahead stop prevents an unclosed <speaker> or <scene_event> from swallowing subsequent
// <speaker>, <scene_event>, <feelings>, or <rp_thinking> blocks (losing replies or Inner Thoughts).
private val BLOCK_TAG_REGEX = Regex(
    pattern = "<(speaker|scene_event)(\\s+[^>]*)?>([\\s\\S]*?)(</\\1>|(?=<(?:speaker|scene_event|feelings|feeling_meter|feelings_update|rp_thinking|rp-thinking|roleplay_thinking|rp_thought|inner_thoughts|inner_thinking|character_thoughts)\\b)|$)",
    options = setOf(RegexOption.IGNORE_CASE),
)

private val STRAY_MC_CLOSE_REGEX = Regex(
    pattern = "</?(?:speaker|scene_event|feelings|feeling_meter|feelings_update)[^>]*>",
    options = setOf(RegexOption.IGNORE_CASE),
)

private val ATTR_REGEX = Regex(
    pattern = "([a-zA-Z_][a-zA-Z0-9_-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([+-]?\\d+%?))",
)

private val SUPPORTED_MC_OPEN_PREFIXES = listOf(
    "<speaker",
    "<scene_event",
    "<feelings",
    "<feeling_meter",
    "<feelings_update",
)

private val SUPPORTED_MC_CLOSE_TAGS = listOf(
    "</speaker>",
    "</scene_event>",
    "</feelings>",
    "</feeling_meter>",
    "</feelings_update>",
)

/**
 * Parses `<speaker name="..." role="main|side" age="...">...</speaker>` and
 * `<scene_event type="join|leave|narration" name="..." age="..." relationship="..." prompt="...">...</scene_event>`
 * into dedicated [UIMessagePart.CharacterMessage] and [UIMessagePart.SceneEvent] parts
 * during live streaming and on generation completion.
 *
 * Plain text without these tags falls back safely to a regular [UIMessagePart.Text].
 * Unclosed tags stop cleanly before the next block tag so no character reply or thinking is ever swallowed.
 */
object MultiCharacterTransformer : OutputMessageTransformer {
    override suspend fun visualTransform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        return messages.transformMultiCharacterTags(
            mainCharacterName = ctx.assistant.name,
            knownCharacters = ctx.assistant.characters,
            generationFinished = false,
            expectMultiCharacter = ctx.assistant.enableMultiCharacter || ctx.assistant.enableFeelingMeter,
        )
    }

    override suspend fun onGenerationFinish(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        return messages.transformMultiCharacterTags(
            mainCharacterName = ctx.assistant.name,
            knownCharacters = ctx.assistant.characters,
            generationFinished = true,
            expectMultiCharacter = ctx.assistant.enableMultiCharacter || ctx.assistant.enableFeelingMeter,
        )
    }
}

internal fun List<UIMessage>.transformMultiCharacterTags(
    mainCharacterName: String,
    knownCharacters: List<RoleplayCharacter>,
    generationFinished: Boolean,
    expectMultiCharacter: Boolean = false,
): List<UIMessage> = map { message ->
    if (message.role != MessageRole.ASSISTANT) return@map message

    val byLowerName = knownCharacters.associateBy { it.name.trim().lowercase() }
    val mainLower = mainCharacterName.trim().lowercase()

    val newParts = mutableListOf<UIMessagePart>()
    var modified = false

    for (part in message.parts) {
        if (part is UIMessagePart.RoleplayThinking) {
            val thinkingFeelings = FEELINGS_TAG_REGEX.findAll(part.thinking).toList()
            if (thinkingFeelings.isNotEmpty()) {
                modified = true
                val cleanedThinking = FEELINGS_TAG_REGEX.replace(part.thinking, "").trim()
                newParts.add(part.copy(thinking = cleanedThinking))
                thinkingFeelings.forEach { fMatch ->
                    val attrs = parseAttributes(fMatch.groupValues[1])
                    val body = fMatch.groupValues[2].trim()
                    val speakerName = (attrs["speaker"] ?: attrs["name"] ?: attrs["character"]).orEmpty().trim()
                        .ifBlank { part.speakerName.orEmpty().ifBlank { message.speakerName.orEmpty().ifBlank { mainCharacterName } } }
                    val matchedChar = byLowerName[speakerName.lowercase()]
                    val updates = linkedMapOf<FeelingType, String>()
                    attrs.forEach { (k, v) ->
                        if (k !in setOf("speaker", "name", "character", "type")) {
                            FeelingType.fromKey(k)?.let { feeling -> updates[feeling] = v }
                        }
                    }
                    val encoded = when {
                        updates.isNotEmpty() -> encodeFeelingsData(updates)
                        attrs["feelings"]?.isNotBlank() == true -> attrs["feelings"]!!.trim()
                        attrs["data"]?.isNotBlank() == true -> attrs["data"]!!.trim()
                        body.isNotBlank() -> body
                        else -> ""
                    }
                    if (encoded.isNotBlank()) {
                        newParts.add(
                            UIMessagePart.SceneEvent(
                                eventType = SceneEventType.FEELINGS,
                                characterName = speakerName,
                                characterId = matchedChar?.id?.toString(),
                                feelingsData = encoded,
                            )
                        )
                    }
                }
            } else {
                newParts.add(part)
            }
            continue
        }
        if (part !is UIMessagePart.Text) {
            newParts.add(part)
            continue
        }

        var text = part.text
        // 0. Extract `<feelings speaker="..." happy="72" hot="55" ... />` tags cleanly first!
        val feelingsMatches = FEELINGS_TAG_REGEX.findAll(text).toList()
        if (feelingsMatches.isNotEmpty()) {
            modified = true
            val stripped = StringBuilder()
            var fCursor = 0
            for (fMatch in feelingsMatches) {
                if (fMatch.range.first > fCursor) {
                    stripped.append(text, fCursor, fMatch.range.first)
                }
                fCursor = fMatch.range.last + 1
                val attrs = parseAttributes(fMatch.groupValues[1])
                val body = fMatch.groupValues[2].trim()
                val speakerName = (attrs["speaker"] ?: attrs["name"] ?: attrs["character"]).orEmpty().trim()
                    .ifBlank { message.speakerName.orEmpty().ifBlank { mainCharacterName } }
                val matchedChar = byLowerName[speakerName.lowercase()]
                val updates = linkedMapOf<FeelingType, String>()
                attrs.forEach { (k, v) ->
                    if (k !in setOf("speaker", "name", "character", "type")) {
                        FeelingType.fromKey(k)?.let { feeling -> updates[feeling] = v }
                    }
                }
                val encoded = when {
                    updates.isNotEmpty() -> encodeFeelingsData(updates)
                    attrs["feelings"]?.isNotBlank() == true -> attrs["feelings"]!!.trim()
                    attrs["data"]?.isNotBlank() == true -> attrs["data"]!!.trim()
                    body.isNotBlank() -> body
                    else -> ""
                }
                if (encoded.isNotBlank()) {
                    newParts.add(
                        UIMessagePart.SceneEvent(
                            eventType = SceneEventType.FEELINGS,
                            characterName = speakerName,
                            characterId = matchedChar?.id?.toString(),
                            feelingsData = encoded,
                        )
                    )
                }
            }
            if (fCursor < text.length) {
                stripped.append(text, fCursor, text.length)
            }
            text = stripped.toString()
        }

        val matches = BLOCK_TAG_REGEX.findAll(text).toList()
        if (matches.isEmpty()) {
            var cleaned = text
            if (STRAY_MC_CLOSE_REGEX.containsMatchIn(cleaned)) {
                cleaned = STRAY_MC_CLOSE_REGEX.replace(cleaned, "")
                modified = true
            }
            if (!generationFinished && expectMultiCharacter) {
                val stripped = stripTrailingPartialMcTag(cleaned)
                if (stripped != cleaned) {
                    modified = true
                    cleaned = stripped
                }
            }
            val trimmed = cleaned.trimEnd()
            if (trimmed.isNotEmpty()) {
                newParts.add(if (trimmed != text) part.copy(text = trimmed) else part)
            } else if (cleaned != text) {
                modified = true
            }
            continue
        }

        modified = true
        var cursor = 0
        for (match in matches) {
            if (match.range.first > cursor) {
                val between = STRAY_MC_CLOSE_REGEX.replace(
                    text.substring(cursor, match.range.first),
                    "",
                ).trim()
                if (between.isNotEmpty()) {
                    newParts.add(UIMessagePart.Text(between))
                }
            }
            cursor = match.range.last + 1

            val tagName = match.groupValues[1].lowercase()
            val attrString = match.groupValues[2]
            val attrs = parseAttributes(attrString)
            val closingTag = match.groups[4]?.value.orEmpty()
            val hasClosing = closingTag.startsWith("</")
            val rawBody = match.groupValues[3]
            val cleanBody = if (!hasClosing && !generationFinished) {
                stripTrailingPartialMcCloseTag(rawBody).trim()
            } else {
                rawBody.trim()
            }

            when (tagName) {
                "speaker" -> {
                    val speakerName = attrs["name"].orEmpty().trim().ifBlank {
                        mainCharacterName.ifBlank { "Assistant" }
                    }
                    val roleAttr = attrs["role"].orEmpty().lowercase()
                    val matchedChar = byLowerName[speakerName.lowercase()]
                    val isMain = roleAttr == "main" ||
                        (roleAttr != "side" && mainLower.isNotEmpty() && speakerName.lowercase() == mainLower) ||
                        (roleAttr.isEmpty() && matchedChar == null && mainLower.isEmpty())
                    val age = attrs["age"].orEmpty().trim().ifBlank { matchedChar?.age.orEmpty() }
                    if (cleanBody.isNotEmpty() || !hasClosing) {
                        newParts.add(
                            UIMessagePart.CharacterMessage(
                                speakerName = speakerName,
                                text = cleanBody,
                                speakerId = if (isMain) null else matchedChar?.id?.toString(),
                                speakerAge = if (isMain) "" else age,
                                isMainCharacter = isMain,
                            )
                        )
                    }
                }

                "scene_event" -> {
                    val typeAttr = attrs["type"].orEmpty().lowercase()
                    val eventType = when (typeAttr) {
                        "leave", "exit", "left" -> SceneEventType.LEAVE
                        "location", "move", "room", "environment", "env" -> SceneEventType.LOCATION
                        "money", "pay", "transfer", "give_money", "cash" -> SceneEventType.MONEY
                        "door", "lock", "unlock", "knock" -> SceneEventType.DOOR
                        "feelings", "feeling", "mood", "meter" -> SceneEventType.FEELINGS
                        "narration", "scene", "note" -> SceneEventType.NARRATION
                        else -> SceneEventType.JOIN
                    }
                    val charName = (attrs["name"] ?: attrs["character"] ?: attrs["speaker"]).orEmpty().trim()
                    val matchedChar = byLowerName[charName.lowercase()]
                    val age = attrs["age"].orEmpty().trim().ifBlank { matchedChar?.age.orEmpty() }
                    val relationship = attrs["relationship"].orEmpty().trim()
                        .ifBlank { matchedChar?.relationship.orEmpty() }
                    val charPrompt = attrs["prompt"].orEmpty().trim()
                    val locName = (attrs["location"] ?: attrs["room"] ?: attrs["place"]).orEmpty().trim()
                    val locDetails = (attrs["details"] ?: attrs["description"]).orEmpty().trim()
                    val timeOfDay = attrs["time"].orEmpty().trim()
                    val lighting = attrs["lighting"].orEmpty().trim()
                    val weather = attrs["weather"].orEmpty().trim()
                    val atmosphere = attrs["atmosphere"].orEmpty().trim()
                    val ambientSounds = attrs["sounds"].orEmpty().trim()
                    val doorState = attrs["door"].orEmpty().trim()
                    val doorAction = (attrs["action"] ?: if (typeAttr in setOf("lock", "unlock", "knock")) typeAttr else "").trim().lowercase()
                    val doorLocked: Boolean? = when {
                        attrs["locked"]?.lowercase() == "true" -> true
                        attrs["locked"]?.lowercase() == "false" -> false
                        doorAction == "lock" || doorAction == "locked" -> true
                        doorAction == "unlock" || doorAction == "unlocked" || doorAction == "open" -> false
                        doorState.contains("unlock", ignoreCase = true) || doorState.contains("open", ignoreCase = true) -> false
                        doorState.contains("lock", ignoreCase = true) -> true
                        else -> null
                    }
                    val feelingUpdates = linkedMapOf<FeelingType, String>()
                    attrs.forEach { (k, v) ->
                        if (k !in setOf("type", "name", "character", "speaker", "age", "relationship", "prompt", "location", "room", "place", "details", "description", "time", "lighting", "weather", "atmosphere", "sounds", "door", "action", "locked", "move_with_cast", "from", "sender", "to", "recipient", "note", "reason", "amount", "value", "usd", "feelings", "data")) {
                            FeelingType.fromKey(k)?.let { feelingUpdates[it] = v }
                        }
                    }
                    val feelingsPayload = when {
                        feelingUpdates.isNotEmpty() -> encodeFeelingsData(feelingUpdates)
                        !attrs["feelings"].isNullOrBlank() -> attrs["feelings"]!!.trim()
                        !attrs["data"].isNullOrBlank() -> attrs["data"]!!.trim()
                        eventType == SceneEventType.FEELINGS && cleanBody.isNotBlank() -> cleanBody
                        else -> ""
                    }
                    val moveWithCast = attrs["move_with_cast"]?.lowercase() != "false"
                    val moneyFromName = (attrs["from"] ?: attrs["sender"]).orEmpty().trim()
                    val moneyToName = (attrs["to"] ?: attrs["recipient"]).orEmpty().trim()
                    val moneyNote = (attrs["note"] ?: attrs["reason"]).orEmpty().trim()
                    val rawAmount = (attrs["amount"] ?: attrs["value"] ?: attrs["usd"]).orEmpty()
                        .replace("$", "")
                        .replace(",", "")
                        .trim()
                    val moneyAmount = rawAmount.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                    val moneyFromId = byLowerName[moneyFromName.lowercase()]?.id?.toString()
                    val moneyToId = byLowerName[moneyToName.lowercase()]?.id?.toString()
                    if (charName.isNotEmpty() || locName.isNotEmpty() || moneyAmount > 0.0 || feelingsPayload.isNotEmpty() || doorAction.isNotEmpty() || cleanBody.isNotEmpty()) {
                        newParts.add(
                            UIMessagePart.SceneEvent(
                                eventType = eventType,
                                characterName = charName,
                                description = if (eventType == SceneEventType.FEELINGS) "" else cleanBody,
                                characterId = matchedChar?.id?.toString(),
                                characterAge = age,
                                relationship = relationship,
                                characterPrompt = charPrompt,
                                locationName = locName,
                                locationDetails = locDetails,
                                timeOfDay = timeOfDay,
                                lighting = lighting,
                                weather = weather,
                                atmosphere = atmosphere,
                                ambientSounds = ambientSounds,
                                doorState = doorState,
                                moveWithCast = moveWithCast,
                                moneyAmount = moneyAmount,
                                moneyFromName = moneyFromName,
                                moneyToName = moneyToName,
                                moneyNote = moneyNote,
                                moneyFromId = moneyFromId,
                                moneyToId = moneyToId,
                                doorLocked = doorLocked,
                                doorAction = doorAction,
                                feelingsData = feelingsPayload,
                            )
                        )
                    }
                }
            }
        }

        if (cursor < text.length) {
            var trailing = STRAY_MC_CLOSE_REGEX.replace(text.substring(cursor), "")
            if (!generationFinished && expectMultiCharacter) {
                trailing = stripTrailingPartialMcTag(trailing)
            }
            val cleanedTrailing = trailing.trim()
            if (cleanedTrailing.isNotEmpty()) {
                newParts.add(UIMessagePart.Text(cleanedTrailing))
            }
        }
    }

    if (!modified) return@map message
    message.copy(parts = newParts)
}

private fun parseAttributes(attrString: String): Map<String, String> {
    if (attrString.isBlank()) return emptyMap()
    val result = mutableMapOf<String, String>()
    ATTR_REGEX.findAll(attrString).forEach { m ->
        val key = m.groupValues[1].lowercase()
        val value = m.groupValues[2].ifEmpty { m.groupValues[3] }.ifEmpty { m.groupValues[4] }
        result[key] = value
    }
    return result
}

private fun stripTrailingPartialMcTag(text: String): String {
    val lastLt = text.lastIndexOf('<')
    if (lastLt < 0) return text
    val suffix = text.substring(lastLt).lowercase()
    val isPartial = SUPPORTED_MC_OPEN_PREFIXES.any { prefix ->
        suffix.length < prefix.length && prefix.startsWith(suffix)
    } || SUPPORTED_MC_OPEN_PREFIXES.any { prefix ->
        suffix.startsWith(prefix) && !suffix.contains('>')
    }
    return if (isPartial) text.substring(0, lastLt) else text
}

private fun stripTrailingPartialMcCloseTag(content: String): String {
    val lastLt = content.lastIndexOf('<')
    if (lastLt < 0) return content
    val suffix = content.substring(lastLt).lowercase()
    val isPartialClose = SUPPORTED_MC_CLOSE_TAGS.any { tag ->
        suffix.length < tag.length && tag.startsWith(suffix)
    }
    return if (isPartialClose) content.substring(0, lastLt) else content
}

package me.rerere.rikkahub.data.ai.prompts

import me.rerere.rikkahub.data.ai.SceneTimelineState
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.SceneLocation
import me.rerere.rikkahub.data.model.SceneReplyTarget

/**
 * Builds the rich live **Environment & Spatial Awareness** prompt block so EVERY character
 * (Main Character + ALL side characters) reads the exact current room, door state, privacy,
 * lighting, weather, ambient sounds, connected rooms, and where every character stands right now!
 */
fun buildEnvironmentAwarenessSection(
    timeline: SceneTimelineState,
    mainCharacterName: String,
    characters: List<RoleplayCharacter>,
    knownLocations: List<SceneLocation>,
    speakerName: String = "",
): String = buildString {
    val env = timeline.currentEnvironment
    val hasAnyPositions = timeline.characterLocations.isNotEmpty()
    if (!env.isConfigured && !hasAnyPositions) return@buildString

    val resolvedMain = mainCharacterName.trim().ifBlank { "Main Character" }
    val locDef = knownLocations.firstOrNull {
        env.currentLocation.isNotBlank() && it.name.trim().equals(env.currentLocation.trim(), ignoreCase = true)
    }

    appendLine("## Live Environment, Surroundings & Real Room Positions")
    if (env.currentLocation.isNotBlank()) {
        val cat = locDef?.category?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        appendLine("- **Current Scene Location (User)**: ${env.currentLocation}$cat")
    }
    if (speakerName.isNotBlank()) {
        val speakerLoc = timeline.locationOf(speakerName)
        if (speakerLoc.isNotBlank()) {
            val relation = if (env.currentLocation.isNotBlank() && speakerLoc.equals(env.currentLocation, ignoreCase = true)) {
                "same room as the user"
            } else {
                "DIFFERENT room from the user — respect distance, walls & closed doors!"
            }
            appendLine("- **Your Exact Position ($speakerName)**: $speakerLoc ($relation)")
        }
    }
    val roomDesc = env.description.ifBlank { locDef?.description.orEmpty() }
    if (roomDesc.isNotBlank()) appendLine("- **Surroundings & Layout**: $roomDesc")
    if (!locDef?.objectsAndDetails.isNullOrBlank()) {
        appendLine("- **Objects & Details Nearby**: ${locDef!!.objectsAndDetails}")
    }
    if (env.timeOfDay.isNotBlank()) appendLine("- **Time of Day**: ${env.timeOfDay}")
    val effLighting = env.lighting.ifBlank { locDef?.lighting.orEmpty() }
    if (effLighting.isNotBlank()) appendLine("- **Lighting**: $effLighting")
    if (env.weather.isNotBlank()) appendLine("- **Weather / Outside**: ${env.weather}")
    if (env.atmosphere.isNotBlank()) appendLine("- **Atmosphere / Vibe**: ${env.atmosphere}")
    if (env.ambientSounds.isNotBlank()) appendLine("- **Ambient Sounds**: ${env.ambientSounds}")
    if (!locDef?.temperature.isNullOrBlank()) {
        appendLine("- **Room Temperature**: ${locDef!!.temperature}")
    }
    val currentRoomLocked = env.isRoomLocked()
    val currentLockInfo = env.lockStateOf(env.currentLocation)
    val doorSummary = when {
        currentRoomLocked -> buildString {
            append("LOCKED FROM INSIDE")
            if (currentLockInfo.lockedBy.isNotBlank()) append(" (locked by ${currentLockInfo.lockedBy})")
        }
        env.doorState.isNotBlank() -> env.doorState
        else -> ""
    }
    if (doorSummary.isNotBlank()) appendLine("- **Door State**: $doorSummary")
    val allLockedRooms = env.roomLocks.entries
        .filter { it.value.locked }
        .map { (roomKey, st) ->
            val prettyName = knownLocations.firstOrNull { it.name.equals(roomKey, true) }?.name
                ?: roomKey.replaceFirstChar { it.uppercase() }
            if (st.lockedBy.isNotBlank()) "$prettyName (locked by ${st.lockedBy})" else "$prettyName (locked)"
        }
    if (allLockedRooms.isNotEmpty()) {
        appendLine("- **Locked Rooms Right Now**: ${allLockedRooms.joinToString(", ")}")
    }
    if (locDef != null) {
        appendLine("- **Privacy & Sound Rule**: ${locDef.soundPrivacy.label} — ${locDef.soundPrivacy.ruleText}")
        if (locDef.connectedTo.isNotEmpty()) {
            appendLine("- **Connected Adjacent Locations**: ${locDef.connectedTo.joinToString(", ")}")
        }
        if (locDef.keyHolders.isNotEmpty()) {
            appendLine("- **Spare Key Holders for ${locDef.name}**: ${locDef.keyHolders.joinToString(", ")}")
        }
    }
    if (env.extraNotes.isNotBlank()) appendLine("- **Extra Environment Notes**: ${env.extraNotes}")

    // Show every character's exact room position
    val positions = buildList {
        val mainLoc = timeline.locationOf(resolvedMain)
        if (mainLoc.isNotBlank()) add("$resolvedMain → $mainLoc")
        characters.filter { it.enabled }.forEach { ch ->
            val chLoc = timeline.locationOf(ch)
            if (chLoc.isNotBlank()) {
                val status = buildList {
                    if (timeline.isPresent(ch)) add("in scene") else add("away")
                    if (ch.isMuted) add("quiet/muted")
                }.joinToString(", ")
                add("${ch.name} → $chLoc ($status)")
            }
        }
    }
    if (positions.isNotEmpty()) {
        appendLine("- **Live Positions Right Now**: ${positions.joinToString(" | ")}")
    }
    if (knownLocations.isNotEmpty()) {
        appendLine("- **Known Map Locations**: ${knownLocations.joinToString(", ") { it.name }}")
    }
    if (currentRoomLocked || allLockedRooms.isNotEmpty()) {
        val speakerLoc = if (speakerName.isNotBlank()) timeline.locationOf(speakerName) else ""
        val speakerInsideCurrent = env.currentLocation.isBlank() ||
            speakerLoc.isBlank() ||
            speakerLoc.equals(env.currentLocation, ignoreCase = true)
        val hasSpareKey = speakerName.isNotBlank() &&
            locDef?.keyHolders?.any { it.equals(speakerName.trim(), ignoreCase = true) } == true
        appendLine("- **HARD DOOR-LOCK & BARRIER RULE**:")
        if (currentRoomLocked && !speakerInsideCurrent) {
            appendLine("  * **YOU ARE OUTSIDE A LOCKED DOOR**: The door to **${env.currentLocation}** is **LOCKED FROM INSIDE**${if (currentLockInfo.lockedBy.isNotBlank()) " by ${currentLockInfo.lockedBy}" else ""}.")
            if (hasSpareKey) {
                appendLine("  * You carry a spare key, so you MAY knock first or explicitly unlock it with `<scene_event type=\"door\" room=\"${env.currentLocation}\" action=\"unlock\" character=\"$speakerName\">Unlocked the door.</scene_event>` before entering.")
            } else {
                appendLine("  * You **CANNOT** walk inside, phase through the door, or see what is happening inside! Act realistically according to the locked door and surroundings: try the handle and feel it locked, knock on the door, call out through the closed door, ask to be let in, listen outside, wait in the hallway, or walk away depending on your personality & feelings.")
            }
        } else if (currentRoomLocked) {
            appendLine("  * **YOU ARE INSIDE A LOCKED ROOM**: You clearly know the door to **${env.currentLocation}** is **LOCKED FROM INSIDE**${if (currentLockInfo.lockedBy.isNotBlank()) " by ${currentLockInfo.lockedBy}" else ""}. Nobody outside can walk in without knocking or someone inside unlocking it. React naturally to the privacy, tension, or safety of the locked door.")
        }
        appendLine("  * If you physically lock, unlock, open, close, or knock on a door, emit `<scene_event type=\"door\" room=\"ExactRoomName\" action=\"lock|unlock|open|close|knock\" character=\"${speakerName.ifBlank { resolvedMain }}\">Short visible action.</scene_event>`.")
    }
    appendLine(
        "- **STRICT SPATIAL RULE**: Act, speak, move, and describe senses strictly matching this exact room, lighting, temperature, door lock state, privacy, and distance. Never teleport or pretend to see/hear through closed/locked doors or private rooms (like a bathroom). If someone physically walks to a different room right now, emit `<scene_event type=\"location\" location=\"ExactRoomName\" character=\"WhoMovedOrBlankForAll\">Short movement description.</scene_event>`."
    )
}.trimEnd()

/**
 * Builds the system prompt for a **SINGLE dedicated character AI turn** (either a side character
 * with its own AI model & private memory, OR the Main Character replying sequentially alongside
 * separate side-character AI bubbles).
 *
 * Because each character now runs its **OWN separate AI call** and gets its **OWN message bubble**,
 * responses are 100% full-length, in-character, and never crammed or cut in half!
 */
fun buildSingleCharacterTurnPrompt(
    speakerName: String,
    isMainCharacter: Boolean,
    mainCharacterName: String,
    character: RoleplayCharacter? = null,
    otherPresentNames: List<String>,
    awayCharacters: List<RoleplayCharacter>,
    timeline: SceneTimelineState,
    totalHistoryMessages: Int,
    autoGenerateCharacters: Boolean,
    enableInnerThoughts: Boolean,
    justSpokenByUserAsName: String? = null,
    isSkipTurn: Boolean = false,
    turnPosition: Int = 1,
    totalTurnsInSequence: Int = 1,
    previousSpeakersThisRound: List<String> = emptyList(),
): String = buildString {
    val resolvedMain = mainCharacterName.trim().ifBlank { "Main Character" }
    val cleanSpeaker = speakerName.trim().ifBlank { if (isMainCharacter) resolvedMain else "Character" }

    if (totalTurnsInSequence > 1) {
        appendLine("[Sequential Multi-Character Round — Turn $turnPosition of $totalTurnsInSequence]")
        when {
            turnPosition == 1 -> appendLine(
                "You are speaking **FIRST** in this round. Read the user's message and the scene carefully, then write a rich, complete, detailed reply as **$cleanSpeaker**."
            )
            turnPosition == totalTurnsInSequence && previousSpeakersThisRound.isNotEmpty() -> appendLine(
                "You are speaking **LAST ($turnPosition of $totalTurnsInSequence)** in this round. Read **ALL** witnessed messages—the user's message AND everything just spoken right above by **${previousSpeakersThisRound.joinToString(", ")}**—then write a rich, complete, detailed reply reacting to ALL of them naturally as **$cleanSpeaker**."
            )
            previousSpeakersThisRound.isNotEmpty() -> appendLine(
                "You are speaking **#$turnPosition of $totalTurnsInSequence** in this round. Read the user's message AND what **${previousSpeakersThisRound.joinToString(", ")}** just said right above, then react to BOTH naturally and in detail as **$cleanSpeaker**."
            )
        }
        appendLine()
    }

    if (isMainCharacter) {
        appendLine("[You Are: $cleanSpeaker (Main Character) — Separate AI Turn]")
        appendLine(
            "You are playing ONLY **$cleanSpeaker**. Any other characters in this scene have their OWN separate AI turns and their OWN separate message bubbles."
        )
        appendLine("1. Write ONLY **$cleanSpeaker's** own dialogue, actions, expressions, and reactions—do NOT write dialogue or speak for other characters!")
        appendLine("2. Do NOT wrap your reply in `<speaker>` tags; simply write **$cleanSpeaker's** FULL, natural, detailed reply directly.")
        if (otherPresentNames.isNotEmpty()) {
            appendLine(
                "3. Others currently in the scene with you: ${otherPresentNames.joinToString(", ")}. React naturally to what they and the user said."
            )
        }
        val eligibleAway = awayCharacters.filter { it.enabled && it.allowAutoEnter }
        if (eligibleAway.isNotEmpty()) {
            appendLine("4. Characters currently AWAY (do NOT pretend they know anything here yet):")
            eligibleAway.forEach { away ->
                val cond = away.entryCondition.trim().ifBlank { "when naturally fitting" }
                appendLine("   - ${away.displayLabel}${if (away.relationship.isNotBlank()) " (${away.relationship})" else ""} — can enter if: $cond")
            }
            appendLine(
                "   If one of them should naturally walk in right now, emit `<scene_event type=\"join\" name=\"ExactName\" age=\"Age\" relationship=\"Relation\">Short visible entrance action.</scene_event>` — the app will immediately give them their OWN separate AI reply right after yours!"
            )
        }
        if (autoGenerateCharacters) {
            appendLine(
                "5. If the story calls for a BRAND-NEW character not in the cast yet, you may introduce them with `<scene_event type=\"join\" name=\"Name\" age=\"Age\" relationship=\"Relation\" prompt=\"Personality, speech style, and backstory.\">Short entrance action.</scene_event>`. The app will save them automatically and let them speak in their own separate bubble!"
            )
        }
    } else {
        val ch = character
        val agePart = if (!ch?.age.isNullOrBlank()) " (Age ${ch!!.age})" else ""
        val relPart = if (!ch?.relationship.isNullOrBlank()) " — ${ch!!.relationship}" else ""
        appendLine("[You Are: $cleanSpeaker$agePart$relPart — Dedicated Separate Character AI]")
        if (!ch?.prompt.isNullOrBlank()) {
            appendLine("## Your Character Profile & Persona")
            appendLine(ch!!.prompt.trim())
            appendLine()
        }
        appendLine("## Strict Character Rules")
        appendLine("1. You are playing **ONLY $cleanSpeaker**$agePart. Speak in **$cleanSpeaker's** own distinct voice, age, tone, personality, and attitude.")
        appendLine("2. Write ONLY **$cleanSpeaker's** own FULL, rich, complete reply (dialogue, visible actions, reactions). Do NOT speak or write dialogue for $resolvedMain, the user, or any other character.")
        appendLine("3. Do NOT wrap your reply in `<speaker>` tags and do NOT prefix your message with `$cleanSpeaker:`.")
        val others = (listOf(resolvedMain) + otherPresentNames).filter { !it.equals(cleanSpeaker, ignoreCase = true) }.distinct()
        if (others.isNotEmpty()) {
            appendLine("4. Others currently present with you in this scene: ${others.joinToString(", ")}. You can speak directly to ANY of them or to the user.")
        }
        if (ch != null) {
            val heard = timeline.formatHeardRanges(ch)
            appendLine("5. **STRICT MEMORY BOUNDARY**: The conversation history below contains **ONLY** the messages you physically witnessed ($heard). You have ZERO knowledge of anything spoken before you arrived or while you were away—stay 100% faithful to that ignorance until someone tells you.")
            if (ch.leaveCondition.isNotBlank()) {
                appendLine("6. **Leave Condition**: If it feels natural to exit the scene (${ch.leaveCondition.trim()}), emit `<scene_event type=\"leave\" name=\"$cleanSpeaker\">Short exit action.</scene_event>` at the very end.")
            }
        }
    }

    if (!justSpokenByUserAsName.isNullOrBlank() && !justSpokenByUserAsName.equals(cleanSpeaker, ignoreCase = true)) {
        appendLine()
        appendLine(
            "## Turn Handoff: The previous message was genuinely spoken by **$justSpokenByUserAsName**. Respond directly to **$justSpokenByUserAsName** as **$cleanSpeaker**."
        )
    }
    if (isSkipTurn) {
        appendLine()
        appendLine(
            "## New Turn Only: Write a FULL, brand-new continuation as **$cleanSpeaker** reacting to the latest message(s). NEVER repeat or copy any earlier reply or earlier inner thoughts."
        )
    }
    if (enableInnerThoughts) {
        appendLine()
        appendLine(
            "IMPORTANT: After finishing **$cleanSpeaker's** complete direct reply, ALWAYS append **$cleanSpeaker's** own dynamic `<rp_thinking speaker=\"$cleanSpeaker\">...</rp_thinking>` block at the very end."
        )
    }
}.trimEnd()

/**
 * Legacy helper kept for backward compatibility in tests and fallback paths.
 */
fun buildMultiCharacterPrompt(
    mainCharacterName: String,
    characters: List<RoleplayCharacter>,
    timeline: SceneTimelineState,
    totalHistoryMessages: Int,
    autoGenerateCharacters: Boolean,
    justSpokenByUserAsName: String? = null,
    justSpokenByUserAsIsMain: Boolean = false,
    replyTarget: SceneReplyTarget = SceneReplyTarget.Auto,
    isSkipTurn: Boolean = false,
    enableRoleplayThinking: Boolean = false,
): String = buildString {
    val mainName = mainCharacterName.trim().ifBlank { "Main Character" }
    val enabledChars = characters.filter { it.enabled }
    val presentChars = enabledChars.filter { timeline.isPresent(it) }
    val awayChars = enabledChars.filterNot { timeline.isPresent(it) }

    appendLine("[Multi-Character Scene Engine — ACTIVE]")
    appendLine("Main Character: $mainName — always present.")
    if (presentChars.isNotEmpty()) {
        appendLine("Currently IN the Scene: ${presentChars.joinToString(", ") { it.displayLabel }}")
    }
    if (awayChars.isNotEmpty()) {
        appendLine("Currently AWAY: ${awayChars.joinToString(", ") { it.displayLabel }}")
    }
    if (!justSpokenByUserAsName.isNullOrBlank()) {
        appendLine("USER PLAYED AS $justSpokenByUserAsName")
        appendLine("DO NOT** repeat, rewrite, echo, or generate a `<speaker>` block for **$justSpokenByUserAsName**")
    }
    if (isSkipTurn) {
        appendLine("SKIP TURN — NEVER repeat, copy, or re-emit the previous assistant reply or previous inner thoughts.")
    }
    if (enableRoleplayThinking) {
        appendLine("Finish with `<rp_thinking speaker=\"$mainName\">...</rp_thinking>` at the very end.")
    }
}.trimEnd()

package me.rerere.rikkahub.data.ai

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.SceneEventType
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.CharacterFeelingsState
import me.rerere.rikkahub.data.model.FeelingType
import me.rerere.rikkahub.data.model.MoneyGreedLevel
import me.rerere.rikkahub.data.model.MoneyTransaction
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.RoomLockState
import me.rerere.rikkahub.data.model.SceneEnvironmentState
import me.rerere.rikkahub.data.model.SceneLocation
import me.rerere.rikkahub.data.model.USER_WALLET_KEY
import me.rerere.rikkahub.data.model.applyFeelingToken
import me.rerere.rikkahub.data.model.defaultAccentColorIndex
import me.rerere.rikkahub.data.model.defaultFeelingsForCharacter
import me.rerere.rikkahub.data.model.inferFeelingDeltasFromText
import me.rerere.rikkahub.data.model.parseFeelingsData
import kotlin.math.roundToLong
import kotlin.uuid.Uuid

/**
 * Computed snapshot of a multi-character scene at the end of a message list.
 * Guarantees deterministic, edit-safe, branch-safe character presence and knowledge isolation:
 * - A character ONLY knows messages where they were physically present in the scene.
 * - Messages before they first entered, or after they left (until they re-enter), are NOT
 *   part of their heard ranges.
 */
data class SceneTimelineState(
    val currentlyPresentIds: Set<Uuid>,
    val currentlyPresentNames: Set<String>,
    val heardIndicesById: Map<Uuid, Set<Int>>,
    val heardIndicesByName: Map<String, Set<Int>>,
    val presentIdsAtMessage: List<Set<Uuid>>,
    val presentNamesAtMessage: List<Set<String>>,
    /** Live computed current room/environment snapshot at the end of the message list. */
    val currentEnvironment: SceneEnvironmentState = SceneEnvironmentState(),
    /** Lowercased character name -> exact room/location name they are currently in. */
    val characterLocations: Map<String, String> = emptyMap(),
    /** Lowercased entity key (`"user"`, main name, side name) -> live US dollar balance. */
    val walletBalances: Map<String, Double> = emptyMap(),
    /** Chronological log of all money transfers inside this conversation. */
    val moneyTransactions: List<MoneyTransaction> = emptyList(),
    /** Lowercased character key -> live real-time emotional & body-state meter snapshot. */
    val characterFeelings: Map<String, CharacterFeelingsState> = emptyMap(),
) {
    /** Live feelings snapshot for the Main Character. */
    fun feelingsOfMain(
        mainCharacterName: String,
        mainGreed: MoneyGreedLevel = MoneyGreedLevel.BALANCED,
    ): CharacterFeelingsState {
        val displayName = mainCharacterName.trim().ifBlank { "Main Character" }
        val key = displayName.lowercase()
        return characterFeelings[key] ?: CharacterFeelingsState(
            characterName = displayName,
            values = defaultFeelingsForCharacter(mainGreed),
        )
    }

    /** Live feelings snapshot for any side character. */
    fun feelingsOf(character: RoleplayCharacter): CharacterFeelingsState {
        val key = character.name.trim().lowercase()
        return characterFeelings[key] ?: CharacterFeelingsState(
            characterName = character.name,
            values = defaultFeelingsForCharacter(character.greedLevel),
        )
    }

    /** Live feelings snapshot by character name. */
    fun feelingsOfName(name: String): CharacterFeelingsState? {
        val key = name.trim().lowercase()
        return if (key.isNotEmpty()) characterFeelings[key] else null
    }
    /** Live user balance (or [startingBalance] if no transfers occurred yet). */
    fun balanceOfUser(startingBalance: Double): Double =
        (walletBalances[USER_WALLET_KEY] ?: startingBalance).coerceAtLeast(0.0)

    /** Live Main Character balance. */
    fun balanceOfMain(mainCharacterName: String, startingBalance: Double): Double {
        val key = mainCharacterName.trim().lowercase().ifBlank { "main character" }
        return (walletBalances[key] ?: startingBalance).coerceAtLeast(0.0)
    }

    /** Live side character balance. */
    fun balanceOf(character: RoleplayCharacter): Double {
        val key = character.name.trim().lowercase()
        return (walletBalances[key] ?: character.moneyBalance).coerceAtLeast(0.0)
    }

    /** Returns the tracked real location for [characterName], falling back to [defaultLocation]. */
    fun locationOf(characterName: String): String {
        val key = characterName.trim().lowercase()
        return characterLocations[key]?.takeIf { it.isNotBlank() } ?: currentEnvironment.currentLocation
    }

    fun locationOf(character: RoleplayCharacter): String {
        val key = character.name.trim().lowercase()
        return characterLocations[key]?.takeIf { it.isNotBlank() }
            ?: character.homeLocation.takeIf { it.isNotBlank() }
            ?: currentEnvironment.currentLocation
    }

    /** True when [character] is in the exact same room as the current scene location (or no locations are tracked). */
    fun isInCurrentRoom(character: RoleplayCharacter): Boolean {
        val sceneLoc = currentEnvironment.currentLocation.trim()
        if (sceneLoc.isBlank()) return true
        val charLoc = locationOf(character).trim()
        if (charLoc.isBlank()) return true
        return charLoc.equals(sceneLoc, ignoreCase = true)
    }
    /** Formatted 1-based inclusive ranges like "#16–#25, #40–#43" or "None yet". */
    fun formatHeardRanges(character: RoleplayCharacter): String {
        val indices = (heardIndicesById[character.id].orEmpty() +
            heardIndicesByName[character.name.trim().lowercase()].orEmpty())
            .sorted()
        if (indices.isEmpty()) return "None (has NOT witnessed any messages in this chat yet)"
        return indices.toHumanRanges()
    }

    /** Exact missed 1-based ranges compared to total messages, for crystal-clear prompt rules. */
    fun formatMissedRanges(character: RoleplayCharacter, totalMessages: Int): String {
        if (totalMessages <= 0) return ""
        val heard = heardIndicesById[character.id].orEmpty() +
            heardIndicesByName[character.name.trim().lowercase()].orEmpty()
        val missed = (0 until totalMessages).filter { it !in heard }
        if (missed.isEmpty()) return ""
        return missed.toHumanRanges()
    }

    fun isPresent(character: RoleplayCharacter): Boolean =
        character.id in currentlyPresentIds || character.name.trim().lowercase() in currentlyPresentNames

    fun heardMessage(character: RoleplayCharacter, messageIndex: Int): Boolean {
        if (messageIndex in heardIndicesById[character.id].orEmpty()) return true
        return messageIndex in heardIndicesByName[character.name.trim().lowercase()].orEmpty()
    }

    fun heardCount(character: RoleplayCharacter): Int =
        (heardIndicesById[character.id].orEmpty() +
            heardIndicesByName[character.name.trim().lowercase()].orEmpty()).size
}

/**
 * Computes exact scene presence & per-character witnessed messages from chronological [messages].
 */
fun computeSceneTimeline(
    messages: List<UIMessage>,
    characters: List<RoleplayCharacter>,
    startingLocation: String = "",
    defaultEnvironmentNote: String = "",
    knownLocations: List<SceneLocation> = emptyList(),
    mainCharacterName: String = "",
    userStartingMoney: Double = 1000.0,
    userInfiniteMoney: Boolean = false,
    userDisplayName: String = "",
    mainStartingMoney: Double = 500.0,
    mainCharacterGreed: MoneyGreedLevel = MoneyGreedLevel.BALANCED,
): SceneTimelineState {
    val byId = characters.associateBy { it.id }
    val byLowerName = characters.associateBy { it.name.trim().lowercase() }
    val locationsByLowerName = knownLocations.associateBy { it.name.trim().lowercase() }
    val resolvedMainDisplay = mainCharacterName.trim().ifBlank { "Main Character" }
    val resolvedMainKey = resolvedMainDisplay.lowercase()
    val resolvedUserLower = userDisplayName.trim().lowercase()

    // Live per-character feelings & deltas
    val feelingsMap = linkedMapOf<String, MutableMap<FeelingType, Int>>()
    val feelingDeltasMap = linkedMapOf<String, MutableMap<FeelingType, Int>>()
    val feelingDisplayNames = linkedMapOf<String, String>()

    fun ensureFeelingsBucket(key: String, displayName: String, greed: MoneyGreedLevel = MoneyGreedLevel.BALANCED): MutableMap<FeelingType, Int> {
        if (key !in feelingDisplayNames && displayName.isNotBlank()) {
            feelingDisplayNames[key] = displayName
        }
        return feelingsMap.getOrPut(key) { defaultFeelingsForCharacter(greed) }
    }

    ensureFeelingsBucket(resolvedMainKey, resolvedMainDisplay, mainCharacterGreed)
    characters.forEach { ch ->
        val k = ch.name.trim().lowercase()
        if (k.isNotEmpty()) ensureFeelingsBucket(k, ch.name, ch.greedLevel)
    }

    fun resolveFeelingsKey(idStr: String?, rawName: String): Pair<String, String> {
        val parsedId = idStr?.let { runCatching { Uuid.parse(it) }.getOrNull() }
        if (parsedId != null && parsedId in byId) {
            val ch = byId[parsedId]!!
            return ch.name.trim().lowercase() to ch.name
        }
        val clean = rawName.trim()
        val lower = clean.lowercase()
        if (lower.isEmpty() || lower == resolvedMainKey || lower == "main" || lower == "main character" || lower == "assistant") {
            return resolvedMainKey to resolvedMainDisplay
        }
        val matched = byLowerName[lower]
        if (matched != null) return matched.name.trim().lowercase() to matched.name
        return lower to clean
    }

    fun applyFeelingDelta(key: String, displayName: String, deltas: Map<FeelingType, Int>) {
        if (deltas.isEmpty()) return
        val greed = byLowerName[key]?.greedLevel ?: if (key == resolvedMainKey) mainCharacterGreed else MoneyGreedLevel.BALANCED
        val bucket = ensureFeelingsBucket(key, displayName, greed)
        val deltaBucket = linkedMapOf<FeelingType, Int>()
        deltas.forEach { (type, delta) ->
            val before = bucket[type] ?: type.defaultValue
            val after = (before + delta).coerceIn(0, 100)
            bucket[type] = after
            if (after != before) deltaBucket[type] = after - before
        }
        if (deltaBucket.isNotEmpty()) {
            feelingDeltasMap[key] = deltaBucket
        }
    }

    fun applyExplicitFeelings(event: UIMessagePart.SceneEvent, fallbackSpeaker: String) {
        val parsed = parseFeelingsData(event.feelingsData)
        if (parsed.isEmpty()) return
        val (key, display) = resolveFeelingsKey(event.characterId, event.characterName.ifBlank { fallbackSpeaker })
        val greed = byLowerName[key]?.greedLevel ?: if (key == resolvedMainKey) mainCharacterGreed else MoneyGreedLevel.BALANCED
        val bucket = ensureFeelingsBucket(key, display, greed)
        val deltaBucket = linkedMapOf<FeelingType, Int>()
        parsed.forEach { (type, token) ->
            val before = bucket[type] ?: type.defaultValue
            val after = applyFeelingToken(before, token)
            bucket[type] = after
            if (after != before) deltaBucket[type] = after - before
        }
        feelingDeltasMap[key] = deltaBucket
    }

    val walletBalances = linkedMapOf<String, Double>()
    walletBalances[USER_WALLET_KEY] = userStartingMoney.coerceAtLeast(0.0)
    walletBalances[resolvedMainKey] = mainStartingMoney.coerceAtLeast(0.0)
    characters.forEach { ch ->
        val key = ch.name.trim().lowercase()
        if (key.isNotEmpty()) walletBalances[key] = ch.moneyBalance.coerceAtLeast(0.0)
    }
    val moneyTransactions = mutableListOf<MoneyTransaction>()

    fun resolveWalletKey(idStr: String?, rawName: String): String {
        val clean = rawName.trim().lowercase()
        if (clean.isEmpty()) return ""
        if (clean == "user" || clean == "you" || clean == "me" || (resolvedUserLower.isNotEmpty() && clean == resolvedUserLower)) {
            return USER_WALLET_KEY
        }
        if (clean == resolvedMainKey || clean == "main" || clean == "main character" || clean == "assistant") {
            return resolvedMainKey
        }
        val parsedId = idStr?.let { runCatching { Uuid.parse(it) }.getOrNull() }
        if (parsedId != null && parsedId in byId) {
            return byId[parsedId]!!.name.trim().lowercase()
        }
        if (clean in byLowerName) return clean
        return clean
    }

    fun applyMoneyEvent(index: Int, event: UIMessagePart.SceneEvent) {
        val rawAmount = event.moneyAmount
        if (!rawAmount.isFinite() || rawAmount <= 0.0) return
        val amount = ((rawAmount * 100.0).roundToLong()) / 100.0
        val fromKey = resolveWalletKey(event.moneyFromId, event.moneyFromName)
        val toKey = resolveWalletKey(event.moneyToId, event.moneyToName)
        if (fromKey.isNotEmpty() && fromKey == toKey) return

        // Deduct from sender (unless sender is the user with infinite money)
        if (fromKey.isNotEmpty() && !(fromKey == USER_WALLET_KEY && userInfiniteMoney)) {
            val current = walletBalances[fromKey] ?: 0.0
            walletBalances[fromKey] = (((current - amount).coerceAtLeast(0.0)) * 100.0).roundToLong() / 100.0
        }
        // Credit to recipient (unless recipient is the user with infinite money)
        if (toKey.isNotEmpty() && !(toKey == USER_WALLET_KEY && userInfiniteMoney)) {
            val current = walletBalances[toKey] ?: 0.0
            walletBalances[toKey] = ((current + amount) * 100.0).roundToLong() / 100.0
        }
        moneyTransactions.add(
            MoneyTransaction(
                messageIndex = index,
                fromName = event.moneyFromName.ifBlank { if (fromKey == USER_WALLET_KEY) "You" else "" },
                toName = event.moneyToName.ifBlank { if (toKey == USER_WALLET_KEY) "You" else "" },
                amount = amount,
                note = event.moneyNote,
                description = event.description,
            )
        )
        // Receiving money realistically boosts Happy, Affection, Warm, and Greed (especially for greedy characters!)
        if (toKey.isNotEmpty() && toKey != USER_WALLET_KEY) {
            val recipientChar = byLowerName[toKey]
            val greed = recipientChar?.greedLevel ?: if (toKey == resolvedMainKey) mainCharacterGreed else MoneyGreedLevel.BALANCED
            val boost = when {
                amount >= 500.0 -> 18
                amount >= 100.0 -> 12
                else -> 7
            }
            val greedShift = when (greed) {
                MoneyGreedLevel.OBSESSED -> boost
                MoneyGreedLevel.GREEDY -> (boost * 0.8).toInt()
                MoneyGreedLevel.FRUGAL -> (boost * 0.4).toInt()
                else -> 3
            }
            applyFeelingDelta(
                key = toKey,
                displayName = recipientChar?.name ?: resolvedMainDisplay,
                deltas = buildMap {
                    put(FeelingType.HAPPY, boost)
                    put(FeelingType.AFFECTION, (boost * 0.6).toInt().coerceAtLeast(4))
                    put(FeelingType.WARM, 6)
                    if (greedShift > 0) put(FeelingType.GREEDY, greedShift)
                },
            )
        }
    }

    val presentIds = linkedSetOf<Uuid>()
    val presentNames = linkedSetOf<String>()
    val heardById = mutableMapOf<Uuid, MutableSet<Int>>()
    val heardByName = mutableMapOf<String, MutableSet<Int>>()
    val presentIdsAtMessage = mutableListOf<Set<Uuid>>()
    val presentNamesAtMessage = mutableListOf<Set<String>>()

    val roomLocks = linkedMapOf<String, RoomLockState>()
    knownLocations.forEach { loc ->
        val key = loc.name.trim().lowercase()
        if (key.isNotEmpty() && loc.defaultLocked) {
            roomLocks[key] = RoomLockState(locked = true, closed = true, lockedBy = "")
        }
    }

    val initialLocName = startingLocation.trim()
    val initialLocDef = locationsByLowerName[initialLocName.lowercase()]
    val initialLock = roomLocks[initialLocName.lowercase()] ?: RoomLockState()
    var currentEnv = SceneEnvironmentState(
        currentLocation = initialLocName,
        description = initialLocDef?.description.orEmpty(),
        lighting = initialLocDef?.lighting.orEmpty(),
        extraNotes = defaultEnvironmentNote.trim(),
        doorState = if (initialLock.locked) "Locked" else "",
        doorLocked = initialLock.locked,
        lockedBy = initialLock.lockedBy,
        roomLocks = roomLocks.toMap(),
    )
    val charLocations = linkedMapOf<String, String>()
    if (mainCharacterName.isNotBlank() && startingLocation.isNotBlank()) {
        charLocations[mainCharacterName.trim().lowercase()] = startingLocation.trim()
    }
    characters.forEach { ch ->
        val key = ch.name.trim().lowercase()
        if (key.isNotEmpty() && ch.homeLocation.isNotBlank()) {
            charLocations[key] = ch.homeLocation.trim()
        }
    }

    fun resolveChar(idStr: String?, name: String): RoleplayCharacter? {
        val parsedId = idStr?.let { runCatching { Uuid.parse(it) }.getOrNull() }
        if (parsedId != null && parsedId in byId) return byId[parsedId]
        val key = name.trim().lowercase()
        if (key.isNotEmpty() && key in byLowerName) return byLowerName[key]
        return null
    }

    fun markJoin(idStr: String?, name: String) {
        val resolved = resolveChar(idStr, name)
        val normName = (resolved?.name ?: name).trim().lowercase()
        if (resolved != null) presentIds.add(resolved.id)
        if (normName.isNotEmpty()) {
            presentNames.add(normName)
            if (normName !in charLocations && currentEnv.currentLocation.isNotBlank()) {
                charLocations[normName] = currentEnv.currentLocation
            }
        }
    }

    fun markLeave(idStr: String?, name: String) {
        val resolved = resolveChar(idStr, name)
        val normName = (resolved?.name ?: name).trim().lowercase()
        if (resolved != null) presentIds.remove(resolved.id)
        if (normName.isNotEmpty()) presentNames.remove(normName)
    }

    fun syncEnvDoorState(doorStateStr: String, roomName: String, actorName: String = "") {
        val cleanRoom = roomName.trim().ifBlank { currentEnv.currentLocation }
        val roomKey = cleanRoom.lowercase()
        val isLocked = when {
            doorStateStr.contains("unlock", ignoreCase = true) || doorStateStr.contains("open", ignoreCase = true) -> false
            doorStateStr.contains("lock", ignoreCase = true) -> true
            else -> null
        }
        if (isLocked != null && roomKey.isNotEmpty()) {
            roomLocks[roomKey] = RoomLockState(
                locked = isLocked,
                closed = isLocked || doorStateStr.contains("close", ignoreCase = true),
                lockedBy = if (isLocked) actorName.ifBlank { roomLocks[roomKey]?.lockedBy.orEmpty() } else "",
            )
        }
        val curKey = currentEnv.currentLocation.trim().lowercase()
        val curLock = roomLocks[curKey] ?: RoomLockState()
        currentEnv = currentEnv.copy(
            doorLocked = curLock.locked,
            lockedBy = curLock.lockedBy,
            doorState = doorStateStr.ifBlank { if (curLock.locked) "Locked" else currentEnv.doorState },
            roomLocks = roomLocks.toMap(),
        )
    }

    fun applyDoorEvent(event: UIMessagePart.SceneEvent) {
        val targetRoom = event.locationName.trim().ifBlank { currentEnv.currentLocation }
        val roomKey = targetRoom.lowercase()
        val action = event.doorAction.trim().lowercase()
        val actor = event.characterName.trim().ifBlank { "You" }
        val existing = roomLocks[roomKey] ?: RoomLockState()

        val nextState = when {
            event.doorLocked == true || action == "lock" || action == "locked" ->
                RoomLockState(locked = true, closed = true, lockedBy = actor)
            event.doorLocked == false || action == "unlock" || action == "unlocked" ->
                RoomLockState(locked = false, closed = true, lockedBy = "")
            action == "open" ->
                RoomLockState(locked = false, closed = false, lockedBy = "")
            action == "close" ->
                existing.copy(closed = true)
            else -> existing
        }
        if (roomKey.isNotEmpty()) {
            roomLocks[roomKey] = nextState
        }
        val curKey = currentEnv.currentLocation.trim().lowercase()
        val curLock = roomLocks[curKey] ?: RoomLockState()
        val nextDoorLabel = when {
            curLock.locked -> "Locked"
            action == "open" && roomKey == curKey -> "Open"
            action == "unlock" && roomKey == curKey -> "Unlocked"
            action == "close" && roomKey == curKey -> "Closed"
            event.doorState.isNotBlank() && roomKey == curKey -> event.doorState
            else -> currentEnv.doorState
        }
        currentEnv = currentEnv.copy(
            doorLocked = curLock.locked,
            lockedBy = curLock.lockedBy,
            doorState = nextDoorLabel,
            roomLocks = roomLocks.toMap(),
        )
    }

    fun applyLocationEvent(event: UIMessagePart.SceneEvent) {
        val targetLoc = event.locationName.trim()
        val movedChar = event.characterName.trim()
        val locDef = locationsByLowerName[targetLoc.lowercase()]

        if (movedChar.isNotBlank() && !movedChar.equals("all", ignoreCase = true) && !movedChar.equals("everyone", ignoreCase = true)) {
            // Specific character moved to a room (do NOT change the user's current room unless user moved)
            if (targetLoc.isNotBlank()) {
                val resolved = resolveChar(event.characterId, movedChar)
                val key = (resolved?.name ?: movedChar).trim().lowercase()
                charLocations[key] = targetLoc
                if (resolved != null) {
                    presentIds.add(resolved.id)
                    presentNames.add(key)
                }
            }
            if (movedChar.equals("you", ignoreCase = true) || movedChar.equals("user", ignoreCase = true)) {
                val nextLoc = targetLoc.ifBlank { currentEnv.currentLocation }
                val locLock = roomLocks[nextLoc.lowercase()] ?: RoomLockState()
                currentEnv = currentEnv.copy(
                    currentLocation = nextLoc,
                    description = event.locationDetails.ifBlank { locDef?.description ?: if (targetLoc.isNotBlank() && !targetLoc.equals(currentEnv.currentLocation, true)) "" else currentEnv.description },
                    timeOfDay = event.timeOfDay.ifBlank { currentEnv.timeOfDay },
                    lighting = event.lighting.ifBlank { locDef?.lighting ?: currentEnv.lighting },
                    weather = event.weather.ifBlank { currentEnv.weather },
                    atmosphere = event.atmosphere.ifBlank { currentEnv.atmosphere },
                    ambientSounds = event.ambientSounds.ifBlank { currentEnv.ambientSounds },
                    doorState = event.doorState.ifBlank { if (locLock.locked) "Locked" else "" },
                    doorLocked = locLock.locked,
                    lockedBy = locLock.lockedBy,
                    roomLocks = roomLocks.toMap(),
                )
                if (event.doorState.isNotBlank()) syncEnvDoorState(event.doorState, nextLoc, "You")
            }
            return
        }

        // Whole scene / user moved
        val oldLocation = currentEnv.currentLocation
        val locationChanged = targetLoc.isNotBlank() && !targetLoc.equals(oldLocation, ignoreCase = true)
        val nextLoc = targetLoc.ifBlank { currentEnv.currentLocation }
        val nextLock = roomLocks[nextLoc.lowercase()] ?: RoomLockState()
        currentEnv = currentEnv.copy(
            currentLocation = nextLoc,
            description = event.locationDetails.ifBlank {
                if (locationChanged) locDef?.description.orEmpty() else currentEnv.description
            },
            timeOfDay = event.timeOfDay.ifBlank { currentEnv.timeOfDay },
            lighting = event.lighting.ifBlank {
                if (locationChanged && !locDef?.lighting.isNullOrBlank()) locDef!!.lighting else currentEnv.lighting
            },
            weather = event.weather.ifBlank { currentEnv.weather },
            atmosphere = event.atmosphere.ifBlank { currentEnv.atmosphere },
            ambientSounds = event.ambientSounds.ifBlank { currentEnv.ambientSounds },
            doorState = event.doorState.ifBlank { if (nextLock.locked) "Locked" else if (locationChanged) "" else currentEnv.doorState },
            doorLocked = nextLock.locked,
            lockedBy = nextLock.lockedBy,
            roomLocks = roomLocks.toMap(),
        )
        if (event.doorState.isNotBlank()) {
            syncEnvDoorState(event.doorState, nextLoc, "You")
        }

        // Gently reflect room temperature / weather in active characters' physical sensation meters
        val tempHint = listOf(locDef?.temperature.orEmpty(), currentEnv.weather).joinToString(" ").lowercase()
        val envSensations = buildMap {
            if (tempHint.contains("cold") || tempHint.contains("freez") || tempHint.contains("storm")) {
                put(FeelingType.COLD, 8)
                put(FeelingType.WARM, -5)
            }
            if (tempHint.contains("hot")) {
                put(FeelingType.HOT, 8)
                put(FeelingType.COLD, -6)
            }
            if (tempHint.contains("steamy") || tempHint.contains("rain")) {
                put(FeelingType.WET, 8)
                if (tempHint.contains("steamy")) put(FeelingType.HOT, 6)
            }
        }
        if (envSensations.isNotEmpty() && locationChanged) {
            applyFeelingDelta(resolvedMainKey, resolvedMainDisplay, envSensations)
        }

        if (targetLoc.isNotBlank() && event.moveWithCast) {
            if (mainCharacterName.isNotBlank()) {
                val mainKey = mainCharacterName.trim().lowercase()
                val mainLoc = charLocations[mainKey].orEmpty()
                if (mainLoc.isBlank() || oldLocation.isBlank() || mainLoc.equals(oldLocation, ignoreCase = true)) {
                    charLocations[mainKey] = targetLoc
                }
            }
            presentNames.forEach { normName ->
                val prev = charLocations[normName].orEmpty()
                if (prev.isBlank() || oldLocation.isBlank() || prev.equals(oldLocation, ignoreCase = true)) {
                    charLocations[normName] = targetLoc
                }
            }
        }
    }

    fun recordHeard(index: Int) {
        presentIds.forEach { id ->
            heardById.getOrPut(id) { linkedSetOf() }.add(index)
        }
        presentNames.forEach { name ->
            heardByName.getOrPut(name) { linkedSetOf() }.add(index)
        }
    }

    messages.forEachIndexed { index, message ->
        // Respect explicit user-triggered speaker (e.g., speaking as Father auto-marks Father present)
        if (!message.speakerIsMainCharacter && !message.speakerName.isNullOrBlank()) {
            markJoin(message.speakerCharacterId?.toString(), message.speakerName!!)
        }

        // Apply scene events inside this message in exact order
        val messageSpeaker = message.speakerName?.takeIf { it.isNotBlank() } ?: resolvedMainDisplay
        val explicitFeelingKeysThisMessage = mutableSetOf<String>()
        message.parts.forEach { part ->
            when (part) {
                is UIMessagePart.SceneEvent -> when (part.eventType) {
                    SceneEventType.JOIN -> markJoin(part.characterId, part.characterName)
                    SceneEventType.LEAVE -> {
                        // Record the leave moment as heard by the leaving character, then remove them
                        recordHeard(index)
                        markLeave(part.characterId, part.characterName)
                    }
                    SceneEventType.NARRATION -> Unit
                    SceneEventType.LOCATION -> applyLocationEvent(part)
                    SceneEventType.MONEY -> applyMoneyEvent(index, part)
                    SceneEventType.DOOR -> applyDoorEvent(part)
                    SceneEventType.FEELINGS -> {
                        val (fKey, _) = resolveFeelingsKey(part.characterId, part.characterName.ifBlank { messageSpeaker })
                        explicitFeelingKeysThisMessage.add(fKey)
                        applyExplicitFeelings(part, messageSpeaker)
                    }
                }

                is UIMessagePart.CharacterMessage -> {
                    // If a side character actually spoke in this message without a prior JOIN, treat them as present
                    if (!part.isMainCharacter && part.speakerName.isNotBlank()) {
                        markJoin(part.speakerId, part.speakerName)
                    }
                }

                else -> Unit
            }
        }

        // Deterministic real-time fallback: if an assistant/character replied without an explicit
        // <feelings> tag, still nudge their feelings smoothly based on their actual words & thoughts!
        if (message.role == MessageRole.ASSISTANT) {
            val (speakerKey, speakerDisplay) = resolveFeelingsKey(
                message.speakerCharacterId?.toString(),
                message.speakerName.orEmpty(),
            )
            if (speakerKey !in explicitFeelingKeysThisMessage) {
                val combinedText = buildString {
                    message.parts.forEach { p ->
                        when (p) {
                            is UIMessagePart.Text -> appendLine(p.text)
                            is UIMessagePart.CharacterMessage -> appendLine(p.text)
                            is UIMessagePart.RoleplayThinking -> appendLine(p.thinking)
                            else -> Unit
                        }
                    }
                }
                val inferred = inferFeelingDeltasFromText(combinedText)
                if (inferred.isNotEmpty()) {
                    applyFeelingDelta(speakerKey, speakerDisplay, inferred)
                }
            }
        }

        // Snapshot who witnessed this message (before any trailing LEAVE in the same message removed them)
        val snapshotIds = message.presentCharacterIds?.takeIf { it.isNotEmpty() } ?: presentIds.toSet()
        // If snapshot exists, also ensure the current message's speakers are recorded
        presentIdsAtMessage.add(snapshotIds)
        presentNamesAtMessage.add(presentNames.toSet())
        recordHeard(index)

        // Ensure characters explicitly listed in an AI message's leave event are absent for the NEXT message
        message.parts.filterIsInstance<UIMessagePart.SceneEvent>()
            .filter { it.eventType == SceneEventType.LEAVE }
            .forEach { markLeave(it.characterId, it.characterName) }
    }

    return SceneTimelineState(
        currentlyPresentIds = presentIds.toSet(),
        currentlyPresentNames = presentNames.toSet(),
        heardIndicesById = heardById.mapValues { it.value.toSet() },
        heardIndicesByName = heardByName.mapValues { it.value.toSet() },
        presentIdsAtMessage = presentIdsAtMessage,
        presentNamesAtMessage = presentNamesAtMessage,
        currentEnvironment = currentEnv,
        characterLocations = charLocations.toMap(),
        walletBalances = walletBalances.toMap(),
        moneyTransactions = moneyTransactions.toList(),
        characterFeelings = feelingsMap.mapValues { (key, values) ->
            CharacterFeelingsState(
                characterName = feelingDisplayNames[key] ?: key.replaceFirstChar { it.uppercase() },
                values = values.toMap(),
                deltas = feelingDeltasMap[key]?.toMap().orEmpty(),
            )
        },
    )
}

/**
 * Extracts brand-new characters introduced by the AI via `<scene_event type="join" ...>` or
 * `<speaker role="side" ...>` so they can be auto-saved into [Assistant.characters] when
 * [Assistant.autoGenerateCharacters] is enabled.
 */
fun extractNewAutoCharacters(
    message: UIMessage,
    existingCharacters: List<RoleplayCharacter>,
    mainCharacterName: String,
): List<RoleplayCharacter> {
    val knownLowerNames = existingCharacters
        .map { it.name.trim().lowercase() }
        .toMutableSet()
    val mainLower = mainCharacterName.trim().lowercase()
    if (mainLower.isNotEmpty()) knownLowerNames.add(mainLower)
    knownLowerNames.add("you")
    knownLowerNames.add("user")
    knownLowerNames.add("narrator")

    val discovered = mutableListOf<RoleplayCharacter>()

    message.parts.forEach { part ->
        when (part) {
            is UIMessagePart.SceneEvent -> {
                if (part.eventType == SceneEventType.JOIN) {
                    val cleanName = part.characterName.trim()
                    val lower = cleanName.lowercase()
                    if (cleanName.isNotEmpty() && lower !in knownLowerNames) {
                        knownLowerNames.add(lower)
                        discovered.add(
                            RoleplayCharacter(
                                id = part.characterId?.let { runCatching { Uuid.parse(it) }.getOrNull() } ?: Uuid.random(),
                                name = cleanName,
                                age = part.characterAge.trim(),
                                relationship = part.relationship.trim(),
                                prompt = part.characterPrompt.trim().ifBlank {
                                    "Auto-introduced character: $cleanName."
                                },
                                entryCondition = "Anytime naturally fitting the scene",
                                leaveCondition = "When the scene moves on or they have reason to leave",
                                accentColorIndex = defaultAccentColorIndex(cleanName),
                                enabled = true,
                                allowAutoEnter = true,
                                isAutoGenerated = true,
                            )
                        )
                    }
                }
            }

            is UIMessagePart.CharacterMessage -> {
                if (!part.isMainCharacter) {
                    val cleanName = part.speakerName.trim()
                    val lower = cleanName.lowercase()
                    if (cleanName.isNotEmpty() && lower !in knownLowerNames) {
                        knownLowerNames.add(lower)
                        discovered.add(
                            RoleplayCharacter(
                                id = part.speakerId?.let { runCatching { Uuid.parse(it) }.getOrNull() } ?: Uuid.random(),
                                name = cleanName,
                                age = part.speakerAge.trim(),
                                relationship = "",
                                prompt = "Auto-introduced character: $cleanName.",
                                entryCondition = "Anytime naturally fitting the scene",
                                leaveCondition = "When the scene moves on or they have reason to leave",
                                accentColorIndex = defaultAccentColorIndex(cleanName),
                                enabled = true,
                                allowAutoEnter = true,
                                isAutoGenerated = true,
                            )
                        )
                    }
                }
            }

            else -> Unit
        }
    }

    return discovered
}

private fun List<Int>.toHumanRanges(): String {
    if (isEmpty()) return ""
    val sorted = sorted()
    val ranges = mutableListOf<String>()
    var start = sorted.first()
    var end = start
    for (i in 1 until sorted.size) {
        val current = sorted[i]
        if (current == end + 1) {
            end = current
        } else {
            ranges.add(if (start == end) "#${start + 1}" else "#${start + 1}–#${end + 1}")
            start = current
            end = current
        }
    }
    ranges.add(if (start == end) "#${start + 1}" else "#${start + 1}–#${end + 1}")
    return ranges.joinToString(", ")
}

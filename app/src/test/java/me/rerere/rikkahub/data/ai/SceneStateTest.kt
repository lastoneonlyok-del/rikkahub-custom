package me.rerere.rikkahub.data.ai

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.SceneEventType
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.prompts.buildEnvironmentAwarenessSection
import me.rerere.rikkahub.data.ai.prompts.buildMultiCharacterPrompt
import me.rerere.rikkahub.data.ai.prompts.buildSingleCharacterTurnPrompt
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.SceneReplyTarget
import me.rerere.rikkahub.data.model.defaultHomeLocations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneStateTest {
    private val father = RoleplayCharacter(
        name = "Father",
        age = "48",
        relationship = "Haniya's Father",
        prompt = "Protective and observant.",
    )

    @Test
    fun `knowledge isolation tracks join, leave, and re-entry windows accurately`() {
        val messages = listOf(
            UIMessage.user("Secret #1 before Father arrives"), // #1 (index 0)
            UIMessage.assistant("Secret #2 before Father arrives"), // #2 (index 1)
            UIMessage( // #3 (index 2) - Father joins
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.JOIN,
                        characterName = "Father",
                        characterId = father.id.toString(),
                        description = "Father walks in.",
                    )
                ),
            ),
            UIMessage.user("Dinner conversation while Father is here"), // #4 (index 3)
            UIMessage( // #5 (index 4) - Father leaves
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.LEAVE,
                        characterName = "Father",
                        characterId = father.id.toString(),
                        description = "Father leaves for work.",
                    )
                ),
            ),
            UIMessage.user("Secret #3 after Father left"), // #6 (index 5)
            UIMessage.assistant("Secret #4 while Father is gone"), // #7 (index 6)
            UIMessage( // #8 (index 7) - Father returns
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.JOIN,
                        characterName = "Father",
                        characterId = father.id.toString(),
                        description = "Father returns home.",
                    )
                ),
            ),
        )

        val timeline = computeSceneTimeline(messages, listOf(father))

        assertTrue(timeline.isPresent(father))
        assertFalse(timeline.heardMessage(father, 0))
        assertFalse(timeline.heardMessage(father, 1))
        assertTrue(timeline.heardMessage(father, 2))
        assertTrue(timeline.heardMessage(father, 3))
        assertTrue(timeline.heardMessage(father, 4))
        assertFalse(timeline.heardMessage(father, 5))
        assertFalse(timeline.heardMessage(father, 6))
        assertTrue(timeline.heardMessage(father, 7))
        assertEquals("#3–#5, #8", timeline.formatHeardRanges(father))
        assertEquals("#1–#2, #6–#7", timeline.formatMissedRanges(father, messages.size))
    }

    @Test
    fun `prepareMultiCharacterHistory physically filters missed messages when replying as side character`() {
        val messages = listOf(
            UIMessage.user("Top secret before Father arrived"),
            UIMessage(
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.JOIN,
                        characterName = "Father",
                        characterId = father.id.toString(),
                        description = "Father opens the door.",
                    )
                ),
            ),
            UIMessage.user("Hello Father, how was your day?"),
        )
        val assistant = Assistant(
            name = "Haniya",
            enableMultiCharacter = true,
            characters = listOf(father),
        )
        val timeline = computeSceneTimeline(messages, assistant.characters)

        val filtered = prepareMultiCharacterHistory(
            history = messages,
            timeline = timeline,
            assistant = assistant,
            replyTarget = SceneReplyTarget.SpecificCharacter(father.id),
        )

        assertEquals(2, filtered.size)
        assertTrue(filtered.none { it.toText().contains("Top secret") })
        assertTrue(filtered.any { it.toText().contains("how was your day") })
    }

    @Test
    fun `impersonated Father message is formatted as Father not User and prompt forbids echoing Father`() {
        val messages = listOf(
            UIMessage(
                role = MessageRole.USER,
                parts = listOf(UIMessagePart.Text("Haniya, why are you awake so late?")),
                speakerName = "Father",
                speakerCharacterId = father.id,
                speakerIsMainCharacter = false,
                speakerAge = "48",
            )
        )
        val assistant = Assistant(
            name = "Haniya",
            enableMultiCharacter = true,
            characters = listOf(father),
        )
        val timeline = computeSceneTimeline(messages, assistant.characters)
        val history = prepareMultiCharacterHistory(messages, timeline, assistant)
        val prompt = buildMultiCharacterPrompt(
            mainCharacterName = "Haniya",
            characters = assistant.characters,
            timeline = timeline,
            totalHistoryMessages = messages.size,
            autoGenerateCharacters = true,
            justSpokenByUserAsName = "Father",
            justSpokenByUserAsIsMain = false,
        )

        assertTrue(history.single().toText().contains("[Father (Age 48) | side]:"))
        assertFalse(history.single().toText().contains("[User]:"))
        assertTrue(prompt.contains("USER PLAYED AS Father"))
        assertTrue(prompt.contains("DO NOT** repeat, rewrite, echo, or generate a `<speaker>` block for **Father**"))
    }

    @Test
    fun `extractNewAutoCharacters saves new NPCs without duplicating main or existing cast`() {
        val message = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(
                UIMessagePart.SceneEvent(
                    eventType = SceneEventType.JOIN,
                    characterName = "Father",
                    characterAge = "48",
                    description = "Already exists.",
                ),
                UIMessagePart.SceneEvent(
                    eventType = SceneEventType.JOIN,
                    characterName = "Sarah",
                    characterAge = "22",
                    relationship = "Haniya's Cousin",
                    characterPrompt = "Cheerful and observant cousin.",
                    description = "Sarah waves from the doorway.",
                ),
            ),
        )

        val discovered = extractNewAutoCharacters(
            message = message,
            existingCharacters = listOf(father),
            mainCharacterName = "Haniya",
        )

        assertEquals(1, discovered.size)
        assertEquals("Sarah", discovered[0].name)
        assertEquals("22", discovered[0].age)
        assertTrue(discovered[0].isAutoGenerated)
    }

    @Test
    fun `skip turn prompt forbids repeating previous reply or inner thoughts`() {
        val timeline = computeSceneTimeline(emptyList(), listOf(father))
        val prompt = buildMultiCharacterPrompt(
            mainCharacterName = "Haniya",
            characters = listOf(father),
            timeline = timeline,
            totalHistoryMessages = 0,
            autoGenerateCharacters = true,
            isSkipTurn = true,
        )

        assertTrue(prompt.contains("SKIP TURN"))
        assertTrue(prompt.contains("NEVER repeat, copy, or re-emit the previous assistant reply or previous inner thoughts"))
    }

    @Test
    fun `dedicated side character prompt enforces isolated persona, memory key, and own inner thoughts`() {
        val timeline = computeSceneTimeline(emptyList(), listOf(father))
        val prompt = buildSingleCharacterTurnPrompt(
            speakerName = "Father",
            isMainCharacter = false,
            mainCharacterName = "Haniya",
            character = father,
            otherPresentNames = emptyList(),
            awayCharacters = emptyList(),
            timeline = timeline,
            totalHistoryMessages = 0,
            autoGenerateCharacters = false,
            enableInnerThoughts = true,
            justSpokenByUserAsName = "Haniya",
            isSkipTurn = false,
        )

        assertTrue(prompt.contains("Dedicated Separate Character AI"))
        assertTrue(prompt.contains("ONLY Father"))
        assertTrue(prompt.contains("STRICT MEMORY BOUNDARY"))
        assertTrue(prompt.contains("<rp_thinking speaker=\"Father\">"))
        assertEquals("char_${father.id}", father.memoryKey)
    }

    @Test
    fun `normalizeForStrictProviders enforces alternating roles and never starts with assistant`() {
        val raw = listOf(
            UIMessage.assistant("Haniya spoke first"),
            UIMessage.assistant("Father spoke second"),
            UIMessage.user("Join divider"),
            UIMessage.user("User replied"),
        )

        val normalized = raw.normalizeForStrictProviders(
            ensureTrailingUserTurn = true,
            trailingUserCue = "[Respond NOW as Sister reacting to Haniya, Father]",
        )

        assertEquals(3, normalized.size)
        assertEquals(MessageRole.USER, normalized[0].role)
        assertTrue(normalized[0].toText().contains("Scene in progress"))
        assertEquals(MessageRole.ASSISTANT, normalized[1].role)
        assertTrue(normalized[1].toText().contains("Haniya spoke first"))
        assertTrue(normalized[1].toText().contains("Father spoke second"))
        assertEquals(MessageRole.USER, normalized[2].role)
        assertTrue(normalized[2].toText().contains("Join divider"))
        assertTrue(normalized[2].toText().contains("User replied"))
        assertTrue(normalized[2].toText().contains("Respond NOW as Sister"))
    }

    @Test
    fun `normalizeForStrictProviders appends trailing user turn when history ends with assistant`() {
        val raw = listOf(
            UIMessage.user("Hello"),
            UIMessage.assistant("Hi there"),
        )

        val normalized = raw.normalizeForStrictProviders(
            ensureTrailingUserTurn = true,
            trailingUserCue = "[Continue as Father]",
        )

        assertEquals(3, normalized.size)
        assertEquals(MessageRole.USER, normalized[0].role)
        assertEquals(MessageRole.ASSISTANT, normalized[1].role)
        assertEquals(MessageRole.USER, normalized[2].role)
        assertEquals("[Continue as Father]", normalized[2].toText())
    }

    @Test
    fun `sequential round prompts instruct first, middle, and last speakers to read all previous turns`() {
        val timeline = computeSceneTimeline(emptyList(), listOf(father))
        val firstPrompt = buildSingleCharacterTurnPrompt(
            speakerName = "Haniya",
            isMainCharacter = true,
            mainCharacterName = "Haniya",
            otherPresentNames = listOf("Father", "Sister"),
            awayCharacters = emptyList(),
            timeline = timeline,
            totalHistoryMessages = 0,
            autoGenerateCharacters = false,
            enableInnerThoughts = true,
            turnPosition = 1,
            totalTurnsInSequence = 3,
            previousSpeakersThisRound = emptyList(),
        )
        val middlePrompt = buildSingleCharacterTurnPrompt(
            speakerName = "Father",
            isMainCharacter = false,
            mainCharacterName = "Haniya",
            character = father,
            otherPresentNames = listOf("Sister"),
            awayCharacters = emptyList(),
            timeline = timeline,
            totalHistoryMessages = 0,
            autoGenerateCharacters = false,
            enableInnerThoughts = true,
            turnPosition = 2,
            totalTurnsInSequence = 3,
            previousSpeakersThisRound = listOf("Haniya"),
        )
        val lastPrompt = buildSingleCharacterTurnPrompt(
            speakerName = "Sister",
            isMainCharacter = false,
            mainCharacterName = "Haniya",
            character = father.copy(name = "Sister", age = "19"),
            otherPresentNames = listOf("Father"),
            awayCharacters = emptyList(),
            timeline = timeline,
            totalHistoryMessages = 0,
            autoGenerateCharacters = false,
            enableInnerThoughts = true,
            turnPosition = 3,
            totalTurnsInSequence = 3,
            previousSpeakersThisRound = listOf("Haniya", "Father"),
        )

        assertTrue(firstPrompt.contains("Turn 1 of 3"))
        assertTrue(firstPrompt.contains("speaking **FIRST**"))
        assertTrue(middlePrompt.contains("Turn 2 of 3"))
        assertTrue(middlePrompt.contains("**Haniya**"))
        assertTrue(lastPrompt.contains("LAST (3 of 3)"))
        assertTrue(lastPrompt.contains("**Haniya, Father**"))
        assertTrue(lastPrompt.contains("reacting to ALL of them"))
    }

    @Test
    fun `environment tracks real room positions, privacy rules, and individual character moves`() {
        val rida = RoleplayCharacter(name = "Rida", age = "20", homeLocation = "Rida's Room")
        val mutedFather = father.copy(isMuted = true, homeLocation = "Front Door")
        val locations = defaultHomeLocations()

        val messages = listOf(
            UIMessage(
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.LOCATION,
                        locationName = "Bathroom",
                        timeOfDay = "Night",
                        doorState = "Locked",
                        ambientSounds = "Running water",
                        moveWithCast = false,
                        description = "You stepped into the bathroom and locked the door.",
                    )
                ),
            ),
            UIMessage(
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.JOIN,
                        characterName = "Father",
                        characterId = mutedFather.id.toString(),
                        description = "Father waits outside.",
                    )
                ),
            ),
        )

        val timeline = computeSceneTimeline(
            messages = messages,
            characters = listOf(mutedFather, rida),
            startingLocation = "Inside House",
            knownLocations = locations,
            mainCharacterName = "Haniya",
        )

        assertEquals("Bathroom", timeline.currentEnvironment.currentLocation)
        assertEquals("Night", timeline.currentEnvironment.timeOfDay)
        assertEquals("Locked", timeline.currentEnvironment.doorState)
        assertEquals("Front Door", timeline.locationOf(mutedFather))
        assertEquals("Rida's Room", timeline.locationOf(rida))
        assertEquals("Inside House", timeline.locationOf("Haniya"))
        assertFalse(timeline.isInCurrentRoom(mutedFather))
        assertTrue(timeline.isPresent(mutedFather))

        val envPrompt = buildEnvironmentAwarenessSection(
            timeline = timeline,
            mainCharacterName = "Haniya",
            characters = listOf(mutedFather, rida),
            knownLocations = locations,
            speakerName = "Father",
        )
        assertTrue(envPrompt.contains("Current Scene Location (User)**: Bathroom"))
        assertTrue(envPrompt.contains("DIFFERENT room from the user"))
        assertTrue(envPrompt.contains("Private / Locked"))
        assertTrue(envPrompt.contains("quiet/muted"))
        assertTrue(envPrompt.contains("Rida → Rida's Room"))
        assertTrue(envPrompt.contains("Running water"))
    }
}

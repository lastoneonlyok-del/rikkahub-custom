package me.rerere.rikkahub.data.model

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.SceneEventType
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.computeSceneTimeline
import me.rerere.rikkahub.data.ai.prompts.buildEnvironmentAwarenessSection
import me.rerere.rikkahub.data.ai.prompts.buildFeelingMeterPrompt
import me.rerere.rikkahub.data.ai.prompts.buildNaturalHumanPrompt
import me.rerere.rikkahub.data.ai.transformers.transformMultiCharacterTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeelingMeterAndDoorLockTest {

    @Test
    fun feelingType_parsesAllCoreKeysAndAliases() {
        assertEquals(FeelingType.HAPPY, FeelingType.fromKey("happy"))
        assertEquals(FeelingType.FEEL_BAD, FeelingType.fromKey("feel_bad"))
        assertEquals(FeelingType.FEEL_BAD, FeelingType.fromKey("guilt"))
        assertEquals(FeelingType.ALONE, FeelingType.fromKey("lonely"))
        assertEquals(FeelingType.SCARED, FeelingType.fromKey("fear"))
        assertEquals(FeelingType.ANGRY, FeelingType.fromKey("mad"))
        assertEquals(FeelingType.JEALOUS, FeelingType.fromKey("jealousy"))
        assertEquals(FeelingType.PAIN, FeelingType.fromKey("hurt"))
        assertEquals(FeelingType.HOT, FeelingType.fromKey("heated"))
        assertEquals(FeelingType.COLD, FeelingType.fromKey("chilly"))
        assertEquals(FeelingType.WARM, FeelingType.fromKey("warmth"))
        assertEquals(FeelingType.WET, FeelingType.fromKey("sweaty"))
        assertEquals(FeelingType.PLEASURE, FeelingType.fromKey("pleasure"))
        assertEquals(FeelingType.HORNY, FeelingType.fromKey("horny"))
        assertEquals(FeelingType.HORNY, FeelingType.fromKey("aroused"))
        assertEquals(FeelingType.GREEDY, FeelingType.fromKey("greed"))
        assertEquals(FeelingType.SELFISH, FeelingType.fromKey("selfish"))
    }

    @Test
    fun transformer_extractsFeelingsTagAndNeverLeaksIntoVisibleText() {
        val raw = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(
                UIMessagePart.Text(
                    "\"Stay close to me...\"\n<feelings speaker=\"Haniya\" happy=\"74\" warm=\"82\" hot=\"65\" horny=\"58\" jealous=\"24\" />"
                )
            ),
        )
        val result = listOf(raw).transformMultiCharacterTags(
            mainCharacterName = "Haniya",
            knownCharacters = emptyList(),
            generationFinished = true,
            expectMultiCharacter = true,
        ).single()

        val visibleText = result.parts.filterIsInstance<UIMessagePart.Text>().joinToString("") { it.text }
        assertFalse(visibleText.contains("<feelings"))
        assertEquals("\"Stay close to me...\"", visibleText)

        val feelingEvent = result.parts.filterIsInstance<UIMessagePart.SceneEvent>()
            .firstOrNull { it.eventType == SceneEventType.FEELINGS }
        assertTrue(feelingEvent != null)
        assertEquals("Haniya", feelingEvent!!.characterName)
        val parsed = parseFeelingsData(feelingEvent.feelingsData).toMap()
        assertEquals("74", parsed[FeelingType.HAPPY])
        assertEquals("65", parsed[FeelingType.HOT])
        assertEquals("58", parsed[FeelingType.HORNY])
        assertEquals("24", parsed[FeelingType.JEALOUS])
    }

    @Test
    fun transformer_extractsFeelingsEvenIfNestedInsideRoleplayThinking() {
        val raw = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(
                UIMessagePart.Text("Hello."),
                UIMessagePart.RoleplayThinking(
                    thinking = "My heart is racing.\n<feelings speaker=\"Haniya\" scared=\"68\" cold=\"40\" />",
                    speakerName = "Haniya",
                ),
            ),
        )
        val result = listOf(raw).transformMultiCharacterTags(
            mainCharacterName = "Haniya",
            knownCharacters = emptyList(),
            generationFinished = true,
            expectMultiCharacter = true,
        ).single()

        val thinking = result.parts.filterIsInstance<UIMessagePart.RoleplayThinking>().single()
        assertFalse(thinking.thinking.contains("<feelings"))
        val feelingEvent = result.parts.filterIsInstance<UIMessagePart.SceneEvent>()
            .single { it.eventType == SceneEventType.FEELINGS }
        val parsed = parseFeelingsData(feelingEvent.feelingsData).toMap()
        assertEquals("68", parsed[FeelingType.SCARED])
        assertEquals("40", parsed[FeelingType.COLD])
    }

    @Test
    fun sceneTimeline_tracksRealTimeFeelingIncreaseDecreaseAndDeltas() {
        val msg1 = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(
                UIMessagePart.Text("I'm really happy right now!"),
                UIMessagePart.SceneEvent(
                    eventType = SceneEventType.FEELINGS,
                    characterName = "Haniya",
                    feelingsData = "happy=80,angry=5,greedy=+20",
                ),
            ),
        )
        val msg2 = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(
                UIMessagePart.Text("Wait—why were you looking at her?"),
                UIMessagePart.SceneEvent(
                    eventType = SceneEventType.FEELINGS,
                    characterName = "Haniya",
                    feelingsData = "happy=45,jealous=75,angry=40",
                ),
            ),
        )
        val timeline = computeSceneTimeline(
            messages = listOf(msg1, msg2),
            characters = emptyList(),
            mainCharacterName = "Haniya",
        )
        val state = timeline.feelingsOfMain("Haniya")
        assertEquals(45, state.valueOf(FeelingType.HAPPY))
        assertEquals(-35, state.deltaOf(FeelingType.HAPPY))
        assertEquals(75, state.valueOf(FeelingType.JEALOUS))
        assertEquals(40, state.valueOf(FeelingType.ANGRY))
        assertEquals(35, state.deltaOf(FeelingType.ANGRY))
    }

    @Test
    fun sceneTimeline_tracksRoomDoorLockAndPromptBlocksOutsideCharacter() {
        val father = RoleplayCharacter(
            name = "Father",
            age = "48",
            relationship = "Father",
            homeLocation = "Hallway",
        )
        val rooms = defaultHomeLocations()
        val messages = listOf(
            UIMessage(
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.DOOR,
                        characterName = "You",
                        locationName = "My Room",
                        doorState = "Locked",
                        doorLocked = true,
                        doorAction = "lock",
                        description = "You locked the door to My Room from the inside.",
                    )
                ),
            )
        )
        val timeline = computeSceneTimeline(
            messages = messages,
            characters = listOf(father),
            startingLocation = "My Room",
            knownLocations = rooms,
            mainCharacterName = "Haniya",
        )

        assertTrue(timeline.currentEnvironment.isRoomLocked("My Room"))
        assertEquals("You", timeline.currentEnvironment.lockStateOf("My Room").lockedBy)
        assertFalse(timeline.currentEnvironment.isRoomLocked("Hallway"))

        val promptForOutsideFather = buildEnvironmentAwarenessSection(
            timeline = timeline,
            mainCharacterName = "Haniya",
            characters = listOf(father),
            knownLocations = rooms,
            speakerName = "Father",
        )
        assertTrue(promptForOutsideFather.contains("YOU ARE OUTSIDE A LOCKED DOOR"))
        assertTrue(promptForOutsideFather.contains("CANNOT"))
        assertTrue(promptForOutsideFather.contains("knock"))

        val promptForInsideHaniya = buildEnvironmentAwarenessSection(
            timeline = timeline,
            mainCharacterName = "Haniya",
            characters = listOf(father),
            knownLocations = rooms,
            speakerName = "Haniya",
        )
        assertTrue(promptForInsideHaniya.contains("YOU ARE INSIDE A LOCKED ROOM"))
    }

    @Test
    fun naturalHumanPrompt_andFeelingMeterPrompt_generateImmersionRules() {
        val assistantOff = Assistant(name = "Haniya", enableNaturalHumanMode = false)
        assertEquals("", buildNaturalHumanPrompt(assistantOff, "Haniya"))

        val assistantOn = Assistant(
            name = "Haniya",
            enableNaturalHumanMode = true,
            naturalHumanIntensity = NaturalHumanIntensity.DEEP,
            naturalHumanCustomNote = "Speak softly when shy.",
        )
        val prompt = buildNaturalHumanPrompt(assistantOn, "Haniya")
        assertTrue(prompt.contains("Natural Human Feeling & Acts"))
        assertTrue(prompt.contains("Deep & Raw"))
        assertTrue(prompt.contains("Speak softly when shy."))

        val meterPrompt = buildFeelingMeterPrompt(
            characterName = "Haniya",
            currentFeelings = CharacterFeelingsState(
                characterName = "Haniya",
                values = mapOf(FeelingType.HAPPY to 65, FeelingType.HOT to 55),
                deltas = mapOf(FeelingType.HOT to 12),
            ),
        )
        assertTrue(meterPrompt.contains("<feelings speaker=\"Haniya\""))
        assertTrue(meterPrompt.contains("horny"))
        assertTrue(meterPrompt.contains("greedy"))
        assertTrue(meterPrompt.contains("selfish"))
        assertTrue(meterPrompt.contains("Hot: 55% (+12)"))
    }
}

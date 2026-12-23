package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.ui.SceneEventType
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.model.RoleplayCharacter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Instant

class MultiCharacterTransformerTest {
    private val now = Instant.parse("2026-12-21T00:00:00Z")
    private val father = RoleplayCharacter(name = "Father", age = "48")

    @Test
    fun `multiple speakers and scene_event in one reply split cleanly`() {
        val raw = """
            <scene_event type="join" name="Father" age="48" relationship="Haniya's Father">Father opens the door.</scene_event>
            <speaker name="Father" role="side" age="48">"Haniya, why are the lights still on?"</speaker>
            <speaker name="Haniya" role="main">"Oh—Dad! Just finishing up a chat."</speaker>
        """.trimIndent()

        val result = listOf(UIMessage.assistant(raw))
            .transformMultiCharacterTags("Haniya", listOf(father), generationFinished = true)
            .single()

        assertEquals(3, result.parts.size)
        val event = result.parts[0] as UIMessagePart.SceneEvent
        assertEquals(SceneEventType.JOIN, event.eventType)
        assertEquals("Father", event.characterName)
        assertEquals(father.id.toString(), event.characterId)

        val sideMsg = result.parts[1] as UIMessagePart.CharacterMessage
        assertEquals("Father", sideMsg.speakerName)
        assertFalse(sideMsg.isMainCharacter)
        assertEquals("48", sideMsg.speakerAge)

        val mainMsg = result.parts[2] as UIMessagePart.CharacterMessage
        assertEquals("Haniya", mainMsg.speakerName)
        assertTrue(mainMsg.isMainCharacter)
    }

    @Test
    fun `streaming hides partial opening tag and strips partial closing tag`() {
        val partialOpen = UIMessage.assistant("<speaker name=\"Haniya\" role=\"main\">Hello!</speaker>\n<speak")
        val openResult = listOf(partialOpen)
            .transformMultiCharacterTags("Haniya", listOf(father), generationFinished = false, expectMultiCharacter = true)
            .single()
        assertEquals(1, openResult.parts.size)
        assertTrue(openResult.parts[0] is UIMessagePart.CharacterMessage)

        val partialClose = UIMessage.assistant("<speaker name=\"Father\" role=\"side\">Who is there?</spea")
        val closeResult = listOf(partialClose)
            .transformMultiCharacterTags("Haniya", listOf(father), generationFinished = false, expectMultiCharacter = true)
            .single()
        val msg = closeResult.parts.single() as UIMessagePart.CharacterMessage
        assertEquals("Who is there?", msg.text)
    }

    @Test
    fun `combined pipeline handles leaked Mood, thinking, scene event, and multiple speakers`() {
        val raw = """
            Mood: Startled | Focus: Father's footsteps
            <speaker name="Father" role="side" age="48">"Still awake?"</speaker>
            <speaker name="Haniya" role="main">"Just a minute, Dad!"</speaker>
            <rp_thinking speaker="Haniya">- **Heart Racing**: He almost heard everything.</rp_thinking>
        """.trimIndent()

        val result = listOf(UIMessage.assistant(raw))
            .transformRoleplayThinkingTags(now, generationFinished = true, expectRoleplayThinking = true)
            .transformMultiCharacterTags("Haniya", listOf(father), generationFinished = true, expectMultiCharacter = true)
            .single()

        val thinking = result.parts.filterIsInstance<UIMessagePart.RoleplayThinking>().single()
        val speakers = result.parts.filterIsInstance<UIMessagePart.CharacterMessage>()
        assertEquals(2, speakers.size)
        assertEquals("Haniya", thinking.speakerName)
        assertTrue(thinking.thinking.contains("Mood: Startled"))
        assertTrue(thinking.thinking.contains("Heart Racing"))
        assertTrue(result.parts.filterIsInstance<UIMessagePart.Text>().isEmpty())
    }

    @Test
    fun `unclosed scene_event and speaker tags never swallow next speaker or inner thoughts`() {
        val raw = """
            <scene_event type="join" name="Father" age="48">Father walks in quietly.
            <speaker name="Father" role="side" age="48">"Haniya, what is going on?"
            <speaker name="Haniya" role="main">"Nothing, Dad! Just chatting."
            <inner_thoughts speaker="Haniya">- **Caught Off Guard**: My heart skipped a beat.</inner_thoughts>
        """.trimIndent()

        val result = listOf(UIMessage.assistant(raw))
            .transformRoleplayThinkingTags(now, generationFinished = true, expectRoleplayThinking = true)
            .transformMultiCharacterTags("Haniya", listOf(father), generationFinished = true, expectMultiCharacter = true)
            .single()

        val events = result.parts.filterIsInstance<UIMessagePart.SceneEvent>()
        val speakers = result.parts.filterIsInstance<UIMessagePart.CharacterMessage>()
        val thoughts = result.parts.filterIsInstance<UIMessagePart.RoleplayThinking>()

        assertEquals(1, events.size)
        assertEquals("Father walks in quietly.", events[0].description)
        assertEquals(2, speakers.size)
        assertEquals("Father", speakers[0].speakerName)
        assertEquals("\"Haniya, what is going on?\"", speakers[0].text)
        assertEquals("Haniya", speakers[1].speakerName)
        assertEquals("\"Nothing, Dad! Just chatting.\"", speakers[1].text)
        assertEquals(1, thoughts.size)
        assertTrue(thoughts[0].thinking.contains("Caught Off Guard"))
    }

    @Test
    fun `location scene_event parses room, character, time, lighting, door, and sounds`() {
        val raw = """
            <scene_event type="location" location="Rida's Room" character="Father" time="Night" lighting="Dim lamp" door="Closed" sounds="Rain outside">Father knocks and steps inside Rida's room.</scene_event>
        """.trimIndent()

        val result = listOf(UIMessage.assistant(raw))
            .transformMultiCharacterTags("Haniya", listOf(father), generationFinished = true)
            .single()

        val event = result.parts.filterIsInstance<UIMessagePart.SceneEvent>().single()
        assertEquals(SceneEventType.LOCATION, event.eventType)
        assertEquals("Rida's Room", event.locationName)
        assertEquals("Father", event.characterName)
        assertEquals("Night", event.timeOfDay)
        assertEquals("Dim lamp", event.lighting)
        assertEquals("Closed", event.doorState)
        assertEquals("Rain outside", event.ambientSounds)
    }
}

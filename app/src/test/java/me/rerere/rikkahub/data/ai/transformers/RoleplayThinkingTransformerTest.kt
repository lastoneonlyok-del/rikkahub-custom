package me.rerere.rikkahub.data.ai.transformers

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.prompts.buildRoleplayThinkingPrompt
import me.rerere.rikkahub.ui.components.message.parseRoleplayThinkingContent
import me.rerere.rikkahub.ui.components.message.parseRoleplayThinkingSections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Instant

class RoleplayThinkingTransformerTest {
    private val now = Instant.parse("2026-12-21T00:00:00Z")

    @Test
    fun `rp_thinking tag at end is extracted after direct reply`() {
        val result = transform(
            "\"Come in out of the rain.\"\n\n<rp_thinking>- **Thoughts About You**: They seem nervous.\n- **Environment & Observations**: Rain taps on the glass.</rp_thinking>"
        )

        assertEquals(2, result.parts.size)
        val text = result.parts[0] as UIMessagePart.Text
        val thinking = result.parts[1] as UIMessagePart.RoleplayThinking
        assertEquals("\"Come in out of the rain.\"", text.text)
        assertEquals(
            "- **Thoughts About You**: They seem nervous.\n- **Environment & Observations**: Rain taps on the glass.",
            thinking.thinking,
        )
        assertEquals(now, thinking.finishedAt)
    }

    @Test
    fun `rp_thinking tag at start is still extracted and placed after direct reply`() {
        val result = transform(
            "<rp_thinking>Quiet thoughts.</rp_thinking>\n\n\"Hello there.\""
        )

        assertEquals(2, result.parts.size)
        assertEquals("\"Hello there.\"", (result.parts[0] as UIMessagePart.Text).text)
        assertEquals("Quiet thoughts.", (result.parts[1] as UIMessagePart.RoleplayThinking).thinking)
    }

    @Test
    fun `streaming trailing partial opening tag is hidden from direct reply`() {
        val message = UIMessage.assistant("\"Sit down.\"\n<rp_thin")

        val result = listOf(message)
            .transformRoleplayThinkingTags(now, generationFinished = false, expectRoleplayThinking = true)
            .single()

        assertEquals(1, result.parts.size)
        assertEquals("\"Sit down.\"", (result.parts[0] as UIMessagePart.Text).text)
    }

    @Test
    fun `streaming unclosed end tag stays unfinished and strips partial closing tag`() {
        val message = UIMessage.assistant("\"Sit down.\"\n<rp_thinking>Watching their expression closely</rp_th")

        val result = listOf(message)
            .transformRoleplayThinkingTags(now, generationFinished = false, expectRoleplayThinking = true)
            .single()

        assertEquals("\"Sit down.\"", (result.parts[0] as UIMessagePart.Text).text)
        val thinking = result.parts[1] as UIMessagePart.RoleplayThinking
        assertEquals("Watching their expression closely", thinking.thinking)
        assertNull(thinking.finishedAt)
    }

    @Test
    fun `generation finish closes RoleplayThinking created during streaming`() {
        val message = UIMessage.assistant("Hello!\n<rp_thinking>Quietly listening to the wind")
        val streaming = listOf(message)
            .transformRoleplayThinkingTags(now, generationFinished = false, expectRoleplayThinking = true)

        val finished = streaming
            .transformRoleplayThinkingTags(now, generationFinished = true, expectRoleplayThinking = true)
            .single()

        val thinking = finished.parts.filterIsInstance<UIMessagePart.RoleplayThinking>().single()
        assertEquals("Quietly listening to the wind", thinking.thinking)
        assertEquals(now, thinking.finishedAt)
    }

    @Test
    fun `works alongside native Reasoning part from reasoning models`() {
        val nativeReasoning = UIMessagePart.Reasoning("Technical chain of thought", finishedAt = now)
        val message = UIMessage(
            role = MessageRole.ASSISTANT,
            parts = listOf(
                nativeReasoning,
                UIMessagePart.Text("Hello.\n<rp_thinking>My character feels guarded.</rp_thinking>"),
            ),
        )

        val result = listOf(message)
            .transformRoleplayThinkingTags(now, generationFinished = true)
            .single()

        assertEquals(nativeReasoning, result.parts[0])
        assertEquals("Hello.", (result.parts[1] as UIMessagePart.Text).text)
        assertEquals("My character feels guarded.", (result.parts[2] as UIMessagePart.RoleplayThinking).thinking)
    }

    @Test
    fun `user messages are never transformed`() {
        val message = UIMessage.user("hi <rp_thinking>test</rp_thinking>")

        val result = listOf(message)
            .transformRoleplayThinkingTags(now, generationFinished = true)
            .single()

        assertEquals(message, result)
    }

    @Test
    fun `prompt builder enforces dynamic adaptive beats and anti-duplication`() {
        val prompt = buildRoleplayThinkingPrompt(
            customDetail = "Track trust level out of 100.",
            characterName = "Haniya",
        )

        assertTrue(prompt.contains("FIRST, write your complete direct in-character reply"))
        assertTrue(prompt.contains("LAST, at the very end"))
        assertTrue(prompt.contains("NO DUPLICATION & NO LEAKED METADATA IN MAIN CHAT"))
        assertTrue(prompt.contains("Haniya's Inner Thoughts"))
        assertTrue(prompt.contains("DYNAMIC STATE SNAPSHOT"))
        assertTrue(prompt.contains("DO NOT USE A FIXED TEMPLATE"))
        assertTrue(prompt.contains("6 to 10+ detailed beat-by-beat sections"))
        assertTrue(prompt.contains("Track trust level out of 100."))
    }

    @Test
    fun `section parser splits titled markdown sections cleanly`() {
        val raw = """
            - **Thoughts About You**: They looked away when I smiled.
            - **Inner Emotions & Mood**: A quiet warmth mixed with caution.
            - **Environment & Observations**: Warm café lights and soft rain outside.
            - **Subtext & Next Impulse**: Offer them tea without pushing too hard.
        """.trimIndent()

        val sections = parseRoleplayThinkingSections(raw)

        assertEquals(4, sections.size)
        assertEquals("Thoughts About You", sections[0].title)
        assertEquals("They looked away when I smiled.", sections[0].body)
        assertEquals("Inner Emotions & Mood", sections[1].title)
        assertEquals("Environment & Observations", sections[2].title)
        assertEquals("Subtext & Next Impulse", sections[3].title)
    }

    @Test
    fun `dynamic content parser extracts mood badge, state chips, multi-beats, and preview`() {
        val raw = """
            **Mood**: Guarded → Softening | **Focus**: Their shaking hands | **Trust**: 68%
            - **Checking the Locked Drawer**: I made sure the letter was still out of sight before turning back.
            - **Reading Your Hesitation**: You sounded braver than your eyes looked.
            - **Pouring the Tea**: Something gentle to do with my hands while my heart caught up.
            - **That Old Promise**: The rain sounds just like that night last winter.
            - **Hidden Warmth**: I didn't expect to feel relieved just having you here.
            - **What I Almost Said**: I stopped myself from asking you to stay longer.
        """.trimIndent()

        val parsed = parseRoleplayThinkingContent(raw)

        assertEquals("Guarded → Softening", parsed.moodBadge)
        assertEquals(2, parsed.stateChips.size)
        assertEquals("Focus", parsed.stateChips[0].label)
        assertEquals("Their shaking hands", parsed.stateChips[0].value)
        assertEquals("Trust", parsed.stateChips[1].label)
        assertEquals("68%", parsed.stateChips[1].value)
        assertEquals(6, parsed.sections.size)
        assertEquals("Checking the Locked Drawer", parsed.sections[0].title)
        assertEquals("What I Almost Said", parsed.sections[5].title)
        assertTrue(parsed.previewLine!!.startsWith("I made sure the letter"))
    }

    @Test
    fun `dynamic content parser promotes standalone short Mood section`() {
        val raw = """
            - **Mood**: Playfully curious
            - **Why I Teased You**: Just wanted to see if you'd laugh.
            - **Noticing the Room**: The lamp threw warm amber across the table.
        """.trimIndent()

        val parsed = parseRoleplayThinkingContent(raw)

        assertEquals("Playfully curious", parsed.moodBadge)
        assertEquals(2, parsed.sections.size)
        assertEquals("Why I Teased You", parsed.sections[0].title)
    }

    @Test
    fun `leaked pipe-separated Mood snapshot line outside tags is stripped and moved to thinking panel`() {
        val message = UIMessage.assistant(
            "Mood: Slightly nervous | Focus: Their smile | Trust: 65%\n\"Oh, hey! You're back early.\""
        )

        val result = listOf(message)
            .transformRoleplayThinkingTags(now, generationFinished = true, expectRoleplayThinking = true)
            .single()

        val text = result.parts.filterIsInstance<UIMessagePart.Text>().single()
        val thinking = result.parts.filterIsInstance<UIMessagePart.RoleplayThinking>().single()
        assertEquals("\"Oh, hey! You're back early.\"", text.text)
        assertTrue(thinking.thinking.contains("Mood: Slightly nervous"))
    }

    @Test
    fun `leaked single Mood line and stray closing tag are cleaned from main chat`() {
        val message = UIMessage.assistant(
            "**Mood**: Slightly guarded\n\"Come in.\"</rp_thinking>"
        )

        val result = listOf(message)
            .transformRoleplayThinkingTags(now, generationFinished = true, expectRoleplayThinking = true)
            .single()

        val text = result.parts.filterIsInstance<UIMessagePart.Text>().single()
        assertEquals("\"Come in.\"", text.text)
        val thinking = result.parts.filterIsInstance<UIMessagePart.RoleplayThinking>().single()
        assertTrue(thinking.thinking.contains("Slightly guarded"))
    }

    @Test
    fun `spoken dialogue starting with quoted Mood stays untouched`() {
        val message = UIMessage.assistant("\"Mood: slightly chaotic today!\" she laughed.")

        val result = listOf(message)
            .transformRoleplayThinkingTags(now, generationFinished = true, expectRoleplayThinking = true)
            .single()

        val text = result.parts.filterIsInstance<UIMessagePart.Text>().single()
        assertEquals("\"Mood: slightly chaotic today!\" she laughed.", text.text)
        assertTrue(result.parts.filterIsInstance<UIMessagePart.RoleplayThinking>().isEmpty())
    }

    private fun transform(text: String): UIMessage {
        val message = UIMessage.assistant(text)
        return listOf(message).transformRoleplayThinkingTags(now, generationFinished = true).single()
    }
}

package me.rerere.rikkahub.data.ai.prompts

import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.SceneEventType
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.computeSceneTimeline
import me.rerere.rikkahub.data.ai.transformers.transformMultiCharacterTags
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MoneyGreedLevel
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.UserProfile
import me.rerere.rikkahub.data.model.formatUsd
import me.rerere.rikkahub.data.model.formatUsdCompact
import me.rerere.rikkahub.data.model.parseUsdInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EconomySystemTest {
    private val rida = RoleplayCharacter(
        name = "Rida",
        age = "20",
        moneyBalance = 40.0,
        greedLevel = MoneyGreedLevel.GREEDY,
        moneyNote = "Wants a new phone and loves cash gifts.",
    )

    @Test
    fun `usd formatting and parsing handle normal, compact, decimal, and infinite values`() {
        assertEquals("$1,250", formatUsd(1250.0))
        assertEquals("$25.50", formatUsd(25.5))
        assertEquals("$∞", formatUsd(500.0, isInfinite = true))
        assertEquals("$12.5k", formatUsdCompact(12500.0))
        assertEquals("$1.5M", formatUsdCompact(1500000.0))
        assertEquals(1250.5, parseUsdInput("$1,250.50")!!, 0.001)
        assertNull(parseUsdInput("-50"))
        assertNull(parseUsdInput("abc"))
    }

    @Test
    fun `wallet balances update accurately across transfers and respect infinite money`() {
        val messages = listOf(
            UIMessage(
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.MONEY,
                        moneyFromName = "Ali",
                        moneyToName = "Rida",
                        moneyAmount = 200.0,
                        moneyNote = "Gift",
                        description = "Ali handed Rida $200.",
                    )
                ),
            ),
            UIMessage(
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.MONEY,
                        moneyFromName = "Rida",
                        moneyToName = "Haniya",
                        moneyAmount = 50.0,
                        moneyNote = "Lunch",
                        description = "Rida gave Haniya $50.",
                    )
                ),
            ),
        )

        val finiteTimeline = computeSceneTimeline(
            messages = messages,
            characters = listOf(rida),
            mainCharacterName = "Haniya",
            userStartingMoney = 1000.0,
            userInfiniteMoney = false,
            userDisplayName = "Ali",
            mainStartingMoney = 500.0,
        )
        assertEquals(800.0, finiteTimeline.balanceOfUser(1000.0), 0.01)
        assertEquals(190.0, finiteTimeline.balanceOf(rida), 0.01)
        assertEquals(550.0, finiteTimeline.balanceOfMain("Haniya", 500.0), 0.01)
        assertEquals(2, finiteTimeline.moneyTransactions.size)

        val infiniteTimeline = computeSceneTimeline(
            messages = messages,
            characters = listOf(rida),
            mainCharacterName = "Haniya",
            userStartingMoney = 1000.0,
            userInfiniteMoney = true,
            userDisplayName = "Ali",
            mainStartingMoney = 500.0,
        )
        // Infinite user balance never decreases
        assertEquals(1000.0, infiniteTimeline.balanceOfUser(1000.0), 0.01)
        assertEquals(190.0, infiniteTimeline.balanceOf(rida), 0.01)
    }

    @Test
    fun `money tag parses cleanly in MultiCharacterTransformer`() {
        val raw = """
            <scene_event type="money" from="Haniya" to="Rida" amount="$150" note="Keep quiet">Haniya slips Rida three fifty-dollar bills.</scene_event>
        """.trimIndent()

        val result = listOf(UIMessage.assistant(raw))
            .transformMultiCharacterTags("Haniya", listOf(rida), generationFinished = true)
            .single()

        val ev = result.parts.filterIsInstance<UIMessagePart.SceneEvent>().single()
        assertEquals(SceneEventType.MONEY, ev.eventType)
        assertEquals("Haniya", ev.moneyFromName)
        assertEquals("Rida", ev.moneyToName)
        assertEquals(150.0, ev.moneyAmount, 0.001)
        assertEquals("Keep quiet", ev.moneyNote)
    }

    @Test
    fun `economy prompt injects exact balance, greed behavior, infinite wealth, and instant transfer reaction`() {
        val assistant = Assistant(
            name = "Haniya",
            enableMultiCharacter = true,
            enableMoneySystem = true,
            mainCharacterMoney = 500.0,
            mainCharacterGreed = MoneyGreedLevel.BALANCED,
            characters = listOf(rida),
        )
        val user = UserProfile(
            name = "Ali",
            enableMoneySystem = true,
            moneyBalance = 1000.0,
            infiniteMoney = true,
            revealMyMoneyToCharacters = true,
        )
        val messages = listOf(
            UIMessage(
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.MONEY,
                        moneyFromName = "Ali",
                        moneyToName = "Rida",
                        moneyAmount = 500.0,
                        moneyNote = "Shopping",
                        description = "Ali gave Rida $500.",
                    )
                ),
            ),
        )
        val timeline = computeSceneTimeline(
            messages = messages,
            characters = listOf(rida),
            mainCharacterName = "Haniya",
            userStartingMoney = user.moneyBalance,
            userInfiniteMoney = user.infiniteMoney,
            userDisplayName = user.preferredCallName,
            mainStartingMoney = assistant.mainCharacterMoney,
        )

        val ridaPrompt = buildEconomyPrompt(assistant, user, timeline, speakerSideCharacter = rida)
        assertTrue(ridaPrompt.contains("$540"))
        assertTrue(ridaPrompt.contains("Greedy / Money-Hungry"))
        assertTrue(ridaPrompt.contains("INFINITE / UNLIMITED money"))
        assertTrue(ridaPrompt.contains("JUST HAPPENED"))
        assertTrue(ridaPrompt.contains("Ali** just handed YOU **$500**"))

        // Default private mode: characters have NO IDEA how much money user has (or that it's infinite!)
        val privateUser = user.copy(revealMyMoneyToCharacters = false)
        val privatePrompt = buildEconomyPrompt(assistant, privateUser, timeline, speakerSideCharacter = rida)
        assertTrue(privatePrompt.contains("UNKNOWN TO YOU"))
        assertTrue(privatePrompt.contains("NO IDEA"))
        assertFalse(privatePrompt.contains("$∞"))
        assertFalse(privatePrompt.contains("INFINITE / UNLIMITED money"))
        // Character STILL knows their own updated balance and the gift they received
        assertTrue(privatePrompt.contains("$540"))
        assertTrue(privatePrompt.contains("Ali** just handed YOU **$500**"))

        val disabledPrompt = buildEconomyPrompt(assistant.copy(enableMoneySystem = false), user, timeline, rida)
        assertFalse(disabledPrompt.isNotBlank())
    }

    @Test
    fun `side character never sees money transfers that occurred while they were away`() {
        val father = RoleplayCharacter(name = "Father", age = "48", moneyBalance = 800.0)
        val assistant = Assistant(
            name = "Haniya",
            enableMultiCharacter = true,
            enableMoneySystem = true,
            mainCharacterMoney = 500.0,
            characters = listOf(rida, father),
        )
        val user = UserProfile(name = "Ali", enableMoneySystem = true, moneyBalance = 1000.0)

        // Secret transfer to Rida BEFORE Father enters the scene
        val messages = listOf(
            UIMessage(
                role = MessageRole.USER,
                parts = listOf(
                    UIMessagePart.SceneEvent(
                        eventType = SceneEventType.MONEY,
                        moneyFromName = "Ali",
                        moneyToName = "Rida",
                        moneyAmount = 300.0,
                        moneyNote = "Secret gift",
                    )
                ),
            ),
            UIMessage(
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
        )
        val timeline = computeSceneTimeline(
            messages = messages,
            characters = assistant.characters,
            mainCharacterName = "Haniya",
            userStartingMoney = user.moneyBalance,
            userDisplayName = user.preferredCallName,
            mainStartingMoney = assistant.mainCharacterMoney,
        )

        val fatherPrompt = buildEconomyPrompt(assistant, user, timeline, speakerSideCharacter = father)
        assertFalse(fatherPrompt.contains("Secret gift"))
        assertTrue(fatherPrompt.contains("$800"))
    }
}

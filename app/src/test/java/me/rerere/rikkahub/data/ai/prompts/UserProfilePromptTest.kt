package me.rerere.rikkahub.data.ai.prompts

import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.ai.computeSceneTimeline
import me.rerere.rikkahub.data.ai.prepareMultiCharacterHistory
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserProfilePromptTest {
    private val sampleProfile = UserProfile(
        enabled = true,
        name = "Ali Raza",
        nickname = "Ali",
        age = "22",
        genderPronouns = "Male (he/him)",
        occupation = "Software student",
        appearance = "Tall, dark hair, glasses",
        personality = "Calm, loyal, protective",
        speakingStyle = "Short & natural",
        background = "Lives in the family house.",
        likesAndDislikes = "Likes coffee, dislikes loud arguments.",
        relationshipsNote = "Close to Haniya, respectful to Father.",
        extraDetails = "Often stays up late studying.",
        shareWithAllCharacters = true,
        respectRealismNote = true,
    )

    @Test
    fun `disabled or empty profile produces empty prompt`() {
        assertEquals("", buildUserProfilePrompt(UserProfile()))
        assertEquals("", buildUserProfilePrompt(sampleProfile.copy(enabled = false)))
    }

    @Test
    fun `full profile includes all realistic fields and anti-robotic guidance`() {
        val block = buildUserProfilePrompt(sampleProfile, isSideCharacter = true, characterName = "Father")

        assertTrue(block.contains("About the User (Ali)"))
        assertTrue(block.contains("Ali Raza"))
        assertTrue(block.contains("22"))
        assertTrue(block.contains("Male (he/him)"))
        assertTrue(block.contains("Software student"))
        assertTrue(block.contains("Tall, dark hair, glasses"))
        assertTrue(block.contains("Calm, loyal, protective"))
        assertTrue(block.contains("Short & natural"))
        assertTrue(block.contains("Lives in the family house."))
        assertTrue(block.contains("Likes coffee, dislikes loud arguments."))
        assertTrue(block.contains("Close to Haniya, respectful to Father."))
        assertTrue(block.contains("Often stays up late studying."))
        assertTrue(block.contains("NEVER recite or list their profile robotically"))
    }

    @Test
    fun `shareWithAllCharacters false omits profile for side characters only`() {
        val privateToMain = sampleProfile.copy(shareWithAllCharacters = false)

        assertTrue(buildUserProfilePrompt(privateToMain, isSideCharacter = false).isNotBlank())
        assertEquals("", buildUserProfilePrompt(privateToMain, isSideCharacter = true, characterName = "Father"))
    }

    @Test
    fun `preferredCallName uses nickname first and prepareMultiCharacterHistory labels real name`() {
        assertEquals("Ali", sampleProfile.preferredCallName)
        assertEquals("Ali Raza", sampleProfile.copy(nickname = "").preferredCallName)

        val messages = listOf(UIMessage.user("Good evening everyone"))
        val assistant = Assistant(name = "Haniya", enableMultiCharacter = true)
        val timeline = computeSceneTimeline(messages, emptyList())
        val formatted = prepareMultiCharacterHistory(
            history = messages,
            timeline = timeline,
            assistant = assistant,
            userDisplayName = sampleProfile.preferredCallName,
        )

        assertTrue(formatted.single().toText().contains("[Ali]: Good evening everyone"))
        assertFalse(formatted.single().toText().contains("[User]:"))
    }
}

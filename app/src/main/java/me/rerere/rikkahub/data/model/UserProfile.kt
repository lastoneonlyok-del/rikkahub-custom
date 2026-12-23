package me.rerere.rikkahub.data.model

import kotlinx.serialization.Serializable

/**
 * Rich persistent user profile / persona ("My Data") configured once in Settings and shared
 * realistically with the Main Character, side characters, and regular AI assistants.
 */
@Serializable
data class UserProfile(
    /** Master switch: when false, no profile details are injected into AI prompts. */
    val enabled: Boolean = true,
    val name: String = "",
    val nickname: String = "",
    val age: String = "",
    val genderPronouns: String = "",
    val occupation: String = "",
    val appearance: String = "",
    val personality: String = "",
    val speakingStyle: String = "",
    val background: String = "",
    val likesAndDislikes: String = "",
    val relationshipsNote: String = "",
    val extraDetails: String = "",
    /** When true, EVERY side character also receives your profile (not just the Main Character). */
    val shareWithAllCharacters: Boolean = true,
    /** Adds realism guidance so characters use your details naturally instead of listing them robotically. */
    val respectRealismNote: Boolean = true,
    /** Master switch for the realistic dollar wallet, greed & transfer system. */
    val enableMoneySystem: Boolean = true,
    /** User's starting cash balance in US Dollars (`$`). */
    val moneyBalance: Double = 1000.0,
    /** When true, the user has unlimited money (`$∞`) and transfers never reduce the user's balance. */
    val infiniteMoney: Boolean = false,
    /**
     * When false (default — realistic privacy), NO character knows how much money the user has
     * or whether the user has infinite money. They only see what the user physically gives/shows.
     */
    val revealMyMoneyToCharacters: Boolean = false,
) {
    /** The name characters should naturally call you by (nickname first, then full name). */
    val preferredCallName: String
        get() = nickname.trim().ifBlank { name.trim() }

    /** True when at least one profile field has non-blank user data. */
    val hasAnyData: Boolean
        get() = listOf(
            name,
            nickname,
            age,
            genderPronouns,
            occupation,
            appearance,
            personality,
            speakingStyle,
            background,
            likesAndDislikes,
            relationshipsNote,
            extraDetails,
        ).any { it.isNotBlank() }

    /** Number of filled core fields out of 12, useful for subtle Settings summary text. */
    val filledFieldCount: Int
        get() = listOf(
            name,
            nickname,
            age,
            genderPronouns,
            occupation,
            appearance,
            personality,
            speakingStyle,
            background,
            likesAndDislikes,
            relationshipsNote,
            extraDetails,
        ).count { it.isNotBlank() }

    /** Compact Settings subtitle like "Ali · 22 · 6/12 details filled". */
    fun summarySubtitle(): String {
        if (!hasAnyData) return "Add your name, age, personality, look & backstory so all characters know you"
        val head = listOf(
            preferredCallName,
            age.trim().takeIf { it.isNotBlank() }?.let { "Age $it" }.orEmpty(),
        ).filter { it.isNotBlank() }.joinToString(" · ")
        val status = if (enabled) "$filledFieldCount/12 details active" else "Paused"
        return listOf(head, status).filter { it.isNotBlank() }.joinToString(" · ")
    }
}

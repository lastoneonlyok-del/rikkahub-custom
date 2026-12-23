package me.rerere.rikkahub.data.ai.prompts

import me.rerere.rikkahub.data.model.UserProfile

/**
 * Formats the user's rich [UserProfile] ("My Data") into a natural, realistic context block
 * so the Main Character, ALL side characters, and regular assistants genuinely know who the user is.
 */
fun buildUserProfilePrompt(
    profile: UserProfile,
    isSideCharacter: Boolean = false,
    characterName: String = "",
): String = buildString {
    if (!profile.enabled || !profile.hasAnyData) return@buildString
    if (isSideCharacter && !profile.shareWithAllCharacters) return@buildString

    val label = profile.preferredCallName.ifBlank { "the user" }
    appendLine("## About the User ($label) — Real Person Profile")

    if (profile.name.isNotBlank()) appendLine("- **Full Name**: ${profile.name.trim()}")
    if (profile.nickname.isNotBlank()) {
        appendLine("- **Nickname / What to Call Them**: ${profile.nickname.trim()}")
    }
    if (profile.age.isNotBlank()) appendLine("- **Age**: ${profile.age.trim()}")
    if (profile.genderPronouns.isNotBlank()) appendLine("- **Gender / Pronouns**: ${profile.genderPronouns.trim()}")
    if (profile.occupation.isNotBlank()) appendLine("- **Study / Work / Role**: ${profile.occupation.trim()}")
    if (profile.appearance.isNotBlank()) appendLine("- **Appearance & Physical Presence**: ${profile.appearance.trim()}")
    if (profile.personality.isNotBlank()) appendLine("- **Personality & Temperament**: ${profile.personality.trim()}")
    if (profile.speakingStyle.isNotBlank()) appendLine("- **Speaking Style & Habits**: ${profile.speakingStyle.trim()}")
    if (profile.background.isNotBlank()) appendLine("- **Background & Life Context**: ${profile.background.trim()}")
    if (profile.likesAndDislikes.isNotBlank()) appendLine("- **Likes, Hobbies & Dislikes**: ${profile.likesAndDislikes.trim()}")
    if (profile.relationshipsNote.isNotBlank()) appendLine("- **Relationships & Social Context**: ${profile.relationshipsNote.trim()}")
    if (profile.extraDetails.isNotBlank()) appendLine("- **Additional Details & Notes**: ${profile.extraDetails.trim()}")

    if (profile.respectRealismNote) {
        appendLine()
        val speakerRef = characterName.trim().ifBlank { "You" }
        if (isSideCharacter) {
            appendLine(
                "**Realism & Natural Memory Rule**: $speakerRef knows these basic facts about **$label** naturally as someone living in the same world would (their name, look, age, vibe, and visible habits). Weave them organically into reactions, tone, dialogue, and inner thoughts — NEVER recite or list their profile robotically, NEVER break character to mention \"your profile\", and treat private/inner details subtly unless this scene gives $speakerRef a real reason to bring them up."
            )
        } else {
            appendLine(
                "**Realism & Natural Memory Rule**: Know these details about **$label** naturally and consistently in every reply and inner thought. Call them by their preferred name/nickname when natural, match their age, appearance, personality, and background accurately, and NEVER recite or dump their profile list back to them."
            )
        }
    }
}.trimEnd()

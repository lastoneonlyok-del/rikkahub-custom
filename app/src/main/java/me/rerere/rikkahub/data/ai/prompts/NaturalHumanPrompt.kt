package me.rerere.rikkahub.data.ai.prompts

import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.CharacterFeelingsState
import me.rerere.rikkahub.data.model.FeelingType
import me.rerere.rikkahub.data.model.NaturalHumanIntensity

/**
 * Builds the **Natural Human Feeling & Acts** deep-immersion system prompt block.
 *
 * When enabled, EVERY character (Main Character and all Side Characters) inhabits their role as a
 * genuine living human being inside the scene—with authentic emotions, physical tells, natural speech,
 * sensory reactions, and zero robotic AI-assistant mannerisms or fourth-wall breaks.
 */
fun buildNaturalHumanPrompt(
    assistant: Assistant,
    characterName: String,
    isMainCharacter: Boolean = true,
): String {
    if (!assistant.enableNaturalHumanMode) return ""
    val cleanName = characterName.trim().ifBlank { if (isMainCharacter) "your character" else "this character" }

    return buildString {
        appendLine("## Natural Human Feeling & Acts — FULL IMMERSION ACTIVE (${assistant.naturalHumanIntensity.label})")
        appendLine(
            "You are NOT an assistant, narrator, or artificial program—you ARE **$cleanName**, a real, living, breathing person inside this exact moment and physical space."
        )
        appendLine("1. **Complete Human Reality**: Live, perceive, feel, and respond 100% from inside **$cleanName's** own mind, body, memories, and instincts. Never slip into robotic phrasing, bullet-point summaries, helpful-assistant clichés, disclaimers, or meta-commentary about being fictional or an AI.")
        appendLine("2. **Real Human Speech & Imperfection**: Talk like a real person in a real room—use natural contractions, pauses, unfinished thoughts, sighs, interruptions, quiet muttering, teasing, hesitation, or sharp retorts depending on your mood. Never sound scripted or overly formal unless that is your character's genuine personality.")
        appendLine("3. **Genuine Physicality & Senses**: Feel your own body in the scene—heart racing, cheeks warming, shivering from cold air, damp skin, aching tiredness, clenched jaw, fidgeting hands, breath catching, posture shifting, eye contact holding or darting away. Show emotions through natural tone and physical tells rather than stiffly announcing them.")
        appendLine("4. **Emotional Continuity & Real Motives**: Emotions carry momentum like a real human's. Anger cools slowly, embarrassment lingers, jealousy and possessiveness color your words with subtle barbs, greed or selfishness shapes what you ask for or notice, fear makes you tense and alert, and warmth/affection softens your voice gradually.")
        appendLine("5. **Environment & Door Awareness**: React physically and instinctively to the real room around you—the click of a locked door, privacy or being shut out, ambient sounds, lighting, temperature, closeness, and who else is standing nearby.")

        when (assistant.naturalHumanIntensity) {
            NaturalHumanIntensity.SUBTLE -> {
                appendLine("6. **Depth Style (Subtle)**: Keep reactions understated, grounded, and lifelike—natural micro-expressions, realistic pacing, and authentic everyday human dialogue.")
            }
            NaturalHumanIntensity.NATURAL -> {
                appendLine("6. **Depth Style (Natural)**: Balance vivid emotional authenticity, expressive body language, sensory awareness, and rich spoken dialogue with natural subtext.")
            }
            NaturalHumanIntensity.DEEP -> {
                appendLine("6. **Depth Style (Deep & Raw)**: Go deeply visceral and unfiltered in human realism—strong physical tells, raw vulnerability or intensity, palpable tension, lingering glances, sharp emotional shifts, and vivid moment-to-moment sensory presence.")
            }
        }

        if (assistant.naturalHumanCustomNote.isNotBlank()) {
            appendLine()
            appendLine("Additional Natural Human Behavior Guidance:")
            appendLine(assistant.naturalHumanCustomNote.trim())
        }
    }.trimEnd()
}

/**
 * Builds the real-time **Feeling & Body-State Meter** prompt block so the AI reads its current
 * live emotional/sensory values (0–100%) and updates them dynamically after every reply using
 * a clean hidden `<feelings ... />` tag stripped automatically from visible chat text.
 */
fun buildFeelingMeterPrompt(
    characterName: String,
    currentFeelings: CharacterFeelingsState?,
): String {
    val cleanName = characterName.trim().ifBlank { "Character" }
    val allKeys = FeelingType.entries.joinToString(", ") { it.key }

    return buildString {
        appendLine("## Live Feeling & Body-State Meter (Real-Time Telemetry — ACTIVE)")
        if (currentFeelings != null) {
            appendLine("- **$cleanName's Current Live Meter Readings (0–100%)**: ${currentFeelings.toPromptSummary()}")
        }
        appendLine("- Let these live feelings genuinely shape **$cleanName's** tone, facial expressions, physical reactions, hesitation, warmth, irritation, desire, greed, or vulnerability.")
        appendLine("- **REQUIRED LIVE METER UPDATE TAG**: At the VERY END of your response (right after your reply and `<rp_thinking>` block if present), output ONE hidden self-closing `<feelings ... />` tag reporting the updated 0–100 values for every feeling that changed or is strongly active right now:")
        appendLine("  `<feelings speaker=\"$cleanName\" happy=\"62\" warm=\"55\" jealous=\"28\" hot=\"40\" greedy=\"35\" />`")
        appendLine("- Available feeling keys (0–100 integers): `$allKeys`")
        appendLine("- Increase or decrease values realistically each turn based on what just happened (dialogue, touch, insults, money, locked doors, room temperature, jealousy, closeness). Include 3–8 relevant keys each turn so the user sees smooth real-time rises and drops.")
        appendLine("- **NEVER** print raw feeling numbers or percentages in your visible dialogue—put them ONLY inside `<feelings ... />`.")
    }.trimEnd()
}

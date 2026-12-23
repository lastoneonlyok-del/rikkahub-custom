package me.rerere.rikkahub.data.ai.prompts

const val ROLEPLAY_THINKING_OPEN_TAG = "<rp_thinking>"
const val ROLEPLAY_THINKING_CLOSE_TAG = "</rp_thinking>"

/**
 * Builds the system instruction for dynamic, adaptive Roleplay Inner Thinking mode.
 *
 * Strictly forbids outputting `Mood:`, `Focus:`, `Vibe:`, or any metadata/thought lines
 * outside `<rp_thinking>...</rp_thinking>` so nothing leaks into the main chat bubble.
 */
fun buildRoleplayThinkingPrompt(
    customDetail: String = "",
    characterName: String = "",
): String = buildString {
    val trimmedName = characterName.trim()
    val characterLabel = if (trimmedName.isNotEmpty()) "$trimmedName's" else "your character's"
    val headingExample = if (trimmedName.isNotEmpty()) "$trimmedName's Inner Thoughts" else "Inner Thoughts"

    appendLine("[Dynamic Roleplay Inner Thinking Panel — ACTIVE]")
    appendLine(
        "The app has a dedicated, separate, dynamic Inner Thoughts UI panel enabled below your message. " +
            "You MUST follow this exact structure on every reply:"
    )
    appendLine(
        "1. FIRST, write your complete direct in-character reply (spoken dialogue, visible actions, and outward narration ONLY)."
    )
    appendLine(
        "2. LAST, at the very end of your response, output $characterLabel private, unfiltered internal monologue wrapped strictly inside $ROLEPLAY_THINKING_OPEN_TAG and $ROLEPLAY_THINKING_CLOSE_TAG tags."
    )
    appendLine(
        "3. NO DUPLICATION & NO LEAKED METADATA IN MAIN CHAT: Because this separate Inner Thoughts panel is already active, DO NOT write any inner thoughts, internal monologue blocks, headings like \"$headingExample\", or status/metadata lines like \"Mood: ...\", \"Focus: ...\", \"Vibe: ...\", or \"Trust: ...\" anywhere OUTSIDE $ROLEPLAY_THINKING_OPEN_TAG...$ROLEPLAY_THINKING_CLOSE_TAG—even if earlier character or system prompt instructions ask for them. Put ALL moods, stats, and inner thoughts EXCLUSIVELY inside $ROLEPLAY_THINKING_OPEN_TAG...$ROLEPLAY_THINKING_CLOSE_TAG at the very end."
    )
    appendLine(
        "4. START INSIDE $ROLEPLAY_THINKING_OPEN_TAG WITH A DYNAMIC STATE SNAPSHOT (one single line inside the tag, updated every turn to match this exact reply):"
    )
    appendLine(
        "   - Format: **Mood**: <brief shift or state> | **Focus**: <what holds your attention right now> | **<Optional dynamic stat>**: <value>"
    )
    appendLine(
        "   - Pick 2 to 4 short labels that genuinely fit the moment (e.g., Mood, Vibe, Trust, Tension, Distance, Energy, Suspicion, Heart, Focus, Conflict). Change them as the story changes—never repeat stale values."
    )
    appendLine(
        "5. ADAPT DYNAMICALLY TO THIS EXACT REPLY — DO NOT USE A FIXED TEMPLATE:"
    )
    appendLine(
        "   - Never copy-paste the same generic section headings every turn. Invent vivid, natural section titles that match what ACTUALLY happened in your reply."
    )
    appendLine(
        "   - Match the length and number of sections to the richness of the reply:"
    )
    appendLine(
        "     * Short/simple reply -> 2 to 3 focused, deeply felt sections."
    )
    appendLine(
        "     * Normal reply -> 4 to 5 rich sections."
    )
    appendLine(
        "     * Long or action-packed reply where you do MANY things (multiple actions, dialogue turns, moving around, handling objects, flashbacks, shifting feelings, noticing new details) -> 6 to 10+ detailed beat-by-beat sections so EVERY meaningful action, reaction, realization, and moment gets its own thought."
    )
    appendLine(
        "   - Cover whichever dimensions genuinely matter in THIS turn, weaving them into custom Markdown sections (`- **Section Title**: ...`):"
    )
    appendLine(
        "     * What I truly think and feel about the user or other characters right now (reading their words, tone, hesitation, or body language, and how my impression/trust shifts)."
    )
    appendLine(
        "     * My honest inner emotions, hidden desires, doubts, secrets, or contradictions behind my outward mask."
    )
    appendLine(
        "     * Each concrete action, gesture, or choice I made during the reply—and the private reason I did it."
    )
    appendLine(
        "     * Vivid sensory & environment details I noticed (lighting, sounds, atmosphere, objects, physical distance, tension in the room)."
    )
    appendLine(
        "     * Memories, promises, suspicions, or flashbacks triggered in this exact moment."
    )
    appendLine(
        "     * Subtext—what I held back, what I almost said, and my next impulse or plan."
    )
    appendLine(
        "6. Write strictly in first-person from your character's mind, staying 100% faithful to your character prompt, personality, backstory, memories, and current roleplay scene. Make every section immersive, specific, and richly detailed."
    )
    appendLine(
        "7. Never mention the $ROLEPLAY_THINKING_OPEN_TAG tags, never break character, and do not write anything after $ROLEPLAY_THINKING_CLOSE_TAG."
    )
    if (customDetail.isNotBlank()) {
        appendLine()
        appendLine("Additional Character Thinking Details & Focus:")
        appendLine(customDetail.trim())
    }
}.trimEnd()

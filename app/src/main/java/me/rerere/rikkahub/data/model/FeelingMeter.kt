package me.rerere.rikkahub.data.model

import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Grouping for the live Feeling & Body-State Meter panel.
 */
@Serializable
enum class FeelingCategory(val label: String) {
    EMOTIONS("Emotions"),
    SENSATIONS("Body & Senses"),
    DESIRES("Desire & Ego"),
}

/**
 * Realism / immersion depth when Natural Human Feeling & Acts mode is active.
 */
@Serializable
enum class NaturalHumanIntensity(
    val label: String,
    val description: String,
) {
    SUBTLE(
        label = "Subtle",
        description = "Grounded human speech, natural tone, light emotional cues",
    ),
    NATURAL(
        label = "Natural",
        description = "Authentic human voice, body language, sensory reactions & full immersion",
    ),
    DEEP(
        label = "Deep & Raw",
        description = "Vivid physical tells, intense emotional continuity, raw unfiltered human reactions",
    ),
}

/**
 * All live-tracked emotions, physical sensations, and inner drives (0..100).
 * Every character (Main Character and each Side Character) maintains an independent live meter.
 */
@Serializable
enum class FeelingType(
    val key: String,
    val label: String,
    val emoji: String,
    val category: FeelingCategory,
    val colorHex: Long,
    val defaultValue: Int,
    val aliases: List<String> = emptyList(),
) {
    // --- Emotions ---
    HAPPY(
        key = "happy",
        label = "Happy",
        emoji = "😊",
        category = FeelingCategory.EMOTIONS,
        colorHex = 0xFF2E7D32,
        defaultValue = 35,
        aliases = listOf("joy", "glad", "cheerful", "smile", "smiling", "delighted", "amused"),
    ),
    SAD(
        key = "sad",
        label = "Sad",
        emoji = "😢",
        category = FeelingCategory.EMOTIONS,
        colorHex = 0xFF3949AB,
        defaultValue = 10,
        aliases = listOf("sorrow", "crying", "tears", "heartbroken", "upset", "depressed", "gloomy"),
    ),
    FEEL_BAD(
        key = "feel_bad",
        label = "Feel Bad",
        emoji = "😔",
        category = FeelingCategory.EMOTIONS,
        colorHex = 0xFF5E35B1,
        defaultValue = 10,
        aliases = listOf("feelbad", "guilt", "guilty", "regret", "sorry", "remorse", "ashamed", "bad"),
    ),
    ALONE(
        key = "alone",
        label = "Alone",
        emoji = "🥀",
        category = FeelingCategory.EMOTIONS,
        colorHex = 0xFF546E7A,
        defaultValue = 15,
        aliases = listOf("lonely", "isolated", "abandoned", "empty", "neglected"),
    ),
    SCARED(
        key = "scared",
        label = "Scared",
        emoji = "😨",
        category = FeelingCategory.EMOTIONS,
        colorHex = 0xFF6A1B9A,
        defaultValue = 8,
        aliases = listOf("fear", "afraid", "anxious", "nervous", "terrified", "worried", "panic", "frightened"),
    ),
    ANGRY(
        key = "angry",
        label = "Angry",
        emoji = "😠",
        category = FeelingCategory.EMOTIONS,
        colorHex = 0xFFD32F2F,
        defaultValue = 8,
        aliases = listOf("mad", "furious", "annoyed", "irritated", "rage", "frustrated", "pissed"),
    ),
    JEALOUS(
        key = "jealous",
        label = "Jealous",
        emoji = "😒",
        category = FeelingCategory.EMOTIONS,
        colorHex = 0xFF00838F,
        defaultValue = 10,
        aliases = listOf("jealousy", "envious", "envy", "resentful"),
    ),
    AFFECTION(
        key = "affection",
        label = "Affection",
        emoji = "💗",
        category = FeelingCategory.EMOTIONS,
        colorHex = 0xFFD81B60,
        defaultValue = 30,
        aliases = listOf("love", "fond", "caring", "attached", "trust", "tender", "sweet"),
    ),
    SHY(
        key = "shy",
        label = "Shy",
        emoji = "😳",
        category = FeelingCategory.EMOTIONS,
        colorHex = 0xFFEC407A,
        defaultValue = 15,
        aliases = listOf("blush", "blushing", "flustered", "embarrassed", "bashful", "nervous_crush"),
    ),

    // --- Physical & Senses ---
    PAIN(
        key = "pain",
        label = "Pain",
        emoji = "🩹",
        category = FeelingCategory.SENSATIONS,
        colorHex = 0xFFC62828,
        defaultValue = 0,
        aliases = listOf("hurt", "hurting", "ache", "sore", "aching", "wounded", "sting"),
    ),
    WARM(
        key = "warm",
        label = "Warm",
        emoji = "☀️",
        category = FeelingCategory.SENSATIONS,
        colorHex = 0xFFEF6C00,
        defaultValue = 35,
        aliases = listOf("warmth", "cozy", "comforted", "flushed", "toasty"),
    ),
    HOT(
        key = "hot",
        label = "Hot",
        emoji = "🔥",
        category = FeelingCategory.SENSATIONS,
        colorHex = 0xFFE64A19,
        defaultValue = 15,
        aliases = listOf("heat", "heated", "burning", "feverish", "steamy", "overheated"),
    ),
    COLD(
        key = "cold",
        label = "Cold",
        emoji = "❄️",
        category = FeelingCategory.SENSATIONS,
        colorHex = 0xFF0288D1,
        defaultValue = 15,
        aliases = listOf("chilly", "freezing", "shivering", "icy", "goosebumps"),
    ),
    WET(
        key = "wet",
        label = "Wet",
        emoji = "💧",
        category = FeelingCategory.SENSATIONS,
        colorHex = 0xFF0097A7,
        defaultValue = 5,
        aliases = listOf("damp", "sweaty", "soaked", "moist", "dripping", "rain_soaked"),
    ),
    PLEASURE(
        key = "pleasure",
        label = "Pleasure",
        emoji = "✨",
        category = FeelingCategory.SENSATIONS,
        colorHex = 0xFFAD1457,
        defaultValue = 15,
        aliases = listOf("bliss", "euphoria", "delight", "tingling", "thrill", "sensual"),
    ),
    TIRED(
        key = "tired",
        label = "Tired",
        emoji = "😮‍💨",
        category = FeelingCategory.SENSATIONS,
        colorHex = 0xFF6D4C41,
        defaultValue = 15,
        aliases = listOf("exhausted", "sleepy", "drained", "fatigued", "weary"),
    ),

    // --- Desire & Ego ---
    HORNY(
        key = "horny",
        label = "Horny",
        emoji = "❤️‍🔥",
        category = FeelingCategory.DESIRES,
        colorHex = 0xFFC2185B,
        defaultValue = 10,
        aliases = listOf("aroused", "arousal", "lust", "desire", "turned_on", "craving", "needy"),
    ),
    GREEDY(
        key = "greedy",
        label = "Greedy",
        emoji = "🤑",
        category = FeelingCategory.DESIRES,
        colorHex = 0xFF2E7D32,
        defaultValue = 15,
        aliases = listOf("greed", "money_hungry", "materialistic", "covetous"),
    ),
    SELFISH(
        key = "selfish",
        label = "Selfish",
        emoji = "👑",
        category = FeelingCategory.DESIRES,
        colorHex = 0xFFF57C00,
        defaultValue = 15,
        aliases = listOf("self_centered", "ego", "egotistical", "entitled", "spoiled"),
    ),
    POSSESSIVE(
        key = "possessive",
        label = "Possessive",
        emoji = "⛓️",
        category = FeelingCategory.DESIRES,
        colorHex = 0xFF880E4F,
        defaultValue = 15,
        aliases = listOf("obsessed", "clinging", "territorial", "protective"),
    );

    companion object {
        private val lookup: Map<String, FeelingType> by lazy {
            buildMap {
                FeelingType.entries.forEach { feeling ->
                    put(feeling.key.lowercase(), feeling)
                    put(feeling.name.lowercase(), feeling)
                    put(feeling.label.lowercase().replace(" ", "_"), feeling)
                    put(feeling.label.lowercase().replace(" ", ""), feeling)
                    feeling.aliases.forEach { alias ->
                        put(alias.lowercase(), feeling)
                        put(alias.lowercase().replace("_", ""), feeling)
                    }
                }
            }
        }

        fun fromKey(raw: String): FeelingType? {
            val normalized = raw.trim().lowercase().replace("-", "_").replace(" ", "_")
            return lookup[normalized] ?: lookup[normalized.replace("_", "")]
        }
    }
}

/**
 * Live emotional & body-state snapshot for a single character at the latest point in the conversation.
 */
data class CharacterFeelingsState(
    val characterName: String,
    val values: Map<FeelingType, Int>,
    val deltas: Map<FeelingType, Int> = emptyMap(),
) {
    fun valueOf(type: FeelingType): Int = (values[type] ?: type.defaultValue).coerceIn(0, 100)

    fun deltaOf(type: FeelingType): Int = deltas[type] ?: 0

    /**
     * Returns the most active / surging feelings right now so the top-bar HUD stays crisp and readable.
     */
    fun topActiveFeelings(limit: Int = 3): List<Pair<FeelingType, Int>> {
        val sorted = FeelingType.entries
            .map { it to valueOf(it) }
            .sortedWith(
                compareByDescending<Pair<FeelingType, Int>> { (_, v) -> v }
                    .thenByDescending { (t, _) -> abs(deltaOf(t)) }
            )
        val elevated = sorted.filter { it.second >= 20 }
        return (if (elevated.isNotEmpty()) elevated else sorted).take(limit)
    }

    /** Formats a compact prompt summary of all notable feelings (`>= 20` or recently changed). */
    fun toPromptSummary(): String {
        val highlighted = FeelingType.entries
            .filter { valueOf(it) >= 20 || deltaOf(it) != 0 }
            .sortedByDescending { valueOf(it) }
            .take(10)
        val items = if (highlighted.isNotEmpty()) highlighted else listOf(
            FeelingType.HAPPY,
            FeelingType.WARM,
            FeelingType.AFFECTION,
        )
        return items.joinToString(" | ") { f ->
            val v = valueOf(f)
            val d = deltaOf(f)
            val deltaStr = when {
                d > 0 -> " (+$d)"
                d < 0 -> " ($d)"
                else -> ""
            }
            "${f.label}: $v%$deltaStr"
        }
    }
}

/**
 * Creates sensible baseline feeling values for a character based on their money/greed profile.
 */
fun defaultFeelingsForCharacter(
    greedLevel: MoneyGreedLevel = MoneyGreedLevel.BALANCED,
): MutableMap<FeelingType, Int> {
    val map = linkedMapOf<FeelingType, Int>()
    FeelingType.entries.forEach { map[it] = it.defaultValue }
    when (greedLevel) {
        MoneyGreedLevel.GENEROUS -> {
            map[FeelingType.GREEDY] = 5
            map[FeelingType.SELFISH] = 5
            map[FeelingType.WARM] = 45
            map[FeelingType.AFFECTION] = 40
        }
        MoneyGreedLevel.BALANCED -> {
            map[FeelingType.GREEDY] = 18
            map[FeelingType.SELFISH] = 15
        }
        MoneyGreedLevel.FRUGAL -> {
            map[FeelingType.GREEDY] = 35
            map[FeelingType.SELFISH] = 28
        }
        MoneyGreedLevel.GREEDY -> {
            map[FeelingType.GREEDY] = 68
            map[FeelingType.SELFISH] = 55
        }
        MoneyGreedLevel.OBSESSED -> {
            map[FeelingType.GREEDY] = 88
            map[FeelingType.SELFISH] = 75
            map[FeelingType.POSSESSIVE] = 45
        }
    }
    return map
}

/**
 * Serializes a map of feeling updates into compact `key=val,key2=val2` string for `SceneEvent.feelingsData`.
 */
fun encodeFeelingsData(updates: Map<FeelingType, String>): String =
    updates.entries.joinToString(",") { (feeling, rawVal) -> "${feeling.key}=${rawVal.trim()}" }

/**
 * Parses `happy=72,hot=+15,cold=-10` into `(FeelingType, rawToken)` pairs.
 * Values starting with `+` or `-` represent relative deltas; plain integers represent absolute 0..100 values.
 */
fun parseFeelingsData(data: String): List<Pair<FeelingType, String>> {
    if (data.isBlank()) return emptyList()
    return data.split(',', ';', '|')
        .mapNotNull { token ->
            val clean = token.trim()
            if (clean.isEmpty()) return@mapNotNull null
            val sepIdx = clean.indexOf('=').takeIf { it > 0 } ?: clean.indexOf(':').takeIf { it > 0 } ?: return@mapNotNull null
            val key = clean.substring(0, sepIdx).trim()
            val rawVal = clean.substring(sepIdx + 1).trim().removeSuffix("%").trim()
            val feeling = FeelingType.fromKey(key) ?: return@mapNotNull null
            if (rawVal.isEmpty()) return@mapNotNull null
            feeling to rawVal
        }
}

/**
 * Applies a parsed feeling update token (`"75"`, `"+12"`, `"-8"`) onto [current] and returns clamped 0..100.
 */
fun applyFeelingToken(current: Int, rawToken: String): Int {
    val clean = rawToken.trim().removeSuffix("%").trim()
    val isRelative = clean.startsWith("+") || clean.startsWith("-")
    val parsed = clean.toIntOrNull() ?: return current.coerceIn(0, 100)
    return if (isRelative) {
        (current + parsed).coerceIn(0, 100)
    } else {
        parsed.coerceIn(0, 100)
    }
}

/**
 * Lightweight deterministic real-time feeling cue analyzer used when an AI model responds
 * without an explicit `<feelings>` tag, so meters still respond smoothly to every turn!
 */
fun inferFeelingDeltasFromText(text: String): Map<FeelingType, Int> {
    if (text.isBlank()) return emptyMap()
    val lower = text.lowercase()
    val deltas = linkedMapOf<FeelingType, Int>()
    fun bump(type: FeelingType, amount: Int) {
        val prev = deltas[type] ?: 0
        deltas[type] = (prev + amount).coerceIn(-25, 25)
    }

    if (Regex("\\b(laugh|laughing|smile|smiling|grin|happy|glad|delighted|chuckle|giggle|joy)\\b").containsMatchIn(lower)) {
        bump(FeelingType.HAPPY, 10)
        bump(FeelingType.SAD, -6)
        bump(FeelingType.ANGRY, -5)
    }
    if (Regex("\\b(cry|crying|tears|sob|sad|heartbreak|miserable|depressed|sigh sadly)\\b").containsMatchIn(lower)) {
        bump(FeelingType.SAD, 12)
        bump(FeelingType.HAPPY, -10)
    }
    if (Regex("\\b(sorry|apologize|guilt|guilty|regret|feel bad|my fault|ashamed|forgive me)\\b").containsMatchIn(lower)) {
        bump(FeelingType.FEEL_BAD, 12)
    }
    if (Regex("\\b(alone|lonely|nobody|left me|by myself|abandoned|empty room|miss you)\\b").containsMatchIn(lower)) {
        bump(FeelingType.ALONE, 12)
    }
    if (Regex("\\b(scared|afraid|fear|trembl|shaking|nervous|panic|terrified|heartbeat racing|anxious)\\b").containsMatchIn(lower)) {
        bump(FeelingType.SCARED, 12)
    }
    if (Regex("\\b(angry|furious|mad|snap|glare|yell|shout|clench|irritated|pissed|annoyed|shut up)\\b").containsMatchIn(lower)) {
        bump(FeelingType.ANGRY, 14)
        bump(FeelingType.HAPPY, -8)
    }
    if (Regex("\\b(jealous|envy|envious|who is she|who is he|why were you with|all mine|looking at them)\\b").containsMatchIn(lower)) {
        bump(FeelingType.JEALOUS, 14)
        bump(FeelingType.POSSESSIVE, 8)
    }
    if (Regex("\\b(hurt|pain|ache|aching|sore|wince|ouch|bruise|wound|stinging|throbbing)\\b").containsMatchIn(lower)) {
        bump(FeelingType.PAIN, 12)
    }
    if (Regex("\\b(warm|cozy|hug|embrace|snuggle|cuddle|softly|gentle|tender|love you)\\b").containsMatchIn(lower)) {
        bump(FeelingType.WARM, 10)
        bump(FeelingType.AFFECTION, 10)
        bump(FeelingType.COLD, -8)
    }
    if (Regex("\\b(hot|burning up|flushed|heat|steamy|sweat|breathless|feverish|face burning)\\b").containsMatchIn(lower)) {
        bump(FeelingType.HOT, 12)
        bump(FeelingType.WARM, 6)
        bump(FeelingType.COLD, -10)
    }
    if (Regex("\\b(cold|freezing|shiver|chilly|goosebumps|icy|draft)\\b").containsMatchIn(lower)) {
        bump(FeelingType.COLD, 12)
        bump(FeelingType.WARM, -8)
        bump(FeelingType.HOT, -8)
    }
    if (Regex("\\b(wet|soaked|damp|dripping|rain|shower|sweaty|moist|slick)\\b").containsMatchIn(lower)) {
        bump(FeelingType.WET, 12)
    }
    if (Regex("\\b(pleasure|bliss|moan|shiver of delight|feels so good|euphoria|ecstasy|tingle)\\b").containsMatchIn(lower)) {
        bump(FeelingType.PLEASURE, 14)
        bump(FeelingType.WARM, 6)
    }
    if (Regex("\\b(horny|aroused|desire|craving|lust|kiss deeply|want you|need you|turned on|seductive|bite lip)\\b").containsMatchIn(lower)) {
        bump(FeelingType.HORNY, 14)
        bump(FeelingType.HOT, 8)
        bump(FeelingType.PLEASURE, 6)
    }
    if (Regex("\\b(blush|blushing|flustered|shy|stammer|look away|embarrassed|cheeks red)\\b").containsMatchIn(lower)) {
        bump(FeelingType.SHY, 12)
        bump(FeelingType.WARM, 6)
    }
    if (Regex("\\b(money|cash|dollar|rich|expensive|pay me|buy me|greedy|more money|thousand)\\b").containsMatchIn(lower)) {
        bump(FeelingType.GREEDY, 10)
    }
    if (Regex("\\b(mine|my turn|don't care about them|for myself|selfish|only me|give it to me)\\b").containsMatchIn(lower)) {
        bump(FeelingType.SELFISH, 10)
    }
    if (Regex("\\b(tired|exhausted|sleepy|yawn|drained|heavy eyes|need rest)\\b").containsMatchIn(lower)) {
        bump(FeelingType.TIRED, 10)
    }
    return deltas
}

package me.rerere.rikkahub.data.model

import kotlinx.serialization.Serializable
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * How strongly a character cares about, craves, protects, or chases money in realistic roleplay.
 */
@Serializable
enum class MoneyGreedLevel(
    val label: String,
    val shortBadge: String,
    val ruleText: String,
) {
    GENEROUS(
        label = "Generous / Carefree",
        shortBadge = "Generous",
        ruleText = "Doesn't obsess over cash. Happily shares, buys things for people they care about, and rarely demands payment for favors.",
    ),
    BALANCED(
        label = "Realistic / Balanced",
        shortBadge = "Balanced",
        ruleText = "Has normal everyday money sense. Appreciates fair pay, gifts, and help; remembers favors and budgets realistically before spending.",
    ),
    FRUGAL(
        label = "Careful / Frugal",
        shortBadge = "Frugal",
        ruleText = "Protective of every dollar. Hates wasting cash, tracks debts closely, hesitates to lend money, and always notices prices or bargains.",
    ),
    GREEDY(
        label = "Greedy / Money-Hungry",
        shortBadge = "Greedy",
        ruleText = "Strongly motivated by money. Eyes cash with real desire, flatters wealthy people, negotiates for bigger payouts, asks what's in it for them, and is genuinely tempted to do extra favors for the right price.",
    ),
    OBSESSED(
        label = "Desperate / Obsessed",
        shortBadge = "Obsessed",
        ruleText = "Money drives nearly every decision. Constantly notices who is rich or broke, remembers every single dollar owed, gets envious or restless around big money, and will bend rules, swallow pride, or strike bold deals for cash.",
    ),
}

/**
 * Record of a single money transfer inside a chat timeline, derived directly from [UIMessagePart.SceneEvent].
 */
data class MoneyTransaction(
    val messageIndex: Int,
    val fromName: String,
    val toName: String,
    val amount: Double,
    val note: String,
    val description: String,
)

/** Clean US-dollar formatter (e.g. `$1,250`, `$25.50`, or `$∞` when infinite). */
fun formatUsd(amount: Double, isInfinite: Boolean = false): String {
    if (isInfinite) return "$∞"
    val safe = if (amount.isFinite()) amount.coerceAtLeast(0.0) else 0.0
    val roundedCents = (safe * 100.0).roundToLong()
    val hasCents = (roundedCents % 100L) != 0L
    val fmt = NumberFormat.getCurrencyInstance(Locale.US).apply {
        minimumFractionDigits = if (hasCents) 2 else 0
        maximumFractionDigits = if (hasCents) 2 else 0
    }
    return fmt.format(roundedCents / 100.0)
}

/** Compact dollar badge for tight UI chips (`$1.2k`, `$500`, `$∞`). */
fun formatUsdCompact(amount: Double, isInfinite: Boolean = false): String {
    if (isInfinite) return "$∞"
    val safe = if (amount.isFinite()) amount.coerceAtLeast(0.0) else 0.0
    return when {
        safe >= 1_000_000 -> "$${trimTrailingZero(safe / 1_000_000)}M"
        safe >= 10_000 -> "$${trimTrailingZero(safe / 1_000)}k"
        else -> formatUsd(safe)
    }
}

private fun trimTrailingZero(value: Double): String {
    val oneDecimal = ((value * 10.0).roundToLong()) / 10.0
    return if (abs(oneDecimal - oneDecimal.toLong()) < 0.001) {
        oneDecimal.toLong().toString()
    } else {
        String.format(Locale.US, "%.1f", oneDecimal)
    }
}

/** Parses user-typed money inputs like `"$1,250.50"` or `"500"` safely into a non-negative Double. */
fun parseUsdInput(raw: String): Double? {
    val cleaned = raw.replace("$", "")
        .replace(",", "")
        .replace(" ", "")
        .trim()
    if (cleaned.isEmpty()) return null
    val parsed = cleaned.toDoubleOrNull() ?: return null
    if (!parsed.isFinite() || parsed < 0.0) return null
    return ((parsed * 100.0).roundToLong()) / 100.0
}

val MONEY_REASON_PRESETS = listOf(
    "Gift",
    "Tip",
    "Payment",
    "Favor",
    "Bribe",
    "Loan",
    "Allowance",
    "Shopping",
    "Food / Bills",
    "Secret",
)

val MONEY_QUICK_AMOUNTS = listOf(10.0, 20.0, 50.0, 100.0, 500.0, 1000.0)

const val USER_WALLET_KEY = "user"

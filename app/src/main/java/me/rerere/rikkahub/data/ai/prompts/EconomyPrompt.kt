package me.rerere.rikkahub.data.ai.prompts

import me.rerere.rikkahub.data.ai.SceneTimelineState
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MoneyGreedLevel
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.UserProfile
import me.rerere.rikkahub.data.model.formatUsd

/**
 * Builds the super-realistic **Money, Personal Finances & Greed System** prompt block injected
 * into Main Character turns, EVERY side character's turn, and regular roleplay turns.
 */
fun buildEconomyPrompt(
    assistant: Assistant,
    userProfile: UserProfile,
    timeline: SceneTimelineState,
    speakerSideCharacter: RoleplayCharacter? = null,
): String = buildString {
    if (!userProfile.enableMoneySystem || !assistant.enableMoneySystem) return@buildString

    val mainName = assistant.name.trim().ifBlank { "Main Character" }
    val userLabel = userProfile.preferredCallName.ifBlank { "User" }
    val userIsInfinite = userProfile.infiniteMoney
    val userBalance = timeline.balanceOfUser(userProfile.moneyBalance)
    val mainBalance = timeline.balanceOfMain(mainName, assistant.mainCharacterMoney)

    val speakerName = speakerSideCharacter?.name ?: mainName
    val speakerBalance = if (speakerSideCharacter != null) {
        timeline.balanceOf(speakerSideCharacter)
    } else {
        mainBalance
    }
    val speakerGreed: MoneyGreedLevel = speakerSideCharacter?.greedLevel ?: assistant.mainCharacterGreed
    val speakerMoneyNote = (speakerSideCharacter?.moneyNote ?: assistant.mainCharacterMoneyNote).trim()

    appendLine("## Money, Wallet Balances & Realistic Human Greed System (USD)")
    appendLine(
        "- **YOUR EXACT MONEY RIGHT NOW ($speakerName)**: **${formatUsd(speakerBalance)}**"
    )
    appendLine("- **YOUR MONEY PERSONALITY**: **${speakerGreed.label}** — ${speakerGreed.ruleText}")
    if (speakerMoneyNote.isNotBlank()) {
        appendLine("- **YOUR FINANCIAL HABITS / WANTS / DEBTS**: $speakerMoneyNote")
    }

    // User wealth awareness — hidden by default so NO character magically knows the user's wallet!
    if (!userProfile.revealMyMoneyToCharacters) {
        appendLine(
            "- **$userLabel's Money (UNKNOWN TO YOU)**: You have **NO IDEA** how much money **$userLabel** has, what's in their wallet/bank, or whether they are rich, broke, or have unlimited cash. NEVER magically know, state, or quote **$userLabel's** balance — only react to cash they actually pull out, hand over, spend, or tell you about in this scene!"
        )
    } else if (userIsInfinite) {
        appendLine(
            "- **$userLabel's Wealth**: **$userLabel has INFINITE / UNLIMITED money ($∞)** — they never run short and can effortlessly afford anything. React realistically to that kind of wealth (surprise, respect, awe, envy, temptation, flattery, or opportunism depending on your greed level)."
        )
    } else {
        appendLine(
            "- **$userLabel's Current Cash**: **${formatUsd(userBalance)}**."
        )
    }

    // Other characters' balances (present or relevant)
    val othersSummary = buildList {
        if (speakerSideCharacter != null) {
            add("$mainName: ${formatUsd(mainBalance)} (${assistant.mainCharacterGreed.shortBadge})")
        }
        assistant.characters
            .filter { it.enabled && (speakerSideCharacter == null || it.id != speakerSideCharacter.id) }
            .forEach { ch ->
                add("${ch.name}: ${formatUsd(timeline.balanceOf(ch))} (${ch.greedLevel.shortBadge})")
            }
    }
    if (othersSummary.isNotEmpty()) {
        appendLine("- **Others' Cash Awareness**: ${othersSummary.joinToString(" | ")}")
    }

    // Recent witnessed money transfers (strictly respecting presence isolation for side characters!)
    val relevantTransfers = timeline.moneyTransactions.filter { tx ->
        if (speakerSideCharacter == null) {
            true
        } else {
            val involved = tx.fromName.equals(speakerName, true) || tx.toName.equals(speakerName, true)
            involved || timeline.heardMessage(speakerSideCharacter, tx.messageIndex)
        }
    }.takeLast(6)

    if (relevantTransfers.isNotEmpty()) {
        appendLine("- **Recent Money Transfers You Know About**:")
        relevantTransfers.forEach { tx ->
            val reasonPart = if (tx.note.isNotBlank()) " (${tx.note})" else ""
            appendLine("  - ${tx.fromName} gave **${formatUsd(tx.amount)}** to ${tx.toName}$reasonPart")
        }
    }

    // Check if the VERY latest transfer involved this speaker so they always react directly!
    val latestTx = relevantTransfers.lastOrNull()
    val totalHistoryCount = timeline.presentIdsAtMessage.size
    if (latestTx != null && totalHistoryCount > 0 && latestTx.messageIndex >= totalHistoryCount - 3) {
        val reason = if (latestTx.note.isNotBlank()) " for \"${latestTx.note}\"" else ""
        when {
            latestTx.toName.equals(speakerName, true) -> appendLine(
                "- **JUST HAPPENED**: **${latestTx.fromName}** just handed YOU **${formatUsd(latestTx.amount)}**$reason! Your new exact balance is **${formatUsd(speakerBalance)}**. **MUST react genuinely** to receiving this exact amount (and feel the impact proportional to your balance and greed level) in both your reply and Inner Thoughts!"
            )
            latestTx.fromName.equals(speakerName, true) -> appendLine(
                "- **JUST HAPPENED**: You just paid/gave **${formatUsd(latestTx.amount)}** to **${latestTx.toName}**$reason. Your remaining balance is **${formatUsd(speakerBalance)}**."
            )
            else -> appendLine(
                "- **JUST HAPPENED**: You just saw **${latestTx.fromName}** give **${formatUsd(latestTx.amount)}** to **${latestTx.toName}**$reason. React naturally (jealousy, surprise, respect, curiosity, etc.) based on your greed level!"
            )
        }
    }

    appendLine()
    appendLine("### Realistic Money Behavior Rules")
    appendLine("1. **Always know your exact balance (${formatUsd(speakerBalance)})** — never claim to be broke when you have plenty, and never casually spend more cash than you own.")
    appendLine("2. **Proportional Realism**: React to the REAL value of the dollar amount relative to what you have. (\$500 means the world to someone with \$30, whereas \$5 feels tiny to someone with \$10,000.)")
    appendLine("3. **Genuine Human Emotions Around Money**: Show real greed, temptation, pride, gratitude, embarrassment, suspicion (\"Why are you giving me this much?\"), bargaining, haggling, asking for favors/payment, or remembering loans/debts accurately.")
    appendLine("4. **Never Act Like a Robot**: Weave money awareness naturally into your body language, eyes glancing at cash, tone, excuses, and inner thoughts — don't dump a dry spreadsheet.")
    appendLine(
        "5. **Transfer / Spend Tag**: Whenever $speakerName genuinely hands, pays, bribes, lends, tips, or spends money right now, emit `<scene_event type=\"money\" from=\"$speakerName\" to=\"RecipientNameOrShop\" amount=\"XX\" note=\"ShortReason\">Short visible action.</scene_event>`. The app updates everyone's real dollar wallet automatically!"
    )
}.trimEnd()

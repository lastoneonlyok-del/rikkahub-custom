package me.rerere.rikkahub.ui.components.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.ai.ui.UIMessage
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.MoneyBag02
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.computeSceneTimeline
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MONEY_QUICK_AMOUNTS
import me.rerere.rikkahub.data.model.MONEY_REASON_PRESETS
import me.rerere.rikkahub.data.model.MoneyGreedLevel
import me.rerere.rikkahub.data.model.RoleplayCharacter
import me.rerere.rikkahub.data.model.UserProfile
import me.rerere.rikkahub.data.model.formatUsd
import me.rerere.rikkahub.data.model.parseUsdInput
import me.rerere.rikkahub.ui.pages.assistant.detail.roleplayCharacterPalette
import kotlin.uuid.Uuid

private val WalletGreen = Color(0xFF2E7D32)

private sealed interface WalletActor {
    data object User : WalletActor
    data object MainCharacter : WalletActor
    data class SideCharacter(val character: RoleplayCharacter) : WalletActor
}

private fun WalletActor.actorKey(): String = when (this) {
    WalletActor.User -> "user"
    WalletActor.MainCharacter -> "main"
    is WalletActor.SideCharacter -> "char_${character.id}"
}

private fun WalletActor.displayName(userLabel: String, mainName: String): String = when (this) {
    WalletActor.User -> userLabel
    WalletActor.MainCharacter -> mainName
    is WalletActor.SideCharacter -> character.name
}

/**
 * Dedicated non-intrusive bottom sheet for the live **Wallets, Greed & Send Money** system:
 * - Shows exact live US-dollar balances for You (`$∞` when Infinite), Main Character, and every Side Character
 * - Shows each character's greed level & lets you edit any balance or toggle Infinite Money immediately
 * - Lets you send/give money from anyone to anyone with reason chips & optional immediate recipient reaction
 * - Shows the live transaction log for the current conversation
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SceneMoneySheet(
    assistant: Assistant,
    userProfile: UserProfile,
    messages: List<UIMessage>,
    initialRecipientId: Uuid? = null,
    initialRecipientIsMain: Boolean = false,
    onUpdateAssistant: (Assistant) -> Unit,
    onUpdateUserProfile: (UserProfile) -> Unit,
    onTransferMoney: (
        fromName: String,
        toName: String,
        amount: Double,
        note: String,
        fromCharacter: RoleplayCharacter?,
        toCharacter: RoleplayCharacter?,
        toIsMainCharacter: Boolean,
        reactAfter: Boolean,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val mainName = assistant.name.trim().ifBlank { stringResource(R.string.assistant_page_default_assistant) }
    val userLabel = userProfile.preferredCallName.ifBlank { "You" }
    val enabledChars = remember(assistant.characters) { assistant.characters.filter { it.enabled } }

    val timeline = remember(
        messages,
        assistant.characters,
        assistant.startingLocation,
        assistant.defaultEnvironmentNote,
        assistant.sceneLocations,
        assistant.name,
        userProfile.moneyBalance,
        userProfile.infiniteMoney,
        userProfile.preferredCallName,
        assistant.mainCharacterMoney,
    ) {
        computeSceneTimeline(
            messages = messages,
            characters = assistant.characters,
            startingLocation = assistant.startingLocation,
            defaultEnvironmentNote = assistant.defaultEnvironmentNote,
            knownLocations = assistant.sceneLocations,
            mainCharacterName = assistant.name,
            userStartingMoney = userProfile.moneyBalance,
            userInfiniteMoney = userProfile.infiniteMoney,
            userDisplayName = userProfile.preferredCallName,
            mainStartingMoney = assistant.mainCharacterMoney,
        )
    }

    val actors = remember(enabledChars) {
        buildList {
            add(WalletActor.User)
            add(WalletActor.MainCharacter)
            enabledChars.forEach { add(WalletActor.SideCharacter(it)) }
        }
    }

    var fromActor by remember { mutableStateOf<WalletActor>(WalletActor.User) }
    var toActor by remember {
        mutableStateOf<WalletActor>(
            when {
                initialRecipientId != null -> enabledChars.firstOrNull { it.id == initialRecipientId }
                    ?.let { WalletActor.SideCharacter(it) } ?: WalletActor.MainCharacter
                initialRecipientIsMain -> WalletActor.MainCharacter
                else -> WalletActor.MainCharacter
            }
        )
    }
    var amountText by remember { mutableStateOf("50") }
    var selectedReason by remember { mutableStateOf("Gift") }
    var customNote by remember { mutableStateOf("") }
    var reactAfter by remember { mutableStateOf(true) }
    var editingWalletActor by remember { mutableStateOf<WalletActor?>(null) }

    val parsedAmount = parseUsdInput(amountText)
    val fromBalance = when (val a = fromActor) {
        WalletActor.User -> if (userProfile.infiniteMoney) Double.POSITIVE_INFINITY else timeline.balanceOfUser(userProfile.moneyBalance)
        WalletActor.MainCharacter -> timeline.balanceOfMain(mainName, assistant.mainCharacterMoney)
        is WalletActor.SideCharacter -> timeline.balanceOf(a.character)
    }
    val sameSenderAndRecipient = fromActor.actorKey() == toActor.actorKey()
    val hasEnoughFunds = parsedAmount != null && parsedAmount > 0.0 && parsedAmount <= fromBalance + 0.001

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(HugeIcons.MoneyBag02, null, tint = WalletGreen, modifier = Modifier.size(22.dp))
                    Text(
                        text = stringResource(R.string.scene_money_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
                Switch(
                    checked = userProfile.enableMoneySystem && assistant.enableMoneySystem,
                    onCheckedChange = { enabled ->
                        onUpdateUserProfile(userProfile.copy(enableMoneySystem = enabled))
                        onUpdateAssistant(assistant.copy(enableMoneySystem = enabled))
                    },
                )
            }

            // Live Wallets Overview
            Text(
                text = "Live Wallets (Tap Edit to Adjust)",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            WalletBalanceRow(
                name = "$userLabel (You)",
                subtitle = if (userProfile.infiniteMoney) "Unlimited wealth — never runs out" else "Starting: ${formatUsd(userProfile.moneyBalance)}",
                balanceText = formatUsd(timeline.balanceOfUser(userProfile.moneyBalance), userProfile.infiniteMoney),
                badge = if (userProfile.infiniteMoney) "Infinite" else null,
                accent = WalletGreen,
                onEdit = { editingWalletActor = WalletActor.User },
            )
            WalletBalanceRow(
                name = "$mainName (Main)",
                subtitle = assistant.mainCharacterMoneyNote.ifBlank { assistant.mainCharacterGreed.label },
                balanceText = formatUsd(timeline.balanceOfMain(mainName, assistant.mainCharacterMoney)),
                badge = assistant.mainCharacterGreed.shortBadge,
                accent = cs.primary,
                onEdit = { editingWalletActor = WalletActor.MainCharacter },
            )
            enabledChars.forEach { ch ->
                val pal = roleplayCharacterPalette(ch.accentColorIndex, cs)
                WalletBalanceRow(
                    name = ch.displayLabel,
                    subtitle = buildString {
                        append(if (timeline.isPresent(ch)) "In scene" else "Away")
                        if (ch.moneyNote.isNotBlank()) append(" · ${ch.moneyNote}")
                    },
                    balanceText = formatUsd(timeline.balanceOf(ch)),
                    badge = ch.greedLevel.shortBadge,
                    accent = pal.accent,
                    onEdit = { editingWalletActor = WalletActor.SideCharacter(ch) },
                )
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

            // Quick Send / Give Money
            Text(
                text = "Send / Give Money ($)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )

            Text("From", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                actors.forEach { actor ->
                    FilterChip(
                        selected = fromActor.actorKey() == actor.actorKey(),
                        onClick = { fromActor = actor },
                        label = { Text(actor.displayName(userLabel, mainName)) },
                    )
                }
            }

            Text("To", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                actors.forEach { actor ->
                    FilterChip(
                        selected = toActor.actorKey() == actor.actorKey(),
                        onClick = { toActor = actor },
                        label = { Text(actor.displayName(userLabel, mainName)) },
                    )
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount (USD $)") },
                prefix = { Text("$") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = parsedAmount == null || parsedAmount <= 0.0 || !hasEnoughFunds,
                supportingText = {
                    when {
                        sameSenderAndRecipient -> Text("Choose a different recipient.", color = cs.error)
                        parsedAmount == null || parsedAmount <= 0.0 -> Text("Enter a valid dollar amount.")
                        !hasEnoughFunds -> Text("Insufficient funds (has ${formatUsd(fromBalance)}).", color = cs.error)
                        else -> Text("Sender has ${formatUsd(fromBalance, fromActor is WalletActor.User && userProfile.infiniteMoney)} available.")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MONEY_QUICK_AMOUNTS.forEach { preset ->
                    FilterChip(
                        selected = parsedAmount == preset,
                        onClick = { amountText = preset.toInt().toString() },
                        label = { Text(formatUsd(preset)) },
                    )
                }
            }

            Text("Reason / Type", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MONEY_REASON_PRESETS.forEach { reason ->
                    FilterChip(
                        selected = selectedReason == reason,
                        onClick = { selectedReason = reason },
                        label = { Text(reason) },
                    )
                }
            }

            OutlinedTextField(
                value = customNote,
                onValueChange = { customNote = it },
                label = { Text("Optional Note (e.g., Buy lunch, keep quiet, new dress)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { reactAfter = !reactAfter },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Let Recipient React Now",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        )
                        Text(
                            text = "Triggers an immediate reply reacting to receiving the exact amount",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Switch(checked = reactAfter, onCheckedChange = { reactAfter = it })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    enabled = !sameSenderAndRecipient && hasEnoughFunds && parsedAmount != null && parsedAmount > 0.0,
                    onClick = {
                        val amt = parsedAmount ?: return@Button
                        val finalNote = customNote.trim().ifBlank { selectedReason }
                        val fromChar = (fromActor as? WalletActor.SideCharacter)?.character
                        val toChar = (toActor as? WalletActor.SideCharacter)?.character
                        val toIsMain = toActor is WalletActor.MainCharacter
                        onDismiss()
                        onTransferMoney(
                            fromActor.displayName(userLabel, mainName),
                            toActor.displayName(userLabel, mainName),
                            amt,
                            finalNote,
                            fromChar,
                            toChar,
                            toIsMain,
                            reactAfter && toActor !is WalletActor.User,
                        )
                    },
                    modifier = Modifier.weight(1.5f),
                ) {
                    Icon(HugeIcons.MoneyBag02, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Send ${parsedAmount?.let { formatUsd(it) } ?: "$"}")
                }
            }

            // Recent Transfer History
            if (timeline.moneyTransactions.isNotEmpty()) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                Text(
                    text = "Recent Transfers (${timeline.moneyTransactions.size})",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
                timeline.moneyTransactions.asReversed().take(10).forEach { tx ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${tx.fromName} → ${tx.toName}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                                if (tx.note.isNotBlank()) {
                                    Text(
                                        text = tx.note,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = formatUsd(tx.amount),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = WalletGreen,
                            )
                        }
                    }
                }
            }
        }
    }

    // Inline quick balance editor dialog
    editingWalletActor?.let { target ->
        var editBalance by remember(target.actorKey()) {
            val initial = when (target) {
                WalletActor.User -> userProfile.moneyBalance
                WalletActor.MainCharacter -> assistant.mainCharacterMoney
                is WalletActor.SideCharacter -> target.character.moneyBalance
            }
            mutableStateOf(if (initial % 1.0 == 0.0) initial.toLong().toString() else initial.toString())
        }
        var editInfinite by remember(target.actorKey()) { mutableStateOf(userProfile.infiniteMoney) }
        var editRevealMyMoney by remember(target.actorKey()) { mutableStateOf(userProfile.revealMyMoneyToCharacters) }
        var editGreed by remember(target.actorKey()) {
            mutableStateOf(
                when (target) {
                    WalletActor.MainCharacter -> assistant.mainCharacterGreed
                    is WalletActor.SideCharacter -> target.character.greedLevel
                    WalletActor.User -> MoneyGreedLevel.BALANCED
                }
            )
        }

        AlertDialog(
            onDismissRequest = { editingWalletActor = null },
            title = { Text("Edit ${target.displayName(userLabel, mainName)}'s Money") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (target is WalletActor.User) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editInfinite = !editInfinite },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Infinite Money ($∞)", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = editInfinite, onCheckedChange = { editInfinite = it })
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editRevealMyMoney = !editRevealMyMoney },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Characters Know My Balance", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "OFF = private (they can't see your wallet)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = editRevealMyMoney, onCheckedChange = { editRevealMyMoney = it })
                        }
                    }
                    OutlinedTextField(
                        value = editBalance,
                        onValueChange = { editBalance = it },
                        enabled = !(target is WalletActor.User && editInfinite),
                        label = { Text("Starting Balance (USD $)") },
                        prefix = { Text("$") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (target !is WalletActor.User) {
                        Text("Money Greed Level", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MoneyGreedLevel.entries.forEach { lvl ->
                                FilterChip(
                                    selected = editGreed == lvl,
                                    onClick = { editGreed = lvl },
                                    label = { Text(lvl.shortBadge) },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = parseUsdInput(editBalance) ?: 0.0
                        when (target) {
                            WalletActor.User -> onUpdateUserProfile(
                                userProfile.copy(
                                    moneyBalance = parsed,
                                    infiniteMoney = editInfinite,
                                    revealMyMoneyToCharacters = editRevealMyMoney,
                                )
                            )
                            WalletActor.MainCharacter -> onUpdateAssistant(
                                assistant.copy(
                                    mainCharacterMoney = parsed,
                                    mainCharacterGreed = editGreed,
                                )
                            )
                            is WalletActor.SideCharacter -> onUpdateAssistant(
                                assistant.copy(
                                    characters = assistant.characters.map { ch ->
                                        if (ch.id == target.character.id) {
                                            ch.copy(moneyBalance = parsed, greedLevel = editGreed)
                                        } else ch
                                    }
                                )
                            )
                        }
                        editingWalletActor = null
                    }
                ) {
                    Text(stringResource(R.string.chat_page_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingWalletActor = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun WalletBalanceRow(
    name: String,
    subtitle: String,
    balanceText: String,
    badge: String?,
    accent: Color,
    onEdit: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "$",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!badge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accent.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = balanceText,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = WalletGreen,
                )
                Text(
                    text = "Edit",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.primary,
                )
            }
        }
    }
}

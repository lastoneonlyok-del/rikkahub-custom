package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Book01
import me.rerere.hugeicons.stroke.Brain02
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Eye
import me.rerere.hugeicons.stroke.InLove
import me.rerere.hugeicons.stroke.MoneyBag02
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.UserCircle
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.prompts.buildUserProfilePrompt
import me.rerere.rikkahub.data.model.MONEY_QUICK_AMOUNTS
import me.rerere.rikkahub.data.model.UserProfile
import me.rerere.rikkahub.data.model.formatUsd
import me.rerere.rikkahub.data.model.parseUsdInput
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.switchItem
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import me.rerere.ui.components.RikkaConfirmDialog
import me.rerere.ui.toast.ToastType
import org.koin.androidx.compose.koinViewModel

private val PRONOUN_PRESETS = listOf(
    "Male (he/him)",
    "Female (she/her)",
    "Non-binary (they/them)",
)

private val PERSONALITY_TRAITS = listOf(
    "Calm",
    "Caring",
    "Introverted",
    "Extroverted",
    "Funny",
    "Sarcastic",
    "Loyal",
    "Quiet",
    "Protective",
    "Curious",
    "Overthinker",
    "Playful",
    "Direct",
    "Confident",
    "Sensitive",
)

private val SPEAKING_PRESETS = listOf(
    "Short & natural",
    "Warm & friendly",
    "Direct & honest",
    "Playful teasing",
    "Calm & thoughtful",
    "Uses casual slang",
)

/**
 * Settings screen for **My Profile & Data** ([UserProfile]) — lets users save detailed
 * real-world persona details once so every assistant, Main Character, and side character
 * knows them realistically.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingUserProfilePage(vm: SettingVM = koinViewModel()) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val toaster = LocalToaster.current

    var draft by remember { mutableStateOf(settings.userProfile) }
    var initialized by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(settings.init) {
        if (!settings.init && !initialized) {
            draft = settings.userProfile
            initialized = true
        }
    }

    fun saveProfile(next: UserProfile = draft, showToast: Boolean = false) {
        val cleaned = next.copy(
            name = next.name.trim(),
            nickname = next.nickname.trim(),
            age = next.age.trim(),
            genderPronouns = next.genderPronouns.trim(),
            occupation = next.occupation.trim(),
            appearance = next.appearance.trim(),
            personality = next.personality.trim(),
            speakingStyle = next.speakingStyle.trim(),
            background = next.background.trim(),
            likesAndDislikes = next.likesAndDislikes.trim(),
            relationshipsNote = next.relationshipsNote.trim(),
            extraDetails = next.extraDetails.trim(),
        )
        vm.updateSettings { current ->
            val callName = cleaned.preferredCallName
            current.copy(
                userProfile = cleaned,
                displaySetting = if (callName.isNotBlank()) {
                    current.displaySetting.copy(userNickname = callName)
                } else {
                    current.displaySetting
                },
            )
        }
        if (showToast) {
            toaster.show("Profile saved! All characters will know these details.", type = ToastType.Success)
        }
    }

    fun appendTrait(current: String, trait: String): String {
        val items = current.split(",").map { it.trim() }.filter { it.isNotBlank() }
        return if (items.any { it.equals(trait, ignoreCase = true) }) {
            items.filterNot { it.equals(trait, ignoreCase = true) }.joinToString(", ")
        } else {
            (items + trait).joinToString(", ")
        }
    }

    val hasUnsavedChanges = initialized && draft != settings.userProfile
    val latestDraft by rememberUpdatedState(draft)
    val latestSaved by rememberUpdatedState(settings.userProfile)
    val latestInitialized by rememberUpdatedState(initialized)

    // Auto-save any typed edits when leaving the page so users never lose changes if they press Back
    DisposableEffect(Unit) {
        onDispose {
            if (latestInitialized && latestDraft != latestSaved) {
                saveProfile(latestDraft, showToast = false)
            }
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val completionFraction = (draft.filledFieldCount / 12f).coerceIn(0f, 1f)
    val previewText = remember(draft) {
        buildUserProfilePrompt(
            profile = draft,
            isSideCharacter = draft.shareWithAllCharacters,
            characterName = "Characters",
        )
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(stringResource(R.string.setting_user_profile_title))
                },
                navigationIcon = { BackButton() },
                actions = {
                    if (draft.hasAnyData) {
                        IconButton(onClick = { showClearConfirm = true }) {
                            Icon(HugeIcons.Delete01, contentDescription = stringResource(R.string.delete))
                        }
                    }
                    TextButton(onClick = { saveProfile(draft, showToast = true) }) {
                        Text(
                            text = if (hasUnsavedChanges) "${stringResource(R.string.chat_page_save)} •" else stringResource(R.string.chat_page_save),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .imePadding(),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Controls & Completeness card
            item("status") {
                CardGroup(
                    title = { Text("Sharing & Realism") },
                ) {
                    formItem {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Profile Completeness",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = "${draft.filledFieldCount} / 12 fields",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.primary,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { completionFraction },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "Every assistant, Main Character, and side character will naturally know who you are using these details.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    switchItem(
                        checked = draft.enabled,
                        onCheckedChange = { enabled ->
                            draft = draft.copy(enabled = enabled)
                            saveProfile(draft)
                        },
                        headlineContent = { Text("Share My Profile with AI") },
                        supportingContent = { Text("Include your details automatically in all chats") },
                    )
                    switchItem(
                        checked = draft.shareWithAllCharacters,
                        onCheckedChange = { shareAll ->
                            draft = draft.copy(shareWithAllCharacters = shareAll)
                            saveProfile(draft)
                        },
                        headlineContent = { Text("Share with ALL Side Characters") },
                        supportingContent = { Text("Every created & auto-generated character knows you too (off = Main Character only)") },
                    )
                    switchItem(
                        checked = draft.respectRealismNote,
                        onCheckedChange = { realistic ->
                            draft = draft.copy(respectRealismNote = realistic)
                            saveProfile(draft)
                        },
                        headlineContent = { Text("Realistic Natural Behavior") },
                        supportingContent = { Text("Characters weave your traits in naturally — never awkwardly list your profile back to you") },
                    )
                    item(
                        onClick = { showPreview = !showPreview },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.Eye,
                                containerColor = colorScheme.tertiaryContainer,
                                contentColor = colorScheme.onTertiaryContainer,
                            )
                        },
                        headlineContent = { Text(if (showPreview) "Hide AI Preview" else "Preview What AI Sees") },
                        supportingContent = { Text("Inspect the exact profile prompt sent to characters") },
                    )
                }
            }

            if (showPreview) {
                item("preview") {
                    AnimatedVisibility(visible = showPreview) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = previewText.ifBlank { "No profile data active yet. Fill in details below and turn on Share My Profile." },
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
            }

            // Basic Identity
            item("identity") {
                CardGroup(
                    title = { Text("Basic Identity") },
                ) {
                    formItem {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            CardGroupIcon(
                                icon = HugeIcons.UserCircle,
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer,
                            )
                            Text("Who You Are", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = draft.name,
                                onValueChange = { draft = draft.copy(name = it) },
                                label = { Text("Your Name") },
                                placeholder = { Text("e.g., Ali") },
                                singleLine = true,
                                modifier = Modifier.weight(1.4f),
                            )
                            OutlinedTextField(
                                value = draft.age,
                                onValueChange = { draft = draft.copy(age = it) },
                                label = { Text("Age") },
                                placeholder = { Text("22") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                            )
                        }
                        OutlinedTextField(
                            value = draft.nickname,
                            onValueChange = { draft = draft.copy(nickname = it) },
                            label = { Text("Nickname / What They Call You") },
                            placeholder = { Text("Optional — leave blank to use your name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = draft.genderPronouns,
                            onValueChange = { draft = draft.copy(genderPronouns = it) },
                            label = { Text("Gender / Pronouns") },
                            placeholder = { Text("e.g., Male (he/him), Female (she/her)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PRONOUN_PRESETS.forEach { preset ->
                                FilterChip(
                                    selected = draft.genderPronouns.equals(preset, ignoreCase = true),
                                    onClick = {
                                        draft = draft.copy(genderPronouns = preset)
                                    },
                                    label = { Text(preset) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = draft.occupation,
                            onValueChange = { draft = draft.copy(occupation = it) },
                            label = { Text("Work / Study / Daily Role") },
                            placeholder = { Text("e.g., University student, software developer, artist") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Personality & Speaking Style
            item("personality") {
                CardGroup(
                    title = { Text("Personality & Voice") },
                ) {
                    formItem {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            CardGroupIcon(
                                icon = HugeIcons.Brain02,
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                            )
                            Text("How You Act & Sound", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        }
                        OutlinedTextField(
                            value = draft.personality,
                            onValueChange = { draft = draft.copy(personality = it) },
                            label = { Text("Your Personality") },
                            placeholder = { Text("Describe your temperament, reactions, strengths, flaws…") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PERSONALITY_TRAITS.forEach { trait ->
                                val active = draft.personality.split(",").any { it.trim().equals(trait, ignoreCase = true) }
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        draft = draft.copy(personality = appendTrait(draft.personality, trait))
                                    },
                                    label = { Text(trait) },
                                )
                            }
                        }
                        OutlinedTextField(
                            value = draft.speakingStyle,
                            onValueChange = { draft = draft.copy(speakingStyle = it) },
                            label = { Text("Speaking Style & Habits") },
                            placeholder = { Text("How you talk, tone, favorite phrases, languages…") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SPEAKING_PRESETS.forEach { style ->
                                val active = draft.speakingStyle.split(",").any { it.trim().equals(style, ignoreCase = true) }
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        draft = draft.copy(speakingStyle = appendTrait(draft.speakingStyle, style))
                                    },
                                    label = { Text(style) },
                                )
                            }
                        }
                    }
                }
            }

            // Appearance & Presence
            item("appearance") {
                CardGroup(
                    title = { Text("Appearance & Presence") },
                ) {
                    formItem {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            CardGroupIcon(
                                icon = HugeIcons.Sparkles,
                                containerColor = colorScheme.tertiaryContainer,
                                contentColor = colorScheme.onTertiaryContainer,
                            )
                            Text("What Characters Notice", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        }
                        OutlinedTextField(
                            value = draft.appearance,
                            onValueChange = { draft = draft.copy(appearance = it) },
                            label = { Text("Look, Height, Style & Vibe") },
                            placeholder = { Text("e.g., Tall, messy dark hair, glasses, wears oversized hoodies, calm expression") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Background & Likes
            item("background") {
                CardGroup(
                    title = { Text("Life, Background & Preferences") },
                ) {
                    formItem {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            CardGroupIcon(
                                icon = HugeIcons.Book01,
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer,
                            )
                            Text("About Me & Story", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        }
                        OutlinedTextField(
                            value = draft.background,
                            onValueChange = { draft = draft.copy(background = it) },
                            label = { Text("Background / About Me") },
                            placeholder = { Text("Where you live, your family home, routine, past experiences…") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = draft.likesAndDislikes,
                            onValueChange = { draft = draft.copy(likesAndDislikes = it) },
                            label = { Text("Likes, Hobbies & Dislikes") },
                            placeholder = { Text("Favorite food, music, games, hobbies, pet peeves, triggers…") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Relationships & Extra Notes
            item("extra") {
                CardGroup(
                    title = { Text("Relationships & Extra Notes") },
                ) {
                    formItem {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            CardGroupIcon(
                                icon = HugeIcons.InLove,
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                            )
                            Text("Dynamics & Extra Details", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        }
                        OutlinedTextField(
                            value = draft.relationshipsNote,
                            onValueChange = { draft = draft.copy(relationshipsNote = it) },
                            label = { Text("Relationships & How Others Know You") },
                            placeholder = { Text("e.g., Close with Haniya, respectful around Father, playful with Rida") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = draft.extraDetails,
                            onValueChange = { draft = draft.copy(extraDetails = it) },
                            label = { Text("More Details, Habits, Secrets or Rules") },
                            placeholder = { Text("Anything else all characters should keep in mind about you…") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Money & Wallet section
            item("money") {
                var moneyText by remember(draft.moneyBalance) {
                    mutableStateOf(
                        if (draft.moneyBalance % 1.0 == 0.0) draft.moneyBalance.toLong().toString()
                        else draft.moneyBalance.toString()
                    )
                }
                CardGroup(
                    title = { Text("Money & Wallet ($)") },
                ) {
                    switchItem(
                        checked = draft.enableMoneySystem,
                        onCheckedChange = { enabled ->
                            draft = draft.copy(enableMoneySystem = enabled)
                            saveProfile(draft)
                        },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.MoneyBag02,
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                            )
                        },
                        headlineContent = { Text("Enable Money & Greed System") },
                        supportingContent = { Text("Track real USD balances, greed, transfers & reactions across all characters") },
                    )
                    if (draft.enableMoneySystem) {
                        switchItem(
                            checked = draft.infiniteMoney,
                            onCheckedChange = { inf ->
                                draft = draft.copy(infiniteMoney = inf)
                                saveProfile(draft)
                            },
                            headlineContent = { Text("Infinite Money ($∞)") },
                            supportingContent = { Text("Your cash never runs out when you spend or give money") },
                        )
                        switchItem(
                            checked = draft.revealMyMoneyToCharacters,
                            onCheckedChange = { reveal ->
                                draft = draft.copy(revealMyMoneyToCharacters = reveal)
                                saveProfile(draft)
                            },
                            headlineContent = { Text("Let Characters Know My Balance") },
                            supportingContent = { Text("OFF (default): No character knows how much money you have or that it's infinite unless you give/show it") },
                        )
                        formItem {
                            OutlinedTextField(
                                value = if (draft.infiniteMoney) "∞ (Infinite)" else moneyText,
                                onValueChange = { raw ->
                                    moneyText = raw
                                    parseUsdInput(raw)?.let { parsed ->
                                        draft = draft.copy(moneyBalance = parsed)
                                    }
                                },
                                enabled = !draft.infiniteMoney,
                                label = { Text("My Starting Money (USD $)") },
                                prefix = { if (!draft.infiniteMoney) Text("$") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (!draft.infiniteMoney) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    listOf(100.0, 500.0, 1000.0, 5000.0, 50000.0).forEach { preset ->
                                        FilterChip(
                                            selected = draft.moneyBalance == preset,
                                            onClick = {
                                                moneyText = preset.toLong().toString()
                                                draft = draft.copy(moneyBalance = preset)
                                                saveProfile(draft)
                                            },
                                            label = { Text(formatUsd(preset)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Save / Clear bar
            item("actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        enabled = draft.hasAnyData,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(HugeIcons.Delete01, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear")
                    }
                    Button(
                        onClick = { saveProfile(draft, showToast = true) },
                        modifier = Modifier.weight(1.6f),
                    ) {
                        Text(stringResource(R.string.setting_user_profile_save))
                    }
                }
            }
        }
    }

    RikkaConfirmDialog(
        show = showClearConfirm,
        title = "Clear My Profile Data?",
        text = { Text("This clears all saved personal details from Settings. Your chats and memories won't be deleted.") },
        confirmText = stringResource(R.string.delete),
        dismissText = stringResource(R.string.cancel),
        onConfirm = {
            showClearConfirm = false
            val empty = UserProfile()
            draft = empty
            saveProfile(empty)
            toaster.show("Profile cleared", type = ToastType.Info)
        },
        onDismiss = { showClearConfirm = false },
    )
}

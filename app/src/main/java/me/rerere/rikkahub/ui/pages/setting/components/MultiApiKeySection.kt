package me.rerere.rikkahub.ui.pages.setting.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.util.ApiKeyHealthRecord
import me.rerere.ai.util.ApiKeyHealthTracker
import me.rerere.ai.util.ApiKeyStatus
import me.rerere.ai.util.ApiKeyUtils
import me.rerere.ai.util.mergeCustomHeaders
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowUp02
import me.rerere.hugeicons.stroke.Copy01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Play
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.View
import me.rerere.hugeicons.stroke.ViewOff
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.HEADER_SKIP_KEY_FAILOVER
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.theme.JetbrainsMono
import me.rerere.rikkahub.utils.writeClipboardText
import me.rerere.ui.toast.ToastType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.compose.koinInject

private val KeyGreen = Color(0xFF16A34A)
private val KeyRed = Color(0xFFDC2626)
private val KeyNeutral = Color(0xFF9CA3AF)

private data class KeyTestOutcome(
    val success: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val message: String,
)

/**
 * Tests strictly ONE specific [apiKey] against the provider's lightweight models endpoint.
 * Sends [HEADER_SKIP_KEY_FAILOVER] so the interceptor never masks a broken key with a backup key.
 */
private suspend fun testSingleApiKey(
    client: OkHttpClient,
    provider: ProviderSetting.ApiKey,
    apiKey: String,
): KeyTestOutcome = withContext(Dispatchers.IO) {
    val providerId = provider.id.toString()
    val startedAt = System.currentTimeMillis()
    try {
        val base = provider.baseUrl.trim().trimEnd('/')
        if (base.isEmpty() || base.toHttpUrlOrNull() == null) {
            return@withContext KeyTestOutcome(false, 0, 0L, "Invalid base URL")
        }
        val requestBuilder = Request.Builder()
            .headers(provider.mergeCustomHeaders())
            .header(HEADER_SKIP_KEY_FAILOVER, "1")
            .get()

        when (provider) {
            is ProviderSetting.OpenAI -> {
                requestBuilder
                    .url("$base/models")
                    .header("Authorization", "Bearer $apiKey")
            }
            is ProviderSetting.Claude -> {
                requestBuilder
                    .url("$base/models")
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
            }
            is ProviderSetting.Google -> {
                if (provider.vertexAI) {
                    val url = "https://aiplatform.googleapis.com/v1/models?pageSize=5".toHttpUrlOrNull()
                        ?.newBuilder()
                        ?.addQueryParameter("key", apiKey)
                        ?.build()
                        ?: return@withContext KeyTestOutcome(false, 0, 0L, "Invalid Google Vertex URL")
                    requestBuilder.url(url)
                } else {
                    requestBuilder
                        .url("$base/models?pageSize=5")
                        .header("x-goog-api-key", apiKey)
                }
            }
        }

        val response = client.newCall(requestBuilder.build()).execute()
        response.use { resp ->
            val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            if (resp.isSuccessful) {
                ApiKeyHealthTracker.recordSuccess(providerId, apiKey, resp.code)
                KeyTestOutcome(true, resp.code, latency, "Working · ${resp.code} OK (${latency}ms)")
            } else {
                val snippet = runCatching { resp.body?.string()?.take(512) }.getOrNull()
                ApiKeyHealthTracker.recordFailure(providerId, apiKey, resp.code, snippet)
                val summary = ApiKeyUtils.humanErrorSummary(resp.code, snippet)
                KeyTestOutcome(false, resp.code, latency, summary)
            }
        }
    } catch (e: Exception) {
        val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        val msg = e.message?.take(80) ?: e.javaClass.simpleName
        KeyTestOutcome(false, 0, latency, "Network error: $msg")
    }
}

private fun formatRelativeAgo(timestampMs: Long, nowMs: Long): String {
    if (timestampMs <= 0L) return ""
    val diffSec = ((nowMs - timestampMs).coerceAtLeast(0L)) / 1000L
    return when {
        diffSec < 10 -> "just now"
        diffSec < 60 -> "${diffSec}s ago"
        diffSec < 3600 -> "${diffSec / 60}m ago"
        diffSec < 86_400 -> "${diffSec / 3600}h ago"
        else -> "${diffSec / 86_400}d ago"
    }
}

/**
 * Full multi-API-key manager rendered inside Provider Configuration:
 * - Add single OR multiple keys at once (comma / newline separated)
 * - Always-visible **Green** (working), **Red** (exhausted / rate-limited / invalid), and **Gray** (untested) status dots
 * - Shows exact HTTP error code, reason, cooldown countdown, and success/fail counters
 * - Per-key **Test**, **Show/Hide**, **Move Up**, **Edit**, **Delete**
 * - Pool-level **Test All Keys** & **Reset Status** buttons
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiApiKeySection(
    provider: ProviderSetting.ApiKey,
    onUpdateApiKeyRaw: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val okHttpClient: OkHttpClient = koinInject()

    val providerId = provider.id.toString()
    val healthMap by ApiKeyHealthTracker.recordsFlow.collectAsStateWithLifecycle()
    val keys = remember(provider.apiKey) { ApiKeyUtils.parseApiKeys(provider.apiKey) }
    val activeFingerprint = remember(healthMap, providerId) {
        ApiKeyHealthTracker.lastActiveFingerprint(providerId)
    }

    var testingKeys by remember(providerId) { mutableStateOf(emptySet<String>()) }
    var testingAll by remember(providerId) { mutableStateOf(false) }
    var revealedKeys by remember(providerId) { mutableStateOf(emptySet<String>()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    // Live ticker so cooldown countdowns ("Retry in 42s") update cleanly when any key is cooling down
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val anyCoolingDown = remember(healthMap, keys, nowMs) {
        keys.any { k ->
            healthMap["$providerId::${ApiKeyUtils.keyFingerprint(k)}"]?.isCoolingDown(nowMs) == true
        }
    }
    LaunchedEffect(anyCoolingDown) {
        if (anyCoolingDown) {
            while (true) {
                delay(1000L)
                nowMs = System.currentTimeMillis()
            }
        }
    }

    val summary = remember(healthMap, provider.apiKey, nowMs) {
        ApiKeyHealthTracker.summarize(providerId, provider.apiKey, nowMs)
    }

    CardGroup(
        title = { Text(stringResource(R.string.setting_provider_page_api_key)) },
    ) {
        formItem {
            // Live status summary row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SummaryDotChip(dotColor = cs.primary, text = "${summary.total} ${if (summary.total == 1) "key" else "keys"}")
                SummaryDotChip(dotColor = KeyGreen, text = "${summary.healthy} working")
                SummaryDotChip(dotColor = KeyRed, text = "${summary.exhausted} error")
                if (summary.untested > 0) {
                    SummaryDotChip(dotColor = KeyNeutral, text = "${summary.untested} untested")
                }
            }

            if (keys.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "No API keys added yet",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(
                            text = "Add one key or multiple backup keys. If one key hits rate limit (429), quota, or auth error (401/402/403), the app marks it red and automatically switches to the next working key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    keys.forEachIndexed { index, key ->
                        val fp = ApiKeyUtils.keyFingerprint(key)
                        val record = healthMap["$providerId::$fp"]
                        val isActiveKey = activeFingerprint != null && activeFingerprint == fp
                        val isTesting = key in testingKeys
                        val isRevealed = key in revealedKeys
                        ApiKeyRowCard(
                            index = index,
                            apiKey = key,
                            record = record,
                            isActiveKey = isActiveKey,
                            isTesting = isTesting,
                            isRevealed = isRevealed,
                            nowMs = nowMs,
                            canMoveUp = index > 0,
                            onToggleReveal = {
                                revealedKeys = if (isRevealed) revealedKeys - key else revealedKeys + key
                            },
                            onCopy = {
                                context.writeClipboardText(key)
                                toaster.show("Copied Key #${index + 1}", type = ToastType.Success)
                            },
                            onTest = {
                                if (key in testingKeys) return@ApiKeyRowCard
                                testingKeys = testingKeys + key
                                scope.launch {
                                    val outcome = testSingleApiKey(okHttpClient, provider, key)
                                    nowMs = System.currentTimeMillis()
                                    testingKeys = testingKeys - key
                                    toaster.show(
                                        message = "Key #${index + 1}: ${outcome.message}",
                                        type = if (outcome.success) ToastType.Success else ToastType.Error,
                                    )
                                }
                            },
                            onMoveUp = {
                                val next = keys.toMutableList()
                                val item = next.removeAt(index)
                                next.add(index - 1, item)
                                onUpdateApiKeyRaw(ApiKeyUtils.joinApiKeys(next))
                            },
                            onEdit = { editingIndex = index },
                            onDelete = {
                                val next = keys.filterIndexed { i, _ -> i != index }
                                ApiKeyHealthTracker.resetKey(providerId, key)
                                onUpdateApiKeyRaw(ApiKeyUtils.joinApiKeys(next))
                            },
                        )
                    }
                }
            }

            // Action buttons row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                FilledTonalButton(
                    onClick = { showAddDialog = true },
                ) {
                    Icon(HugeIcons.Add01, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Key(s)")
                }
                if (keys.isNotEmpty()) {
                    OutlinedButton(
                        enabled = !testingAll,
                        onClick = {
                            testingAll = true
                            testingKeys = keys.toSet()
                            scope.launch {
                                var okCount = 0
                                var failCount = 0
                                for (k in keys) {
                                    val res = testSingleApiKey(okHttpClient, provider, k)
                                    if (res.success) okCount++ else failCount++
                                    testingKeys = testingKeys - k
                                    nowMs = System.currentTimeMillis()
                                }
                                testingAll = false
                                toaster.show(
                                    message = "Tested ${keys.size} key(s): $okCount working, $failCount error",
                                    type = if (failCount == 0) ToastType.Success else ToastType.Warning,
                                )
                            }
                        },
                    ) {
                        if (testingAll) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                        } else {
                            Icon(HugeIcons.Play, null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (testingAll) "Testing…" else "Test All")
                    }
                }
                if (summary.exhausted > 0) {
                    OutlinedButton(
                        onClick = {
                            ApiKeyHealthTracker.resetProvider(providerId)
                            nowMs = System.currentTimeMillis()
                            toaster.show("API key status reset", type = ToastType.Info)
                        },
                    ) {
                        Icon(HugeIcons.Refresh03, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset Errors")
                    }
                }
            }

            Text(
                text = "Auto-failover ON: Green dot = working, Red dot = exhausted/rate-limited/invalid. When one key fails or runs out of quota, the next working key is used automatically.",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
            )
        }
    }

    if (showAddDialog) {
        var inputText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add API Key(s)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste one API key, or paste multiple keys (one per line or separated by commas).",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = { Text("API Key(s)") },
                        placeholder = { Text("sk-key1...\nsk-key2...") },
                        minLines = 3,
                        maxLines = 8,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetbrainsMono),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val detected = remember(inputText) { ApiKeyUtils.parseApiKeys(inputText).size }
                    if (detected > 0) {
                        Text(
                            text = "Detected $detected ${if (detected == 1) "key" else "keys"} ready to add",
                            style = MaterialTheme.typography.labelSmall,
                            color = KeyGreen,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = ApiKeyUtils.parseApiKeys(inputText).isNotEmpty(),
                    onClick = {
                        val added = ApiKeyUtils.parseApiKeys(inputText)
                        val merged = (keys + added).distinct()
                        onUpdateApiKeyRaw(ApiKeyUtils.joinApiKeys(merged))
                        showAddDialog = false
                        toaster.show("Added ${added.size} key(s) — total ${merged.size}", type = ToastType.Success)
                    },
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    editingIndex?.let { idx ->
        val oldKey = keys.getOrNull(idx) ?: run {
            editingIndex = null
            return@let
        }
        var updatedText by remember(idx, oldKey) { mutableStateOf(oldKey) }
        AlertDialog(
            onDismissRequest = { editingIndex = null },
            title = { Text("Edit API Key #${idx + 1}") },
            text = {
                OutlinedTextField(
                    value = updatedText,
                    onValueChange = { updatedText = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetbrainsMono),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = updatedText.trim().isNotBlank(),
                    onClick = {
                        val clean = updatedText.trim()
                        val next = keys.toMutableList().apply { set(idx, clean) }.distinct()
                        if (clean != oldKey) {
                            ApiKeyHealthTracker.resetKey(providerId, oldKey)
                        }
                        onUpdateApiKeyRaw(ApiKeyUtils.joinApiKeys(next))
                        editingIndex = null
                    },
                ) {
                    Text(stringResource(R.string.chat_page_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingIndex = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun ApiKeyRowCard(
    index: Int,
    apiKey: String,
    record: ApiKeyHealthRecord?,
    isActiveKey: Boolean,
    isTesting: Boolean,
    isRevealed: Boolean,
    nowMs: Long,
    canMoveUp: Boolean,
    onToggleReveal: () -> Unit,
    onCopy: () -> Unit,
    onTest: () -> Unit,
    onMoveUp: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val status = record?.status ?: ApiKeyStatus.UNKNOWN
    val dotColor = when (status) {
        ApiKeyStatus.HEALTHY -> KeyGreen
        ApiKeyStatus.EXHAUSTED -> KeyRed
        ApiKeyStatus.UNKNOWN -> KeyNeutral
    }
    val borderColor = when (status) {
        ApiKeyStatus.HEALTHY -> KeyGreen.copy(alpha = 0.42f)
        ApiKeyStatus.EXHAUSTED -> KeyRed.copy(alpha = 0.48f)
        ApiKeyStatus.UNKNOWN -> cs.outlineVariant.copy(alpha = 0.5f)
    }
    val containerColor = when (status) {
        ApiKeyStatus.HEALTHY -> KeyGreen.copy(alpha = 0.06f)
        ApiKeyStatus.EXHAUSTED -> KeyRed.copy(alpha = 0.07f)
        ApiKeyStatus.UNKNOWN -> cs.surfaceContainerLow
    }

    val statusLine = remember(record, nowMs) {
        when (record?.status) {
            ApiKeyStatus.HEALTHY -> buildString {
                append("Active")
                record.lastStatusCode?.let { append(" · $it OK") }
                if (record.lastSuccessAt > 0) append(" · ${formatRelativeAgo(record.lastSuccessAt, nowMs)}")
                if (record.successCount > 0) append(" · ${record.successCount} ok")
            }
            ApiKeyStatus.EXHAUSTED -> buildString {
                append(record.lastError ?: "Exhausted / Error")
                if (record.isCoolingDown(nowMs)) {
                    val secs = record.remainingCooldownSeconds(nowMs)
                    if (secs < 3600) append(" · Retry in ${secs}s")
                }
                if (record.failureCount > 0) append(" · ${record.failureCount} fail")
            }
            else -> "Untested · Tap Test to verify"
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Crisp always-visible Green / Red status dot (or spinner while testing)
                if (isTesting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(12.dp),
                        color = cs.primary,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = dotColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = "#${index + 1}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (status == ApiKeyStatus.UNKNOWN) cs.onSurfaceVariant else dotColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
                if (isActiveKey) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = KeyGreen.copy(alpha = 0.18f),
                    ) {
                        Text(
                            text = "ACTIVE",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = KeyGreen,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = if (isRevealed) apiKey else ApiKeyUtils.maskApiKey(apiKey),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetbrainsMono),
                    maxLines = if (isRevealed) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onEdit),
                )
                IconButton(onClick = onToggleReveal, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = if (isRevealed) HugeIcons.ViewOff else HugeIcons.View,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            // Status detail line + actions
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = statusLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (status) {
                        ApiKeyStatus.HEALTHY -> KeyGreen
                        ApiKeyStatus.EXHAUSTED -> KeyRed
                        ApiKeyStatus.UNKNOWN -> cs.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    TextButton(
                        enabled = !isTesting,
                        onClick = onTest,
                        modifier = Modifier.padding(0.dp),
                    ) {
                        Text("Test", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = onCopy, modifier = Modifier.size(28.dp)) {
                        Icon(
                            HugeIcons.Copy01,
                            contentDescription = stringResource(R.string.copy),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (canMoveUp) {
                        IconButton(onClick = onMoveUp, modifier = Modifier.size(28.dp)) {
                            Icon(HugeIcons.ArrowUp02, contentDescription = "Move up", modifier = Modifier.size(15.dp))
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                        Icon(
                            HugeIcons.Delete01,
                            contentDescription = stringResource(R.string.delete),
                            tint = cs.error,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryDotChip(dotColor: Color, text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = dotColor.copy(alpha = 0.12f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Compact live Green / Red / Gray dot summary shown on each provider card inside the Providers list. */
@Composable
fun ProviderApiKeyStatusDots(
    provider: ProviderSetting.ApiKey,
    modifier: Modifier = Modifier,
) {
    val healthMap by ApiKeyHealthTracker.recordsFlow.collectAsStateWithLifecycle()
    val summary = remember(healthMap, provider.id, provider.apiKey) {
        ApiKeyHealthTracker.summarize(provider.id.toString(), provider.apiKey)
    }
    if (summary.total == 0) return

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (summary.healthy > 0) {
            MiniDotBadge(color = KeyGreen, count = summary.healthy)
        }
        if (summary.exhausted > 0) {
            MiniDotBadge(color = KeyRed, count = summary.exhausted)
        }
        if (summary.untested > 0 && (summary.healthy == 0 || summary.exhausted == 0 || summary.total > 1)) {
            MiniDotBadge(color = KeyNeutral, count = summary.untested)
        }
    }
}

@Composable
private fun MiniDotBadge(color: Color, count: Int) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.13f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = color,
            )
        }
    }
}

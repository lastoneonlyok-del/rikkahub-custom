package me.rerere.ai.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/** Health status shown as a Green / Red / Neutral dot for each API key. */
@Serializable
enum class ApiKeyStatus {
    UNKNOWN,
    HEALTHY,
    EXHAUSTED,
}

/** Persistent per-key health record stored by SHA-256 fingerprint (never stores raw API keys). */
@Serializable
data class ApiKeyHealthRecord(
    val status: ApiKeyStatus = ApiKeyStatus.UNKNOWN,
    val lastStatusCode: Int? = null,
    val lastError: String? = null,
    val lastCheckedAt: Long = 0L,
    val lastSuccessAt: Long = 0L,
    val cooldownUntil: Long = 0L,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val consecutiveFailures: Int = 0,
) {
    fun isCoolingDown(nowMs: Long = System.currentTimeMillis()): Boolean =
        status == ApiKeyStatus.EXHAUSTED && cooldownUntil > nowMs

    fun remainingCooldownSeconds(nowMs: Long = System.currentTimeMillis()): Long =
        ((cooldownUntil - nowMs).coerceAtLeast(0L) + 999L) / 1000L
}

/** Aggregate health summary for a provider's API key pool. */
data class ApiKeyHealthSummary(
    val total: Int,
    val healthy: Int,
    val exhausted: Int,
    val untested: Int,
)

/** Utilities for parsing, formatting, masking, fingerprinting, and classifying API keys/errors. */
object ApiKeyUtils {
    private val SPLIT_REGEX = "[\\s,;]+".toRegex()
    private val KEY_ERROR_KEYWORDS = listOf(
        "insufficient_quota",
        "quota",
        "rate_limit",
        "rate limit",
        "ratelimit",
        "resource_exhausted",
        "exhausted",
        "over_quota",
        "exceeded",
        "billing",
        "insufficient_balance",
        "insufficient balance",
        "insufficient_credit",
        "credit balance",
        "out of credits",
        "invalid_api_key",
        "invalid api key",
        "api_key_invalid",
        "api key not valid",
        "incorrect api key",
        "unauthorized",
        "authentication_error",
        "permission_denied",
        "account_deactivated",
        "key_expired",
        "expired",
        "suspended",
    )

    fun parseApiKeys(raw: String): List<String> =
        raw.split(SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    fun joinApiKeys(keys: List<String>): String =
        keys.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")

    fun maskApiKey(key: String): String {
        val clean = key.trim()
        return when {
            clean.isEmpty() -> ""
            clean.length <= 8 -> "${clean.take(2)}••••${clean.takeLast(2)}"
            clean.length <= 14 -> "${clean.take(4)}••••${clean.takeLast(3)}"
            else -> "${clean.take(6)}••••••${clean.takeLast(4)}"
        }
    }

    /** Stable non-reversible fingerprint used as the map key in health storage. */
    fun keyFingerprint(key: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(key.trim().toByteArray(Charsets.UTF_8))
        return buildString(16) {
            for (i in 0 until 8) {
                append(String.format("%02x", bytes[i]))
            }
        }
    }

    /** True when the HTTP status or body indicates quota exhaustion, rate limit, billing, or invalid/revoked key. */
    fun isKeyError(httpCode: Int, errorBody: String? = null): Boolean {
        if (httpCode in setOf(401, 402, 403, 429)) return true
        if (errorBody.isNullOrBlank()) return false
        val lower = errorBody.lowercase()
        return KEY_ERROR_KEYWORDS.any { it in lower }
    }

    /** Returns a compact, clear error label for the key row status text. */
    fun humanErrorSummary(httpCode: Int, errorBody: String? = null): String {
        val lower = errorBody?.lowercase().orEmpty()
        val reason = when {
            httpCode == 401 || "invalid_api_key" in lower || "api_key_invalid" in lower || "api key not valid" in lower ->
                "Invalid / unauthorized API key"
            httpCode == 402 || "insufficient_balance" in lower || "insufficient_credit" in lower || "credit balance" in lower || "billing" in lower ->
                "Quota / credits exhausted"
            httpCode == 429 && ("quota" in lower || "exceeded" in lower || "exhausted" in lower) ->
                "Quota exceeded"
            httpCode == 429 || "rate_limit" in lower || "rate limit" in lower ->
                "Rate limited"
            httpCode == 403 ->
                "Access denied / key restricted"
            "resource_exhausted" in lower || "quota" in lower ->
                "Quota exhausted"
            "expired" in lower ->
                "API key expired"
            "suspended" in lower || "deactivated" in lower ->
                "Account suspended"
            else -> errorBody?.lineSequence()?.firstOrNull()?.trim()?.take(70)?.takeIf { it.isNotBlank() } ?: "Key error"
        }
        return if (httpCode > 0) "$httpCode · $reason" else reason
    }

    /** Computes cooldown duration: 60s for 429 rate-limits, 10m for 402 balance/quota, sticky (24h) for 401/403. */
    fun cooldownDurationMs(httpCode: Int, errorBody: String? = null): Long {
        val lower = errorBody?.lowercase().orEmpty()
        return when {
            httpCode == 401 || httpCode == 403 -> 24L * 60L * 60L * 1000L
            httpCode == 402 || "insufficient_balance" in lower || "credit" in lower -> 10L * 60L * 1000L
            httpCode == 429 || "rate" in lower -> 60L * 1000L
            else -> 2L * 60L * 1000L
        }
    }
}

private const val HEALTH_CACHE_FILE = "api_key_health.json"

/**
 * Thread-safe, persistent tracker for multi-API-key health across all providers.
 * Drives live Green / Red dots in Settings AND automatic failover to healthy keys.
 */
object ApiKeyHealthTracker {
    private val lock = Any()
    private val jsonFormat = Json { ignoreUnknownKeys = true }
    @Volatile
    private var cacheFile: File? = null

    private val _recordsFlow = MutableStateFlow<Map<String, ApiKeyHealthRecord>>(emptyMap())
    val recordsFlow: StateFlow<Map<String, ApiKeyHealthRecord>> = _recordsFlow.asStateFlow()

    fun init(context: Context) {
        initWithFile(File(context.cacheDir, HEALTH_CACHE_FILE))
    }

    internal fun initWithFile(file: File) {
        synchronized(lock) {
            if (cacheFile?.absolutePath == file.absolutePath && _recordsFlow.value.isNotEmpty()) return
            cacheFile = file
            if (file.exists()) {
                runCatching {
                    val loaded: Map<String, ApiKeyHealthRecord> = jsonFormat.decodeFromString(file.readText())
                    _recordsFlow.value = loaded
                }
            }
        }
    }

    private fun entryKey(providerId: String, apiKey: String): String =
        "$providerId::${ApiKeyUtils.keyFingerprint(apiKey)}"

    fun getRecord(providerId: String, apiKey: String): ApiKeyHealthRecord? =
        _recordsFlow.value[entryKey(providerId, apiKey)]

    /** Returns the fingerprint of the key that most recently succeeded for [providerId], if any. */
    fun lastActiveFingerprint(providerId: String): String? {
        val prefix = "$providerId::"
        return _recordsFlow.value.entries
            .filter { (k, v) -> k.startsWith(prefix) && v.status == ApiKeyStatus.HEALTHY && v.lastSuccessAt > 0L }
            .maxByOrNull { it.value.lastSuccessAt }
            ?.key
            ?.removePrefix(prefix)
    }

    fun recordSuccess(
        providerId: String,
        apiKey: String,
        statusCode: Int = 200,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (apiKey.isBlank()) return
        updateEntry(entryKey(providerId, apiKey)) { existing ->
            val base = existing ?: ApiKeyHealthRecord()
            base.copy(
                status = ApiKeyStatus.HEALTHY,
                lastStatusCode = statusCode,
                lastError = null,
                lastCheckedAt = nowMs,
                lastSuccessAt = nowMs,
                cooldownUntil = 0L,
                successCount = base.successCount + 1,
                consecutiveFailures = 0,
            )
        }
    }

    fun recordFailure(
        providerId: String,
        apiKey: String,
        statusCode: Int,
        errorDetail: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (apiKey.isBlank()) return
        val summary = ApiKeyUtils.humanErrorSummary(statusCode, errorDetail)
        val cooldownMs = ApiKeyUtils.cooldownDurationMs(statusCode, errorDetail)
        updateEntry(entryKey(providerId, apiKey)) { existing ->
            val base = existing ?: ApiKeyHealthRecord()
            base.copy(
                status = ApiKeyStatus.EXHAUSTED,
                lastStatusCode = statusCode.takeIf { it > 0 },
                lastError = summary,
                lastCheckedAt = nowMs,
                cooldownUntil = nowMs + cooldownMs,
                failureCount = base.failureCount + 1,
                consecutiveFailures = base.consecutiveFailures + 1,
            )
        }
    }

    fun resetKey(providerId: String, apiKey: String) {
        val k = entryKey(providerId, apiKey)
        synchronized(lock) {
            if (k !in _recordsFlow.value) return
            _recordsFlow.update { it - k }
            persistLocked()
        }
    }

    fun resetProvider(providerId: String) {
        val prefix = "$providerId::"
        synchronized(lock) {
            val filtered = _recordsFlow.value.filterKeys { !it.startsWith(prefix) }
            if (filtered.size == _recordsFlow.value.size) return
            _recordsFlow.value = filtered
            persistLocked()
        }
    }

    fun summarize(providerId: String, rawApiKeys: String, nowMs: Long = System.currentTimeMillis()): ApiKeyHealthSummary {
        val keys = ApiKeyUtils.parseApiKeys(rawApiKeys)
        var healthy = 0
        var exhausted = 0
        var untested = 0
        val snapshot = _recordsFlow.value
        for (key in keys) {
            val rec = snapshot[entryKey(providerId, key)]
            when {
                rec == null || rec.status == ApiKeyStatus.UNKNOWN -> untested++
                rec.status == ApiKeyStatus.HEALTHY -> healthy++
                rec.status == ApiKeyStatus.EXHAUSTED -> {
                    // Expired 429 cooldowns still display RED until a fresh call succeeds, or can be retried automatically
                    exhausted++
                }
            }
        }
        return ApiKeyHealthSummary(
            total = keys.size,
            healthy = healthy,
            exhausted = exhausted,
            untested = untested,
        )
    }

    /**
     * Picks the best untried API key for [providerId]:
     * 1. Prefers `HEALTHY` or `UNKNOWN` keys (skips currently `EXHAUSTED`/cooling-down keys).
     * 2. If all remaining keys are in cooldown, picks a key whose cooldown already expired.
     * 3. Only returns `null` when every key in the pool is already in [excludeKeys].
     */
    fun pickNextKey(
        rawApiKeys: String,
        providerId: String,
        excludeKeys: Set<String> = emptySet(),
        preferRoundRobinKey: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): String? {
        val allKeys = ApiKeyUtils.parseApiKeys(rawApiKeys)
        if (allKeys.isEmpty()) return null
        val candidates = allKeys.filter { it !in excludeKeys }
        if (candidates.isEmpty()) return null

        val snapshot = _recordsFlow.value
        fun statusOf(k: String) = snapshot[entryKey(providerId, k)]

        val healthy = candidates.filter { statusOf(it)?.status == ApiKeyStatus.HEALTHY }
        val unknown = candidates.filter { val s = statusOf(it); s == null || s.status == ApiKeyStatus.UNKNOWN }
        val cooldownExpired = candidates.filter {
            val s = statusOf(it)
            s?.status == ApiKeyStatus.EXHAUSTED && s.cooldownUntil <= nowMs
        }

        // If caller's LRU pick is already healthy/unknown (or expired), keep using it!
        if (preferRoundRobinKey != null && preferRoundRobinKey in candidates) {
            val st = statusOf(preferRoundRobinKey)
            if (st == null || st.status == ApiKeyStatus.HEALTHY || st.status == ApiKeyStatus.UNKNOWN) {
                return preferRoundRobinKey
            }
        }

        return healthy.firstOrNull()
            ?: unknown.firstOrNull()
            ?: cooldownExpired.minByOrNull { statusOf(it)?.lastCheckedAt ?: 0L }
            ?: candidates.minByOrNull { statusOf(it)?.lastCheckedAt ?: 0L }
    }

    /** Clears all in-memory records (used by unit tests). */
    internal fun clearAllForTest() {
        synchronized(lock) {
            cacheFile = null
            _recordsFlow.value = emptyMap()
        }
    }

    private fun updateEntry(key: String, transform: (ApiKeyHealthRecord?) -> ApiKeyHealthRecord) {
        synchronized(lock) {
            _recordsFlow.update { map ->
                val updated = transform(map[key])
                map + (key to updated)
            }
            persistLocked()
        }
    }

    private fun persistLocked() {
        val file = cacheFile ?: return
        runCatching {
            file.writeText(jsonFormat.encodeToString(_recordsFlow.value))
        }
    }
}

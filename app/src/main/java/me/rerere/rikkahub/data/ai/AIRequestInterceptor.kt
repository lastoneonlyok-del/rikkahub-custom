package me.rerere.rikkahub.data.ai

import android.util.Log
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.util.ApiKeyHealthTracker
import me.rerere.ai.util.ApiKeyUtils
import me.rerere.rikkahub.data.datastore.SettingsStore
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

private const val TAG = "AIRequestInterceptor"

/** Internal header used by per-key health tester to avoid swapping to a backup key during a single-key test. */
internal const val HEADER_SKIP_KEY_FAILOVER = "X-Rikka-Skip-Key-Failover"

/** How the outgoing HTTP request carries its API key. */
private sealed interface ExtractedKey {
    val value: String

    data class BearerAuth(override val value: String) : ExtractedKey
    data class Header(val headerName: String, override val value: String) : ExtractedKey
    data class QueryParam(val paramName: String, override val value: String) : ExtractedKey
}

/**
 * Transparent multi-API-key health tracker & **automatic failover interceptor**:
 * 1. Updates [ApiKeyHealthTracker] live on every 2xx (GREEN) or auth/quota/rate-limit failure (RED).
 * 2. Pre-skips RED/exhausted keys whenever a healthy/untested key is available.
 * 3. When a key hits 401/402/403/429 or quota exhaustion, marks it RED immediately and
 *    transparently retries the EXACT same request with the next untried key until one succeeds
 *    or every key in the pool has been tried!
 */
class AIRequestInterceptor(
    private val settingsStore: SettingsStore? = null,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val rawRequest = chain.request()
        val skipFailover = rawRequest.header(HEADER_SKIP_KEY_FAILOVER) != null
        val cleanedRequest = if (skipFailover) {
            rawRequest.newBuilder().removeHeader(HEADER_SKIP_KEY_FAILOVER).build()
        } else {
            rawRequest
        }

        val store = settingsStore ?: return chain.proceed(cleanedRequest)
        val extracted = extractApiKey(cleanedRequest) ?: return chain.proceed(cleanedRequest)
        val provider = findMatchingProvider(store, cleanedRequest, extracted.value)
            ?: return chain.proceed(cleanedRequest)

        val providerId = provider.id.toString()
        val allKeys = ApiKeyUtils.parseApiKeys(provider.apiKey)
        if (allKeys.isEmpty()) return chain.proceed(cleanedRequest)

        if (skipFailover) {
            val response = chain.proceed(cleanedRequest)
            recordOutcome(providerId, extracted.value, response)
            return response
        }

        // Pre-swap away from a RED key if a healthy/untested key is already available
        var activeKey = ApiKeyHealthTracker.pickNextKey(
            rawApiKeys = provider.apiKey,
            providerId = providerId,
            preferRoundRobinKey = extracted.value,
        ) ?: extracted.value

        val triedKeys = linkedSetOf<String>()
        var lastResponse: Response? = null

        while (activeKey !in triedKeys) {
            triedKeys.add(activeKey)
            val attemptRequest = if (activeKey == extracted.value) {
                cleanedRequest
            } else {
                replaceApiKey(cleanedRequest, extracted, activeKey)
            }

            val response = chain.proceed(attemptRequest)
            if (response.isSuccessful) {
                ApiKeyHealthTracker.recordSuccess(providerId, activeKey, response.code)
                return response
            }

            val errorSnippet = runCatching { response.peekBody(4096).string() }.getOrNull()
            val isKeyFailure = ApiKeyUtils.isKeyError(response.code, errorSnippet)
            if (!isKeyFailure) {
                return response
            }

            // Mark this key RED immediately so UI dots update live
            ApiKeyHealthTracker.recordFailure(providerId, activeKey, response.code, errorSnippet)
            Log.w(
                TAG,
                "API key ${ApiKeyUtils.maskApiKey(activeKey)} failed (${response.code}) for ${provider.name}; checking failover key…",
            )

            // Cannot replay a one-shot request body safely
            if (attemptRequest.body?.isOneShot() == true || allKeys.size <= 1) {
                return response
            }

            // Pick next untried key from the pool
            val nextKey = ApiKeyHealthTracker.pickNextKey(
                rawApiKeys = provider.apiKey,
                providerId = providerId,
                excludeKeys = triedKeys,
            )
            if (nextKey == null) {
                return response
            }

            lastResponse?.close()
            response.close()
            lastResponse = null
            activeKey = nextKey
        }

        return lastResponse ?: chain.proceed(cleanedRequest)
    }

    private fun recordOutcome(providerId: String, key: String, response: Response) {
        if (response.isSuccessful) {
            ApiKeyHealthTracker.recordSuccess(providerId, key, response.code)
        } else {
            val snippet = runCatching { response.peekBody(4096).string() }.getOrNull()
            if (ApiKeyUtils.isKeyError(response.code, snippet)) {
                ApiKeyHealthTracker.recordFailure(providerId, key, response.code, snippet)
            }
        }
    }

    private fun extractApiKey(request: Request): ExtractedKey? {
        val auth = request.header("Authorization")
        if (!auth.isNullOrBlank() && auth.startsWith("Bearer ", ignoreCase = true)) {
            val token = auth.substring(7).trim()
            if (token.isNotEmpty()) return ExtractedKey.BearerAuth(token)
        }
        request.header("x-api-key")?.trim()?.takeIf { it.isNotEmpty() }?.let {
            return ExtractedKey.Header("x-api-key", it)
        }
        request.header("x-goog-api-key")?.trim()?.takeIf { it.isNotEmpty() }?.let {
            return ExtractedKey.Header("x-goog-api-key", it)
        }
        request.url.queryParameter("key")?.trim()?.takeIf { it.isNotEmpty() }?.let {
            return ExtractedKey.QueryParam("key", it)
        }
        return null
    }

    private fun replaceApiKey(request: Request, target: ExtractedKey, newKey: String): Request {
        val builder = request.newBuilder()
        when (target) {
            is ExtractedKey.BearerAuth -> builder.header("Authorization", "Bearer $newKey")
            is ExtractedKey.Header -> builder.header(target.headerName, newKey)
            is ExtractedKey.QueryParam -> {
                val updatedUrl = request.url.newBuilder()
                    .setQueryParameter(target.paramName, newKey)
                    .build()
                builder.url(updatedUrl)
            }
        }
        return builder.build()
    }

    private fun findMatchingProvider(
        store: SettingsStore,
        request: Request,
        outgoingKey: String,
    ): ProviderSetting.ApiKey? {
        val requestHost = request.url.host.lowercase()
        val requestUrl = request.url.toString().lowercase()
        val apiKeyProviders = store.settingsFlow.value.providers.filterIsInstance<ProviderSetting.ApiKey>()

        // Exact match: baseUrl host matches AND outgoingKey belongs to this provider's key list
        return apiKeyProviders.firstOrNull { provider ->
            val keys = ApiKeyUtils.parseApiKeys(provider.apiKey)
            if (outgoingKey !in keys) return@firstOrNull false
            val base = provider.baseUrl.trim().lowercase().trimEnd('/')
            if (base.isEmpty()) return@firstOrNull false
            requestUrl.startsWith(base) || base.contains(requestHost)
        } ?: apiKeyProviders.firstOrNull { provider ->
            outgoingKey in ApiKeyUtils.parseApiKeys(provider.apiKey)
        }
    }
}

package me.rerere.rikkahub.data.ai

import me.rerere.ai.util.ApiKeyHealthTracker
import me.rerere.ai.util.ApiKeyStatus
import me.rerere.ai.util.ApiKeyUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ApiKeyHealthTrackerTest {
    private val providerId = "test-provider-1"

    @Before
    fun setUp() {
        ApiKeyHealthTracker.resetProvider(providerId)
    }

    @After
    fun tearDown() {
        ApiKeyHealthTracker.resetProvider(providerId)
    }

    @Test
    fun `parseApiKeys splits newlines, commas, spaces, semicolons and deduplicates`() {
        val raw = "sk-key1, sk-key2\nsk-key3;  sk-key1   sk-key4\n"
        val parsed = ApiKeyUtils.parseApiKeys(raw)
        assertEquals(listOf("sk-key1", "sk-key2", "sk-key3", "sk-key4"), parsed)
        assertEquals("sk-key1\nsk-key2\nsk-key3\nsk-key4", ApiKeyUtils.joinApiKeys(parsed))
    }

    @Test
    fun `maskApiKey hides secret middle cleanly for short and long keys`() {
        assertEquals("sk-123••••••wxyz", ApiKeyUtils.maskApiKey("sk-1234567890abcdefwxyz"))
        assertEquals("ab••••ef", ApiKeyUtils.maskApiKey("abcdef"))
        assertEquals("", ApiKeyUtils.maskApiKey("  "))
    }

    @Test
    fun `isKeyError classifies auth, credit, quota, and rate-limit errors accurately`() {
        assertTrue(ApiKeyUtils.isKeyError(401, null))
        assertTrue(ApiKeyUtils.isKeyError(402, null))
        assertTrue(ApiKeyUtils.isKeyError(403, null))
        assertTrue(ApiKeyUtils.isKeyError(429, null))
        assertTrue(ApiKeyUtils.isKeyError(400, """{"error":"API_KEY_INVALID"}"""))
        assertTrue(ApiKeyUtils.isKeyError(500, "insufficient_quota: credit balance depleted"))
        assertFalse(ApiKeyUtils.isKeyError(400, "model not found"))
        assertFalse(ApiKeyUtils.isKeyError(500, "internal server crash"))
    }

    @Test
    fun `tracker flips keys green and red, skips exhausted keys, and fails over cleanly`() {
        val raw = "sk-alpha-111111111\nsk-beta-222222222\nsk-gamma-333333333"
        val now = 1_700_000_000_000L

        ApiKeyHealthTracker.recordFailure(providerId, "sk-alpha-111111111", 429, "Quota exceeded", nowMs = now)
        ApiKeyHealthTracker.recordSuccess(providerId, "sk-beta-222222222", 200, nowMs = now)

        val summary = ApiKeyHealthTracker.summarize(providerId, raw, nowMs = now)
        assertEquals(3, summary.total)
        assertEquals(1, summary.healthy)
        assertEquals(1, summary.exhausted)
        assertEquals(1, summary.untested)

        assertEquals(ApiKeyStatus.EXHAUSTED, ApiKeyHealthTracker.getRecord(providerId, "sk-alpha-111111111")?.status)
        assertEquals(ApiKeyStatus.HEALTHY, ApiKeyHealthTracker.getRecord(providerId, "sk-beta-222222222")?.status)

        // Should skip RED alpha and pick healthy beta even if LRU proposed alpha
        val picked = ApiKeyHealthTracker.pickNextKey(
            rawApiKeys = raw,
            providerId = providerId,
            preferRoundRobinKey = "sk-alpha-111111111",
            nowMs = now,
        )
        assertEquals("sk-beta-222222222", picked)

        // Failover excluding beta should pick untested gamma before RED alpha
        val failover1 = ApiKeyHealthTracker.pickNextKey(
            rawApiKeys = raw,
            providerId = providerId,
            excludeKeys = setOf("sk-beta-222222222"),
            nowMs = now,
        )
        assertEquals("sk-gamma-333333333", failover1)

        // All keys exhausted -> returns null
        assertNull(
            ApiKeyHealthTracker.pickNextKey(
                rawApiKeys = raw,
                providerId = providerId,
                excludeKeys = setOf("sk-alpha-111111111", "sk-beta-222222222", "sk-gamma-333333333"),
                nowMs = now,
            )
        )

        // Reset restores everything
        ApiKeyHealthTracker.resetProvider(providerId)
        val afterReset = ApiKeyHealthTracker.summarize(providerId, raw, nowMs = now)
        assertEquals(0, afterReset.exhausted)
        assertEquals(0, afterReset.healthy)
        assertEquals(3, afterReset.untested)
        assertNotNull(ApiKeyHealthTracker.pickNextKey(raw, providerId, nowMs = now))
    }

    @Test
    fun `lastActiveFingerprint tracks most recently successful key and clears on failure`() {
        val k1 = "sk-first-11111111111"
        val k2 = "sk-second-2222222222"
        val t1 = 1_700_000_000_000L
        val t2 = t1 + 5_000L

        assertNull(ApiKeyHealthTracker.lastActiveFingerprint(providerId))

        ApiKeyHealthTracker.recordSuccess(providerId, k1, 200, nowMs = t1)
        assertEquals(ApiKeyUtils.keyFingerprint(k1), ApiKeyHealthTracker.lastActiveFingerprint(providerId))

        ApiKeyHealthTracker.recordSuccess(providerId, k2, 200, nowMs = t2)
        assertEquals(ApiKeyUtils.keyFingerprint(k2), ApiKeyHealthTracker.lastActiveFingerprint(providerId))

        // If k2 fails later, k1 becomes the latest healthy active key again
        ApiKeyHealthTracker.recordFailure(providerId, k2, 429, "Rate limited", nowMs = t2 + 1000L)
        assertEquals(ApiKeyUtils.keyFingerprint(k1), ApiKeyHealthTracker.lastActiveFingerprint(providerId))
    }
}

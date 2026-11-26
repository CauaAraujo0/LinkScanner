package com.linkscanner.data.remote

import com.linkscanner.domain.ThreatLookup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class SafeBrowsingThreatSourceTest {

    private class MutableClock(var current: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = current
    }

    private class FakeApi(
        private val response: SearchUrlsResponse = SearchUrlsResponse(),
        private val error: Exception? = null,
    ) : SafeBrowsingApi {
        var calls = 0
        var lastUrls: List<String> = emptyList()
        var lastKey: String = ""

        override suspend fun searchUrls(urls: List<String>, apiKey: String): SearchUrlsResponse {
            calls++
            lastUrls = urls
            lastKey = apiKey
            error?.let { throw it }
            return response
        }
    }

    private val clock = MutableClock(Instant.parse("2026-11-24T12:00:00Z"))

    private fun source(api: SafeBrowsingApi, key: String = "KEY") =
        SafeBrowsingThreatSource(api, { key }, clock)

    @Test fun emptyThreatsMeansClean() = runBlocking {
        val api = FakeApi()
        assertEquals(ThreatLookup.Clean, source(api).lookup(listOf("https://exemplo.com/")))
        assertEquals("KEY", api.lastKey)
    }

    @Test fun threatsAreMappedToMatchedWithTypes() = runBlocking {
        val api = FakeApi(
            SearchUrlsResponse(
                threats = listOf(
                    ThreatUrlDto("https://golpe.com/", listOf("SOCIAL_ENGINEERING", "MALWARE")),
                    ThreatUrlDto("https://golpe.com/x", listOf("MALWARE")),
                ),
            ),
        )
        val result = source(api).lookup(listOf("https://golpe.com/"))
        assertEquals(ThreatLookup.Matched(setOf("SOCIAL_ENGINEERING", "MALWARE")), result)
    }

    @Test fun resultIsCachedUntilCacheDurationExpires() = runBlocking {
        val api = FakeApi(SearchUrlsResponse(cacheDuration = "300s"))
        val s = source(api)

        s.lookup(listOf("https://a.com/", "https://b.com/"))
        s.lookup(listOf("https://b.com/", "https://a.com/")) // mesma consulta, outra ordem
        assertEquals(1, api.calls)

        clock.current = clock.current.plus(Duration.ofSeconds(301))
        s.lookup(listOf("https://a.com/", "https://b.com/"))
        assertEquals(2, api.calls)
    }

    @Test fun responseWithoutCacheDurationIsNotCached() = runBlocking {
        val api = FakeApi()
        val s = source(api)
        s.lookup(listOf("https://a.com/"))
        s.lookup(listOf("https://a.com/"))
        assertEquals(2, api.calls)
    }

    @Test fun networkErrorBecomesUnavailable() = runBlocking {
        val result = source(FakeApi(error = IOException("sem internet"))).lookup(listOf("https://a.com/"))
        assertTrue(result is ThreatLookup.Unavailable)
    }

    @Test fun blankApiKeyIsUnavailableAndDoesNotCallApi() = runBlocking {
        val api = FakeApi()
        val result = source(api, key = "").lookup(listOf("https://a.com/"))
        assertTrue(result is ThreatLookup.Unavailable)
        assertEquals(0, api.calls)
    }

    @Test fun sendsAtMostFiftyDistinctUrls() = runBlocking {
        val api = FakeApi()
        val urls = (1..60).map { "https://site$it.com/" } + "https://site1.com/"
        source(api).lookup(urls)
        assertEquals(50, api.lastUrls.size)
    }

    @Test fun parsesDurations() {
        val s = source(FakeApi())
        assertEquals(3500L, s.parseDurationMillis("3.5s"))
        assertEquals(null, s.parseDurationMillis(null))
        assertEquals(null, s.parseDurationMillis("abc"))
    }
}

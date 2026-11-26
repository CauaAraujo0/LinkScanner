package com.linkscanner.data.net

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeoutException

class RedirectExpanderTest {

    private fun redirect(to: String, code: Int = 301) = HttpHop(code, to)
    private val ok = HttpHop(200, null)

    private fun expand(
        start: String,
        maxHops: Int = 10,
        totalTimeoutMs: Long = 800,
        route: suspend (String) -> HttpHop,
    ) = runBlocking {
        RedirectExpander(FakeTransport(onProbe = route), maxHops, totalTimeoutMs).expand(start)
    }

    @Test fun followsChainAndResolvesRelativeLocation() {
        val result = expand("https://bit.ly/abc") {
            when (it) {
                "https://bit.ly/abc" -> redirect("https://example.com/a")
                "https://example.com/a" -> redirect("/b", 302)
                "https://example.com/b" -> ok
                else -> error("inesperado: $it")
            }
        }
        assertEquals(
            listOf("https://bit.ly/abc", "https://example.com/a", "https://example.com/b"),
            result.chain,
        )
        assertNull(result.error)
        assertEquals(2, result.hops)
        assertEquals("https://example.com/b", result.finalUrl)
    }

    @Test fun noRedirectGivesSingleElementChain() {
        val result = expand("https://example.com/") { ok }
        assertEquals(listOf("https://example.com/"), result.chain)
        assertNull(result.error)
    }

    @Test fun redirectWithoutLocationEndsChainWithoutError() {
        val result = expand("https://example.com/") { HttpHop(302, null) }
        assertEquals(1, result.chain.size)
        assertNull(result.error)
    }

    @Test fun stopsAtMaxHopsAndReportsError() {
        val result = expand("https://x.com/0", maxHops = 3) {
            val n = it.substringAfterLast('/').toInt()
            redirect("https://x.com/${n + 1}")
        }
        assertEquals(4, result.chain.size) // original + 3 saltos
        assertTrue(result.error is IOException)
    }

    @Test fun detectsRedirectLoop() {
        val result = expand("https://a.com/") {
            if (it == "https://a.com/") redirect("https://b.com/") else redirect("https://a.com/")
        }
        assertEquals(listOf("https://a.com/", "https://b.com/"), result.chain)
        assertTrue(result.error!!.message!!.contains("Loop"))
    }

    @Test fun rejectsUnsupportedSchemes() {
        listOf("javascript:alert(1)", "intent://scan/#Intent;end", "ftp://example.com/x").forEach { target ->
            val result = expand("https://a.com/") { redirect(target) }
            assertEquals("para $target", listOf("https://a.com/"), result.chain)
            assertNotNull("para $target", result.error)
        }
    }

    @Test fun keepsPartialChainOnNetworkError() {
        val result = expand("https://a.com/") {
            if (it == "https://a.com/") redirect("https://b.com/") else throw IOException("caiu")
        }
        assertEquals(listOf("https://a.com/", "https://b.com/"), result.chain)
        assertEquals("caiu", result.error!!.message)
    }

    @Test fun firstHopFailureReturnsOriginalWithError() {
        val result = expand("https://a.com/") { throw IOException("offline") }
        assertEquals(listOf("https://a.com/"), result.chain)
        assertNotNull(result.error)
    }

    @Test fun totalTimeoutReturnsPartialChain() {
        val started = System.nanoTime()
        val result = expand("https://a.com/", totalTimeoutMs = 200) {
            if (it == "https://a.com/") {
                redirect("https://b.com/")
            } else {
                delay(5_000)
                ok
            }
        }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(listOf("https://a.com/", "https://b.com/"), result.chain)
        assertTrue(result.error is TimeoutException)
        assertTrue("demorou ${elapsedMs}ms", elapsedMs < 2_000)
    }

    @Test fun normalizesHopsDroppingFragmentAndLowercasingHost() {
        val result = expand("https://a.com/") {
            if (it == "https://a.com/") redirect("https://Example.COM/x#frag") else ok
        }
        assertEquals("https://example.com/x", result.finalUrl)
    }

    @Test fun protocolRelativeLocationKeepsScheme() {
        val result = expand("https://a.com/") {
            if (it == "https://a.com/") redirect("//other.com/p") else ok
        }
        assertEquals("https://other.com/p", result.finalUrl)
    }
}

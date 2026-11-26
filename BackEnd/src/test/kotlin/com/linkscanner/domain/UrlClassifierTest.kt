package com.linkscanner.domain

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class UrlClassifierTest {

    private val now = Instant.parse("2026-11-24T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    private class FakeExpander(private val chain: List<String>? = null, private val error: Throwable? = null) :
        UrlExpander {
        override suspend fun expand(url: String) = Expansion(chain ?: listOf(url), error)
    }

    private class FakeInspector(private val signals: HostSignals? = null) : HostInspector {
        override suspend fun inspect(host: String, https: Boolean): HostSignals =
            signals ?: throw RuntimeException("falha de rede")
    }

    private class FakeThreats(private val result: ThreatLookup) : ThreatSource {
        var received: List<String> = emptyList()
        override suspend fun lookup(urls: List<String>): ThreatLookup {
            received = urls
            return result
        }
    }

    private val goodSignals = HostSignals(
        dnsResolved = true,
        tlsValid = true,
        certificateIssuedAt = now.minus(Duration.ofDays(100)),
        domainRegisteredAt = now.minus(Duration.ofDays(3000)),
    )

    private fun classify(
        input: String,
        expander: UrlExpander = FakeExpander(),
        signals: HostSignals? = goodSignals,
        threats: ThreatSource = FakeThreats(ThreatLookup.Clean),
    ): ScanResult = runBlocking {
        UrlClassifier(expander, FakeInspector(signals), threats, clock = clock).classify(input)
    }

    @Test fun fullyVerifiedCleanLinkIsTrusted() {
        val r = classify("https://www.nubank.com.br/")
        assertEquals(SecurityStatus.TRUSTED, r.status)
        assertEquals(0, r.riskScore)
        assertTrue(r.reasons.isEmpty())
        assertTrue(r.verification.threatDatabaseChecked)
    }

    @Test fun safeBrowsingMatchIsFraud() {
        val r = classify("https://exemplo.com", threats = FakeThreats(ThreatLookup.Matched(setOf("SOCIAL_ENGINEERING"))))
        assertEquals(SecurityStatus.FRAUD, r.status)
        val reason = r.reasons.first { it.code == "safe-browsing-match" }
        assertTrue(reason.message.contains("phishing"))
    }

    @Test fun unavailableReputationNeverYieldsTrusted() {
        val r = classify("https://exemplo.com", threats = FakeThreats(ThreatLookup.Unavailable(IOException())))
        assertEquals(SecurityStatus.SUSPICIOUS, r.status)
        assertTrue(r.reasons.any { it.code == "incomplete-verification" })
        assertFalse(r.verification.threatDatabaseChecked)
    }

    @Test fun inspectorFailureIsTreatedAsUnknown() {
        val r = classify("https://exemplo.com", signals = null)
        assertEquals(SecurityStatus.SUSPICIOUS, r.status)
        assertTrue(r.reasons.any { it.code == "incomplete-verification" })
    }

    @Test fun shortenedLinkIsExpandedAndFinalDestinationIsJudged() {
        val threats = FakeThreats(ThreatLookup.Clean)
        val r = classify(
            "https://bit.ly/abc",
            expander = FakeExpander(listOf("https://bit.ly/abc", "https://paypa1.com/login")),
            threats = threats,
        )
        assertEquals(SecurityStatus.FRAUD, r.status)
        assertEquals("https://paypa1.com/login", r.finalUrl)
        assertEquals("https://bit.ly/abc", r.originalUrl)
        assertTrue(r.reasons.any { it.code == "shortener" })
        assertTrue(r.reasons.first { it.code == "brand-typosquatting-paypal" }.message.startsWith("No endereço final"))
        assertEquals(listOf("https://bit.ly/abc", "https://paypa1.com/login"), threats.received)
    }

    @Test fun unresolvedShortenerIsSuspicious() {
        val r = classify("https://bit.ly/abc", expander = FakeExpander(error = IOException("offline")))
        assertEquals(SecurityStatus.SUSPICIOUS, r.status)
        assertTrue(r.reasons.any { it.code == "shortener-unresolved" })
    }

    @Test fun excessiveRedirectsAreSuspicious() {
        val chain = listOf("a", "b", "c", "d").map { "https://exemplo.com/$it" }
        val r = classify(chain.first(), expander = FakeExpander(chain))
        assertEquals(SecurityStatus.SUSPICIOUS, r.status)
        assertTrue(r.reasons.any { it.code == "excessive-redirects" })
        assertFalse(r.reasons.any { it.code == "cross-domain-redirect" })
        assertEquals(3, r.verification.redirects)
    }

    @Test fun recentlyRegisteredDomainIsSuspicious() {
        val r = classify(
            "https://exemplo.com",
            signals = goodSignals.copy(domainRegisteredAt = now.minus(Duration.ofDays(10))),
        )
        assertEquals(SecurityStatus.SUSPICIOUS, r.status)
        assertTrue(r.reasons.any { it.code == "recent-domain" })
    }

    @Test fun invalidCertificateIsSuspicious() {
        val r = classify("https://exemplo.com", signals = goodSignals.copy(tlsValid = false))
        assertEquals(SecurityStatus.SUSPICIOUS, r.status)
        assertTrue(r.reasons.any { it.code == "invalid-tls" })
    }

    @Test fun plainHttpIsSuspicious() {
        val r = classify("http://exemplo.com")
        assertEquals(SecurityStatus.SUSPICIOUS, r.status)
        assertTrue(r.reasons.any { it.code == "no-https" })
    }

    @Test fun accumulatedSignalsReachFraud() {
        val r = classify(
            "https://exemplo.xyz/premio",
            signals = goodSignals.copy(domainRegisteredAt = now.minus(Duration.ofDays(3))),
        )
        assertEquals(SecurityStatus.FRAUD, r.status)
        assertEquals(100, r.riskScore)
        assertEquals(RiskLevel.CRITICAL, r.riskLevel)
    }

    @Test fun reasonsAreSortedBySeverity() {
        val r = classify("http://exemplo.xyz/premio")
        val severities = r.reasons.map { it.severity }
        assertEquals(severities.sortedDescending(), severities)
    }

    @Test(expected = InvalidUrlException::class)
    fun invalidInputThrows() {
        classify("javascript:alert(1)")
    }

    // ---------------------------------------------------------- google.com e prazos (RNF02)

    @Test fun googleComIsTrustedWhenEverythingChecksOut() {
        val r = classify(
            "https://google.com",
            expander = FakeExpander(listOf("https://google.com/", "https://www.google.com/")),
        )
        assertEquals(SecurityStatus.TRUSTED, r.status)
        assertEquals("https://www.google.com/", r.finalUrl)
        assertEquals(1, r.verification.redirects)
        assertTrue(r.reasons.isEmpty())
    }

    private class SlowThreats(private val delayMs: Long) : ThreatSource {
        override suspend fun lookup(urls: List<String>): ThreatLookup {
            delay(delayMs)
            return ThreatLookup.Clean
        }
    }

    private class SlowExpander(private val delayMs: Long) : UrlExpander {
        override suspend fun expand(url: String): Expansion {
            delay(delayMs)
            return Expansion(listOf(url))
        }
    }

    private class SlowInspector(private val delayMs: Long, private val signals: HostSignals) : HostInspector {
        override suspend fun inspect(host: String, https: Boolean): HostSignals {
            delay(delayMs)
            return signals
        }
    }

    private fun timed(block: () -> ScanResult): Pair<ScanResult, Long> {
        val started = System.nanoTime()
        val result = block()
        return result to (System.nanoTime() - started) / 1_000_000
    }

    @Test fun slowReputationBecomesIncompleteVerificationWithinBudget() {
        val (r, elapsedMs) = timed {
            runBlocking {
                UrlClassifier(
                    FakeExpander(), FakeInspector(goodSignals), SlowThreats(5_000),
                    clock = clock, timeouts = Timeouts(threatMs = 150),
                ).classify("https://exemplo.com")
            }
        }
        assertEquals(SecurityStatus.SUSPICIOUS, r.status)
        assertTrue(r.reasons.any { it.code == "incomplete-verification" })
        assertFalse(r.verification.threatDatabaseChecked)
        assertTrue("demorou ${elapsedMs}ms", elapsedMs < 2_000)
    }

    @Test fun slowExpansionOfShortenerIsUnresolved() {
        val (r, elapsedMs) = timed {
            runBlocking {
                UrlClassifier(
                    SlowExpander(5_000), FakeInspector(goodSignals), FakeThreats(ThreatLookup.Clean),
                    clock = clock, timeouts = Timeouts(expansionMs = 150),
                ).classify("https://bit.ly/abc")
            }
        }
        assertTrue(r.reasons.any { it.code == "shortener-unresolved" })
        assertEquals(SecurityStatus.SUSPICIOUS, r.status)
        assertTrue("demorou ${elapsedMs}ms", elapsedMs < 2_000)
    }

    @Test fun slowInspectionKeepsTheReputationResult() {
        val r = runBlocking {
            UrlClassifier(
                FakeExpander(), SlowInspector(5_000, goodSignals), FakeThreats(ThreatLookup.Matched(setOf("MALWARE"))),
                clock = clock, timeouts = Timeouts(signalsMs = 150),
            ).classify("https://exemplo.com")
        }
        assertEquals(SecurityStatus.FRAUD, r.status)
        assertNull(r.verification.tlsValid)
    }
}

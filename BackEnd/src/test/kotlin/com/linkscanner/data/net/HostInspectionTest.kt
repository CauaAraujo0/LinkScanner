package com.linkscanner.data.net

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException
import java.time.Instant

class HostInspectionTest {

    private class FakeDns(private val answer: suspend () -> Boolean?) : DnsResolver {
        override suspend fun resolves(host: String) = answer()
    }

    private class FakeTls(private val answer: suspend () -> TlsResult) : TlsProbe {
        var calls = 0
        override suspend fun check(host: String, port: Int): TlsResult {
            calls++
            return answer()
        }
    }

    private class FakeAge(private val answer: suspend () -> Instant?) : DomainAgeSource {
        var calls = 0
        override suspend fun registrationDate(host: String): Instant? {
            calls++
            return answer()
        }
    }

    private val issued = Instant.parse("2026-10-01T00:00:00Z")
    private val registered = Instant.parse("2005-03-04T00:00:00Z")

    private fun inspector(
        dns: DnsResolver = FakeDns { true },
        tls: TlsProbe = FakeTls { TlsResult(true, issued) },
        age: DomainAgeSource = FakeAge { registered },
        timeoutMs: Long = 800,
    ) = DefaultHostInspector(dns, tls, age, timeoutMs, timeoutMs, timeoutMs)

    // ------------------------------------------------------------ DefaultHostInspector

    @Test fun combinesAllSignals() = runBlocking {
        val s = inspector().inspect("www.google.com", https = true)
        assertEquals(true, s.dnsResolved)
        assertEquals(true, s.tlsValid)
        assertEquals(issued, s.certificateIssuedAt)
        assertEquals(registered, s.domainRegisteredAt)
    }

    @Test fun skipsTlsForPlainHttp() = runBlocking {
        val tls = FakeTls { TlsResult(true, issued) }
        val s = inspector(tls = tls).inspect("exemplo.com", https = false)
        assertEquals(0, tls.calls)
        assertNull(s.tlsValid)
    }

    @Test fun skipsDomainAgeForIpHosts() = runBlocking {
        val age = FakeAge { registered }
        val s = inspector(age = age).inspect("192.168.0.1", https = true)
        assertEquals(0, age.calls)
        assertNull(s.domainRegisteredAt)
    }

    @Test fun slowCheckBecomesUnknownWithoutLosingTheOthers() = runBlocking {
        val s = inspector(tls = FakeTls { delay(5_000); TlsResult(true, issued) }, timeoutMs = 150)
            .inspect("exemplo.com", https = true)
        assertNull(s.tlsValid)
        assertEquals(true, s.dnsResolved)
        assertEquals(registered, s.domainRegisteredAt)
    }

    @Test fun failingCheckDoesNotCrashInspection() = runBlocking {
        val s = inspector(age = FakeAge { throw IllegalStateException("boom") }).inspect("exemplo.com", https = true)
        assertNull(s.domainRegisteredAt)
        assertEquals(true, s.tlsValid)
    }

    @Test fun nonexistentDomainIsReported() = runBlocking {
        val s = inspector(dns = FakeDns { false }, tls = FakeTls { TlsResult(null) }, age = FakeAge { null })
            .inspect("naoexiste.example", https = true)
        assertEquals(false, s.dnsResolved)
    }

    // ---------------------------------------------------------------- JvmDnsResolver

    @Test fun dnsResolvedWhenLookupSucceeds() = runBlocking {
        assertEquals(true, JvmDnsResolver(lookup = { }).resolves("exemplo.com"))
    }

    @Test fun dnsFalseOnlyWhenControlHostStillResolves() = runBlocking {
        val resolver = JvmDnsResolver(controlHost = "controle.test", lookup = {
            if (it == "controle.test") Unit else throw UnknownHostException(it)
        })
        assertEquals(false, resolver.resolves("naoexiste.example"))
    }

    @Test fun dnsUnknownWhenOffline() = runBlocking {
        // Offline: até o domínio de controle falha, então não dá para afirmar que o domínio não existe.
        val resolver = JvmDnsResolver(lookup = { throw UnknownHostException(it) })
        assertNull(resolver.resolves("exemplo.com"))
    }

    @Test fun dnsUnknownOnUnexpectedError() = runBlocking {
        assertNull(JvmDnsResolver(lookup = { throw IOException("x") }).resolves("exemplo.com"))
    }
}

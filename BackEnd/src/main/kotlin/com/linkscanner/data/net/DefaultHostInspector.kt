package com.linkscanner.data.net

import com.linkscanner.domain.HostInspector
import com.linkscanner.domain.HostSignals
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

/**
 * Coleta os sinais de rede do host final (DNS, certificado TLS e idade do domínio) **em paralelo**.
 * Cada verificação tem prazo próprio; o que não terminar a tempo vira "desconhecido" (null),
 * e o classificador trata isso como verificação incompleta, nunca como segurança.
 */
class DefaultHostInspector(
    private val dns: DnsResolver,
    private val tls: TlsProbe,
    private val domainAge: DomainAgeSource,
    private val dnsTimeoutMs: Long = 800,
    private val tlsTimeoutMs: Long = 900,
    private val domainAgeTimeoutMs: Long = 900,
) : HostInspector {

    override suspend fun inspect(host: String, https: Boolean): HostSignals = coroutineScope {
        val ipv6 = host.startsWith("[")
        val ip = ipv6 || host.all { it.isDigit() || it == '.' }

        val dnsJob = async { within(dnsTimeoutMs) { dns.resolves(host) } }
        val tlsJob = async {
            if (https && !ipv6) within(tlsTimeoutMs) { tls.check(host) } else null
        }
        val ageJob = async {
            if (!ip) within(domainAgeTimeoutMs) { domainAge.registrationDate(host) } else null
        }

        val tlsResult = tlsJob.await()
        HostSignals(
            dnsResolved = dnsJob.await(),
            tlsValid = tlsResult?.valid,
            certificateIssuedAt = tlsResult?.certificateIssuedAt,
            domainRegisteredAt = ageJob.await(),
        )
    }

    private suspend fun <T> within(timeoutMs: Long, block: suspend () -> T): T? = try {
        withTimeoutOrNull(timeoutMs) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

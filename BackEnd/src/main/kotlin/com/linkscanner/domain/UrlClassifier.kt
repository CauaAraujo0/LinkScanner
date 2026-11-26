package com.linkscanner.domain

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeoutException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Ponto de entrada do motor (RF01 a RF04).
 *
 * Fluxo: interpreta a URL, aplica heurísticas estáticas, expande encurtadores/redirecionamentos,
 * reaplica as heurísticas no destino final, coleta sinais de rede e consulta a base de ameaças
 * em paralelo, e por fim calcula exatamente um status.
 *
 * Regras de classificação (RF03):
 *  - FRAUDE: algum motivo confirma fraude (ex.: Safe Browsing, homóglifos) ou pontuação >= 70.
 *  - SUSPEITO: pontuação >= 25, ou verificação incompleta.
 *  - CONFIÁVEL: pontuação < 25 **e** reputação consultada, HTTPS com certificado válido e DNS resolvido.
 *
 * Tempo (RNF02, meta de 2 s): a expansão roda primeiro e, em seguida, sinais de rede e reputação
 * rodam juntos. Pior caso = [Timeouts.expansionMs] + max([Timeouts.signalsMs], [Timeouts.threatMs]).
 * O que estourar o prazo vira "verificação incompleta" (status Suspeito), nunca trava a análise.
 */
class UrlClassifier(
    private val expander: UrlExpander,
    private val inspector: HostInspector,
    private val threatSource: ThreatSource,
    private val staticAnalyzer: StaticLinkAnalyzer = StaticLinkAnalyzer(),
    private val clock: Clock = Clock.systemUTC(),
    private val timeouts: Timeouts = Timeouts(),
) {

    /** @throws InvalidUrlException se a entrada não puder ser interpretada como URL HTTP/HTTPS. */
    suspend fun classify(input: String): ScanResult = coroutineScope {
        val original = LinkParser.parse(input)
        val reasons = ReasonList()
        staticAnalyzer.analyze(original).forEach(reasons::add)

        // --- RF02: expansão de redirecionamentos
        val expansion = guarded<Expansion>({ Expansion(listOf(original.normalized), it) }) {
            withTimeoutOrNull(timeouts.expansionMs) { expander.expand(original.normalized) }
                ?: Expansion(
                    listOf(original.normalized),
                    TimeoutException("A expansão passou de ${timeouts.expansionMs} ms."),
                )
        }
        val chain = expansion.chain.ifEmpty { listOf(original.normalized) }
        val final = if (chain.last() == original.normalized) {
            original
        } else {
            LinkParser.parseOrNull(chain.last()) ?: original
        }
        val originalIsShortener = original.asciiHost in StaticLinkAnalyzer.SHORTENERS

        if (final !== original) {
            staticAnalyzer.analyze(final).forEach {
                reasons.add(it.copy(message = "No endereço final: ${it.message}"))
            }
        }
        if (originalIsShortener && chain.size == 1 && expansion.error != null) {
            reasons.add(
                SecurityReason(
                    "shortener-unresolved",
                    "Não foi possível descobrir para onde o link encurtado leva.",
                    Severity.HIGH, 40,
                ),
            )
        }
        val hops = chain.size - 1
        if (hops >= EXCESSIVE_REDIRECTS) {
            reasons.add(
                SecurityReason(
                    "excessive-redirects", "O link passa por $hops redirecionamentos até chegar ao destino.",
                    Severity.MEDIUM, 30,
                ),
            )
        }
        if (!originalIsShortener && !sameSite(original.asciiHost, final.asciiHost)) {
            reasons.add(
                SecurityReason(
                    "cross-domain-redirect",
                    "O link redireciona para outro domínio (${final.asciiHost}).",
                    Severity.LOW, 20,
                ),
            )
        }

        // --- Sinais de rede e reputação em paralelo
        val lookupUrls = (listOf(original.normalized) + chain).distinct().take(MAX_LOOKUP_URLS)
        val signalsJob = async {
            guarded<HostSignals>({ HostSignals() }) {
                withTimeoutOrNull(timeouts.signalsMs) { inspector.inspect(final.asciiHost, final.isHttps) }
                    ?: HostSignals()
            }
        }
        val threatJob = async {
            guarded<ThreatLookup>({ ThreatLookup.Unavailable(it) }) {
                withTimeoutOrNull(timeouts.threatMs) { threatSource.lookup(lookupUrls) }
                    ?: ThreatLookup.Unavailable(TimeoutException("A consulta de reputação passou de ${timeouts.threatMs} ms."))
            }
        }
        val signals = signalsJob.await()
        val threat = threatJob.await()

        val officialHost = BrandCatalog.isOfficialHost(final.asciiHost)
        applySignals(signals, final, officialHost, reasons)

        val threatChecked = when (threat) {
            ThreatLookup.Clean -> true
            is ThreatLookup.Matched -> {
                reasons.add(threatReason(threat))
                true
            }

            is ThreatLookup.Unavailable -> false
        }

        // --- Classificação (RF03)
        val current = reasons.toList()
        val score = current.sumOf { it.points }.coerceAtMost(100)
        val confirmed = current.any { it.confirmsFraud }
        val fullyVerified = threatChecked && final.isHttps &&
            signals.tlsValid == true && signals.dnsResolved == true

        if (!confirmed && score < SUSPICIOUS_FROM && !fullyVerified) {
            reasons.add(incompleteVerification(threatChecked, final, signals))
        }
        val status = when {
            confirmed || score >= FRAUD_FROM -> SecurityStatus.FRAUD
            score >= SUSPICIOUS_FROM || !fullyVerified -> SecurityStatus.SUSPICIOUS
            else -> SecurityStatus.TRUSTED
        }

        ScanResult(
            originalUrl = original.normalized,
            finalUrl = final.normalized,
            hostname = final.asciiHost,
            status = status,
            riskScore = score,
            riskLevel = when {
                score >= 80 -> RiskLevel.CRITICAL
                score >= 50 -> RiskLevel.HIGH
                score >= SUSPICIOUS_FROM -> RiskLevel.MODERATE
                else -> RiskLevel.LOW
            },
            reasons = reasons.toList().sortedWith(
                compareByDescending<SecurityReason> { it.severity }.thenByDescending { it.points },
            ),
            redirectChain = chain,
            verification = VerificationInfo(
                dnsResolved = signals.dnsResolved,
                tlsValid = signals.tlsValid,
                threatDatabaseChecked = threatChecked,
                redirects = hops,
            ),
        )
    }

    private fun applySignals(signals: HostSignals, final: ParsedUrl, official: Boolean, reasons: ReasonList) {
        val now: Instant = clock.instant()

        if (signals.dnsResolved == false && !official) {
            reasons.add(
                SecurityReason(
                    "dns-failure", "O domínio ${final.asciiHost} não existe ou não responde.",
                    Severity.HIGH, 55,
                ),
            )
        }
        if (final.isHttps && signals.tlsValid == false) {
            reasons.add(
                SecurityReason(
                    "invalid-tls", "O certificado de segurança (SSL/TLS) do site é inválido ou não é confiável.",
                    Severity.HIGH, 50,
                ),
            )
        }
        signals.certificateIssuedAt?.let { issued ->
            val days = Duration.between(issued, now).toDays()
            if (days in -1..6) {
                reasons.add(
                    SecurityReason(
                        "recent-certificate", "O certificado do site foi emitido há poucos dias.",
                        Severity.LOW, 15,
                    ),
                )
            }
        }
        if (!official) {
            signals.domainRegisteredAt?.let { registered ->
                val days = Duration.between(registered, now).toDays().coerceAtLeast(0)
                when {
                    days < 7 -> reasons.add(
                        SecurityReason(
                            "recent-domain", "O domínio foi registrado há apenas $days dia(s).",
                            Severity.HIGH, 45,
                        ),
                    )

                    days < 30 -> reasons.add(
                        SecurityReason(
                            "recent-domain", "O domínio foi registrado há $days dias (menos de 30).",
                            Severity.MEDIUM, 35,
                        ),
                    )
                }
            }
        }
    }

    private fun threatReason(match: ThreatLookup.Matched): SecurityReason {
        val labels = match.threatTypes.mapNotNull { THREAT_LABELS[it] }.distinct()
        val what = if (labels.isEmpty()) "ameaça conhecida" else labels.joinToString(" e ")
        return SecurityReason(
            "safe-browsing-match",
            "O Google Safe Browsing marcou este endereço como perigoso: $what.",
            Severity.CRITICAL, 100, confirmsFraud = true,
        )
    }

    private fun incompleteVerification(threatChecked: Boolean, final: ParsedUrl, signals: HostSignals): SecurityReason {
        val missing = buildList {
            if (!threatChecked) add("a consulta de reputação (Safe Browsing) não foi concluída")
            if (!final.isHttps) add("o site não usa HTTPS")
            else if (signals.tlsValid != true) add("o certificado não pôde ser confirmado")
            if (signals.dnsResolved != true) add("o domínio não pôde ser confirmado")
        }
        return SecurityReason(
            "incomplete-verification",
            "Não foi possível confirmar que o link é seguro: ${missing.joinToString("; ")}.",
            Severity.LOW, 0,
        )
    }

    private fun sameSite(a: String, b: String): Boolean =
        a == b || a.endsWith(".$b") || b.endsWith(".$a")

    private suspend inline fun <T> guarded(fallback: (Throwable) -> T, block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        fallback(e)
    }

    companion object {
        const val SUSPICIOUS_FROM = 25
        const val FRAUD_FROM = 70
        const val EXCESSIVE_REDIRECTS = 3
        const val MAX_LOOKUP_URLS = 10

        private val THREAT_LABELS = mapOf(
            "SOCIAL_ENGINEERING" to "phishing / engenharia social",
            "MALWARE" to "distribuição de malware",
            "UNWANTED_SOFTWARE" to "software indesejado",
            "POTENTIALLY_HARMFUL_APPLICATION" to "aplicativo potencialmente nocivo",
        )
    }
}

/** Prazos de cada etapa em milissegundos. Pior caso padrão: 900 + 1000 = 1,9 s (RNF02). */
data class Timeouts(
    val expansionMs: Long = 900,
    val signalsMs: Long = 1000,
    val threatMs: Long = 1000,
)

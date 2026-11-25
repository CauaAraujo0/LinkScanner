package com.linkscanner.domain

import java.time.Instant

/**
 * Resultado da expansão de redirecionamentos (RF02).
 * [chain] começa na URL original e termina no destino final.
 * [error] é preenchido quando a expansão não pôde ser concluída (ex.: sem internet).
 */
data class Expansion(val chain: List<String>, val error: Throwable? = null) {
    val finalUrl: String get() = chain.last()
    val hops: Int get() = chain.size - 1
}

interface UrlExpander {
    suspend fun expand(url: String): Expansion
}

/** Sinais de rede do host final. Qualquer campo null significa "não foi possível determinar". */
data class HostSignals(
    val dnsResolved: Boolean? = null,
    val tlsValid: Boolean? = null,
    val certificateIssuedAt: Instant? = null,
    val domainRegisteredAt: Instant? = null,
)

interface HostInspector {
    suspend fun inspect(host: String, https: Boolean): HostSignals
}

sealed interface ThreatLookup {
    /** Consulta concluída, nenhuma ameaça conhecida. */
    data object Clean : ThreatLookup

    /** Consulta concluída; os tipos vêm da API (ex.: SOCIAL_ENGINEERING, MALWARE). */
    data class Matched(val threatTypes: Set<String>) : ThreatLookup

    /** Não foi possível consultar (sem internet, chave ausente, erro da API...). */
    data class Unavailable(val cause: Throwable? = null) : ThreatLookup
}

/** Fonte de reputação. Implementação real: Google Safe Browsing v5 (data/remote). */
interface ThreatSource {
    suspend fun lookup(urls: List<String>): ThreatLookup
}
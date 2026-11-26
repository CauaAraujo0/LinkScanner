package com.linkscanner.data.net

import java.time.Instant
import java.time.OffsetDateTime
import kotlin.coroutines.cancellation.CancellationException

interface DomainAgeSource {
    /** Data de registro do domínio, ou null se não for possível descobrir. Nunca lança exceção. */
    suspend fun registrationDate(host: String): Instant?
}

/**
 * Consulta RDAP (padrão aberto que substitui o WHOIS) via rdap.org, que redireciona para o
 * servidor do registro correto. Só o nome do domínio é enviado, nunca a URL completa.
 */
class RdapClient(
    private val transport: HttpTransport,
    private val baseUrl: String = "https://rdap.org/domain/",
) : DomainAgeSource {

    override suspend fun registrationDate(host: String): Instant? {
        val domain = registrableDomain(host) ?: return null
        return try {
            val response = transport.getText(baseUrl + domain)
            if (response.statusCode in 200..299) parseRegistration(response.body) else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val JSON_OBJECT = Regex("""\{[^{}]*\}""")
        private val REGISTRATION = Regex("\"eventAction\"\\s*:\\s*\"registration\"")
        private val EVENT_DATE = Regex("\"eventDate\"\\s*:\\s*\"([^\"]+)\"")

        /** Sufixos de dois níveis mais comuns. Uma lista completa (Public Suffix List) fica para depois. */
        private val SECOND_LEVEL_SUFFIXES = setOf(
            "com.br", "net.br", "org.br", "gov.br", "edu.br", "mil.br", "art.br", "blog.br",
            "com.ar", "com.mx", "com.co", "com.pt", "com.cn", "com.au", "net.au", "org.au",
            "co.uk", "org.uk", "ac.uk", "gov.uk", "co.jp", "co.nz", "co.za", "co.in",
        )

        /** Procura o evento "registration" dentro do JSON do RDAP. Devolve null se não achar. */
        internal fun parseRegistration(json: String): Instant? {
            for (match in JSON_OBJECT.findAll(json)) {
                val event = match.value
                if (!REGISTRATION.containsMatchIn(event)) continue
                val date = EVENT_DATE.find(event)?.groupValues?.get(1) ?: continue
                try {
                    return OffsetDateTime.parse(date).toInstant()
                } catch (_: Exception) {
                    // data em formato inesperado: tenta o próximo evento
                }
            }
            return null
        }

        /** Domínio registrável aproximado: "www.google.com" vira "google.com". Null para IP ou host sem ponto. */
        internal fun registrableDomain(host: String): String? {
            val h = host.lowercase().trimEnd('.')
            if (h.startsWith("[") || h.all { it.isDigit() || it == '.' }) return null
            val labels = h.split('.')
            if (labels.size < 2 || labels.any { it.isEmpty() }) return null
            val lastTwo = labels.takeLast(2).joinToString(".")
            return if (labels.size >= 3 && lastTwo in SECOND_LEVEL_SUFFIXES) {
                labels.takeLast(3).joinToString(".")
            } else {
                lastTwo
            }
        }
    }
}

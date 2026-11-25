package com.linkscanner.domain

import java.net.IDN

class InvalidUrlException(message: String) : Exception(message)

data class ParsedUrl(
    /** "http" ou "https". */
    val scheme: String,
    val userInfo: String?,
    /** Host como foi digitado (sem ponto final). */
    val rawHost: String,
    /** Host em ASCII/punycode, minúsculo. */
    val asciiHost: String,
    /** Host em Unicode (decodifica punycode). */
    val unicodeHost: String,
    val port: Int?,
    val path: String,
    val query: String?,
    /** Texto visível de um hiperlink (HTML/Markdown), se houver. */
    val visibleText: String? = null,
) {
    val isHttps: Boolean get() = scheme == "https"

    /** URL canônica sem credenciais nem fragmento; é a que vai para rede/Safe Browsing. */
    val normalized: String
        get() = buildString {
            append(scheme).append("://").append(asciiHost)
            if (port != null) append(':').append(port)
            append(if (path.isEmpty()) "/" else path.replace(" ", "%20"))
            if (query != null) append('?').append(query.replace(" ", "%20"))
        }
}

object LinkParser {
    private const val MAX_LENGTH = 2048

    private val HTML_ANCHOR = Regex(
        """<a\b[^>]*href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val MARKDOWN_LINK = Regex("""^\[([^\]]+)]\((https?://[^)\s]+)\)$""", RegexOption.IGNORE_CASE)
    private val EMBEDDED_URL = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val HAS_SCHEME = Regex("""^([a-z][a-z\d+.-]*)://""", RegexOption.IGNORE_CASE)
    private val DANGEROUS_SCHEME =
        Regex("""^(javascript|data|vbscript|file|mailto|tel|sms|intent|ftp):""", RegexOption.IGNORE_CASE)
    private val URL_SHAPE =
        Regex("""^(https?)://([^/?#]*)([^?#]*)(?:\?([^#]*))?(?:#.*)?$""", RegexOption.IGNORE_CASE)
    private val HTML_TAG = Regex("<[^>]+>")

    /**
     * Extrai o alvo e o texto visível de uma entrada: link puro, hiperlink HTML, Markdown
     * ou texto livre contendo um link (caso típico de Intent.ACTION_SEND).
     */
    fun extract(input: String): Pair<String, String?> {
        val text = input.trim()
        HTML_ANCHOR.find(text)?.let { m ->
            val visible = m.groupValues[2].replace(HTML_TAG, "").trim().ifEmpty { null }
            return m.groupValues[1].trim() to visible
        }
        MARKDOWN_LINK.matchEntire(text)?.let { m ->
            return m.groupValues[2].trim() to m.groupValues[1].trim()
        }
        if (text.any { it.isWhitespace() }) {
            EMBEDDED_URL.find(text)?.let { m ->
                return m.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']') to null
            }
        }
        return text to null
    }

    fun parseOrNull(input: String): ParsedUrl? = try {
        parse(input)
    } catch (_: InvalidUrlException) {
        null
    }

    fun parse(input: String): ParsedUrl {
        val (target, visibleText) = extract(input)
        if (target.isEmpty()) throw InvalidUrlException("Informe um endereço para analisar.")
        if (target.length > MAX_LENGTH) throw InvalidUrlException("O endereço é longo demais para ser analisado.")

        val schemeMatch = HAS_SCHEME.find(target)
        if (schemeMatch != null && schemeMatch.groupValues[1].lowercase() !in setOf("http", "https")) {
            throw InvalidUrlException("Somente endereços HTTP e HTTPS podem ser analisados.")
        }
        if (schemeMatch == null && DANGEROUS_SCHEME.containsMatchIn(target)) {
            throw InvalidUrlException("Somente endereços HTTP e HTTPS podem ser analisados.")
        }
        val withScheme = if (schemeMatch == null) "https://$target" else target

        val m = URL_SHAPE.matchEntire(withScheme)
            ?: throw InvalidUrlException("Não foi possível interpretar esse endereço.")
        val scheme = m.groupValues[1].lowercase()
        val authority = m.groupValues[2]
        if (authority.any { it.isWhitespace() }) throw InvalidUrlException("O domínio informado é inválido.")

        val at = authority.lastIndexOf('@')
        val userInfo = if (at >= 0) authority.substring(0, at) else null
        val (rawHost, port) = splitHostPort(authority.substring(at + 1))
        if (rawHost.isEmpty()) throw InvalidUrlException("Não foi possível identificar o domínio.")

        val ascii: String
        val unicode: String
        if (rawHost.startsWith("[")) {
            ascii = rawHost.lowercase()
            unicode = ascii
        } else {
            ascii = try {
                IDN.toASCII(rawHost, IDN.ALLOW_UNASSIGNED).lowercase()
            } catch (_: IllegalArgumentException) {
                throw InvalidUrlException("O domínio informado é inválido.")
            }
            if (ascii.length > 253) throw InvalidUrlException("O domínio informado é inválido.")
            unicode = IDN.toUnicode(ascii, IDN.ALLOW_UNASSIGNED).lowercase()
        }

        return ParsedUrl(
            scheme = scheme,
            userInfo = userInfo,
            rawHost = rawHost,
            asciiHost = ascii,
            unicodeHost = unicode,
            port = port,
            path = m.groupValues[3],
            query = m.groups[4]?.value,
            visibleText = visibleText,
        )
    }

    private fun splitHostPort(hostPort: String): Pair<String, Int?> {
        val host: String
        var portText: String? = null
        if (hostPort.startsWith("[")) {
            val end = hostPort.indexOf(']')
            if (end < 0) throw InvalidUrlException("O domínio informado é inválido.")
            host = hostPort.substring(0, end + 1)
            val rest = hostPort.substring(end + 1)
            if (rest.isNotEmpty()) {
                if (!rest.startsWith(":")) throw InvalidUrlException("O domínio informado é inválido.")
                portText = rest.substring(1)
            }
        } else {
            val colon = hostPort.lastIndexOf(':')
            if (colon >= 0) {
                host = hostPort.substring(0, colon)
                portText = hostPort.substring(colon + 1)
            } else {
                host = hostPort
            }
        }
        val port = when {
            portText.isNullOrEmpty() -> null
            portText.all { it.isDigit() } && portText.length <= 5 && portText.toInt() in 0..65535 -> portText.toInt()
            else -> throw InvalidUrlException("A porta informada é inválida.")
        }
        return host.trimEnd('.') to port
    }
}
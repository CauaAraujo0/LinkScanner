package com.linkscanner.domain

import java.net.URLDecoder
import java.text.Normalizer

/** Lista de motivos sem códigos repetidos. */
internal class ReasonList {
    private val items = LinkedHashMap<String, SecurityReason>()
    fun add(reason: SecurityReason) {
        items.putIfAbsent(reason.code, reason)
    }

    fun toList(): List<SecurityReason> = items.values.toList()
}

/**
 * Heurísticas que não dependem de rede: formato do endereço, Unicode/Punycode, IP, TLD,
 * isca textual, imitação de marca e texto do link diferente do destino.
 */
class StaticLinkAnalyzer(private val brands: List<Brand> = BrandCatalog.default) {

    fun analyze(url: ParsedUrl): List<SecurityReason> {
        val reasons = ReasonList()
        val host = url.asciiHost
        val official = BrandCatalog.isOfficialHost(host, brands)
        val ip = isIpHost(host)

        checkUnicode(url, reasons)

        if (!url.isHttps) {
            reasons.add(
                SecurityReason(
                    "no-https", "A conexão não usa HTTPS: dados digitados podem ser interceptados.",
                    Severity.MEDIUM, 35,
                ),
            )
        }
        if (url.userInfo != null) {
            reasons.add(
                SecurityReason(
                    "userinfo",
                    "O endereço usa “@” para esconder o domínio verdadeiro (${url.asciiHost}).",
                    Severity.CRITICAL, 70,
                ),
            )
        }
        if (ip) {
            reasons.add(
                SecurityReason(
                    "ip-host", "O link aponta para um endereço IP em vez de um domínio com nome.",
                    Severity.HIGH, 50,
                ),
            )
        }
        if (host in SHORTENERS) {
            reasons.add(
                SecurityReason(
                    "shortener", "Link encurtado: o destino real estava escondido.",
                    Severity.LOW, 10,
                ),
            )
        }

        val labels = url.unicodeHost.split('.')
        if (!ip) {
            val tld = labels.last()
            if (tld in RISKY_TLDS) {
                reasons.add(
                    SecurityReason(
                        "risky-tld", "A terminação “.$tld” é muito usada em golpes e sites descartáveis.",
                        Severity.MEDIUM, 30,
                    ),
                )
            }
            if (labels.size > 4) {
                reasons.add(
                    SecurityReason(
                        "many-subdomains", "O endereço tem subdomínios demais, truque comum para parecer legítimo.",
                        Severity.MEDIUM, 25,
                    ),
                )
            }
        }

        if (!official) {
            val lureText = decode(url.unicodeHost + url.path + (url.query?.let { "?$it" } ?: ""))
            LURE_TERMS.find(lureText)?.let { m ->
                reasons.add(
                    SecurityReason(
                        "lure-language", "O endereço contém um termo típico de golpe: “${m.value.lowercase()}”.",
                        Severity.HIGH, 40,
                    ),
                )
            }
            if (!ip) checkBrands(url, labels, reasons)
        }

        checkVisibleText(url, reasons)
        return reasons.toList()
    }

    // ---------------------------------------------------------------- Unicode

    private fun checkUnicode(url: ParsedUrl, reasons: ReasonList) {
        val raw = url.rawHost
        if (raw.any { it.code > 127 }) {
            val nfc = Normalizer.normalize(raw, Normalizer.Form.NFC).lowercase()
            val nfkc = Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase()
            if (nfc != nfkc) {
                reasons.add(
                    SecurityReason(
                        "unicode-confusable",
                        "O domínio usa caracteres Unicode que imitam letras comuns (ex.: letras de largura total).",
                        Severity.CRITICAL, 90, confirmsFraud = true,
                    ),
                )
            }
        }
        if (url.asciiHost.split('.').none { it.startsWith("xn--") }) return

        val uniLabels = url.unicodeHost.split('.')
        when {
            uniLabels.any { it.startsWith("xn--") } -> reasons.add(
                SecurityReason(
                    "punycode", "O domínio usa codificação Punycode inválida ou ofuscada.",
                    Severity.HIGH, 55,
                ),
            )

            uniLabels.any { scriptsOf(it).size > 1 } -> reasons.add(
                SecurityReason(
                    "mixed-script",
                    "O domínio mistura alfabetos diferentes (ex.: letras cirílicas com latinas) para imitar outro site.",
                    Severity.CRITICAL, 90, confirmsFraud = true,
                ),
            )

            uniLabels.all { label -> scriptsOf(label).all { it == Character.UnicodeScript.LATIN } } -> reasons.add(
                SecurityReason(
                    "internationalized-domain", "O domínio contém letras acentuadas (internacionalizado).",
                    Severity.LOW, 10,
                ),
            )

            else -> reasons.add(
                SecurityReason(
                    "punycode",
                    "O domínio usa outro alfabeto (Punycode), técnica comum para imitar sites conhecidos.",
                    Severity.HIGH, 55,
                ),
            )
        }
    }

    private fun scriptsOf(label: String): Set<Character.UnicodeScript> =
        label.codePoints().toArray()
            .filter { Character.isLetter(it) }
            .map { Character.UnicodeScript.of(it) }
            .filter {
                it != Character.UnicodeScript.COMMON &&
                    it != Character.UnicodeScript.INHERITED &&
                    it != Character.UnicodeScript.UNKNOWN
            }
            .toSet()

    // ----------------------------------------------------------------- Marcas

    private enum class Kind { IN_DOMAIN, LOOKALIKE, TYPOSQUAT, TYPOSQUAT_CONFIRMED }

    private fun checkBrands(url: ParsedUrl, labels: List<String>, reasons: ReasonList) {
        val host = url.asciiHost
        // O último rótulo é o TLD; não é comparado com marcas.
        val candidatesLabels = labels.dropLast(1)

        for (brand in brands) {
            if (BrandCatalog.isOfficial(host, brand.officialDomains)) continue

            // Ex.: nubank.com.br.golpe.xyz — o domínio oficial aparece, mas não é o domínio real.
            // A comparação é por rótulos inteiros: "pineapple.com" não contém "apple.com".
            val dotted = ".$host."
            if (brand.officialDomains.any { dotted.contains(".$it.") }) {
                reasons.add(
                    SecurityReason(
                        "brand-spoof-subdomain-${brand.name}",
                        "O endereço contém o domínio oficial de “${brand.name}” apenas como enfeite; o site real é ${url.asciiHost}.",
                        Severity.CRITICAL, 70,
                    ),
                )
            }

            val kind = candidatesLabels.mapNotNull { evaluate(brand, it) }.maxOrNull() ?: continue
            reasons.add(
                when (kind) {
                    Kind.TYPOSQUAT_CONFIRMED -> SecurityReason(
                        "brand-typosquatting-${brand.name}",
                        "O endereço imita a marca “${brand.name}” trocando letras por símbolos parecidos (typosquatting).",
                        Severity.CRITICAL, 80, confirmsFraud = true,
                    )

                    Kind.TYPOSQUAT -> SecurityReason(
                        "brand-typosquatting-${brand.name}",
                        "O endereço é quase idêntico ao da marca “${brand.name}”, com pequenas diferenças (typosquatting).",
                        Severity.CRITICAL, 75,
                    )

                    Kind.LOOKALIKE -> SecurityReason(
                        "brand-lookalike-${brand.name}",
                        "O endereço lembra a marca “${brand.name}”, mas não é um domínio oficial dela.",
                        Severity.MEDIUM, 50,
                    )

                    Kind.IN_DOMAIN -> SecurityReason(
                        "brand-in-domain-${brand.name}",
                        "O nome “${brand.name}” aparece no endereço, mas o domínio não pertence à marca.",
                        Severity.MEDIUM, 40,
                    )
                },
            )
        }
    }

    /** Avalia um rótulo (e cada pedaço separado por hífen) contra uma marca. */
    private fun evaluate(brand: Brand, label: String): Kind? {
        val candidates = if ('-' in label) listOf(label) + label.split('-').filter { it.isNotEmpty() } else listOf(label)
        var best: Kind? = null
        for (c in candidates) {
            val kind = evaluateCandidate(brand, c) ?: continue
            if (best == null || kind > best) best = kind
        }
        return best
    }

    private fun evaluateCandidate(brand: Brand, c: String): Kind? {
        val name = brand.name
        if (c == name) return Kind.IN_DOMAIN

        val skeletons = Similarity.skeletons(c)
        // Só difere do nome da marca por acento, símbolo parecido, homóglifo ou hífen.
        if (skeletons.any { it == name }) return Kind.TYPOSQUAT_CONFIRMED

        if (skeletons.none { it.length >= 4 }) return null
        val distance = skeletons.minOf { Similarity.levenshtein(it, name) }
        val threshold = if (name.length > 7) 2 else 1
        if (distance in 1..threshold) {
            // Marcas curtas (apple, caixa, itau) têm vizinhos legítimos: só "similaridade leve".
            return if (name.length >= 6) Kind.TYPOSQUAT else Kind.LOOKALIKE
        }
        if (name.length >= 6 && c.length > name.length && skeletons.any { it.contains(name) }) return Kind.IN_DOMAIN
        return null
    }

    // ------------------------------------------------------- Texto do hiperlink

    private fun checkVisibleText(url: ParsedUrl, reasons: ReasonList) {
        val visible = url.visibleText ?: return
        val shown = VISIBLE_HOST.find(visible)?.groupValues?.get(1)?.lowercase() ?: return
        if (!sameSite(url.asciiHost, shown)) {
            reasons.add(
                SecurityReason(
                    "misleading-anchor",
                    "O texto do link mostra “$shown”, mas ele leva para ${url.asciiHost}.",
                    Severity.CRITICAL, 85, confirmsFraud = true,
                ),
            )
        }
    }

    private fun sameSite(a: String, b: String): Boolean =
        a == b || a.endsWith(".$b") || b.endsWith(".$a")

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: IllegalArgumentException) {
        value
    }

    private fun isIpHost(host: String): Boolean =
        host.startsWith("[") || IPV4.matches(host) || NUMERIC_HOST.matches(host)

    companion object {
        private val IPV4 = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
        private val NUMERIC_HOST = Regex("""^(\d+|0x[0-9a-f]+)$""", RegexOption.IGNORE_CASE)
        private val VISIBLE_HOST = Regex("""(?:https?://)?((?:[a-z\d-]+\.)+[a-z]{2,})""", RegexOption.IGNORE_CASE)

        private val LURE_TERMS = Regex(
            "(?<![a-z])(free[-_ ]?tickets?|gr[aá]tis|pr[eê]mio|urgente|bloquead[ao]|atualiz[ae]|confirme|ganhe|" +
                "gift|b[oô]nus|pix|login[-_ ]?seguro|verify[-_ ]?account|suspens[ao])(?![a-z])",
            RegexOption.IGNORE_CASE,
        )

        val SHORTENERS = setOf(
            "bit.ly", "tinyurl.com", "t.co", "cutt.ly", "is.gd", "rebrand.ly", "shorturl.at", "goo.gl",
            "ow.ly", "buff.ly", "tiny.cc", "rb.gy", "t.ly", "encurtador.com.br",
        )

        private val RISKY_TLDS = setOf(
            "zip", "mov", "xyz", "top", "click", "country", "gq", "tk", "ml", "cf", "ga", "work", "support",
            "rest", "fit", "link", "icu", "cam", "monster",
        )
    }
}

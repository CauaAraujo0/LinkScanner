package com.linkscanner.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class StaticLinkAnalyzerTest {

    private val analyzer = StaticLinkAnalyzer()

    private fun reasons(input: String) = analyzer.analyze(LinkParser.parse(input))
    private fun codes(input: String) = reasons(input).map { it.code }

    // ------------------------------------------------------------ sem alertas

    @Test fun officialHttpsLinkHasNoReasons() {
        assertEquals(emptyList<String>(), codes("https://www.nubank.com.br/"))
    }

    @Test fun officialDomainMayContainBrandPathWithoutLure() {
        assertEquals(emptyList<String>(), codes("https://nubank.com.br/pix"))
    }

    @Test fun unrelatedWordsContainingBrandFragmentsAreNotFlagged() {
        assertEquals(emptyList<String>(), codes("https://pineapple.com"))
        assertEquals(emptyList<String>(), codes("https://governo.com"))
    }

    @Test fun accentedLatinDomainIsOnlyInformational() {
        assertEquals(listOf("internationalized-domain"), codes("https://ação.com.br"))
    }

    // ---------------------------------------------------------- sinais simples

    @Test fun flagsMissingHttps() = assertTrue("no-https" in codes("http://exemplo.com.br"))

    @Test fun flagsUserInfoTrick() = assertTrue("userinfo" in codes("https://nubank.com.br@evil.com/"))

    @Test fun flagsIpHost() {
        assertTrue("ip-host" in codes("http://192.168.0.1/login"))
        assertTrue("ip-host" in codes("http://3232235777/"))
    }

    @Test fun flagsRiskyTld() = assertTrue("risky-tld" in codes("https://exemplo.xyz"))

    @Test fun flagsLureLanguage() = assertTrue("lure-language" in codes("https://exemplo.com/premio-gratis"))

    // ------------------------------------------------------------------ Unicode

    @Test fun mixedScriptConfirmsFraud() {
        val r = reasons("https://\u0430pple.com") // 'а' cirílico + "pple"
        assertTrue(r.any { it.code == "mixed-script" && it.confirmsFraud })
    }

    @Test fun fullCyrillicLookalikeIsTyposquattingAndPunycode() {
        val r = reasons("https://\u0430\u0440\u0440\u04CF\u0435.com") // "apple" todo em cirílico
        assertTrue(r.any { it.code == "punycode" })
        assertTrue(r.any { it.code == "brand-typosquatting-apple" && it.confirmsFraud })
    }

    @Test fun fullwidthLettersAreConfusable() {
        val r = reasons("https://\uFF47\uFF4F\uFF4F\uFF47\uFF4C\uFF45.com")
        assertTrue(r.any { it.code == "unicode-confusable" && it.confirmsFraud })
    }

    // -------------------------------------------------------------------- marcas

    @Test fun digitSubstitutionIsConfirmedTyposquatting() {
        val r = reasons("https://paypa1.com")
        assertTrue(r.any { it.code == "brand-typosquatting-paypal" && it.confirmsFraud })
    }

    @Test fun oneLetterOffLongBrandIsStrongTyposquatting() {
        val r = reasons("https://paypall.com").first { it.code == "brand-typosquatting-paypal" }
        assertEquals(75, r.points)
        assertFalse(r.confirmsFraud)
    }

    @Test fun brandNameInsideForeignDomain() {
        assertTrue("brand-in-domain-itau" in codes("https://itau-seguro.com"))
    }

    @Test fun officialDomainUsedAsDecoration() {
        assertTrue("brand-spoof-subdomain-nubank" in codes("https://nubank.com.br.evil.xyz"))
    }

    // ---------------------------------------------------------- texto do hiperlink

    @Test fun anchorTextDifferentFromTarget() {
        val r = reasons("""<a href="http://evil.com">www.itau.com.br</a>""")
        assertTrue(r.any { it.code == "misleading-anchor" && it.confirmsFraud })
    }

    @Test fun anchorTextMatchingTargetIsFine() {
        assertFalse("misleading-anchor" in codes("""<a href="https://itau.com.br/x">www.itau.com.br</a>"""))
    }

    // -------------------------------------------------------------------- parser

    @Test fun extractsLinkFromSharedText() {
        val p = LinkParser.parse("olha isso https://exemplo.com/x, gente")
        assertEquals("exemplo.com", p.asciiHost)
        assertEquals("/x", p.path)
    }

    @Test fun bareDomainDefaultsToHttps() = assertEquals("https", LinkParser.parse("exemplo.com.br").scheme)

    @Test fun parsesPortQueryAndDropsFragment() {
        val p = LinkParser.parse("https://exemplo.com:8443/a?b=1#frag")
        assertEquals(8443, p.port)
        assertEquals("https://exemplo.com:8443/a?b=1", p.normalized)
    }

    @Test fun invalidInputsThrow() {
        listOf("", "javascript:alert(1)", "ftp://x.com", "https://", "mailto:a@b.com").forEach {
            try {
                LinkParser.parse(it)
                fail("Deveria rejeitar: '$it'")
            } catch (e: InvalidUrlException) {
                assertNotNull(e.message)
            }
        }
    }
}

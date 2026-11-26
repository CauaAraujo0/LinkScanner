package com.linkscanner.domain

import java.text.Normalizer

internal object Similarity {

    /** Letras cirílicas/gregas visualmente idênticas a letras latinas. */
    private val CONFUSABLES: Map<Char, Char> = mapOf(
        '\u0430' to 'a', // а cirílico
        '\u0435' to 'e', // е
        '\u043E' to 'o', // о
        '\u0440' to 'p', // р
        '\u0441' to 'c', // с
        '\u0443' to 'y', // у
        '\u0445' to 'x', // х
        '\u0456' to 'i', // і
        '\u0458' to 'j', // ј
        '\u04CF' to 'l', // ӏ
        '\u0455' to 's', // ѕ
        '\u0501' to 'd', // ԁ
        '\u04BB' to 'h', // һ
        '\u051B' to 'q', // ԛ
        '\u051D' to 'w', // ԝ
        '\u03BF' to 'o', // ο grego
        '\u03B1' to 'a', // α
        '\u03BD' to 'v', // ν
        '\u03C1' to 'p', // ρ
        '\u03B9' to 'i', // ι
        '\u03BA' to 'k', // κ
        '\u03C5' to 'u', // υ
        '\u0261' to 'g', // ɡ
    )

    private val LEET: Map<Char, Char> = mapOf(
        '0' to 'o', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't',
        '$' to 's', '@' to 'a', '!' to 'l', '|' to 'l',
    )

    /**
     * Forma "esqueleto" de um texto: sem acentos, com homóglifos e leetspeak convertidos
     * para letras latinas e somente a-z. O dígito 1 é ambíguo (i ou l), por isso há duas variantes.
     */
    fun skeletons(value: String): List<String> =
        listOf(skeleton(value, oneAs = 'l'), skeleton(value, oneAs = 'i')).distinct()

    private fun skeleton(value: String, oneAs: Char): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFKD).lowercase()
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue
            val mapped = CONFUSABLES[ch] ?: if (ch == '1') oneAs else LEET[ch] ?: ch
            sb.append(mapped)
        }
        return sb.toString()
            .replace("rn", "m")
            .replace("vv", "w")
            .filter { it in 'a'..'z' }
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1, previous[j - 1] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }
}

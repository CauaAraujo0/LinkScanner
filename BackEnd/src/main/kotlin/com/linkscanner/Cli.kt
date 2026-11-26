package com.linkscanner

import com.linkscanner.data.LinkscannerFactory
import com.linkscanner.domain.InvalidUrlException
import com.linkscanner.domain.LinkParser
import com.linkscanner.domain.ScanResult
import com.linkscanner.domain.SecurityStatus
import com.linkscanner.domain.StaticLinkAnalyzer
import kotlinx.coroutines.runBlocking
import kotlin.system.exitProcess

/**
 * Teste manual pelo terminal.
 *
 *   ./gradlew run --args="https://google.com https://bit.ly/exemplo"      análise completa (usa a internet)
 *   ./gradlew run --args="--offline https://paypa1.com"                   só heurísticas, sem internet
 *
 * A análise completa lê a chave do Safe Browsing da variável de ambiente SAFE_BROWSING_API_KEY.
 * Sem a chave, nenhum link pode ser classificado como Confiável (reputação não consultada).
 */
fun main(args: Array<String>) {
    val offline = "--offline" in args
    val inputs = args.filterNot { it.startsWith("--") }
    if (inputs.isEmpty()) {
        println("Uso: ./gradlew run --args=\"https://exemplo.com outro-link.com\"")
        println("     ./gradlew run --args=\"--offline https://exemplo.com\"   (sem internet)")
        return
    }
    if (offline) staticOnly(inputs) else full(inputs)
    exitProcess(0) // encerra as threads de rede do OkHttp
}

private fun staticOnly(inputs: List<String>) {
    val analyzer = StaticLinkAnalyzer()
    for (input in inputs) {
        println("\n> $input")
        try {
            val parsed = LinkParser.parse(input)
            val reasons = analyzer.analyze(parsed).sortedByDescending { it.points }
            println("  domínio: ${parsed.asciiHost}")
            if (reasons.isEmpty()) println("  nenhum sinal de alerta estático")
            reasons.forEach { println("  [${it.severity}] +${it.points}  ${it.message}") }
            println("  pontuação estática: ${reasons.sumOf { it.points }.coerceAtMost(100)}")
        } catch (e: InvalidUrlException) {
            println("  entrada inválida: ${e.message}")
        }
    }
    println("\n(Somente heurísticas offline: DNS, TLS, redirecionamentos e Safe Browsing ficam de fora.)")
}

private fun full(inputs: List<String>) = runBlocking {
    val key = System.getenv("SAFE_BROWSING_API_KEY").orEmpty()
    if (key.isBlank()) {
        println("AVISO: SAFE_BROWSING_API_KEY não definida. Sem a reputação do Google nenhum link será Confiável.")
    }
    val classifier = LinkscannerFactory.create(apiKey = { key })

    for (input in inputs) {
        println("\n> $input")
        val started = System.nanoTime()
        try {
            val result = classifier.classify(input)
            printResult(result, (System.nanoTime() - started) / 1_000_000)
        } catch (e: InvalidUrlException) {
            println("  entrada inválida: ${e.message}")
        }
    }
}

private fun printResult(r: ScanResult, elapsedMs: Long) {
    val label = when (r.status) {
        SecurityStatus.TRUSTED -> "CONFIÁVEL"
        SecurityStatus.SUSPICIOUS -> "SUSPEITO"
        SecurityStatus.FRAUD -> "FRAUDE"
    }
    println("  Status: $label  (pontuação ${r.riskScore}, risco ${r.riskLevel})")
    if (r.finalUrl != r.originalUrl) println("  Destino final: ${r.finalUrl}")
    if (r.redirectChain.size > 1) println("  Caminho: ${r.redirectChain.joinToString(" -> ")}")
    val v = r.verification
    println(
        "  Verificações: DNS=${flag(v.dnsResolved)}  TLS=${flag(v.tlsValid)}  " +
            "SafeBrowsing=${if (v.threatDatabaseChecked) "consultado" else "indisponível"}  " +
            "redirecionamentos=${v.redirects}",
    )
    if (r.reasons.isEmpty()) println("  Motivos: nenhum")
    r.reasons.forEach { println("  [${it.severity}] +${it.points}  ${it.message}") }
    println("  Tempo: $elapsedMs ms" + if (elapsedMs > 2000) "  (acima da meta de 2 s do RNF02)" else "")
}

private fun flag(value: Boolean?) = when (value) {
    true -> "ok"
    false -> "problema"
    null -> "?"
}

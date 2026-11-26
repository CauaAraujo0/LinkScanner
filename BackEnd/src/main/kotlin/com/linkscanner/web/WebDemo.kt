package com.linkscanner.web

import com.linkscanner.data.LinkscannerFactory
import com.linkscanner.domain.InvalidUrlException
import com.linkscanner.domain.ScanResult
import com.linkscanner.domain.SecurityStatus
import com.linkscanner.domain.UrlClassifier
import kotlinx.coroutines.runBlocking
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Executors

private const val MAX_REQUEST_BYTES = 8 * 1024
private const val MAX_URL_LENGTH = 2048
private const val DEFAULT_PORT = 8080

fun main() {
    val port = System.getenv("LINKSCANNER_WEB_PORT")?.toIntOrNull() ?: DEFAULT_PORT
    require(port in 1..65535) { "LINKSCANNER_WEB_PORT deve estar entre 1 e 65535." }

    val csrfToken = newCsrfToken()
    val apiKey = System.getenv("SAFE_BROWSING_API_KEY").orEmpty()
    val classifier = LinkscannerFactory.create(apiKey = { apiKey })

    // A demonstração é intencionalmente local. Não altere para 0.0.0.0 sem
    // implementar controles adicionais contra SSRF, abuso e acesso não autorizado.
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", port), 0)
    val requestExecutor = Executors.newFixedThreadPool(4)
    server.executor = requestExecutor
    server.createContext("/") { exchange ->
        when (exchange.requestURI.path) {
            "/" -> handleHome(exchange, csrfToken)
            "/analisar" -> handleAnalysis(exchange, csrfToken, classifier)
            else -> respond(exchange, 404, errorPage("Página não encontrada."))
        }
    }
    Runtime.getRuntime().addShutdownHook(Thread {
        server.stop(1)
        requestExecutor.shutdown()
    })
    server.start()

    println("LinkScanner Web disponível em http://127.0.0.1:" + port)
    if (apiKey.isBlank()) {
        println("Aviso: SAFE_BROWSING_API_KEY não definida; a consulta de reputação ficará indisponível.")
    }
}

private fun handleHome(exchange: HttpExchange, csrfToken: String) {
    if (exchange.requestMethod != "GET") {
        exchange.responseHeaders.set("Allow", "GET")
        respond(exchange, 405, errorPage("Método não permitido."))
        return
    }
    respond(exchange, 200, homePage(csrfToken))
}

private fun handleAnalysis(exchange: HttpExchange, csrfToken: String, classifier: UrlClassifier) {
    if (exchange.requestMethod != "POST") {
        exchange.responseHeaders.set("Allow", "POST")
        respond(exchange, 405, errorPage("Método não permitido."))
        return
    }

    val contentType = exchange.requestHeaders.getFirst("Content-Type").orEmpty()
    if (!contentType.substringBefore(';').trim().equals("application/x-www-form-urlencoded", ignoreCase = true)) {
        respond(exchange, 415, errorPage("Formato de envio não suportado."))
        return
    }

    val body = try {
        exchange.requestBody.use { it.readNBytes(MAX_REQUEST_BYTES + 1) }
    } catch (_: Exception) {
        respond(exchange, 400, errorPage("Não foi possível ler a solicitação."))
        return
    }
    if (body.size > MAX_REQUEST_BYTES) {
        respond(exchange, 413, errorPage("A solicitação é muito grande."))
        return
    }

    val fields = try {
        parseForm(body.toString(StandardCharsets.UTF_8))
    } catch (_: IllegalArgumentException) {
        respond(exchange, 400, errorPage("Os dados enviados são inválidos."))
        return
    }

    if (!constantTimeEquals(csrfToken, fields["token"].orEmpty())) {
        respond(exchange, 403, errorPage("A sessão do formulário expirou. Atualize a página e tente novamente."))
        return
    }

    val url = fields["url"].orEmpty().trim()
    if (url.isEmpty()) {
        respond(exchange, 400, homePage(csrfToken, "Informe um endereço para analisar."))
        return
    }
    if (url.length > MAX_URL_LENGTH) {
        respond(exchange, 400, homePage(csrfToken, "O endereço deve ter no máximo " + MAX_URL_LENGTH + " caracteres.", url.take(MAX_URL_LENGTH)))
        return
    }

    val startedAt = System.nanoTime()
    try {
        val result = runBlocking { classifier.classify(url) }
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
        respond(exchange, 200, resultPage(url, result, elapsedMs))
    } catch (e: InvalidUrlException) {
        respond(exchange, 400, homePage(csrfToken, e.message ?: "O endereço informado é inválido.", url))
    } catch (_: Exception) {
        respond(exchange, 500, homePage(csrfToken, "Não foi possível concluir a análise. Tente novamente.", url))
    }
}

private fun parseForm(body: String): Map<String, String> {
    val fields = linkedMapOf<String, String>()
    if (body.isEmpty()) return fields
    for (part in body.split('&')) {
        if (part.isEmpty()) continue
        val separator = part.indexOf('=')
        val rawKey = if (separator >= 0) part.substring(0, separator) else part
        val rawValue = if (separator >= 0) part.substring(separator + 1) else ""
        val key = URLDecoder.decode(rawKey, StandardCharsets.UTF_8)
        val value = URLDecoder.decode(rawValue, StandardCharsets.UTF_8)
        if (key in fields) throw IllegalArgumentException("Campo duplicado.")
        fields[key] = value
    }
    return fields
}

private fun constantTimeEquals(expected: String, actual: String): Boolean =
    MessageDigest.isEqual(expected.toByteArray(StandardCharsets.UTF_8), actual.toByteArray(StandardCharsets.UTF_8))

private fun newCsrfToken(): String {
    val bytes = ByteArray(32)
    SecureRandom().nextBytes(bytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

private fun homePage(token: String, error: String? = null, value: String = ""): String = page(
    title = "Analisar link",
    content = buildString {
        append("<section class=\"panel\">")
        append("<p class=\"eyebrow\">PROTEÇÃO CONTRA LINKS SUSPEITOS</p>")
        append("<h2>Descubra para onde um link leva</h2>")
        append("<p class=\"muted\">Cole um endereço para verificar sinais de phishing, imitação de domínios e outros riscos.</p>")
        if (error != null) append("<p class=\"notice error\">" + escapeHtml(error) + "</p>")
        append("<form method=\"post\" action=\"/analisar\">")
        append("<input type=\"hidden\" name=\"token\" value=\"" + escapeHtml(token) + "\">")
        append("<label for=\"url\">Endereço (URL)</label>")
        append("<input id=\"url\" name=\"url\" type=\"text\" maxlength=\"" + MAX_URL_LENGTH + "\" ")
        append("placeholder=\"https://exemplo.com\" value=\"" + escapeHtml(value) + "\" required>")
        append("<button type=\"submit\">Analisar link</button>")
        append("</form>")
        append("<p class=\"hint\">A análise completa depende de conexão com a internet. Sem chave do Google Safe Browsing, a verificação de reputação fica indisponível.</p>")
        append("</section>")
        append("<p class=\"footnote\">Demonstração acadêmica local. O resultado é uma avaliação automatizada, não uma garantia absoluta de segurança.</p>")
    },
)

private fun resultPage(submittedUrl: String, result: ScanResult, elapsedMs: Long): String {
    val (label, cssClass, description) = when (result.status) {
        SecurityStatus.TRUSTED -> Triple("Confiável", "trusted", "As verificações disponíveis não identificaram sinais relevantes de ameaça.")
        SecurityStatus.SUSPICIOUS -> Triple("Suspeito", "suspicious", "Foram encontrados sinais de risco ou não foi possível concluir todas as verificações.")
        SecurityStatus.FRAUD -> Triple("Fraude", "fraud", "Foram encontrados sinais fortes ou confirmação de ameaça.")
    }

    return page(
        title = "Resultado da análise",
        content = buildString {
            append("<section class=\"panel result\">")
            append("<p class=\"eyebrow\">RESULTADO DA ANÁLISE</p>")
            append("<div class=\"verdict " + cssClass + "\">" + escapeHtml(label) + "</div>")
            append("<p>" + escapeHtml(description) + "</p>")
            append("<div class=\"score\"><strong>" + result.riskScore + "/100</strong><span>Pontuação de risco · " + escapeHtml(result.riskLevel.name) + "</span></div>")
            append("<dl class=\"details\">")
            append("<dt>Domínio analisado</dt><dd>" + escapeHtml(result.hostname) + "</dd>")
            append("<dt>URL enviada</dt><dd class=\"url\">" + escapeHtml(submittedUrl) + "</dd>")
            append("<dt>Destino final</dt><dd class=\"url\">" + escapeHtml(result.finalUrl) + "</dd>")
            append("<dt>Redirecionamentos</dt><dd>" + result.verification.redirects + "</dd>")
            append("<dt>DNS</dt><dd>" + verificationLabel(result.verification.dnsResolved) + "</dd>")
            append("<dt>Certificado TLS</dt><dd>" + verificationLabel(result.verification.tlsValid) + "</dd>")
            append("<dt>Google Safe Browsing</dt><dd>" + (if (result.verification.threatDatabaseChecked) "Consulta concluída" else "Indisponível ou não consultado") + "</dd>")
            append("<dt>Tempo de análise</dt><dd>" + elapsedMs + " ms</dd>")
            append("</dl>")

            if (result.redirectChain.size > 1) {
                append("<h3>Caminho dos redirecionamentos</h3><ol class=\"chain\">")
                result.redirectChain.forEach { append("<li class=\"url\">" + escapeHtml(it) + "</li>") }
                append("</ol>")
            }

            append("<h3>Motivos identificados</h3>")
            if (result.reasons.isEmpty()) {
                append("<p class=\"muted\">Nenhum motivo de alerta foi identificado pelas verificações executadas.</p>")
            } else {
                append("<ul class=\"reasons\">")
                result.reasons.forEach { reason ->
                    append("<li><span class=\"severity\">" + escapeHtml(reason.severity.name) + "</span>")
                    append("<strong>+" + reason.points + "</strong> " + escapeHtml(reason.message) + "</li>")
                }
                append("</ul>")
            }
            append("<a class=\"back\" href=\"/\">Analisar outro link</a>")
            append("</section>")
            append("<p class=\"footnote\">Uma classificação Confiável não representa garantia absoluta. Links e sites podem mudar após a análise.</p>")
        },
    )
}

private fun verificationLabel(value: Boolean?): String = when (value) {
    true -> "Confirmado"
    false -> "Falha identificada"
    null -> "Não foi possível confirmar"
}

private fun errorPage(message: String): String = page(
    title = "Não foi possível continuar",
    content = "<section class=\"panel\"><p class=\"notice error\">" + escapeHtml(message) + "</p><a class=\"back\" href=\"/\">Voltar ao início</a></section>",
)

private fun page(title: String, content: String): String = """
    <!doctype html>
    <html lang="pt-BR">
    <head>
      <meta charset="utf-8">
      <meta name="viewport" content="width=device-width, initial-scale=1">
      <title>${escapeHtml(title)} · LinkScanner</title>
      <style>
        :root { color-scheme: light; font-family: system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; }
        * { box-sizing: border-box; }
        body { margin: 0; min-height: 100vh; background: #f3f6fb; color: #172033; }
        main { width: min(760px, calc(100% - 32px)); margin: 56px auto; }
        header { margin-bottom: 24px; }
        .brand { color: #2457c5; font-size: 14px; font-weight: 800; letter-spacing: .12em; }
        h1 { margin: 8px 0 0; font-size: clamp(28px, 5vw, 40px); }
        h2 { margin: 8px 0; font-size: 25px; }
        h3 { margin: 28px 0 12px; font-size: 17px; }
        p { line-height: 1.6; }
        .panel { background: white; border: 1px solid #e0e6f0; border-radius: 18px; padding: clamp(22px, 5vw, 36px); box-shadow: 0 12px 35px rgba(23, 32, 51, .06); }
        .eyebrow { color: #64748b; font-size: 11px; font-weight: 800; letter-spacing: .14em; }
        .muted, .hint, .footnote { color: #64748b; }
        label { display: block; margin: 24px 0 8px; font-weight: 700; }
        input { width: 100%; padding: 14px 15px; border: 1px solid #cbd5e1; border-radius: 10px; font: inherit; }
        input:focus { outline: 3px solid #bfdbfe; border-color: #3974df; }
        button { margin-top: 14px; padding: 13px 20px; border: 0; border-radius: 10px; background: #2457c5; color: white; font: inherit; font-weight: 750; cursor: pointer; }
        button:hover { background: #1946a8; }
        .hint, .footnote { font-size: 13px; }
        .notice { padding: 12px 14px; border-radius: 10px; }
        .error { background: #fff1f2; color: #9f1239; }
        .verdict { display: inline-block; margin: 8px 0; padding: 9px 15px; border-radius: 999px; font-weight: 800; }
        .trusted { background: #dcfce7; color: #166534; }
        .suspicious { background: #fef3c7; color: #92400e; }
        .fraud { background: #fee2e2; color: #991b1b; }
        .score { display: flex; align-items: baseline; gap: 12px; margin: 18px 0; }
        .score strong { font-size: 30px; }
        .score span { color: #64748b; font-size: 13px; }
        .details { display: grid; grid-template-columns: minmax(130px, 190px) 1fr; gap: 10px 16px; padding: 18px 0; border-top: 1px solid #e5eaf2; border-bottom: 1px solid #e5eaf2; }
        dt { color: #64748b; font-size: 14px; }
        dd { margin: 0; overflow-wrap: anywhere; font-size: 14px; }
        .url { overflow-wrap: anywhere; }
        .reasons, .chain { padding-left: 22px; }
        .reasons li, .chain li { margin: 12px 0; line-height: 1.5; }
        .severity { display: inline-block; margin-right: 7px; color: #64748b; font-size: 11px; font-weight: 800; }
        .reasons strong { margin-right: 5px; }
        .back { display: inline-block; margin-top: 24px; color: #2457c5; font-weight: 750; text-decoration: none; }
        .back:hover { text-decoration: underline; }
        .footnote { margin: 18px 4px; }
        @media (max-width: 520px) { main { margin: 28px auto; } .details { grid-template-columns: 1fr; gap: 4px; } dd { margin-bottom: 10px; } }
      </style>
    </head>
    <body>
      <main>
        <header><div class="brand">LINKSCANNER</div><h1>${escapeHtml(title)}</h1></header>
        $content
      </main>
    </body>
    </html>
""".trimIndent()

private fun escapeHtml(value: String): String = buildString(value.length) {
    value.forEach { char ->
        append(
            when (char) {
                '&' -> "&amp;"
                '<' -> "&lt;"
                '>' -> "&gt;"
                '"' -> "&quot;"
                39.toChar() -> "&#39;"
                else -> char.toString()
            },
        )
    }
}

private fun respond(exchange: HttpExchange, status: Int, html: String) {
    val bytes = html.toByteArray(StandardCharsets.UTF_8)
    exchange.responseHeaders.set("Content-Type", "text/html; charset=utf-8")
    exchange.responseHeaders.set("X-Content-Type-Options", "nosniff")
    exchange.responseHeaders.set("X-Frame-Options", "DENY")
    exchange.responseHeaders.set("Referrer-Policy", "no-referrer")
    exchange.responseHeaders.set(
        "Content-Security-Policy",
        "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'",
    )
    exchange.responseHeaders.set("Cache-Control", "no-store")
    exchange.sendResponseHeaders(status, bytes.size.toLong())
    exchange.responseBody.use { it.write(bytes) }
}

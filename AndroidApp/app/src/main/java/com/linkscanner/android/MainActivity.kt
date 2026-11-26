package com.linkscanner.android

import android.app.Activity
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.net.IDN
import java.net.URI
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val executor = Executors.newSingleThreadExecutor()
    private val preferences by lazy { getSharedPreferences("linkscanner_history", Context.MODE_PRIVATE) }

    private lateinit var urlInput: EditText
    private lateinit var analyzeButton: Button
    private lateinit var resultPanel: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var scoreText: TextView
    private lateinit var hostText: TextView
    private lateinit var reasonsText: TextView
    private lateinit var historyText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        urlInput = findViewById(R.id.urlInput)
        analyzeButton = findViewById(R.id.analyzeButton)
        resultPanel = findViewById(R.id.resultPanel)
        statusText = findViewById(R.id.statusText)
        scoreText = findViewById(R.id.scoreText)
        hostText = findViewById(R.id.hostText)
        reasonsText = findViewById(R.id.reasonsText)
        historyText = findViewById(R.id.historyText)

        renderHistory()
        analyzeButton.setOnClickListener { analyze() }
        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                analyze()
                true
            } else false
        }
    }

    private fun analyze() {
        val input = urlInput.text.toString().trim()
        if (input.isBlank()) {
            urlInput.error = "Digite um endereço para analisar."
            return
        }

        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(urlInput.windowToken, 0)
        analyzeButton.isEnabled = false
        analyzeButton.text = "Analisando..."

        executor.execute {
            val result = runCatching { OfflineUrlAnalyzer.analyze(input) }
            runOnUiThread {
                analyzeButton.isEnabled = true
                analyzeButton.text = "Analisar link"
                result.onSuccess { scan ->
                    resultPanel.visibility = android.view.View.VISIBLE
                    statusText.text = scan.status
                    statusText.setTextColor(if (scan.score >= 70) 0xFFB91C1C.toInt() else 0xFFB45309.toInt())
                    scoreText.text = "Pontuação de risco: ${scan.score}/100"
                    hostText.text = "Domínio: ${scan.host}"
                    reasonsText.text = scan.reasons.joinToString(separator = "\n") { "• $it" }
                    saveHistory("${scan.status} — ${scan.host} — ${scan.score}/100")
                    renderHistory()
                }.onFailure {
                    Toast.makeText(this, it.message ?: "Não foi possível analisar esse endereço.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun saveHistory(entry: String) {
        val old = preferences.getString("items", "").orEmpty()
            .split("\n").filter { it.isNotBlank() }
        val updated = (listOf(entry) + old).distinct().take(10)
        preferences.edit().putString("items", updated.joinToString("\n")).apply()
    }

    private fun renderHistory() {
        val items = preferences.getString("items", "").orEmpty()
        historyText.text = if (items.isBlank()) "Suas análises aparecerão aqui." else items
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}

private data class OfflineScan(
    val host: String,
    val score: Int,
    val status: String,
    val reasons: List<String>,
)

/**
 * Análise heurística local para a primeira versão.
 * Não acessa a internet e não substitui uma consulta de reputação.
 */
private object OfflineUrlAnalyzer {
    private val shorteners = setOf("bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly", "rb.gy")
    private val suspiciousWords = listOf("login", "verify", "secure", "account", "update", "password", "banking")

    fun analyze(raw: String): OfflineScan {
        val candidate = if ("://" in raw) raw else "https://$raw"
        val uri = try { URI(candidate) } catch (_: Exception) {
            throw IllegalArgumentException("O endereço informado não é uma URL válida.")
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme !in setOf("http", "https")) {
            throw IllegalArgumentException("Use um endereço HTTP ou HTTPS.")
        }
        val rawHost = uri.host ?: throw IllegalArgumentException("Não foi possível identificar o domínio. Confira o endereço.")
        val host = try { IDN.toASCII(rawHost).lowercase(Locale.ROOT) } catch (_: Exception) {
            throw IllegalArgumentException("O domínio informado não é válido.")
        }
        if (host.isBlank() || host.contains("..")) {
            throw IllegalArgumentException("O domínio informado não é válido.")
        }

        var score = 0
        val reasons = mutableListOf<String>()
        fun add(points: Int, message: String) {
            score = (score + points).coerceAtMost(100)
            reasons += message
        }

        if (scheme == "http") add(20, "O endereço utiliza HTTP em vez de HTTPS.")
        if (uri.userInfo != null) add(30, "O endereço contém credenciais antes do domínio, uma técnica que pode confundir o usuário.")
        if (host.startsWith("xn--") || host.split('.').any { it.startsWith("xn--") }) {
            add(25, "O domínio utiliza codificação internacional (Punycode); confira se não imita outro site.")
        }
        if (host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))) {
            add(25, "O endereço utiliza um IP diretamente em vez de um nome de domínio.")
        }
        if (host.count { it == '.' } >= 4) add(15, "O domínio possui muitos níveis de subdomínios.")
        if (host in shorteners) add(15, "O endereço usa um encurtador; o destino real não foi expandido nesta versão.")
        if (uri.port != -1 && uri.port !in setOf(80, 443)) add(10, "O endereço utiliza uma porta fora do padrão.")
        val lowerUrl = candidate.lowercase(Locale.ROOT)
        if (suspiciousWords.any { it in lowerUrl }) add(10, "O endereço contém termos frequentemente usados em páginas de autenticação; isso não prova fraude.")

        if (reasons.isEmpty()) reasons += "Nenhum dos indicadores locais implementados foi encontrado."
        reasons += "A reputação do endereço não foi consultada: Google Safe Browsing ainda não está integrado nesta versão."
        reasons += "DNS, certificado TLS e redirecionamentos não foram verificados nesta versão."

        val status = when {
            score >= 70 -> "Fraude"
            score >= 25 -> "Suspeito"
            else -> "Suspeito — análise incompleta"
        }
        return OfflineScan(host, score, status, reasons)
    }
}

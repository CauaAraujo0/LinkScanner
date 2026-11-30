package com.linkscanner.android

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Matrix
import android.content.res.ColorStateList
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.IDN
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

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
    private lateinit var detailsText: TextView
    private lateinit var historyText: TextView
    private lateinit var alertText: TextView
    private lateinit var pageSubtitle: TextView
    private var currentPage: String = "scanner"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<ImageView>(R.id.logoImage).apply {
            scaleType = ImageView.ScaleType.MATRIX
            post { imageMatrix = Matrix().apply { setScale(1.07f, 1.07f, width / 2f, height / 2f) } }
        }
        applyAppTheme()
        urlInput = findViewById(R.id.urlInput)
        analyzeButton = findViewById(R.id.analyzeButton)
        resultPanel = findViewById(R.id.resultPanel)
        statusText = findViewById(R.id.statusText)
        scoreText = findViewById(R.id.scoreText)
        hostText = findViewById(R.id.hostText)
        reasonsText = findViewById(R.id.reasonsText)
        detailsText = findViewById(R.id.detailsText)
        historyText = findViewById(R.id.historyText)
        alertText = findViewById(R.id.alertText)
        pageSubtitle = findViewById(R.id.pageSubtitle)

        findViewById<Button>(R.id.menuButton).setOnClickListener {
            if (currentPage == "menu") showPage("scanner") else showPage("menu")
        }
        findViewById<Button>(R.id.navScannerButton).setOnClickListener { showPage("scanner") }
        findViewById<Button>(R.id.navHistoryButton).setOnClickListener { showPage("history") }
        findViewById<Button>(R.id.navAlertsButton).setOnClickListener { showPage("alerts") }
        findViewById<Button>(R.id.navSettingsButton).setOnClickListener { showPage("settings") }
        findViewById<Button>(R.id.scanSharedButton).setOnClickListener {
            Toast.makeText(this, "Use Compartilhar em outro aplicativo e escolha LinkScanner para analisar um link.", Toast.LENGTH_LONG).show()
        }
        findViewById<Button>(R.id.protectionToggleButton).setOnClickListener {
            preferences.edit().putBoolean("protection", !preferences.getBoolean("protection", true)).apply()
            renderSettingsPage()
        }
        findViewById<Button>(R.id.agentToggleButton).setOnClickListener {
            preferences.edit().putBoolean("agent", !preferences.getBoolean("agent", true)).apply()
            renderSettingsPage()
        }
        findViewById<Button>(R.id.notificationsToggleButton).setOnClickListener {
            preferences.edit().putBoolean("notifications", !preferences.getBoolean("notifications", false)).apply()
            renderSettingsPage()
            if (preferences.getBoolean("notifications", false) && Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42)
            }
        }
        findViewById<Button>(R.id.helpPageButton).setOnClickListener { showHelp() }
        findViewById<Button>(R.id.darkModeButton).setOnClickListener {
            preferences.edit().putBoolean("dark_mode", !preferences.getBoolean("dark_mode", false))
                .putString("last_page", "settings").apply()
            recreate()
        }
        findViewById<Button>(R.id.floatingAgentButton).setOnClickListener {
            if (preferences.getBoolean("floating_agent", false)) {
                stopService(Intent(this, FloatingAgentService::class.java))
                preferences.edit().putBoolean("floating_agent", false).apply()
                renderSettingsPage()
            } else if (Settings.canDrawOverlays(this)) {
                startFloatingAgent()
            } else {
                val permissionIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(permissionIntent)
                Toast.makeText(this, "Ative a opção Permitir sobreposição sobre outros apps e volte ao LinkScanner.", Toast.LENGTH_LONG).show()
            }
        }
        renderHistory()
        renderAlerts()
        renderSettingsPage()
        showPage(when {
            intent.getBooleanExtra("force_home", false) -> "scanner"
            intent.getBooleanExtra("open_settings", false) -> "settings"
            else -> preferences.getString("last_page", "scanner") ?: "scanner"
        })
        analyzeButton.setOnClickListener { analyze() }
        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                analyze(); true
            } else false
        }
        createNotificationChannel()
        handleSharedText(intent)
        handleAgentScan(intent)
        if (intent.getBooleanExtra("request_agent_scan", false)) showAgentScanDialog()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::pageSubtitle.isInitialized) {
            when {
                intent.getBooleanExtra("force_home", false) -> showPage("scanner")
                intent.getBooleanExtra("open_settings", false) -> showPage("settings")
            }
        }

        handleSharedText(intent)
        handleAgentScan(intent)
        if (intent.getBooleanExtra("request_agent_scan", false)) showAgentScanDialog()
    }

    private fun showAgentScanDialog() {
        val input = EditText(this).apply {
            hint = "https://exemplo.com"
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setPadding(36, 24, 36, 24)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Escanear link")
            .setMessage("Cole o endereço que deseja verificar.")
            .setView(input)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Analisar", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val link = input.text.toString().trim()
                if (link.isBlank()) input.error = "Cole um link para continuar."
                else if (link.length > 2048) input.error = "O link deve ter no máximo 2.048 caracteres."
                else {
                    dialog.dismiss()
                    urlInput.setText(link)
                    urlInput.setSelection(urlInput.text.length)
                    showPage("scanner")
                    analyze()
                }
            }
        }
        dialog.show()
    }

    private fun handleAgentScan(source: Intent?) {
        val link = source?.getStringExtra("scan_url")?.trim().orEmpty()
        if (link.isBlank() || !::urlInput.isInitialized) return
        showPage("scanner")
        urlInput.setText(link)
        urlInput.setSelection(urlInput.text.length)
        analyze()
    }

    private fun handleSharedText(source: Intent?) {
        if (source?.action != Intent.ACTION_SEND || !preferences.getBoolean("agent", true)) return
        val shared = source.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (shared.isBlank()) return
        val extracted = UrlTextExtractor.extract(shared).firstOrNull()
        if (extracted != null) {
            urlInput.setText(extracted)
            Toast.makeText(this, "Link recebido. Confira o endereço e toque em Analisar link.", Toast.LENGTH_LONG).show()
        } else {
            urlInput.setText(shared.take(2048))
            Toast.makeText(this, "Texto recebido. Não encontrei um link reconhecível.", Toast.LENGTH_LONG).show()
        }
    }

    private fun analyze() {
        val input = urlInput.text.toString().trim()
        if (input.isBlank()) { urlInput.error = "Digite ou compartilhe um endereço para analisar."; return }
        if (input.length > 2048) { urlInput.error = "O endereço deve ter no máximo 2.048 caracteres."; return }
        val candidate = UrlTextExtractor.extract(input).firstOrNull() ?: input
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(urlInput.windowToken, 0)
        analyzeButton.isEnabled = false
        analyzeButton.text = "Analisando..."
        executor.execute {
            val result = runCatching { UrlAnalyzer.analyze(candidate, preferences.getBoolean("protection", true)) }
            runOnUiThread {
                analyzeButton.isEnabled = true
                analyzeButton.text = "Analisar link"
                result.onSuccess { scan ->
                    resultPanel.visibility = android.view.View.VISIBLE
                    statusText.text = scan.status
                    statusText.setTextColor(when (scan.category) {
                        "FRAUDE" -> 0xFFB91C1C.toInt()
                        "SUSPEITO" -> 0xFFB45309.toInt()
                        else -> 0xFF176661.toInt()
                    })
                    scoreText.text = "Pontuação de risco: ${scan.score}/100 • ${scan.riskLevel}"
                    hostText.text = "Domínio: ${scan.host}"
                    reasonsText.text = scan.reasons.joinToString("\n") { "• $it" }
                    detailsText.text = buildString {
                        append("URL normalizada: ${scan.normalized}\n")
                        append("Destino final: ${scan.finalUrl}\n")
                        append("Redirecionamentos verificados: ${scan.redirects}\n")
                        append("DNS: ${scan.dns}\nTLS: ${scan.tls}\n")
                        append("Idade do domínio: ${scan.domainAge}\n")
                        append("Reputação Safe Browsing: não consultada (chave de serviço não configurada no app).")
                    }
                    saveHistory("${scan.status} — ${scan.host} — ${scan.score}/100 — ${scan.normalized}")
                    renderHistory()
                    sendSecurityNotification(scan)
                }.onFailure {
                    Toast.makeText(this, it.message ?: "Não foi possível analisar esse endereço.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun saveHistory(entry: String) {
        val old = preferences.getString("items", "").orEmpty().split("\n").filter { it.isNotBlank() }
        val updated = (listOf(entry) + old).distinct().take(10)
        preferences.edit().putString("items", updated.joinToString("\n")).apply()
    }

    private fun renderHistory() {
        val items = preferences.getString("items", "").orEmpty().split("\\n").filter { it.isNotBlank() }
        historyText.text = if (items.isEmpty()) "Nenhuma análise realizada ainda. Acesse o Scanner de links para começar."
        else items.joinToString("\\n\\n") { "• $it" }
    }

    private fun renderAlerts() {
        val alerts = preferences.getString("items", "").orEmpty().split("\\n")
            .filter { it.isNotBlank() && (it.contains("Fraude", true) || it.contains("Suspeito", true)) }
        alertText.text = if (alerts.isEmpty()) "Nenhum alerta registrado até agora. Quando uma análise identificar um link suspeito ou fraude, ela aparecerá aqui."
        else alerts.joinToString("\\n\\n") { "⚠  $it" }
    }

    private fun renderSettingsPage() {
        val protection = preferences.getBoolean("protection", true)
        val agent = preferences.getBoolean("agent", true)
        val notifications = preferences.getBoolean("notifications", false)
        findViewById<Button>(R.id.protectionToggleButton).text =
            "Verificações locais: " + if (protection) "ativadas" else "desativadas"
        findViewById<Button>(R.id.agentToggleButton).text =
            "LinKiller: " + if (agent) "ativado" else "desativado"
        findViewById<Button>(R.id.notificationsToggleButton).text =
            "Notificações: " + if (notifications) "ativadas" else "desativadas"
        findViewById<Button>(R.id.darkModeButton).text =
            "Modo escuro: " + if (preferences.getBoolean("dark_mode", false)) "ativado" else "desativado"
        val floating = preferences.getBoolean("floating_agent", false) && Settings.canDrawOverlays(this)
        findViewById<Button>(R.id.floatingAgentButton).text =
            "Agente flutuante: " + if (floating) "ativado" else "desativado"
    }

    override fun onResume() {
        super.onResume()
        if (::pageSubtitle.isInitialized) {
            if (preferences.getBoolean("floating_agent", false) && Settings.canDrawOverlays(this)) {
                startFloatingAgent()
            }
            renderSettingsPage()
        }
    }

    private fun startFloatingAgent() {
        if (!Settings.canDrawOverlays(this)) return
        preferences.edit().putBoolean("floating_agent", true).apply()
        val serviceIntent = Intent(this, FloatingAgentService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent)
        else startService(serviceIntent)
        renderSettingsPage()
        Toast.makeText(this, "Agente flutuante ativado. Ele pode ser usado sobre outros aplicativos.", Toast.LENGTH_SHORT).show()
    }

    private fun applyAppTheme() {
        val dark = getSharedPreferences("linkscanner_history", Context.MODE_PRIVATE)
            .getBoolean("dark_mode", false)
        val background = if (dark) Color.rgb(18, 28, 34) else Color.rgb(244, 248, 248)
        val surface = if (dark) Color.rgb(35, 48, 56) else Color.WHITE
        val raisedSurface = if (dark) Color.rgb(43, 58, 67) else Color.rgb(230, 243, 242)
        val primaryText = if (dark) Color.rgb(235, 242, 245) else Color.rgb(23, 52, 61)
        val secondaryText = if (dark) Color.rgb(174, 191, 198) else Color.rgb(41, 70, 77)
        val root = findViewById<View>(android.R.id.content)
        root.setBackgroundColor(background)

        fun paint(view: View) {
            // Pinta todos os contêineres para não deixar áreas brancas herdadas do XML.
            if (view is ViewGroup) view.setBackgroundColor(background)
            when (view.id) {
                R.id.resultPanel, R.id.historyText, R.id.alertText ->
                    view.setBackgroundColor(surface)
                R.id.pageSubtitle, R.id.menuButton ->
                    view.setBackgroundColor(raisedSurface)
            }

            if (view is EditText) {
                view.setTextColor(primaryText)
                view.setHintTextColor(if (dark) Color.rgb(155, 172, 180) else Color.rgb(113, 132, 135))
                view.setBackgroundColor(surface)
                view.backgroundTintList = ColorStateList.valueOf(
                    if (dark) Color.rgb(91, 174, 168) else Color.rgb(77, 170, 165)
                )
            } else if (view is Button) {
                val primary = view.id == R.id.analyzeButton || view.id == R.id.navScannerButton
                val headerButton = view.id == R.id.menuButton
                view.backgroundTintList = ColorStateList.valueOf(
                    when {
                        primary -> Color.rgb(8, 125, 120)
                        headerButton -> raisedSurface
                        dark -> Color.rgb(48, 65, 74)
                        else -> Color.WHITE
                    }
                )
                view.setTextColor(if (primary) Color.WHITE
                    else if (dark) primaryText else Color.rgb(23, 102, 97))
            } else if (view is TextView) {
                view.setTextColor(if (view.id == R.id.pageSubtitle) secondaryText
                    else if (dark) primaryText else secondaryText)
                // Cartões informativos e avisos também acompanham o tema.
                if (view.background != null && view.id != R.id.statusText) {
                    view.setBackgroundColor(surface)
                }
            }

            if (view is ViewGroup) {
                for (i in 0 until view.childCount) paint(view.getChildAt(i))
            }
        }
        paint(root)
        // O cabeçalho é uma superfície própria, não deve ficar com a cor do fundo geral.
        val titleColumn = root.findViewById<View>(R.id.pageSubtitle)?.parent as? View
        val header = titleColumn?.parent as? View
        header?.setBackgroundColor(surface)
        titleColumn?.setBackgroundColor(surface)
    }

    private fun showPage(page: String) {
        currentPage = page
        preferences.edit().putString("last_page", page).apply()
        val pages = mapOf(
            "menu" to R.id.menuPage,
            "scanner" to R.id.scannerPage,
            "history" to R.id.historyPage,
            "alerts" to R.id.alertsPage,
            "settings" to R.id.settingsPage
        )
        pages.forEach { (name, id) ->
            findViewById<LinearLayout>(id).visibility =
                if (name == page) android.view.View.VISIBLE else android.view.View.GONE
        }
        pageSubtitle.text = when (page) {
            "menu" -> "Navegação"
            "history" -> "Suas verificações recentes"
            "alerts" -> "Avisos de segurança"
            "settings" -> "Preferências do aplicativo"
            else -> "Proteção contra links suspeitos"
        }
        if (page == "history") renderHistory()
        if (page == "alerts") renderAlerts()
        if (page == "settings") renderSettingsPage()
        findViewById<android.widget.ScrollView>(R.id.pageScroll).scrollTo(0, 0)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (currentPage != "scanner") showPage("scanner") else super.onBackPressed()
    }

    private fun showHelp() {
        AlertDialog.Builder(this)
            .setTitle("Central de ajuda")
            .setMessage(
                "Como identificar links perigosos:\n\n" +
                "• Confira o domínio letra por letra; criminosos podem trocar caracteres ou usar nomes parecidos com marcas conhecidas.\n\n" +
                "• HTTPS protege a conexão, mas não garante que o site seja legítimo.\n\n" +
                "• Desconfie de mensagens com urgência, ameaças ou pedidos inesperados de senha e dados bancários.\n\n" +
                "• Um hiperlink pode mostrar um texto e levar a outro endereço. Confira o destino antes de abrir.\n\n" +
                "• Typosquatting usa endereços parecidos com os de sites conhecidos.\n\n" +
                "• Caracteres internacionais podem ser usados para camuflar domínios.\n\n" +
                "A análise deste protótipo não substitui uma solução profissional e não confirma segurança quando verificações estão indisponíveis."
            ).setPositiveButton("Entendi", null).show()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("linkscanner_results", "Alertas do LinkScanner", NotificationManager.IMPORTANCE_DEFAULT)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun sendSecurityNotification(scan: Scan) {
        if (!preferences.getBoolean("notifications", false)) return
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42)
            return
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val title = "LinkScanner: ${scan.status}"
        val message = "${scan.host} • risco ${scan.score}/100"
        val notification = if (Build.VERSION.SDK_INT >= 26)
            android.app.Notification.Builder(this, "linkscanner_results")
        else android.app.Notification.Builder(this)
        notification.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(message)
            .setAutoCancel(true)
        manager.notify(1001, notification.build())
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}

private data class Scan(
    val host: String, val normalized: String, val finalUrl: String, val score: Int,
    val status: String, val category: String, val riskLevel: String, val reasons: List<String>,
    val redirects: Int, val dns: String, val tls: String, val domainAge: String
)

private object UrlTextExtractor {
    private val urlRegex = Regex("(?i)(https?://[^\\s<>\"']+|(?:www\\.)?[a-z0-9][a-z0-9.-]*\\.[a-z]{2,}(?:/[^\\s<>\"']*)?)")
    fun extract(text: String): List<String> = urlRegex.findAll(text)
        .map { it.value.trimEnd('.', ',', ';', ')', ']', '}') }.distinct().toList()
}

private object UrlAnalyzer {
    private val shorteners = setOf("bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly", "rb.gy")
    private val suspiciousWords = listOf("login", "verify", "secure", "account", "update", "password", "banking", "wallet")
    fun analyze(raw: String, networkChecks: Boolean = true): Scan {
        val candidate = if ("://" in raw) raw else "https://$raw"
        if (candidate.length > 2048) throw IllegalArgumentException("O endereço deve ter no máximo 2.048 caracteres.")
        val parsed = parse(candidate) ?: throw IllegalArgumentException("Informe uma URL HTTP ou HTTPS válida.")
        val host = parsed.host
        var score = 0
        val reasons = mutableListOf<String>()
        fun add(points: Int, message: String) { score = (score + points).coerceAtMost(100); reasons += message }
        if (parsed.scheme == "http") add(20, "O endereço utiliza HTTP, sem criptografia na conexão.")
        if (parsed.rawUserInfo != null) add(30, "Há credenciais antes do domínio, padrão que pode esconder o destino real.")
        if (host.split('.').any { it.startsWith("xn--") }) add(25, "O domínio usa Punycode; confira se não imita outro endereço.")
        if (host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))) add(25, "O endereço usa um IP diretamente.")
        if (host.count { it == '.' } >= 4) add(15, "O domínio possui muitos níveis de subdomínios.")
        if (host in shorteners) add(15, "O endereço usa um encurtador.")
        if (parsed.port != -1 && parsed.port !in setOf(80, 443)) add(10, "O endereço usa uma porta fora do padrão.")
        if (suspiciousWords.any { it in candidate.lowercase(Locale.ROOT) }) add(10, "O endereço contém termos comuns em páginas de autenticação; isso isoladamente não prova fraude.")

        var finalUri = parsed
        var redirectCount = 0
        var keepFollowing = true
        while (keepFollowing && redirectCount < 5) {
            try {
                val connection = (URL(finalUri.toString()).openConnection() as HttpURLConnection)
                connection.instanceFollowRedirects = false
                connection.requestMethod = "HEAD"
                connection.connectTimeout = 1500
                connection.readTimeout = 1500
                connection.setRequestProperty("User-Agent", "LinkScanner-Android/0.2")
                try {
                    val code = connection.responseCode
                    val location = connection.getHeaderField("Location")
                    if (code in 300..399 && !location.isNullOrBlank()) {
                        val next = finalUri.resolve(location)
                        if (next.scheme !in setOf("http", "https") || next.host.isNullOrBlank()) keepFollowing = false
                        else if (next.scheme == "http") {
                            reasons += "Um redirecionamento leva a HTTP; a verificação foi interrompida antes de acessar o destino sem criptografia."
                            keepFollowing = false
                        } else {
                            finalUri = next
                            redirectCount++
                        }
                    } else keepFollowing = false
                } finally { connection.disconnect() }
            } catch (_: Exception) {
                reasons += "Não foi possível verificar todos os redirecionamentos (o servidor pode bloquear HEAD ou a conexão pode estar indisponível)."
                keepFollowing = false
            }
        }
        if (redirectCount >= 3) add(30, "O endereço passou por vários redirecionamentos.")
        if (redirectCount > 0 && !sameSite(host, finalUri.host.lowercase(Locale.ROOT))) add(20, "O link redireciona para um domínio diferente.")
        val finalHost = finalUri.host.lowercase(Locale.ROOT)
        var dns = "Não verificado"
        var tls = "Não verificado"
        var age = "Não verificado"
        if (networkChecks) {
            try {
                InetAddress.getAllByName(finalHost)
                dns = "Resolvido"
            } catch (_: Exception) {
                dns = "Falhou"
                add(55, "O domínio não pôde ser resolvido pelo DNS.")
            }
            if (finalUri.scheme == "https") {
                try {
                    val tlsConnection = URL(finalUri.toString()).openConnection() as HttpsURLConnection
                    tlsConnection.connectTimeout = 1800
                    tlsConnection.readTimeout = 1800
                    tlsConnection.requestMethod = "HEAD"
                    tlsConnection.connect()
                    tls = "Certificado válido"
                    tlsConnection.disconnect()
                } catch (_: Exception) {
                    tls = "Não confirmado"
                    add(25, "Não foi possível validar o certificado TLS do destino.")
                }
            } else tls = "Não utiliza HTTPS"
            val domainAge = lookupDomainAge(finalHost)
            age = domainAge.second
            val registeredAge = domainAge.first
            if (registeredAge != null && registeredAge < 30) add(35, "O domínio foi registrado há menos de 30 dias.")
            if (registeredAge != null && registeredAge < 7) add(10, "O domínio foi registrado há menos de 7 dias.")
        } else reasons += "As verificações de rede foram desativadas nas configurações."
        if (reasons.isEmpty()) reasons += "Nenhum indicador local de risco foi encontrado."
        reasons += "A reputação Google Safe Browsing não foi consultada nesta versão."
        reasons += "DNS e TLS são sinais técnicos; HTTPS ou certificado válido não garantem que o site seja legítimo."
        val category = when { score >= 70 -> "FRAUDE"; score >= 25 -> "SUSPEITO"; else -> "INCONCLUSIVO" }
        val status = when (category) {
            "FRAUDE" -> "Fraude"
            "SUSPEITO" -> "Suspeito"
            else -> "Sem sinais locais — análise incompleta"
        }
        val risk = when { score >= 80 -> "Crítico"; score >= 50 -> "Alto"; score >= 25 -> "Moderado"; else -> "Baixo" }
        return Scan(finalHost, parsed.toString(), finalUri.toString(), score, status, category, risk, reasons, redirectCount, dns, tls, age)
    }

    private fun parse(value: String): URI? {
        return try {
            val uri = URI(value)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            val rawHost = uri.host
            if (scheme !in setOf("http", "https") || rawHost.isNullOrBlank()) null
            else {
                val asciiHost = IDN.toASCII(rawHost).lowercase(Locale.ROOT)
                if (asciiHost.isBlank() || asciiHost.contains("..")) null
                else URI(scheme, uri.rawUserInfo, asciiHost, uri.port, uri.rawPath, uri.rawQuery, uri.rawFragment)
            }
        } catch (_: Exception) { null }
    }

    private fun sameSite(a: String, b: String): Boolean = a == b || a.endsWith(".$b") || b.endsWith(".$a")

    private fun lookupDomainAge(host: String): Pair<Long?, String> {
        val domain = host.split('.').takeLast(2).joinToString(".")
        return try {
            val connection = URL("https://rdap.org/domain/${Uri.encode(domain)}").openConnection() as HttpURLConnection
            connection.connectTimeout = 1800; connection.readTimeout = 1800
            connection.setRequestProperty("Accept", "application/rdap+json")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()
            val json = org.json.JSONObject(body)
            val events = json.optJSONArray("events")
            var registration: String? = null
            if (events != null) for (i in 0 until events.length()) {
                val event = events.optJSONObject(i) ?: continue
                if (event.optString("eventAction").contains("registration", true)) registration = event.optString("eventDate")
            }
            val date = registration?.take(10)?.let { java.time.LocalDate.parse(it) }
            if (date != null) {
                val days = java.time.temporal.ChronoUnit.DAYS.between(date, java.time.LocalDate.now()).coerceAtLeast(0)
                days to "$days dias (RDAP)"
            } else null to "Não informado pelo RDAP"
        } catch (_: Exception) { null to "Indisponível" }
    }
}

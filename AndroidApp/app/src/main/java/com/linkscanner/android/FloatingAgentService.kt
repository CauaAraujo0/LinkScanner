package com.linkscanner.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.EditText
import android.widget.Button
import android.os.Handler
import android.os.Looper
import android.content.Context
import android.text.InputType
import java.util.concurrent.Executors
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

class FloatingAgentService : Service() {
    private lateinit var windowManager: WindowManager
    private var overlay: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var expanded = false
    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false
    private var bubbleOnRightCache = true
    private var scanPanel: View? = null
    private val scanExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createChannel()
        val notification = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(this, "floating_agent").setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("LinkScanner ativo").setContentText("O atalho flutuante está disponível.")
                .setOngoing(true).build()
        else Notification.Builder(this).setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("LinkScanner ativo").setContentText("O atalho flutuante está disponível.")
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(2002, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(2002, notification)
        showBubble()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("floating_agent", "Agente flutuante", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    @Suppress("DEPRECATION")
    private fun showBubble() {
        overlay?.let { runCatching { windowManager.removeView(it) } }
        val screenWidth = resources.displayMetrics.widthPixels
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val bubbleSize = dp(68)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        root.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE && expanded) {
                expanded = false
                showBubble()
                true
            } else false
        }
        val appAction = ImageView(this).apply {
            setImageResource(R.drawable.linkscanner_mark)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = null
            clipToOutline = true
            contentDescription = "Abrir tela inicial do LinkScanner"
            elevation = dp(5).toFloat()
            setOnClickListener { openApp(false) }
        }
        val settingsAction = TextView(this).apply {
            text = "⚙"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = circle(Color.rgb(54, 73, 84))
            contentDescription = "Abrir configurações"
            elevation = dp(5).toFloat()
            setOnClickListener { openApp(true) }
        }
        val scanAction = TextView(this).apply {
            text = "⌕"
            textSize = 32f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = circle(Color.rgb(8, 125, 120))
            contentDescription = "Escanear um link"
            elevation = dp(5).toFloat()
            setOnClickListener { requestScan() }
        }
        val actionSize = dp(48)
        listOf(appAction, settingsAction, scanAction).forEach { action ->
            actions.addView(action, LinearLayout.LayoutParams(actionSize, actionSize).apply {
                marginStart = dp(4); marginEnd = dp(4)
            })
        }
        val mainBubble = ImageView(this).apply {
            setImageResource(R.drawable.linkscanner_mark)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = null
            clipToOutline = true
            alpha = if (expanded) 0.42f else 1f
            elevation = dp(7).toFloat()
            contentDescription = "Atalhos do LinkScanner"
        }
        val oldParams = params
        val collapsedWidth = bubbleSize + dp(8)
        val menuWidth = dp(168) + dp(16)
        val wasExpanded = oldParams != null && oldParams.width > collapsedWidth
        val previousBubbleX = if (wasExpanded && bubbleOnRightCache) oldParams!!.x + menuWidth
            else oldParams?.x ?: (screenWidth - collapsedWidth)
        val bubbleOnRight = previousBubbleX > screenWidth / 2
        bubbleOnRightCache = bubbleOnRight
        if (expanded && bubbleOnRight) {
            root.addView(actions)
            root.addView(mainBubble, LinearLayout.LayoutParams(bubbleSize, bubbleSize))
        } else {
            root.addView(mainBubble, LinearLayout.LayoutParams(bubbleSize, bubbleSize))
            if (expanded) root.addView(actions)
        }
        mainBubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX; downRawY = event.rawY
                    startX = params?.x ?: (screenWidth - bubbleSize - dp(8))
                    startY = params?.y ?: resources.displayMetrics.heightPixels / 2
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(5) || abs(dy) > dp(5)) dragging = true
                    if (dragging) {
                        val p = params ?: return@setOnTouchListener true
                        p.gravity = Gravity.TOP or Gravity.LEFT
                        p.x = (startX + dx).coerceIn(0, (screenWidth - bubbleSize).coerceAtLeast(0))
                        p.y = (startY + dy).coerceIn(dp(24),
                            (resources.displayMetrics.heightPixels - bubbleSize - dp(48)).coerceAtLeast(dp(24)))
                        overlay?.let { view -> runCatching { windowManager.updateViewLayout(view, p) } }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) { expanded = !expanded; showBubble() }
                    true
                }
                else -> true
            }
        }
        val width = if (expanded) bubbleSize + dp(168) + dp(24) else bubbleSize + dp(8)
        val height = bubbleSize + dp(8)
        val old = params
        val p = WindowManager.LayoutParams(
            width, height,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = (if (expanded && bubbleOnRight) previousBubbleX - menuWidth
                else if (!expanded && wasExpanded && bubbleOnRight) previousBubbleX
                else previousBubbleX).coerceIn(0, (screenWidth - width).coerceAtLeast(0))
            y = (old?.y ?: resources.displayMetrics.heightPixels / 2).coerceIn(dp(24),
                (resources.displayMetrics.heightPixels - height - dp(48)).coerceAtLeast(dp(24)))
        }
        params = p
        overlay = root
        windowManager.addView(root, p)
    }

    private fun circle(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun requestScan() {
        if (scanPanel != null) {
            runCatching { windowManager.removeView(scanPanel) }
            scanPanel = null
            return
        }
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
            background = GradientDrawable().apply {
                setColor(Color.rgb(248, 251, 251))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.rgb(205, 224, 224))
            }
            elevation = dp(12).toFloat()
        }
        val title = TextView(this).apply {
            text = "Escanear link"
            textSize = 20f
            setTextColor(Color.rgb(23, 52, 61))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val subtitle = TextView(this).apply {
            text = "Cole o endereço para verificar sem sair do aplicativo que está usando."
            textSize = 13f
            setTextColor(Color.rgb(75, 99, 105))
            setPadding(0, dp(5), 0, dp(12))
        }
        val input = EditText(this).apply {
            hint = "https://exemplo.com"
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            textSize = 15f
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.rgb(77, 170, 165))
            }
        }
        val analyze = Button(this).apply {
            text = "Analisar link"
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(8, 125, 120))
        }
        val result = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(35, 60, 67))
            setPadding(0, dp(10), 0, dp(4))
            visibility = View.GONE
        }
        val close = TextView(this).apply {
            text = "Fechar"
            textSize = 14f
            gravity = Gravity.END
            setTextColor(Color.rgb(8, 125, 120))
            setPadding(0, dp(8), 0, 0)
        }
        panel.addView(title)
        panel.addView(subtitle)
        panel.addView(input, LinearLayout.LayoutParams(-1, dp(52)))
        panel.addView(analyze, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        panel.addView(result)
        panel.addView(close)
        close.setOnClickListener {
            runCatching { windowManager.removeView(panel) }
            if (scanPanel === panel) scanPanel = null
        }
        analyze.setOnClickListener {
            val candidate = input.text.toString().trim()
            if (candidate.isBlank()) { input.error = "Cole um link para analisar."; return@setOnClickListener }
            if (candidate.length > 2048) { input.error = "O link deve ter no máximo 2.048 caracteres."; return@setOnClickListener }
            analyze.isEnabled = false
            analyze.text = "Analisando..."
            result.visibility = View.VISIBLE
            result.text = "Verificando o endereço..."
            val prefs = getSharedPreferences("linkscanner_history", Context.MODE_PRIVATE)
            val networkChecks = prefs.getBoolean("protection", true)
            scanExecutor.execute {
                val outcome = runCatching { UrlAnalyzer.analyze(candidate, networkChecks) }
                Handler(Looper.getMainLooper()).post {
                    if (scanPanel !== panel) return@post
                    analyze.isEnabled = true
                    analyze.text = "Analisar novamente"
                    outcome.onSuccess { scan ->
                        result.text = buildString {
                            append("${scan.status}\n")
                            append("Risco: ${scan.score}/100 • ${scan.riskLevel}\n")
                            append("Domínio: ${scan.host}\n\n")
                            append(scan.reasons.joinToString("\n") { "• $it" })
                            append("\n\nDNS: ${scan.dns} • TLS: ${scan.tls}")
                            append("\nReputação Safe Browsing: não consultada.")
                        }
                        val old = prefs.getString("items", "").orEmpty().split("\n").filter { it.isNotBlank() }
                        val entry = "${scan.status} — ${scan.host} — ${scan.score}/100 — ${scan.normalized}"
                        prefs.edit().putString("items", (listOf(entry) + old).distinct().take(10).joinToString("\n")).apply()
                    }.onFailure { error -> result.text = error.message ?: "Não foi possível analisar esse endereço." }
                }
            }
        }
        val p = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels - dp(32)).coerceAtLeast(dp(260)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER; softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE }
        scanPanel = panel
        runCatching { windowManager.addView(panel, p) }.onFailure {
            scanPanel = null
            android.widget.Toast.makeText(this, "Não foi possível abrir o scanner flutuante.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun openApp(settings: Boolean, scanUrl: String? = null, requestScan: Boolean = false) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) {
            launch.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            launch.putExtra("open_settings", settings)
            launch.putExtra("force_home", !settings)
            if (!scanUrl.isNullOrBlank()) launch.putExtra("scan_url", scanUrl)
            if (requestScan) launch.putExtra("request_agent_scan", true)
            startActivity(launch)
        }
        // Recolhe os atalhos, mas mantém o serviço e a bolinha principal ativos.
        expanded = false
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        overlay?.let { runCatching { windowManager.removeView(it) } }
        overlay = null
        scanPanel?.let { runCatching { windowManager.removeView(it) } }
        scanPanel = null
        scanExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

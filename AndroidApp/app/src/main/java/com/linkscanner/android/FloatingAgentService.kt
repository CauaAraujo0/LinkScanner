package com.linkscanner.android

import android.app.AlertDialog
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
            setImageResource(R.drawable.linkscanner_logo)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(7), dp(7), dp(7), dp(7))
            background = circle(Color.WHITE)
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
            setOnClickListener { showScanDialog() }
        }
        val actionSize = dp(48)
        listOf(appAction, settingsAction, scanAction).forEach { action ->
            actions.addView(action, LinearLayout.LayoutParams(actionSize, actionSize).apply {
                marginStart = dp(4); marginEnd = dp(4)
            })
        }
        val mainBubble = ImageView(this).apply {
            setImageResource(R.drawable.linkscanner_logo)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = circle(Color.rgb(2, 17, 34))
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
        setStroke(resources.displayMetrics.density.toInt().coerceAtLeast(1), Color.argb(35, 255, 255, 255))
    }

    private fun showScanDialog() {
        val input = android.widget.EditText(this).apply {
            hint = "Cole o link aqui"
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setPadding(36, 24, 36, 24)
        }
        AlertDialog.Builder(this)
            .setTitle("Escanear link")
            .setMessage("Cole o endereço que deseja verificar.")
            .setView(input)
            .setNegativeButton("Cancelar") { dialog, _ -> dialog.dismiss(); expanded = false; showBubble() }
            .setPositiveButton("Analisar") { _, _ ->
                val link = input.text.toString().trim()
                if (link.isNotBlank()) openApp(false, link)
                else { expanded = false; showBubble() }
            }
            .setOnCancelListener { expanded = false; showBubble() }
            .show()
    }

    private fun openApp(settings: Boolean, scanUrl: String? = null) {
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
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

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
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class FloatingAgentService : Service() {
    private lateinit var windowManager: WindowManager
    private var overlay: android.view.View? = null
    private var expanded = false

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
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 10, 10, 10)
            background = rounded(Color.rgb(29, 47, 56), 22)
        }
        val bubble = TextView(this).apply {
            text = "LS"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(8, 125, 120), 100)
            setOnClickListener { expanded = !expanded; showBubble() }
        }
        root.addView(bubble, LinearLayout.LayoutParams(54, 54))
        if (expanded) {
            val open = Button(this).apply {
                text = "Abrir LinkScanner"
                isAllCaps = false
                setOnClickListener {
                    val launch = packageManager.getLaunchIntentForPackage(packageName)
                    launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    if (launch != null) startActivity(launch)
                    expanded = false
                    showBubble()
                }
            }
            val disable = Button(this).apply {
                text = "Desativar bolinha"
                isAllCaps = false
                setOnClickListener {
                    getSharedPreferences("linkscanner_history", MODE_PRIVATE).edit()
                        .putBoolean("floating_agent", false).apply()
                    stopSelf()
                }
            }
            root.addView(open, LinearLayout.LayoutParams(190, 48))
            root.addView(disable, LinearLayout.LayoutParams(190, 48))
        }
        val params = WindowManager.LayoutParams(
            if (expanded) 214 else 74,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            x = 12
        }
        overlay = root
        windowManager.addView(root, params)
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        overlay?.let { runCatching { windowManager.removeView(it) } }
        overlay = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

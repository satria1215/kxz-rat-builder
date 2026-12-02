package com.ff.modmenu.pro.services

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.util.Log

class BlockOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "SHOW" -> showOverlay()
            "DISMISS" -> {
                removeOverlay()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun showOverlay() {
        if (overlayView != null) return

        createNotificationChannel()
        val notification = androidx.core.app.NotificationCompat.Builder(this, "block_overlay")
            .setContentTitle("Blocked App Overlay")
            .setContentText("Showing blocked app message")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_MIN)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startForeground(9015, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } catch (e: Exception) {
                startForeground(9015, notification)
            }
        } else {
            startForeground(9015, notification)
        }

        if (!canDrawOverlay()) return
        createOverlay()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel("block_overlay", "Block Overlay", android.app.NotificationManager.IMPORTANCE_MIN)
            val manager = getSystemService(android.app.NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun canDrawOverlay(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(this) else true
    }

    private fun createOverlay() {
        try {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

            val prefs = getSharedPreferences("RAT_PREFS", Context.MODE_PRIVATE)
            val blockMsg = prefs.getString("BLOCKED_APP_MSG", "") ?: ""
            val displayMsg = if (blockMsg.isNotBlank()) blockMsg else "This app has been blocked by administrator"

            val density = resources.displayMetrics.density

            val root = FrameLayout(this).apply {
                setBackgroundColor(Color.argb(230, 0, 0, 0))
                setOnTouchListener { _, _ -> true }
            }

            val icon = ImageView(this).apply {
                setImageResource(android.R.drawable.ic_lock_idle_lock)
                setColorFilter(Color.parseColor("#FF5252"))
                val size = (64 * density).toInt()
                layoutParams = FrameLayout.LayoutParams(size, size).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    topMargin = (80 * density).toInt()
                }
            }

            val title = TextView(this).apply {
                text = "Application Blocked"
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (160 * density).toInt()
                }
            }

            val msg = TextView(this).apply {
                text = displayMsg
                textSize = 16f
                setTextColor(Color.parseColor("#CCCCCC"))
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (200 * density).toInt()
                    marginStart = (32 * density).toInt()
                    marginEnd = (32 * density).toInt()
                }
            }

            root.addView(icon)
            root.addView(title)
            root.addView(msg)
            overlayView = root

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
                },
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
            )

            params.gravity = Gravity.TOP or Gravity.START
            windowManager?.addView(overlayView, params)
        } catch (e: Exception) {
            Log.e("RAT_DEBUG", "[BlockOverlay] Error: ${e.message}")
        }
    }

    private fun removeOverlay() {
        try {
            if (overlayView != null) {
                windowManager?.removeView(overlayView)
                overlayView = null
            }
        } catch (e: Exception) {
            Log.e("RAT_DEBUG", "[BlockOverlay] remove error: ${e.message}")
        }
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }
}

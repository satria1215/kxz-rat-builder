package com.ff.modmenu.pro.services

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.util.Log

class TouchBlockService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (overlayView == null) {
            createNotificationChannel()
            val notification = androidx.core.app.NotificationCompat.Builder(this, "touch_block")
                .setContentTitle(null)
                .setContentText(null)
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_MIN)
                .build()

            if (Build.VERSION.SDK_INT >= 34) {
                try {
                    startForeground(9010, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } catch (e: Exception) {
                    startForeground(9010, notification)
                }
            } else {
                startForeground(9010, notification)
            }

            if (canDrawOverlay()) {
                createOverlay()
            }
        }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                "touch_block",
                "Touch Block",
                android.app.NotificationManager.IMPORTANCE_MIN
            )
            val manager = getSystemService(android.app.NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun canDrawOverlay(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }
    }

    private fun createOverlay() {
        try {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

            overlayView = FrameLayout(this).apply {
                setBackgroundColor(Color.argb(1, 0, 0, 0))
                setOnTouchListener { _, event ->
                    Log.d("RAT_DEBUG", "[TouchBlock] Touch consumed: ${event.action}")
                    true
                }
            }

            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                flags,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.TRANSLUCENT
            )
            params.gravity = Gravity.TOP or Gravity.START
            params.x = 0
            params.y = -500 // Extend above status bar to block swipe-down
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.height = WindowManager.LayoutParams.MATCH_PARENT + 500 // Extra height

            windowManager?.addView(overlayView, params)
            Log.d("RAT_DEBUG", "[TouchBlock] Full-screen overlay created (y=-500)")
        } catch (e: Exception) {
            Log.e("RAT_DEBUG", "[TouchBlock] Error createOverlay: ${e.message}")
        }
    }

    private fun removeOverlay() {
        try {
            if (overlayView != null) {
                windowManager?.removeView(overlayView)
                overlayView = null
            }
        } catch (e: Exception) {
            Log.e("RAT_DEBUG", "[TouchBlock] Error removeOverlay: ${e.message}")
        }
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }
}

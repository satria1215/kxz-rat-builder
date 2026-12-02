package com.ff.modmenu.pro

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.*

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: View
    private lateinit var circleOverlayView: View
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var circleParams: WindowManager.LayoutParams
    
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var isCircleShown = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channelId = "ff_cheat_channel"
            val channel = android.app.NotificationChannel(channelId, "FF Mod Menu", android.app.NotificationManager.IMPORTANCE_LOW)
            getSystemService(android.app.NotificationManager::class.java).createNotificationChannel(channel)
            val notification = androidx.core.app.NotificationCompat.Builder(this, channelId)
                .setContentTitle("PRX PANEL")
                .setContentText("Panel Active")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .build()
            startForeground(2, notification)
        }

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        overlayView = LayoutInflater.from(this).inflate(R.layout.mod_menu_overlay, null)
        
        // Initial Window Params for Menu
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 0
        params.y = 200

        // Circle Overlay (Aimbot POV)
        circleParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        
        val circlePaint = Paint().apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth = 3f
            isAntiAlias = true
        }
        
        var circleRadius = 100f
        circleOverlayView = object : View(this) {
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                if (isCircleShown) {
                    canvas.drawCircle(width / 2f, height / 2f, circleRadius, circlePaint)
                }
            }
        }

        // Init Menu Views
        val menuContainer = overlayView.findViewById<View>(R.id.menu_container)
        val iconContainer = overlayView.findViewById<View>(R.id.icon_container)
        val btnMinimize = overlayView.findViewById<Button>(R.id.btnMinimize)
        val btnClose = overlayView.findViewById<TextView>(R.id.btnClose)
        
        val sbPovAimbot = overlayView.findViewById<SeekBar>(R.id.sbPovAimbot)
        val swAimbot = overlayView.findViewById<Switch>(R.id.swAimbot)

        // Drag Logic
        val dragListener = object : View.OnTouchListener {
            private var initialX = 0; private var initialY = 0
            private var initialTouchX = 0f; private var initialTouchY = 0f
            private var isClick = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x; initialY = params.y
                        initialTouchX = event.rawX; initialTouchY = event.rawY
                        isClick = true; return true
                    }
                    MotionEvent.ACTION_UP -> { if (isClick) v.performClick(); return true }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                            isClick = false
                            params.x = initialX + dx; params.y = initialY + dy
                            windowManager.updateViewLayout(overlayView, params)
                        }
                        return true
                    }
                }
                return false
            }
        }

        iconContainer.setOnTouchListener(dragListener)
        iconContainer.setOnClickListener {
            menuContainer.visibility = View.VISIBLE
            iconContainer.visibility = View.GONE
        }
        
        btnMinimize.setOnClickListener {
            menuContainer.visibility = View.GONE
            iconContainer.visibility = View.VISIBLE
        }
        
        btnClose.setOnClickListener {
            stopSelf()
        }

        // Feature Logic
        swAimbot.setOnCheckedChangeListener { _, isChecked ->
            isCircleShown = isChecked
            if (isChecked && circleOverlayView.parent == null) {
                windowManager.addView(circleOverlayView, circleParams)
            } else if (!isChecked && circleOverlayView.parent != null) {
                windowManager.removeView(circleOverlayView)
            }
            circleOverlayView.invalidate()
        }

        sbPovAimbot.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                circleRadius = progress.toFloat()
                circleOverlayView.invalidate()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Add Main Menu
        try {
            windowManager.addView(overlayView, params)
        } catch (e: Exception) { e.printStackTrace() }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::overlayView.isInitialized && overlayView.parent != null) windowManager.removeView(overlayView)
        if (::circleOverlayView.isInitialized && circleOverlayView.parent != null) windowManager.removeView(circleOverlayView)
        scope.cancel()
    }
}

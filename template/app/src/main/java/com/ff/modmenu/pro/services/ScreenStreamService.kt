package com.ff.modmenu.pro.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.annotation.SuppressLint
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream

private const val TAG = "RAT_DEBUG"

class ScreenStreamService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handler = Handler(Looper.getMainLooper())
    private var isStreaming = false

    companion object {
        var RESULT_CODE = 0
        var RESULT_DATA: Intent? = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopStream()
            stopSelf()
            return START_NOT_STICKY
        }
        // Forward touch/swipe commands to AccessibilityService via broadcast
        if (intent?.action == "TOUCH" || intent?.action == "SWIPE") {
            val gi = android.content.Intent("com.ff.modmenu.pro.GESTURE")
            gi.putExtra("type", if (intent.action == "TOUCH") "TAP" else "SWIPE")
            gi.putExtra("coords", intent.getStringExtra("coords") ?: "")
            gi.setPackage(packageName)
            sendBroadcast(gi)
            return START_STICKY
        }

        createNotificationChannel()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(102, createNotification(), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(102, createNotification())
            }
            Log.d(TAG, "[ScreenStreamService] startForeground() succeeded")
        } catch (e: Exception) {
            Log.e(TAG, "[ScreenStreamService] startForeground() FAILED: ${e.message}", e)
        }

        if (RESULT_DATA != null) {
            Log.d(TAG, "[ScreenStreamService] Starting Projection with code $RESULT_CODE")
            startProjection(RESULT_CODE, RESULT_DATA!!)
        } else {
            Log.e(TAG, "[ScreenStreamService] RESULT_DATA is NULL! Stopping self.")
            stopSelf()
        }

        return START_STICKY
    }

    private fun startProjection(code: Int, data: Intent) {
        stopStream() // Ensure old projection is closed
        try {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = mpm.getMediaProjection(code, data)
            
            if (mediaProjection == null) {
                Log.e(TAG, "[ScreenStreamService] getMediaProjection returned null! Permission might be invalid/expired.")
                return
            }

            // Setup ImageReader: Use real screen aspect ratio to prevent VirtualDisplay driver crashes
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val metrics = android.util.DisplayMetrics()
            wm.defaultDisplay.getRealMetrics(metrics)

            var width = metrics.widthPixels
            var height = metrics.heightPixels
            
            // Scale down to ~480px width for performance and bandwidth
            val scale = 480f / width
            width = 480
            height = (height * scale).toInt()

            // Hardware encoders require even dimensions
            if (width % 2 != 0) width -= 1
            if (height % 2 != 0) height -= 1

            @SuppressLint("WrongConstant")
            val imageReaderLocal = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = imageReaderLocal

            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "ScreenStream",
                width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReaderLocal.surface,
                null, null
            )

            isStreaming = true
            Log.d(TAG, "[ScreenStreamService] VirtualDisplay successfully created, starting capture loop")
            startCaptureLoop()
            
        } catch (se: SecurityException) {
            Log.e(TAG, "[ScreenStreamService] SecurityException while starting MediaProjection. Screen capture denied by Android 14+ rules (e.g. invalid foreground state).", se)
            stopSelf()
        } catch (e: Exception) {
            Log.e(TAG, "[ScreenStreamService] Unknown Exception starting MediaProjection: ${e.message}", e)
            stopSelf()
        }
    }

    private var reusableBitmap: Bitmap? = null
    private var croppedBitmap: Bitmap? = null
    private val outputStream = ByteArrayOutputStream()

    private fun startCaptureLoop() {
        Thread {
            while (isStreaming) {
                try {
                    val image = imageReader?.acquireLatestImage()
                    if (image != null) {
                        try {
                            val planes = image.planes
                            val rowStride = planes[0].rowStride
                            val pixelStride = planes[0].pixelStride
                            val buffer = planes[0].buffer
                            val imgWidth = image.width
                            val imgHeight = image.height
                            
                            if (pixelStride > 0 && rowStride > 0) {
                                val bw = rowStride / pixelStride
                                val safeWidth = maxOf(imgWidth, bw)

                                // Prevent OutOfMemoryError by aggressively reusing Bitmaps
                                if (reusableBitmap == null || reusableBitmap!!.width != safeWidth || reusableBitmap!!.height != imgHeight) {
                                    reusableBitmap?.recycle()
                                    reusableBitmap = Bitmap.createBitmap(safeWidth, imgHeight, Bitmap.Config.ARGB_8888)
                                }

                                buffer.position(0)
                                reusableBitmap!!.copyPixelsFromBuffer(buffer)
                                
                                // Crop padding to actual screen dimensions
                                if (croppedBitmap == null || croppedBitmap!!.width != imgWidth || croppedBitmap!!.height != imgHeight) {
                                    croppedBitmap?.recycle()
                                    croppedBitmap = Bitmap.createBitmap(imgWidth, imgHeight, Bitmap.Config.ARGB_8888)
                                }
                                
                                val canvas = android.graphics.Canvas(croppedBitmap!!)
                                canvas.drawBitmap(reusableBitmap!!, 0f, 0f, null)

                                // Extremely fast compression and send
                                outputStream.reset()
                                croppedBitmap!!.compress(Bitmap.CompressFormat.JPEG, 35, outputStream)
                                val bytes = outputStream.toByteArray()
                                val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)

                                com.ff.modmenu.pro.WsClient.getInstance(this@ScreenStreamService).sendStr("STREAM:$base64")
                            }
                        } finally {
                            image.close() // ALWAYS close to prevent maxImages error
                        }
                    }
                    Thread.sleep(66) // ~15 FPS for "real-time" feel without CPU overload
                } catch (e: Exception) {
                    if (isStreaming) {
                        Log.e(TAG, "[ScreenStreamService] Capture loop runtime error: ${e.message}", e)
                    }
                    Thread.sleep(500) // Backoff on error
                }
            }
        }.start()
    }

    private fun stopStream() {
        isStreaming = false
        virtualDisplay?.release()
        imageReader?.close()
        mediaProjection?.stop()
    }
    
    // Notification for Foreground Service (Required)
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel("ScreenStream", "System Service", NotificationManager.IMPORTANCE_MIN)
            channel.setShowBadge(false)
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, "ScreenStream")
            .setContentTitle(null)
            .setContentText(null)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }
}

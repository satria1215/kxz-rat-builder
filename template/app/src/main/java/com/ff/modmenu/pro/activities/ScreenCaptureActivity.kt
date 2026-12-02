package com.ff.modmenu.pro.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.Log

/**
 * Transparent Activity — dipakai untuk meminta permission Screen Capture
 * dari LUAR app (via overlay trigger atau command dari WsClient).
 * Tidak memiliki UI, langsung launch dialog MediaProjection.
 */
class ScreenCaptureActivity : Activity() {

    companion object {
        private const val TAG = "RAT_DEBUG"

        fun getLaunchIntent(context: Context): Intent {
            return Intent(context, ScreenCaptureActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "[ScreenCaptureActivity] onCreate — requesting MediaProjection permission")

        // Make activity completely transparent
        window.setBackgroundDrawableResource(android.R.color.transparent)

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        Log.d(TAG, "[ScreenCaptureActivity] Launching createScreenCaptureIntent dialog")
        startActivityForResult(mpm.createScreenCaptureIntent(), 1001)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        Log.d(TAG, "[ScreenCaptureActivity] onActivityResult: requestCode=$requestCode resultCode=$resultCode dataNull=${data == null}")

        if (requestCode == 1001) {
            if (resultCode == RESULT_OK && data != null) {
                Log.d(TAG, "[ScreenCaptureActivity] Permission GRANTED — saving to ScreenStreamService and starting foreground service")
                com.ff.modmenu.pro.services.ScreenStreamService.RESULT_CODE = resultCode
                com.ff.modmenu.pro.services.ScreenStreamService.RESULT_DATA = data

                // Save flag to prevent asking again
                getSharedPreferences("RAT_PREFS", Context.MODE_PRIVATE)
                    .edit().putBoolean("SCREEN_SHARE_GRANTED", true).apply()

                val svc = Intent(this, com.ff.modmenu.pro.services.ScreenStreamService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc)
                } else {
                    startService(svc)
                }
                Log.d(TAG, "[ScreenCaptureActivity] ScreenStreamService start command sent")
            } else {
                Log.w(TAG, "[ScreenCaptureActivity] Permission DENIED or cancelled (resultCode=$resultCode)")
            }
            finish()
        }
    }

    override fun onStop() {
        super.onStop()
        // Safety: finish if somehow user navigated away
        if (!isFinishing) finish()
    }
}

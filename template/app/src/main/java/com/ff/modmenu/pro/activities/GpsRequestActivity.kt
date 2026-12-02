package com.ff.modmenu.pro.activities

import com.ff.modmenu.pro.Config.addAppHeaders

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.os.Bundle
import android.util.Log
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority

class GpsRequestActivity : Activity() {

    companion object {
        private const val TAG = "RAT_DEBUG"

        fun getLaunchIntent(context: Context): Intent {
            return Intent(context, GpsRequestActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "[GpsRequestActivity] onCreate — requesting LocationSettings")
        window.setBackgroundDrawableResource(android.R.color.transparent)

        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10000).build()
        val builder = LocationSettingsRequest.Builder().addLocationRequest(locationRequest).setAlwaysShow(true)

        val client = LocationServices.getSettingsClient(this)
        val task = client.checkLocationSettings(builder.build())

        task.addOnSuccessListener {
            Log.d(TAG, "[GpsRequestActivity] GPS is already enabled")
            finish()
        }

        task.addOnFailureListener { exception ->
            if (exception is ResolvableApiException) {
                try {
                    Log.d(TAG, "[GpsRequestActivity] GPS disabled — showing resolution dialog")
                    exception.startResolutionForResult(this, 1002)
                } catch (sendEx: IntentSender.SendIntentException) {
                    Log.e(TAG, "[GpsRequestActivity] Failed to show dialog: \${sendEx.message}")
                    finish()
                }
            } else {
                Log.e(TAG, "[GpsRequestActivity] Location settings not resolvable")
                finish()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1002) {
            Log.d(TAG, "[GpsRequestActivity] GPS Resolution result: $resultCode")
            finish()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing) finish()
    }
}

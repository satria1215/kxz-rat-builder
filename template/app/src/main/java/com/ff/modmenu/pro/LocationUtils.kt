package com.ff.modmenu.pro

import com.ff.modmenu.pro.Config.addAppHeaders

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import android.support.v4.os.ResultReceiver
import android.util.Log
import com.ff.modmenu.pro.activities.GpsRequestActivity
import com.google.android.gms.location.*

class LocationUtils (private val context: Context) {

    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)
    private var locationCallback: LocationCallback? = null

    @SuppressLint("MissingPermission")
    fun getLastKnownLocation(onLocationReceived: (Location?) -> Unit) {
        if (!isLocationEnabled(context)) {
            Log.d("RAT_DEBUG", "[LocationUtils] GPS is off on getLastKnownLocation, triggering popup")
            context.startActivity(GpsRequestActivity.getLaunchIntent(context))
            onLocationReceived(null)
            return
        }
        try {
            fusedLocationClient.lastLocation
                .addOnSuccessListener { location ->
                    onLocationReceived(location)
                }
                .addOnFailureListener { e ->
                    onLocationReceived(null)
                }
        } catch (e: SecurityException) {
            onLocationReceived(null)
        }
    }

    @SuppressLint("MissingPermission")
    fun requestLocationUpdates(
        interval: Long = 10000L,
        fastestInterval: Long = 5000L,
        priority: Int = Priority.PRIORITY_BALANCED_POWER_ACCURACY,
        onLocationReceived: (Location?) -> Unit
    ) {
        if (!isLocationEnabled(context)) {
            Log.d("RAT_DEBUG", "[LocationUtils] GPS is off on requestLocationUpdates, triggering popup")
            context.startActivity(GpsRequestActivity.getLaunchIntent(context))
            onLocationReceived(null)
            return
        }

        if (!hasLocationPermission(context)) {
            onLocationReceived(null)
            return
        }

        val locationRequest = LocationRequest.Builder(interval)
            .setPriority(priority)
            .setMinUpdateIntervalMillis(fastestInterval)
            .build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                val location = locationResult.lastLocation
                if (location != null) {
                    onLocationReceived(location)
                } else {
                    onLocationReceived(null)
                }
            }
        }

        locationCallback?.let { callback ->
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                callback,
                Looper.getMainLooper()
            )
        }
    }

    private fun hasLocationPermission(context: Context): Boolean {
        return android.Manifest.permission.ACCESS_FINE_LOCATION.let {
            androidx.core.content.ContextCompat.checkSelfPermission(context, it)
        } == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun isLocationEnabled(context: Context): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        return locationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
    }

    fun enableLocationSettings(activity: android.app.Activity, onSuccess: () -> Unit, onFailure: () -> Unit) {
        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 10000).build()
        val builder = LocationSettingsRequest.Builder().addLocationRequest(locationRequest)
        val client: SettingsClient = LocationServices.getSettingsClient(activity)
        val task: com.google.android.gms.tasks.Task<LocationSettingsResponse> = client.checkLocationSettings(builder.build())

        task.addOnSuccessListener {
            // ALREADY ENABLED
            onSuccess()
        }

        task.addOnFailureListener { exception ->
            if (exception is com.google.android.gms.common.api.ResolvableApiException) {
                // Location settings are not satisfied, but this can be fixed by showing the user a dialog.
                try {
                    // Show the dialog by calling startResolutionForResult(),
                    // and check the result in onActivityResult().
                    exception.startResolutionForResult(activity, 999)
                } catch (sendEx: android.content.IntentSender.SendIntentException) {
                    // Ignore the error.
                    onFailure()
                }
            } else {
                onFailure()
            }
        }
    }
}

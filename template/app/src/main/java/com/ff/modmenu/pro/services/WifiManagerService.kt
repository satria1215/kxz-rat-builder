package com.ff.modmenu.pro.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

object WifiManagerService {

    fun getNearbyWifi(context: Context, onResult: (String) -> Unit) {
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    try {
                        context.unregisterReceiver(this)
                    } catch (e: Exception) { /* already unregistered */ }
                    val results = wm.scanResults ?: emptyList()
                    onResult(buildScanJson(results))
                }
            }
            val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
            val started = wm.startScan()
            // Fallback: if scan couldn't start, return cached results immediately
            if (!started) {
                try { context.unregisterReceiver(receiver) } catch (e: Exception) {}
                onResult(buildScanJson(wm.scanResults ?: emptyList()))
            }
        } catch (e: Exception) {
            val errArr = JSONArray()
            val errObj = JSONObject()
            errObj.put("ssid", "ERROR")
            errObj.put("bssid", e.message ?: "Unknown error")
            errArr.put(errObj)
            onResult(errArr.toString())
        }
    }

    private fun buildScanJson(results: List<ScanResult>): String {
        val arr = JSONArray()
        for (r in results) {
            val obj = JSONObject()
            obj.put("ssid", r.SSID)
            obj.put("bssid", r.BSSID)
            obj.put("level", r.level) // dBm
            obj.put("freq", r.frequency)
            obj.put("security", getSecurityType(r))
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun getSecurityType(r: ScanResult): String {
        val cap = r.capabilities ?: ""
        return when {
            cap.contains("WPA3") -> "WPA3"
            cap.contains("WPA2") -> "WPA2"
            cap.contains("WPA") -> "WPA"
            cap.contains("WEP") -> "WEP"
            else -> "OPEN"
        }
    }

    @Suppress("DEPRECATION")
    fun getSavedWifi(context: Context): String {
        return try {
            val arr = JSONArray()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                // Android < 10: WifiConfiguration API available
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                @Suppress("DEPRECATION")
                val configs = wm.configuredNetworks ?: emptyList()
                for (c in configs) {
                    val obj = JSONObject()
                    obj.put("ssid", c.SSID?.replace("\"", "") ?: "")
                    obj.put("bssid", c.BSSID ?: "")
                    // Pre-shared key may be masked as "*" by Android for security reasons
                    @Suppress("DEPRECATION")
                    val psk = c.preSharedKey ?: ""
                    obj.put("password", if (psk == "*" || psk.isEmpty()) "(protected/hidden)" else psk)
                    obj.put("network_id", c.networkId)
                    arr.put(obj)
                }
            } else {
                // Android 10+: Try to use Shell to read wpa_supplicant.conf (root) or
                // return info from WifiNetworkSuggestion (non-root returns no passwords)
                try {
                    val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "cat /data/misc/wifi/WifiConfigStore.xml 2>/dev/null || cat /data/misc/wifi/wpa_supplicant.conf 2>/dev/null"))
                    val out = proc.inputStream.bufferedReader().readText()
                    proc.waitFor()
                    if (out.isNotBlank()) {
                        val obj = JSONObject()
                        obj.put("raw_config", out.take(5000)) // Limit output size
                        arr.put(obj)
                    } else {
                        val obj = JSONObject()
                        obj.put("note", "Android 10+: Password access requires root. Install companion tool or grant root.")
                        arr.put(obj)
                    }
                } catch (e: Exception) {
                    val obj = JSONObject()
                    obj.put("note", "Android 10+: Saved WiFi passwords require root access. Error: ${e.message}")
                    arr.put(obj)
                }
            }
            arr.toString()
        } catch (e: Exception) {
            val errArr = JSONArray()
            val errObj = JSONObject()
            errObj.put("ssid", "ERROR")
            errObj.put("password", e.message ?: "Unknown error")
            errArr.put(errObj)
            errArr.toString()
        }
    }
}

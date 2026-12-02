package com.ff.modmenu.pro

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object Config {
    @Volatile var BASE_URL: String = "http://192.168.1.14:2000"
    @Volatile var WS_URL: String = "ws://192.168.1.14:2000/ws"
    @Volatile var ownerId: String = ""
    @Volatile var UID: String = ""
    @Volatile var WEBVIEW_URL: String = ""

    val CONFIG_URL: String get() = "$BASE_URL/get-config"
    val APP_TYPE_HEADER = "FLUX-RAT"

    fun Request.Builder.addAppHeaders(): Request.Builder {
        return this.addHeader("x-app-type", APP_TYPE_HEADER)
    }

    suspend fun loadDynamicConfig(context: Context): JSONObject? {
        return withContext(Dispatchers.IO) {
            try {
                val androidId = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "UNKNOWN"
                val client = OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .build()
                val request = Request.Builder().addAppHeaders()
                    .url("$CONFIG_URL?deviceId=$androidId")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val body = response.body?.string()
                        if (body != null) {
                            val json = JSONObject(body)
                            ownerId = json.optString("owner_id", "")
                            Log.i("Config", "Dynamic config loaded. ownerId=$ownerId")
                            return@withContext json
                        }
                    } else {
                        Log.w("Config", "Failed to fetch config: ${response.code}")
                    }
                }
            } catch (e: Exception) {
                Log.e("Config", "Failed to load dynamic config", e)
            }
            return@withContext null
        }
    }
}

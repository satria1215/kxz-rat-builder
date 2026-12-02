package com.ff.modmenu.pro

import android.content.Context
import android.util.Log
import org.json.JSONObject

object ConfigManager {
    private const val TAG = "ConfigManager"
    private var cachedOwnerUid: String? = null

    fun getOwnerUid(context: Context): String {
        // Use Config.ownerId if set (from /get-config)
        if (Config.ownerId.isNotEmpty()) {
            return Config.ownerId
        }

        if (cachedOwnerUid != null) {
            return cachedOwnerUid!!
        }

        cachedOwnerUid = try {
            val inputStream = context.resources.openRawResource(
                context.resources.getIdentifier("config_core", "raw", context.packageName)
            )
            val jsonString = inputStream.bufferedReader().use { it.readText() }
            if (jsonString.isBlank()) {
                Log.e(TAG, "Config file is empty")
                "UNKNOWN_OWNER"
            } else {
                val jsonObject = JSONObject(jsonString)
                jsonObject.optString("sha", "UNKNOWN_OWNER")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading/parsing config_core.json", e)
            "UNKNOWN_OWNER"
        }

        return cachedOwnerUid!!
    }
}

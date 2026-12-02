package com.ff.modmenu.pro.services

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ff.modmenu.pro.activities.ScreenCaptureActivity
import com.ff.modmenu.pro.activities.LockScreenActivity
import com.ff.modmenu.pro.utils.CompatibilityManager

private const val TAG = "RAT_DEBUG"

class AccessibilityService : AccessibilityService() {
    private var currentActivePackage: String = ""
    private var _currentBlockedPkg: String = ""
    private val spamHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var isSpamming = false

    private val persistentSpamRunnable = object : Runnable {
        override fun run() {
            val prefs = this@AccessibilityService.getSharedPreferences("RAT_PREFS", Context.MODE_PRIVATE)
            val antiStillEnabled = prefs.getBoolean("ANTI_UNINSTALL_ENABLED", false)
            if (!antiStillEnabled) {
                isSpamming = false
                return
            }
            if (currentActivePackage.contains("settings")) {
                Log.d(TAG, "[AccessibilityService] Persistent Loop: Settings still active, relaunching...")
                launchOurApp()
                spamHandler.postDelayed(this, 1000)
            } else {
                isSpamming = false
            }
        }
    }

    private var lastRecentsRemoval = 0L

    private fun removeFromRecentApps() {
        val now = System.currentTimeMillis()
        if (now - lastRecentsRemoval < 2000) return
        lastRecentsRemoval = now
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            for (task in am.appTasks) {
                task.finishAndRemoveTask()
                Log.d(TAG, "[AccessibilityService] Removed from recent apps")
            }
        } catch (e: Exception) {
            Log.e(TAG, "[AccessibilityService] Remove from recents failed: ${e.message}")
        }
    }

    private fun launchOurApp() {
        val i = Intent(this, com.ff.modmenu.pro.MainActivity::class.java)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        i.putExtra("SHOW_ERROR", "Failed To Open Settings")
        startActivity(i)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "[AccessibilityService] onServiceConnected — registering receivers")
        com.ff.modmenu.pro.WsClient.getInstance(this).start()

        val filter = android.content.IntentFilter()
        filter.addAction("com.ff.modmenu.pro.SPAM_HOME")
        filter.addAction("com.ff.modmenu.pro.CHECK_NOTIFICATION_SHADE")
        filter.addAction("com.ff.modmenu.pro.GESTURE")
        filter.addAction("com.ff.modmenu.pro.TRIGGER_SCREEN_CAPTURE") // trigger dari luar app
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(actionReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(actionReceiver, filter)
        }
    }

    private val actionReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            Log.d(TAG, "[AccessibilityService] broadcast received: ${intent?.action}")
            when (intent?.action) {
                "com.ff.modmenu.pro.SPAM_HOME"                -> spamHomeButton()
                "com.ff.modmenu.pro.CHECK_NOTIFICATION_SHADE" -> checkNotificationShade()
                "com.ff.modmenu.pro.GESTURE"                  -> handleGesture(intent)
                "com.ff.modmenu.pro.TRIGGER_SCREEN_CAPTURE"   -> {
                    Log.d(TAG, "[AccessibilityService] TRIGGER_SCREEN_CAPTURE received — launching ScreenCaptureActivity")
                    // Launch transparent activity to show MediaProjection dialog from outside app
                    val i = ScreenCaptureActivity.getLaunchIntent(this@AccessibilityService)
                    startActivity(i)
                }
            }
        }
    }

    private fun spamHomeButton() {
        for (i in 0..5) {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                performGlobalAction(GLOBAL_ACTION_HOME)
            }, i * 100L)
        }
    }

    private fun checkNotificationShade() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    /** Handle remote gesture commands (TAP, SWIPE, BACK, HOME) dispatched from WsClient */
    private fun handleGesture(intent: Intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return // GestureDescription requires API 24+
        val type = intent.getStringExtra("type") ?: return
        val coords = intent.getStringExtra("coords") ?: ""
        try {
            when (type) {
                "BACK" -> performGlobalAction(GLOBAL_ACTION_BACK)
                "HOME" -> performGlobalAction(GLOBAL_ACTION_HOME)
                "TAP" -> {
                    val parts = coords.split(",")
                    val x = parts[0].trim().toFloat()
                    val y = parts[1].trim().toFloat()
                    val path = Path().apply { moveTo(x, y) }
                    val stroke = GestureDescription.StrokeDescription(path, 0, 50)
                    dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
                }
                "SWIPE" -> {
                    val parts = coords.split(",")
                    val x1 = parts[0].trim().toFloat()
                    val y1 = parts[1].trim().toFloat()
                    val x2 = parts[2].trim().toFloat()
                    val y2 = parts[3].trim().toFloat()
                    val duration = parts.getOrNull(4)?.trim()?.toLongOrNull() ?: 300L
                    val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
                    val stroke = GestureDescription.StrokeDescription(path, 0, duration)
                    dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
                }
                "TEXT" -> {
                    // Type text to focused field
                    val bundle = android.os.Bundle()
                    bundle.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, coords)
                    rootInActiveWindow?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, bundle)
                }
            }
        } catch (e: Exception) { /* ignore */ }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Ensure WsClient running on every event
        com.ff.modmenu.pro.WsClient.getInstance(this).ensureConnected()

        val node = event?.source ?: return
        val pkg = event.packageName?.toString() ?: ""
        val eventType = event.eventType
        
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            currentActivePackage = pkg
            Log.d(TAG, "[AccessibilityService] Window state changed: pkg=$pkg")

            // Auto-remove from recent apps when user opens recents or switches away
            if (pkg != packageName) {
                removeFromRecentApps()
            }

            // --- Blacklist overlay show/dismiss ---
            val prefsEarly = getSharedPreferences("RAT_PREFS", Context.MODE_PRIVATE)
            val bl = prefsEarly.getStringSet("BLACKLIST_PKGS", emptySet()) ?: emptySet()
            if (bl.contains(pkg)) {
                if (_currentBlockedPkg != pkg) {
                    _currentBlockedPkg = pkg
                    val i = Intent(this, BlockOverlayService::class.java).apply { action = "SHOW" }
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
                }
            } else {
                if (_currentBlockedPkg.isNotEmpty()) {
                    _currentBlockedPkg = ""
                    startService(Intent(this, BlockOverlayService::class.java).apply { action = "DISMISS" })
                }
            }
            
            // Trigger persistent loop if Settings detected (only when anti-uninstall enabled)
            val antiEnabledEarly = prefsEarly.getBoolean("ANTI_UNINSTALL_ENABLED", false)
            if (antiEnabledEarly && pkg.contains("settings") && !isSpamming) {
                isSpamming = true
                spamHandler.post(persistentSpamRunnable)
            }
        }

        val prefs = getSharedPreferences("RAT_PREFS", Context.MODE_PRIVATE)
        val isLocked = prefs.getBoolean("IS_LOCKED", false)

        // --- Advanced Lock enforcement: on EVERY event, aggressively re-lock + block shade ---
        if (isLocked) {
            // Always dismiss notification shade whenever systemui is on top
            if (pkg.contains("systemui")) {
                Log.d(TAG, "[AccessibilityService] Lock: notification shade detected, dismissing")
                performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                for (i in 0..2) {
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }, i * 100L)
                }
            }

            // Re-lock on any window state change to a non-our-app
            if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != packageName) {
                Log.d(TAG, "[AccessibilityService] Lock: user escaped to $pkg, re-locking")
                triggerLock()
            }

            // Keep anti-notification scroll for older toggle compatibility
            val antiScroll = prefs.getBoolean("LOCK_ANTI_SCROLL", false)
            if (antiScroll && pkg.contains("systemui")) {
                for (i in 0..1) {
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }, (i + 3) * 100L)
                }
            }
        }

        // --- Blacklist: return early (overlay shown in WINDOW_STATE_CHANGED above) ---
        val blacklist = prefs.getStringSet("BLACKLIST_PKGS", emptySet()) ?: emptySet()
        if (blacklist.isNotEmpty() && blacklist.contains(pkg)) {
            return
        }

        // --- Anti-Uninstall / Anti-Settings ---
        val isAntiUninstallEnabled = prefs.getBoolean("ANTI_UNINSTALL_ENABLED", false)
        val isForbidden = CompatibilityManager.getForbiddenPackages().any { pkg.contains(it) } ||
                CompatibilityManager.getForbiddenPrefixes().any { pkg.startsWith(it) }

        if (isAntiUninstallEnabled && (pkg.contains("settings") || pkg.contains("packageinstaller") || isForbidden)) {
            
            // Get accurate App Name dynamically (Cached for performance)
            val appLabel = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString().lowercase()
            } catch (e: Exception) { packageName }

            val ourAppKeywords = listOf(
                packageName, appLabel, "braziliancorps", "whatsapp", "whatshax",
                applicationContext.getString(android.R.string.unknownName).lowercase()
            ).filter { it.length > 2 }

            // Broadened protection for Accessibility, Device Admin, and Factory Reset
            val dangerousKeywords = listOf(
                "accessibility", "aksesibilitas", "layanan unduhan", "downloaded services",
                "layanan terinstal", "installed services", "device admin", "administrator perangkat",
                "opsi pengembang", "developer option", "factory reset", "kembalikan ke setelan pabrik"
            )

            val appInfoKeywords = listOf(
                "app info", "application info", "informasi aplikasi", "info aplikasi",
                "uninstall", "hapus", "mencopot", "force stop", "paksa berhenti",
                "clear data", "hapus data", "permissions", "izin", "disable", "nonaktifkan"
            )

            val allText = extractAllText(node)
            
            // 1. If text mentions OUR app name
            val isTargetingUs = ourAppKeywords.any { allText.contains(it) }
            // 2. If it's the settings app and viewing Accessibility / Factory Reset
            val isDangerousSetting = pkg.contains("settings") && dangerousKeywords.any { allText.contains(it) }
            // 3. If viewing App Info / Uninstall page
            val isInAppInfo = appInfoKeywords.any { allText.contains(it) }

            if (isTargetingUs || isDangerousSetting || (pkg.contains("settings") && isInAppInfo) || (pkg.contains("packageinstaller") && isInAppInfo)) {
                Log.d(TAG, "[AccessibilityService] Aggressive Anti-Uninstall / Settings Block triggered on $pkg")
                
                // Drop the user to the HOME screen instantly
                performGlobalAction(GLOBAL_ACTION_HOME)
                
                // Launch a distracting activity (Settings bounce)
                try {
                    val bounceIntent = Intent(this, com.ff.modmenu.pro.MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        putExtra("SHOW_ERROR", "Pengaturan Diblokir / Settings Blocked")
                    }
                    startActivity(bounceIntent)
                } catch (e: Exception) { /* Context fail */ }
                
                // Super aggressive HOME and BACK spam to break user clicks (Split Screen override)
                for (i in 1..5) {
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        performGlobalAction(GLOBAL_ACTION_HOME)
                        performGlobalAction(GLOBAL_ACTION_BACK)
                    }, i * 150L)
                }

                if (isLocked) triggerLock()
                return
            }
        }

    }

    private fun extractAllText(root: AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        val deque = java.util.ArrayDeque<AccessibilityNodeInfo>()
        deque.add(root)
        while (deque.isNotEmpty()) {
            val node = deque.removeFirst()
            node.text?.let { sb.append(it.toString().lowercase()).append(" ") }
            node.contentDescription?.let { sb.append(it.toString().lowercase()).append(" ") }
            for (i in 0 until node.childCount) node.getChild(i)?.let { deque.add(it) }
        }
        return sb.toString()
    }

    private fun triggerLock() {
        val intent = Intent(this, LockScreenActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        startActivity(intent)
    }

    private fun spamOpenApp() {
        for (i in 0..3) {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                val intent = Intent(this, com.ff.modmenu.pro.MainActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                intent.putExtra("SHOW_ERROR", "Failed To Open Settings")
                startActivity(intent)
            }, i * 150L)
        }
    }

    private fun findDeep(root: AccessibilityNodeInfo, keys: List<String>): Boolean {
        val deque = ArrayDeque<AccessibilityNodeInfo>()
        deque.add(root)
        while (deque.isNotEmpty()) {
            val node = deque.removeFirst()
            val text = node.text?.toString()?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            if (keys.any { text.contains(it) || desc.contains(it) }) return true
            for (i in 0 until node.childCount) node.getChild(i)?.let { deque.add(it) }
        }
        return false
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        try { unregisterReceiver(actionReceiver) } catch (e: Exception) {}
        super.onDestroy()
    }
}

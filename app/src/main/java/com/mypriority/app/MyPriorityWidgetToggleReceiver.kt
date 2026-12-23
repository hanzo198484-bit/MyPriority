package com.mypriority.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

class MyPriorityWidgetToggleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_TOGGLE) return
        val prefs = context.getSharedPreferences("mypriority_local", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("monitoring_enabled", false)
        val required = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
        if (!enabled && required.any { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }) {
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (enabled) {
            prefs.edit().putBoolean("monitoring_enabled", false).apply()
            context.stopService(Intent(context, CallMonitorService::class.java))
        } else {
            prefs.edit().putBoolean("monitoring_enabled", true).apply()
            try {
                val service = Intent(context, CallMonitorService::class.java)
                if (Build.VERSION.SDK_INT >= 26) ContextCompat.startForegroundService(context, service) else context.startService(service)
            } catch (_: Exception) {
                prefs.edit().putBoolean("monitoring_enabled", false).apply()
            }
        }
        MyPriorityWidgetProvider.updateAll(context)
        MyPriorityCompactWidgetProvider.updateAll(context)
    }
    companion object { const val ACTION_TOGGLE = "com.mypriority.app.action.WIDGET_DIRECT_TOGGLE" }
}
package com.mypriority.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val enabled = context.getSharedPreferences("mypriority_local", Context.MODE_PRIVATE)
            .getBoolean("monitoring_enabled", false)
        if (!enabled) return
        try {
            val service = Intent(context, CallMonitorService::class.java)
            ContextCompat.startForegroundService(context, service)
        } catch (e: Exception) {
            Log.w("MyPriority", "Could not restart after boot", e)
        }
    }
}

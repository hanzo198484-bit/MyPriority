package com.mypriority.app
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log
class PhoneStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        Log.d(TAG, "Phone state=" + state + ", numberAvailable=" + (number != null))
        val serviceIntent = Intent(context, CallMonitorService::class.java).apply {
            action = when (state) {
                TelephonyManager.EXTRA_STATE_RINGING -> CallMonitorService.ACTION_RINGING
                TelephonyManager.EXTRA_STATE_IDLE -> CallMonitorService.ACTION_IDLE
                TelephonyManager.EXTRA_STATE_OFFHOOK -> CallMonitorService.ACTION_OFFHOOK
                else -> return
            }
            putExtra(CallMonitorService.EXTRA_NUMBER, number)
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) context.startForegroundService(serviceIntent) else context.startService(serviceIntent)
        } catch (e: Exception) { Log.e(TAG, "Unable to deliver phone state", e) }
    }
    companion object { private const val TAG = "MyPriorityCall" }
}

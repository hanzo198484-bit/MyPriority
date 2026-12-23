package com.mypriority.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.NotificationCompat

class CallMonitorService : Service() {
    private lateinit var audio: AudioManager
    private lateinit var notifications: NotificationManager
    private var ringtone: Ringtone? = null
    private var overriding = false
    private var originalAlarmVolume = 0
    private var originalDndFilter = NotificationManager.INTERRUPTION_FILTER_ALL
    private var dndChanged = false
    private val safetyHandler = Handler(Looper.getMainLooper())
    private val safetyRestore = Runnable { restoreAudio() }

    private val phoneReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
            val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
            val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            when (state) {
                TelephonyManager.EXTRA_STATE_RINGING -> onRinging(number)
                TelephonyManager.EXTRA_STATE_IDLE -> restoreAudio()
                TelephonyManager.EXTRA_STATE_OFFHOOK -> restoreAudio()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        notifications = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannels()
        restoreStaleOverride()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        registerReceiver(phoneReceiver, IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED))
        getSharedPreferences("mypriority_local", MODE_PRIVATE).edit().putBoolean("monitoring_enabled", true).apply()
        Log.i(TAG, "Call monitor started")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RINGING -> onRinging(intent.getStringExtra(EXTRA_NUMBER))
            ACTION_IDLE, ACTION_OFFHOOK -> restoreAudio()
        }
        return START_STICKY
    }

    private fun onRinging(number: String?) {
        if (overriding) return
        if (!ContactStore(this).contains(number)) return
        startPriorityAlert()
    }

    private fun startPriorityAlert() {
        try {
            originalAlarmVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            dndChanged = notifications.isNotificationPolicyAccessGranted
            originalDndFilter = if (dndChanged) notifications.currentInterruptionFilter else NotificationManager.INTERRUPTION_FILTER_ALL
            persistOverrideState(true, originalAlarmVolume, originalDndFilter, dndChanged)

            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val target = (max * DEFAULT_ALERT_VOLUME_PERCENT / 100).coerceIn(1, max)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)

            if (dndChanged) {
                notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            }

            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            if (uri == null) {
                restoreAudio()
                return
            }
            ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= 28) isLooping = true
                play()
            }
            overriding = ringtone != null
            if (overriding) safetyHandler.postDelayed(safetyRestore, MAX_ALERT_DURATION_MS)
            else restoreAudio()
        } catch (e: Exception) {
            Log.e(TAG, "Priority alert failed", e)
            restoreAudio()
        }
    }

    private fun restoreAudio() {
        safetyHandler.removeCallbacks(safetyRestore)
        if (!overriding && !getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_OVERRIDE_ACTIVE, false)) return
        try {
            ringtone?.let { if (it.isPlaying) it.stop() }
            ringtone = null
            audio.setStreamVolume(AudioManager.STREAM_ALARM, originalAlarmVolume, 0)
            if (dndChanged && notifications.isNotificationPolicyAccessGranted) {
                notifications.setInterruptionFilter(originalDndFilter)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not fully restore audio state", e)
        } finally {
            overriding = false
            dndChanged = false
            persistOverrideState(false, 0, NotificationManager.INTERRUPTION_FILTER_ALL, false)
        }
    }

    private fun restoreStaleOverride() {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_OVERRIDE_ACTIVE, false)) return
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, prefs.getInt(KEY_ORIGINAL_ALARM, 0), 0)
            if (prefs.getBoolean(KEY_DND_CHANGED, false) && notifications.isNotificationPolicyAccessGranted) {
                notifications.setInterruptionFilter(prefs.getInt(KEY_ORIGINAL_DND, NotificationManager.INTERRUPTION_FILTER_ALL))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Stale audio state could not be restored", e)
        } finally {
            prefs.edit()
                .putBoolean(KEY_OVERRIDE_ACTIVE, false)
                .putBoolean(KEY_DND_CHANGED, false)
                .apply()
        }
    }

    private fun persistOverrideState(active: Boolean, alarm: Int, dnd: Int, changedDnd: Boolean) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(KEY_OVERRIDE_ACTIVE, active)
            .putInt(KEY_ORIGINAL_ALARM, alarm)
            .putInt(KEY_ORIGINAL_DND, dnd)
            .putBoolean(KEY_DND_CHANGED, changedDnd)
            .apply()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.service_channel_name), NotificationManager.IMPORTANCE_LOW)
        notifications.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(getString(R.string.service_notification_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    override fun onDestroy() {
        restoreAudio()
        try { unregisterReceiver(phoneReceiver) } catch (_: Exception) { }
        getSharedPreferences("mypriority_local", MODE_PRIVATE).edit().putBoolean("monitoring_enabled", false).apply()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_RINGING = "com.mypriority.app.action.RINGING"
        const val ACTION_IDLE = "com.mypriority.app.action.IDLE"
        const val ACTION_OFFHOOK = "com.mypriority.app.action.OFFHOOK"
        const val EXTRA_NUMBER = "incoming_number"
        private const val TAG = "MyPriorityCall"
        private const val CHANNEL_ID = "mypriority_monitor"
        private const val NOTIFICATION_ID = 4101
        private const val PREFS = "mypriority_audio_state"
        private const val KEY_OVERRIDE_ACTIVE = "override_active"
        private const val KEY_ORIGINAL_ALARM = "original_alarm_volume"
        private const val KEY_ORIGINAL_DND = "original_dnd_filter"
        private const val KEY_DND_CHANGED = "dnd_changed"
        private const val DEFAULT_ALERT_VOLUME_PERCENT = 70
        private const val MAX_ALERT_DURATION_MS = 90_000L
    }
}

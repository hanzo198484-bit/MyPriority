package com.mypriority.app

import android.app.Notification
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class PrioritySmsListener : NotificationListenerService() {
    private lateinit var audio: AudioManager
    private lateinit var notificationManager: NotificationManager
    private var ringtone: Ringtone? = null
    private var oldAlarmVolume = 0
    private var oldDnd = NotificationManager.INTERRUPTION_FILTER_ALL
    private var changedDnd = false
    private val handler = Handler(Looper.getMainLooper())
    private val restoreTask = Runnable { restoreAlert() }
    private val seen = LinkedHashMap<String, Long>()

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AUDIO_SERVICE) as AudioManager
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        TelegramClientManager.get(this).startIfConfigured()
        // Import currently visible Telegram notifications too. This helps after the
        // user grants Notification Access while messages are already waiting.
        try {
            activeNotifications?.forEach { processNotification(it, allowAlert = false) }
        } catch (e: Exception) {
            Log.w(TAG, "Could not inspect active notifications", e)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        processNotification(sbn, allowAlert = true)
    }

    private fun processNotification(sbn: StatusBarNotification, allowAlert: Boolean) {
        if (sbn.isOngoing || sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val isSms = sbn.packageName in SMS_PACKAGES
        val isTelegram = sbn.packageName in TELEGRAM_PACKAGES
        if (!isSms && !isTelegram) return

        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val extras = sbn.notification.extras ?: Bundle.EMPTY
        val title = extractChatTitle(extras, sbn)
        val text = extractMessageText(extras)

        // Chat discovery must not depend on message preview visibility. Telegram
        // commonly hides message text while still exposing the conversation title.
        if (isTelegram && title.isNotBlank()) {
            rememberTelegramChat(title)
            Log.d(TAG, "Telegram notification: package=${sbn.packageName}, title=$title, hasText=${text.isNotBlank()}, category=${sbn.notification.category}")
        }

        // The global switch controls alerts, not discovery of Telegram conversations.
        if (!allowAlert || !prefs.getBoolean(KEY_ENABLED, false)) return
        if (isSms && !prefs.getBoolean(KEY_SMS_ENABLED, false)) return
        if (isTelegram && !prefs.getBoolean(KEY_TELEGRAM_ENABLED, false)) return
        if (title.isBlank() || (isSms && text.isBlank())) return

        if (isTelegram) {
            if (!isEnabledTelegramChat(title)) return
        } else if (!isPrioritySender(title)) {
            return
        }

        val fingerprint = if (isTelegram) {
            sbn.packageName + "|" + sbn.key + "|" + sbn.postTime + "|" + title.lowercase()
        } else {
            sbn.packageName + "|" + title.lowercase() + "|" + text.trim().lowercase()
        }
        val now = System.currentTimeMillis()
        synchronized(seen) {
            seen.entries.removeAll { now - it.value > DEDUPE_WINDOW_MS }
            if (seen.containsKey(fingerprint)) return
            seen[fingerprint] = now
            while (seen.size > 80) seen.remove(seen.keys.first())
        }
        playPriorityAlert()
    }

    private fun extractChatTitle(extras: Bundle, sbn: StatusBarNotification): String {
        val candidates = listOf(
            extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString(),
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        )
        return candidates.firstOrNull { !it.isNullOrBlank() }?.trim()
            ?: sbn.notification.tickerText?.toString()?.trim().orEmpty()
    }

    private fun extractMessageText(extras: Bundle): String {
        val candidates = listOf(
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()
        )
        val direct = candidates.firstOrNull { !it.isNullOrBlank() }?.trim()
        if (!direct.isNullOrBlank()) return direct

        // MessagingStyle notifications can carry messages even when EXTRA_TEXT is absent.
        if (Build.VERSION.SDK_INT >= 24) {
            val messages = Notification.MessagingStyle.Message.getMessagesFromBundleArray(
                extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            )
            return messages.lastOrNull()?.text?.toString()?.trim().orEmpty()
        }
        return ""
    }

    private fun rememberTelegramChat(title: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        synchronized(TELEGRAM_CHAT_LOCK) {
            val chats = readStringSet(prefs.getString(KEY_KNOWN_TELEGRAM_CHATS, "[]"))
            if (chats.add(cleanTitle)) {
                prefs.edit().putString(KEY_KNOWN_TELEGRAM_CHATS, toJson(chats)).apply()
                Log.i(TAG, "Added Telegram chat to MyPriority: $cleanTitle")
            }
        }
    }

    private fun isEnabledTelegramChat(title: String): Boolean {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        return title in readStringSet(prefs.getString(KEY_ENABLED_TELEGRAM_CHATS, "[]"))
    }

    private fun readStringSet(raw: String?): MutableSet<String> = try {
        val array = org.json.JSONArray(raw ?: "[]")
        (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }.toMutableSet()
    } catch (_: Exception) { mutableSetOf() }

    private fun toJson(values: Set<String>) = org.json.JSONArray().apply { values.forEach { put(it) } }.toString()

    private fun isPrioritySender(sender: String): Boolean {
        val contacts = ContactStore(this).all()
        val digits = sender.filter { it.isDigit() || it == '+' }
        if (digits.length >= 7 && contacts.any { PhoneMatcher.matches(it.number, digits) }) return true
        val normalizedName = sender.trim().lowercase()
        if (normalizedName.isBlank()) return false
        return contacts.any { it.name.trim().lowercase() == normalizedName }
    }

    private fun playPriorityAlert() {
        if (ringtone?.isPlaying == true) return
        try {
            val percent = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_ALERT_VOLUME_PERCENT, DEFAULT_ALERT_VOLUME_PERCENT).coerceIn(0, 100)
            if (percent == 0) return
            oldAlarmVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            changedDnd = notificationManager.isNotificationPolicyAccessGranted
            oldDnd = if (changedDnd) notificationManager.currentInterruptionFilter else NotificationManager.INTERRUPTION_FILTER_ALL
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, (max * percent / 100).coerceIn(1, max), 0)
            if (changedDnd) notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ringtone = uri?.let { RingtoneManager.getRingtone(this, it) }?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= 28) isLooping = false
                play()
            }
            if (ringtone?.isPlaying == true) handler.postDelayed(restoreTask, ALERT_DURATION_MS)
            else restoreAlert()
        } catch (e: Exception) {
            Log.e(TAG, "Could not play priority message alert", e)
            restoreAlert()
        }
    }

    private fun restoreAlert() {
        handler.removeCallbacks(restoreTask)
        try {
            ringtone?.let { if (it.isPlaying) it.stop() }
            ringtone = null
            audio.setStreamVolume(AudioManager.STREAM_ALARM, oldAlarmVolume, 0)
            if (changedDnd && notificationManager.isNotificationPolicyAccessGranted) {
                notificationManager.setInterruptionFilter(oldDnd)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not restore alert audio state", e)
        } finally {
            changedDnd = false
        }
    }

    override fun onListenerDisconnected() {
        restoreAlert()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        restoreAlert()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "MyPriorityTelegram"
        private const val PREFS = "mypriority_local"
        private const val KEY_ENABLED = "monitoring_enabled"
        private const val KEY_SMS_ENABLED = "sms_enabled"
        private const val KEY_TELEGRAM_ENABLED = "telegram_enabled"
        private const val KEY_ALERT_VOLUME_PERCENT = "priority_alert_volume_percent"
        private const val KEY_KNOWN_TELEGRAM_CHATS = "known_telegram_chats"
        private const val KEY_ENABLED_TELEGRAM_CHATS = "enabled_telegram_chats"
        private const val DEFAULT_ALERT_VOLUME_PERCENT = 70
        private val TELEGRAM_CHAT_LOCK = Any()
        private const val ALERT_DURATION_MS = 2_500L
        private const val DEDUPE_WINDOW_MS = 60_000L
        private val TELEGRAM_PACKAGES = setOf(
            "org.telegram.messenger",
            "org.telegram.messenger.beta",
            "org.telegram.plus",
            "org.thunderdog.challegram"
        )
        private val SMS_PACKAGES = setOf(
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.android.mms",
            "com.android.messaging"
        )
    }
}

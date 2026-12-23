package com.mypriority.app

import android.content.Context
import android.util.Log
import io.github.tdlibandroid.ktx.TdClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import org.drinkless.tdlib.TdApi
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Owns one TDLib session for the app process. The notification listener starts it
 * after Android grants notification access, so updates continue while the UI is closed.
 */
class TelegramClientManager private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var client: TdClient? = null
    @Volatile private var starting = false

    fun startIfConfigured() {
        val apiId = prefs.getInt(KEY_API_ID, 0)
        val apiHash = prefs.getString(KEY_API_HASH, null).orEmpty()
        if (apiId <= 0 || apiHash.isBlank()) {
            setAuthState("not_configured")
            return
        }
        synchronized(this) {
            if (client != null || starting) return
            starting = true
        }
        scope.launch {
            try {
                System.loadLibrary("tdjni")
                val directory = File(appContext.filesDir, "telegram-tdlib").apply { mkdirs() }
                val td = TdClient(
                    filesDir = directory.absolutePath,
                    apiId = apiId,
                    apiHash = apiHash
                )
                client = td
                setAuthState("initializing")
                // Subscribe before init(): the authorization-state update stream has no replay cache.
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    td.updates.collect { update -> handleUpdate(td, update) }
                }
                td.init()
            } catch (e: Exception) {
                Log.e(TAG, "TDLib initialization failed", e)
                setAuthState("error: ${e.message ?: "unknown"}")
                synchronized(this@TelegramClientManager) { starting = false }
            }
        }
    }

    private suspend fun handleUpdate(td: TdClient, update: TdApi.Update) {
        when (update) {
            is TdApi.UpdateAuthorizationState -> when (update.authorizationState) {
                is TdApi.AuthorizationStateWaitPhoneNumber -> setAuthState("wait_phone")
                is TdApi.AuthorizationStateWaitCode -> setAuthState("wait_code")
                is TdApi.AuthorizationStateWaitPassword -> setAuthState("wait_password")
                is TdApi.AuthorizationStateReady -> {
                    setAuthState("ready")
                    syncChats(td)
                }
                is TdApi.AuthorizationStateLoggingOut -> setAuthState("logging_out")
                is TdApi.AuthorizationStateClosing -> setAuthState("closing")
                is TdApi.AuthorizationStateClosed -> {
                    setAuthState("closed")
                    synchronized(this) { client = null; starting = false }
                }
            }
            is TdApi.UpdateNewChat -> saveChat(update.chat)
            is TdApi.UpdateChatTitle -> {
                val chat = try { td.send(TdApi.GetChat(update.chatId)) as? TdApi.Chat } catch (_: Exception) { null }
                if (chat != null) saveChat(chat, update.title)
            }
        }
    }

    private suspend fun syncChats(td: TdClient) {
        setSyncStatus("syncing")
        try {
            val result = td.send(TdApi.GetChats(TdApi.ChatListMain(), 1000))
            if (result is TdApi.Chats) {
                result.chatIds.forEach { id ->
                    val chat = td.send(TdApi.GetChat(id)) as? TdApi.Chat
                    if (chat != null) saveChat(chat)
                }
            }
            val archived = td.send(TdApi.GetChats(TdApi.ChatListArchive(), 1000))
            if (archived is TdApi.Chats) {
                archived.chatIds.forEach { id ->
                    val chat = td.send(TdApi.GetChat(id)) as? TdApi.Chat
                    if (chat != null) saveChat(chat)
                }
            }
            setSyncStatus("synced")
        } catch (e: Exception) {
            Log.e(TAG, "Telegram chat synchronization failed", e)
            setSyncStatus("sync_error")
        }
    }

    private fun saveChat(chat: TdApi.Chat, titleOverride: String? = null) {
        val title = (titleOverride ?: chat.title).trim()
        if (title.isBlank()) return
        synchronized(CHAT_LOCK) {
            val records = readRecords()
            val item = JSONObject()
                .put("id", chat.id)
                .put("title", title)
                .put("type", chat.type.javaClass.simpleName)
            records.put(chat.id.toString(), item)
            val array = JSONArray()
            records.values.sortedBy { it.optString("title").lowercase() }.forEach { array.put(it) }
            prefs.edit()
                .putString(KEY_TELEGRAM_CHAT_RECORDS, array.toString())
                .putString(KEY_KNOWN_TELEGRAM_CHATS, JSONArray().apply {
                    records.values.forEach { put(it.optString("title")) }
                }.toString())
                .apply()
            refreshEnabledTitles(records)
        }
    }

    private fun readRecords(): MutableMap<String, JSONObject> {
        val result = linkedMapOf<String, JSONObject>()
        try {
            val array = JSONArray(prefs.getString(KEY_TELEGRAM_CHAT_RECORDS, "[]"))
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val id = item.optLong("id")
                if (id != 0L && item.optString("title").isNotBlank()) result[id.toString()] = item
            }
        } catch (_: Exception) { }
        return result
    }

    private fun refreshEnabledTitles(records: Map<String, JSONObject>) {
        val selected = try {
            val array = JSONArray(prefs.getString(KEY_ENABLED_TELEGRAM_CHAT_IDS, "[]"))
            (0 until array.length()).map { array.optString(it) }.toSet()
        } catch (_: Exception) { emptySet() }
        val names = JSONArray()
        selected.forEach { id -> records[id]?.optString("title")?.takeIf { it.isNotBlank() }?.let(names::put) }
        prefs.edit().putString(KEY_ENABLED_TELEGRAM_CHATS, names.toString()).apply()
    }

    fun submitPhone(phone: String) = sendAuth(TdApi.SetAuthenticationPhoneNumber(phone.trim(), null))
    fun submitCode(code: String) = sendAuth(TdApi.CheckAuthenticationCode(code.trim()))
    fun submitPassword(password: String) = sendAuth(TdApi.CheckAuthenticationPassword(password))

    private fun sendAuth(function: TdApi.Function<out TdApi.Object>) {
        val td = client
        if (td == null) {
            startIfConfigured()
            setAuthState("initializing")
            return
        }
        scope.launch {
            try { td.send(function) }
            catch (e: Exception) {
                Log.e(TAG, "Telegram authorization request failed", e)
                setAuthState("auth_error: ${e.message ?: "unknown"}")
            }
        }
    }

    fun syncNow() {
        val td = client
        if (td == null) startIfConfigured()
        else scope.launch { syncChats(td) }
    }

    private fun setAuthState(value: String) {
        prefs.edit().putString(KEY_TELEGRAM_AUTH_STATE, value).apply()
    }

    private fun setSyncStatus(value: String) {
        prefs.edit().putString(KEY_TELEGRAM_SYNC_STATUS, value).apply()
    }

    companion object {
        private const val TAG = "MyPriorityTDLib"
        private const val PREFS = "mypriority_local"
        private const val KEY_API_ID = "telegram_api_id"
        private const val KEY_API_HASH = "telegram_api_hash"
        private const val KEY_TELEGRAM_AUTH_STATE = "telegram_auth_state"
        private const val KEY_TELEGRAM_SYNC_STATUS = "telegram_sync_status"
        private const val KEY_TELEGRAM_CHAT_RECORDS = "telegram_chat_records"
        private const val KEY_KNOWN_TELEGRAM_CHATS = "known_telegram_chats"
        private const val KEY_ENABLED_TELEGRAM_CHATS = "enabled_telegram_chats"
        private const val KEY_ENABLED_TELEGRAM_CHAT_IDS = "enabled_telegram_chat_ids"
        private val CHAT_LOCK = Any()
        @Volatile private var instance: TelegramClientManager? = null

        fun get(context: Context): TelegramClientManager =
            instance ?: synchronized(this) {
                instance ?: TelegramClientManager(context).also { instance = it }
            }
    }
}

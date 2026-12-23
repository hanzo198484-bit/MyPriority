package com.mypriority.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.view.View
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var contactsBox: LinearLayout
    private lateinit var masterSwitch: Switch
    private lateinit var smsSwitch: Switch
    private lateinit var telegramSwitch: Switch
    private lateinit var telegramChatsBox: LinearLayout
    private lateinit var telegramStatus: TextView
    private lateinit var volumeValue: TextView
    private val store by lazy { ContactStore(this) }
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        buildScreen()
        renderContacts()
        if (intent?.action == ACTION_WIDGET_TOGGLE) toggleMonitoring()
    }

    override fun onResume() {
        super.onResume()
        if (::root.isInitialized) {
            syncControls()
            TelegramClientManager.get(this).startIfConfigured()
        }
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { setBackgroundColor(BG) }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(28))
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(label("MYPRIORITY", 13, CYAN, true).apply { letterSpacing = 0.18f })
        root.addView(label("Важные люди\nвсегда дозвонятся.", 29, WHITE, true).apply {
            setPadding(0, dp(12), 0, dp(8))
        })
        root.addView(label("Связь с теми, кто действительно важен.", 14, MUTED, false))

        val statusCard = card()
        statusCard.addView(label("МОНИТОРИНГ", 11, CYAN, true))
        masterSwitch = Switch(this).apply {
            text = "MyPriority включён"
            textSize = 17f
            setTextColor(WHITE)
            applySwitchStyle(this)
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, checked ->
                if (checked) enableMonitoring() else disableMonitoring()
            }
        }
        statusCard.addView(masterSwitch)
        statusCard.addView(label("Выключение полностью останавливает мониторинг и возвращает временно изменённые настройки звука.", 12, MUTED, false))
        statusCard.addView(label("", 13, CYAN, true).apply { tag = "status"; setPadding(0, dp(8), 0, 0) })
        root.addView(statusCard, marginTop(22))

        val permissions = card()
        permissions.addView(label("Разрешения", 18, WHITE, true))
        permissions.addView(label("Доступы устройства", 11, CYAN, true).apply {
            setPadding(0, dp(5), 0, dp(2))
            letterSpacing = 0.08f
        })
        permissions.addView(label("Проверяем, какие функции доступны MyPriority.", 12, MUTED, false))
        permissions.addView(permissionStatusRow("phone_access"), marginTop(10))
        permissions.addView(permissionStatusRow("dnd_access"), marginTop(7))
        permissions.addView(permissionStatusRow("notification_access"), marginTop(7))
        permissions.addView(actionButton("Разрешения звонков и контактов") { requestPermissionsIfNeeded() }, marginTop(14))
        permissions.addView(actionButton("Настроить обход «Не беспокоить»") { openDndSettings() }, marginTop(8))
        root.addView(permissions, marginTop(14))

        val messages = card()
        messages.addView(label("Приоритетные SMS", 18, WHITE, true))
        smsSwitch = Switch(this).apply {
            text = "Оповещать о сообщениях"
            textSize = 15f
            setTextColor(WHITE)
            applySwitchStyle(this)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(KEY_SMS_ENABLED, checked).apply()
                if (checked) openNotificationAccess()
            }
        }
        messages.addView(smsSwitch)
        messages.addView(label("Для приоритетных SMS MyPriority должен получать уведомления Android. При включении переключателя откроются настройки специального доступа.", 12, MUTED, false))
        messages.addView(actionButton("Открыть настройки уведомлений") { openNotificationAccess() }, marginTop(10))
        root.addView(messages, marginTop(14))

        val telegram = card()
        telegram.addView(label("Приоритетные сообщения Telegram", 18, WHITE, true))
        telegramSwitch = Switch(this).apply {
            text = "Оповещать о выбранных чатах"
            textSize = 15f
            setTextColor(WHITE)
            applySwitchStyle(this)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(KEY_TELEGRAM_ENABLED, checked).apply()
                if (checked) openNotificationAccess()
                renderTelegramChats()
            }
        }
        telegram.addView(telegramSwitch)
        telegram.addView(label("Подключите свой аккаунт Telegram, чтобы MyPriority загрузил уже существующие личные чаты, группы и каналы. Авторизация проходит напрямую через Telegram, а данные сессии хранятся локально на телефоне.", 12, MUTED, false))
        telegram.addView(actionButton("Подключить Telegram") { connectTelegram() }, marginTop(10))
        telegram.addView(actionButton("Изменить API-данные") { showTelegramCredentialsDialog() }, marginTop(8))
        telegram.addView(actionButton("Продолжить вход / синхронизировать") { continueTelegramAuth() }, marginTop(8))
        telegramStatus = label("", 12, CYAN, false).apply { setPadding(0, dp(9), 0, dp(2)) }
        telegram.addView(telegramStatus)
        telegramChatsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        telegram.addView(telegramChatsBox, marginTop(8))
        root.addView(telegram, marginTop(14))

        val volume = card()
        volume.addView(label("Громкость приоритетного сигнала", 18, WHITE, true))
        volumeValue = label("70%", 22, CYAN, true).apply { setPadding(0, dp(8), 0, 0) }
        volume.addView(volumeValue)
        val volumeSeek = SeekBar(this).apply {
            max = 100
            progress = prefs.getInt(KEY_ALERT_VOLUME_PERCENT, DEFAULT_ALERT_VOLUME_PERCENT).coerceIn(0, 100)
            progressTintList = ColorStateList.valueOf(CYAN)
            thumbTintList = ColorStateList.valueOf(CYAN)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    volumeValue.text = "$progress%"
                    if (fromUser) prefs.edit().putInt(KEY_ALERT_VOLUME_PERCENT, progress).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        volume.addView(volumeSeek, marginTop(4))
        volume.addView(label("Единая громкость для звонков, SMS и выбранных чатов Telegram. Применяется только на время сигнала, затем прежняя громкость телефона восстанавливается. 0% отключает звук MyPriority.", 12, MUTED, false))
        root.addView(volume, marginTop(14))

        val contacts = card()
        contacts.addView(label("Приоритетные контакты", 18, WHITE, true))
        contacts.addView(label("Только люди из этого списка смогут включить особый сигнал.", 13, MUTED, false))
        val addContactPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(CARD_INNER, 14, STROKE)
        }
        addContactPanel.addView(label("Выберите человека из телефонной книги", 13, WHITE, true))
        addContactPanel.addView(
            label("Имя и номер добавятся автоматически. Повторно добавлять один номер не нужно.", 11, MUTED, false),
            marginTop(4)
        )
        addContactPanel.addView(
            actionButton("＋  Выбрать контакт") { pickContact() },
            marginTop(10)
        )
        contacts.addView(addContactPanel, marginTop(12))
        contactsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contacts.addView(contactsBox, marginTop(8))
        root.addView(contacts, marginTop(14))

        root.addView(label("Работает локально. Контакты остаются на устройстве.", 12, MUTED, false).apply {
            setPadding(dp(4), dp(18), dp(4), 0)
        })
    }

    private fun syncControls() {
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        masterSwitch.setOnCheckedChangeListener(null)
        masterSwitch.isChecked = enabled
        masterSwitch.text = if (enabled) "MyPriority включён" else "MyPriority выключен"
        masterSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked) enableMonitoring() else disableMonitoring()
        }
        smsSwitch.setOnCheckedChangeListener(null)
        smsSwitch.isChecked = prefs.getBoolean(KEY_SMS_ENABLED, false)
        smsSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(KEY_SMS_ENABLED, checked).apply()
            if (checked) openNotificationAccess()
        }
        telegramSwitch.setOnCheckedChangeListener(null)
        telegramSwitch.isChecked = prefs.getBoolean(KEY_TELEGRAM_ENABLED, false)
        telegramSwitch.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(KEY_TELEGRAM_ENABLED, checked).apply()
            if (checked) openNotificationAccess()
            renderTelegramChats()
        }
        volumeValue.text = "${prefs.getInt(KEY_ALERT_VOLUME_PERCENT, DEFAULT_ALERT_VOLUME_PERCENT).coerceIn(0, 100)}%"
        updateStatus()
        renderTelegramChats()
        MyPriorityWidgetProvider.updateAll(this)
    }

    private fun updateStatus() {
        val status = root.findViewWithTag<TextView>("status") ?: return
        val required = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
        val granted = required.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
        status.text = when {
            !granted -> "Сначала предоставьте разрешения"
            prefs.getBoolean(KEY_ENABLED, false) -> "Активен и ждёт приоритетный звонок"
            else -> "Все функции приостановлены"
        }
        updatePermissionRow("phone_access", "Звонки и контакты", granted)
        val dndGranted = Build.VERSION.SDK_INT < 23 ||
            (getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true)
        updatePermissionRow("dnd_access", "Обход «Не беспокоить»", dndGranted)
        val listeners = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        val notificationGranted = listeners.contains(packageName)
        updatePermissionRow("notification_access", "Уведомления для SMS и Telegram", notificationGranted)
    }

    private fun requestPermissionsIfNeeded() {
        val required = mutableListOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= 33) required += Manifest.permission.POST_NOTIFICATIONS
        val missing = required.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) enableMonitoring()
        else ActivityCompat.requestPermissions(this, missing.toTypedArray(), REQUEST_PERMISSIONS)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            val core = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
            if (core.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }) enableMonitoring()
            else Toast.makeText(this, "Не все обязательные разрешения предоставлены.", Toast.LENGTH_LONG).show()
            syncControls()
        }
    }

    private fun toggleMonitoring() {
        if (prefs.getBoolean(KEY_ENABLED, false)) disableMonitoring() else enableMonitoring()
    }

    private fun enableMonitoring() {
        val required = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
        if (!required.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }) {
            requestPermissionsIfNeeded()
            return
        }
        try {
            prefs.edit().putBoolean(KEY_ENABLED, true).apply()
            val intent = Intent(this, CallMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= 26) ContextCompat.startForegroundService(this, intent) else startService(intent)
            syncControls()
            Toast.makeText(this, "MyPriority включён", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            prefs.edit().putBoolean(KEY_ENABLED, false).apply()
            syncControls()
            Toast.makeText(this, "Не удалось запустить мониторинг", Toast.LENGTH_LONG).show()
        }
    }

    private fun disableMonitoring() {
        prefs.edit().putBoolean(KEY_ENABLED, false).apply()
        stopService(Intent(this, CallMonitorService::class.java))
        syncControls()
        Toast.makeText(this, "MyPriority выключен", Toast.LENGTH_SHORT).show()
    }

    private fun openDndSettings() {
        if (Build.VERSION.SDK_INT >= 23) startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }

    private fun openNotificationAccess() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun pickContact() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissionsIfNeeded()
            return
        }
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI), PICK_CONTACT)
    }

    @Deprecated("Legacy contact picker result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_CONTACT || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val name = cursor.getString(0) ?: "Контакт"
                val number = cursor.getString(1) ?: ""
                if (store.add(PriorityContact(name, number))) {
                    renderContacts()
                    Toast.makeText(this, "Контакт добавлен", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(this, "Этот номер уже есть в списке", Toast.LENGTH_SHORT).show()
            }
        } finally { cursor?.close() }
    }

    private fun renderContacts() {
        if (!::contactsBox.isInitialized) return
        contactsBox.removeAllViews()
        val all = store.all()
        if (all.isEmpty()) {
            val emptyState = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(14), dp(14), dp(14))
                background = rounded(CARD_INNER, 14, STROKE)
            }
            emptyState.addView(label("Пока нет приоритетных контактов", 13, WHITE, true))
            emptyState.addView(
                label("Добавьте контакт, чтобы он мог связаться с вами даже в тихом режиме.", 11, MUTED, false),
                marginTop(5)
            )
            contactsBox.addView(emptyState, marginTop(4))
        } else all.forEach { contact ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(13), dp(14), dp(13))
                background = rounded(CARD_INNER, 14, STROKE)
                setOnLongClickListener {
                    store.remove(contact.number); renderContacts()
                    Toast.makeText(this@MainActivity, "Контакт удалён", Toast.LENGTH_SHORT).show()
                    true
                }
            }
            row.addView(label(contact.name, 15, WHITE, true))
            row.addView(label(contact.number, 12, MUTED, false), marginTop(3))
            row.addView(label("Удерживайте карточку для удаления", 10, CYAN, false), marginTop(7))
            contactsBox.addView(row, marginTop(8))
        }
    }

    private fun renderTelegramChats() {
        if (!::telegramChatsBox.isInitialized) return
        telegramChatsBox.removeAllViews()
        val authState = prefs.getString(KEY_TELEGRAM_AUTH_STATE, "not_configured").orEmpty()
        val syncState = prefs.getString(KEY_TELEGRAM_SYNC_STATUS, "idle").orEmpty()
        telegramStatus.text = when (authState) {
            "not_configured" -> "Telegram ещё не подключён."
            "initializing" -> "Подключаемся к Telegram…"
            "wait_phone" -> "Telegram готов. Нажмите «Продолжить вход» и введите номер телефона."
            "wait_code" -> "Ожидается код подтверждения Telegram."
            "wait_password" -> "Требуется пароль двухэтапной проверки Telegram."
            "wait_email" -> "Telegram запросил адрес электронной почты для подтверждения."
            "wait_email_code" -> "Ожидается код подтверждения, отправленный на электронную почту."
            "ready" -> when (syncState) {
                "syncing" -> "Аккаунт подключён. Загружаем чаты…"
                "synced" -> "Аккаунт подключён. Список чатов синхронизирован."
                "sync_error" -> "Аккаунт подключён, но синхронизация не завершилась. Повторите попытку."
                else -> "Аккаунт Telegram подключён."
            }
            else -> "Состояние Telegram: $authState"
        }

        val records = mutableListOf<Pair<String, String>>()
        try {
            val array = org.json.JSONArray(prefs.getString(KEY_TELEGRAM_CHAT_RECORDS, "[]") ?: "[]")
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val id = item.optLong("id").toString()
                val title = item.optString("title").trim()
                if (id != "0" && title.isNotBlank()) records.add(id to title)
            }
        } catch (_: Exception) { }
        val selected = try {
            val array = org.json.JSONArray(prefs.getString(KEY_ENABLED_TELEGRAM_CHAT_IDS, "[]") ?: "[]")
            (0 until array.length()).map { array.optString(it) }.toMutableSet()
        } catch (_: Exception) { mutableSetOf<String>() }

        if (records.isEmpty()) {
            val legacy = try {
                val array = org.json.JSONArray(prefs.getString(KEY_KNOWN_TELEGRAM_CHATS, "[]") ?: "[]")
                (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }
            } catch (_: Exception) { emptyList() }
            if (legacy.isEmpty()) {
                telegramChatsBox.addView(label("Список чатов пока пуст. После подключения Telegram здесь появятся существующие переписки.", 12, MUTED, false))
                return
            }
            legacy.distinct().sorted().forEach { chat ->
                val enabled = readStringSet(KEY_ENABLED_TELEGRAM_CHATS)
                telegramChatsBox.addView(Switch(this).apply {
                    text = chat
                    textSize = 14f
                    setTextColor(WHITE)
                    applySwitchStyle(this)
                    isChecked = chat in enabled
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) enabled.add(chat) else enabled.remove(chat)
                        writeStringSet(KEY_ENABLED_TELEGRAM_CHATS, enabled)
                    }
                }, marginTop(5))
            }
            return
        }

        records.sortedBy { it.second.lowercase() }.forEach { (id, title) ->
            telegramChatsBox.addView(Switch(this).apply {
                text = title
                textSize = 14f
                setTextColor(WHITE)
                applySwitchStyle(this)
                isChecked = id in selected
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selected.add(id) else selected.remove(id)
                    prefs.edit().putString(KEY_ENABLED_TELEGRAM_CHAT_IDS, org.json.JSONArray().apply {
                        selected.forEach { put(it) }
                    }.toString()).apply()
                    val selectedTitles = records.filter { it.first in selected }.map { it.second }.toSet()
                    writeStringSet(KEY_ENABLED_TELEGRAM_CHATS, selectedTitles)
                }
            }, marginTop(5))
        }
    }

    private fun connectTelegram() {
        val apiId = prefs.getInt(KEY_TELEGRAM_API_ID, 0)
        val encryptedHash = prefs.getString(KEY_TELEGRAM_API_HASH, null).orEmpty()
        val credentialsReady = try {
            apiId > 0 && encryptedHash.isNotBlank() && TelegramSecretStore.decrypt(encryptedHash).isNotBlank()
        } catch (_: Exception) { false }

        if (credentialsReady) {
            TelegramClientManager.get(this).startIfConfigured()
            Toast.makeText(this, "Подключаем Telegram. Затем нажмите «Продолжить вход».", Toast.LENGTH_LONG).show()
            renderTelegramChats()
        } else {
            showTelegramCredentialsDialog()
        }
    }

    private fun showTelegramCredentialsDialog() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        panel.addView(label("Получите api_id и api_hash на my.telegram.org → API development tools. Это ключи приложения, а не пароль вашего Telegram-аккаунта.", 13, MUTED, false))
        val idInput = EditText(this).apply {
            hint = "api_id"
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            prefs.getInt(KEY_TELEGRAM_API_ID, 0).takeIf { it > 0 }?.let { setText(it.toString()) }
        }
        val hashInput = EditText(this).apply {
            hint = "api_hash"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
        }
        panel.addView(idInput, marginTop(10))
        panel.addView(hashInput, marginTop(4))
        AlertDialog.Builder(this)
            .setTitle("Настройка Telegram API")
            .setView(panel)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Сохранить") { _, _ ->
                val id = idInput.text.toString().trim().toIntOrNull()
                val hash = hashInput.text.toString().trim()
                if (id == null || id <= 0 || hash.isBlank()) {
                    Toast.makeText(this, "Проверьте api_id и api_hash", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                prefs.edit().putInt(KEY_TELEGRAM_API_ID, id)
                    .putString(KEY_TELEGRAM_API_HASH, TelegramSecretStore.encrypt(hash)).apply()
                TelegramClientManager.get(this).startIfConfigured()
                renderTelegramChats()
                Toast.makeText(this, "Данные сохранены. Подождите подключения и продолжите вход.", Toast.LENGTH_LONG).show()
            }
            .show()
    }

    private fun continueTelegramAuth() {
        val manager = TelegramClientManager.get(this)
        manager.startIfConfigured()
        when (prefs.getString(KEY_TELEGRAM_AUTH_STATE, "not_configured")) {
            "wait_phone" -> promptTelegramInput("Номер телефона Telegram", "+7…", InputType.TYPE_CLASS_PHONE) {
                manager.submitPhone(it)
            }
            "wait_code" -> promptTelegramInput("Код подтверждения", "Код из Telegram", InputType.TYPE_CLASS_NUMBER) {
                manager.submitCode(it)
            }
            "wait_password" -> promptTelegramInput("Пароль двухэтапной проверки", "Пароль", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD) {
                manager.submitPassword(it)
            }
            "wait_email" -> promptTelegramInput("Электронная почта Telegram", "name@example.com", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS) {
                manager.submitEmail(it)
            }
            "wait_email_code" -> promptTelegramInput("Код из письма Telegram", "Код подтверждения", InputType.TYPE_CLASS_NUMBER) {
                manager.submitEmailCode(it)
            }
            "ready" -> {
                manager.syncNow()
                Toast.makeText(this, "Синхронизация чатов запущена", Toast.LENGTH_SHORT).show()
            }
            "not_configured" -> connectTelegram()
            else -> Toast.makeText(this, "Telegram ещё подключается. Подождите несколько секунд и повторите.", Toast.LENGTH_LONG).show()
        }
        renderTelegramChats()
    }

    private fun promptTelegramInput(title: String, hint: String, inputType: Int, submit: (String) -> Unit) {
        val input = EditText(this).apply {
            this.hint = hint
            this.inputType = inputType
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Продолжить") { _, _ ->
                val value = input.text.toString().trim()
                if (value.isNotBlank()) submit(value)
            }
            .show()
    }

    private fun readStringSet(key: String): MutableSet<String> = try {
        val array = org.json.JSONArray(prefs.getString(key, "[]") ?: "[]")
        (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }.toMutableSet()
    } catch (_: Exception) { mutableSetOf() }

    private fun writeStringSet(key: String, values: Set<String>) {
        prefs.edit().putString(key, org.json.JSONArray().apply { values.forEach { put(it) } }.toString()).apply()
    }

    private fun permissionStatusRow(tagName: String) = label("", 13, WHITE, true).apply {
        tag = tagName
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = rounded(CARD_INNER, 12)
        includeFontPadding = false
    }

    private fun updatePermissionRow(tagName: String, title: String, granted: Boolean) {
        root.findViewWithTag<TextView>(tagName)?.apply {
            text = (if (granted) "●" else "○") + "   " + title +
                if (granted) "  ·  доступ есть" else "  ·  не настроено"
            setTextColor(if (granted) CYAN else MUTED)
        }
    }

    private fun applySwitchStyle(control: Switch) {
        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf()
        )
        control.thumbTintList = ColorStateList(states, intArrayOf(CYAN, WHITE))
        control.trackTintList = ColorStateList(
            states,
            intArrayOf(Color.argb(105, 66, 217, 232), Color.argb(90, 145, 161, 177))
        )
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(16))
        background = rounded(CARD, 20, STROKE)
    }
    private fun label(text: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text; textSize = size.toFloat(); setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.create("sans-serif", Typeface.NORMAL)
        setLineSpacing(dp(2).toFloat(), 1f)
    }
    private fun actionButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 14f
        setTextColor(WHITE)
        minHeight = dp(48)
        minimumHeight = dp(48)
        setPadding(dp(14), 0, dp(14), 0)
        gravity = android.view.Gravity.CENTER
        includeFontPadding = false
        background = rounded(BUTTON, 14, CYAN)
        setOnClickListener { action() }
    }
    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); stroke?.let { setStroke(dp(1), it) }
    }
    private fun marginTop(value: Int) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(value) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val PREFS = "mypriority_local"
        private const val KEY_ENABLED = "monitoring_enabled"
        private const val KEY_SMS_ENABLED = "sms_enabled"
        private const val KEY_TELEGRAM_ENABLED = "telegram_enabled"
        private const val KEY_ALERT_VOLUME_PERCENT = "priority_alert_volume_percent"
        private const val KEY_KNOWN_TELEGRAM_CHATS = "known_telegram_chats"
        private const val KEY_ENABLED_TELEGRAM_CHATS = "enabled_telegram_chats"
        private const val KEY_ENABLED_TELEGRAM_CHAT_IDS = "enabled_telegram_chat_ids"
        private const val KEY_TELEGRAM_CHAT_RECORDS = "telegram_chat_records"
        private const val KEY_TELEGRAM_API_ID = "telegram_api_id"
        private const val KEY_TELEGRAM_API_HASH = "telegram_api_hash"
        private const val KEY_TELEGRAM_AUTH_STATE = "telegram_auth_state"
        private const val KEY_TELEGRAM_SYNC_STATUS = "telegram_sync_status"
        private const val DEFAULT_ALERT_VOLUME_PERCENT = 70
        const val ACTION_WIDGET_TOGGLE = "com.mypriority.app.action.WIDGET_TOGGLE"
        private const val REQUEST_PERMISSIONS = 100
        private const val PICK_CONTACT = 101
        private val BG = Color.rgb(9, 13, 19)
        private val CARD = Color.rgb(17, 24, 34)
        private val CARD_INNER = Color.rgb(23, 32, 44)
        private val BUTTON = Color.rgb(23, 57, 70)
        private val STROKE = Color.rgb(42, 91, 108)
        private val CYAN = Color.rgb(66, 217, 232)
        private val WHITE = Color.rgb(239, 245, 250)
        private val MUTED = Color.rgb(145, 161, 177)
    }
}

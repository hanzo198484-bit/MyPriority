package com.mypriority.app

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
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
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var contactsBox: LinearLayout
    private val store by lazy { ContactStore(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(9, 13, 19)
        window.navigationBarColor = Color.rgb(9, 13, 19)
        buildScreen()
        renderContacts()
    }

    override fun onResume() {
        super.onResume()
        if (::root.isInitialized) updateStatus()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { setBackgroundColor(BG) }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(30))
        }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(label("MYPRIORITY", 13, CYAN, true).apply { letterSpacing = 0.18f })
        root.addView(label("Важные люди\nвсегда дозвонятся.", 30, WHITE, true).apply {
            setPadding(0, dp(12), 0, dp(8))
        })
        root.addView(label("Приоритетные звонки даже в беззвучном режиме.", 14, MUTED, false))

        val statusCard = card()
        statusCard.addView(label("МОНИТОРИНГ", 11, CYAN, true))
        val status = label("", 16, WHITE, true).apply { tag = "status" }
        statusCard.addView(status)
        statusCard.addView(label("Работает локально. Список контактов хранится на устройстве.", 12, MUTED, false))
        root.addView(statusCard, marginTop(24))

        val permissions = card()
        permissions.addView(label("Необходимые разрешения", 18, WHITE, true))
        permissions.addView(label("Доступ к состоянию звонка и контактам нужен, чтобы распознать выбранного человека.", 13, MUTED, false))
        permissions.addView(actionButton("Проверить разрешения") { requestPermissionsIfNeeded() }, marginTop(14))
        permissions.addView(actionButton("Разрешить обход «Не беспокоить»") { openDndSettings() }, marginTop(8))
        root.addView(permissions, marginTop(14))

        val contacts = card()
        contacts.addView(label("Приоритетные контакты", 18, WHITE, true))
        contacts.addView(label("Только люди из этого списка смогут включить особый сигнал.", 13, MUTED, false))
        contacts.addView(actionButton("+ Добавить контакт") { pickContact() }, marginTop(12))
        contactsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contacts.addView(contactsBox, marginTop(8))
        root.addView(contacts, marginTop(14))

        root.addView(label("Сейчас реализуется базовый режим приоритетных звонков. Поддержка сообщений и профили появятся отдельными этапами.", 12, MUTED, false).apply {
            setPadding(dp(4), dp(18), dp(4), 0)
        })
    }

    private fun updateStatus() {
        val view = root.findViewWithTag<TextView>("status") ?: return
        val required = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
        val granted = required.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
        val active = getSharedPreferences("mypriority_local", MODE_PRIVATE).getBoolean("monitoring_enabled", false)
        view.text = when {
            !granted -> "Нужны разрешения"
            active -> "Ожидание приоритетного звонка"
            else -> "Мониторинг не запущен"
        }
    }

    private fun requestPermissionsIfNeeded() {
        val required = mutableListOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= 33) required += Manifest.permission.POST_NOTIFICATIONS
        val missing = required.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            startMonitoring()
        } else {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), REQUEST_PERMISSIONS)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            val corePermissions = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS)
            val coreGranted = corePermissions.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
            if (coreGranted) startMonitoring()
            else Toast.makeText(this, "Нужны разрешения на состояние звонков, журнал вызовов и контакты.", Toast.LENGTH_LONG).show()
            updateStatus()
        }
    }

    private fun startMonitoring() {
        val intent = Intent(this, CallMonitorService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= 26) ContextCompat.startForegroundService(this, intent) else startService(intent)
            getSharedPreferences("mypriority_local", MODE_PRIVATE).edit().putBoolean("monitoring_enabled", true).apply()
            updateStatus()
            Toast.makeText(this, "Мониторинг запущен", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Не удалось запустить мониторинг", Toast.LENGTH_LONG).show()
        }
    }

    private fun openDndSettings() {
        if (Build.VERSION.SDK_INT >= 23) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
    }

    private fun pickContact() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissionsIfNeeded()
            return
        }
        val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
        @Suppress("DEPRECATION")
        startActivityForResult(intent, PICK_CONTACT)
    }

    @Deprecated("Legacy contact picker result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK_CONTACT || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(uri, arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ), null, null, null)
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
            contactsBox.addView(label("Пока список пуст", 13, MUTED, false).apply { setPadding(0, dp(12), 0, dp(4)) })
        } else all.forEach { contact ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(11), dp(12), dp(11))
                background = rounded(CARD_INNER, 14)
                isLongClickable = true
                setOnLongClickListener {
                    store.remove(contact.number)
                    renderContacts()
                    Toast.makeText(this@MainActivity, "Контакт удалён", Toast.LENGTH_SHORT).show()
                    true
                }
            }
            row.addView(label(contact.name, 15, WHITE, true))
            row.addView(label(contact.number, 12, MUTED, false))
            row.addView(label("Удерживайте, чтобы удалить", 10, CYAN, false))
            contactsBox.addView(row, marginTop(7))
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(17), dp(16), dp(17))
        background = rounded(CARD, 20, STROKE)
    }
    private fun label(text: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.create("sans-serif", Typeface.NORMAL)
        setLineSpacing(dp(2).toFloat(), 1f)
    }
    private fun actionButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 14f
        setTextColor(WHITE)
        background = rounded(BUTTON, 14, CYAN)
        setOnClickListener { action() }
    }
    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        stroke?.let { setStroke(dp(1), it) }
    }
    private fun marginTop(value: Int) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(value) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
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

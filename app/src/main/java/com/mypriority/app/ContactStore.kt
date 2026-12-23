package com.mypriority.app
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
class ContactStore(context: Context) {
    private val prefs = context.getSharedPreferences("mypriority_local", Context.MODE_PRIVATE)
    fun all(): List<PriorityContact> {
        val raw = prefs.getString(KEY_CONTACTS, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val name = item.optString("name").trim()
                val number = normalize(item.optString("number"))
                if (number.isBlank()) null else PriorityContact(name.ifBlank { number }, number)
            }
        } catch (_: Exception) { emptyList() }
    }
    fun add(contact: PriorityContact): Boolean {
        val number = normalize(contact.number)
        if (number.isBlank()) return false
        val current = all().toMutableList()
        if (current.any { it.number == number }) return false
        current += contact.copy(number = number)
        save(current)
        return true
    }
    fun remove(number: String) { save(all().filterNot { it.number == normalize(number) }) }
    fun contains(number: String?): Boolean {
        val normalized = normalize(number.orEmpty())
        return normalized.isNotBlank() && all().any { PhoneMatcher.matches(it.number, normalized) }
    }
    private fun save(contacts: List<PriorityContact>) {
        val array = JSONArray()
        contacts.forEach { array.put(JSONObject().put("name", it.name).put("number", it.number)) }
        prefs.edit().putString(KEY_CONTACTS, array.toString()).apply()
    }
    companion object {
        private const val KEY_CONTACTS = "priority_contacts"
        fun normalize(value: String): String = value.filter { it.isDigit() || it == '+' }
    }
}
object PhoneMatcher {
    fun matches(first: String, second: String): Boolean {
        val a = ContactStore.normalize(first).filter(Char::isDigit)
        val b = ContactStore.normalize(second).filter(Char::isDigit)
        if (a.isBlank() || b.isBlank()) return false
        return a == b || (a.length >= 7 && b.length >= 7 && (a.endsWith(b.takeLast(10)) || b.endsWith(a.takeLast(10))))
    }
}

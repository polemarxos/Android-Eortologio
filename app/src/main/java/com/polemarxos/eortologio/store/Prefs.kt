package com.polemarxos.eortologio.store

import android.content.Context
import com.polemarxos.eortologio.data.Person
import com.polemarxos.eortologio.data.Wishes
import org.json.JSONArray
import org.json.JSONObject
import java.time.MonthDay

/** Any change → Android's automatic cloud backup is told about it. */
private val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
    runCatching { android.app.backup.BackupManager.dataChanged(com.polemarxos.eortologio.BuildConfig.APPLICATION_ID) }
}

enum class ThemeMode(val label: String) { SYSTEM("Όπως το σύστημα"), LIGHT("Ανοιχτό"), DARK("Σκούρο") }

/** Small settings and the people added by hand. Everything stays on the phone. */
class Prefs(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        .also { it.registerOnSharedPreferenceChangeListener(listener) }

    var theme: ThemeMode
        get() = runCatching { ThemeMode.valueOf(p.getString("theme", null)!!) }.getOrDefault(ThemeMode.SYSTEM)
        set(v) = p.edit().putString("theme", v.name).apply()
    var city: String
        get() = p.getString("city", "Αθήνα")!!
        set(v) = p.edit().putString("city", v).apply()
    var notify: Boolean
        get() = p.getBoolean("notify", true)
        set(v) = p.edit().putBoolean("notify", v).apply()
    /** Minutes after midnight. */
    var notifyAt: Int
        get() = p.getInt("notifyAt", 9 * 60)
        set(v) = p.edit().putInt("notifyAt", v).apply()
    var dayBefore: Boolean
        get() = p.getBoolean("dayBefore", false)
        set(v) = p.edit().putBoolean("dayBefore", v).apply()
    var notifyFeast: Boolean
        get() = p.getBoolean("notifyFeast", false)
        set(v) = p.edit().putBoolean("notifyFeast", v).apply()
    var notifyBirthdays: Boolean
        get() = p.getBoolean("notifyBirthdays", true)
        set(v) = p.edit().putBoolean("notifyBirthdays", v).apply()
    var notifyNameDays: Boolean
        get() = p.getBoolean("notifyNameDays", true)
        set(v) = p.edit().putBoolean("notifyNameDays", v).apply()
    var useContacts: Boolean
        get() = p.getBoolean("useContacts", true)
        set(v) = p.edit().putBoolean("useContacts", v).apply()
    var askedPermissions: Boolean
        get() = p.getBoolean("asked", false)
        set(v) = p.edit().putBoolean("asked", v).apply()
    /** Date (epoch day) whose notifications were already shown, so a restart doesn't repeat them. */
    var notifiedDay: Long
        get() = p.getLong("notifiedDay", 0)
        set(v) = p.edit().putLong("notifiedDay", v).apply()

    /** Look for a new version on GitHub by itself (on start and once a day). */
    var autoUpdate: Boolean
        get() = p.getBoolean("autoUpdate", true)
        set(v) = p.edit().putBoolean("autoUpdate", v).apply()
    var updateCheckedAt: Long
        get() = p.getLong("updateCheckedAt", 0)
        set(v) = p.edit().putLong("updateCheckedAt", v).apply()
    /** Version a notification was already shown for. */
    var updateNotified: String
        get() = p.getString("updateNotified", "")!!
        set(v) = p.edit().putString("updateNotified", v).apply()

    var nameDayWishes: List<String>
        get() = list("wishesName") ?: Wishes.nameDay
        set(v) = putList("wishesName", v)
    var birthdayWishes: List<String>
        get() = list("wishesBirth") ?: Wishes.birthday
        set(v) = putList("wishesBirth", v)

    private fun list(key: String): List<String>? = p.getString(key, null)?.let { s ->
        runCatching { JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrNull()
    }?.takeIf { it.isNotEmpty() }

    private fun putList(key: String, v: List<String>) =
        p.edit().putString(key, JSONArray(v.filter { it.isNotBlank() }).toString()).apply()

    /** Calendar name chosen for a contact whose first name isn't recognised (contact key → name). */
    fun nameDayFor(key: String): String? = p.getString("nd:$key", null)
    fun setNameDayFor(key: String, name: String?) =
        p.edit().apply { if (name == null) remove("nd:$key") else putString("nd:$key", name) }.apply()

    var manual: List<Person>
        get() = runCatching {
            val a = JSONArray(p.getString("people", "[]"))
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Person(
                    key = o.getString("key"), name = o.getString("name"), given = o.optString("given"),
                    phone = o.optString("phone").ifBlank { null },
                    birthday = o.optString("birthday").ifBlank { null }?.let { MonthDay.parse("--$it") },
                    birthYear = o.optInt("year", 0).takeIf { it > 0 },
                    nameDay = o.optString("nameDay").ifBlank { null },
                )
            }
        }.getOrDefault(emptyList())
        set(v) {
            val a = JSONArray()
            for (x in v) a.put(JSONObject().apply {
                put("key", x.key); put("name", x.name); put("given", x.given); put("phone", x.phone ?: "")
                put("birthday", x.birthday?.toString()?.removePrefix("--") ?: ""); put("year", x.birthYear ?: 0)
                put("nameDay", x.nameDay ?: "")
            })
            p.edit().putString("people", a.toString()).apply()
        }
}

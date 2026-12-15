package com.polemarxos.eortologio.store

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import com.polemarxos.eortologio.data.Person
import java.time.MonthDay

/** Reads first names, birthdays and phone numbers from the phone's contacts. Nothing is copied or sent anywhere. */
object ContactsRepo {
    fun allowed(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Contacts plus people added by hand. */
    fun people(context: Context): List<Person> {
        val prefs = Prefs(context)
        val manual = prefs.manual
        if (!prefs.useContacts || !allowed(context)) return manual
        return runCatching { read(context, prefs) }.getOrDefault(emptyList()) + manual
    }

    private class Acc(var name: String = "", var given: String = "", var phone: String? = null,
                      var birthday: MonthDay? = null, var year: Int? = null)

    private fun read(context: Context, prefs: Prefs): List<Person> {
        val map = LinkedHashMap<Long, Acc>()
        val cols = arrayOf(
            ContactsContract.Data.CONTACT_ID, ContactsContract.Data.MIMETYPE, ContactsContract.Data.DISPLAY_NAME,
            ContactsContract.Data.DATA1, ContactsContract.Data.DATA2, ContactsContract.Data.DATA3,
        )
        val sel = "${ContactsContract.Data.MIMETYPE} IN (?,?,?)"
        val args = arrayOf(StructuredName.CONTENT_ITEM_TYPE, Event.CONTENT_ITEM_TYPE, Phone.CONTENT_ITEM_TYPE)
        context.contentResolver.query(ContactsContract.Data.CONTENT_URI, cols, sel, args, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val a = map.getOrPut(id) { Acc() }
                if (a.name.isEmpty()) a.name = c.getString(2).orEmpty()
                when (c.getString(1)) {
                    StructuredName.CONTENT_ITEM_TYPE -> c.getString(4)?.takeIf { it.isNotBlank() }?.let { a.given = it }
                    Phone.CONTENT_ITEM_TYPE -> if (a.phone == null) a.phone = c.getString(3)
                    Event.CONTENT_ITEM_TYPE -> if (c.getInt(4) == Event.TYPE_BIRTHDAY) parseDate(c.getString(3))?.let {
                        a.birthday = it.first; a.year = it.second
                    }
                }
            }
        }
        return map.filter { it.value.name.isNotBlank() }.map { (id, a) ->
            val key = "c:$id"
            Person(key, a.name, a.given.ifBlank { a.name.split(' ').first() }, a.phone, a.birthday, a.year, true, prefs.nameDayFor(key))
        }
    }

    /** Contact dates: "1990-12-06", "--12-06", "19901206", "06/12/1990". */
    fun parseDate(s: String?): Pair<MonthDay, Int?>? {
        val t = s?.trim() ?: return null
        Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(t)?.let { m ->
            val (y, mo, d) = m.destructured
            return runCatching { MonthDay.of(mo.toInt(), d.toInt()) to y.toInt().takeIf { it in 1801..2200 } }.getOrNull()
        }
        Regex("^--(\\d{1,2})-?(\\d{1,2})").find(t)?.let { m ->
            val (mo, d) = m.destructured
            return runCatching { MonthDay.of(mo.toInt(), d.toInt()) to null }.getOrNull()
        }
        Regex("^(\\d{4})(\\d{2})(\\d{2})$").find(t)?.let { m ->
            val (y, mo, d) = m.destructured
            return runCatching { MonthDay.of(mo.toInt(), d.toInt()) to y.toInt() }.getOrNull()
        }
        Regex("^(\\d{1,2})[/.](\\d{1,2})[/.](\\d{4})").find(t)?.let { m ->
            val (d, mo, y) = m.destructured
            return runCatching { MonthDay.of(mo.toInt(), d.toInt()) to y.toInt() }.getOrNull()
        }
        return null
    }
}

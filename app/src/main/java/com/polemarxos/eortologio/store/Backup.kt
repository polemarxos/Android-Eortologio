package com.polemarxos.eortologio.store

import android.app.backup.BackupManager
import android.content.Context
import android.net.Uri
import org.json.JSONObject

/**
 * Cloud save. Android backs up the settings and the people added by hand to the user's Google account by itself;
 * this also saves them to a file the user picks (Google Drive, OneDrive, the phone…) and restores them from it.
 */
object Backup {
    private const val FORMAT = "eortologio-backup"
    private val files = listOf("settings")

    fun toJson(context: Context): String {
        val root = JSONObject().put("format", FORMAT).put("version", 1)
        for (f in files) {
            val o = JSONObject()
            for ((k, v) in context.getSharedPreferences(f, Context.MODE_PRIVATE).all) {
                val t = when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is String -> "s"; else -> continue }
                o.put(k, JSONObject().put("t", t).put("v", v))
            }
            root.put(f, o)
        }
        return root.toString(2)
    }

    /** Returns the number of people added by hand that were restored, or throws if the file is not a backup. */
    fun fromJson(context: Context, text: String): Int {
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "Δεν είναι αντίγραφο του Εορτολογίου" }
        for (f in files) {
            val o = root.optJSONObject(f) ?: continue
            val e = context.getSharedPreferences(f, Context.MODE_PRIVATE).edit()
            for (k in o.keys()) {
                val x = o.getJSONObject(k)
                when (x.getString("t")) {
                    "b" -> e.putBoolean(k, x.getBoolean("v")); "i" -> e.putInt(k, x.getInt("v")); "l" -> e.putLong(k, x.getLong("v"))
                    "f" -> e.putFloat(k, x.getDouble("v").toFloat()); "s" -> e.putString(k, x.getString("v"))
                }
            }
            @Suppress("ApplySharedPref") e.commit()   // a restore must be on disk at once
        }
        changed(context)
        return Prefs(context).manual.size
    }

    fun save(context: Context, uri: Uri) {
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(toJson(context).toByteArray(Charsets.UTF_8)) }
    }

    fun restore(context: Context, uri: Uri): Int =
        fromJson(context, context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) })

    /** Tells Android there is something new for the automatic backup. */
    fun changed(context: Context) = runCatching { BackupManager(context).dataChanged() }
}

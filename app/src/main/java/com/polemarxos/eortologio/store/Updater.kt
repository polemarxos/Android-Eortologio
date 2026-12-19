package com.polemarxos.eortologio.store

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.polemarxos.eortologio.BuildConfig
import com.polemarxos.eortologio.R
import com.polemarxos.eortologio.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The app updates itself from its GitHub releases, without any store: it reads the latest release, downloads
 * Eortologio.apk, checks it against SHA256SUMS.txt and against the app's own package name and signing key,
 * and hands it to the Android package installer (the user confirms the install).
 */
object Updater {
    const val REPO = "polemarxos/Android-Eortologio"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    private const val CHANNEL = "updates"
    private const val NOTE_ID = 7001
    const val EXTRA_OPEN_UPDATE = "openUpdate"
    private const val CHECK_EVERY_MS = 12 * 60 * 60 * 1000L

    data class Release(val version: String, val notes: String, val apkUrl: String, val apkSize: Long, val sumsUrl: String?)

    /** "1.10.2" > "1.9.9"; a missing part counts as 0. */
    fun newer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = parts(remote); val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun parse(json: String): Release? {
        val o = JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val assets = o.optJSONArray("assets") ?: return null
        var apk: JSONObject? = null; var sums: String? = null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            when (a.optString("name")) {
                "Eortologio.apk" -> apk = a
                "SHA256SUMS.txt" -> sums = a.optString("browser_download_url")
            }
        }
        apk ?: return null
        return Release(o.optString("tag_name").removePrefix("v"), cleanNotes(o.optString("body")),
            apk.optString("browser_download_url"), apk.optLong("size"), sums)
    }

    /** Release notes as plain lines (no markdown headings). */
    fun cleanNotes(body: String): String = body.lines()
        .filterNot { it.trim().startsWith("#") }
        .joinToString("\n") { l -> l.trimEnd().let { if (it.startsWith("- ")) "• " + it.drop(2) else it } }.trim()

    private fun get(url: String, timeout: Int = 20_000): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeout; readTimeout = timeout; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Eortologio/${BuildConfig.VERSION_NAME} (Android)")
            setRequestProperty("Accept", "application/vnd.github+json")
        }

    /** The newest release if it is newer than this app, else null. Throws on network errors. */
    suspend fun check(context: Context): Release? = withContext(Dispatchers.IO) {
        val c = get(API)
        try {
            if (c.responseCode != 200) error("GitHub ${c.responseCode}")
            val r = parse(c.inputStream.bufferedReader().readText())
            Prefs(context).updateCheckedAt = System.currentTimeMillis()
            r?.takeIf { newer(it.version, BuildConfig.VERSION_NAME) }
        } finally { c.disconnect() }
    }

    fun dueForCheck(context: Context): Boolean {
        val p = Prefs(context)
        return p.autoUpdate && System.currentTimeMillis() - p.updateCheckedAt > CHECK_EVERY_MS
    }

    /** Downloads and verifies the APK; returns the file. [progress] gets 0..1. */
    suspend fun download(context: Context, r: Release, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "update").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = File(dir, "Eortologio-${r.version}.apk")
        val md = MessageDigest.getInstance("SHA-256")
        val c = get(r.apkUrl, 60_000)
        try {
            if (c.responseCode != 200) error("Λήψη: ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: r.apkSize
            var done = 0L
            c.inputStream.use { inp -> f.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = inp.read(buf); if (n < 0) break
                    out.write(buf, 0, n); md.update(buf, 0, n); done += n
                    if (total > 0) progress((done.toFloat() / total).coerceIn(0f, 1f))
                }
            } }
        } finally { c.disconnect() }
        val hash = md.digest().joinToString("") { "%02x".format(it) }
        r.sumsUrl?.let { url ->
            val sums = get(url).let { cc -> try { cc.inputStream.bufferedReader().readText() } finally { cc.disconnect() } }
            val expected = sums.lines().map { it.trim().split(Regex("\\s+")) }
                .firstOrNull { it.size >= 2 && it.last().trimStart('*').endsWith("Eortologio.apk") }?.first()
            if (expected != null && !expected.equals(hash, ignoreCase = true)) { f.delete(); error("Το αρχείο δεν είναι ακέραιο (SHA-256)") }
        }
        verify(context, f)
        f
    }

    /** Same package and same signing key as the installed app, and really newer. */
    fun verify(context: Context, f: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val apk = pm.getPackageArchiveInfo(f.path, flags) ?: run { f.delete(); error("Το αρχείο δεν είναι εφαρμογή Android") }
        if (apk.packageName != context.packageName) { f.delete(); error("Λάθος εφαρμογή στο αρχείο") }
        val mine = pm.getPackageInfo(context.packageName, flags)
        fun certs(i: android.content.pm.PackageInfo): Set<String> {
            val sigs = if (Build.VERSION.SDK_INT >= 28) i.signingInfo?.apkContentsSigners?.toList()
                else @Suppress("DEPRECATION") i.signatures?.toList()
            return sigs.orEmpty().map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
        }
        val a = certs(apk)
        if (a.isNotEmpty() && a != certs(mine)) { f.delete(); error("Η υπογραφή του αρχείου δεν ταιριάζει") }
    }

    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    /** The system page where the user allows this app to install updates. */
    fun allowIntent(context: Context) = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Hands the APK to the package installer; Android then asks the user to confirm. */
    fun install(context: Context, f: File) {
        val pi = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            f.inputStream().use { inp -> s.openWrite("Eortologio.apk", 0, f.length()).use { out -> inp.copyTo(out); s.fsync(out) } }
            val cb = PendingIntent.getBroadcast(context, id, Intent(context, InstallReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(cb.intentSender)
        }
    }

    fun notifyAvailable(context: Context, r: Release) {
        val p = Prefs(context)
        if (p.updateNotified == r.version) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Ενημερώσεις εφαρμογής", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Όταν βγαίνει νέα έκδοση του Εορτολογίου"
        })
        val open = PendingIntent.getActivity(context, NOTE_ID, Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPEN_UPDATE, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Νέα έκδοση ${r.version}")
            .setContentText("Πάτησε για να δεις τι νέο υπάρχει και να την εγκαταστήσεις.")
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { nm.notify(NOTE_ID, n) }
        p.updateNotified = r.version
    }
}

/** Result of the install session: asks the user to confirm, or reports a failure. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { runCatching { context.startActivity(it) } }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "άγνωστο σφάλμα"
                android.widget.Toast.makeText(context, "Η ενημέρωση δεν εγκαταστάθηκε: $msg", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
}

package com.polemarxos.eortologio.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.polemarxos.eortologio.BuildConfig
import com.polemarxos.eortologio.data.Saint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Where a saint's picture came from, shown under it. */
data class ImageInfo(val file: String, val license: String, val artist: String, val page: String)

/**
 * Icons of the saints from Greek Wikipedia's article picture, only when it is a freely licensed Wikimedia Commons file.
 * Downloaded once and kept in the app's files (a few dozen KB each); nothing else is sent anywhere.
 */
object SaintImages {
    private const val UA = "Eortologio/${BuildConfig.VERSION_NAME} (Android; https://github.com/polemarxos/Android-Eortologio)"
    private const val RETRY_MS = 7L * 24 * 3600 * 1000
    private val locks = HashMap<String, Mutex>()

    /** Off for screenshots and tests (no network there). */
    @Volatile var enabled = true

    /** Search words for a saint: the first name in the title, without extra notes. */
    fun query(s: Saint): String {
        var t = s.title.substringBefore(" · ").substringBefore(" (")
        if (t.length > 40 && t.contains(", ")) t = t.substringBefore(", ")
        return t.replace(Regex("^(Η|Ο|Τα|Οι|Το) "), "").trim()
    }

    private fun dir(context: Context) = File(context.filesDir, "saints").apply { mkdirs() }
    private fun safe(key: String) = key.replace(Regex("[^A-Za-z0-9_-]"), "_")
    fun file(context: Context, key: String) = File(dir(context), safe(key) + ".jpg")
    private fun meta(context: Context, key: String) = File(dir(context), safe(key) + ".json")

    /** Already downloaded picture, or null. Safe on any thread. */
    fun cached(context: Context, key: String): Bitmap? =
        file(context, key).takeIf { it.exists() && it.length() > 0 }?.let { BitmapFactory.decodeFile(it.path) }

    fun info(context: Context, key: String): ImageInfo? = runCatching {
        val o = JSONObject(meta(context, key).readText())
        if (o.optBoolean("none")) null else ImageInfo(o.getString("file"), o.optString("license"), o.optString("artist"), o.optString("page"))
    }.getOrNull()

    /** The picture: from the phone if already downloaded, else from Wikipedia. Null when there is none or no connection. */
    suspend fun load(context: Context, s: Saint): Bitmap? = withContext(Dispatchers.IO) {
        val lock = synchronized(locks) { locks.getOrPut(s.key) { Mutex() } }
        lock.withLock {
            cached(context, s.key)?.let { return@withLock it }
            if (!enabled) return@withLock null
            val m = meta(context, s.key)
            if (m.exists() && System.currentTimeMillis() - m.lastModified() < RETRY_MS) return@withLock null
            val found = runCatching { find(query(s)) }.getOrElse { return@withLock null }   // offline: try again later
            if (found == null) {
                m.writeText(JSONObject().put("none", true).toString()); return@withLock null
            }
            val (thumb, info) = found
            val bytes = runCatching { get(thumb) }.getOrNull() ?: return@withLock null
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withLock null
            file(context, s.key).writeBytes(bytes)
            m.writeText(JSONObject().put("file", info.file).put("license", info.license).put("artist", info.artist).put("page", info.page).toString())
            bmp
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", UA)
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }

    private fun json(url: String) = JSONObject(String(get(url), Charsets.UTF_8))

    /** Article picture of the best Greek Wikipedia match that is a free Commons file: (thumbnail URL, credits). */
    private fun find(q: String): Pair<String, ImageInfo>? {
        val search = json("https://el.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&generator=search" +
            "&gsrnamespace=0&gsrlimit=4&gsrsearch=${enc(q)}&prop=pageimages&piprop=thumbnail|name&pithumbsize=600")
        val pages = search.optJSONObject("query")?.optJSONArray("pages") ?: return null
        val list = (0 until pages.length()).map { pages.getJSONObject(it) }.sortedBy { it.optInt("index") }
        for (p in list) {
            val name = p.optString("pageimage")
            val thumb = p.optJSONObject("thumbnail")?.optString("source").orEmpty()
            if (name.isEmpty() || thumb.isEmpty()) continue
            val info = license(name) ?: continue
            return thumb to info.copy(page = "https://el.wikipedia.org/wiki/" + enc(p.optString("title")).replace("+", "_"))
        }
        return null
    }

    /** Licence of a Commons file; null for files that are not on Commons or not free. */
    private fun license(file: String): ImageInfo? {
        val r = json("https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&prop=imageinfo" +
            "&iiprop=extmetadata&titles=${enc("File:$file")}")
        val page = r.optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0) ?: return null
        if (page.optBoolean("missing")) return null
        val meta = page.optJSONArray("imageinfo")?.optJSONObject(0)?.optJSONObject("extmetadata") ?: return null
        fun v(k: String) = meta.optJSONObject(k)?.optString("value").orEmpty().replace(Regex("<[^>]*>"), "").trim()
        val lic = v("LicenseShortName")
        if (v("NonFree").equals("true", true)) return null
        if (!(lic.contains("Public domain", true) || lic.startsWith("CC", true) || lic.contains("PD", false))) return null
        return ImageInfo(file, lic, v("Artist").take(80), "")
    }
}

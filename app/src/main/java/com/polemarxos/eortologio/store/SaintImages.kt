package com.polemarxos.eortologio.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.polemarxos.eortologio.BuildConfig
import com.polemarxos.eortologio.data.Names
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

/** A Wikipedia article found for a saint: title, picture file, description, categories, disambiguation page or not. */
data class Article(val title: String, val image: String?, val description: String, val categories: List<String>, val disambiguation: Boolean, val wikidata: String? = null)

/**
 * Icons of the saints from the Greek Wikipedia, chosen strictly so that no unrelated picture is shown:
 * only articles looked up by exact title ("Άγιος Ελευθέριος", "Αγία Παρασκευή"…), that are about a saint
 * (by their categories or description) and carry the saint's name, and only freely licensed Commons files
 * that are not photos of churches, maps or montages. Better no picture than a wrong one.
 * Downloaded once and kept in the app's files; the user can hide a picture ("Λάθος εικόνα").
 */
object SaintImages {
    private const val UA = "Eortologio/${BuildConfig.VERSION_NAME} (Android; https://github.com/polemarxos/Android-Eortologio)"
    private const val RETRY_MS = 7L * 24 * 3600 * 1000
    /** Raise when the choosing rules change: older downloads are deleted and looked up again. */
    private const val RULES = 2
    private val locks = HashMap<String, Mutex>()

    /** Off for screenshots and tests (no network there). */
    @Volatile var enabled = true

    // ---------- Choosing (pure, tested) ----------

    /** Big feasts and well-known saints: their Greek Wikipedia articles. */
    private val feasts = mapOf(
        "0101" to listOf("Μέγας Βασίλειος"), "0106" to listOf("Θεοφάνεια", "Βάπτιση του Ιησού"),
        "0130" to listOf("Τρεις Ιεράρχες"), "0202" to listOf("Υπαπαντή"),
        "0325" to listOf("Ευαγγελισμός της Θεοτόκου"), "0806" to listOf("Μεταμόρφωση του Σωτήρος", "Μεταμόρφωση του Ιησού"),
        "0815" to listOf("Κοίμηση της Θεοτόκου"), "0908" to listOf("Γέννηση της Θεοτόκου", "Γενέθλιον της Θεοτόκου"),
        "0914" to listOf("Ύψωση του Τιμίου Σταυρού"), "1121" to listOf("Εισόδια της Θεοτόκου"),
        "1225" to listOf("Γέννηση του Ιησού", "Χριστούγεννα"), "1108" to listOf("Αρχάγγελος Μιχαήλ"),
        "0326" to listOf("Αρχάγγελος Γαβριήλ"), "0713" to listOf("Αρχάγγελος Γαβριήλ"),
        "0521" to listOf("Κωνσταντίνος και Ελένη", "Μέγας Κωνσταντίνος"),
        "0629" to listOf("Απόστολος Πέτρος", "Απόστολος Παύλος"), "0630" to listOf("Δώδεκα Απόστολοι"),
        "0624" to listOf("Ιωάννης ο Βαπτιστής", "Ιωάννης ο Πρόδρομος"), "0107" to listOf("Ιωάννης ο Βαπτιστής", "Ιωάννης ο Πρόδρομος"),
        "0829" to listOf("Ιωάννης ο Βαπτιστής", "Ιωάννης ο Πρόδρομος"),
        "1113" to listOf("Ιωάννης ο Χρυσόστομος"), "0127" to listOf("Ιωάννης ο Χρυσόστομος"),
        "0125" to listOf("Γρηγόριος ο Θεολόγος"), "0508" to listOf("Ιωάννης ο Ευαγγελιστής", "Απόστολος Ιωάννης"),
        "0926" to listOf("Ιωάννης ο Ευαγγελιστής", "Απόστολος Ιωάννης"),
        "P0" to listOf("Ανάσταση του Ιησού"), "P39" to listOf("Ανάληψη του Ιησού", "Ανάληψη"), "P49" to listOf("Πεντηκοστή"),
        "P-7" to listOf("Κυριακή των Βαΐων"), "P-8" to listOf("Ανάσταση του Λαζάρου"),
        "P-2" to listOf("Σταύρωση του Ιησού"), "P5" to listOf("Ζωοδόχος Πηγή"), "P7" to listOf("Απόστολος Θωμάς"),
    )

    /** Words that describe rather than name a saint. */
    private val generic = setOf(
        "ο", "η", "οι", "του", "της", "των", "και", "αγιος", "αγια", "αγιοι", "οσιος", "οσια", "μαρτυς", "μαρτυρας", "ιερομαρτυς",
        "μεγαλομαρτυς", "οσιομαρτυς", "παρθενομαρτυς", "προφητης", "αποστολος", "αποστολοι", "ευαγγελιστης", "δικαιος", "νεομαρτυς",
        "ομολογητης", "ισαποστολος", "ισαποστολοι", "αρχιεπισκοπος", "επισκοπος", "πατριαρχης", "παπας", "θαυματουργος", "συν", "αυτω",
        "αυτοις", "αναργυροι", "σαλος", "πρωτομαρτυς", "συναξη", "μεγας", "μεγαλη",
    ).map(Names::plain).toSet()   // plain() turns a final ς into σ

    private fun cleanTitle(s: Saint) = s.title.substringBefore(" · ").substringBefore(" (").substringBefore(",").trim()

    /** The saint's own name, e.g. "Ελευθέριος" from "Ελευθέριος ο ιερομάρτυς". */
    fun mainName(s: Saint): String? = cleanTitle(s).split(' ')
        .firstOrNull { it.length > 2 && it.first().isUpperCase() && Names.plain(it) !in generic }

    private fun isFemale(name: String): Boolean {
        val p = Names.plain(name)
        return (p.endsWith("α") || p.endsWith("η") || p.endsWith("ω") || p.endsWith("ισ")) && !p.endsWith("ασ")
    }

    /** Exact Wikipedia titles to try, most specific first. */
    fun candidates(s: Saint): List<String> {
        val out = LinkedHashSet<String>()
        feasts[s.key]?.let { out += it }
        val title = cleanTitle(s)
        val name = mainName(s) ?: return out.toList()
        val words = title.split(' ')
        val i = words.indexOf(name)
        // Epithet: "Νικόλαος ο Θαυματουργός" → "Θαυματουργός"; "Γεώργιος ο Τροπαιοφόρος" → "Τροπαιοφόρος"
        val epithet = words.drop(i + 1).dropWhile { it == "ο" || it == "η" }.firstOrNull()?.takeIf { it.first().isUpperCase() }
        val female = isFemale(name)
        val art = if (female) "η" else "ο"
        val saint = if (female) "Αγία" else "Άγιος"
        val holy = if (female) "Οσία" else "Όσιος"
        if (epithet != null) {
            out += "$name $art $epithet"; out += "$saint $name $art $epithet"; out += "$holy $name $art $epithet"
        }
        val kind = words.map { Names.plain(it) }
        if (Names.plain("προφήτης") in kind) out += "Προφήτης $name"
        if (Names.plain("απόστολος") in kind || Names.plain("ευαγγελιστής") in kind) { out += "Απόστολος $name"; out += "Ευαγγελιστής $name" }
        if (kind.any { it.startsWith("οσι") }) out += "$holy $name"
        out += "$saint $name"
        out += "$holy $name"
        out += "$name (${if (female) "αγία" else "άγιος"})"
        return out.toList()
    }

    private val saintCategories = listOf(
        "αγιοι", "αγιες", "οσιοι", "οσιες", "χριστιανοι μαρτυρες", "χριστιανοι αγιοι", "μαρτυρες", "ιερομαρτυρες", "νεομαρτυρες",
        "προφητες", "αποστολοι", "πατερες της εκκλησιας", "εκκλησιαστικοι πατερες", "αρχαγγελοι", "αγγελοι",
    ).map(Names::plain)
    private val saintWords = listOf("αγιος", "αγια ", "οσιος", "οσια ", "μαρτυρας", "μαρτυς", "προφητης", "αποστολος", "ευαγγελιστης", "αρχαγγελος")
        .map(Names::plain)

    /** Is this article about the saint (or feast) we want, with a fitting picture? */
    fun accepts(s: Saint, a: Article): Boolean = a.image != null && isAbout(s, a) && imageLooksRight(a.image)

    /** Is this article about the saint (or feast) we want? */
    fun isAbout(s: Saint, a: Article): Boolean {
        if (a.disambiguation) return false
        val curated = feasts[s.key]?.any { Names.plain(it) == Names.plain(a.title) } == true
        if (!curated) {
            val stem = mainName(s)?.let { Names.plain(it).take(5) } ?: return false
            if (!Names.plain(a.title).contains(stem)) return false
            val cats = a.categories.map { Names.plain(it.removePrefix("Κατηγορία:")) }
            val desc = Names.plain(a.description) + " "
            val holy = cats.any { c -> saintCategories.any { c.startsWith(it) || c.contains(" $it") } } || saintWords.any { desc.contains(it) }
            if (!holy) return false
        }
        return true
    }

    private val badImage = listOf(
        "montage", "map", "flag", "coat of arms", "emblem", "logo", "seal", "panorama", "church", "cathedral", "monastery",
        "basilica", "chapel", "kirche", "temple", "skyline", "aerial", "street", "square", "ναος", "μονη", "εκκλησια", "χαρτης",
        "σημαια", "εμβλημα", "πανοραμα", "locator", "location", "signature", "υπογραφη", "tower", "πυργος", "view",
    ).map(Names::plain)

    fun imageLooksRight(file: String): Boolean {
        val f = Names.plain(file).replace('_', ' ')
        if (f.endsWith(".svg") || f.endsWith(".gif")) return false
        return badImage.none { f.contains(it) }
    }

    // ---------- Storage ----------

    private fun dir(context: Context): File {
        val d = File(context.filesDir, "saints").apply { mkdirs() }
        val v = File(d, "rules")
        if (!v.exists() || v.readText().trim() != "$RULES") {
            d.listFiles()?.forEach { it.delete() }   // pictures chosen by older rules (some were wrong)
            v.writeText("$RULES")
        }
        return d
    }
    private fun safe(key: String) = key.replace(Regex("[^A-Za-z0-9_-]"), "_")
    fun file(context: Context, key: String) = File(dir(context), safe(key) + ".jpg")
    private fun meta(context: Context, key: String) = File(dir(context), safe(key) + ".json")
    private fun hiddenFile(context: Context, key: String) = File(dir(context), safe(key) + ".hidden")

    /** Already downloaded picture, or null. Safe on any thread. */
    fun cached(context: Context, key: String): Bitmap? =
        file(context, key).takeIf { it.exists() && it.length() > 0 }?.let { BitmapFactory.decodeFile(it.path) }

    fun info(context: Context, key: String): ImageInfo? = runCatching {
        val o = JSONObject(meta(context, key).readText())
        if (o.optBoolean("none")) null else ImageInfo(o.getString("file"), o.optString("license"), o.optString("artist"), o.optString("page"))
    }.getOrNull()

    /** "Λάθος εικόνα": never show a picture for this saint again. */
    fun hide(context: Context, key: String) {
        file(context, key).delete()
        meta(context, key).delete()
        hiddenFile(context, key).writeText("1")
    }

    /** The picture: from the phone if already downloaded, else from Wikipedia. Null when there is none or no connection. */
    suspend fun load(context: Context, s: Saint): Bitmap? = withContext(Dispatchers.IO) {
        val lock = synchronized(locks) { locks.getOrPut(s.key) { Mutex() } }
        lock.withLock {
            cached(context, s.key)?.let { return@withLock it }
            if (!enabled || hiddenFile(context, s.key).exists()) return@withLock null
            val m = meta(context, s.key)
            if (m.exists() && System.currentTimeMillis() - m.lastModified() < RETRY_MS) return@withLock null
            val found = runCatching { find(s) }.getOrElse { return@withLock null }   // offline: try again later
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

    // ---------- Network ----------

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

    /** The articles for all candidate titles of one request, in the candidates' order. */
    fun parseArticles(r: JSONObject, order: List<String>): List<Article> {
        val q = r.optJSONObject("query") ?: return emptyList()
        // follow normalisations and redirects back to the asked title
        val alias = HashMap<String, String>()
        for (k in listOf("normalized", "redirects")) q.optJSONArray(k)?.let { a ->
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); alias[o.getString("to")] = alias[o.getString("from")] ?: o.getString("from") }
        }
        val pages = q.optJSONArray("pages") ?: return emptyList()
        val list = ArrayList<Pair<Int, Article>>()
        for (i in 0 until pages.length()) {
            val p = pages.getJSONObject(i)
            if (p.optBoolean("missing") || p.optBoolean("invalid")) continue
            val title = p.getString("title")
            val asked = alias[title] ?: title
            val cats = p.optJSONArray("categories")?.let { c -> (0 until c.length()).map { c.getJSONObject(it).optString("title") } }.orEmpty()
            val props = p.optJSONObject("pageprops")
            val dis = props?.has("disambiguation") == true
            val pos = order.indexOf(asked).let { if (it < 0) order.size else it }
            list += pos to Article(title, p.optString("pageimage").ifEmpty { null }, p.optString("description"), cats, dis,
                props?.optString("wikibase_item")?.ifEmpty { null })
        }
        return list.sortedBy { it.first }.map { it.second }
    }

    private fun find(s: Saint): Pair<String, ImageInfo>? {
        val titles = candidates(s).take(40)
        if (titles.isEmpty()) return null
        val r = json("https://el.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1" +
            "&prop=pageimages|pageprops|categories|description&piprop=name&ppprop=disambiguation|wikibase_item" +
            "&clshow=!hidden&cllimit=max&titles=${enc(titles.joinToString("|"))}")
        for (a in parseArticles(r, titles)) {
            if (!isAbout(s, a)) continue
            // the article's picture, else the saint's picture on Wikidata
            val files = listOfNotNull(a.image, a.wikidata?.let { runCatching { wikidataImage(it) }.getOrNull() }).distinct()
            for (f in files) {
                if (!imageLooksRight(f)) continue
                val (thumb, info) = commons(f) ?: continue
                return thumb to info.copy(page = "https://el.wikipedia.org/wiki/" + enc(a.title.replace(' ', '_')))
            }
        }
        return null
    }

    /** The "image" (P18) of a Wikidata item, a Commons file name. */
    private fun wikidataImage(id: String): String? {
        val r = json("https://www.wikidata.org/w/api.php?action=wbgetclaims&format=json&property=P18&entity=${enc(id)}")
        return r.optJSONObject("claims")?.optJSONArray("P18")?.optJSONObject(0)?.optJSONObject("mainsnak")
            ?.optJSONObject("datavalue")?.optString("value")?.ifEmpty { null }
    }

    /** Thumbnail URL and licence of a Commons file; null for files that are not on Commons or not free. */
    private fun commons(file: String): Pair<String, ImageInfo>? {
        val r = json("https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&prop=imageinfo" +
            "&iiprop=url|extmetadata&iiurlwidth=600&titles=${enc("File:$file")}")
        val page = r.optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0) ?: return null
        if (page.optBoolean("missing")) return null
        val ii = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: return null
        val thumb = ii.optString("thumburl").ifEmpty { ii.optString("url") }.ifEmpty { return null }
        val meta = ii.optJSONObject("extmetadata") ?: return null
        fun v(k: String) = meta.optJSONObject(k)?.optString("value").orEmpty().replace(Regex("<[^>]*>"), "").trim()
        val lic = v("LicenseShortName")
        if (v("NonFree").equals("true", true)) return null
        if (!(lic.contains("Public domain", true) || lic.startsWith("CC", true) || lic.contains("PD", false))) return null
        return thumb to ImageInfo(file, lic, v("Artist").take(80), "")
    }
}

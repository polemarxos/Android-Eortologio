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
    private const val RETRY_MS = 24L * 3600 * 1000
    /** Raise when the choosing rules change: older downloads are deleted and looked up again. */
    private const val RULES = 3
    private val locks = HashMap<String, Mutex>()

    /** Off for screenshots and tests (no network there). */
    @Volatile var enabled = true

    /** Why the last lookup of a saint gave no picture (shown on the saint's page). */
    val problems = java.util.concurrent.ConcurrentHashMap<String, String>()
    const val NOT_FOUND = "Δεν υπάρχει ελεύθερη εικόνα αυτού του αγίου στη Wikipedia."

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

    /** Icons that come with the app (assets/icons, from the Ατζέντα app, CC BY-NC-SA 4.0). */
    const val BUNDLED_CREDIT = "Ατζέντα (DMCode9)"
    const val BUNDLED_LICENSE = "CC BY-NC-SA 4.0"
    private const val BUNDLED_PAGE = "https://github.com/DMCode9/Agenda"
    private var bundledKeys: Set<String>? = null

    fun bundled(context: Context): Set<String> = bundledKeys ?: runCatching {
        context.assets.list("icons").orEmpty().filter { it.endsWith(".webp") }.map { it.removeSuffix(".webp") }.toSet()
    }.getOrDefault(emptySet()).also { bundledKeys = it }

    fun isBundled(context: Context, key: String) = key in bundled(context) && !hiddenFile(context, key).exists()

    /**
     * The picture without the network: in the app, or downloaded before. Null if none. Safe on any thread.
     * [maxSide]: decode smaller (lists, widgets) to save memory; 0 = full size.
     */
    fun cached(context: Context, key: String, maxSide: Int = 0): Bitmap? {
        fun opts(w: Int, h: Int) = BitmapFactory.Options().apply {
            var n = 1
            if (maxSide > 0) while (maxOf(w, h) / (n * 2) >= maxSide) n *= 2
            inSampleSize = n
        }
        if (isBundled(context, key)) runCatching {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open("icons/$key.webp").use { BitmapFactory.decodeStream(it, null, b) }
            context.assets.open("icons/$key.webp").use { BitmapFactory.decodeStream(it, null, opts(b.outWidth, b.outHeight)) }
        }.getOrNull()?.let { return it }
        val f = file(context, key).takeIf { it.exists() && it.length() > 0 } ?: return null
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, b)
        return BitmapFactory.decodeFile(f.path, opts(b.outWidth, b.outHeight))
    }

    fun info(context: Context, key: String): ImageInfo? {
        if (isBundled(context, key)) return ImageInfo("$key.webp", BUNDLED_LICENSE, BUNDLED_CREDIT, BUNDLED_PAGE)
        return downloadedInfo(context, key)
    }

    private fun downloadedInfo(context: Context, key: String): ImageInfo? = runCatching {
        val o = JSONObject(meta(context, key).readText())
        if (o.optBoolean("none")) null else ImageInfo(o.getString("file"), o.optString("license"), o.optString("artist"), o.optString("page"))
    }.getOrNull()

    /** "Ξαναδοκίμασε": forget that nothing was found. */
    fun retry(context: Context, key: String) {
        meta(context, key).delete(); problems.remove(key)
    }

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
            if (m.exists() && System.currentTimeMillis() - m.lastModified() < RETRY_MS) {
                problems[s.key] = NOT_FOUND; return@withLock null
            }
            val found = runCatching { find(s) }.getOrElse {   // no connection: try again next time
                problems[s.key] = "Δεν έγινε σύνδεση με τη Wikipedia (${it.message ?: it.javaClass.simpleName}). " +
                    "Έλεγξε το internet, ή αν κάποιο firewall ή VPN μπλοκάρει το Εορτολόγιο."
                return@withLock null
            }
            if (found == null) {
                problems[s.key] = NOT_FOUND
                m.writeText(JSONObject().put("none", true).toString()); return@withLock null
            }
            val (thumb, info) = found
            val bytes = runCatching { get(thumb) }.getOrElse {
                problems[s.key] = "Η εικόνα δεν κατέβηκε (${it.message}). Ξαναδοκίμασε."; return@withLock null
            }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withLock null
            problems.remove(s.key)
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
            val page = "https://el.wikipedia.org/wiki/" + enc(a.title.replace(' ', '_'))
            // 1. the Greek article's picture
            a.image?.let { pick(it, page) }?.let { return it }
            val item = a.wikidata?.let { runCatching { wikidata(it) }.getOrNull() } ?: continue
            // 2. the saint's picture on Wikidata
            for (f in item.images) pick(f, page)?.let { return it }
            // 3. the English Wikipedia article's picture
            item.enTitle?.let { t -> runCatching { enImage(t) }.getOrNull() }?.let { pick(it, page) }?.let { return it }
            // 4. an icon of the saint on Wikimedia Commons, by the English name
            item.enName?.let { n -> runCatching { commonsIcon(n) }.getOrNull() }?.let { pick(it, page) }?.let { return it }
        }
        return null
    }

    private fun pick(file: String, page: String): Pair<String, ImageInfo>? {
        if (!imageLooksRight(file)) return null
        val (thumb, info) = runCatching { commons(file) }.getOrNull() ?: return null
        return thumb to info.copy(page = page)
    }

    private class Item(val images: List<String>, val enTitle: String?, val enName: String?)

    /** A Wikidata item: its pictures (P18), English Wikipedia article and English name. */
    private fun wikidata(id: String): Item {
        val e = json("https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=claims|sitelinks|labels" +
            "&languages=en&sitefilter=enwiki&ids=${enc(id)}").getJSONObject("entities").getJSONObject(id)
        val p18 = e.optJSONObject("claims")?.optJSONArray("P18")
        val images = (0 until (p18?.length() ?: 0)).mapNotNull {
            p18!!.optJSONObject(it)?.optJSONObject("mainsnak")?.optJSONObject("datavalue")?.optString("value")?.ifEmpty { null }
        }
        val en = e.optJSONObject("sitelinks")?.optJSONObject("enwiki")?.optString("title")?.ifEmpty { null }
        val label = e.optJSONObject("labels")?.optJSONObject("en")?.optString("value")?.ifEmpty { null }
        return Item(images, en, label)
    }

    private fun enImage(title: String): String? {
        val r = json("https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1" +
            "&prop=pageimages&piprop=name&titles=${enc(title)}")
        return r.optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0)?.optString("pageimage")?.ifEmpty { null }
    }

    /** A Commons file whose name says it is an icon (or fresco, mosaic, miniature) of this saint. */
    private fun commonsIcon(enName: String): String? {
        val name = enName.replace(Regex("^(Saint|St\\.?) "), "").substringBefore(" of ").substringBefore(" and ").trim()
        if (name.length < 3) return null
        val r = json("https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&list=search" +
            "&srnamespace=6&srlimit=15&srsearch=${enc("intitle:\"$name\" icon filetype:bitmap")}")
        val hits = r.optJSONObject("query")?.optJSONArray("search") ?: return null
        for (i in 0 until hits.length()) {
            val t = hits.getJSONObject(i).optString("title").removePrefix("File:")
            if (iconFile(t, name)) return t
        }
        return null
    }

    /** Is this Commons file name an icon-like picture of the saint called [name]? */
    fun iconFile(file: String, name: String): Boolean {
        val f = file.lowercase()
        val stem = name.lowercase().take(5)
        return f.contains(stem) && listOf("icon", "ikon", "fresco", "mosaic", "menologion", "miniature", "εικόνα", "αγιογραφ").any { f.contains(it) } &&
            imageLooksRight(file)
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

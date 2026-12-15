package com.polemarxos.eortologio.widget

import android.content.Context
import org.json.JSONObject

/** The kinds of widget, with what each can show and its defaults. */
enum class WKind(
    val title: String,
    val about: String,
    /** Options that make sense for this widget. */
    val options: Set<Opt>,
    val defaults: WOptions,
    /** Preview size in dp. */
    val previewW: Int, val previewH: Int,
) {
    FULL("Αναλυτικό", "Όλα για σήμερα και οι γιορτές και τα γενέθλια των επαφών σου",
        setOf(Opt.DATE, Opt.ICON, Opt.SAINT, Opt.NAMES, Opt.FAST, Opt.SKY, Opt.NAMEDAYS, Opt.BIRTHDAYS, Opt.AGE, Opt.DAYS, Opt.NEXT),
        WOptions(sky = true, days = 365), 330, 245),
    PEOPLE("Επαφές", "Γιορτές και γενέθλια των επαφών σου", setOf(Opt.DATE, Opt.FAST, Opt.NAMEDAYS, Opt.BIRTHDAYS, Opt.AGE, Opt.DAYS),
        WOptions(days = 365, date = false, fast = false), 330, 180),
    FULL_SMALL("Αναλυτικό μικρό", "Ο άγιος με την εικόνα του και οι γιορτές και τα γενέθλια των επαφών σου, σε 4×2",
        setOf(Opt.DATE, Opt.ICON, Opt.SAINT, Opt.NAMES, Opt.FAST, Opt.NAMEDAYS, Opt.BIRTHDAYS, Opt.AGE, Opt.DAYS),
        WOptions(days = 365, fast = false), 330, 130),
    FULL_SQUARE("Άγιος 2×2", "Η εικόνα του αγίου της ημέρας με την ημερομηνία και τα ονόματα",
        setOf(Opt.DATE, Opt.ICON, Opt.NAMES, Opt.FAST), WOptions(days = 365, frame = false, fast = false), 170, 170),
    FULL_LARGE("Αναλυτικό μεγάλο", "Μεγάλη εικόνα του αγίου, όλα για σήμερα και οι γιορτές και τα γενέθλια των επαφών σου (4×4)",
        setOf(Opt.DATE, Opt.ICON, Opt.NAMES, Opt.FAST, Opt.SKY, Opt.NAMEDAYS, Opt.BIRTHDAYS, Opt.AGE, Opt.DAYS, Opt.NEXT),
        WOptions(sky = true, days = 365), 330, 345),
    PEOPLE_SQUARE("Επαφές 2×2", "Γιορτές και γενέθλια των επαφών σου, σε τετράγωνο",
        setOf(Opt.DATE, Opt.FAST, Opt.NAMEDAYS, Opt.BIRTHDAYS, Opt.AGE, Opt.DAYS), WOptions(days = 365, date = false, fast = false), 170, 170),
    PEOPLE_SMALL("Επαφές μικρό", "Γιορτές και γενέθλια των επαφών σου, σε μία λωρίδα (4×1)",
        setOf(Opt.DATE, Opt.FAST, Opt.NAMEDAYS, Opt.BIRTHDAYS, Opt.AGE, Opt.DAYS),
        WOptions(days = 365, date = false, fast = false), 330, 70),
}

enum class Opt(val label: String) {
    DATE("Ημερομηνία"), ICON("Εικόνα του αγίου"), SAINT("Άγιος της ημέρας"), NAMES("Ονόματα που γιορτάζουν"), FAST("Νηστεία"),
    SKY("Ήλιος και σελήνη"), NAMEDAYS("Γιορτές επαφών"), BIRTHDAYS("Γενέθλια επαφών"), AGE("Ηλικία στα γενέθλια"),
    DAYS("Πόσο μπροστά"), NEXT("Επόμενη μεγάλη γιορτή"),
}

/** Old colour presets (1.1–1.2), still read from saved options. */
enum class WStyle(val color: Int, val alpha: Int) {
    BYZANTINE(0x7A1626, 95), BLUE(0x1D3A5C, 95), DARK(0x1D1614, 93), LIGHT(0xFBF3E2, 96), CLEAR(0x000000, 40),
}

/** Background colours offered in the widget settings. */
val widgetColors = listOf(
    "Βυζαντινό κόκκινο" to 0x7A1626, "Μπορντό" to 0x4A0C16, "Μπλε" to 0x1D3A5C, "Μπλε νύχτας" to 0x0A1626,
    "Πράσινο" to 0x1E4D3A, "Μωβ" to 0x3E2357, "Γκρι" to 0x3A3A3A, "Μαύρο" to 0x000000,
    "Περγαμηνή" to 0xFBF3E2, "Λευκό" to 0xFFFFFF,
)

/** Text colour: chosen by the background, or always light / dark. */
enum class TextTone(val label: String) { AUTO("Αυτόματα"), LIGHT("Ανοιχτά"), DARK("Σκούρα") }

data class WOptions(
    val icon: Boolean = true,
    val saint: Boolean = true,
    val names: Boolean = true,
    val fast: Boolean = true,
    val sky: Boolean = false,
    val nameDays: Boolean = true,
    val birthdays: Boolean = true,
    val age: Boolean = true,
    val next: Boolean = true,
    val days: Int = 7,
    /** Background colour (RGB) and its opacity in percent (0 = see-through, 100 = solid). */
    val bg: Int = 0x7A1626,
    val opacity: Int = 95,
    /** Gold frame around the widget. */
    val frame: Boolean = true,
    val tone: TextTone = TextTone.AUTO,
    /** Text size: 0.85, 1 or 1.2 */
    val text: Float = 1f,
    /** Today's date at the top. */
    val date: Boolean = true,
) {
    /** Light letters? (dark or see-through background) */
    val lightText: Boolean get() = when (tone) {
        TextTone.LIGHT -> true
        TextTone.DARK -> false
        TextTone.AUTO -> opacity < 35 || luminance(bg) < 0.5
    }

    fun json(): String = JSONObject().put("icon", icon).put("saint", saint).put("names", names).put("fast", fast).put("sky", sky)
        .put("nameDays", nameDays).put("birthdays", birthdays).put("age", age).put("next", next).put("days", days)
        .put("bg", bg).put("opacity", opacity).put("frame", frame).put("tone", tone.name).put("text", text.toDouble()).put("date", date).put("v", 2).toString()

    companion object {
        fun luminance(rgb: Int): Double {
            fun ch(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
            return 0.2126 * ch(rgb shr 16 and 0xFF) + 0.7152 * ch(rgb shr 8 and 0xFF) + 0.0722 * ch(rgb and 0xFF)
        }

        fun parse(s: String, d: WOptions): WOptions = runCatching {
            val o = JSONObject(s)
            val old = runCatching { WStyle.valueOf(o.getString("style")) }.getOrNull()
            WOptions(
                o.optBoolean("icon", d.icon), o.optBoolean("saint", d.saint), o.optBoolean("names", d.names), o.optBoolean("fast", d.fast),
                o.optBoolean("sky", d.sky), o.optBoolean("nameDays", d.nameDays), o.optBoolean("birthdays", d.birthdays),
                // before 1.2.0 lists stopped after a few days; now they cover the whole year
                o.optBoolean("age", d.age), o.optBoolean("next", d.next), if (o.optInt("v") < 2) d.days else o.optInt("days", d.days),
                o.optInt("bg", old?.color ?: d.bg), o.optInt("opacity", old?.alpha ?: d.opacity),
                o.optBoolean("frame", if (old != null) old != WStyle.CLEAR else d.frame),
                runCatching { TextTone.valueOf(o.getString("tone")) }.getOrDefault(d.tone),
                o.optDouble("text", d.text.toDouble()).toFloat(),
                o.optBoolean("date", d.date),
            )
        }.getOrDefault(d)
    }
}

/** Options of each placed widget, by its id. */
object WidgetStore {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    fun get(c: Context, id: Int, kind: WKind): WOptions = prefs(c).getString("w$id", null)?.let { WOptions.parse(it, kind.defaults) } ?: kind.defaults
    fun put(c: Context, id: Int, o: WOptions) = prefs(c).edit().putString("w$id", o.json()).apply()
    fun remove(c: Context, id: Int) = prefs(c).edit().remove("w$id").apply()
}

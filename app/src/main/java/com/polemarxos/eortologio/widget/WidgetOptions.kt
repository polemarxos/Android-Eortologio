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
    NAMES("Ονόματα", "Ποιοι γιορτάζουν σήμερα", setOf(Opt.SAINT),
        WOptions(saint = false), 180, 64),
    DAY("Ημέρα", "Άγιος, ονόματα και νηστεία", setOf(Opt.ICON, Opt.SAINT, Opt.NAMES, Opt.FAST, Opt.SKY),
        WOptions(), 260, 105),
    FULL("Αναλυτικό", "Όλα για σήμερα και οι γιορτές και τα γενέθλια των επαφών σου",
        setOf(Opt.ICON, Opt.SAINT, Opt.NAMES, Opt.FAST, Opt.SKY, Opt.NAMEDAYS, Opt.BIRTHDAYS, Opt.AGE, Opt.DAYS, Opt.NEXT),
        WOptions(sky = true, days = 365), 330, 245),
    PEOPLE("Επαφές", "Γιορτές και γενέθλια των επαφών σου", setOf(Opt.NAMEDAYS, Opt.BIRTHDAYS, Opt.AGE, Opt.DAYS),
        WOptions(days = 365), 330, 180),
    NAMEDAYS("Γιορτές επαφών", "Μόνο οι γιορτές των επαφών σου", setOf(Opt.DAYS),
        WOptions(days = 365, birthdays = false), 330, 175),
    BIRTHDAYS("Γενέθλια", "Μόνο τα γενέθλια των επαφών σου, με την ηλικία", setOf(Opt.AGE, Opt.DAYS),
        WOptions(days = 365, nameDays = false), 330, 140),
    WEEK("Εβδομάδα", "Οι επόμενες ημέρες με τα ονόματά τους", setOf(Opt.NAMEDAYS, Opt.BIRTHDAYS, Opt.ROWS),
        WOptions(nameDays = false, birthdays = false, days = 7), 330, 175),
}

enum class Opt(val label: String) {
    ICON("Εικόνα του αγίου"), SAINT("Άγιος της ημέρας"), NAMES("Ονόματα που γιορτάζουν"), FAST("Νηστεία"),
    SKY("Ήλιος και σελήνη"), NAMEDAYS("Γιορτές επαφών"), BIRTHDAYS("Γενέθλια επαφών"), AGE("Ηλικία στα γενέθλια"),
    DAYS("Πόσο μπροστά"), ROWS("Πόσες ημέρες"), NEXT("Επόμενη μεγάλη γιορτή"),
}

enum class WStyle(val label: String) { BYZANTINE("Βυζαντινό"), BLUE("Μπλε"), DARK("Σκούρο"), LIGHT("Περγαμηνή"), CLEAR("Διάφανο") }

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
    val style: WStyle = WStyle.BYZANTINE,
    /** Text size: 0.85, 1 or 1.2 */
    val text: Float = 1f,
) {
    fun json(): String = JSONObject().put("icon", icon).put("saint", saint).put("names", names).put("fast", fast).put("sky", sky)
        .put("nameDays", nameDays).put("birthdays", birthdays).put("age", age).put("next", next).put("days", days)
        .put("style", style.name).put("text", text.toDouble()).put("v", 2).toString()

    companion object {
        fun parse(s: String, d: WOptions): WOptions = runCatching {
            val o = JSONObject(s)
            WOptions(
                o.optBoolean("icon", d.icon), o.optBoolean("saint", d.saint), o.optBoolean("names", d.names), o.optBoolean("fast", d.fast),
                o.optBoolean("sky", d.sky), o.optBoolean("nameDays", d.nameDays), o.optBoolean("birthdays", d.birthdays),
                // before 1.2.0 lists stopped after a few days; now they cover the whole year
                o.optBoolean("age", d.age), o.optBoolean("next", d.next), if (o.optInt("v") < 2) d.days else o.optInt("days", d.days),
                runCatching { WStyle.valueOf(o.getString("style")) }.getOrDefault(d.style), o.optDouble("text", d.text.toDouble()).toFloat(),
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

package com.polemarxos.eortologio.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.MonthDay

/** One saint or feast with its story, for the Αγιολόγιο. */
data class Saint(
    val title: String,
    val bio: String,
    val names: List<String>,
    val hymn: String?,
    /** "0101" … "1231" for fixed days, "P-7", "P0" … for movable ones. */
    val key: String,
)

data class DayInfo(
    val date: LocalDate,
    /** Everything remembered that day, most important first. */
    val saints: List<Saint>,
    /** Names that celebrate (no duplicates). */
    val names: List<String>,
    val fast: Fast,
    val holiday: String?,
    /** Great feast: shown in red. */
    val major: Boolean,
) {
    val title: String get() = saints.firstOrNull()?.title.orEmpty()
}

/** A movable (Easter-dependent) feast of a year. */
data class MovableFeast(val date: LocalDate, val title: String, val names: List<String>)

/**
 * The Greek Orthodox calendar: fixed days from days/MM.tsv, Easter-dependent feasts from movable.tsv,
 * everyday name forms from names.tsv and apolytikia from hymns.tsv. [read] gives the text of an asset file.
 */
class Eortologio(read: (String) -> String) {
    private val fixed = HashMap<String, Saint>()
    private val movable = ArrayList<Pair<Int, Saint>>()
    val index: NameIndex

    init {
        val hymns = HashMap<String, String>()
        for (line in read("hymns.tsv").lines()) {
            val p = line.split('\t'); if (p.size >= 2) hymns[p[0]] = p[1]
        }
        for (m in 1..12) for (line in read("days/%02d.tsv".format(m)).lines()) {
            val p = line.split('\t'); if (p.size < 4) continue
            fixed[p[0]] = Saint(p[1], p[3], split(p[2]), hymns[p[0]], p[0])
        }
        for (line in read("movable.tsv").lines()) {
            val p = line.split('\t'); if (p.size < 4) continue
            val off = p[0].toInt()
            val key = "P$off"
            movable += off to Saint(p[1], p[3], split(p[2]), hymns[key], key)
        }
        val variants = HashMap<String, List<String>>()
        for (line in read("names.tsv").lines()) {
            val p = line.split('\t'); if (p.size >= 2) variants[p[0]] = split(p[1])
        }
        val canonical = LinkedHashSet<String>()
        fixed.values.forEach { canonical += it.names }
        movable.forEach { canonical += it.second.names }
        canonical += listOf("Ιωσήφ", "Δαυίδ", "Ιάκωβος")
        index = NameIndex(canonical, variants)
    }

    private fun split(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private fun key(m: Int, d: Int) = "%02d%02d".format(m, d)

    /** Fixed-day entry; 29 February's saint is kept on the 28th in other years. */
    private fun fixedFor(date: LocalDate): List<Saint> {
        val s = fixed[key(date.monthValue, date.dayOfMonth)]?.let { listOf(it) }.orEmpty()
        return if (date.month == Month.FEBRUARY && date.dayOfMonth == 28 && !date.isLeapYear)
            s + listOfNotNull(fixed["0229"]) else s
    }

    /** Saint of a fixed day for the Αγιολόγιο (all 366). */
    fun saintOf(md: MonthDay): Saint? = fixed[key(md.monthValue, md.dayOfMonth)]
    fun allFixed(): List<Saint> = fixed.values.sortedBy { it.key }
    fun allMovable(): List<Pair<Int, Saint>> = movable.sortedBy { it.first }
    fun saint(key: String): Saint? = fixed[key] ?: movable.firstOrNull { it.second.key == key }?.second

    private val georgeKey = "0423"
    private val markKey = "0425"

    fun day(date: LocalDate): DayInfo {
        val p = Pascha.of(date.year)
        val off = Pascha.offset(date)
        val list = ArrayList<Saint>()
        movable.filter { it.first == off }.forEach { list += it.second }

        // St George and St Mark move after Easter when they fall before it (or in Holy Week / on Easter)
        val george = LocalDate.of(date.year, 4, 23)
        val georgeDay = if (!george.isAfter(p)) p.plusDays(1) else george
        val mark = LocalDate.of(date.year, 4, 25)
        val markDay = if (!mark.isAfter(p)) p.plusDays(2) else mark
        for (s in fixedFor(date)) {
            list += when {
                s.key == georgeKey && georgeDay != date ->
                    s.copy(title = s.title + " (η γιορτή μεταφέρεται στις ${georgeDay.dayOfMonth}/${georgeDay.monthValue})", names = emptyList())
                s.key == markKey && markDay != date ->
                    s.copy(title = s.title + " (η γιορτή μεταφέρεται στις ${markDay.dayOfMonth}/${markDay.monthValue})", names = emptyList())
                else -> s
            }
        }
        if (date == georgeDay && date != george) fixed[georgeKey]?.let { list.add(0, it.copy(title = it.title + " (μεταφέρεται)")) }
        if (date == markDay && date != mark) fixed[markKey]?.let { list += it.copy(title = it.title + " (μεταφέρεται)") }

        // Sunday after Christmas: Joseph, David, James (26 Dec if there is no Sunday 26–31 Dec)
        if (date.monthValue == 12 && date.dayOfMonth >= 26) {
            val sunday = (26..31).map { LocalDate.of(date.year, 12, it) }.firstOrNull { it.dayOfWeek == DayOfWeek.SUNDAY }
                ?: LocalDate.of(date.year, 12, 26)
            if (date == sunday) list += Saint(
                "Κυριακή μετά τη Χριστού Γέννηση: Ιωσήφ ο Μνήστωρ, Δαυίδ ο Προφητάναξ, Ιάκωβος ο Αδελφόθεος",
                "Την Κυριακή μετά τα Χριστούγεννα τιμώνται ο Ιωσήφ ο Μνήστωρ, που φρόντισε τη Θεοτόκο και τον Χριστό, ο βασιλιάς και προφήτης Δαυίδ, πρόγονος του Χριστού, και ο Ιάκωβος ο Αδελφόθεος.",
                listOf("Ιωσήφ", "Δαυίδ", "Ιάκωβος"), null, "SAC",
            )
        }
        val names = LinkedHashSet<String>()
        list.forEach { names += it.names }
        val holiday = Holidays.name(date)
        return DayInfo(date, list, names.toList(), Fasting.of(date), holiday, isMajor(date, off) || holiday != null)
    }

    private val majorFixed = setOf("0101", "0106", "0202", "0325", "0806", "0815", "0908", "0914", "1121", "1225")
    private fun isMajor(date: LocalDate, off: Int) =
        key(date.monthValue, date.dayOfMonth) in majorFixed || off in setOf(-7, 0, 39, 49) || date.dayOfWeek == DayOfWeek.SUNDAY

    /** Easter-dependent feasts of a year, in date order. */
    fun movableFeasts(year: Int): List<MovableFeast> {
        val p = Pascha.of(year)
        val out = movable.map { (o, s) -> MovableFeast(p.plusDays(o.toLong()), s.title, s.names) }.toMutableList()
        val george = LocalDate.of(year, 4, 23)
        if (!george.isAfter(p)) out += MovableFeast(p.plusDays(1), "Γεώργιος ο Τροπαιοφόρος (μεταφέρεται)", listOf("Γεώργιος", "Γεωργία"))
        val mark = LocalDate.of(year, 4, 25)
        if (!mark.isAfter(p)) out += MovableFeast(p.plusDays(2), "Μάρκος ο Ευαγγελιστής (μεταφέρεται)", listOf("Μάρκος"))
        out += MovableFeast(p.plusDays(57), "Αρχή νηστείας Αγίων Αποστόλων", emptyList())
        return out.distinctBy { it.date to it.title }.sortedBy { it.date }
    }

    /** Days of [year] on which a canonical name celebrates. */
    fun datesOf(name: String, year: Int): List<Pair<LocalDate, String>> {
        val out = ArrayList<Pair<LocalDate, String>>()
        var d = LocalDate.of(year, 1, 1)
        while (d.year == year) {
            val info = day(d)
            if (name in info.names) out += d to info.saints.first { name in it.names }.title
            d = d.plusDays(1)
        }
        return out
    }

    /** The name days of a canonical name from [from] on, within [days] days. */
    fun nextDates(name: String, from: LocalDate, days: Int = 366): List<LocalDate> {
        val out = ArrayList<LocalDate>()
        for (i in 0 until days) {
            val d = from.plusDays(i.toLong())
            if (name in namesOf(d)) out += d
        }
        return out
    }

    private val namesCache = HashMap<LocalDate, List<String>>()
    fun namesOf(date: LocalDate): List<String> = synchronized(namesCache) {
        namesCache.getOrPut(date) { day(date).names }
    }
}

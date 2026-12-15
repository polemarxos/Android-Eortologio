package com.polemarxos.eortologio.ui

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Greek dates without relying on the phone's locale. */
object Fmt {
    val dayNames = listOf("Δευτέρα", "Τρίτη", "Τετάρτη", "Πέμπτη", "Παρασκευή", "Σάββατο", "Κυριακή")
    val dayShortNames = listOf("Δε", "Τρ", "Τε", "Πε", "Πα", "Σα", "Κυ")
    val months = listOf("Ιανουάριος", "Φεβρουάριος", "Μάρτιος", "Απρίλιος", "Μάιος", "Ιούνιος",
        "Ιούλιος", "Αύγουστος", "Σεπτέμβριος", "Οκτώβριος", "Νοέμβριος", "Δεκέμβριος")
    val monthsOf = listOf("Ιανουαρίου", "Φεβρουαρίου", "Μαρτίου", "Απριλίου", "Μαΐου", "Ιουνίου",
        "Ιουλίου", "Αυγούστου", "Σεπτεμβρίου", "Οκτωβρίου", "Νοεμβρίου", "Δεκεμβρίου")
    private val monthsShort = listOf("Ιαν", "Φεβ", "Μαρ", "Απρ", "Μαΐ", "Ιουν", "Ιουλ", "Αυγ", "Σεπ", "Οκτ", "Νοε", "Δεκ")

    fun dayName(d: DayOfWeek) = dayNames[d.value - 1]

    /** "Τρίτη 15 Δεκεμβρίου" */
    fun long(d: LocalDate) = "${dayName(d.dayOfWeek)} ${d.dayOfMonth} ${monthsOf[d.monthValue - 1]}"
    /** "Τρίτη 15 Δεκεμβρίου 2026" */
    fun full(d: LocalDate) = long(d) + " ${d.year}"
    /** "15 Δεκ" */
    fun short(d: LocalDate) = "${d.dayOfMonth} ${monthsShort[d.monthValue - 1]}"
    /** "15 Δεκεμβρίου" */
    fun dayMonth(d: LocalDate) = "${d.dayOfMonth} ${monthsOf[d.monthValue - 1]}"
    fun dayMonth(m: Int, day: Int) = "$day ${monthsOf[m - 1]}"
    /** "Τρ 15/12" */
    fun dayShort(d: LocalDate) = "${dayShortNames[d.dayOfWeek.value - 1]} ${d.dayOfMonth}/${d.monthValue}"
    fun time(t: LocalTime?) = t?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "—"

    /** "σήμερα", "αύριο", "σε 5 ημέρες", "πριν 3 ημέρες" */
    fun relative(d: LocalDate, today: LocalDate): String {
        val n = d.toEpochDay() - today.toEpochDay()
        return when {
            n == 0L -> "σήμερα"
            n == 1L -> "αύριο"
            n == -1L -> "χθες"
            n > 1 -> "σε $n ημέρες"
            else -> "πριν ${-n} ημέρες"
        }
    }
}

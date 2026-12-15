package com.polemarxos.eortologio.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.MonthDay

/** What the usual Greek Orthodox practice allows on a day, from strictest to none. */
enum class Fast(val label: String, val detail: String) {
    STRICT("Αυστηρή νηστεία", "Χωρίς λάδι, κρασί, ψάρι, γαλακτοκομικά, αυγά και κρέας"),
    OIL("Λάδι και κρασί", "Επιτρέπονται λάδι και κρασί, όχι ψάρι, γαλακτοκομικά, αυγά ή κρέας"),
    ROE("Αυγοτάραχο", "Επιτρέπονται αυγοτάραχο, λάδι και κρασί"),
    FISH("Ψάρι", "Επιτρέπονται ψάρι, λάδι και κρασί, όχι γαλακτοκομικά, αυγά ή κρέας"),
    DAIRY("Γαλακτοκομικά", "Επιτρέπονται γαλακτοκομικά, αυγά και ψάρι, όχι κρέας"),
    NONE("Κατάλυση πάντων", "Δεν νηστεύουμε σήμερα"),
}

object Fasting {
    private fun md(m: Int, d: Int) = MonthDay.of(m, d)

    /** Feasts that turn a Wednesday or Friday fast into fish. */
    private val fishFeasts = setOf(md(2, 2), md(3, 25), md(6, 24), md(6, 29), md(8, 6), md(8, 15), md(9, 8), md(11, 21))

    fun of(date: LocalDate): Fast {
        val off = Pascha.offset(date)
        val m = MonthDay.from(date)
        val dow = date.dayOfWeek
        val wedFri = dow == DayOfWeek.WEDNESDAY || dow == DayOfWeek.FRIDAY
        val weekend = dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY

        // Fast-free periods
        if (m >= md(12, 25) || m <= md(1, 4)) return Fast.NONE
        if (off in -69..-63) return Fast.NONE          // week after the Publican and the Pharisee
        if (off in 0..6) return Fast.NONE              // Bright Week
        if (off in 50..55) return Fast.NONE            // week after Pentecost
        if (m == md(1, 6)) return Fast.NONE

        // Cheesefare week
        if (off in -55..-49) return Fast.DAIRY

        // Great Lent and Holy Week
        if (off in -48..-1) return when {
            off == -2 || off == -1 -> Fast.STRICT
            off == -3 -> Fast.OIL
            off == -7 -> Fast.FISH
            off == -8 -> Fast.ROE
            m == md(3, 25) -> if (off >= -6) Fast.OIL else Fast.FISH
            weekend -> Fast.OIL
            else -> Fast.STRICT
        }

        // Single fast days
        if (m == md(1, 5) || m == md(8, 29)) return if (weekend) Fast.OIL else Fast.STRICT
        if (m == md(9, 14)) return if (weekend) Fast.OIL else Fast.STRICT

        // Fast of the Holy Apostles: Monday after All Saints until 28 June
        val apostlesStart = Pascha.of(date.year).plusDays(57)
        if (!date.isBefore(apostlesStart) && m <= md(6, 28)) return when {
            m == md(6, 24) -> Fast.FISH
            wedFri -> Fast.OIL
            else -> Fast.FISH
        }

        // Dormition fast 1–14 August
        if (m >= md(8, 1) && m <= md(8, 14)) return when {
            m == md(8, 6) -> Fast.FISH
            weekend -> Fast.OIL
            else -> Fast.STRICT
        }

        // Nativity fast 15 November – 24 December
        if (m >= md(11, 15) && m <= md(12, 24)) return when {
            m == md(11, 21) -> Fast.FISH
            m == md(12, 24) -> Fast.STRICT
            m >= md(12, 18) -> if (wedFri) Fast.STRICT else Fast.OIL
            wedFri -> Fast.STRICT
            else -> Fast.FISH
        }

        // Ordinary Wednesdays and Fridays
        if (wedFri) {
            if (m in fishFeasts) return Fast.FISH
            if (off == 24 || off == 38) return Fast.FISH       // Mid-Pentecost, leave-taking of Pascha
            if (off in 7..48) return Fast.OIL
            return Fast.STRICT
        }
        return Fast.NONE
    }
}

/** Greek public holidays. */
object Holidays {
    fun name(date: LocalDate): String? {
        val off = Pascha.offset(date)
        return when {
            off == -48 -> "Καθαρά Δευτέρα"
            off == -2 -> "Μεγάλη Παρασκευή"
            off == 0 -> "Κυριακή του Πάσχα"
            off == 1 -> "Δευτέρα του Πάσχα"
            off == 50 -> "Αγίου Πνεύματος"
            else -> when (date.monthValue * 100 + date.dayOfMonth) {
                101 -> "Πρωτοχρονιά"
                106 -> "Θεοφάνεια"
                325 -> "Εθνική επέτειος"
                501 -> "Πρωτομαγιά"
                815 -> "Κοίμηση της Θεοτόκου"
                1028 -> "Εθνική επέτειος"
                1225 -> "Χριστούγεννα"
                1226 -> "Σύναξη της Θεοτόκου"
                else -> null
            }
        }
    }
}

package com.polemarxos.eortologio.data

import java.time.LocalDate

/** Orthodox Easter (Julian computus, shown in the Gregorian calendar). */
object Pascha {
    private val cache = HashMap<Int, LocalDate>()

    fun of(year: Int): LocalDate = synchronized(cache) {
        cache.getOrPut(year) {
            val a = year % 4
            val b = year % 7
            val c = year % 19
            val d = (19 * c + 15) % 30
            val e = (2 * a + 4 * b - d + 34) % 7
            val month = (d + e + 114) / 31
            val day = (d + e + 114) % 31 + 1
            // Julian → Gregorian difference: 13 days in 1900–2099, in general by century
            val julianShift = year / 100 - year / 400 - 2
            LocalDate.of(year, month, day).plusDays(julianShift.toLong())
        }
    }

    /** Days from this year's Pascha to [date] (negative before it). */
    fun offset(date: LocalDate): Int = (date.toEpochDay() - of(date.year).toEpochDay()).toInt()
}

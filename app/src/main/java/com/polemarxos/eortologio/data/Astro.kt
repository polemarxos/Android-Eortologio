package com.polemarxos.eortologio.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

data class City(val name: String, val lat: Double, val lon: Double, val zone: String = "Europe/Athens")

object Cities {
    val all = listOf(
        City("Αθήνα", 37.98, 23.73), City("Θεσσαλονίκη", 40.64, 22.94), City("Πάτρα", 38.25, 21.73),
        City("Ηράκλειο", 35.34, 25.13), City("Λάρισα", 39.64, 22.42), City("Βόλος", 39.36, 22.94),
        City("Ιωάννινα", 39.66, 20.85), City("Χανιά", 35.51, 24.02), City("Ρόδος", 36.43, 28.22),
        City("Καβάλα", 40.94, 24.41), City("Αλεξανδρούπολη", 40.85, 25.87), City("Κέρκυρα", 39.62, 19.92),
        City("Καλαμάτα", 37.04, 22.11), City("Τρίπολη", 37.51, 22.37), City("Κοζάνη", 40.30, 21.79),
        City("Σέρρες", 41.09, 23.55), City("Μυτιλήνη", 39.11, 26.55), City("Χίος", 38.37, 26.14),
        City("Λευκωσία", 35.17, 33.36, "Asia/Nicosia"), City("Λεμεσός", 34.68, 33.04, "Asia/Nicosia"),
    )
    fun byName(n: String?) = all.firstOrNull { it.name == n } ?: all[0]
}

data class SunTimes(val rise: LocalTime?, val set: LocalTime?)

enum class MoonPhase(val label: String, val symbol: String) {
    NEW("Νέα σελήνη", "🌑"), WAXING_CRESCENT("Αύξων μηνίσκος", "🌒"), FIRST_QUARTER("Πρώτο τέταρτο", "🌓"),
    WAXING_GIBBOUS("Αύξουσα σελήνη", "🌔"), FULL("Πανσέληνος", "🌕"), WANING_GIBBOUS("Φθίνουσα σελήνη", "🌖"),
    LAST_QUARTER("Τελευταίο τέταρτο", "🌗"), WANING_CRESCENT("Φθίνων μηνίσκος", "🌘"),
}

object Astro {
    private fun rad(d: Double) = d * PI / 180
    private fun deg(r: Double) = r * 180 / PI

    /** Sunrise and sunset (NOAA method, ±1 minute) in the city's local time. */
    fun sun(date: LocalDate, city: City): SunTimes {
        val zone = ZoneId.of(city.zone)
        val n = date.dayOfYear
        fun event(rising: Boolean): LocalTime? {
            val lngHour = city.lon / 15
            val t = n + ((if (rising) 6.0 else 18.0) - lngHour) / 24
            val m = 0.9856 * t - 3.289
            var l = m + 1.916 * sin(rad(m)) + 0.020 * sin(rad(2 * m)) + 282.634
            l = (l % 360 + 360) % 360
            var ra = deg(atan2(0.91764 * sin(rad(l)), cos(rad(l))))
            ra = (ra % 360 + 360) % 360
            ra += floor(l / 90) * 90 - floor(ra / 90) * 90
            ra /= 15
            val sinDec = 0.39782 * sin(rad(l))
            val cosDec = cos(asin(sinDec))
            val cosH = (cos(rad(90.833)) - sinDec * sin(rad(city.lat))) / (cosDec * cos(rad(city.lat)))
            if (cosH > 1 || cosH < -1) return null
            val h = (if (rising) 360 - deg(acos(cosH)) else deg(acos(cosH))) / 15
            val localMean = h + ra - 0.06571 * t - 6.622
            var ut = (localMean - lngHour) % 24
            if (ut < 0) ut += 24
            val minutes = Math.round(ut * 60).toInt()
            val utc = date.atStartOfDay(ZoneId.of("UTC")).plusMinutes(minutes.toLong())
            return utc.withZoneSameInstant(zone).toLocalTime()
        }
        return SunTimes(event(true), event(false))
    }

    /** Moon age in days (0 = new moon) at local noon. */
    fun moonAge(date: LocalDate): Double {
        val noon = ZonedDateTime.of(date, LocalTime.NOON, ZoneId.of("Europe/Athens")).toEpochSecond()
        val jd = noon / 86400.0 + 2440587.5
        val synodic = 29.530588853
        val age = (jd - 2451550.1) % synodic
        return if (age < 0) age + synodic else age
    }

    fun moonPhase(date: LocalDate): MoonPhase {
        val a = moonAge(date)
        return when {
            a < 1.0 || a >= 28.53 -> MoonPhase.NEW
            a < 6.38 -> MoonPhase.WAXING_CRESCENT
            a < 8.38 -> MoonPhase.FIRST_QUARTER
            a < 13.77 -> MoonPhase.WAXING_GIBBOUS
            a < 15.77 -> MoonPhase.FULL
            a < 21.15 -> MoonPhase.WANING_GIBBOUS
            a < 23.15 -> MoonPhase.LAST_QUARTER
            else -> MoonPhase.WANING_CRESCENT
        }
    }

    /** Fraction of the moon that is lit, 0–1. */
    fun moonLit(date: LocalDate): Double = (1 - cos(2 * PI * moonAge(date) / 29.530588853)) / 2

}

package com.polemarxos.eortologio

import com.polemarxos.eortologio.data.Astro
import com.polemarxos.eortologio.data.Cities
import com.polemarxos.eortologio.data.Eortologio
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Events
import com.polemarxos.eortologio.data.Fast
import com.polemarxos.eortologio.data.Fasting
import com.polemarxos.eortologio.data.Holidays
import com.polemarxos.eortologio.data.MoonPhase
import com.polemarxos.eortologio.data.Names
import com.polemarxos.eortologio.data.Pascha
import com.polemarxos.eortologio.data.Person
import com.polemarxos.eortologio.data.Wishes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.MonthDay

class CalendarTest {
    companion object {
        val cal = Eortologio { name ->
            CalendarTest::class.java.getResourceAsStream("/$name")!!.bufferedReader(Charsets.UTF_8).readText()
        }
    }

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test fun orthodoxEaster() {
        assertEquals(d(2023, 4, 16), Pascha.of(2023))
        assertEquals(d(2024, 5, 5), Pascha.of(2024))
        assertEquals(d(2025, 4, 20), Pascha.of(2025))
        assertEquals(d(2026, 4, 12), Pascha.of(2026))
        assertEquals(d(2027, 5, 2), Pascha.of(2027))
        assertEquals(d(2028, 4, 16), Pascha.of(2028))
        assertEquals(d(2030, 4, 28), Pascha.of(2030))
        assertEquals(d(2010, 4, 4), Pascha.of(2010))
    }

    @Test fun everyDayHasASaintWithAStory() {
        for (m in 1..12) for (day in 1..MonthDay.of(m, 1).month.maxLength()) {
            val s = cal.saintOf(MonthDay.of(m, day))
            assertNotNull("$m/$day", s)
            assertTrue("$m/$day bio", s!!.bio.length > 40)
        }
        assertEquals(366, cal.allFixed().size)
    }

    @Test fun nameDaysFromTheGreekCalendar() {
        // Λεωνίδας: 15 Απριλίου (Άγιος Λεωνίδης), not Αγίων Πάντων
        assertEquals(listOf(d(2026, 4, 15)), cal.datesOf("Λεωνίδας", 2026).map { it.first })
        assertTrue(cal.namesOf(d(2026, 4, 15)).contains("Λεωνίδας"))
        assertTrue(d(2026, 8, 15) in cal.datesOf("Παναγιώτης", 2026).map { it.first })
        assertTrue(d(2026, 11, 21) !in cal.datesOf("Παναγιώτης", 2026).map { it.first })
        assertTrue(cal.index.canonicalFor("Λεφτέρης").contains("Ελευθέριος"))
        assertTrue(d(2026, 1, 1) in cal.datesOf("Τηλέμαχος", 2026).map { it.first })
    }

    @Test fun everyDayOfSeveralYearsWorks() {
        for (y in 2020..2035) {
            var date = d(y, 1, 1)
            while (date.year == y) {
                val info = cal.day(date)
                assertTrue("$date", info.saints.isNotEmpty())
                date = date.plusDays(1)
            }
        }
    }

    @Test fun wellKnownNameDays() {
        assertTrue("Βασίλειος" in cal.day(d(2026, 1, 1)).names)
        assertTrue("Ιωάννης" in cal.day(d(2026, 1, 7)).names)
        assertTrue("Κωνσταντίνος" in cal.day(d(2026, 5, 21)).names)
        assertTrue("Ελένη" in cal.day(d(2026, 5, 21)).names)
        assertTrue("Δημήτριος" in cal.day(d(2026, 10, 26)).names)
        assertTrue("Νικόλαος" in cal.day(d(2026, 12, 6)).names)
        assertTrue("Μαρία" in cal.day(d(2026, 8, 15)).names)
        assertTrue("Χρήστος" in cal.day(d(2026, 12, 25)).names)
    }

    @Test fun georgeMovesAfterEaster() {
        // 2026: Easter 12 April → George on 23 April
        assertTrue("Γεώργιος" in cal.day(d(2026, 4, 23)).names)
        // 2024: Easter 5 May → George on Easter Monday 6 May, not on 23 April
        assertFalse("Γεώργιος" in cal.day(d(2024, 4, 23)).names)
        assertTrue("Γεώργιος" in cal.day(d(2024, 5, 6)).names)
        assertTrue("Μάρκος" in cal.day(d(2024, 5, 7)).names)
        // 2025: Easter 20 April → George on 23 April (Wednesday of Bright Week)
        assertTrue("Γεώργιος" in cal.day(d(2025, 4, 23)).names)
    }

    @Test fun movableNameDays() {
        val p = Pascha.of(2026)
        assertTrue("Λάζαρος" in cal.day(p.minusDays(8)).names)
        assertTrue("Θωμάς" in cal.day(p.plusDays(7)).names)
        assertTrue("Ζωή" in cal.day(p.plusDays(5)).names)
        assertTrue("Ηλέκτρα" in cal.day(p.plusDays(56)).names)
        assertTrue("Λεωνίδας" !in cal.day(p.plusDays(56)).names)
        assertEquals(cal.datesOf("Λάζαρος", 2026).single().first, d(2026, 4, 4))
    }

    @Test fun leapDay() {
        assertTrue("Κασσιανός" in cal.day(d(2028, 2, 29)).names)
        assertTrue("Κασσιανός" in cal.day(d(2026, 2, 28)).names)
        assertFalse("Κασσιανός" in cal.day(d(2028, 2, 28)).names)
    }

    @Test fun sundayAfterChristmas() {
        // 2026: 27 December is a Sunday
        assertTrue("Ιωσήφ" in cal.day(d(2026, 12, 27)).names)
        assertFalse("Ιωσήφ" in cal.day(d(2026, 12, 26)).names)
    }

    @Test fun namesInEveryForm() {
        assertEquals(setOf("Γεώργιος"), cal.index.canonicalFor("Γιώργος"))
        assertEquals(setOf("Γεώργιος"), cal.index.canonicalFor("ΓΙΩΡΓΟΣ"))
        assertEquals(setOf("Γεώργιος"), cal.index.canonicalFor("Giorgos"))
        assertEquals(setOf("Ιωάννης"), cal.index.canonicalFor("Yiannis"))
        assertEquals(setOf("Ιωάννης"), cal.index.canonicalFor("Giannis Papadopoulos"))
        assertEquals(setOf("Κωνσταντίνος"), cal.index.canonicalFor("Konstantinos"))
        assertEquals(setOf("Κωνσταντίνος"), cal.index.canonicalFor("Κώστας"))
        assertEquals(setOf("Χριστίνα"), cal.index.canonicalFor("Christina"))
        assertEquals(setOf("Ευάγγελος"), cal.index.canonicalFor("Vangelis"))
        assertEquals(setOf("Παναγιώτα"), cal.index.canonicalFor("Γιώτα"))
        assertTrue(cal.index.canonicalFor("Τάκης").containsAll(setOf("Παναγιώτης", "Δημήτριος")))
        assertTrue(cal.index.canonicalFor("Xyz").isEmpty())
        assertEquals("Γεώργιος", cal.index.search("γιωρ").first())
        assertEquals("Ελευθέριος", cal.index.search("λευτερης").first())
    }

    @Test fun plainText() {
        assertEquals("γιωργοσ", Names.plain("Γιώργος"))
        assertEquals("αι", Names.plain("ΑΪ"))
    }

    @Test fun fasting() {
        // 2026: Clean Monday 23 Feb, Easter 12 Apr
        assertEquals(Fast.STRICT, Fasting.of(d(2026, 2, 23)))
        assertEquals(Fast.OIL, Fasting.of(d(2026, 2, 28)))      // Saturday in Lent
        assertEquals(Fast.FISH, Fasting.of(d(2026, 3, 25)))      // Annunciation
        assertEquals(Fast.FISH, Fasting.of(d(2026, 4, 5)))       // Palm Sunday
        assertEquals(Fast.ROE, Fasting.of(d(2026, 4, 4)))        // Lazarus Saturday
        assertEquals(Fast.STRICT, Fasting.of(d(2026, 4, 10)))    // Good Friday
        assertEquals(Fast.NONE, Fasting.of(d(2026, 4, 12)))      // Easter
        assertEquals(Fast.NONE, Fasting.of(d(2026, 4, 17)))      // Friday of Bright Week
        assertEquals(Fast.DAIRY, Fasting.of(d(2026, 2, 18)))     // Wednesday of Cheesefare week
        assertEquals(Fast.NONE, Fasting.of(d(2026, 12, 25)))
        assertEquals(Fast.NONE, Fasting.of(d(2027, 1, 1)))
        assertEquals(Fast.STRICT, Fasting.of(d(2027, 1, 5)))
        assertEquals(Fast.FISH, Fasting.of(d(2026, 8, 6)))       // Transfiguration
        assertEquals(Fast.STRICT, Fasting.of(d(2026, 8, 4)))     // Dormition fast weekday
        assertEquals(Fast.FISH, Fasting.of(d(2026, 11, 21)))
        assertEquals(Fast.FISH, Fasting.of(d(2026, 12, 15)))     // Nativity fast, Tuesday
        assertEquals(Fast.STRICT, Fasting.of(d(2026, 12, 16)))   // Nativity fast, Wednesday
        assertEquals(Fast.STRICT, Fasting.of(d(2026, 10, 2)))    // ordinary Friday
        assertEquals(Fast.NONE, Fasting.of(d(2026, 10, 1)))      // ordinary Thursday
        assertEquals(Fast.FISH, Fasting.of(d(2025, 8, 15)))      // Dormition on a Friday
        assertEquals(Fast.STRICT, Fasting.of(d(2026, 9, 14)))    // Exaltation (Monday)
    }

    @Test fun holidays() {
        assertEquals("Καθαρά Δευτέρα", Holidays.name(d(2026, 2, 23)))
        assertEquals("Αγίου Πνεύματος", Holidays.name(d(2026, 6, 1)))
        assertEquals("Εθνική επέτειος", Holidays.name(d(2026, 10, 28)))
        assertNull(Holidays.name(d(2026, 10, 27)))
    }

    @Test fun sunAndMoon() {
        val athens = Cities.all[0]
        val s = Astro.sun(d(2026, 6, 21), athens)
        assertTrue(s.rise!!.hour == 6 && s.rise!!.minute in 0..15)
        assertTrue(s.set!!.hour == 20 && s.set!!.minute in 40..59)
        val w = Astro.sun(d(2026, 12, 21), athens)
        assertTrue(w.rise!!.hour == 7 && w.rise!!.minute in 30..45)
        assertTrue(w.set!!.hour == 17 && w.set!!.minute in 0..15)
        // Known full moon 2026-01-03, new moon 2026-01-18
        assertEquals(MoonPhase.FULL, Astro.moonPhase(d(2026, 1, 3)))
        assertEquals(MoonPhase.NEW, Astro.moonPhase(d(2026, 1, 18)))
    }

    @Test fun peopleEvents() {
        val people = listOf(
            Person("c:1", "Γιώργος Παπάς", "Γιώργος", birthday = MonthDay.of(12, 6), birthYear = 1990),
            Person("c:2", "Nikos K.", "Nikos"),
            Person("m:3", "Αλέξης", "Αλέξης", nameDay = "Αλέξανδρος"),
        )
        val dec6 = Events.on(cal, people, d(2026, 12, 6))
        assertEquals(2, dec6.size)
        assertTrue(dec6.any { it.kind == EventKind.NAMEDAY && it.person.key == "c:2" })
        val bd = dec6.single { it.kind == EventKind.BIRTHDAY }
        assertEquals(36, bd.age)
        assertTrue(Events.on(cal, people, d(2026, 8, 30)).any { it.person.key == "m:3" })
        assertTrue(Events.upcoming(cal, people, d(2026, 4, 1), 60).any { it.person.key == "c:1" && it.kind == EventKind.NAMEDAY })
    }

    @Test fun vocative() {
        assertEquals("Γιώργο", Wishes.vocative("Γιώργος"))
        assertEquals("Κωνσταντίνε", Wishes.vocative("Κωνσταντίνος"))
        assertEquals("Νικόλαε", Wishes.vocative("Νικόλαος"))
        assertEquals("Σταύρο", Wishes.vocative("Σταύρος"))
        assertEquals("Γιάννη", Wishes.vocative("Γιάννης"))
        assertEquals("Ανδρέα", Wishes.vocative("Ανδρέας"))
        assertEquals("Μαρία", Wishes.vocative("Μαρία"))
    }

    @Test fun movableList() {
        val f = cal.movableFeasts(2026)
        assertEquals(d(2026, 4, 12), f.first { it.title.contains("ΠΑΣΧΑ") }.date)
        assertEquals(d(2026, 5, 31), f.first { it.title == "Η Αγία Πεντηκοστή" }.date)
        assertEquals(d(2026, 2, 23), f.first { it.title == "Καθαρά Δευτέρα" }.date)
    }

    @Test fun changesHasThisVersion() {
        val gradle = File("build.gradle.kts").readText()
        val version = Regex("val appVersion = \"([0-9.]+)\"").find(gradle)!!.groupValues[1]
        val changes = File("../CHANGES.md").readText()
        assertEquals(version, Regex("^## ([0-9.]+)", RegexOption.MULTILINE).find(changes)!!.groupValues[1])
    }
}

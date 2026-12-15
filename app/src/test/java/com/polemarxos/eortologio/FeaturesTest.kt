package com.polemarxos.eortologio

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Person
import com.polemarxos.eortologio.data.PersonEvent
import com.polemarxos.eortologio.store.Backup
import com.polemarxos.eortologio.store.Prefs
import com.polemarxos.eortologio.store.SaintImages
import com.polemarxos.eortologio.store.ThemeMode
import com.polemarxos.eortologio.widget.WKind
import com.polemarxos.eortologio.widget.WOptions
import com.polemarxos.eortologio.widget.WStyle
import com.polemarxos.eortologio.widget.WidgetStore
import com.polemarxos.eortologio.widget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.MonthDay

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeaturesTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Test fun widgetOptionsAreKeptPerWidget() {
        val o = WOptions(icon = false, sky = true, birthdays = false, days = 30, style = WStyle.LIGHT, text = 1.2f)
        WidgetStore.put(app, 7, o)
        assertEquals(o, WidgetStore.get(app, 7, WKind.FULL))
        assertEquals(WKind.BIRTHDAYS.defaults, WidgetStore.get(app, 8, WKind.BIRTHDAYS))
        WidgetStore.remove(app, 7)
        assertEquals(WKind.FULL.defaults, WidgetStore.get(app, 7, WKind.FULL))
    }

    @Test fun backupRoundTrip() {
        val prefs = Prefs(app)
        prefs.theme = ThemeMode.DARK
        prefs.notifyAt = 8 * 60 + 30
        prefs.manual = listOf(Person("m:1", "Γιαγιά Ελένη", "Ελένη", "6900000000", MonthDay.of(3, 4), 1940))
        prefs.nameDayWishes = listOf("Χρόνια πολλά {όνομα}!")
        val json = Backup.toJson(app)
        prefs.theme = ThemeMode.LIGHT; prefs.notifyAt = 0; prefs.manual = emptyList(); prefs.nameDayWishes = emptyList()
        assertEquals(1, Backup.fromJson(app, json))
        assertEquals(ThemeMode.DARK, prefs.theme)
        assertEquals(510, prefs.notifyAt)
        assertEquals("Γιαγιά Ελένη", prefs.manual.single().name)
        assertEquals(1940, prefs.manual.single().birthYear)
        assertEquals(listOf("Χρόνια πολλά {όνομα}!"), prefs.nameDayWishes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun notABackup() { Backup.fromJson(app, "{\"x\":1}") }

    @Test fun widgetLines() {
        val today = LocalDate.of(2026, 12, 15)
        val p = Person("c:1", "Μαρία Γεωργίου", "Μαρία", birthday = MonthDay.of(12, 16), birthYear = 1994)
        assertEquals("Αύριο · Μαρία Γ. · 🎂 κλείνει τα 32", Widgets.line(PersonEvent(p, EventKind.BIRTHDAY, today.plusDays(1), "", 32), today, true))
        assertEquals("Αύριο · Μαρία Γ. · 🎂 γενέθλια", Widgets.line(PersonEvent(p, EventKind.BIRTHDAY, today.plusDays(1), "", 32), today, false))
        assertEquals("Σήμερα · Μαρία Γ. · 🎉 γιορτή", Widgets.line(PersonEvent(p, EventKind.NAMEDAY, today, ""), today, true))
    }

    @Test fun everyWidgetRendersInEveryStyle() {
        SaintImages.enabled = false
        val people = listOf(Person("c:1", "Λευτέρης Π.", "Λευτέρης", birthday = MonthDay.of(12, 20), birthYear = 1980))
        for (k in WKind.entries) for (s in WStyle.entries) for (t in listOf(0.85f, 1.2f))
            Widgets.render(app, k, k.defaults.copy(style = s, text = t), LocalDate.of(2026, 12, 15), people)
    }

    @Test fun pictureSearchWords() {
        val cal = CalendarTest.cal
        assertEquals("Νικόλαος ο Θαυματουργός", SaintImages.query(cal.saint("1206")!!))
        assertEquals("Ευαγγελισμός της Θεοτόκου", SaintImages.query(cal.saint("0325")!!))
        assertEquals("Γεώργιος ο Τροπαιοφόρος", SaintImages.query(cal.saint("0423")!!))
        assertTrue(SaintImages.query(cal.saint("1213")!!).startsWith("Ευστράτιος"))
    }
}

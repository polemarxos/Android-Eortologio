package com.polemarxos.eortologio

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Person
import com.polemarxos.eortologio.data.PersonEvent
import com.polemarxos.eortologio.store.Article
import com.polemarxos.eortologio.store.Backup
import com.polemarxos.eortologio.store.Prefs
import com.polemarxos.eortologio.store.SaintImages
import com.polemarxos.eortologio.store.ThemeMode
import com.polemarxos.eortologio.widget.WKind
import com.polemarxos.eortologio.widget.Opt
import com.polemarxos.eortologio.widget.WOptions
import com.polemarxos.eortologio.widget.WidgetStore
import com.polemarxos.eortologio.widget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        val o = WOptions(icon = false, sky = true, birthdays = false, days = 30, bg = 0xFBF3E2, opacity = 60, frame = false, text = 1.2f)
        WidgetStore.put(app, 7, o)
        assertEquals(o, WidgetStore.get(app, 7, WKind.FULL))
        assertEquals(WKind.PEOPLE.defaults, WidgetStore.get(app, 8, WKind.PEOPLE))
        WidgetStore.remove(app, 7)
        assertEquals(WKind.FULL.defaults, WidgetStore.get(app, 7, WKind.FULL))
    }

    @Test fun listsCoverTheWholeYear() {
        for (k in WKind.entries) assertEquals(365, k.defaults.days)
        assertEquals(7, WKind.entries.size)
        // options saved by 1.1.0 (14 days) become a whole year
        assertEquals(365, WOptions.parse("""{"days":14,"style":"BLUE"}""", WKind.PEOPLE.defaults).days)
        // the old "Μπλε" preset becomes the blue colour, solid, with frame
        val old = WOptions.parse("""{"days":14,"style":"BLUE"}""", WKind.PEOPLE.defaults)
        assertEquals(0x1D3A5C, old.bg); assertEquals(95, old.opacity); assertTrue(old.frame)
        assertFalse(WOptions.parse("""{"style":"CLEAR"}""", WKind.PEOPLE.defaults).frame)
        // letters follow the background
        assertTrue(WOptions(bg = 0x1D3A5C).lightText)
        assertFalse(WOptions(bg = 0xFFFFFF).lightText)
        assertTrue(WOptions(bg = 0xFFFFFF, opacity = 10).lightText)
        assertFalse(WOptions(bg = 0x000000, tone = com.polemarxos.eortologio.widget.TextTone.DARK).lightText)
        // a choice made now is kept
        assertEquals(30, WOptions.parse(WOptions(days = 30).json(), WKind.PEOPLE.defaults).days)
        // a whole year of events, in date order
        val people = (1..300).map { Person("c:$it", "Επαφή $it", listOf("Γιώργος", "Μαρία", "Νίκος", "Ελένη", "Κώστας")[it % 5]) }
        val t = System.currentTimeMillis()
        val ev = com.polemarxos.eortologio.data.Events.upcoming(CalendarTest.cal, people, LocalDate.of(2026, 12, 15), 365)
        assertTrue("took ${System.currentTimeMillis() - t} ms", System.currentTimeMillis() - t < 3000)
        assertEquals(ev.sortedBy { it.date }, ev)
        assertTrue(ev.any { it.person.given == "Ελένη" && it.date == LocalDate.of(2027, 5, 21) })
    }

    @Test fun scrollingListOnTheHomeScreen() {
        SaintImages.enabled = false
        Prefs(app).useContacts = false
        Prefs(app).manual = listOf(
            Person("m:1", "Γιώργος Α.", "Γιώργος"), Person("m:2", "Μαρία Β.", "Μαρία", birthday = MonthDay.of(3, 3), birthYear = 1990),
        )
        val intent = android.content.Intent().putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 42)
        val f = org.robolectric.Robolectric.setupService(com.polemarxos.eortologio.widget.EventsService::class.java).onGetViewFactory(intent)
        f.onCreate(); f.onDataSetChanged()
        // a whole year: George (23/4 or Easter Monday), Maria (15/8, 21/11), Maria's birthday
        assertTrue("count ${f.count}", f.count >= 4)
        for (i in 0 until f.count) f.getViewAt(i)
        // the home-screen version of every list widget builds without error
        for (k in WKind.entries) Widgets.render(app, k, k.defaults, LocalDate.now(), id = 42)
        // every widget can show or hide the date and the fasting
        for (k in WKind.entries) {
            assertTrue(k.name, Opt.DATE in k.options && Opt.FAST in k.options)
            for (d in listOf(true, false)) for (f in listOf(true, false)) {
                Widgets.render(app, k, k.defaults.copy(date = d, fast = f), LocalDate.now(), id = 42)
                Widgets.render(app, k, k.defaults.copy(date = d, fast = f), LocalDate.now(), people = emptyList())
            }
        }
        val o = WKind.PEOPLE.defaults.copy(date = true, fast = true)
        assertEquals(o, WOptions.parse(o.json(), WKind.PEOPLE.defaults))
        assertEquals(false, WOptions.parse("{\"v\":2}", WKind.PEOPLE.defaults).date)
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

    @Test fun squareLinesAndCrops() {
        val today = LocalDate.of(2026, 12, 15)
        val p = Person("c:1", "Μαρία Γεωργίου", "Μαρία", birthday = MonthDay.of(12, 16), birthYear = 1994)
        assertEquals("Αύρ. 🎂 Μαρία Γεωργίου (32)", Widgets.shortLine(PersonEvent(p, EventKind.BIRTHDAY, today.plusDays(1), "", 32), today, true))
        assertEquals("20/12 (5 ημ.) 🎉 Μαρία Γεωργίου", Widgets.shortLine(PersonEvent(p, EventKind.NAMEDAY, LocalDate.of(2026, 12, 20), ""), today, true))
        val icon = android.graphics.Bitmap.createBitmap(800, 1000, android.graphics.Bitmap.Config.ARGB_8888)
        val sq = Widgets.cropTop(icon, 1f, 420); assertEquals(420, sq.width); assertEquals(420, sq.height)
        val wide = Widgets.cropTop(icon, 330f / 175f, 640); assertEquals(640, wide.width); assertEquals((640 / (330f / 175f)).toInt(), wide.height)
    }

    @Test fun widgetsRedrawOnANewDay() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        Widgets.drawnDay(ctx, LocalDate.now().minusDays(7))   // the phone skipped a week of updates
        assertTrue(Widgets.refreshIfNewDay(ctx))
        assertFalse(Widgets.refreshIfNewDay(ctx))           // once per day only
    }

    @Test fun selfUpdateFromGitHub() {
        assertTrue(com.polemarxos.eortologio.store.Updater.newer("1.10.0", "1.9.1"))
        assertTrue(com.polemarxos.eortologio.store.Updater.newer("v2.0", "1.9.9"))
        assertFalse(com.polemarxos.eortologio.store.Updater.newer("1.9.1", "1.9.1"))
        assertFalse(com.polemarxos.eortologio.store.Updater.newer("1.9.0", "1.9.1"))
        val json = """{"tag_name":"v1.10.0","draft":false,"prerelease":false,"body":"## Τι νέο υπάρχει\n- Αυτόματη ενημέρωση",
            "assets":[{"name":"Eortologio.apk","size":123,"browser_download_url":"https://x/Eortologio.apk"},
            {"name":"SHA256SUMS.txt","size":81,"browser_download_url":"https://x/SHA256SUMS.txt"}]}"""
        val r = com.polemarxos.eortologio.store.Updater.parse(json)!!
        assertEquals("1.10.0", r.version); assertEquals("• Αυτόματη ενημέρωση", r.notes)
        assertEquals("https://x/Eortologio.apk", r.apkUrl); assertEquals("https://x/SHA256SUMS.txt", r.sumsUrl)
        assertNull(com.polemarxos.eortologio.store.Updater.parse("""{"tag_name":"v9","draft":true,"assets":[]}"""))
    }

    @Test fun widgetLines() {
        val today = LocalDate.of(2026, 12, 15)
        val p = Person("c:1", "Μαρία Γεωργίου", "Μαρία", birthday = MonthDay.of(12, 16), birthYear = 1994)
        assertEquals("Αύριο · 🎂 Μαρία Γεωργίου (32)", Widgets.line(PersonEvent(p, EventKind.BIRTHDAY, today.plusDays(1), "", 32), today, true))
        assertEquals("Αύριο · 🎂 Μαρία Γεωργίου", Widgets.line(PersonEvent(p, EventKind.BIRTHDAY, today.plusDays(1), "", 32), today, false))
        assertEquals("Κυ 20/12 (5 ημ.) · 🎉 Μαρία Γεωργίου", Widgets.line(PersonEvent(p, EventKind.NAMEDAY, LocalDate.of(2026, 12, 20), ""), LocalDate.of(2026, 12, 15), true))
        assertEquals("Σήμερα · 🎉 Μαρία Γεωργίου", Widgets.line(PersonEvent(p, EventKind.NAMEDAY, today, ""), today, true))
    }

    @Test fun everyWidgetRendersInEveryStyle() {
        SaintImages.enabled = false
        val people = listOf(Person("c:1", "Λευτέρης Π.", "Λευτέρης", birthday = MonthDay.of(12, 20), birthYear = 1980))
        for (k in WKind.entries) for ((_, c) in com.polemarxos.eortologio.widget.widgetColors) for (t in listOf(0.85f, 1.2f))
            for (op in listOf(0, 50, 100)) Widgets.render(app, k, k.defaults.copy(bg = c, opacity = op, text = t), LocalDate.of(2026, 12, 15), people)
    }

    @Test fun pictureCandidates() {
        val cal = CalendarTest.cal
        val eleftherios = cal.saint("1215")!!
        assertEquals("Ελευθέριος", SaintImages.mainName(eleftherios))
        assertTrue("Άγιος Ελευθέριος" in SaintImages.candidates(eleftherios))
        val nicholas = SaintImages.candidates(cal.saint("1206")!!)
        assertEquals("Νικόλαος ο Θαυματουργός", nicholas.first())
        assertTrue("Άγιος Νικόλαος" in nicholas)
        assertTrue("Αγία Παρασκευή" in SaintImages.candidates(cal.saint("0726")!!))
        assertTrue("Αγία Αικατερίνη" in SaintImages.candidates(cal.saint("1125")!!))
        assertTrue("Προφήτης Ηλίας" in SaintImages.candidates(cal.saint("0720")!!))
        assertTrue("Γεώργιος ο Τροπαιοφόρος" in SaintImages.candidates(cal.saint("0423")!!))
        assertEquals("Ευαγγελισμός της Θεοτόκου", SaintImages.candidates(cal.saint("0325")!!).first())
        // every day gives something to look up
        for (s in cal.allFixed()) assertTrue(s.key, SaintImages.candidates(s).isNotEmpty())
    }

    @Test fun picturesOnlyFromSaintArticles() {
        val cal = CalendarTest.cal
        val s = cal.saint("1215")!!
        // the wrong picture the user saw: an article about the city, with a montage
        assertFalse(SaintImages.accepts(s, Article("Θεσσαλονίκη", "Thessalonica_Montage_L.png", "πόλη της Ελλάδας", listOf("Κατηγορία:Θεσσαλονίκη", "Κατηγορία:Μαρτυρικά χωριά και πόλεις της Ελλάδας"), false)))
        assertTrue(SaintImages.accepts(s, Article("Άγιος Ελευθέριος", "Saint_Eleutherius_icon.jpg", "χριστιανός άγιος", listOf("Κατηγορία:Άγιοι"), false)))
        // a saint article whose picture is a church photo
        assertFalse(SaintImages.accepts(s, Article("Άγιος Ελευθέριος", "Church_of_Agios_Eleftherios_Athens.jpg", "χριστιανός άγιος", listOf("Κατηγορία:Άγιοι"), false)))
        // a name article (not a saint) and a disambiguation page
        assertFalse(SaintImages.accepts(s, Article("Ελευθέριος (όνομα)", "x.jpg", "", listOf("Κατηγορία:Ανδρικά ελληνικά ονόματα"), false)))
        assertFalse(SaintImages.accepts(s, Article("Άγιος Ελευθέριος", "x.jpg", "", listOf("Κατηγορία:Άγιοι"), true)))
        // a feast by its own article
        assertTrue(SaintImages.accepts(cal.saint("0325")!!, Article("Ευαγγελισμός της Θεοτόκου", "Annunciation_icon.jpg", "", emptyList(), false)))
        assertFalse(SaintImages.imageLooksRight("Map_of_Greece.svg"))
    }

    @Test fun everyDayHasAnIconInTheApp() {
        for (sn in CalendarTest.cal.allFixed()) {
            assertTrue(sn.key, SaintImages.isBundled(app, sn.key))
            assertTrue(sn.key, SaintImages.cached(app, sn.key) != null)
        }
        for (k in listOf("P0", "P-7", "P-2", "P39", "P49", "P56")) assertTrue(k, SaintImages.cached(app, k) != null)
        assertEquals("Ατζέντα (DMCode9)", SaintImages.info(app, "1215")!!.artist)
        // "Λάθος εικόνα" hides it
        SaintImages.hide(app, "1215")
        assertFalse(SaintImages.isBundled(app, "1215"))
    }

    @Test fun commonsIconNames() {
        assertTrue(SaintImages.iconFile("Saint Eleutherius icon.jpg", "Eleutherius"))
        assertTrue(SaintImages.iconFile("Menologion of Basil II - Eleutherius of Illyricum.jpg", "Eleutherius"))
        assertFalse(SaintImages.iconFile("Church of Saint Eleutherius icon wall.jpg", "Eleutherius"))   // a church
        assertFalse(SaintImages.iconFile("Nicholas icon.jpg", "Eleutherius"))                         // another saint
        assertFalse(SaintImages.iconFile("Eleutherius portrait.jpg", "Eleutherius"))                  // not an icon
    }

    @Test fun articlesFollowRedirectsInOrder() {
        val json = org.json.JSONObject("""{"query":{"redirects":[{"from":"Άγιος Ελευθέριος","to":"Ελευθέριος (άγιος)"}],
            "pages":[{"title":"Αγία Ελευθερία","missing":true},{"title":"Ελευθέριος (άγιος)","pageimage":"Icon.jpg","description":"άγιος","categories":[{"title":"Κατηγορία:Άγιοι"}]}]}}""")
        val list = SaintImages.parseArticles(json, listOf("Άγιος Ελευθέριος", "Όσιος Ελευθέριος"))
        assertEquals(1, list.size)
        assertEquals("Ελευθέριος (άγιος)", list[0].title)
        assertEquals("Icon.jpg", list[0].image)
    }
}

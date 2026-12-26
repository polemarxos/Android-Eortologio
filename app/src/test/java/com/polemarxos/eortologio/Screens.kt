package com.polemarxos.eortologio

import android.app.Application
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Person
import com.polemarxos.eortologio.store.Prefs
import com.polemarxos.eortologio.ui.AppScreen
import com.polemarxos.eortologio.ui.AppTheme
import com.polemarxos.eortologio.ui.AppViewModel
import com.polemarxos.eortologio.ui.Tab
import com.polemarxos.eortologio.ui.WishTarget
import com.polemarxos.eortologio.store.SaintImages
import com.polemarxos.eortologio.widget.WKind
import com.polemarxos.eortologio.widget.WidgetConfigScreen
import com.polemarxos.eortologio.widget.Widgets
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.MonthDay

/**
 * Renders the real screens: store screenshots (store/screenshots/1-3.png) and a layout check at 320 dp with big text,
 * in light and dark, plus every widget (build/layout/). `./gradlew testDebugUnitTest -Pscreenshots --tests '*Screens*'`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class Screens {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val storeDir = System.getProperty("screenshots.dir") ?: "build/screenshots"
    private val layoutDir = "build/layout"
    private val day = LocalDate.of(2026, 12, 15)

    private fun people() = listOf(
        Person("c:1", "Λευτέρης Παπαδάκης", "Λευτέρης", "6971234567", MonthDay.of(3, 2), 1985, true),
        Person("c:2", "Ελευθερία Νικολάου", "Ελευθερία", "6981234567", null, null, true),
        Person("c:3", "Μαρία Γεωργίου", "Μαρία", "6944444444", MonthDay.of(12, 16), 1994, true),
        Person("c:4", "Διονύσης Κ.", "Διονύσης", null, null, null, true),
        Person("c:5", "Αναστασία Ζ.", "Αναστασία", null, MonthDay.of(6, 1), null, true),
        Person("c:6", "Γιώργος Αλεξίου", "Γιώργος", "6900000000", MonthDay.of(12, 20), 1979, true),
        Person("c:7", "Ευγενία Σ.", "Ευγενία", null, null, null, true),
        Person("c:8", "Χρήστος Δημητρίου", "Χρήστος", null, null, null, true),
        Person("c:9", "Στέφανος Ρ.", "Στέφανος", null, null, null, true),
        Person("m:10", "Θεμιστοκλής (παππούς)", "Θεμιστοκλής", null, MonthDay.of(12, 30), 1941),
    )

    private fun vm(): AppViewModel {
        SaintImages.enabled = false
        val app = ApplicationProvider.getApplicationContext<Application>()
        Prefs(app).askedPermissions = true
        return AppViewModel(app).also { it.pinToday(day); it.setPreview(people()) }
    }

    private fun shoot(file: String, dark: Boolean = false, fontScale: Float = 1f, setup: (AppViewModel) -> Unit) {
        val vm = vm()
        setup(vm)
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                AppTheme(dark) { AppScreen(vm) }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(file)
    }

    @Test fun a1_today() = shoot("$storeDir/1.png") { it.tab = Tab.Today }
    @Test fun a2_calendar() = shoot("$storeDir/2.png") { it.tab = Tab.Calendar }
    @Test fun a3_people() = shoot("$storeDir/3.png", dark = true) { it.tab = Tab.People }

    // Layout check: narrow phone with large text, light and dark
    private val screens: List<Pair<String, (AppViewModel) -> Unit>> = listOf(
        "today" to { v -> v.tab = Tab.Today },
        "calendar" to { v -> v.tab = Tab.Calendar },
        "movable" to { v -> v.tab = Tab.Calendar; v.calendarMode = 1 },
        "names" to { v -> v.tab = Tab.Names },
        "name" to { v -> v.tab = Tab.Names; v.openName = "Γεώργιος" },
        "search" to { v -> v.tab = Tab.Names; v.nameQuery = "giorgos" },
        "saints" to { v -> v.tab = Tab.Saints },
        "saint" to { v -> v.openSaint = v.cal.saint("1206") },
        "people" to { v -> v.tab = Tab.People },
        "wish" to { v -> v.tab = Tab.People; v.wish = WishTarget("Λευτέρης", EventKind.NAMEDAY, v.people.first()) },
        "add" to { v -> v.tab = Tab.People; v.addingPerson = true },
        "settings" to { v -> v.showSettings = true },
        "update" to { v -> v.update = com.polemarxos.eortologio.store.Updater.Release("1.10.0", "- Αυτόματη ενημέρωση χωρίς κατάστημα: η εφαρμογή ελέγχει μόνη της για νέα έκδοση.\n- Ρυθμίσεις → Ενημερώσεις.", "", 0, null); v.showUpdate = true },
    )

    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    @Test fun b_layoutLight() {
        for ((name, setup) in screens) shootOnce("$layoutDir/light-$name.png", false, 1.3f, setup)
    }

    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    @Test fun c_layoutDark() {
        for ((name, setup) in screens) shootOnce("$layoutDir/dark-$name.png", true, 1.3f, setup)
    }

    private var current: AppViewModel? = null
    private fun shootOnce(file: String, dark: Boolean, fontScale: Float, setup: (AppViewModel) -> Unit) {
        val vm = current ?: vm().also { current = it }
        // reset
        vm.tab = Tab.Today; vm.openSaint = null; vm.openName = null; vm.showSettings = false; vm.wish = null; vm.showUpdate = false
        vm.addingPerson = false; vm.calendarMode = 0; vm.nameQuery = ""
        setup(vm)
        if (!setOnce) {
            setOnce = true
            compose.setContent {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) { AppTheme(dark) { AppScreen(vm) } }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(file)
    }
    private var setOnce = false

    @Test fun d_widgets() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val dm = ctx.resources.displayMetrics
        val variants = WKind.entries.map { it.name.lowercase() to (it to it.defaults) } + listOf(
            "full-light" to (WKind.FULL to WKind.FULL.defaults.copy(bg = 0xFBF3E2)),
            "full-clear-big" to (WKind.FULL to WKind.FULL.defaults.copy(bg = 0x000000, opacity = 35, frame = false, text = 1.2f)),
            "people-blue-birthdays" to (WKind.PEOPLE to WKind.PEOPLE.defaults.copy(bg = 0x1D3A5C, nameDays = false)),
            "people-date-fast" to (WKind.PEOPLE to WKind.PEOPLE.defaults.copy(date = true, fast = true)),
            "people_square-date-fast" to (WKind.PEOPLE_SQUARE to WKind.PEOPLE_SQUARE.defaults.copy(date = true, fast = true)),
            "full_square-fast" to (WKind.FULL_SQUARE to WKind.FULL_SQUARE.defaults.copy(fast = true)),
            "full_small-nodate-fast" to (WKind.FULL_SMALL to WKind.FULL_SMALL.defaults.copy(date = false, fast = true)),
            "people-white-half" to (WKind.PEOPLE to WKind.PEOPLE.defaults.copy(bg = 0xFFFFFF, opacity = 70, text = 0.85f)),
        )
        for ((name, kv) in variants) {
            val (kind, o) = kv
            val rv = Widgets.render(ctx, kind, o, day, people())
            val parent = FrameLayout(ctx)
            val v: View = rv.apply(ctx, parent)
            val wpx = (kind.previewW * dm.density).toInt(); val hpx = (kind.previewH * dm.density).toInt()
            v.layoutParams = FrameLayout.LayoutParams(wpx, hpx)
            v.measure(View.MeasureSpec.makeMeasureSpec(wpx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hpx, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, wpx, hpx)
            val bmp = android.graphics.Bitmap.createBitmap(wpx, hpx, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            canvas.drawColor(0xFF3A4A5A.toInt())
            v.draw(canvas)
            java.io.File(layoutDir).mkdirs()
            java.io.File("$layoutDir/widget-$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            // The picture the phone's widget list shows: the real widget with its defaults, on a transparent background
            if (name == kind.name.lowercase()) {
                val clear = android.graphics.Bitmap.createBitmap(wpx, hpx, android.graphics.Bitmap.Config.ARGB_8888)
                v.draw(android.graphics.Canvas(clear))
                val small = android.graphics.Bitmap.createScaledBitmap(clear, wpx * 2 / 3, hpx * 2 / 3, true)   // xhdpi is plenty
                val dir = java.io.File("src/main/res/drawable-nodpi").apply { mkdirs() }
                java.io.File(dir, "wpreview_${kind.name.lowercase()}.png").outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    @Test fun e_widgetSettings() {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, 1.3f)) {
                AppTheme(false) { WidgetConfigScreen(WKind.FULL, WKind.FULL.defaults, people(), {}, {}) }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$layoutDir/light-widgetconfig.png")
    }

    @Config(qualifiers = "w320dp-h1600dp-xhdpi")
    @Test fun z_tallSettings() { shootOnce("$layoutDir/tall-settings.png", false, 1.3f) { it.showSettings = true } }
}

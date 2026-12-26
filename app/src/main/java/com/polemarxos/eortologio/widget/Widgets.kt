package com.polemarxos.eortologio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.polemarxos.eortologio.App
import com.polemarxos.eortologio.R
import com.polemarxos.eortologio.data.Astro
import com.polemarxos.eortologio.data.Cities
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Events
import com.polemarxos.eortologio.data.Person
import com.polemarxos.eortologio.data.PersonEvent
import com.polemarxos.eortologio.store.ContactsRepo
import com.polemarxos.eortologio.store.Prefs
import com.polemarxos.eortologio.store.SaintImages
import com.polemarxos.eortologio.ui.Fmt
import com.polemarxos.eortologio.ui.MainActivity
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import kotlin.concurrent.thread

/** Base for all home-screen widgets: each placed widget is drawn with its own options. */
abstract class BaseWidget(val kind: WKind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val today = LocalDate.now()
        for (id in ids) runCatching { manager.updateAppWidget(id, Widgets.render(context, kind, WidgetStore.get(context, id, kind), today, id = id)) }
        Widgets.drawnDay(context, today)
        @Suppress("DEPRECATION") runCatching { manager.notifyAppWidgetViewDataChanged(ids, R.id.w_list) }
        // Download the saint's picture once, then draw again
        if (Opt.ICON !in kind.options || ids.none { WidgetStore.get(context, it, kind).icon }) return
        val saint = App.calendar(context).day(today).saints.firstOrNull() ?: return
        if (!SaintImages.enabled || SaintImages.cached(context, saint.key) != null) return
        val done = goAsync()
        thread {
            try {
                if (runBlocking { SaintImages.load(context, saint) } != null) for (id in ids)
                    runCatching { manager.updateAppWidget(id, Widgets.render(context, kind, WidgetStore.get(context, id, kind), today, id = id)) }
            } finally { done.finish() }
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) { for (id in ids) WidgetStore.remove(context, id) }
}

class FullWidget : BaseWidget(WKind.FULL)
class PeopleWidget : BaseWidget(WKind.PEOPLE)
class FullSmallWidget : BaseWidget(WKind.FULL_SMALL)
class PeopleSmallWidget : BaseWidget(WKind.PEOPLE_SMALL)
class FullSquareWidget : BaseWidget(WKind.FULL_SQUARE)
class FullLargeWidget : BaseWidget(WKind.FULL_LARGE)
class PeopleSquareWidget : BaseWidget(WKind.PEOPLE_SQUARE)

object Widgets {
    val providers: Map<WKind, Class<out BaseWidget>> = mapOf(
        WKind.FULL to FullWidget::class.java, WKind.PEOPLE to PeopleWidget::class.java,
        WKind.FULL_SMALL to FullSmallWidget::class.java, WKind.PEOPLE_SMALL to PeopleSmallWidget::class.java,
        WKind.FULL_SQUARE to FullSquareWidget::class.java, WKind.FULL_LARGE to FullLargeWidget::class.java,
        WKind.PEOPLE_SQUARE to PeopleSquareWidget::class.java,
    )

    fun kindOf(context: Context, id: Int): WKind? {
        val cls = AppWidgetManager.getInstance(context)?.getAppWidgetInfo(id)?.provider?.className ?: return null
        return providers.entries.firstOrNull { it.value.name == cls }?.key
    }

    /** All placed widgets of this app: (id, kind). */
    fun placed(context: Context): List<Pair<Int, WKind>> {
        val m = AppWidgetManager.getInstance(context) ?: return emptyList()
        return providers.flatMap { (k, c) -> m.getAppWidgetIds(ComponentName(context, c)).map { it to k } }
    }

    fun updateAll(context: Context) {
        val m = AppWidgetManager.getInstance(context) ?: return
        for (c in providers.values) {
            val ids = m.getAppWidgetIds(ComponentName(context, c))
            if (ids.isNotEmpty()) context.sendBroadcast(Intent(context, c).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }

    /**
     * Some phones (Xiaomi/HyperOS) don't deliver the midnight alarm or the periodic widget update to an app that is
     * not running, so the top of the widgets could keep an old date while the list (asked for by the launcher) was new.
     * The day the widgets were last drawn for is kept; whenever the launcher asks for the list or the app opens on
     * another day, every widget is drawn again right away (directly, without a broadcast).
     */
    fun drawnDay(context: Context, day: LocalDate) =
        context.getSharedPreferences("widgets", Context.MODE_PRIVATE).edit().putLong("drawnDay", day.toEpochDay()).apply()

    fun refreshIfNewDay(context: Context): Boolean {
        val today = LocalDate.now()
        val last = context.getSharedPreferences("widgets", Context.MODE_PRIVATE).getLong("drawnDay", -1)
        if (last == today.toEpochDay()) return false
        drawnDay(context, today)
        redrawAll(context, today)
        return true
    }

    fun redrawAll(context: Context, today: LocalDate = LocalDate.now()) {
        val m = AppWidgetManager.getInstance(context) ?: return
        for ((kind, c) in providers) {
            val ids = m.getAppWidgetIds(ComponentName(context, c))
            for (id in ids) runCatching { m.updateAppWidget(id, render(context, kind, WidgetStore.get(context, id, kind), today, id = id)) }
            @Suppress("DEPRECATION") if (ids.isNotEmpty()) runCatching { m.notifyAppWidgetViewDataChanged(ids, R.id.w_list) }
        }
        drawnDay(context, today)
    }

    /** Redraw one widget after its options changed. */
    fun update(context: Context, id: Int) {
        val kind = kindOf(context, id) ?: return
        context.sendBroadcast(Intent(context, providers.getValue(kind)).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id)))
    }

    class Colors(val accent: Int, val text: Int, val sub: Int)

    fun colorsOf(o: WOptions) = if (o.lightText) Colors(0xFFE8C878.toInt(), 0xFFFFF8EC.toInt(), 0xFFE0CFB0.toInt())
        else Colors(0xFF8E1B2C.toInt(), 0xFF2A1A12.toInt(), 0xFF5B4A3B.toInt())

    private fun settingsIntent(context: Context, id: Int) = PendingIntent.getActivity(context, 1000 + id,
        Intent(context, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .setData(android.net.Uri.parse("eortologio://settings/$id"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Builds one widget with its options. [people] can be given (previews, tests); else read from contacts. */
    fun render(context: Context, kind: WKind, o: WOptions, today: LocalDate, people: List<Person>? = null, id: Int = 0): RemoteViews {
        val preview = people != null || id == 0
        val layout = when (kind) {
            WKind.FULL -> R.layout.widget_full
            WKind.FULL_SMALL -> R.layout.widget_full_small
            WKind.PEOPLE -> R.layout.widget_list
            WKind.PEOPLE_SMALL -> R.layout.widget_list_small
            WKind.FULL_SQUARE -> R.layout.widget_full_square
            WKind.FULL_LARGE -> R.layout.widget_full_large
            WKind.PEOPLE_SQUARE -> R.layout.widget_list_square
        }
        val v = RemoteViews(context.packageName, layout)
        val c = colorsOf(o)
        v.setInt(R.id.w_bg, "setColorFilter", 0xFF000000.toInt() or o.bg)
        v.setInt(R.id.w_bg, "setImageAlpha", (o.opacity.coerceIn(0, 100) * 255 / 100))
        v.setViewVisibility(R.id.w_frame, if (o.frame) View.VISIBLE else View.GONE)
        v.setInt(R.id.w_settings, "setColorFilter", c.text)
        if (id != 0) v.setOnClickPendingIntent(R.id.w_settings, settingsIntent(context, id))
        // The real widget's rows end where the widget does; the picture in the widget list must look the same,
        // so each preview line is cut to the list's width instead of wrapping.
        fun rows(s: String, size: Float): String {
            val side = when (kind) { WKind.FULL_SMALL -> 90; WKind.PEOPLE_SQUARE -> 16; else -> 22 }
            return fitLines(context, s, size * o.text, kind.previewW - side)
        }
        fun text(vid: Int, s: CharSequence?, size: Float, color: Int) {
            if (s.isNullOrBlank()) { v.setViewVisibility(vid, View.GONE); return }
            v.setViewVisibility(vid, View.VISIBLE)
            v.setTextViewText(vid, s)
            v.setTextViewTextSize(vid, TypedValue.COMPLEX_UNIT_SP, size * o.text)
            v.setTextColor(vid, color)
        }
        val cal = App.calendar(context)
        val day = cal.day(today)
        val all by lazy { people ?: ContactsRepo.people(context) }
        fun events(days: Int, nameDays: Boolean, birthdays: Boolean) = Events.upcoming(cal, all, today, days)
            .filter { (nameDays && it.kind == EventKind.NAMEDAY) || (birthdays && it.kind == EventKind.BIRTHDAY) }
        val fastText = "Νηστεία: " + day.fast.label
        // The date row also holds the ⚙, so with no date it stays as an empty row (except over a picture)
        fun date(s: String, size: Float, color: Int, keepRow: Boolean) {
            if (o.date) text(R.id.w_date, s, size, color)
            else if (keepRow) { v.setViewVisibility(R.id.w_date, View.VISIBLE); v.setTextViewText(R.id.w_date, "") }
            else v.setViewVisibility(R.id.w_date, View.GONE)
        }
        val namesText = if (day.names.isEmpty()) "Δεν γιορτάζει κάποιο όνομα" else day.names.joinToString(", ")

        when (kind) {
            WKind.FULL_SQUARE -> {
                val pic = if (o.icon) day.saints.firstOrNull()?.let { SaintImages.cached(context, it.key, 520) }?.let { round(cropTop(it, 1f, 420), 50f, true) } else null
                if (pic != null) {
                    v.setImageViewBitmap(R.id.w_icon, pic); v.setViewVisibility(R.id.w_icon, View.VISIBLE); v.setViewVisibility(R.id.w_shade, View.VISIBLE)
                } else { v.setViewVisibility(R.id.w_icon, View.GONE); v.setViewVisibility(R.id.w_shade, View.GONE) }
                // letters over a picture are always light
                val (acc, txt) = if (pic != null) 0xFFF5D78A.toInt() to 0xFFFFFFFF.toInt() else c.accent to c.text
                v.setInt(R.id.w_settings, "setColorFilter", txt)
                date(Fmt.dayName(today.dayOfWeek) + " " + Fmt.short(today) + (day.holiday?.let { " · $it" } ?: ""), 11f, acc, false)
                text(R.id.w_names, if (o.names && day.names.isNotEmpty()) day.names.joinToString(", ") else day.title, 14f, txt)
                text(R.id.w_fast, if (o.fast) fastText else null, 11f, if (pic != null) 0xFFF0E6D0.toInt() else c.sub)
            }
            WKind.FULL, WKind.FULL_LARGE -> {
                val large = kind == WKind.FULL_LARGE
                date(Fmt.long(today) + (day.holiday?.let { " · $it" } ?: ""), 13f, c.accent, !large)
                text(R.id.w_title, if (o.saint) day.saints.joinToString(" · ") { it.title } else null, 14f, c.text)
                text(R.id.w_names, if (o.names) "Γιορτάζουν: $namesText" else null, 13f, c.text)
                text(R.id.w_fast, if (o.fast) fastText else null, 12f, c.sub)
                val sky = if (o.sky) {
                    val sun = Astro.sun(today, Cities.byName(Prefs(context).city))
                    val moon = Astro.moonPhase(today)
                    "☀ ${Fmt.time(sun.rise)} – ${Fmt.time(sun.set)}   ${moon.symbol} ${moon.label}"
                } else null
                text(R.id.w_sky, sky, 12f, c.sub)
                val icon = if (!o.icon) null else day.saints.firstOrNull()?.let { SaintImages.cached(context, it.key, if (large) 720 else 240) }
                    ?.let { if (large) round(cropTop(it, 330f / 175f, 640), 39f, false) else small(it) }
                if (icon != null) { v.setImageViewBitmap(R.id.w_icon, icon); v.setViewVisibility(R.id.w_icon, View.VISIBLE) }
                else v.setViewVisibility(R.id.w_icon, View.GONE)
                if (large) {
                    // date and saint sit on the picture: light letters and a shade, or plain text without a picture
                    v.setViewVisibility(R.id.w_shade, if (icon != null) View.VISIBLE else View.GONE)
                    if (icon != null) {
                        if (o.date) v.setTextColor(R.id.w_date, 0xFFF5D78A.toInt())
                        v.setTextColor(R.id.w_title, 0xFFFFFFFF.toInt())
                        v.setInt(R.id.w_settings, "setColorFilter", 0xFFFFFFFF.toInt())
                    }
                    if (!o.saint) text(R.id.w_title, day.title, 15f, if (icon != null) 0xFFFFFFFF.toInt() else c.text)
                }
                run {
                    val showPeople = o.nameDays || o.birthdays
                    v.setViewVisibility(R.id.w_div, if (showPeople) View.VISIBLE else View.GONE)
                    v.setInt(R.id.w_div, "setBackgroundColor", (c.accent and 0x00FFFFFF) or 0x80000000.toInt())
                    if (showPeople && !preview) list(context, v, id, empty(o.nameDays, o.birthdays, o.days), c, o)
                    else if (showPeople) {
                        val list = events(o.days, o.nameDays, o.birthdays)
                        text(R.id.w_people, if (list.isEmpty()) empty(o.nameDays, o.birthdays, o.days) else rows(lines(list, today, o.age, 6), 12f), 12f, c.text)
                    } else text(R.id.w_people, null, 12f, c.text)
                    val next = if (o.next) (cal.movableFeasts(today.year) + cal.movableFeasts(today.year + 1))
                        .firstOrNull { it.date.isAfter(today) && (it.title.contains("ΠΑΣΧΑ") || it.title.contains("Πεντηκοστή") || it.title.contains("Καθαρά")) }
                        ?.let { "Επόμενη: ${if (it.title.contains("ΠΑΣΧΑ")) "Πάσχα" else it.title} · ${Fmt.short(it.date)}" } else null
                    text(R.id.w_next, next, 11f, c.accent)
                }
            }
            WKind.FULL_SMALL -> {
                date(Fmt.long(today) + (day.holiday?.let { " · $it" } ?: ""), 12f, c.accent, true)
                text(R.id.w_title, if (o.saint) day.title else null, 13f, c.text)
                text(R.id.w_names, if (o.names) "Γιορτάζουν: $namesText" else null, 12f, c.text)
                text(R.id.w_fast, if (o.fast) fastText else null, 11f, c.sub)
                val icon = if (o.icon) day.saints.firstOrNull()?.let { SaintImages.cached(context, it.key, 240) }?.let { small(it) } else null
                if (icon != null) { v.setImageViewBitmap(R.id.w_icon, icon); v.setViewVisibility(R.id.w_icon, View.VISIBLE) }
                else v.setViewVisibility(R.id.w_icon, View.GONE)
                val showPeople = o.nameDays || o.birthdays
                v.setViewVisibility(R.id.w_div, if (showPeople) View.VISIBLE else View.GONE)
                v.setInt(R.id.w_div, "setBackgroundColor", (c.accent and 0x00FFFFFF) or 0x80000000.toInt())
                if (showPeople && !preview) list(context, v, id, empty(o.nameDays, o.birthdays, o.days), c, o)
                else if (showPeople) {
                    val list = events(o.days, o.nameDays, o.birthdays)
                    text(R.id.w_people, if (list.isEmpty()) empty(o.nameDays, o.birthdays, o.days) else rows(lines(list, today, o.age, 3), 12f), 12f, c.text)
                } else text(R.id.w_people, null, 12f, c.text)
            }
            WKind.PEOPLE, WKind.PEOPLE_SMALL, WKind.PEOPLE_SQUARE -> {
                val (nd, bd) = listKinds(kind, o)
                val title = if (kind == WKind.PEOPLE_SQUARE) (if (nd && bd) "Επαφές" else if (bd) "Γενέθλια" else "Γιορτές")
                    else (if (nd && bd) "Γιορτές και γενέθλια" else if (bd) "Γενέθλια" else "Γιορτές επαφών") + if (o.days >= 365 && !o.date) " · όλο το έτος" else ""
                val head = if (!o.date) title else (if (kind == WKind.PEOPLE) Fmt.dayName(today.dayOfWeek) + " " + Fmt.short(today) else Fmt.dayShort(today)) + " · " + title
                text(R.id.w_date, head, if (kind == WKind.PEOPLE_SMALL) 11f else if (kind == WKind.PEOPLE_SQUARE) 12f else 13f, c.accent)
                text(R.id.w_fast, if (o.fast) fastText else null, if (kind == WKind.PEOPLE) 12f else 11f, c.sub)
                if (!preview) list(context, v, id, if (ContactsRepo.allowed(context) || Prefs(context).manual.isNotEmpty())
                    empty(nd, bd, o.days) else "Άνοιξε την εφαρμογή για να επιτρέψεις την πρόσβαση στις επαφές", c, o)
                else {
                    val list = events(o.days, nd, bd)
                    text(R.id.w_people, when {
                        all.isEmpty() -> "Άνοιξε την εφαρμογή για να επιτρέψεις την πρόσβαση στις επαφές"
                        list.isEmpty() -> empty(nd, bd, o.days)
                        kind == WKind.PEOPLE_SQUARE -> rows(list.take(6).joinToString("\n") { shortLine(it, today, o.age) } +
                            if (list.size > 6) "\n+${list.size - 6}" else "", 13f)
                        else -> rows(lines(list, today, o.age, if (kind == WKind.PEOPLE_SMALL) 2 else 8), 13f)
                    }, 13f, c.text)
                }
            }
        }
        v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        return v
    }

    /** Which events a widget lists: (name days, birthdays). */
    @Suppress("UNUSED_PARAMETER")
    fun listKinds(kind: WKind, o: WOptions): Pair<Boolean, Boolean> = o.nameDays to o.birthdays

    private fun daysText(days: Int) = if (days >= 365) "τον επόμενο χρόνο" else "τις επόμενες $days ημέρες"

    /** The scrolling list on the home screen; [preview] draws plain text instead (app previews, tests). */
    private fun list(context: Context, v: RemoteViews, id: Int, empty: String, c: Colors, o: WOptions) {
        v.setViewVisibility(R.id.w_people, View.GONE)
        v.setViewVisibility(R.id.w_list, View.VISIBLE)
        val intent = Intent(context, EventsService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        intent.data = android.net.Uri.parse("eortologio://widget/$id/${o.json().hashCode()}")   // a new list when options change
        @Suppress("DEPRECATION") v.setRemoteAdapter(R.id.w_list, intent)
        v.setTextViewText(R.id.w_empty, empty)
        v.setTextColor(R.id.w_empty, c.sub)
        v.setEmptyView(R.id.w_list, R.id.w_empty)
        v.setPendingIntentTemplate(R.id.w_list, PendingIntent.getActivity(context, 1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))
    }

    private fun empty(nd: Boolean, bd: Boolean, days: Int): String {
        val what = if (nd && bd) "γιορτές ή γενέθλια" else if (bd) "γενέθλια" else "γιορτές"
        return "Δεν υπάρχουν $what επαφών ${daysText(days)}"
    }

    /** Each line cut with "…" to [widthDp] at [sp] in the widgets' serif letters. */
    fun fitLines(context: Context, s: String, sp: Float, widthDp: Int): String {
        val dm = context.resources.displayMetrics
        val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.SERIF
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, dm)
        }
        val w = widthDp * dm.density
        return s.lines().joinToString("\n") { android.text.TextUtils.ellipsize(it, paint, w, android.text.TextUtils.TruncateAt.END).toString() }
    }

    /** Preview text: the first [max] lines and how many more follow (the real widget scrolls). */
    private fun lines(list: List<PersonEvent>, today: LocalDate, age: Boolean, max: Int): String =
        list.take(max).joinToString("\n") { line(it, today, age) } + if (list.size > max) "\n… και άλλες ${list.size - max}" else ""

    fun line(e: PersonEvent, today: LocalDate, showAge: Boolean): String {
        val whenText = when (e.date) {
            today -> "Σήμερα"
            today.plusDays(1) -> "Αύριο"
            else -> Fmt.dayShort(e.date) + left(e.date, today)
        }
        return "$whenText · ${who(e, showAge)}"
    }

    /** " (5 ημ.)": days until the date (today and tomorrow already say so in words). */
    fun left(date: LocalDate, today: LocalDate): String = " (${java.time.temporal.ChronoUnit.DAYS.between(today, date)} ημ.)"

    /** "🎂 Μαρία Γεωργίου (32)": the icon says what it is, the whole name follows and the line ends where the widget does. */
    fun who(e: PersonEvent, showAge: Boolean): String {
        val icon = if (e.kind == EventKind.NAMEDAY) "🎉" else "🎂"
        val age = if (e.kind == EventKind.BIRTHDAY && showAge && e.age != null && e.age > 0) " (${e.age})" else ""
        return "$icon ${e.person.name.trim()}$age"
    }

    /** "Αύρ. 🎂 Μαρία Γεωργίου (32)" — for the square widget. */
    fun shortLine(e: PersonEvent, today: LocalDate, showAge: Boolean): String {
        val whenText = when (e.date) {
            today -> "Σήμ."
            today.plusDays(1) -> "Αύρ."
            else -> "${e.date.dayOfMonth}/${e.date.monthValue}" + left(e.date, today)
        }
        return "$whenText ${who(e, showAge)}"
    }

    /** The top part of an icon (the face) with the widget's shape [ratio] = width / height, at most [maxW] wide. */
    fun cropTop(b: Bitmap, ratio: Float, maxW: Int): Bitmap {
        var w = b.width; var h = (w / ratio).toInt()
        if (h > b.height) { h = b.height; w = (h * ratio).toInt() }
        val x = (b.width - w) / 2
        val y = ((b.height - h) * 0.12f).toInt()   // a little below the top: the halo and the face
        val c = Bitmap.createBitmap(b, x, y.coerceIn(0, b.height - h), w, h)
        if (w <= maxW) return c
        return Bitmap.createScaledBitmap(c, maxW, (maxW / ratio).toInt(), true)
    }

    /** Rounded corners like the widget's own (all four, or only the top two). */
    fun round(b: Bitmap, r: Float, all: Boolean): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val path = android.graphics.Path()
        val radii = if (all) FloatArray(8) { r } else floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        path.addRoundRect(android.graphics.RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), radii, android.graphics.Path.Direction.CW)
        c.clipPath(path)
        c.drawBitmap(b, 0f, 0f, p)
        return out
    }

    /** Pictures in widgets must stay small (they travel between apps). */
    private fun small(b: Bitmap): Bitmap {
        val max = 220
        if (b.width <= max && b.height <= max) return b
        val s = max.toFloat() / maxOf(b.width, b.height)
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }
}

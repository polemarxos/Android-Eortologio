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
        for (id in ids) runCatching { manager.updateAppWidget(id, Widgets.render(context, kind, WidgetStore.get(context, id, kind), today)) }
        // Download the saint's picture once, then draw again
        if (Opt.ICON !in kind.options || ids.none { WidgetStore.get(context, it, kind).icon }) return
        val saint = App.calendar(context).day(today).saints.firstOrNull() ?: return
        if (!SaintImages.enabled || SaintImages.cached(context, saint.key) != null) return
        val done = goAsync()
        thread {
            try {
                if (runBlocking { SaintImages.load(context, saint) } != null) for (id in ids)
                    runCatching { manager.updateAppWidget(id, Widgets.render(context, kind, WidgetStore.get(context, id, kind), today)) }
            } finally { done.finish() }
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) { for (id in ids) WidgetStore.remove(context, id) }
}

class NamesWidget : BaseWidget(WKind.NAMES)
class DayWidget : BaseWidget(WKind.DAY)
class FullWidget : BaseWidget(WKind.FULL)
class PeopleWidget : BaseWidget(WKind.PEOPLE)
class NameDaysWidget : BaseWidget(WKind.NAMEDAYS)
class BirthdaysWidget : BaseWidget(WKind.BIRTHDAYS)
class WeekWidget : BaseWidget(WKind.WEEK)

object Widgets {
    val providers: Map<WKind, Class<out BaseWidget>> = mapOf(
        WKind.NAMES to NamesWidget::class.java, WKind.DAY to DayWidget::class.java, WKind.FULL to FullWidget::class.java,
        WKind.PEOPLE to PeopleWidget::class.java, WKind.NAMEDAYS to NameDaysWidget::class.java,
        WKind.BIRTHDAYS to BirthdaysWidget::class.java, WKind.WEEK to WeekWidget::class.java,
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

    /** Redraw one widget after its options changed. */
    fun update(context: Context, id: Int) {
        val kind = kindOf(context, id) ?: return
        context.sendBroadcast(Intent(context, providers.getValue(kind)).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id)))
    }

    private class Colors(val bg: Int, val accent: Int, val text: Int, val sub: Int)

    private fun colors(s: WStyle) = when (s) {
        WStyle.BYZANTINE -> Colors(R.drawable.widget_bg, 0xFFE8C878.toInt(), 0xFFFFF8EC.toInt(), 0xFFE0CFB0.toInt())
        WStyle.BLUE -> Colors(R.drawable.widget_bg_blue, 0xFFE8C878.toInt(), 0xFFF4F8FC.toInt(), 0xFFC9D6E3.toInt())
        WStyle.DARK -> Colors(R.drawable.widget_bg_dark, 0xFFE8C878.toInt(), 0xFFF1E6D8.toInt(), 0xFFBFB2A3.toInt())
        WStyle.LIGHT -> Colors(R.drawable.widget_bg_light, 0xFF8E1B2C.toInt(), 0xFF2A1A12.toInt(), 0xFF5B4A3B.toInt())
        WStyle.CLEAR -> Colors(R.drawable.widget_bg_clear, 0xFFF5D78A.toInt(), 0xFFFFFFFF.toInt(), 0xFFEEEEEE.toInt())
    }

    /** Builds one widget with its options. [people] can be given (previews, tests); else read from contacts. */
    fun render(context: Context, kind: WKind, o: WOptions, today: LocalDate, people: List<Person>? = null): RemoteViews {
        val layout = when (kind) {
            WKind.NAMES -> R.layout.widget_names
            WKind.DAY -> R.layout.widget_day
            WKind.FULL -> R.layout.widget_full
            WKind.WEEK -> R.layout.widget_week
            else -> R.layout.widget_list
        }
        val v = RemoteViews(context.packageName, layout)
        val c = colors(o.style)
        v.setInt(R.id.w_root, "setBackgroundResource", c.bg)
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
        val namesText = if (day.names.isEmpty()) "Δεν γιορτάζει κάποιο όνομα" else day.names.joinToString(", ")

        when (kind) {
            WKind.NAMES -> {
                text(R.id.w_date, Fmt.long(today), 11f, c.accent)
                text(R.id.w_names, day.names.joinToString(", ").ifEmpty { day.title }, 15f, c.text)
                text(R.id.w_title, if (o.saint) day.title else null, 11f, c.sub)
            }
            WKind.DAY, WKind.FULL -> {
                val full = kind == WKind.FULL
                text(R.id.w_date, Fmt.long(today) + (day.holiday?.let { " · $it" } ?: ""), if (full) 13f else 12f, c.accent)
                text(R.id.w_title, if (o.saint) (if (full) day.saints.joinToString(" · ") { it.title } else day.title) else null, 14f, c.text)
                text(R.id.w_names, if (o.names) "Γιορτάζουν: $namesText" else null, 13f, c.text)
                text(R.id.w_fast, if (o.fast) "Νηστεία: " + day.fast.label else null, 12f, c.sub)
                val sky = if (o.sky) {
                    val sun = Astro.sun(today, Cities.byName(Prefs(context).city))
                    val moon = Astro.moonPhase(today)
                    "☀ ${Fmt.time(sun.rise)} – ${Fmt.time(sun.set)}   ${moon.symbol} ${moon.label}"
                } else null
                text(R.id.w_sky, sky, 12f, c.sub)
                val icon = if (o.icon) day.saints.firstOrNull()?.let { SaintImages.cached(context, it.key) }?.let { small(it) } else null
                if (icon != null) { v.setImageViewBitmap(R.id.w_icon, icon); v.setViewVisibility(R.id.w_icon, View.VISIBLE) }
                else v.setViewVisibility(R.id.w_icon, View.GONE)
                if (full) {
                    val showPeople = o.nameDays || o.birthdays
                    v.setViewVisibility(R.id.w_div, if (showPeople) View.VISIBLE else View.GONE)
                    v.setInt(R.id.w_div, "setBackgroundColor", (c.accent and 0x00FFFFFF) or 0x80000000.toInt())
                    if (showPeople) {
                        val list = events(o.days, o.nameDays, o.birthdays).take(6)
                        text(R.id.w_people, if (list.isEmpty()) empty(o.nameDays, o.birthdays, o.days) else list.joinToString("\n") { line(it, today, o.age) }, 12f, c.text)
                    } else text(R.id.w_people, null, 12f, c.text)
                    val next = if (o.next) (cal.movableFeasts(today.year) + cal.movableFeasts(today.year + 1))
                        .firstOrNull { it.date.isAfter(today) && (it.title.contains("ΠΑΣΧΑ") || it.title.contains("Πεντηκοστή") || it.title.contains("Καθαρά")) }
                        ?.let { "Επόμενη: ${if (it.title.contains("ΠΑΣΧΑ")) "Πάσχα" else it.title} · ${Fmt.short(it.date)}" } else null
                    text(R.id.w_next, next, 11f, c.accent)
                }
            }
            WKind.PEOPLE, WKind.NAMEDAYS, WKind.BIRTHDAYS -> {
                val nd = kind == WKind.NAMEDAYS || (kind == WKind.PEOPLE && o.nameDays)
                val bd = kind == WKind.BIRTHDAYS || (kind == WKind.PEOPLE && o.birthdays)
                val title = if (nd && bd) "Γιορτές και γενέθλια" else if (bd) "Γενέθλια" else "Γιορτές επαφών"
                text(R.id.w_date, title, 13f, c.accent)
                val list = events(o.days, nd, bd).take(8)
                text(R.id.w_people, when {
                    all.isEmpty() -> "Άνοιξε την εφαρμογή για να επιτρέψεις την πρόσβαση στις επαφές"
                    list.isEmpty() -> empty(nd, bd, o.days)
                    else -> list.joinToString("\n") { line(it, today, o.age) }
                }, 13f, c.text)
            }
            WKind.WEEK -> {
                text(R.id.w_title, "Οι επόμενες ημέρες", 13f, c.accent)
                val rows = intArrayOf(R.id.w_d0, R.id.w_d1, R.id.w_d2, R.id.w_d3, R.id.w_d4, R.id.w_d5, R.id.w_d6)
                val count = o.days.coerceIn(3, 7)
                val evs = if (o.nameDays || o.birthdays) events(count, o.nameDays, o.birthdays).groupBy { it.date } else emptyMap()
                for ((i, rid) in rows.withIndex()) {
                    if (i >= count) { v.setViewVisibility(rid, View.GONE); continue }
                    val d = today.plusDays(i.toLong())
                    val info = cal.day(d)
                    val mine = evs[d].orEmpty().joinToString("  ") { (if (it.kind == EventKind.NAMEDAY) "🎉 " else "🎂 ") + short(it.person) }
                    val names = info.names.take(4).joinToString(", ").ifEmpty { info.title }
                    text(rid, "${Fmt.dayShort(d)}  $names" + if (mine.isNotEmpty()) "  ·  $mine" else "", 12f, if (i == 0) c.accent else c.text)
                }
            }
        }
        v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        return v
    }

    private fun empty(nd: Boolean, bd: Boolean, days: Int): String {
        val what = if (nd && bd) "γιορτές ή γενέθλια" else if (bd) "γενέθλια" else "γιορτές"
        return "Δεν υπάρχουν $what επαφών τις επόμενες $days ημέρες"
    }

    /** "Γιώργος Α." instead of the full name, to fit a widget line. */
    fun short(p: Person): String {
        val parts = p.name.trim().split(Regex("\\s+"))
        return if (parts.size >= 2 && parts[1].firstOrNull()?.isLetter() == true) "${parts[0]} ${parts[1].first()}." else parts[0]
    }

    fun line(e: PersonEvent, today: LocalDate, showAge: Boolean): String {
        val whenText = when (e.date) {
            today -> "Σήμερα"
            today.plusDays(1) -> "Αύριο"
            else -> Fmt.dayShort(e.date)
        }
        val what = if (e.kind == EventKind.NAMEDAY) "🎉 γιορτή"
        else "🎂 " + (if (showAge && e.age != null && e.age > 0) "κλείνει τα ${e.age}" else "γενέθλια")
        return "$whenText · ${short(e.person)} · $what"
    }

    /** Pictures in widgets must stay small (they travel between apps). */
    private fun small(b: Bitmap): Bitmap {
        val max = 220
        if (b.width <= max && b.height <= max) return b
        val s = max.toFloat() / maxOf(b.width, b.height)
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }
}

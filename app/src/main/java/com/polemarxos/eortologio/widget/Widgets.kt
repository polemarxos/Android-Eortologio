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

object Widgets {
    val providers: Map<WKind, Class<out BaseWidget>> = mapOf(
        WKind.FULL to FullWidget::class.java, WKind.PEOPLE to PeopleWidget::class.java,
        WKind.FULL_SMALL to FullSmallWidget::class.java, WKind.PEOPLE_SMALL to PeopleSmallWidget::class.java,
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
        }
        val v = RemoteViews(context.packageName, layout)
        val c = colorsOf(o)
        v.setInt(R.id.w_bg, "setColorFilter", 0xFF000000.toInt() or o.bg)
        v.setInt(R.id.w_bg, "setImageAlpha", (o.opacity.coerceIn(0, 100) * 255 / 100))
        v.setViewVisibility(R.id.w_frame, if (o.frame) View.VISIBLE else View.GONE)
        v.setInt(R.id.w_settings, "setColorFilter", c.text)
        if (id != 0) v.setOnClickPendingIntent(R.id.w_settings, settingsIntent(context, id))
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
            WKind.FULL -> {
                text(R.id.w_date, Fmt.long(today) + (day.holiday?.let { " · $it" } ?: ""), 13f, c.accent)
                text(R.id.w_title, if (o.saint) day.saints.joinToString(" · ") { it.title } else null, 14f, c.text)
                text(R.id.w_names, if (o.names) "Γιορτάζουν: $namesText" else null, 13f, c.text)
                text(R.id.w_fast, if (o.fast) "Νηστεία: " + day.fast.label else null, 12f, c.sub)
                val sky = if (o.sky) {
                    val sun = Astro.sun(today, Cities.byName(Prefs(context).city))
                    val moon = Astro.moonPhase(today)
                    "☀ ${Fmt.time(sun.rise)} – ${Fmt.time(sun.set)}   ${moon.symbol} ${moon.label}"
                } else null
                text(R.id.w_sky, sky, 12f, c.sub)
                val icon = if (o.icon) day.saints.firstOrNull()?.let { SaintImages.cached(context, it.key, 240) }?.let { small(it) } else null
                if (icon != null) { v.setImageViewBitmap(R.id.w_icon, icon); v.setViewVisibility(R.id.w_icon, View.VISIBLE) }
                else v.setViewVisibility(R.id.w_icon, View.GONE)
                run {
                    val showPeople = o.nameDays || o.birthdays
                    v.setViewVisibility(R.id.w_div, if (showPeople) View.VISIBLE else View.GONE)
                    v.setInt(R.id.w_div, "setBackgroundColor", (c.accent and 0x00FFFFFF) or 0x80000000.toInt())
                    if (showPeople && !preview) list(context, v, id, empty(o.nameDays, o.birthdays, o.days), c, o)
                    else if (showPeople) {
                        val list = events(o.days, o.nameDays, o.birthdays)
                        text(R.id.w_people, if (list.isEmpty()) empty(o.nameDays, o.birthdays, o.days) else lines(list, today, o.age, 6), 12f, c.text)
                    } else text(R.id.w_people, null, 12f, c.text)
                    val next = if (o.next) (cal.movableFeasts(today.year) + cal.movableFeasts(today.year + 1))
                        .firstOrNull { it.date.isAfter(today) && (it.title.contains("ΠΑΣΧΑ") || it.title.contains("Πεντηκοστή") || it.title.contains("Καθαρά")) }
                        ?.let { "Επόμενη: ${if (it.title.contains("ΠΑΣΧΑ")) "Πάσχα" else it.title} · ${Fmt.short(it.date)}" } else null
                    text(R.id.w_next, next, 11f, c.accent)
                }
            }
            WKind.FULL_SMALL -> {
                text(R.id.w_date, Fmt.long(today) + (day.holiday?.let { " · $it" } ?: ""), 12f, c.accent)
                text(R.id.w_title, if (o.saint) day.title else null, 13f, c.text)
                text(R.id.w_names, if (o.names) "Γιορτάζουν: $namesText" else null, 12f, c.text)
                val icon = if (o.icon) day.saints.firstOrNull()?.let { SaintImages.cached(context, it.key, 240) }?.let { small(it) } else null
                if (icon != null) { v.setImageViewBitmap(R.id.w_icon, icon); v.setViewVisibility(R.id.w_icon, View.VISIBLE) }
                else v.setViewVisibility(R.id.w_icon, View.GONE)
                val showPeople = o.nameDays || o.birthdays
                v.setViewVisibility(R.id.w_div, if (showPeople) View.VISIBLE else View.GONE)
                v.setInt(R.id.w_div, "setBackgroundColor", (c.accent and 0x00FFFFFF) or 0x80000000.toInt())
                if (showPeople && !preview) list(context, v, id, empty(o.nameDays, o.birthdays, o.days), c, o)
                else if (showPeople) {
                    val list = events(o.days, o.nameDays, o.birthdays)
                    text(R.id.w_people, if (list.isEmpty()) empty(o.nameDays, o.birthdays, o.days) else lines(list, today, o.age, 3), 12f, c.text)
                } else text(R.id.w_people, null, 12f, c.text)
            }
            WKind.PEOPLE, WKind.PEOPLE_SMALL -> {
                val (nd, bd) = listKinds(kind, o)
                val title = (if (nd && bd) "Γιορτές και γενέθλια" else if (bd) "Γενέθλια" else "Γιορτές επαφών") +
                    if (o.days >= 365) " · όλο το έτος" else ""
                text(R.id.w_date, title, if (kind == WKind.PEOPLE_SMALL) 11f else 13f, c.accent)
                if (!preview) list(context, v, id, if (ContactsRepo.allowed(context) || Prefs(context).manual.isNotEmpty())
                    empty(nd, bd, o.days) else "Άνοιξε την εφαρμογή για να επιτρέψεις την πρόσβαση στις επαφές", c, o)
                else {
                    val list = events(o.days, nd, bd)
                    text(R.id.w_people, when {
                        all.isEmpty() -> "Άνοιξε την εφαρμογή για να επιτρέψεις την πρόσβαση στις επαφές"
                        list.isEmpty() -> empty(nd, bd, o.days)
                        else -> lines(list, today, o.age, if (kind == WKind.PEOPLE_SMALL) 2 else 8)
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

    /** "Γιώργος Α." instead of the full name, to fit a widget line. */
    fun short(p: Person): String {
        val parts = p.name.trim().split(Regex("\\s+"))
        return if (parts.size >= 2 && parts[1].firstOrNull()?.isLetter() == true) "${parts[0]} ${parts[1].first()}." else parts[0]
    }

    /** Preview text: the first [max] lines and how many more follow (the real widget scrolls). */
    private fun lines(list: List<PersonEvent>, today: LocalDate, age: Boolean, max: Int): String =
        list.take(max).joinToString("\n") { line(it, today, age) } + if (list.size > max) "\n… και άλλες ${list.size - max}" else ""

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

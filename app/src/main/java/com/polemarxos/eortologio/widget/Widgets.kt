package com.polemarxos.eortologio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.polemarxos.eortologio.App
import com.polemarxos.eortologio.R
import com.polemarxos.eortologio.data.Astro
import com.polemarxos.eortologio.data.Cities
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Events
import com.polemarxos.eortologio.data.PersonEvent
import com.polemarxos.eortologio.store.ContactsRepo
import com.polemarxos.eortologio.store.Prefs
import com.polemarxos.eortologio.ui.Fmt
import com.polemarxos.eortologio.ui.MainActivity
import java.time.LocalDate

/** Base for the five home-screen widgets: each builds its RemoteViews for today. */
abstract class BaseWidget : AppWidgetProvider() {
    abstract fun build(context: Context, today: LocalDate): RemoteViews

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = runCatching { build(context, LocalDate.now()) }.getOrNull() ?: return
        views.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        for (id in ids) manager.updateAppWidget(id, views)
    }
}

/** Simplest: who celebrates today. */
class NamesWidget : BaseWidget() {
    override fun build(context: Context, today: LocalDate) = RemoteViews(context.packageName, R.layout.widget_names).apply {
        val day = App.calendar(context).day(today)
        setTextViewText(R.id.w_date, Fmt.short(today))
        setTextViewText(R.id.w_names, day.names.joinToString(", ").ifEmpty { day.title })
    }
}

/** Date, saint, names and fasting. */
class DayWidget : BaseWidget() {
    override fun build(context: Context, today: LocalDate) = RemoteViews(context.packageName, R.layout.widget_day).apply {
        val day = App.calendar(context).day(today)
        setTextViewText(R.id.w_date, Fmt.long(today))
        setTextViewText(R.id.w_title, day.title)
        setTextViewText(R.id.w_names, if (day.names.isEmpty()) "Δεν γιορτάζει κάποιο όνομα" else "Γιορτάζουν: " + day.names.joinToString(", "))
        setTextViewText(R.id.w_fast, "Νηστεία: " + day.fast.label)
    }
}

/** The most detailed: everything about today, the sun and moon, and contacts. */
class FullWidget : BaseWidget() {
    override fun build(context: Context, today: LocalDate) = RemoteViews(context.packageName, R.layout.widget_full).apply {
        val cal = App.calendar(context)
        val day = cal.day(today)
        setTextViewText(R.id.w_date, Fmt.long(today) + (day.holiday?.let { " · $it" } ?: ""))
        setTextViewText(R.id.w_title, day.saints.joinToString(" · ") { it.title })
        setTextViewText(R.id.w_names, if (day.names.isEmpty()) "Δεν γιορτάζει κάποιο όνομα" else "Γιορτάζουν: " + day.names.joinToString(", "))
        setTextViewText(R.id.w_fast, "Νηστεία: " + day.fast.label)
        val city = Cities.byName(Prefs(context).city)
        val sun = Astro.sun(today, city)
        val moon = Astro.moonPhase(today)
        setTextViewText(R.id.w_sky, "☀ ${Fmt.time(sun.rise)} – ${Fmt.time(sun.set)}   ${moon.symbol} ${moon.label}")
        val people = Events.upcoming(cal, ContactsRepo.people(context), today, 7).take(4)
        setTextViewText(R.id.w_people, if (people.isEmpty()) "Καμία γιορτή ή γενέθλια επαφών αυτή την εβδομάδα" else people.joinToString("\n") { line(it, today) })
        val next = cal.movableFeasts(today.year).plus(cal.movableFeasts(today.year + 1))
            .firstOrNull { it.date.isAfter(today) && (it.title.contains("ΠΑΣΧΑ") || it.title.contains("Πεντηκοστή") || it.title.contains("Καθαρά")) }
        setTextViewText(R.id.w_next, next?.let { "Επόμενη: ${if (it.title.contains("ΠΑΣΧΑ")) "Πάσχα" else it.title} · ${Fmt.short(it.date)}" } ?: "")
    }
}

/** Contacts' name days and birthdays in the next two weeks. */
class PeopleWidget : BaseWidget() {
    override fun build(context: Context, today: LocalDate) = RemoteViews(context.packageName, R.layout.widget_people).apply {
        val people = ContactsRepo.people(context)
        val list = Events.upcoming(App.calendar(context), people, today, 14).take(6)
        setTextViewText(R.id.w_date, "Γιορτές και γενέθλια")
        setTextViewText(R.id.w_people, when {
            people.isEmpty() -> "Άνοιξε την εφαρμογή για να επιτρέψεις την πρόσβαση στις επαφές"
            list.isEmpty() -> "Κανείς από τις επαφές σου τις επόμενες δύο εβδομάδες"
            else -> list.joinToString("\n") { line(it, today) }
        })
    }
}

/** The next seven days with their names. */
class WeekWidget : BaseWidget() {
    override fun build(context: Context, today: LocalDate) = RemoteViews(context.packageName, R.layout.widget_week).apply {
        val cal = App.calendar(context)
        val rows = intArrayOf(R.id.w_d0, R.id.w_d1, R.id.w_d2, R.id.w_d3, R.id.w_d4, R.id.w_d5, R.id.w_d6)
        for ((i, id) in rows.withIndex()) {
            val d = today.plusDays(i.toLong())
            val info = cal.day(d)
            val names = info.names.take(4).joinToString(", ").ifEmpty { info.title }
            setTextViewText(id, "${Fmt.dayShort(d)}  $names")
            setViewVisibility(id, View.VISIBLE)
        }
    }
}

private fun line(e: PersonEvent, today: LocalDate): String {
    val whenText = when (e.date) {
        today -> "Σήμερα"
        today.plusDays(1) -> "Αύριο"
        else -> Fmt.dayShort(e.date)
    }
    val what = if (e.kind == EventKind.NAMEDAY) "γιορτή" else "γενέθλια" + (e.age?.let { " ($it)" } ?: "")
    return "$whenText · ${e.person.name} · $what"
}

object Widgets {
    private val all = listOf(NamesWidget::class.java, DayWidget::class.java, FullWidget::class.java, PeopleWidget::class.java, WeekWidget::class.java)

    fun updateAll(context: Context) {
        val m = AppWidgetManager.getInstance(context) ?: return
        for (c in all) {
            val ids = m.getAppWidgetIds(ComponentName(context, c))
            if (ids.isNotEmpty()) context.sendBroadcast(Intent(context, c).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }
}

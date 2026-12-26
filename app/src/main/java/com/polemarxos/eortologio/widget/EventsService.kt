package com.polemarxos.eortologio.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.polemarxos.eortologio.App
import com.polemarxos.eortologio.R
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Events
import com.polemarxos.eortologio.data.PersonEvent
import com.polemarxos.eortologio.notify.Reminders
import com.polemarxos.eortologio.store.ContactsRepo
import java.time.LocalDate

/** Fills the scrolling list of contacts' name days and birthdays in a widget (up to a whole year). */
class EventsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))

    private class Factory(val context: Context, val id: Int) : RemoteViewsFactory {
        private var rows: List<PersonEvent> = emptyList()
        private var today: LocalDate = LocalDate.now()
        private var o = WOptions()
        private var colors = Widgets.colorsOf(WOptions())
        private var square = false

        override fun onCreate() {}
        override fun onDestroy() {}

        override fun onDataSetChanged() {
            // A new day the phone never told us about: draw the tops of the widgets again too
            Widgets.refreshIfNewDay(context)
            val kind = Widgets.kindOf(context, id) ?: WKind.PEOPLE
            o = WidgetStore.get(context, id, kind)
            colors = Widgets.colorsOf(o)
            square = kind == WKind.PEOPLE_SQUARE
            today = LocalDate.now()
            val (nd, bd) = Widgets.listKinds(kind, o)
            rows = Events.upcoming(App.calendar(context), ContactsRepo.people(context), today, o.days)
                .filter { (nd && it.kind == EventKind.NAMEDAY) || (bd && it.kind == EventKind.BIRTHDAY) }
        }

        override fun getCount() = rows.size
        override fun getViewAt(position: Int): RemoteViews {
            val e = rows.getOrNull(position) ?: return getLoadingView()
            return RemoteViews(context.packageName, R.layout.widget_item).apply {
                setTextViewText(R.id.w_item, if (square) Widgets.shortLine(e, today, o.age) else Widgets.line(e, today, o.age))
                setTextViewTextSize(R.id.w_item, TypedValue.COMPLEX_UNIT_SP, (if (square) 12f else 13f) * o.text)
                setTextColor(R.id.w_item, if (e.date == today) colors.accent else colors.text)
                // tap → the wish screen for this person
                setOnClickFillInIntent(R.id.w_item, Intent().putExtra(Reminders.EXTRA_PERSON, e.person.key).putExtra(Reminders.EXTRA_KIND, e.kind.name))
            }
        }
        override fun getLoadingView(): RemoteViews = RemoteViews(context.packageName, R.layout.widget_item)
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = false
    }
}

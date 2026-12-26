package com.polemarxos.eortologio.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.polemarxos.eortologio.App
import com.polemarxos.eortologio.R
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Events
import com.polemarxos.eortologio.data.PersonEvent
import com.polemarxos.eortologio.store.ContactsRepo
import com.polemarxos.eortologio.store.Prefs
import com.polemarxos.eortologio.ui.MainActivity
import com.polemarxos.eortologio.widget.Widgets
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Daily notifications about contacts' name days and birthdays. They stay until the user taps "Εντάξει"
 * (ongoing, not auto-cancelled). A second daily alarm just after midnight refreshes the widgets.
 */
object Reminders {
    const val CH_PEOPLE = "people"
    const val CH_FEAST = "feast"
    const val EXTRA_PERSON = "person"
    const val EXTRA_KIND = "kind"
    const val EXTRA_ID = "id"
    private const val GROUP = "people-events"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PEOPLE, "Γιορτές και γενέθλια επαφών", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Ποιος από τις επαφές σου γιορτάζει ή έχει γενέθλια. Μένουν μέχρι να πατήσεις «Εντάξει»."
        })
        nm.createNotificationChannel(NotificationChannel(CH_FEAST, "Γιορτή της ημέρας", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Ο άγιος και τα ονόματα της ημέρας"
        })
    }

    private fun pending(context: Context, action: String, code: Int) = PendingIntent.getBroadcast(
        context, code, Intent(context, DailyReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Sets the next notification time and the midnight refresh. Shows today's notifications if their time has passed. */
    fun schedule(context: Context) {
        val prefs = Prefs(context)
        val am = context.getSystemService(AlarmManager::class.java)
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now()

        val notifyPi = pending(context, DailyReceiver.NOTIFY, 1)
        am.cancel(notifyPi)
        if (prefs.notify) {
            val today = now.toLocalDate().atStartOfDay().plusMinutes(prefs.notifyAt.toLong())
            if (now.isAfter(today) && prefs.notifiedDay != now.toLocalDate().toEpochDay()) show(context, now.toLocalDate())
            val next = if (now.isBefore(today)) today else today.plusDays(1)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.atZone(zone).toInstant().toEpochMilli(), notifyPi)
        }
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay().plusSeconds(30)
        am.setAndAllowWhileIdle(AlarmManager.RTC, midnight.atZone(zone).toInstant().toEpochMilli(), pending(context, DailyReceiver.MIDNIGHT, 2))
    }

    fun canPost(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun id(e: PersonEvent) = (e.person.key + e.kind + e.date).hashCode() and 0x7fffffff

    /** Posts today's (and, if chosen, tomorrow's) notifications. */
    fun show(context: Context, date: LocalDate, force: Boolean = false) {
        val prefs = Prefs(context)
        if (!force && prefs.notifiedDay == date.toEpochDay()) return
        prefs.notifiedDay = date.toEpochDay()
        if (!canPost(context)) return
        val cal = App.calendar(context)
        val people = ContactsRepo.people(context)
        fun wanted(e: PersonEvent) = (e.kind == EventKind.NAMEDAY && prefs.notifyNameDays) || (e.kind == EventKind.BIRTHDAY && prefs.notifyBirthdays)
        val events = Events.on(cal, people, date).filter(::wanted).map { it to false } +
            (if (prefs.dayBefore) Events.on(cal, people, date.plusDays(1)).filter(::wanted).map { it to true } else emptyList())
        val nm = NotificationManagerCompat.from(context)
        try {
            for ((e, tomorrow) in events) nm.notify(id(e), personNotification(context, e, tomorrow))
            if (events.size > 1) nm.notify(GROUP.hashCode(), NotificationCompat.Builder(context, CH_PEOPLE)
                .setSmallIcon(R.drawable.ic_notify).setGroup(GROUP).setGroupSummary(true)
                .setContentTitle("${events.size} γιορτές και γενέθλια").setOngoing(true).setAutoCancel(false)
                .setContentIntent(openApp(context, 0, null, null)).build())
            if (prefs.notifyFeast) {
                val day = cal.day(date)
                val text = if (day.names.isEmpty()) day.title else "Γιορτάζουν: " + day.names.joinToString(", ")
                nm.notify(1000, NotificationCompat.Builder(context, CH_FEAST).setSmallIcon(R.drawable.ic_notify)
                    .setContentTitle(day.title).setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text + "\nΝηστεία: " + day.fast.label))
                    .setContentIntent(openApp(context, 1000, null, null)).setAutoCancel(true).build())
            }
        } catch (_: SecurityException) {
        }
    }

    private fun openApp(context: Context, code: Int, person: String?, kind: EventKind?): PendingIntent {
        val i = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (person != null) i.putExtra(EXTRA_PERSON, person).putExtra(EXTRA_KIND, kind?.name).putExtra(EXTRA_ID, code)
        return PendingIntent.getActivity(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun personNotification(context: Context, e: PersonEvent, tomorrow: Boolean): android.app.Notification {
        val id = id(e)
        val name = e.person.name
        val title = when (e.kind) {
            EventKind.NAMEDAY -> if (tomorrow) "Αύριο γιορτάζει: $name" else "Γιορτάζει σήμερα: $name"
            EventKind.BIRTHDAY -> if (tomorrow) "Αύριο έχει γενέθλια: $name" else "Γενέθλια σήμερα: $name"
        }
        val dismiss = PendingIntent.getBroadcast(context, id, Intent(context, DismissReceiver::class.java).putExtra(EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, CH_PEOPLE)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(e.detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(e.detail + "\nΠάτα «Ευχή» για να του/της στείλεις ευχές."))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP)
            .setOngoing(true)            // stays until "Εντάξει"
            .setAutoCancel(false)
            .setContentIntent(openApp(context, id, e.person.key, e.kind))
            .addAction(0, "Ευχή", openApp(context, id + 1, e.person.key, e.kind))
            .addAction(0, "Εντάξει", dismiss)
            .build()
    }

    fun dismiss(context: Context, id: Int) {
        val nm = NotificationManagerCompat.from(context)
        nm.cancel(id)
        // Remove the summary when it's the last one
        val left = context.getSystemService(NotificationManager::class.java).activeNotifications
            .count { it.notification.group == GROUP && it.id != GROUP.hashCode() && it.id != id }
        if (left == 0) nm.cancel(GROUP.hashCode())
    }
}

class DailyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            NOTIFY -> Reminders.show(context, LocalDate.now())
            MIDNIGHT -> Widgets.redrawAll(context)
        }
        Reminders.schedule(context)
        // Once a day: is there a new version on GitHub? (only a notification; installing needs the user)
        if (com.polemarxos.eortologio.store.Updater.dueForCheck(context)) {
            val done = goAsync()
            val app = context.applicationContext
            kotlin.concurrent.thread {
                runCatching { kotlinx.coroutines.runBlocking { com.polemarxos.eortologio.store.Updater.check(app) } }
                    .getOrNull()?.let { com.polemarxos.eortologio.store.Updater.notifyAvailable(app, it) }
                done.finish()
            }
        }
    }

    companion object {
        const val NOTIFY = "com.polemarxos.eortologio.NOTIFY"
        const val MIDNIGHT = "com.polemarxos.eortologio.MIDNIGHT"
    }
}

class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.dismiss(context, intent.getIntExtra(Reminders.EXTRA_ID, 0))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_DATE_CHANGED)) return
        Reminders.schedule(context)
        com.polemarxos.eortologio.widget.Widgets.redrawAll(context)
        Widgets.updateAll(context)
    }
}

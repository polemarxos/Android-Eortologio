package com.polemarxos.eortologio.ui

import com.polemarxos.eortologio.store.Updater
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.polemarxos.eortologio.App
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Events
import com.polemarxos.eortologio.data.Person
import com.polemarxos.eortologio.data.PersonEvent
import com.polemarxos.eortologio.data.Saint
import com.polemarxos.eortologio.notify.Reminders
import com.polemarxos.eortologio.store.ContactsRepo
import com.polemarxos.eortologio.store.Prefs
import com.polemarxos.eortologio.store.ThemeMode
import com.polemarxos.eortologio.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

enum class Tab(val label: String, val short: String) {
    Today("Σήμερα", "Σήμερα"), Calendar("Ημερολόγιο", "Μήνας"), Names("Ονόματα", "Ονόματα"),
    Saints("Αγιολόγιο", "Άγιοι"), People("Επαφές", "Επαφές"),
}

/** Who a wish is for: a person, or just a name (e.g. a name tapped on the Today screen). */
data class WishTarget(val name: String, val kind: EventKind, val person: Person? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val cal = App.calendar(app)
    val prefs = Prefs(app)

    var today by mutableStateOf(LocalDate.now()); private set
    var tab by mutableStateOf(Tab.Today)
    var selected by mutableStateOf(LocalDate.now())
    var month by mutableStateOf(YearMonth.now())
    var calendarMode by mutableStateOf(0)
    var movableYear by mutableStateOf(LocalDate.now().year)
    var nameQuery by mutableStateOf("")
    var saintQuery by mutableStateOf("")
    var openSaint by mutableStateOf<Saint?>(null)
    var openName by mutableStateOf<String?>(null)
    var showSettings by mutableStateOf(false)
    var wish by mutableStateOf<WishTarget?>(null)
    var editPerson by mutableStateOf<Person?>(null)
    var addingPerson by mutableStateOf(false)
    var peopleFilter by mutableStateOf<EventKind?>(null)

    var people by mutableStateOf<List<Person>>(emptyList()); private set
    var upcoming by mutableStateOf<List<PersonEvent>>(emptyList()); private set
    var loadingPeople by mutableStateOf(false); private set
    var contactsAllowed by mutableStateOf(false); private set

    var theme by mutableStateOf(prefs.theme); private set
    var city by mutableStateOf(prefs.city); private set
    var notify by mutableStateOf(prefs.notify); private set
    var notifyAt by mutableStateOf(prefs.notifyAt); private set
    var dayBefore by mutableStateOf(prefs.dayBefore); private set
    var notifyFeast by mutableStateOf(prefs.notifyFeast); private set
    var notifyNameDays by mutableStateOf(prefs.notifyNameDays); private set
    var notifyBirthdays by mutableStateOf(prefs.notifyBirthdays); private set
    var useContacts by mutableStateOf(prefs.useContacts); private set
    var nameWishes by mutableStateOf(prefs.nameDayWishes); private set
    var birthWishes by mutableStateOf(prefs.birthdayWishes); private set

    // Self-update from GitHub (no store needed)
    var autoUpdate by mutableStateOf(prefs.autoUpdate); private set
    var update by mutableStateOf<Updater.Release?>(null); internal set
    var showUpdate by mutableStateOf(false)
    var updateBusy by mutableStateOf(false); private set
    var updateProgress by mutableStateOf<Float?>(null); private set
    var updateStatus by mutableStateOf(""); private set
    private var updateFile: java.io.File? = null

    fun updateAutoUpdate(v: Boolean) { prefs.autoUpdate = v; autoUpdate = v }

    /** [manual]: the user pressed "Έλεγχος τώρα", so say what happened even when there is nothing new. */
    fun checkUpdate(manual: Boolean) {
        if (updateBusy || previewPeople != null) return
        updateBusy = true
        if (manual) updateStatus = "Έλεγχος…"
        viewModelScope.launch {
            runCatching { Updater.check(getApplication()) }
                .onSuccess { r ->
                    update = r
                    updateStatus = if (r != null) "Υπάρχει νέα έκδοση: ${r.version}" else "Έχεις την τελευταία έκδοση."
                    if (r != null) showUpdate = true
                }
                .onFailure { if (manual) updateStatus = "Δεν έγινε έλεγχος: ${it.message ?: "χωρίς σύνδεση"}" }
            updateBusy = false
        }
    }

    fun installUpdate() {
        val r = update ?: return
        val app = getApplication<Application>()
        if (!Updater.canInstall(app)) {
            updateStatus = "Επίτρεψε στο Εορτολόγιο να εγκαθιστά ενημερώσεις και πάτησε ξανά «Εγκατάσταση»."
            runCatching { app.startActivity(Updater.allowIntent(app)) }
            return
        }
        if (updateBusy) return
        updateBusy = true
        viewModelScope.launch {
            runCatching {
                val f = updateFile?.takeIf { it.exists() && it.name.contains(r.version) }
                    ?: Updater.download(app, r) { p -> updateProgress = p }.also { updateFile = it }
                updateProgress = null
                updateStatus = "Επιβεβαίωσε την εγκατάσταση στο παράθυρο του Android."
                Updater.install(app, f)
            }.onFailure { updateProgress = null; updateStatus = "Η ενημέρωση απέτυχε: ${it.message ?: "σφάλμα"}" }
            updateBusy = false
        }
    }

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()
    fun say(text: String) { _messages.trySend(text) }

    /** For screenshots: no contacts are read. */
    var previewPeople: List<Person>? = null

    private var loadJob: Job? = null

    fun refresh() {
        val now = LocalDate.now()
        if (now != today) { today = now; selected = now; month = YearMonth.from(now) }
        runCatching { com.polemarxos.eortologio.widget.Widgets.refreshIfNewDay(getApplication()) }
        loadPeople()
    }

    fun loadPeople() {
        val ctx = getApplication<Application>()
        contactsAllowed = ContactsRepo.allowed(ctx)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loadingPeople = true
            val (list, events) = withContext(Dispatchers.Default) {
                val l = previewPeople ?: ContactsRepo.people(ctx)
                l to Events.upcoming(cal, l, today, 366)
            }
            people = list.sortedBy { com.polemarxos.eortologio.data.Names.plain(it.name) }
            upcoming = events
            loadingPeople = false
        }
    }

    /** Screenshots: a fixed "today". */
    fun pinToday(d: LocalDate) { today = d; selected = d; month = YearMonth.from(d); movableYear = d.year }

    fun setPreview(list: List<Person>) {
        previewPeople = list
        people = list
        upcoming = Events.upcoming(cal, list, today, 366)
        contactsAllowed = true
    }

    fun openDay(d: LocalDate) { selected = d; tab = Tab.Today }

    fun eventsOn(d: LocalDate) = upcoming.filter { it.date == d }.ifEmpty {
        if (d.isBefore(today) || d.isAfter(today.plusDays(365))) Events.on(cal, people, d) else emptyList()
    }

    // Settings
    fun updateTheme(v: ThemeMode) { prefs.theme = v; theme = v }
    fun updateCity(v: String) { prefs.city = v; city = v; Widgets.updateAll(getApplication()) }
    fun updateNotify(v: Boolean) { prefs.notify = v; notify = v; reschedule() }
    fun updateNotifyAt(v: Int) { prefs.notifyAt = v; notifyAt = v; prefs.notifiedDay = today.toEpochDay(); reschedule() }
    fun updateDayBefore(v: Boolean) { prefs.dayBefore = v; dayBefore = v }
    fun updateNotifyFeast(v: Boolean) { prefs.notifyFeast = v; notifyFeast = v }
    fun updateNotifyNameDays(v: Boolean) { prefs.notifyNameDays = v; notifyNameDays = v }
    fun updateNotifyBirthdays(v: Boolean) { prefs.notifyBirthdays = v; notifyBirthdays = v }
    fun updateUseContacts(v: Boolean) { prefs.useContacts = v; useContacts = v; loadPeople(); Widgets.updateAll(getApplication()) }
    fun updateNameWishes(v: List<String>) { prefs.nameDayWishes = v; nameWishes = prefs.nameDayWishes }
    fun updateBirthWishes(v: List<String>) { prefs.birthdayWishes = v; birthWishes = prefs.birthdayWishes }

    private fun reschedule() = Reminders.schedule(getApplication())

    /** After restoring a backup. */
    fun reloadSettings() {
        theme = prefs.theme; city = prefs.city; notify = prefs.notify; notifyAt = prefs.notifyAt; dayBefore = prefs.dayBefore
        notifyFeast = prefs.notifyFeast; notifyNameDays = prefs.notifyNameDays; notifyBirthdays = prefs.notifyBirthdays
        useContacts = prefs.useContacts; nameWishes = prefs.nameDayWishes; birthWishes = prefs.birthdayWishes
        loadPeople(); reschedule(); Widgets.updateAll(getApplication())
    }

    fun testNotification() {
        val ctx = getApplication<Application>()
        if (!Reminders.canPost(ctx)) { say("Οι ειδοποιήσεις είναι απενεργοποιημένες για την εφαρμογή"); return }
        val events = Events.on(cal, people, today)
        if (events.isEmpty()) say("Κανείς από τις επαφές σου δεν γιορτάζει ούτε έχει γενέθλια σήμερα")
        Reminders.show(ctx, today, force = true)
    }

    // People added by hand
    fun savePerson(p: Person) {
        val ctx = getApplication<Application>()
        if (p.fromContacts) {
            prefs.setNameDayFor(p.key, p.nameDay)
        } else {
            val key = p.key.ifBlank { "m:" + UUID.randomUUID() }
            prefs.manual = prefs.manual.filter { it.key != key } + p.copy(key = key)
        }
        loadPeople()
        Widgets.updateAll(ctx)
    }

    fun deletePerson(p: Person) {
        prefs.manual = prefs.manual.filter { it.key != p.key }
        loadPeople()
        Widgets.updateAll(getApplication())
    }

    /** Opened from a notification's "Ευχή". */
    fun openWishFor(personKey: String, kind: EventKind) {
        tab = Tab.People
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val p = people.firstOrNull { it.key == personKey }
                ?: withContext(Dispatchers.Default) { ContactsRepo.people(ctx).firstOrNull { it.key == personKey } }
            if (p != null) wish = WishTarget(p.given.ifBlank { p.name }, kind, p)
        }
    }
}

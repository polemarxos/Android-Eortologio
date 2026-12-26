package com.polemarxos.eortologio.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.polemarxos.eortologio.BuildConfig
import com.polemarxos.eortologio.store.Background
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.polemarxos.eortologio.data.Cities
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.store.Backup
import com.polemarxos.eortologio.store.ThemeMode
import com.polemarxos.eortologio.widget.WKind
import com.polemarxos.eortologio.widget.WidgetConfigActivity
import com.polemarxos.eortologio.widget.Widgets
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var editWishes by remember { mutableStateOf<EventKind?>(null) }
    var cities by remember { mutableStateOf(false) }
    val ask = rememberPeoplePermissions(vm)
    val saveDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { Backup.save(context, uri) }
            .onSuccess { vm.say("Το αντίγραφο αποθηκεύτηκε") }.onFailure { vm.say("Δεν αποθηκεύτηκε: ${it.message}") }
    }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { Backup.restore(context, uri) }
            .onSuccess { n -> vm.reloadSettings(); vm.say("Έγινε επαναφορά" + if (n > 0) " · $n άτομα" else "") }
            .onFailure { vm.say("Δεν έγινε επαναφορά: ${it.message}") }
    }
    var placed by remember { mutableStateOf(Widgets.placed(context)) }
    var imageCount by remember { mutableStateOf(File(context.filesDir, "saints").listFiles()?.filter { it.name.endsWith(".jpg") } ?: emptyList()) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ρυθμίσεις") },
                navigationIcon = { IconButton(onClick = { vm.showSettings = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Πίσω") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, titleContentColor = MaterialTheme.colorScheme.primary),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("Εμφάνιση") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in ThemeMode.entries) FilterChip(vm.theme == t, { vm.updateTheme(t) }, { Text(t.label) })
                }
                Row(Modifier.fillMaxWidth().clickable { cities = true }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Πόλη για ανατολή και δύση ηλίου", style = MaterialTheme.typography.bodyLarge)
                        Text(vm.city, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }

            Section("Ειδοποιήσεις") {
                Toggle("Ειδοποιήσεις για τις επαφές", "Μένουν στην οθόνη μέχρι να πατήσεις «Εντάξει»", vm.notify, vm::updateNotify)
                if (vm.notify) {
                    Row(Modifier.fillMaxWidth().clickable {
                        TimePickerDialog(context, { _, h, m -> vm.updateNotifyAt(h * 60 + m) }, vm.notifyAt / 60, vm.notifyAt % 60, true).show()
                    }.padding(vertical = 10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Ώρα ειδοποίησης", style = MaterialTheme.typography.bodyLarge)
                            Text("%02d:%02d".format(vm.notifyAt / 60, vm.notifyAt % 60), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    Toggle("Γιορτές ονομάτων", null, vm.notifyNameDays, vm::updateNotifyNameDays)
                    Toggle("Γενέθλια", null, vm.notifyBirthdays, vm::updateNotifyBirthdays)
                    Toggle("Και μία μέρα πριν", "Ειδοποίηση και για όσους γιορτάζουν αύριο", vm.dayBefore, vm::updateDayBefore)
                    Toggle("Η γιορτή της ημέρας", "Ο άγιος και τα ονόματα κάθε πρωί", vm.notifyFeast, vm::updateNotifyFeast)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = { vm.testNotification() }) { Text("Δείξε τις σημερινές") }
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        }) { Text("Ρυθμίσεις Android") }
                    }
                }
            }

            Section("Λειτουργία στο παρασκήνιο") {
                var free by remember { mutableStateOf(Background.batteryFree(context)) }
                LifecycleResumeEffect(Unit) { free = Background.batteryFree(context); onPauseOrDispose { } }
                Text("Για να αλλάζουν τα widgets στις 12 τα μεσάνυχτα και να έρχονται οι ειδοποιήσεις στην ώρα τους, " +
                    "το κινητό πρέπει να αφήνει την εφαρμογή να τρέχει στο παρασκήνιο. Η εφαρμογή ξυπνά μόνο λίγες φορές τη μέρα " +
                    "και δεν τρώει μπαταρία.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (free) "✓ Μπαταρία: χωρίς περιορισμούς" else "⚠ Μπαταρία: με περιορισμούς",
                    color = if (free) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                if (!free) OutlinedButton(onClick = { Background.askBattery(context) }, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Χωρίς περιορισμούς μπαταρίας")
                }
                if (Background.isXiaomi) {
                    Text("Στο Xiaomi άνοιξε και την «Αυτόματη εκκίνηση» για το Εορτολόγιο. Στην ίδια σελίδα της εφαρμογής, " +
                        "στο «Εξοικονόμηση μπαταρίας», διάλεξε «Χωρίς περιορισμούς».",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp))
                    OutlinedButton(onClick = { Background.openAutostart(context) }, modifier = Modifier.padding(top = 4.dp)) { Text("Αυτόματη εκκίνηση") }
                }
                TextButton(onClick = { Background.appDetails(context) }) { Text("Ρυθμίσεις εφαρμογής στο Android") }
            }

            Section("Επαφές") {
                Toggle("Χρήση των επαφών του κινητού", "Ονόματα, γενέθλια και τηλέφωνα διαβάζονται μόνο στο κινητό", vm.useContacts, vm::updateUseContacts)
                if (vm.useContacts && !vm.contactsAllowed) TextButton(onClick = ask) { Text("Πρόσβαση στις επαφές") }
            }

            Section("Widgets") {
                Text("Πάτα «Ρυθμίσεις» για να διαλέξεις τι δείχνει κάθε widget, το χρώμα και το μέγεθος των γραμμάτων.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (placed.isEmpty()) Text("Δεν έχεις βάλει ακόμα widget στην αρχική οθόνη.", style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 6.dp))
                for ((id, kind) in placed) Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(kind.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = {
                        context.startActivity(Intent(context, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    }) { Text("Ρυθμίσεις") }
                }
                val m = AppWidgetManager.getInstance(context)
                if (m.isRequestPinAppWidgetSupported) {
                    Text("Πρόσθεσε στην αρχική οθόνη:", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (k in WKind.entries) androidx.compose.material3.AssistChip(onClick = {
                            m.requestPinAppWidget(ComponentName(context, Widgets.providers.getValue(k)), null, null)
                            placed = Widgets.placed(context)
                        }, label = { Text(k.title) })
                    }
                }
            }

            Section("Αντίγραφο ασφαλείας") {
                Text("Οι ρυθμίσεις, οι ευχές σου και τα άτομα που πρόσθεσες αποθηκεύονται αυτόματα στο cloud με το backup του Android " +
                    "(λογαριασμός Google), και επανέρχονται όταν εγκαταστήσεις την εφαρμογή σε νέο κινητό. Μπορείς να κρατήσεις και " +
                    "δικό σου αντίγραφο, σε Google Drive, OneDrive ή στο κινητό.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedButton(onClick = { saveDoc.launch("Eortologio-backup-${vm.today}.json") }) { Text("Αποθήκευση") }
                    OutlinedButton(onClick = { openDoc.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Επαναφορά") }
                }
            }

            Section("Εικόνες αγίων") {
                Text("Οι εικόνες των αγίων είναι μέσα στην εφαρμογή και προέρχονται από την εφαρμογή «Ατζέντα» του DMCode9 " +
                    "(github.com/DMCode9/Agenda), με άδεια CC BY-NC-SA 4.0. Για ό,τι λείπει, η εφαρμογή ψάχνει ελεύθερη εικόνα στη Wikipedia. " +
                    "Κατεβασμένες: ${imageCount.size} · ${"%.1f".format(imageCount.sumOf { it.length() } / 1048576.0)} MB",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = {
                    File(context.filesDir, "saints").listFiles()?.forEach { it.delete() }
                    imageCount = emptyList(); vm.say("Οι κατεβασμένες και οι κρυμμένες εικόνες διαγράφηκαν")
                }) { Text("Διαγραφή κατεβασμένων εικόνων") }
            }

            Section("Ευχές") {
                Text("Τα έτοιμα μηνύματα. Το {όνομα} γίνεται το όνομα του ατόμου.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedButton(onClick = { editWishes = EventKind.NAMEDAY }) { Text("Για γιορτές") }
                    OutlinedButton(onClick = { editWishes = EventKind.BIRTHDAY }) { Text("Για γενέθλια") }
                }
            }

            Section("Σχετικά") {
                Text("Εορτολόγιο ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text("Ελληνικό ορθόδοξο εορτολόγιο και αγιολόγιο, χωρίς διαφημίσεις. Το internet χρησιμοποιείται μόνο για τις εικόνες των αγίων από τη Wikipedia και για τον έλεγχο ενημερώσεων· οι επαφές σου δεν φεύγουν ποτέ από το κινητό. " +
                    "Οι κανόνες νηστείας ακολουθούν τη συνήθη πρακτική. Για προσωπική καθοδήγηση ρώτησε τον πνευματικό σου.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Section("Ενημερώσεις") {
                Text("Η εφαρμογή ενημερώνεται μόνη της από το GitHub, χωρίς κατάστημα. Η νέα έκδοση ελέγχεται (υπογραφή και SHA-256) " +
                    "πριν την εγκατάσταση, και το Android σού ζητά να την επιβεβαιώσεις.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text("Αυτόματος έλεγχος", Modifier.weight(1f))
                    Switch(checked = vm.autoUpdate, onCheckedChange = { vm.updateAutoUpdate(it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { vm.checkUpdate(manual = true) }, enabled = !vm.updateBusy) { Text("Έλεγχος τώρα") }
                    if (vm.update != null) Button(onClick = { vm.showUpdate = true }) { Text("Ενημέρωση σε ${vm.update!!.version}") }
                }
                if (vm.updateStatus.isNotBlank()) Text(vm.updateStatus, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }

    if (cities) AlertDialog(
        onDismissRequest = { cities = false },
        title = { Text("Πόλη") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (c in Cities.all) Text(c.name, Modifier.fillMaxWidth().clickable { vm.updateCity(c.name); cities = false }.padding(vertical = 10.dp),
                    color = if (c.name == vm.city) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge)
            }
        },
        confirmButton = { TextButton(onClick = { cities = false }) { Text("Κλείσιμο") } },
    )

    editWishes?.let { kind ->
        val start = if (kind == EventKind.NAMEDAY) vm.nameWishes else vm.birthWishes
        var text by remember(kind) { mutableStateOf(start.joinToString("\n\n")) }
        AlertDialog(
            onDismissRequest = { editWishes = null },
            title = { Text(if (kind == EventKind.NAMEDAY) "Ευχές για γιορτές" else "Ευχές για γενέθλια") },
            text = {
                Column {
                    Text("Μία ευχή σε κάθε παράγραφο (κενή γραμμή ανάμεσα).", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().padding(top = 8.dp), minLines = 6)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val list = text.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
                    if (kind == EventKind.NAMEDAY) vm.updateNameWishes(list) else vm.updateBirthWishes(list)
                    editWishes = null
                }) { Text("Αποθήκευση") }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (kind == EventKind.NAMEDAY) vm.updateNameWishes(emptyList()) else vm.updateBirthWishes(emptyList())
                    editWishes = null
                }) { Text("Επαναφορά") }
            },
        )
    }
}

@Composable
private fun Toggle(title: String, sub: String?, value: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { set(!value) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(value, set)
    }
}

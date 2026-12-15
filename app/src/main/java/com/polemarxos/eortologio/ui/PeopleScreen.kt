package com.polemarxos.eortologio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Events
import com.polemarxos.eortologio.data.Person
import com.polemarxos.eortologio.data.Wishes
import com.polemarxos.eortologio.share.Send
import com.polemarxos.eortologio.share.WishCard
import java.time.LocalDate
import java.time.MonthDay

@Composable
fun PeopleScreen(vm: AppViewModel, modifier: Modifier) {
    val ask = rememberPeoplePermissions(vm)
    var mode by rememberSaveable { mutableIntStateOf(0) }
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                listOf("Επερχόμενα", "Άτομα").forEachIndexed { i, label ->
                    SegmentedButton(selected = mode == i, onClick = { mode = i }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
                }
            }
            if (vm.useContacts && !vm.contactsAllowed) Card(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Το Εορτολόγιο βρίσκει μόνο του ποιος από τις επαφές σου γιορτάζει ή έχει γενέθλια. Οι επαφές δεν φεύγουν ποτέ από το κινητό.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    FilledTonalButton(onClick = ask, Modifier.padding(top = 8.dp)) { Text("Πρόσβαση στις επαφές") }
                }
            }
            if (mode == 0) Upcoming(vm) else AllPeople(vm)
        }
        FloatingActionButton(onClick = { vm.addingPerson = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
            Icon(Icons.Filled.Add, "Προσθήκη ατόμου")
        }
    }
}

@Composable
private fun Upcoming(vm: AppViewModel) {
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(vm.peopleFilter == null, { vm.peopleFilter = null }, { Text("Όλα") })
        FilterChip(vm.peopleFilter == EventKind.NAMEDAY, { vm.peopleFilter = EventKind.NAMEDAY }, { Text("Γιορτές") })
        FilterChip(vm.peopleFilter == EventKind.BIRTHDAY, { vm.peopleFilter = EventKind.BIRTHDAY }, { Text("Γενέθλια") })
    }
    val list = vm.upcoming.filter { vm.peopleFilter == null || it.kind == vm.peopleFilter }
    if (list.isEmpty()) {
        Empty(when {
            vm.loadingPeople -> "Φόρτωση…"
            vm.people.isEmpty() -> "Δεν υπάρχουν άτομα ακόμα. Επίτρεψε την πρόσβαση στις επαφές ή πρόσθεσε άτομα με το +."
            else -> "Καμία γιορτή ή γενέθλια τους επόμενους τέσσερις μήνες."
        })
        return
    }
    val groups = list.groupBy { it.date }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp)) {
        for ((d, evs) in groups) {
            item(key = "h$d") {
                val label = when (d) {
                    vm.today -> "ΣΗΜΕΡΑ · " + Fmt.dayMonth(d).caps()
                    vm.today.plusDays(1) -> "ΑΥΡΙΟ · " + Fmt.dayMonth(d).caps()
                    else -> Fmt.long(d).caps() + " · " + Fmt.relative(d, vm.today).caps()
                }
                Text(label, style = SmallCaps, color = if (d == vm.today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
            }
            items(evs, key = { "${it.date}${it.person.key}${it.kind}" }) { e ->
                EventRow(e, null) { vm.wish = WishTarget(e.person.given.ifBlank { e.person.name }, e.kind, e.person) }
            }
        }
    }
}

@Composable
private fun AllPeople(vm: AppViewModel) {
    if (vm.people.isEmpty()) { Empty("Δεν υπάρχουν άτομα ακόμα."); return }
    val next = remember(vm.people) {
        vm.people.associate { p -> p.key to Events.nameDayNames(vm.cal, p).flatMap { vm.cal.nextDates(it, vm.today, 366).take(1) }.minOrNull() }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp)) {
        items(vm.people, key = { it.key }) { p ->
            Row(Modifier.fillMaxWidth().clickable { vm.editPerson = p }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Initial(p.name)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val nd = next[p.key]
                    val names = Events.nameDayNames(vm.cal, p)
                    Text(
                        (if (nd != null) "Γιορτή: ${Fmt.dayMonth(nd)}" else if (names.isEmpty()) "Άγνωστη γιορτή, πάτα για να τη διαλέξεις" else "Γιορτή: —") +
                            (p.birthday?.let { " · Γενέθλια: ${Fmt.dayMonth(it.monthValue, it.dayOfMonth)}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!p.fromContacts) Text("χειροκίνητα", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WishSheet(vm: AppViewModel, t: WishTarget) {
    val context = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val greetName = Wishes.vocative(t.name)
    val templates = if (t.kind == EventKind.NAMEDAY) vm.nameWishes else vm.birthWishes
    var text by remember(t) { mutableStateOf(Wishes.fill(templates.first(), greetName)) }
    var cardStyle by remember(t) { mutableIntStateOf(0) }
    val card = remember(text, cardStyle, t) { WishCard.render(t.person?.given?.ifBlank { null } ?: t.name, text, t.kind, cardStyle) }
    val phone = t.person?.phone
    ModalBottomSheet(onDismissRequest = { vm.wish = null }, sheetState = sheet) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (t.kind == EventKind.NAMEDAY) "Ευχές για τη γιορτή" else "Ευχές για τα γενέθλια", style = SmallCaps, color = MaterialTheme.colorScheme.secondary)
            Text(t.person?.name ?: t.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                templates.forEachIndexed { i, tpl ->
                    AssistChip(onClick = { text = Wishes.fill(tpl, greetName) }, label = { Text("Ευχή ${i + 1}") })
                }
            }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 3, label = { Text("Το μήνυμα") })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (phone != null) FilledTonalButton(onClick = { Send.call(context, phone) }) { Icon(Icons.Filled.Call, null); Spacer(Modifier.width(6.dp)); Text("Κλήση") }
                FilledTonalButton(onClick = { Send.sms(context, phone, text) }) { Icon(Icons.AutoMirrored.Filled.Message, null); Spacer(Modifier.width(6.dp)); Text("SMS") }
                FilledTonalButton(onClick = { if (!Send.whatsapp(context, phone, text)) vm.say("Το WhatsApp δεν είναι εγκατεστημένο") }) {
                    Icon(Icons.AutoMirrored.Filled.Send, null); Spacer(Modifier.width(6.dp)); Text("WhatsApp")
                }
                FilledTonalButton(onClick = { if (!Send.viber(context, text)) vm.say("Το Viber δεν είναι εγκατεστημένο") }) {
                    Icon(Icons.AutoMirrored.Filled.Send, null); Spacer(Modifier.width(6.dp)); Text("Viber")
                }
                OutlinedButton(onClick = { Send.shareText(context, text) }) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp)); Text("Άλλη εφαρμογή") }
            }
            HorizontalDivider()
            Text("Κάρτα ευχών", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Βυζαντινή", "Μπλε", "Περγαμηνή").forEachIndexed { i, l -> FilterChip(cardStyle == i, { cardStyle = i }, { Text(l) }) }
            }
            Image(card.asImageBitmap(), "Κάρτα ευχών", Modifier.fillMaxWidth(0.62f).aspectRatio(WishCard.W / WishCard.H.toFloat())
                .clip(RoundedCornerShape(12.dp)).align(Alignment.CenterHorizontally))
            FilledTonalButton(onClick = { Send.shareCard(context, card, text) }, Modifier.align(Alignment.CenterHorizontally)) {
                Icon(Icons.Filled.Image, null); Spacer(Modifier.width(6.dp)); Text("Αποστολή κάρτας")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonDialog(vm: AppViewModel, editing: Person?) {
    val contact = editing?.fromContacts == true
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var given by remember { mutableStateOf(editing?.given ?: "") }
    var phone by remember { mutableStateOf(editing?.phone ?: "") }
    var bDay by remember { mutableStateOf(editing?.birthday?.dayOfMonth?.toString() ?: "") }
    var bMonth by remember { mutableStateOf(editing?.birthday?.monthValue?.toString() ?: "") }
    var bYear by remember { mutableStateOf(editing?.birthYear?.toString() ?: "") }
    var nameDay by remember { mutableStateOf(editing?.nameDay ?: "") }
    val auto = vm.cal.index.canonicalFor(given.ifBlank { name })
    val suggestions = remember(nameDay) { if (nameDay.length >= 2) vm.cal.index.search(nameDay).take(6) else emptyList() }
    fun close() { vm.addingPerson = false; vm.editPerson = null }
    val birthday = runCatching { MonthDay.of(bMonth.toInt(), bDay.toInt()) }.getOrNull()
    val dateOk = (bDay.isBlank() && bMonth.isBlank()) || birthday != null
    val chosen = nameDay.trim().takeIf { it.isNotEmpty() && it in vm.cal.index.forms }
    AlertDialog(
        onDismissRequest = ::close,
        title = { Text(if (editing == null) "Νέο άτομο" else editing.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!contact) {
                    OutlinedTextField(name, { name = it }, label = { Text("Όνομα") }, singleLine = true)
                    OutlinedTextField(given, { given = it }, label = { Text("Μικρό όνομα (για τη γιορτή)") }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text("Τηλέφωνο (προαιρετικό)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    Text("Γενέθλια (ημέρα, μήνας, έτος · προαιρετικά)", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(bDay, { bDay = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f), placeholder = { Text("ΗΗ") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(bMonth, { bMonth = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f), placeholder = { Text("ΜΜ") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(bYear, { bYear = it.filter(Char::isDigit).take(4) }, Modifier.weight(1.4f), placeholder = { Text("ΕΕΕΕ") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    if (!dateOk) Text("Η ημερομηνία δεν είναι σωστή", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Μικρό όνομα: ${editing!!.given}", style = MaterialTheme.typography.bodyMedium)
                    editing.birthday?.let { Text("Γενέθλια: ${Fmt.dayMonth(it.monthValue, it.dayOfMonth)}", style = MaterialTheme.typography.bodyMedium) }
                }
                Text(
                    if (auto.isEmpty()) "Το όνομα δεν αναγνωρίστηκε. Διάλεξε ποιο όνομα γιορτάζει:"
                    else "Γιορτάζει ως: ${auto.joinToString(", ")}. Μπορείς να το αλλάξεις:",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(nameDay, { nameDay = it }, label = { Text("Γιορτάζει ως (προαιρετικό)") }, singleLine = true)
                if (suggestions.isNotEmpty() && chosen == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (s in suggestions) AssistChip(onClick = { nameDay = s }, label = { Text(s) })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = (contact || name.isNotBlank()) && dateOk && (nameDay.isBlank() || chosen != null), onClick = {
                val p = if (contact) editing!!.copy(nameDay = chosen) else Person(
                    key = editing?.key ?: "", name = name.trim(), given = given.trim().ifBlank { name.trim().split(' ').first() },
                    phone = phone.trim().ifBlank { null }, birthday = birthday,
                    birthYear = bYear.toIntOrNull()?.takeIf { it in 1900..LocalDate.now().year }, nameDay = chosen,
                )
                vm.savePerson(p); close()
            }) { Text("Αποθήκευση") }
        },
        dismissButton = {
            Row {
                if (editing != null && !contact) TextButton(onClick = { vm.deletePerson(editing); close() }) {
                    Text("Διαγραφή", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = ::close) { Text("Άκυρο") }
            }
        },
    )
}


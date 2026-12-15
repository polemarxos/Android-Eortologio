package com.polemarxos.eortologio.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.polemarxos.eortologio.data.Astro
import com.polemarxos.eortologio.data.Cities
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.PersonEvent

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(vm: AppViewModel, modifier: Modifier) {
    val ask = rememberPeoplePermissions(vm)
    LaunchedEffect(Unit) {
        if (!vm.prefs.askedPermissions && vm.previewPeople == null) { vm.prefs.askedPermissions = true; ask() }
    }
    val d = vm.selected
    val day = vm.cal.day(d)
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Date header with day arrows
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.selected = d.minusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Προηγούμενη ημέρα") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.dayName(d.dayOfWeek), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                Text("${d.dayOfMonth} ${Fmt.monthsOf[d.monthValue - 1]}", style = MaterialTheme.typography.headlineMedium,
                    color = if (day.major) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
                Text("${d.year} · ${Fmt.relative(d, vm.today)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { vm.selected = d.plusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Επόμενη ημέρα") }
        }
        if (d != vm.today) TextButton(onClick = { vm.selected = vm.today }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Πίσω στο σήμερα") }
        day.holiday?.let {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Αργία · $it", Modifier.padding(horizontal = 14.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelLarge)
            }
        }
        Ornament()

        Section("Γιορτάζουν") {
            if (day.names.isEmpty()) Text("Δεν γιορτάζει κάποιο όνομα σήμερα.", style = MaterialTheme.typography.bodyMedium)
            else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (n in day.names) AssistChip(
                    onClick = { vm.wish = WishTarget(n, EventKind.NAMEDAY) },
                    label = { Text(n, style = MaterialTheme.typography.titleSmall) },
                    leadingIcon = { Icon(Icons.Filled.Celebration, null, Modifier.padding(0.dp)) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer, leadingIconContentColor = MaterialTheme.colorScheme.secondary),
                )
            }
            val forms = day.names.flatMap { vm.cal.index.forms[it].orEmpty().take(3) }.distinct()
            if (forms.isNotEmpty()) Text("Και: " + forms.joinToString(", "), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }

        Section("Τιμώνται") {
            for ((i, s) in day.saints.withIndex()) {
                Column(Modifier.fillMaxWidth().clickable { vm.openSaint = s }.padding(vertical = 4.dp)) {
                    Text(s.title, style = if (i == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                        color = if (i == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    if (i == 0) {
                        Spacer(Modifier.height(6.dp))
                        Row {
                            SaintThumb(s, 76.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(s.bio, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 5, overflow = TextOverflow.Ellipsis)
                        }
                        Text("Διάβασε περισσότερα", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }

        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("Νηστεία", Modifier.weight(1f).fillMaxHeight()) { FastRow(day.fast) }
            val city = Cities.byName(vm.city)
            val sun = Astro.sun(d, city)
            val moon = Astro.moonPhase(d)
            Section("Ουρανός", Modifier.weight(1f).fillMaxHeight()) {
                Text("☀ ${Fmt.time(sun.rise)} – ${Fmt.time(sun.set)}", style = MaterialTheme.typography.titleSmall)
                Text("${moon.symbol} ${moon.label}", style = MaterialTheme.typography.bodyMedium)
                Text("${(Astro.moonLit(d) * 100).toInt()}% φωτεινή · ${city.name}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Section("Οι επαφές σου") {
            if (!vm.contactsAllowed && vm.people.isEmpty()) {
                Text("Επίτρεψε την πρόσβαση στις επαφές για να βλέπεις ποιος γιορτάζει ή έχει γενέθλια.", style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(onClick = ask, Modifier.padding(top = 8.dp)) { Text("Πρόσβαση στις επαφές") }
            } else {
                val events = vm.eventsOn(d)
                val tomorrow = if (d == vm.today) vm.eventsOn(d.plusDays(1)) else emptyList()
                if (events.isEmpty() && tomorrow.isEmpty()) Text(
                    if (vm.loadingPeople) "Φόρτωση…" else "Κανείς δεν γιορτάζει ούτε έχει γενέθλια ${if (d == vm.today) "σήμερα ή αύριο" else "αυτή την ημέρα"}.",
                    style = MaterialTheme.typography.bodyMedium)
                for (e in events) EventRow(e, null) { vm.wish = WishTarget(e.person.given.ifBlank { e.person.name }, e.kind, e.person) }
                if (tomorrow.isNotEmpty()) {
                    Text("Αύριο", style = SmallCaps, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 8.dp))
                    for (e in tomorrow) EventRow(e, null) { vm.wish = WishTarget(e.person.given.ifBlank { e.person.name }, e.kind, e.person) }
                }
            }
        }

        Section("Τις επόμενες ημέρες") {
            for (i in 1..6) {
                val n = d.plusDays(i.toLong())
                val info = vm.cal.day(n)
                Row(Modifier.fillMaxWidth().clickable { vm.selected = n }.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    Text(Fmt.dayShort(n), Modifier.width(72.dp), style = MaterialTheme.typography.labelLarge,
                        color = if (info.major) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(info.names.joinToString(", ").ifEmpty { info.title }, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Dot(fastColor(info.fast), 8.dp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun EventRow(e: PersonEvent, dateText: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Initial(e.person.name, if (e.kind == EventKind.BIRTHDAY) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.person.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text((if (e.kind == EventKind.NAMEDAY) "Γιορτή · " else "Γενέθλια · ") + e.detail + (dateText?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(if (e.kind == EventKind.NAMEDAY) Icons.Filled.Celebration else Icons.Filled.Cake, null, tint = MaterialTheme.colorScheme.secondary)
    }
}


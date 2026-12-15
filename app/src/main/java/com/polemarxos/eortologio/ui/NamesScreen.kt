package com.polemarxos.eortologio.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.data.Events
import java.time.LocalDate

@Composable
fun NamesScreen(vm: AppViewModel, modifier: Modifier) {
    val today = vm.today
    // Next name day of every name, found in one pass over the coming year
    val next = remember(today) {
        val m = HashMap<String, LocalDate>()
        for (i in 0 until 400) {
            val d = today.plusDays(i.toLong())
            for (n in vm.cal.namesOf(d)) m.putIfAbsent(n, d)
        }
        m
    }
    val results = remember(vm.nameQuery) { vm.cal.index.search(vm.nameQuery) }
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = vm.nameQuery, onValueChange = { vm.nameQuery = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            placeholder = { Text("Όνομα, π.χ. Γιώργος, Λένα, Giannis") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (vm.nameQuery.isNotEmpty()) IconButton(onClick = { vm.nameQuery = "" }) { Icon(Icons.Filled.Clear, "Καθαρισμός") } },
            singleLine = true, shape = MaterialTheme.shapes.large,
        )
        val list = if (vm.nameQuery.isBlank()) vm.cal.index.all else results
        if (vm.nameQuery.isNotBlank() && list.isEmpty()) Empty("Δεν βρέθηκε το όνομα. Τα ονόματα χωρίς δικό τους άγιο γιορτάζουν την Κυριακή των Αγίων Πάντων.")
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            if (vm.nameQuery.isBlank()) {
                item {
                    Section("Γιορτάζουν σήμερα") {
                        Text(vm.cal.namesOf(today).joinToString(", ").ifEmpty { "Κανένα όνομα" }, style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(6.dp))
                        Text("Αύριο: " + vm.cal.namesOf(today.plusDays(1)).joinToString(", ").ifEmpty { "κανένα όνομα" },
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("ΟΛΑ ΤΑ ΟΝΟΜΑΤΑ", style = SmallCaps, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(vertical = 8.dp))
                }
            }
            items(list, key = { it }) { n ->
                Row(Modifier.fillMaxWidth().clickable { vm.openName = n }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(n, style = MaterialTheme.typography.titleMedium)
                        val forms = vm.cal.index.forms[n].orEmpty()
                        if (forms.isNotEmpty()) Text(forms.joinToString(", "), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    next[n]?.let {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Fmt.dayMonth(it), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(Fmt.relative(it, today), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
fun NameDetail(vm: AppViewModel, name: String, modifier: Modifier) {
    val y = vm.today.year
    val dates = remember(name, y) { vm.cal.datesOf(name, y) + vm.cal.datesOf(name, y + 1) }
    val who = remember(name, vm.people) { vm.people.filter { name in Events.nameDayNames(vm.cal, it) } }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.openName = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Πίσω") }
            Text(name, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        }
        val forms = vm.cal.index.forms[name].orEmpty()
        if (forms.isNotEmpty()) Section("Και ως") { Text(forms.joinToString(", "), style = MaterialTheme.typography.bodyLarge) }
        Section("Γιορτάζει") {
            if (dates.isEmpty()) Text("Δεν βρέθηκε ημερομηνία.", style = MaterialTheme.typography.bodyMedium)
            for ((d, title) in dates) {
                val past = d.isBefore(vm.today)
                Row(Modifier.fillMaxWidth().clickable { vm.openName = null; vm.openDay(d) }.padding(vertical = 6.dp)) {
                    Column(Modifier.width(120.dp)) {
                        Text(Fmt.dayMonth(d) + " " + d.year, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                            color = if (past) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                        Text(Fmt.dayName(d.dayOfWeek) + if (!past) " · " + Fmt.relative(d, vm.today) else "",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }
        if (who.isNotEmpty()) Section("Από τις επαφές σου") {
            for (p in who) Row(Modifier.fillMaxWidth().clickable { vm.wish = WishTarget(p.given.ifBlank { p.name }, EventKind.NAMEDAY, p) }
                .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Initial(p.name); Spacer(Modifier.width(12.dp)); Text(p.name, style = MaterialTheme.typography.bodyLarge)
            }
        }
        FilledTonalButton(onClick = { vm.wish = WishTarget(name, EventKind.NAMEDAY) }) {
            Icon(Icons.Filled.Celebration, null); Spacer(Modifier.width(8.dp)); Text("Στείλε ευχές")
        }
    }
}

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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.polemarxos.eortologio.data.Names
import com.polemarxos.eortologio.data.Pascha
import com.polemarxos.eortologio.data.Saint
import com.polemarxos.eortologio.share.Send

private fun saintDate(key: String): String? =
    if (key.length == 4 && key.all { it.isDigit() }) Fmt.dayMonth(key.substring(0, 2).toInt(), key.substring(2).toInt()) else null

@Composable
fun SaintsScreen(vm: AppViewModel, modifier: Modifier) {
    val fixed = remember { vm.cal.allFixed() }
    val movable = remember { vm.cal.allMovable() }
    val q = Names.plain(vm.saintQuery)
    val shown = remember(q) {
        if (q.isEmpty()) fixed else fixed.filter { Names.plain(it.title).contains(q) || it.names.any { n -> Names.plain(n).contains(q) } || Names.plain(it.bio).contains(q) }
    }
    val shownMovable = remember(q) { if (q.isEmpty()) movable else movable.filter { Names.plain(it.second.title).contains(q) || Names.plain(it.second.bio).contains(q) } }
    val state = rememberLazyListState()
    val todayKey = "%02d%02d".format(vm.today.monthValue, vm.today.dayOfMonth)
    LaunchedEffect(Unit) {
        val i = fixed.indexOfFirst { it.key == todayKey }
        if (i > 0 && q.isEmpty()) state.scrollToItem(i + (vm.today.monthValue - 1))
    }
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = vm.saintQuery, onValueChange = { vm.saintQuery = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            placeholder = { Text("Αναζήτηση αγίου ή γιορτής") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (vm.saintQuery.isNotEmpty()) IconButton(onClick = { vm.saintQuery = "" }) { Icon(Icons.Filled.Clear, "Καθαρισμός") } },
            singleLine = true, shape = MaterialTheme.shapes.large,
        )
        if (shown.isEmpty() && shownMovable.isEmpty()) Empty("Δεν βρέθηκε κάτι.")
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            var lastMonth = 0
            for (s in shown) {
                val m = s.key.substring(0, 2).toInt()
                if (m != lastMonth) {
                    lastMonth = m
                    item(key = "m$m") {
                        Text(Fmt.months[m - 1].caps(), style = SmallCaps, color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    }
                }
                item(key = s.key) { SaintRow(s, s.key.substring(2).toInt().toString(), s.key == todayKey) { vm.openSaint = s } }
            }
            if (shownMovable.isNotEmpty()) {
                item(key = "movable") {
                    Text("ΚΙΝΗΤΕΣ ΓΙΟΡΤΕΣ ${vm.today.year}", style = SmallCaps, color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                }
                val p = Pascha.of(vm.today.year)
                items(shownMovable, key = { it.second.key }) { (off, s) ->
                    val d = p.plusDays(off.toLong())
                    SaintRow(s, "${d.dayOfMonth}/${d.monthValue}", false) { vm.openSaint = s }
                }
            }
        }
    }
}

@Composable
private fun SaintRow(s: Saint, day: String, today: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Text(day, Modifier.width(48.dp), style = MaterialTheme.typography.titleMedium,
            color = if (today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary)
        SaintThumb(s, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.bodyLarge, color = if (today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (s.names.isNotEmpty()) Text(s.names.joinToString(", "), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

@Composable
fun SaintDetail(vm: AppViewModel, s: Saint, modifier: Modifier) {
    val context = LocalContext.current
    val date = saintDate(s.key) ?: s.key.removePrefix("P").toIntOrNull()?.let {
        val d = Pascha.of(vm.today.year).plusDays(it.toLong()); "${Fmt.dayMonth(d)} ${d.year}"
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.openSaint = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Πίσω") }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                Send.shareText(context, s.title + "\n\n" + s.bio + (s.hymn?.let { "\n\nΑπολυτίκιο\n$it" } ?: ""))
            }) { Icon(Icons.Filled.Share, "Κοινοποίηση") }
        }
        date?.let { Text(it.caps(), style = SmallCaps, color = MaterialTheme.colorScheme.secondary) }
        Text(s.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        SaintPicture(s, Modifier.align(Alignment.CenterHorizontally))
        Ornament()
        Text(s.bio, style = MaterialTheme.typography.bodyLarge)
        if (s.names.isNotEmpty()) Section("Γιορτάζουν") {
            Text(s.names.joinToString(", "), style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = { vm.openSaint = null; vm.tab = Tab.Names; vm.openName = s.names.first() }) { Text("Δες το όνομα ${s.names.first()}") }
        }
        s.hymn?.let {
            Section("Απολυτίκιο") {
                Text(it, style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

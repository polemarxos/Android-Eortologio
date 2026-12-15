package com.polemarxos.eortologio.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.filled.KeyboardDoubleArrowRight
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.polemarxos.eortologio.data.Fast
import com.polemarxos.eortologio.data.Pascha
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarScreen(vm: AppViewModel, modifier: Modifier) {
    Column(modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            listOf("Μήνας", "Κινητές γιορτές").forEachIndexed { i, label ->
                SegmentedButton(selected = vm.calendarMode == i, onClick = { vm.calendarMode = i },
                    shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label, maxLines = 1) }
            }
        }
        if (vm.calendarMode == 0) MonthView(vm) else MovableView(vm)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthView(vm: AppViewModel) {
    val ym = vm.month
    val eventDays = remember(vm.upcoming) { vm.upcoming.map { it.date }.toSet() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.month = ym.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Προηγούμενος μήνας") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.months[ym.monthValue - 1], style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.month = ym.minusYears(1) }, Modifier.size(32.dp)) {
                        Icon(Icons.Filled.KeyboardDoubleArrowLeft, "Προηγούμενο έτος", Modifier.size(18.dp))
                    }
                    Text("${ym.year}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    IconButton(onClick = { vm.month = ym.plusYears(1) }, Modifier.size(32.dp)) {
                        Icon(Icons.Filled.KeyboardDoubleArrowRight, "Επόμενο έτος", Modifier.size(18.dp))
                    }
                }
            }
            IconButton(onClick = { vm.month = ym.plusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Επόμενος μήνας") }
        }
        if (ym != YearMonth.from(vm.today)) TextButton(onClick = { vm.month = YearMonth.from(vm.today); vm.selected = vm.today },
            modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Τρέχων μήνας") }

        Row(Modifier.fillMaxWidth()) {
            for ((i, n) in Fmt.dayShortNames.withIndex()) Text(n, Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium,
                color = if (i == 6) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        val first = ym.atDay(1)
        val lead = first.dayOfWeek.value - 1
        val cells = lead + ym.lengthOfMonth()
        val rows = (cells + 6) / 7
        for (r in 0 until rows) Row(Modifier.fillMaxWidth()) {
            for (c in 0 until 7) {
                val idx = r * 7 + c - lead
                Box(Modifier.weight(1f).aspectRatio(0.82f).padding(2.dp)) {
                    if (idx in 0 until ym.lengthOfMonth()) DayCell(vm, first.plusDays(idx.toLong()), eventDays)
                }
            }
        }

        // Legend
        FlowRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (f in Fast.entries.reversed()) Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(fastColor(f), 8.dp); Spacer(Modifier.width(4.dp))
                Text(f.label, style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(Byz.gold, 8.dp); Spacer(Modifier.width(4.dp))
                Text("Επαφή γιορτάζει", style = MaterialTheme.typography.labelSmall)
            }
        }

        // The chosen day
        val d = vm.selected
        if (YearMonth.from(d) == ym) {
            val info = vm.cal.day(d)
            Section(Fmt.full(d)) {
                info.holiday?.let { Text("Αργία · $it", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
                Text(info.saints.joinToString(" · ") { it.title }, style = MaterialTheme.typography.titleSmall)
                if (info.names.isNotEmpty()) Text("Γιορτάζουν: " + info.names.joinToString(", "), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp))
                val ev = vm.eventsOn(d)
                if (ev.isNotEmpty()) Text("Επαφές: " + ev.joinToString(", ") { it.person.name + if (it.kind.name == "BIRTHDAY") " 🎂" else "" },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(8.dp))
                FastRow(info.fast, detail = false)
                FilledTonalButton(onClick = { vm.openDay(d) }, Modifier.padding(top = 8.dp)) { Text("Όλα για αυτή την ημέρα") }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun DayCell(vm: AppViewModel, d: LocalDate, eventDays: Set<LocalDate>) {
    val info = vm.cal.day(d)
    val isToday = d == vm.today
    val isSel = d == vm.selected
    val red = info.major || d.dayOfWeek == DayOfWeek.SUNDAY
    val bg = when {
        isToday -> MaterialTheme.colorScheme.primary
        info.holiday != null -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val fg = when {
        isToday -> MaterialTheme.colorScheme.onPrimary
        red -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(bg)
            .then(if (isSel && !isToday) Modifier.border(BorderStroke(2.dp, Byz.gold), RoundedCornerShape(10.dp)) else Modifier)
            .clickable { vm.selected = d },
    ) {
        Text("${d.dayOfMonth}", Modifier.align(Alignment.TopCenter).padding(top = 4.dp), color = fg,
            fontWeight = if (red || isToday) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.titleSmall)
        Text(info.names.firstOrNull() ?: "", Modifier.align(Alignment.Center).padding(horizontal = 2.dp).padding(top = 10.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.82f),
            color = fg.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Clip, textAlign = TextAlign.Center)
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(7.dp).clip(CircleShape)
            .background(if (info.fast == Fast.NONE) Color.Transparent else fastColor(info.fast)))
        if (d in eventDays) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(7.dp).clip(CircleShape).background(Byz.gold))
    }
}

@Composable
private fun MovableView(vm: AppViewModel) {
    val y = vm.movableYear
    val feasts = remember(y) { vm.cal.movableFeasts(y) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.movableYear = y - 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Προηγούμενο έτος") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$y", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                Text("Πάσχα: " + Fmt.dayMonth(Pascha.of(y)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            }
            IconButton(onClick = { vm.movableYear = y + 1 }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Επόμενο έτος") }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            items(feasts) { f ->
                val big = f.title.contains("ΠΑΣΧΑ") || f.title.contains("Πεντηκοστή") || f.title.contains("Ανάληψη") || f.title.contains("Βαΐων")
                Row(Modifier.fillMaxWidth().clickable { vm.month = YearMonth.from(f.date); vm.openDay(f.date) }.padding(vertical = 8.dp)) {
                    Column(Modifier.width(76.dp)) {
                        Text(Fmt.short(f.date), style = MaterialTheme.typography.labelLarge,
                            color = if (big) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                        Text(Fmt.dayName(f.date.dayOfWeek), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(f.title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (big) FontWeight.Bold else FontWeight.Normal,
                            color = if (big) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        if (f.names.isNotEmpty()) Text(f.names.joinToString(", "), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

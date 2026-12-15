package com.polemarxos.eortologio.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Hero(vm, d, day)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            for ((i, sn) in day.saints.withIndex()) {
                Column(Modifier.fillMaxWidth().clickable { vm.openSaint = sn }.padding(vertical = 4.dp)) {
                    Text(sn.title, style = if (i == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                        color = if (i == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    if (i == 0) {
                        Spacer(Modifier.height(4.dp))
                        Text(sn.bio, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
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
}

/** The day's icon, big and edge to edge, with the date and the saint over it. Swipe to change the day. */
@Composable
private fun Hero(vm: AppViewModel, d: java.time.LocalDate, day: com.polemarxos.eortologio.data.DayInfo) {
    val saint = day.saints.firstOrNull()
    val bg = MaterialTheme.colorScheme.background
    var drag by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.8f)
            .pointerInput(d) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (drag > 120) vm.selected = d.minusDays(1) else if (drag < -120) vm.selected = d.plusDays(1)
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f },
                ) { _, amount -> drag += amount }
            },
    ) {
        val img = saint?.let { rememberSaintImage(it).first }
        if (img != null) Image(img.asImageBitmap(), saint.title, Modifier.fillMaxSize().clickable { vm.openSaint = saint },
            contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Text("☦", style = MaterialTheme.typography.displayLarge, color = Byz.gold)
        }
        // fade into the page
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 0.82f to bg.copy(alpha = 0.75f), 1f to bg)))

        // date card
        Column(
            Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(Fmt.dayName(d.dayOfWeek).take(3).caps(), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text("${d.dayOfMonth}", color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(Fmt.months[d.monthValue - 1].take(3).caps(), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text("${d.year}", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
        }
        if (d != vm.today) Surface(onClick = { vm.selected = vm.today }, shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.5f),
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) {
            Text("Σήμερα", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
        // previous / next day
        for ((align, back) in listOf(Alignment.CenterStart to true, Alignment.CenterEnd to false))
            Box(Modifier.align(align).padding(6.dp).size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
                .clickable { vm.selected = if (back) d.minusDays(1) else d.plusDays(1) }, contentAlignment = Alignment.Center) {
                Icon(if (back) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    if (back) "Προηγούμενη ημέρα" else "Επόμενη ημέρα", tint = Color.White)
            }
        // saint and holiday over the fade
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp, vertical = 10.dp)) {
            day.holiday?.let {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
                    Text("Αργία · $it", Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.height(6.dp))
            }
            if (saint != null) Text(saint.title, style = MaterialTheme.typography.headlineSmall,
                color = if (day.major) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable { vm.openSaint = saint })
            Text(Fmt.full(d) + " · " + Fmt.relative(d, vm.today), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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


package com.polemarxos.eortologio.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Slider
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.polemarxos.eortologio.data.Person
import com.polemarxos.eortologio.store.ContactsRepo
import com.polemarxos.eortologio.store.Prefs
import com.polemarxos.eortologio.ui.AppTheme
import com.polemarxos.eortologio.ui.Section
import com.polemarxos.eortologio.ui.isDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Chooses what a widget shows, with a live preview. Opens when a widget is placed, from its long-press menu, or from Settings. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Leaving without saving keeps the widget with its current options
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val kind = intent?.getStringExtra(EXTRA_KIND)?.let { runCatching { WKind.valueOf(it) }.getOrNull() } ?: Widgets.kindOf(this, id)
        if (kind == null) { finish(); return }
        val theme = Prefs(this).theme
        setContent {
            AppTheme(isDark(theme)) {
                WidgetConfigScreen(kind, WidgetStore.get(this, id, kind), onClose = { finish() }) { o ->
                    if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        WidgetStore.put(this, id, o)
                        Widgets.update(this, id)
                    }
                    finish()
                }
            }
        }
    }

    companion object { const val EXTRA_KIND = "kind" }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WidgetConfigScreen(kind: WKind, start: WOptions, people: List<Person>? = null, onClose: () -> Unit, onSave: (WOptions) -> Unit) {
    val context = LocalContext.current
    var o by remember { mutableStateOf(start) }
    var contacts by remember { mutableStateOf(people) }
    LaunchedEffect(Unit) { if (contacts == null) contacts = withContext(Dispatchers.IO) { ContactsRepo.people(context) } }
    val today = remember { LocalDate.now() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Widget: ${kind.title}") },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Κλείσιμο") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, titleContentColor = MaterialTheme.colorScheme.primary),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(kind.about, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Live preview on a wallpaper-like background
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF33475B)).padding(16.dp), contentAlignment = Alignment.Center) {
                val list = contacts
                if (list != null) AndroidView(
                    factory = { FrameLayout(it) },
                    modifier = Modifier.widthIn(max = kind.previewW.dp).fillMaxWidth().aspectRatio(kind.previewW / kind.previewH.toFloat()),
                    update = { frame ->
                        frame.removeAllViews()
                        runCatching { frame.addView(Widgets.render(frame.context, kind, o, today, list).apply(frame.context, frame)) }
                    },
                ) else Box(Modifier.widthIn(max = kind.previewW.dp).fillMaxWidth().aspectRatio(kind.previewW / kind.previewH.toFloat()))
            }

            // Battery savers stop the midnight change of the widget: say so where widgets are set up
            var free by remember { mutableStateOf(people != null || com.polemarxos.eortologio.store.Background.batteryFree(context)) }
            androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
                if (people == null) free = com.polemarxos.eortologio.store.Background.batteryFree(context)
                onPauseOrDispose { }
            }
            if (!free) Section("Για να αλλάζει η μέρα στην ώρα της") {
                Text("Το κινητό περιορίζει την εφαρμογή στο παρασκήνιο, οπότε το widget μπορεί να αργεί να αλλάξει μέρα." +
                    if (com.polemarxos.eortologio.store.Background.isXiaomi) " Στο Xiaomi άνοιξε και την «Αυτόματη εκκίνηση»." else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    androidx.compose.material3.OutlinedButton(onClick = { com.polemarxos.eortologio.store.Background.askBattery(context) }) { Text("Μπαταρία") }
                    if (com.polemarxos.eortologio.store.Background.isXiaomi)
                        androidx.compose.material3.OutlinedButton(onClick = { com.polemarxos.eortologio.store.Background.openAutostart(context) }) { Text("Αυτόματη εκκίνηση") }
                }
            }

            Section("Εμφάνιση") {
                Text("Χρώμα φόντου", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 6.dp)) {
                    for ((label, rgb) in widgetColors) {
                        val selected = o.bg == rgb
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF000000.toInt() or rgb))
                            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { o = o.copy(bg = rgb) }
                            .semantics { contentDescription = label })
                    }
                }
                Text(widgetColors.firstOrNull { it.second == o.bg }?.first ?: "", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))

                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Διαφάνεια", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text(if (o.opacity >= 100) "καθόλου" else "${100 - o.opacity}%", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                }
                Slider(value = (100 - o.opacity).toFloat(), onValueChange = { o = o.copy(opacity = 100 - it.toInt()) },
                    valueRange = 0f..100f, steps = 19)
                Row(Modifier.fillMaxWidth().clickable { o = o.copy(frame = !o.frame) }, verticalAlignment = Alignment.CenterVertically) {
                    Text("Χρυσό πλαίσιο", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(o.frame, { o = o.copy(frame = it) })
                }
                Text("Γράμματα", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in TextTone.entries) FilterChip(o.tone == t, { o = o.copy(tone = t) }, { Text(t.label) })
                }
                Text("Μέγεθος γραμμάτων", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, v) in listOf("Μικρά" to 0.85f, "Κανονικά" to 1f, "Μεγάλα" to 1.2f))
                        FilterChip(o.text == v, { o = o.copy(text = v) }, { Text(label) })
                }
            }

            val toggles = kind.options.filter { it != Opt.DAYS }
            if (toggles.isNotEmpty()) Section("Τι δείχνει") {
                for (opt in toggles) {
                    val value = when (opt) {
                        Opt.ICON -> o.icon; Opt.SAINT -> o.saint; Opt.NAMES -> o.names; Opt.FAST -> o.fast; Opt.SKY -> o.sky
                        Opt.NAMEDAYS -> o.nameDays; Opt.BIRTHDAYS -> o.birthdays; Opt.AGE -> o.age; Opt.NEXT -> o.next; Opt.DATE -> o.date
                        else -> false
                    }
                    fun set(v: Boolean) {
                        o = when (opt) {
                            Opt.ICON -> o.copy(icon = v); Opt.SAINT -> o.copy(saint = v); Opt.NAMES -> o.copy(names = v)
                            Opt.FAST -> o.copy(fast = v); Opt.SKY -> o.copy(sky = v); Opt.NAMEDAYS -> o.copy(nameDays = v)
                            Opt.BIRTHDAYS -> o.copy(birthdays = v); Opt.AGE -> o.copy(age = v); Opt.NEXT -> o.copy(next = v); Opt.DATE -> o.copy(date = v)
                            else -> o
                        }
                    }
                    Row(Modifier.fillMaxWidth().clickable { set(!value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(opt.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(value, ::set)
                    }
                }
            }
            if (Opt.DAYS in kind.options) Section(Opt.DAYS.label) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((d, l) in listOf(7 to "7 ημέρες", 30 to "Ένας μήνας", 90 to "3 μήνες", 365 to "Όλο το έτος"))
                        FilterChip(o.days == d, { o = o.copy(days = d) }, { Text(l) })
                }
            }
            Button(onClick = { onSave(o) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Αποθήκευση") }
        }
    }
}

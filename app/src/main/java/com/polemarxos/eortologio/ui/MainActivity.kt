package com.polemarxos.eortologio.ui

import com.polemarxos.eortologio.store.Updater
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.polemarxos.eortologio.data.EventKind
import com.polemarxos.eortologio.notify.Reminders
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handle(intent)
            if (Updater.dueForCheck(this)) vm.checkUpdate(manual = false)
        }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.refresh() } }
        setContent {
            AppTheme(isDark(vm.theme)) { AppScreen(vm) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** "Ευχή" or a tap on a notification. */
    private fun handle(intent: Intent?) {
        if (intent?.getBooleanExtra(Updater.EXTRA_OPEN_UPDATE, false) == true) {
            vm.showUpdate = true; vm.checkUpdate(manual = true); return
        }
        val key = intent?.getStringExtra(Reminders.EXTRA_PERSON) ?: return
        val kind = runCatching { EventKind.valueOf(intent.getStringExtra(Reminders.EXTRA_KIND)!!) }.getOrDefault(EventKind.NAMEDAY)
        vm.openWishFor(key, kind)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(vm: AppViewModel) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }

    BackHandler(enabled = vm.openSaint != null || vm.showSettings || vm.openName != null || vm.tab != Tab.Today) {
        when {
            vm.openSaint != null -> vm.openSaint = null
            vm.openName != null -> vm.openName = null
            vm.showSettings -> vm.showSettings = false
            else -> { vm.tab = Tab.Today; vm.selected = vm.today }
        }
    }

    if (vm.showUpdate) UpdateDialog(vm)
    if (vm.showSettings) { SettingsScreen(vm); return }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.tab == Tab.Today) "Εορτολόγιο" else vm.tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    IconButton(onClick = { vm.showSettings = true }) { Icon(Icons.Filled.Settings, "Ρυθμίσεις") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                for (t in Tab.entries) NavigationBarItem(
                    selected = vm.tab == t,
                    onClick = {
                        if (t == Tab.Today && vm.tab == Tab.Today) vm.selected = vm.today
                        vm.tab = t; vm.openSaint = null; vm.openName = null
                    },
                    icon = {
                        Icon(when (t) {
                            Tab.Today -> Icons.Filled.Today
                            Tab.Calendar -> Icons.Filled.CalendarMonth
                            Tab.Names -> Icons.Filled.Search
                            Tab.Saints -> Icons.AutoMirrored.Filled.MenuBook
                            Tab.People -> Icons.Filled.People
                        }, null)
                    },
                    label = { Text(t.short, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        val m = Modifier.padding(pad)
        when {
            vm.openSaint != null -> SaintDetail(vm, vm.openSaint!!, m)
            vm.openName != null && vm.tab == Tab.Names -> NameDetail(vm, vm.openName!!, m)
            else -> when (vm.tab) {
                Tab.Today -> TodayScreen(vm, m)
                Tab.Calendar -> CalendarScreen(vm, m)
                Tab.Names -> NamesScreen(vm, m)
                Tab.Saints -> SaintsScreen(vm, m)
                Tab.People -> PeopleScreen(vm, m)
            }
        }
    }
    vm.wish?.let { WishSheet(vm, it) }
    if (vm.addingPerson || vm.editPerson != null) PersonDialog(vm, vm.editPerson)
}

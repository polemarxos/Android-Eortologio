package com.polemarxos.eortologio.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.polemarxos.eortologio.BuildConfig

/** "Νέα έκδοση": what's new, then download + install from GitHub. */
@Composable
fun UpdateDialog(vm: AppViewModel) {
    val r = vm.update
    AlertDialog(
        onDismissRequest = { if (vm.updateProgress == null) vm.showUpdate = false },
        title = { Text(if (r != null) "Νέα έκδοση ${r.version}" else "Ενημερώσεις") },
        text = {
            Column {
                if (r == null) Text(vm.updateStatus.ifBlank { "Έλεγχος…" })
                else {
                    Text("Έχεις την ${BuildConfig.VERSION_NAME}.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r.notes.isNotBlank()) Text(r.notes, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp).heightIn(max = 300.dp).verticalScroll(rememberScrollState()))
                    vm.updateProgress?.let { p ->
                        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                        Text("Λήψη ${(p * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                    }
                    if (vm.updateStatus.isNotBlank() && !vm.updateStatus.startsWith("Υπάρχει"))
                        Text(vm.updateStatus, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            if (r != null) Button(onClick = { vm.installUpdate() }, enabled = !vm.updateBusy) { Text("Εγκατάσταση") }
        },
        dismissButton = {
            TextButton(onClick = { vm.showUpdate = false }, enabled = vm.updateProgress == null) { Text(if (r != null) "Αργότερα" else "Κλείσιμο") }
        },
    )
}

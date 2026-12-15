package com.polemarxos.eortologio.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.polemarxos.eortologio.data.Fast
import com.polemarxos.eortologio.notify.Reminders
import com.polemarxos.eortologio.widget.Widgets

/** Greek capitals have no accents: "Γιορτάζουν" → "ΓΙΟΡΤΑΖΟΥΝ". */
fun String.caps(): String =
    java.text.Normalizer.normalize(
        java.text.Normalizer.normalize(uppercase(), java.text.Normalizer.Form.NFD).replace("\u0301", ""),
        java.text.Normalizer.Form.NFC,
    )

@Composable
fun Section(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title.caps(), style = SmallCaps, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

/** Small gold rule with a diamond, between parts of a page. */
@Composable
fun Ornament(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Box(Modifier.width(56.dp).height(1.dp).background(Byz.gold))
        Box(Modifier.padding(horizontal = 8.dp).size(7.dp).clip(RoundedCornerShape(1.dp)).background(Byz.gold))
        Box(Modifier.width(56.dp).height(1.dp).background(Byz.gold))
    }
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun FastRow(f: Fast, detail: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(fastColor(f), 12.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(f.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (detail) Text(f.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Empty(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Circle with the first letter of a name. */
@Composable
fun Initial(name: String, color: Color = MaterialTheme.colorScheme.primaryContainer) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).caps(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** Asks for contacts (and on Android 13+ notifications) and reloads the people afterwards. */
@Composable
fun rememberPeoplePermissions(vm: AppViewModel): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        vm.loadPeople()
        Widgets.updateAll(context)
        Reminders.schedule(context)
        if (res[Manifest.permission.READ_CONTACTS] == false) vm.say("Χωρίς πρόσβαση στις επαφές μπορείς να προσθέσεις άτομα με το +")
    }
    return {
        val perms = mutableListOf(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        launcher.launch(perms.toTypedArray())
    }
}

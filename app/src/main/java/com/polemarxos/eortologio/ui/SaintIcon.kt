package com.polemarxos.eortologio.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.polemarxos.eortologio.data.Saint
import com.polemarxos.eortologio.store.SaintImages

/** The saint's picture (downloaded once, then kept on the phone). [loading]: still looking. */
@Composable
fun rememberSaintImage(s: Saint, reload: Int = 0): Pair<Bitmap?, Boolean> {
    val context = LocalContext.current
    val state by produceState<Pair<Bitmap?, Boolean>>(SaintImages.cached(context, s.key) to true, s.key, reload) {
        if (value.first != null) { value = value.first to false; return@produceState }
        value = SaintImages.load(context, s) to false
    }
    return state
}

/** Small framed icon for lists; a gold cross while there is no picture. */
@Composable
fun SaintThumb(s: Saint, size: Dp) {
    val (bmp, _) = rememberSaintImage(s)
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.secondaryContainer).border(1.dp, Byz.gold, shape),
        contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text("☦", style = MaterialTheme.typography.titleLarge, color = Byz.gold)
    }
}

/** Large picture with its credits, for the saint's page. Nothing is shown when no free picture exists. */
@Composable
fun SaintPicture(s: Saint, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var reload by remember { mutableIntStateOf(0) }
    val (bmp, loading) = rememberSaintImage(s, reload)
    val shape = RoundedCornerShape(14.dp)
    if (bmp == null) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(140.dp, 170.dp).clip(shape).background(MaterialTheme.colorScheme.secondaryContainer)
                .border(2.dp, Byz.gold, shape), contentAlignment = Alignment.Center) {
                Text(if (loading) "…" else "☦", style = MaterialTheme.typography.headlineMedium, color = Byz.gold)
            }
            if (!loading) {
                SaintImages.problems[s.key]?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                }
                TextButton(onClick = { SaintImages.retry(context, s.key); reload++ }) { Text("Ξαναδοκίμασε") }
            }
        }
        return
    }
    val info = SaintImages.info(context, s.key)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        val ratio = bmp.width.toFloat() / bmp.height
        Image(bmp.asImageBitmap(), s.title,
            Modifier.size(if (ratio < 1) (260 * ratio).dp else 260.dp, if (ratio < 1) 260.dp else (260 / ratio).dp)
                .clip(shape).border(2.dp, Byz.gold, shape), contentScale = ContentScale.Crop)
        if (info != null) Text(
            (if (info.artist == SaintImages.BUNDLED_CREDIT) "Εικόνα: ${info.artist} · ${info.license}"
            else "Εικόνα: Wikimedia Commons · ${info.license}" + (info.artist.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp).clickable(enabled = info.page.isNotEmpty()) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.page))) }
            },
        )
        TextButton(onClick = {
            SaintImages.hide(context, s.key)
            com.polemarxos.eortologio.widget.Widgets.updateAll(context)
            reload++
        }) { Text("Λάθος εικόνα; Απόκρυψη", style = MaterialTheme.typography.labelMedium) }
    }
}

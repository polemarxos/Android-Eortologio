package com.polemarxos.eortologio.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.polemarxos.eortologio.data.EventKind
import java.io.File

/** Sending wishes through the phone's own apps. */
object Send {
    /** Phone number in international form without "+", for wa.me links (Greek numbers get 30). */
    fun international(phone: String): String {
        var d = phone.trim()
        val plus = d.startsWith("+")
        d = d.filter { it.isDigit() }
        if (!plus && d.startsWith("00")) return d.drop(2)
        if (!plus && d.length == 10 && (d.startsWith("69") || d.startsWith("2"))) return "30$d"
        return d
    }

    private fun start(context: Context, i: Intent, fallback: (() -> Unit)? = null): Boolean = try {
        context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: ActivityNotFoundException) {
        fallback?.invoke(); false
    } catch (_: SecurityException) {
        fallback?.invoke(); false
    }

    fun call(context: Context, phone: String) = start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))))

    fun sms(context: Context, phone: String?, text: String) =
        start(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone ?: ""))).putExtra("sms_body", text))

    fun whatsapp(context: Context, phone: String?, text: String): Boolean {
        if (phone != null) {
            val uri = Uri.parse("https://wa.me/${international(phone)}?text=" + Uri.encode(text))
            for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b"))
                if (start(context, Intent(Intent.ACTION_VIEW, uri).setPackage(pkg))) return true
        }
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b"))
            if (start(context, Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage(pkg))) return true
        return false
    }

    fun viber(context: Context, text: String) =
        start(context, Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage("com.viber.voip"))

    fun shareText(context: Context, text: String) = start(context,
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Αποστολή ευχών"))

    fun shareCard(context: Context, card: Bitmap, text: String): Boolean {
        val dir = File(context.cacheDir, "cards").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 3_600_000 }?.forEach { it.delete() }
        val f = File(dir, "eortologio-card-${System.currentTimeMillis()}.png")
        f.outputStream().use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
        val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return start(context, Intent.createChooser(i, "Κάρτα ευχών").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}

/** A wish card picture: red and gold, with the name and the wish. */
object WishCard {
    const val W = 1080
    const val H = 1350

    fun render(name: String, wish: String, kind: EventKind, style: Int = 0): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val (top, bottom, accent) = when (style % 3) {
            0 -> Triple(0xFF8E1B2C.toInt(), 0xFF3E0812.toInt(), 0xFFE8C878.toInt())
            1 -> Triple(0xFF1D3A5C.toInt(), 0xFF0A1626.toInt(), 0xFFE8C878.toInt())
            else -> Triple(0xFFFBF3E2.toInt(), 0xFFEBD9B4.toInt(), 0xFF8E1B2C.toInt())
        }
        val light = style % 3 == 2
        p.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        p.shader = RadialGradient(W / 2f, H * 0.32f, W * 0.7f, (accent and 0x00FFFFFF) or 0x40000000, 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        p.shader = null

        // Double gold frame with corner ornaments
        p.style = Paint.Style.STROKE; p.color = accent
        p.strokeWidth = 6f; c.drawRoundRect(RectF(48f, 48f, W - 48f, H - 48f), 28f, 28f, p)
        p.strokeWidth = 2f; c.drawRoundRect(RectF(70f, 70f, W - 70f, H - 70f), 18f, 18f, p)
        p.style = Paint.Style.FILL
        for ((x, y) in listOf(70f to 70f, W - 70f to 70f, 70f to H - 70f, W - 70f to H - 70f)) {
            val d = Path().apply { moveTo(x, y - 18); lineTo(x + 18, y); lineTo(x, y + 18); lineTo(x - 18, y); close() }
            c.drawPath(d, p)
        }

        // Symbol: a cross for a name day, candles for a birthday
        p.color = accent
        val cx = W / 2f
        if (kind == EventKind.NAMEDAY) {
            c.drawRect(cx - 9, 170f, cx + 9, 370f, p)
            c.drawRect(cx - 40, 205f, cx + 40, 223f, p)
            c.drawRect(cx - 70, 250f, cx + 70, 270f, p)
            val slant = Path().apply { moveTo(cx - 52, 330f); lineTo(cx + 52, 304f); lineTo(cx + 52, 322f); lineTo(cx - 52, 348f); close() }
            c.drawPath(slant, p)
        } else {
            for (i in -2..2) {
                val x = cx + i * 56
                c.drawRoundRect(RectF(x - 12, 250f, x + 12, 370f), 6f, 6f, p)
                val flame = Path().apply { moveTo(x, 196f); quadTo(x + 18, 226f, x, 240f); quadTo(x - 18, 226f, x, 196f); close() }
                c.drawPath(flame, p)
            }
        }

        val serif = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; typeface = serif; textAlign = Paint.Align.CENTER }
        tp.textSize = 112f
        c.drawText("Χρόνια Πολλά", cx, 540f, tp)
        tp.color = if (light) 0xFF2A1A12.toInt() else 0xFFFFF8EC.toInt()
        tp.textSize = fit(name, 104f, W - 220f, tp)
        c.drawText(name, cx, 690f, tp)

        // Divider
        p.color = accent
        c.drawRect(cx - 160, 748f, cx + 160, 752f, p)
        c.drawCircle(cx, 750f, 9f, p)

        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (light) 0xFF3A2A1E.toInt() else 0xFFF5E9D6.toInt()
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC); textSize = 52f
        }
        val layout = StaticLayout.Builder.obtain(wish, 0, wish.length, body, W - 260)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(10f, 1f).setMaxLines(7).build()
        c.save(); c.translate(130f, 810f); layout.draw(c); c.restore()

        tp.textSize = 34f; tp.color = accent; tp.typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        c.drawText(if (kind == EventKind.NAMEDAY) "για τη γιορτή σου" else "για τα γενέθλιά σου", cx, H - 120f, tp)
        return bmp
    }

    private fun fit(text: String, size: Float, max: Float, p: TextPaint): Float {
        var s = size
        p.textSize = s
        while (p.measureText(text) > max && s > 40) { s -= 4; p.textSize = s }
        return s
    }
}

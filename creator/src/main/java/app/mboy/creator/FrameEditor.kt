package app.mboy.creator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val FrameStyles = listOf("Liso", "Doble línea", "Puntos", "Bloques", "Degradado")

/** Marco: anillo con el centro transparente. Avatar 512x512 (borde 48) o banner 800x500 (borde 60). */
fun renderFrame(banner: Boolean, style: Int, c1: Int, c2: Int, radiusDp: Float): Bitmap {
    val w = if (banner) 800 else 512
    val h = if (banner) 500 else 512
    val b = if (banner) 60f else 48f
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val rad = radiusDp
    val ring = android.graphics.Path().apply {
        fillType = android.graphics.Path.FillType.EVEN_ODD
        addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), rad, rad, android.graphics.Path.Direction.CW)
        addRoundRect(RectF(b, b, w - b, h - b), maxOf(0f, rad - b * 0.6f), maxOf(0f, rad - b * 0.6f), android.graphics.Path.Direction.CW)
    }
    c.save(); c.clipPath(ring)
    when (style) {
        4 -> { p.shader = android.graphics.LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), c1, c2, android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null }
        else -> { p.color = c1; c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p) }
    }
    when (style) {
        1 -> { // doble linea: linea interior de color 2
            p.style = Paint.Style.STROKE; p.color = c2; p.strokeWidth = b * 0.18f
            c.drawRoundRect(RectF(b * 0.5f, b * 0.5f, w - b * 0.5f, h - b * 0.5f), rad * 0.8f, rad * 0.8f, p)
            c.drawRoundRect(RectF(b * 0.2f, b * 0.2f, w - b * 0.2f, h - b * 0.2f), rad, rad, p)
        }
        2 -> { // puntos
            p.style = Paint.Style.FILL; p.color = c2
            val step = b * 0.9f
            var x = b * 0.5f
            while (x < w) { c.drawCircle(x, b * 0.5f, b * 0.18f, p); c.drawCircle(x, h - b * 0.5f, b * 0.18f, p); x += step }
            var y = b * 0.5f
            while (y < h) { c.drawCircle(b * 0.5f, y, b * 0.18f, p); c.drawCircle(w - b * 0.5f, y, b * 0.18f, p); y += step }
        }
        3 -> { // bloques alternos
            p.style = Paint.Style.FILL; p.color = c2
            val step = b
            var i = 0
            var x = 0f
            while (x < w) { if (i % 2 == 0) { c.drawRect(x, 0f, x + step, b, p); c.drawRect(x, h - b, x + step, h.toFloat(), p) }; x += step; i++ }
            var y = b; i = 1
            while (y < h - b) { if (i % 2 == 0) { c.drawRect(0f, y, b, y + step, p); c.drawRect(w - b, y, w.toFloat(), y + step, p) }; y += step; i++ }
        }
    }
    c.restore()
    return bmp
}

@Composable
fun FrameEditor(item: Item, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var banner by remember { mutableStateOf(item.frameBanner) }
    var style by remember { mutableIntStateOf(0) }
    var c1 by remember { mutableIntStateOf(Palette[8]) }
    var c2 by remember { mutableIntStateOf(Palette[4]) }
    var radius by remember { mutableFloatStateOf(40f) }
    var custom by remember { mutableStateOf<Bitmap?>(null) }
    var saved by remember { mutableStateOf(false) }
    val bmp = custom ?: remember(banner, style, c1, c2, radius) { renderFrame(banner, style, c1, c2, radius) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) decodeScaled(ctx, uri, 1024)?.let {
            custom = Bitmap.createScaledBitmap(it, if (banner) 800 else 512, if (banner) 500 else 512, true)
        }
    }
    Screen("Marco", onBack) {
        MetaFields(item) { Store.save() }
        Card {
            Box(Modifier.fillMaxWidth().background(Color(0xFF5A5A6A))) {
                Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(bmp.width / bmp.height.toFloat()), contentScale = ContentScale.Fit)
            }
            Text("Se exporta a ${bmp.width}×${bmp.height} (centro transparente)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(!banner, { banner = false; item.frameBanner = false; custom = null }, { Text("Avatar") })
                FilterChip(banner, { banner = true; item.frameBanner = true; custom = null }, { Text("Marco de banner") })
            }
            if (custom == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { FrameStyles.forEachIndexed { i, n -> FilterChip(style == i, { style = i }, { Text(n, style = MaterialTheme.typography.labelSmall) }) } }
                Text("Color principal", color = Color.White); ColorSwatches(c1) { c1 = it }
                Text("Color secundario", color = Color.White); ColorSwatches(c2) { c2 = it }
                Text("Esquinas", color = Color.White)
                Slider(radius, { radius = it }, valueRange = 0f..200f)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ picker.launch("image/*") }) { Text("Usar mi PNG") }
                if (custom != null) OutlinedButton({ custom = null }) { Text("Volver al generador") }
            }
        }
        Button({ Store.savePng(item, bmp); saved = true }, Modifier.fillMaxWidth()) { Text(if (saved) "Guardado ✓" else "Guardar marco") }
        Spacer(Modifier.height(24.dp))
    }
}

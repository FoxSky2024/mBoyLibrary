package app.mboy.creator

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val FrameStyles = listOf("Liso", "Doble línea", "Puntos", "Bloques", "Degradado", "Biselado")

class FrameSpec(
    var banner: Boolean = false, var thickness: Float = 48f, var style: Int = 0,
    var c1: Int = Palette[8], var c2: Int = Palette[4], var angle: Float = 45f,
    var radius: Float = 40f, var glow: Boolean = false, var custom: Bitmap? = null,
    val doodle: Doodle = Doodle(),
) {
    val w get() = if (banner) 800 else 512
    val h get() = if (banner) 500 else 512
}

/** Marco: anillo con el centro transparente. Avatar 512x512 (borde 48 por defecto) o banner 800x500 (borde 60). */
fun renderFrame(s: FrameSpec): Bitmap {
    val w = s.w; val h = s.h
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    s.custom?.let { c.drawBitmap(Bitmap.createScaledBitmap(it, w, h, true), 0f, 0f, null) }
    if (s.custom == null) {
        val b = s.thickness
        val rad = s.radius
        val ring = android.graphics.Path().apply {
            fillType = android.graphics.Path.FillType.EVEN_ODD
            addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), rad, rad, android.graphics.Path.Direction.CW)
            val ir = maxOf(0f, rad - b * 0.6f)
            addRoundRect(RectF(b, b, w - b, h - b), ir, ir, android.graphics.Path.Direction.CW)
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.save(); c.clipPath(ring)
        if (s.style == 4) {
            val a = Math.toRadians(s.angle.toDouble())
            val dx = cos(a).toFloat() * w / 2f; val dy = sin(a).toFloat() * h / 2f
            p.shader = android.graphics.LinearGradient(w / 2f - dx, h / 2f - dy, w / 2f + dx, h / 2f + dy, s.c1, s.c2, android.graphics.Shader.TileMode.CLAMP)
        } else p.color = s.c1
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        when (s.style) {
            1 -> {
                p.style = Paint.Style.STROKE; p.color = s.c2; p.strokeWidth = b * 0.18f
                c.drawRoundRect(RectF(b * 0.5f, b * 0.5f, w - b * 0.5f, h - b * 0.5f), rad * 0.8f, rad * 0.8f, p)
                c.drawRoundRect(RectF(b * 0.2f, b * 0.2f, w - b * 0.2f, h - b * 0.2f), rad, rad, p)
            }
            2 -> {
                p.style = Paint.Style.FILL; p.color = s.c2
                val step = b * 0.9f
                var x = b * 0.5f
                while (x < w) { c.drawCircle(x, b * 0.5f, b * 0.18f, p); c.drawCircle(x, h - b * 0.5f, b * 0.18f, p); x += step }
                var y = b * 0.5f
                while (y < h) { c.drawCircle(b * 0.5f, y, b * 0.18f, p); c.drawCircle(w - b * 0.5f, y, b * 0.18f, p); y += step }
            }
            3 -> {
                p.style = Paint.Style.FILL; p.color = s.c2
                var i = 0; var x = 0f
                while (x < w) { if (i % 2 == 0) { c.drawRect(x, 0f, x + b, b, p); c.drawRect(x, h - b, x + b, h.toFloat(), p) }; x += b; i++ }
                var y = b; i = 1
                while (y < h - b) { if (i % 2 == 0) { c.drawRect(0f, y, b, y + b, p); c.drawRect(w - b, y, w.toFloat(), y + b, p) }; y += b; i++ }
            }
            5 -> { // bisel: borde claro afuera y oscuro adentro
                p.style = Paint.Style.STROKE; p.strokeWidth = b * 0.22f
                p.color = 0x66FFFFFF; c.drawRoundRect(RectF(b * 0.11f, b * 0.11f, w - b * 0.11f, h - b * 0.11f), rad, rad, p)
                p.color = 0x66000000; c.drawRoundRect(RectF(b * 0.89f, b * 0.89f, w - b * 0.89f, h - b * 0.89f), maxOf(0f, rad - b * 0.6f), maxOf(0f, rad - b * 0.6f), p)
            }
        }
        if (s.glow) { // resplandor interior suave con el color 2
            val g = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = s.c2; strokeWidth = b * 0.35f; maskFilter = BlurMaskFilter(b * 0.4f, BlurMaskFilter.Blur.NORMAL) }
            c.drawRoundRect(RectF(b, b, w - b, h - b), maxOf(0f, rad - b * 0.6f), maxOf(0f, rad - b * 0.6f), g)
        }
        c.restore()
    }
    renderDoodle(s.doodle, w, h)?.let { c.drawBitmap(it, 0f, 0f, null) }
    return bmp
}

@Composable
fun FrameEditor(item: Item, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val spec = remember(item.id) { FrameSpec(banner = item.frameBanner, thickness = if (item.frameBanner) 60f else 48f) }
    var version by remember { mutableIntStateOf(0) }
    var mode by remember { mutableIntStateOf(0) } // 0 estilo, 1 dibujar
    var saved by remember { mutableStateOf(false) }
    var pw by remember { mutableFloatStateOf(1f) }
    var brush by remember { mutableFloatStateOf(12f) }
    var brushColor by remember { mutableIntStateOf(Palette[3]) }
    var erase by remember { mutableStateOf(false) }
    var mock by remember { mutableStateOf(true) }
    val bmp = remember(version) { renderFrame(spec) }
    fun upd() { version++; saved = false }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) decodeScaled(ctx, uri, 1024)?.let { spec.custom = it; upd() }
    }
    Screen("Marco", onBack) {
        MetaFields(item) { Store.save() }
        Card {
            val aspect = bmp.width / bmp.height.toFloat()
            Box(Modifier.fillMaxWidth().aspectRatio(aspect).background(Color(0xFF5A5A6A)).onSizeChanged { pw = it.width.toFloat() }) {
                if (mock) { // contenido de ejemplo para ver como queda el marco
                    if (spec.banner) Box(Modifier.fillMaxSize().padding(2.dp).background(Brush2))
                    else Box(Modifier.fillMaxSize().padding(8.dp).clip(RoundedCornerShape(4.dp)).background(Brush2))
                }
                Image(
                    bmp.asImageBitmap(), null,
                    Modifier.fillMaxSize().pointerInput(mode, brush, brushColor, erase) {
                        if (mode == 1) {
                            val k = bmp.width / pw
                            var cur: StrokeData? = null
                            detectDragGestures(
                                onDragStart = { p -> cur = StrokeData(brushColor, brush, erase).also { it.pts.add(Offset(p.x * k, p.y * k)); spec.doodle.add(it) }; upd() },
                                onDrag = { c, _ -> c.consume(); cur?.pts?.add(Offset(c.position.x * k, c.position.y * k)); upd() },
                                onDragEnd = { cur = null }, onDragCancel = { cur = null },
                            )
                        }
                    },
                    contentScale = ContentScale.Fit,
                )
            }
            Text("Se exporta a ${bmp.width}×${bmp.height} (centro transparente)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(mock, { mock = it }); Spacer(Modifier.width(8.dp)); Text("Mostrar contenido de ejemplo", color = Color.White) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(!spec.banner, { spec.banner = false; item.frameBanner = false; spec.thickness = 48f; spec.custom = null; upd() }, { Text("Avatar") })
                FilterChip(spec.banner, { spec.banner = true; item.frameBanner = true; spec.thickness = 60f; spec.custom = null; upd() }, { Text("Marco de banner") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(mode == 0, { mode = 0 }, { Text("Estilo") })
                FilterChip(mode == 1, { mode = 1 }, { Text("Dibujar") })
            }
        }
        if (mode == 0) Card {
            if (spec.custom == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { FrameStyles.take(3).forEachIndexed { i, n -> FilterChip(spec.style == i, { spec.style = i; upd() }, { Text(n, style = MaterialTheme.typography.labelSmall) }) } }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { FrameStyles.drop(3).forEachIndexed { i, n -> FilterChip(spec.style == i + 3, { spec.style = i + 3; upd() }, { Text(n, style = MaterialTheme.typography.labelSmall) }) } }
                Text("Grosor del borde ${spec.thickness.roundToInt()}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Slider(spec.thickness, { spec.thickness = it; upd() }, valueRange = 16f..120f)
                Text("Esquinas ${spec.radius.roundToInt()}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Slider(spec.radius, { spec.radius = it; upd() }, valueRange = 0f..260f)
                if (spec.style == 4) { Text("Ángulo del degradado", color = Color.White, style = MaterialTheme.typography.labelSmall); Slider(spec.angle, { spec.angle = it; upd() }, valueRange = 0f..180f) }
                Row(verticalAlignment = Alignment.CenterVertically) { Switch(spec.glow, { spec.glow = it; upd() }); Spacer(Modifier.width(8.dp)); Text("Resplandor interior", color = Color.White) }
                Text("Color principal", color = Color.White); ColorSwatches(spec.c1) { spec.c1 = it; upd() }
                Text("Color secundario", color = Color.White); ColorSwatches(spec.c2) { spec.c2 = it; upd() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ picker.launch("image/*") }) { Text("Usar mi PNG") }
                if (spec.custom != null) OutlinedButton({ spec.custom = null; upd() }) { Text("Volver al generador") }
            }
        } else Card {
            Text("Dibuja con el dedo sobre el marco: adornos, esquinas, detalles.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ spec.doodle.undo(); upd() }, enabled = spec.doodle.canUndo) { Text("↶ Retroceder") }
                OutlinedButton({ spec.doodle.redo(); upd() }, enabled = spec.doodle.canRedo) { Text("Avanzar ↷") }
                OutlinedButton({ spec.doodle.clear(); upd() }) { Text("Borrar todo") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Switch(erase, { erase = it }); Spacer(Modifier.width(8.dp)); Text("Goma", color = Color.White) }
            Text("Grosor ${brush.roundToInt()}", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Slider(brush, { brush = it }, valueRange = 2f..60f)
            ColorSwatches(brushColor) { brushColor = it; erase = false }
        }
        Button({ Store.savePng(item, bmp); saved = true }, Modifier.fillMaxWidth()) { Text(if (saved) "Guardado ✓" else "Guardar marco") }
        Spacer(Modifier.height(24.dp))
    }
}

private val Brush2 = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF3B4A6B), Color(0xFF8E6BBF)))

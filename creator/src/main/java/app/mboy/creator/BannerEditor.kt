package app.mboy.creator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

const val BANNER_W = 1280
const val BANNER_H = 360

val FontNames = listOf("Negrita", "Serif", "Mono", "Cursiva")
private val BgStyles = listOf("Liso", "Diagonal", "Ondas", "Puntos")

class TextSpec(
    var text: String = "", var x: Float = 64f, var y: Float = 190f, var size: Float = 110f, var color: Int = Palette[3],
    var font: Int = 0, var outline: Boolean = false, var outlineColor: Int = Palette[0], var shadow: Boolean = true,
)

class BannerSpec(
    var image: Bitmap? = null, var zoom: Float = 1f, var offX: Float = 0f, var offY: Float = 0f,
    var c1: Int = Palette[17], var c2: Int = Palette[20], var angle: Float = 30f, var style: Int = 0, var dim: Float = 0f,
    val title: TextSpec = TextSpec(), val sub: TextSpec = TextSpec(y = 270f, size = 52f),
    val doodle: Doodle = Doodle(),
)

private fun typeface(font: Int): Typeface = when (font) {
    1 -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
    2 -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    3 -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC)
    else -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
}

fun drawText(c: Canvas, t: TextSpec) {
    if (t.text.isEmpty()) return
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = typeface(t.font); textSize = t.size }
    if (t.shadow) p.setShadowLayer(t.size * 0.08f, 0f, t.size * 0.04f, 0xAA000000.toInt())
    if (t.outline) {
        val o = Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = t.size * 0.12f; color = t.outlineColor; strokeJoin = Paint.Join.ROUND; clearShadowLayer() }
        c.drawText(t.text, t.x, t.y, o)
    }
    p.color = t.color
    c.drawText(t.text, t.x, t.y, p)
}

fun renderBanner(s: BannerSpec): Bitmap {
    val W = BANNER_W.toFloat(); val H = BANNER_H.toFloat()
    val out = Bitmap.createBitmap(BANNER_W, BANNER_H, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val img = s.image
    if (img != null) {
        val k = maxOf(W / img.width, H / img.height) * s.zoom
        val w = img.width * k; val h = img.height * k
        val x = (W - w) / 2f + s.offX; val y = (H - h) / 2f + s.offY
        c.drawBitmap(img, null, android.graphics.RectF(x, y, x + w, y + h), p)
    } else {
        val a = Math.toRadians(s.angle.toDouble())
        val dx = cos(a).toFloat() * W / 2f; val dy = sin(a).toFloat() * W / 2f
        p.shader = LinearGradient(W / 2f - dx, H / 2f - dy, W / 2f + dx, H / 2f + dy, s.c1, s.c2, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, H, p)
        p.shader = null
        val w = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x14FFFFFF }
        when (s.style) {
            1 -> { var x = -H; while (x < W) { val path = android.graphics.Path().apply { moveTo(x, H); lineTo(x + H * 0.8f, 0f); lineTo(x + H * 0.8f + 40f, 0f); lineTo(x + 40f, H); close() }; c.drawPath(path, w); x += 130f } }
            2 -> { w.style = Paint.Style.STROKE; w.strokeWidth = 5f; w.color = 0x26FFFFFF
                for (kk in 0 until 3) { val path = android.graphics.Path(); val base = H * (0.3f + 0.2f * kk); path.moveTo(0f, base)
                    var x = 0f; while (x <= W) { path.lineTo(x, base + H * 0.07f * sin(x / W * 12.56f + kk)); x += 12f }; c.drawPath(path, w) } }
            3 -> { var y = 20f; var row = 0; while (y < H) { var x = if (row % 2 == 0) 20f else 50f; while (x < W) { c.drawCircle(x, y, 6f, w); x += 60f }; y += 40f; row++ } }
        }
    }
    if (s.dim > 0f) { p.color = (s.dim * 255).toInt() shl 24; c.drawRect(0f, 0f, W, H, p) }
    renderDoodle(s.doodle, BANNER_W, BANNER_H)?.let { c.drawBitmap(it, 0f, 0f, null) }
    drawText(c, s.title); drawText(c, s.sub)
    return out
}

@Composable
fun BannerEditor(item: Item, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val spec = remember(item.id) {
        BannerSpec().also { s -> Store.png(item).takeIf { it.exists() }?.let { s.image = android.graphics.BitmapFactory.decodeFile(it.path) } }
    }
    var version by remember { mutableIntStateOf(0) }
    var mode by remember { mutableIntStateOf(0) } // 0 fondo, 1 titulo, 2 subtitulo, 3 dibujar
    var saved by remember { mutableStateOf(false) }
    var pw by remember { mutableFloatStateOf(1f) }
    var brush by remember { mutableFloatStateOf(14f) }
    var brushColor by remember { mutableIntStateOf(Palette[3]) }
    var erase by remember { mutableStateOf(false) }
    val bmp = remember(version) { renderBanner(spec) }
    fun upd() { version++; saved = false }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) decodeScaled(ctx, uri, 2000)?.let { spec.image = it; spec.zoom = 1f; spec.offX = 0f; spec.offY = 0f; upd() }
    }
    Screen("Banner", onBack) {
        MetaFields(item) { Store.save() }
        Card {
            Image(
                bmp.asImageBitmap(), null,
                Modifier.fillMaxWidth().aspectRatio(BANNER_W / BANNER_H.toFloat()).onSizeChanged { pw = it.width.toFloat() }
                    .pointerInput(mode) {
                        val k = BANNER_W / pw
                        when (mode) {
                            0 -> detectTransformGestures { _, pan, z, _ -> spec.offX += pan.x * k; spec.offY += pan.y * k; spec.zoom = (spec.zoom * z).coerceIn(0.5f, 5f); upd() }
                            1, 2 -> detectTransformGestures { _, pan, z, _ ->
                                val t = if (mode == 1) spec.title else spec.sub
                                t.x += pan.x * k; t.y += pan.y * k; t.size = (t.size * z).coerceIn(16f, 300f); upd()
                            }
                            else -> {
                                var cur: StrokeData? = null
                                detectDragGestures(
                                    onDragStart = { p -> cur = StrokeData(brushColor, brush, erase).also { it.pts.add(Offset(p.x * k, p.y * k)); spec.doodle.add(it) }; upd() },
                                    onDrag = { c, _ -> c.consume(); cur?.pts?.add(Offset(c.position.x * k, c.position.y * k)); upd() },
                                    onDragEnd = { cur = null }, onDragCancel = { cur = null },
                                )
                            }
                        }
                    },
                contentScale = ContentScale.Fit,
            )
            Text("Se exporta a ${BANNER_W}×$BANNER_H. Toca el modo y arrastra sobre la vista previa.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Fondo", "Título", "Subtítulo", "Dibujar").forEachIndexed { i, n -> FilterChip(mode == i, { mode = i }, { Text(n, style = MaterialTheme.typography.labelSmall) }) }
            }
            Text(when (mode) { 0 -> "Arrastra para mover la imagen y pellizca para hacer zoom."; 1 -> "Arrastra el título; pellizca para cambiar su tamaño."; 2 -> "Arrastra el subtítulo; pellizca para cambiar su tamaño."; else -> "Dibuja con el dedo sobre el banner." },
                style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
        }
        when (mode) {
            0 -> Card {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ picker.launch("image/*") }) { Text("Elegir imagen") }
                    if (spec.image != null) OutlinedButton({ spec.image = null; upd() }) { Text("Quitar imagen") }
                    if (spec.image != null) OutlinedButton({ spec.zoom = 1f; spec.offX = 0f; spec.offY = 0f; upd() }) { Text("Centrar") }
                }
                if (spec.image != null) {
                    Text("Zoom ${(spec.zoom * 100).roundToInt()}%", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    Slider(spec.zoom, { spec.zoom = it; upd() }, valueRange = 0.5f..5f)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { BgStyles.forEachIndexed { i, n -> FilterChip(spec.style == i, { spec.style = i; upd() }, { Text(n, style = MaterialTheme.typography.labelSmall) }) } }
                    Text("Ángulo del degradado", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    Slider(spec.angle, { spec.angle = it; upd() }, valueRange = 0f..180f)
                    Text("Color 1", color = Color.White); ColorSwatches(spec.c1) { spec.c1 = it; upd() }
                    Text("Color 2", color = Color.White); ColorSwatches(spec.c2) { spec.c2 = it; upd() }
                }
                Text("Oscurecer ${(spec.dim * 100).roundToInt()}%", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Slider(spec.dim, { spec.dim = it; upd() }, valueRange = 0f..0.8f)
            }
            1, 2 -> Card {
                val t = if (mode == 1) spec.title else spec.sub
                var text by remember(mode) { mutableStateOf(t.text) }
                OutlinedTextField(text, { text = it; t.text = it; upd() }, label = { Text(if (mode == 1) "Título" else "Subtítulo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Tamaño ${t.size.roundToInt()}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Slider(t.size, { t.size = it; upd() }, valueRange = 16f..300f)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { FontNames.forEachIndexed { i, n -> FilterChip(t.font == i, { t.font = i; upd() }, { Text(n, style = MaterialTheme.typography.labelSmall) }) } }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Switch(t.shadow, { t.shadow = it; upd() }); Spacer(Modifier.width(8.dp)); Text("Sombra", color = Color.White) }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Switch(t.outline, { t.outline = it; upd() }); Spacer(Modifier.width(8.dp)); Text("Contorno", color = Color.White) }
                Text("Color del texto", color = Color.White); ColorSwatches(t.color) { t.color = it; upd() }
                if (t.outline) { Text("Color del contorno", color = Color.White); ColorSwatches(t.outlineColor) { t.outlineColor = it; upd() } }
            }
            else -> Card {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ spec.doodle.undo(); upd() }, enabled = spec.doodle.canUndo) { Text("↶ Retroceder") }
                    OutlinedButton({ spec.doodle.redo(); upd() }, enabled = spec.doodle.canRedo) { Text("Avanzar ↷") }
                    OutlinedButton({ spec.doodle.clear(); upd() }) { Text("Borrar todo") }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Switch(erase, { erase = it }); Spacer(Modifier.width(8.dp)); Text("Goma", color = Color.White) }
                Text("Grosor ${brush.roundToInt()}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                Slider(brush, { brush = it }, valueRange = 2f..80f)
                ColorSwatches(brushColor) { brushColor = it; erase = false }
            }
        }
        Button({ Store.savePng(item, bmp); saved = true }, Modifier.fillMaxWidth()) { Text(if (saved) "Guardado ✓" else "Guardar banner") }
        Spacer(Modifier.height(24.dp))
    }
}

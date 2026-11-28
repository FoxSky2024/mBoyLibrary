package app.mboy.creator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

const val BANNER_W = 1280
const val BANNER_H = 360

class BannerSpec(
    var image: Bitmap? = null, var zoom: Float = 1f, var offX: Float = 0f, var offY: Float = 0f,
    var c1: Int = Palette[17], var c2: Int = Palette[20], var title: String = "", var subtitle: String = "", var textColor: Int = Palette[3],
)

fun renderBanner(s: BannerSpec): Bitmap {
    val out = Bitmap.createBitmap(BANNER_W, BANNER_H, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val img = s.image
    if (img != null) {
        val k = maxOf(BANNER_W.toFloat() / img.width, BANNER_H.toFloat() / img.height) * s.zoom
        val w = img.width * k; val h = img.height * k
        val x = (BANNER_W - w) / 2f + s.offX * (w - BANNER_W).coerceAtLeast(0f) / 2f
        val y = (BANNER_H - h) / 2f + s.offY * (h - BANNER_H).coerceAtLeast(0f) / 2f
        c.drawBitmap(img, null, android.graphics.RectF(x, y, x + w, y + h), p)
    } else {
        p.shader = LinearGradient(0f, 0f, BANNER_W.toFloat(), BANNER_H.toFloat(), s.c1, s.c2, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, BANNER_W.toFloat(), BANNER_H.toFloat(), p)
        p.shader = null
    }
    if (s.title.isNotEmpty() || s.subtitle.isNotEmpty()) {
        // sombra suave para que el texto se lea sobre cualquier fondo
        val shade = Paint().apply { shader = LinearGradient(0f, 0f, BANNER_W * 0.7f, 0f, 0x99000000.toInt(), 0, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, BANNER_W.toFloat(), BANNER_H.toFloat(), shade)
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.textColor; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textSize = 110f; setShadowLayer(8f, 0f, 4f, 0xAA000000.toInt()) }
        c.drawText(s.title, 64f, 190f, t)
        t.textSize = 52f; t.typeface = Typeface.DEFAULT
        c.drawText(s.subtitle, 68f, 262f, t)
    }
    return out
}

@Composable
fun BannerEditor(item: Item, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val spec = remember(item.id) {
        BannerSpec().also { s -> Store.png(item).takeIf { it.exists() }?.let { s.image = android.graphics.BitmapFactory.decodeFile(it.path) } }
    }
    var version by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var sub by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val bmp = remember(version) { renderBanner(spec) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) decodeScaled(ctx, uri, 2000)?.let { spec.image = it; spec.zoom = 1f; spec.offX = 0f; spec.offY = 0f; version++ }
    }
    Screen("Banner", onBack) {
        MetaFields(item) { Store.save() }
        Card {
            Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(BANNER_W / BANNER_H.toFloat()), contentScale = ContentScale.Fit)
            Text("Se exporta a ${BANNER_W}×$BANNER_H", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ picker.launch("image/*") }) { Text("Elegir imagen") }
                if (spec.image != null) OutlinedButton({ spec.image = null; version++ }) { Text("Quitar imagen") }
            }
            if (spec.image != null) {
                Text("Zoom", color = Color.White)
                Slider(spec.zoom, { spec.zoom = it; version++ }, valueRange = 1f..3f)
                Text("Posición horizontal", color = Color.White)
                Slider(spec.offX, { spec.offX = it; version++ }, valueRange = -1f..1f)
                Text("Posición vertical", color = Color.White)
                Slider(spec.offY, { spec.offY = it; version++ }, valueRange = -1f..1f)
            } else {
                Text("Color 1", color = Color.White); ColorSwatches(spec.c1) { spec.c1 = it; version++ }
                Text("Color 2", color = Color.White); ColorSwatches(spec.c2) { spec.c2 = it; version++ }
            }
        }
        Card {
            OutlinedTextField(title, { title = it; spec.title = it; version++ }, label = { Text("Título") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(sub, { sub = it; spec.subtitle = it; version++ }, label = { Text("Subtítulo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Color del texto", color = Color.White); ColorSwatches(spec.textColor) { spec.textColor = it; version++ }
        }
        Button({ Store.savePng(item, bmp); saved = true }, Modifier.fillMaxWidth()) { Text(if (saved) "Guardado ✓" else "Guardar banner") }
        Spacer(Modifier.height(24.dp))
    }
}

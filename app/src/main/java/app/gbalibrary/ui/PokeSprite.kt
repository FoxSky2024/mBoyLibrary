package app.gbalibrary.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/** Sprites de Pokémon empaquetados en assets/pokesprites (los descarga el CI al compilar). */
object PokeSprites {
    private val cache = object : android.util.LruCache<String, ImageBitmap>(160) {}
    private val missing = HashSet<String>()

    fun load(ctx: android.content.Context, dex: Int, shiny: Boolean): ImageBitmap? {
        val path = (if (shiny) "pokesprites/shiny/" else "pokesprites/") + dex + ".png"
        cache.get(path)?.let { return it }
        if (path in missing) return null
        return try {
            ctx.assets.open(path).use { BitmapFactory.decodeStream(it) }?.asImageBitmap()?.also { cache.put(path, it) }
        } catch (e: Exception) { synchronized(missing) { missing.add(path) }; null }
    }
}

@Composable
fun PokeSprite(dex: Int, size: Dp, shiny: Boolean = false, dim: Boolean = false) {
    val ctx = LocalContext.current.applicationContext
    val bmp by produceState<ImageBitmap?>(null, dex, shiny) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PokeSprites.load(ctx, dex, shiny) }
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, null, Modifier.size(size).alpha(if (dim) 0.35f else 1f), contentScale = ContentScale.Fit, filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
        else Text("#$dex", fontSize = 9.sp, color = LocalPalette.current.dim)
    }
}

/** Huevo Pokémon dibujado (crema con manchas verdes), para el equipo y las cajas. */
@Composable
fun EggSprite(size: Dp) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val ew = w * 0.68f; val eh = h * 0.86f
        val left = (w - ew) / 2f; val top = (h - eh) / 2f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w / 2f, top)
            cubicTo(left + ew * 1.02f, top + eh * 0.05f, left + ew * 1.05f, top + eh * 0.98f, w / 2f, top + eh)
            cubicTo(left - ew * 0.05f, top + eh * 0.98f, left - ew * 0.02f, top + eh * 0.05f, w / 2f, top)
            close()
        }
        drawPath(path, androidx.compose.ui.graphics.Color(0xFFF6EBC8))
        drawPath(path, androidx.compose.ui.graphics.Color(0xFF8A7A4A), style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.035f))
        val spot = androidx.compose.ui.graphics.Color(0xFF6BBF59)
        drawCircle(spot, w * 0.07f, androidx.compose.ui.geometry.Offset(w * 0.42f, h * 0.32f))
        drawCircle(spot, w * 0.09f, androidx.compose.ui.geometry.Offset(w * 0.60f, h * 0.50f))
        drawCircle(spot, w * 0.06f, androidx.compose.ui.geometry.Offset(w * 0.40f, h * 0.62f))
        drawCircle(spot, w * 0.05f, androidx.compose.ui.geometry.Offset(w * 0.56f, h * 0.76f))
    }
}

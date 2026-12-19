package app.gbalibrary.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.res.imageResource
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

/** Huevo Pokémon (sprite pixel art), para el equipo y las cajas. */
@Composable
fun EggSprite(size: Dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Image(
            ImageBitmap.imageResource(app.gbalibrary.R.drawable.egg), null, Modifier.size(size * 0.62f),
            contentScale = ContentScale.Fit, filterQuality = androidx.compose.ui.graphics.FilterQuality.None,
        )
    }
}

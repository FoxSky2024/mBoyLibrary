package app.gbalibrary.ui

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.gbalibrary.data.Profile
import app.gbalibrary.savedata.Species
import java.io.File
import java.net.URL

/** Sprites animados oficiales del juego (Pokémon Blanco/Negro, de PokeAPI). Se bajan una vez y quedan guardados en el teléfono. */
object PokeAnim {
    private const val BASE = "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/versions/generation-v/black-white/animated/"

    fun file(ctx: android.content.Context, dex: Int): File? {
        val dir = File(ctx.filesDir, "anim").apply { mkdirs() }
        val f = File(dir, "$dex.gif")
        if (f.exists() && f.length() > 0) return f
        return try {
            val c = URL("$BASE$dex.gif").openConnection().apply { connectTimeout = 8000; readTimeout = 12000 }
            val tmp = File(dir, "$dex.tmp")
            c.getInputStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            if (tmp.length() > 0 && tmp.renameTo(f)) f else { tmp.delete(); null }
        } catch (e: Exception) { null }
    }
}

/** Sprite animado (GIF oficial) del Pokémon; si no hay internet o el teléfono es antiguo, el sprite fijo. */
@Composable
fun AnimatedPokeSprite(dex: Int, size: Dp) {
    val ctx = LocalContext.current.applicationContext
    val f by produceState<File?>(null, dex) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PokeAnim.file(ctx, dex) } }
    val file = f
    if (file != null && Build.VERSION.SDK_INT >= 28) {
        AndroidView(
            factory = { c -> ImageView(c).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
            update = { v ->
                try {
                    val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file))
                    d.isFilterBitmap = false
                    v.setImageDrawable(d)
                    if (d is AnimatedImageDrawable) { d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE; d.start() }
                } catch (e: Exception) { }
            },
            modifier = Modifier.size(size),
        )
    } else PokeSprite(dex, size)
}

@Composable
fun FavPokeCard() {
    val p = LocalPalette.current
    val dex = Profile.favPoke.intValue
    if (dex <= 0) return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.panel).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(110.dp).clip(RoundedCornerShape(10.dp)).background(p.card), contentAlignment = Alignment.Center) { AnimatedPokeSprite(dex, 100.dp) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("POKÉMON FAVORITO", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(Species.name(dex), color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text("#${dex.toString().padStart(3, '0')}", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun FavPokePicker() {
    val p = LocalPalette.current
    var q by remember { mutableStateOf("") }
    val cur = Profile.favPoke.intValue
    val list = remember(q) {
        val s = q.trim().lowercase()
        (1..386).filter { s.isEmpty() || Species.name(it).lowercase().contains(s) || it.toString() == s }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.panel).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("POKÉMON FAVORITO", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (cur > 0) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(p.card), contentAlignment = Alignment.Center) { AnimatedPokeSprite(cur, 60.dp) }
                Column(Modifier.weight(1f)) {
                    Text(Species.name(cur), color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Quitar", color = p.accent, fontSize = 12.sp, modifier = Modifier.clickable { Profile.setFavPoke(0) }.padding(vertical = 4.dp))
                }
            } else Text("Elige uno: saldrá con su sprite animado en tu perfil.", color = p.dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(q, { q = it }, label = { Text("Buscar por nombre o número") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        LazyVerticalGrid(GridCells.Adaptive(58.dp), Modifier.heightIn(max = 260.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(list, key = { it }) { d ->
                Column(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(p.card)
                        .border(if (d == cur) 2.dp else 0.dp, if (d == cur) p.accent else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { Sfx.click(); Profile.setFavPoke(d) }.padding(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PokeSprite(d, 44.dp)
                    Text(Species.name(d), color = p.dim, fontSize = 8.sp, maxLines = 1)
                }
            }
        }
    }
}

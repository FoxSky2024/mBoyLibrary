package app.gbalibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.savedata.PokeSave
import app.gbalibrary.savedata.SaveMon
import app.gbalibrary.savedata.Species

/** Datos base de especie (estadisticas base, tipos, altura y peso) de assets/pokedata.txt; lo genera el CI desde PokeAPI. */
object PokeData {
    class Info(val stats: IntArray, val types: List<String>, val heightDm: Int, val weightHg: Int)

    private var map: Map<Int, Info>? = null

    @Synchronized
    fun get(ctx: android.content.Context, dex: Int): Info? {
        if (map == null) {
            val m = HashMap<Int, Info>()
            try {
                ctx.assets.open("pokedata.txt").bufferedReader().useLines { lines ->
                    lines.forEach { l ->
                        val f = l.split(';')
                        if (f.size >= 5) try {
                            m[f[0].toInt()] = Info(f[1].split(',').map { it.toInt() }.toIntArray(), f[2].split('/').filter { it.isNotBlank() }, f[3].toInt(), f[4].toInt())
                        } catch (e: Exception) { }
                    }
                }
            } catch (e: Exception) { }
            map = m
        }
        return map!![dex]
    }

    val TYPE_ES = mapOf(
        "normal" to "Normal", "fire" to "Fuego", "water" to "Agua", "electric" to "Eléctrico", "grass" to "Planta", "ice" to "Hielo",
        "fighting" to "Lucha", "poison" to "Veneno", "ground" to "Tierra", "flying" to "Volador", "psychic" to "Psíquico", "bug" to "Bicho",
        "rock" to "Roca", "ghost" to "Fantasma", "dragon" to "Dragón", "dark" to "Siniestro", "steel" to "Acero", "fairy" to "Hada",
    )
    val TYPE_COLOR = mapOf(
        "normal" to 0xFFA8A77A, "fire" to 0xFFEE8130, "water" to 0xFF6390F0, "electric" to 0xFFF7D02C, "grass" to 0xFF7AC74C, "ice" to 0xFF96D9D6,
        "fighting" to 0xFFC22E28, "poison" to 0xFFA33EA1, "ground" to 0xFFE2BF65, "flying" to 0xFFA98FF3, "psychic" to 0xFFF95587, "bug" to 0xFFA6B91A,
        "rock" to 0xFFB6A136, "ghost" to 0xFF735797, "dragon" to 0xFF6F35FC, "dark" to 0xFF705746, "steel" to 0xFFB7B7CE, "fairy" to 0xFFD685AD,
    )
}

private val STAT_NAMES = listOf("PS", "Ataque", "Defensa", "At. Esp.", "Def. Esp.", "Velocidad")

@Composable
private fun StatBars(title: String, values: IntArray, max: Int, color: Color) {
    val p = LocalPalette.current
    Text(title, color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    values.forEachIndexed { i, v ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(STAT_NAMES[i], color = p.dim, fontSize = 11.sp, modifier = Modifier.width(66.dp))
            Text(v.toString(), color = p.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
            Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(p.card)) {
                Box(Modifier.fillMaxWidth((v.toFloat() / max).coerceIn(0.02f, 1f)).height(7.dp).background(color))
            }
        }
    }
}

@Composable
private fun TypeChips(types: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        types.forEach { t ->
            Text(PokeData.TYPE_ES[t] ?: t, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(PokeData.TYPE_COLOR[t] ?: 0xFF777777)).padding(horizontal = 10.dp, vertical = 3.dp))
        }
    }
}

/** Detalle de una especie de la Pokedex (con lo que el guardado sabe de ella). */
@Composable
fun DexEntryDialog(dex: Int, s: PokeSave, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current.applicationContext
    val info = PokeData.get(ctx, dex)
    val mine = s.allMons.filter { it.dex == dex }
    val own = s.owned[dex]
    val seen = own || s.seen[dex]
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        title = { Text("#" + dex.toString().padStart(3, '0') + "  " + if (seen) Species.name(dex) else "???") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DexHeader(dex, Species.name(dex), info?.types.orEmpty(), mine.any { it.shiny }, seen, p.accent, p.text)
                if (seen) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { PokeSprite(dex, 96.dp); Text("Normal", color = p.dim, fontSize = 10.sp) }
                        if (s.gen >= 2) Column(horizontalAlignment = Alignment.CenterHorizontally) { PokeSprite(dex, 96.dp, shiny = true); Text("Shiny", color = Color(0xFFFFD54F), fontSize = 10.sp) }
                    }
                }
                Text(
                    if (own) "Capturado" + (if (mine.isNotEmpty()) " · ${mine.size} en tu partida" else "") else if (seen) "Visto, aún no capturado" else "Aún no lo has encontrado",
                    color = if (own) Color(0xFF4CD964) else p.dim, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                )
                if (mine.any { it.shiny }) Text("★ Tienes ${mine.count { it.shiny }} shiny", color = Color(0xFFFFD54F), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                if (seen && info != null) {
                    TypeChips(info.types)
                    Text("Altura ${info.heightDm / 10f} m · Peso ${info.weightHg / 10f} kg", color = p.dim, fontSize = 12.sp)
                    StatHex(info.stats, 150, -1, -1, p.accent, p.text)
                    Text("Total ${info.stats.sum()}", color = p.dim, fontSize = 11.sp)
                } else if (seen) Text("Datos de especie no incluidos en esta compilación.", color = p.dim, fontSize = 11.sp)
                mine.forEach { m ->
                    Text(
                        (m.nick.ifBlank { m.name }) + (if (m.level > 0) " · Nv${m.level}" else "") + (if (m.shiny) " ★" else "") + (if (m.nature >= 0) " · ${m.natureName}" else ""),
                        color = p.text, fontSize = 12.sp,
                    )
                }
            }
        },
    )
}

/** Detalle de un Pokemon concreto del equipo o del PC. */
@Composable
fun MonDialog(m: SaveMon, gen: Int, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current.applicationContext
    val info = if (m.egg) null else PokeData.get(ctx, m.dex)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        title = { Text(if (m.egg) "Huevo" else (m.nick.ifBlank { m.name }) + if (m.shiny) " ★" else "") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!m.egg) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { PokeSprite(m.dex, 120.dp, shiny = m.shiny) }
                if (!m.egg) {
                    Text("#" + m.dex.toString().padStart(3, '0') + " " + m.name + (if (m.level > 0) " · Nv${m.level}" else ""), color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    if (m.shiny) Text("★ Shiny", color = Color(0xFFFFD54F), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    if (m.nature >= 0) Text("Naturaleza: ${m.natureName}", color = p.text, fontSize = 12.sp)
                    info?.let { TypeChips(it.types) }
                    m.stats?.let { StatHex(it, 300, m.nature, m.hp, p.accent, p.text) }
                    if (m.stats == null) info?.let { StatHex(it.stats, 150, -1, -1, p.accent, p.text); Text("Estadísticas base de la especie", color = p.dim, fontSize = 10.sp) }
                    m.ivs?.let { StatBars("IV (0-31)", it, 31, Color(0xFF4CD964)) }
                    m.evs?.let { StatBars("EV (0-255)", it, 255, Color(0xFF64B5F6)) }
                    if (m.level == 0 && gen == 3) Text("Los Pokémon de las cajas de Gen 3 no guardan el nivel ni las estadísticas.", color = p.dim, fontSize = 10.sp)
                }
            }
        },
    )
}

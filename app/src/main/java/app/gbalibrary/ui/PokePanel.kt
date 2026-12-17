package app.gbalibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.clickable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.data.Game
import app.gbalibrary.data.Profile
import app.gbalibrary.savedata.PokeSave
import app.gbalibrary.savedata.SaveMon
import app.gbalibrary.savedata.Species

/** Panel "Pokémon" de la ficha del juego: datos leidos del guardado (solo lectura). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PokePanel(game: Game, s: PokeSave, only: Int = 0) { // only: 0 todo, 1 sin logros, 2 solo logros
    val p = LocalPalette.current
    var filter by remember { mutableIntStateOf(0) } // 0 todos, 1 capturados, 2 faltan
    var dexSel by remember { mutableIntStateOf(0) }
    var monSel by remember { mutableStateOf<SaveMon?>(null) }
    if (dexSel > 0) DexEntryDialog(dexSel, s, { dexSel = 0 })
    monSel?.let { MonDialog(it, s.gen, { monSel = null }) }

    if (only != 2) SectionCard("Entrenador") {
        Text("${s.trainer.ifBlank { "—" }} · ${s.version}", color = p.text, fontWeight = FontWeight.Bold)
        val hrs = s.playMinutes / 60
        val parts = ArrayList<String>()
        if (s.trainerId >= 0) parts.add("ID ${s.trainerId.toString().padStart(5, '0')}")
        if (s.playMinutes > 0) parts.add("${hrs} h ${s.playMinutes % 60} min de juego")
        if (parts.isNotEmpty()) Hint(parts.joinToString(" · "))
        Hint("Datos leídos del archivo de guardado. Se actualizan cuando guardas dentro del juego.")
    }

    if (only != 2) SectionCard("Pokédex") {
        val frac = s.ownedCount.toFloat() / s.dexMax
        Text("Capturados ${s.ownedCount}/${s.dexMax}  ·  Vistos ${s.seenCount}", color = p.text, fontWeight = FontWeight.Bold)
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(p.card)) {
            Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(8.dp).background(p.accent))
        }
        if (s.gen >= 2) Text("Shinys: ${s.shinies.size}", color = p.text)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppChip("Todos", filter == 0, { filter = 0 })
            AppChip("Capturados", filter == 1, { filter = 1 })
            AppChip("Faltan", filter == 2, { filter = 2 })
        }
        val shinyDex = remember(s) { s.shinies.map { it.dex }.toSet() }
        val list = (1..s.dexMax).filter { filter == 0 || (filter == 1 && s.owned[it]) || (filter == 2 && !s.owned[it]) }
        list.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { n ->
                    val own = s.owned[n]
                    val seen = own || s.seen[n]
                    val label = "#" + n.toString().padStart(3, '0') + " " + if (seen) Species.name(n) else "???"
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).clickable(enabled = seen) { dexSel = n }
                            .background(if (own) p.accent.copy(alpha = 0.18f) else p.card.copy(alpha = 0.5f)).padding(horizontal = 4.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (seen) PokeSprite(n, 34.dp, shiny = n in shinyDex, dim = !own) else Box(Modifier.size(34.dp))
                        Text(
                            label + if (n in shinyDex) " ★" else "",
                            color = if (own) p.text else p.dim, fontSize = 10.sp, maxLines = 2,
                            fontWeight = if (own) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }

    if (only != 2) SectionCard("Equipo") {
        if (s.party.isEmpty()) Hint("Sin equipo todavía.") else s.party.forEach { MonRow(it, s.gen) { monSel = it } }
    }

    if (only != 2) SectionCard("Cajas del PC") {
        val any = s.boxes.any { it.isNotEmpty() }
        if (!any) Hint("Las cajas están vacías.")
        var sel by remember { mutableIntStateOf(s.boxes.indexOfFirst { it.isNotEmpty() }.coerceAtLeast(0)) }
        if (any) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                s.boxes.forEachIndexed { i, box -> AppChip("${i + 1}" + if (box.isNotEmpty()) " (${box.size})" else "", sel == i, { sel = i }) }
            }
            val box = s.boxes.getOrNull(sel).orEmpty()
            val cols = 5
            Text("Caja ${sel + 1} · ${box.size} Pokémon", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            box.chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { m ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { monSel = m }.background(if (m.shiny) Color(0x33FFD54F) else p.card).padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (m.egg) Text("🥚", fontSize = 24.sp, modifier = Modifier.size(44.dp)) else PokeSprite(m.dex, 44.dp, shiny = m.shiny)
                            Text((if (m.egg) "Huevo" else m.name) + (if (m.shiny) " ★" else ""), color = if (m.shiny) Color(0xFFFFD54F) else p.text, fontSize = 9.sp, maxLines = 1)
                            if (m.level > 0) Text("Nv${m.level}", color = p.dim, fontSize = 9.sp)
                        }
                    }
                    repeat(cols - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }

    if (only != 1) SectionCard("Logros de este juego") {
        val defs = remember(s) { PokeAchievements.defs(s.gen) }
        val done = defs.count { Profile.pokeUnlocked.containsKey("${game.id}|${it.key}") || it.test(s) }
        Text("$done/${defs.size}", color = p.text, fontWeight = FontWeight.Bold)
        defs.forEach { a ->
            val ok = Profile.pokeUnlocked.containsKey("${game.id}|${a.key}") || a.test(s)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (ok) "✔" else "○", color = if (ok) Color(0xFF4CD964) else p.dim, fontSize = 14.sp, modifier = Modifier.size(18.dp))
                Column {
                    Text(a.name, color = if (ok) p.text else p.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(a.desc, color = p.dim, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun MonRow(m: SaveMon, gen: Int, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).background(p.card).padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!m.egg) PokeSprite(m.dex, 40.dp, shiny = m.shiny)
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            val title = if (m.egg) "Huevo" else m.nick.ifBlank { m.name }
            Text(title + if (m.shiny) " ★" else "", color = if (m.shiny) Color(0xFFFFD54F) else p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (!m.egg && m.nick.isNotBlank() && !m.nick.equals(m.name, true)) Text(m.name, color = p.dim, fontSize = 11.sp)
        }
        if (m.level > 0) Text("Nv${m.level}", color = p.dim, fontSize = 12.sp)
    }
}

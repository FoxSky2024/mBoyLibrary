package app.gbalibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.companion.Gen3
import app.gbalibrary.companion.Gen3Spec
import app.gbalibrary.companion.PartyMon
import app.gbalibrary.emu.Native
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Panel acompanante (prototipo): si el juego es un Pokemon de GBA conocido, muestra el equipo leido de la RAM
 * en vivo. Un boton pequeño lo abre y lo cierra; no toca el juego (solo lee memoria).
 */
@Composable
fun CompanionOverlay(modifier: Modifier = Modifier) {
    var spec by remember { mutableStateOf<Gen3Spec?>(null) }
    var party by remember { mutableStateOf<List<PartyMon>?>(null) }
    var open by remember { mutableStateOf(false) }
    // detecta el juego (la ROM tarda un momento en estar cargada)
    LaunchedEffect(Unit) {
        while (spec == null) {
            if (!Native.isRetro) spec = withContext(Dispatchers.Default) { try { Gen3.detect() } catch (e: Exception) { null } }
            if (spec == null) delay(1500)
        }
    }
    val sp = spec
    LaunchedEffect(sp, open) {
        if (sp == null || !open) return@LaunchedEffect
        while (true) {
            party = withContext(Dispatchers.Default) { try { Gen3.readParty(sp) } catch (e: Exception) { null } }
            delay(400)
        }
    }
    if (sp == null) return
    Box(modifier) {
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp)
                .clip(RoundedCornerShape(50)).background(Color(0x88000000))
                .clickable { open = !open }.padding(horizontal = 10.dp, vertical = 5.dp),
        ) { Text(if (open) "Equipo ✕" else "Equipo", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        if (open) {
            Column(
                Modifier.align(Alignment.CenterEnd).padding(top = 34.dp, end = 6.dp).width(190.dp).fillMaxHeight(0.86f)
                    .clip(RoundedCornerShape(14.dp)).background(Color(0xCC12121A)).verticalScroll(rememberScrollState()).padding(8.dp),
            ) {
                Text(sp.name, color = Color(0xFF9AA5B1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                val p = party
                when {
                    p == null -> Text("Esperando datos del juego…", color = Color.White, fontSize = 12.sp)
                    p.isEmpty() -> Text("Aún no tienes equipo.", color = Color.White, fontSize = 12.sp)
                    else -> p.forEach { MonCard(it); Spacer(Modifier.height(6.dp)) }
                }
            }
        }
    }
}

@Composable
private fun MonCard(m: PartyMon) {
    val frac = (m.hp.toFloat() / m.maxHp).coerceIn(0f, 1f)
    val bar = when { frac > 0.5f -> Color(0xFF4CD964); frac > 0.2f -> Color(0xFFFFCC00); else -> Color(0xFFFF3B30) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x33FFFFFF)).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val title = if (m.egg) "Huevo" else m.nick.ifBlank { m.speciesName }
            Text(title + if (m.shiny) " ★" else "", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
            if (!m.egg) Text("Nv${m.level}", color = Color(0xFFB8C0CC), fontSize = 11.sp)
        }
        if (!m.egg) {
            if (m.nick.isNotBlank() && !m.nick.equals(m.speciesName, true)) Text(m.speciesName, color = Color(0xFF9AA5B1), fontSize = 10.sp)
            Spacer(Modifier.height(3.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x55000000))) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(bar))
            }
            Row {
                Text("${m.hp}/${m.maxHp}", color = Color(0xFFB8C0CC), fontSize = 10.sp, modifier = Modifier.weight(1f))
                if (m.statusLabel.isNotEmpty()) Text(m.statusLabel, color = Color(0xFFFFCC00), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

package app.gbalibrary.ui

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.data.DataDir
import app.gbalibrary.data.Game
import app.gbalibrary.data.Settings
import app.gbalibrary.emu.LiveParty
import app.gbalibrary.savedata.PokeSave
import app.gbalibrary.savedata.PokeSaves
import app.gbalibrary.savedata.SaveMon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Acciones que la segunda pantalla puede pedirle al emulador. */
class DockActions(val quickSave: () -> Unit, val quickLoad: () -> Unit, val screenshot: () -> Unit, val menu: () -> Unit)

private const val T_HOME = 0
private const val T_DEX = 1
private const val T_ACH = 2
private const val T_SET = 3

/**
 * Segunda pantalla tactil bajo el juego (modo vertical), como PokeDaisy: equipo en vivo, Pokedex y cajas,
 * logros y ajustes del emulador. Se puede personalizar (alto, transparencia y pestanas) desde su pestana de ajustes.
 */
@Composable
fun GameDock(game: Game, actions: DockActions, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(T_HOME) }
    val isPoke = game.title.contains("pok", ignoreCase = true)

    val pokeSave by produceState<PokeSave?>(null, game.id) {
        val f = File(DataDir.saves(ctx), "${game.id}.sav")
        var last = -1L
        while (true) {
            val m = if (f.exists()) f.lastModified() else 0L
            if (m != last) { last = m; value = withContext(Dispatchers.IO) { PokeSaves.read(f) } }
            delay(3000)
        }
    }
    val live = remember(game.id) { LiveParty() }
    var liveParty by remember(game.id) { mutableStateOf<List<SaveMon>?>(null) }
    LaunchedEffect(tab, game.id) {
        if (tab != T_HOME || !isPoke) return@LaunchedEffect
        while (true) {
            liveParty = withContext(Dispatchers.Default) { try { live.read() } catch (e: Throwable) { null } }
            delay(500)
        }
    }
    var clock by remember { mutableStateOf("") }
    var battery by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        while (true) {
            clock = fmt.format(Date())
            val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val lv = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val sc = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            battery = if (lv >= 0 && sc > 0) lv * 100 / sc else -1
            delay(15000)
        }
    }

    val bits = Settings.dockTabs.intValue
    val hasData = pokeSave != null
    val tabs = buildList {
        if (bits and 1 != 0) add(T_HOME to "Inicio")
        if (bits and 2 != 0 && hasData) add(T_DEX to "Pokédex")
        if (bits and 4 != 0 && hasData) add(T_ACH to "Logros")
        add(T_SET to "Ajustes")
    }
    val current = if (tabs.any { it.first == tab }) tab else tabs.first().first

    Column(modifier.background(p.bg.copy(alpha = Settings.dockAlpha.floatValue))) {
        // barra superior: juego, reloj y bateria
        Row(
            Modifier.fillMaxWidth().background(p.card.copy(alpha = 0.9f)).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(game.title, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
            Text(clock, color = p.dim, fontSize = 12.sp)
            if (battery >= 0) Text("$battery%", color = if (battery <= 15) Color(0xFFFF5252) else p.dim, fontSize = 12.sp)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (current) {
                    T_HOME -> HomeTab(game, isPoke, liveParty ?: pokeSave?.party, liveParty != null, actions)
                    T_DEX -> pokeSave?.let { PokePanel(game, it, only = 1) }
                    T_ACH -> pokeSave?.let { PokePanel(game, it, only = 2) }
                    else -> DockSettings(actions)
                }
            }
        }
        // pestanas
        Row(Modifier.fillMaxWidth().background(p.card.copy(alpha = 0.95f)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.forEach { (id, label) ->
                val sel = id == current
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (sel) p.accent else Color.Transparent)
                        .clickable { tab = id }.padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = if (sel) Color.White else p.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun HomeTab(game: Game, isPoke: Boolean, party: List<SaveMon>?, isLive: Boolean, actions: DockActions) {
    val p = LocalPalette.current
    if (isPoke) {
        if (party == null) Text("Leyendo el equipo del juego…", color = p.dim, fontSize = 12.sp)
        else if (party.isEmpty()) Text("Aún no tienes equipo. Aparecerá aquí en cuanto consigas tu primer Pokémon.", color = p.dim, fontSize = 12.sp)
        else {
            party.forEach { PartyRow(it) }
            if (!isLive) Text("Datos del último guardado dentro del juego.", color = p.dim, fontSize = 10.sp)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DockButton("Guardar", Modifier.weight(1f), actions.quickSave)
        DockButton("Cargar", Modifier.weight(1f), actions.quickLoad)
        DockButton("Captura", Modifier.weight(1f), actions.screenshot)
        DockButton("Menú", Modifier.weight(1f), actions.menu)
    }
    Text("Tiempo jugado: ${formatPlayTime(game.playSeconds)}", color = p.dim, fontSize = 11.sp)
}

@Composable
private fun DockButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(p.card).clickable(onClick = onClick).padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
        Text(label, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun PartyRow(m: SaveMon) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.card.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (m.egg) Text("🥚", fontSize = 22.sp, modifier = Modifier.width(40.dp)) else PokeSprite(m.dex, 40.dp, shiny = m.shiny)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text((if (m.egg) "Huevo" else m.nick.ifBlank { m.name }) + if (m.shiny) " ★" else "", color = if (m.shiny) Color(0xFFFFD54F) else p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (m.level > 0) Text("Nv${m.level}", color = p.dim, fontSize = 11.sp)
                val st = statusLabel(m.status)
                if (st.isNotEmpty()) Text(st, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF8E24AA)).padding(horizontal = 4.dp, vertical = 1.dp))
            }
            val max = m.stats?.getOrNull(0) ?: 0
            if (m.hp >= 0 && max > 0) {
                val f = (m.hp.toFloat() / max).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33000000))) {
                    Box(Modifier.fillMaxWidth(f).height(6.dp).background(if (f > 0.5f) Color(0xFF4CD964) else if (f > 0.2f) Color(0xFFFFC107) else Color(0xFFFF5252)))
                }
                Text("${m.hp}/$max", color = p.dim, fontSize = 10.sp)
            }
        }
    }
}

private fun statusLabel(s: Int): String = when {
    s and 7 != 0 -> "DOR"
    s and 0x88 != 0 -> "VEN"
    s and 0x10 != 0 -> "QUE"
    s and 0x20 != 0 -> "CON"
    s and 0x40 != 0 -> "PAR"
    else -> ""
}

@Composable
private fun DockSettings(actions: DockActions) {
    val p = LocalPalette.current
    Text("EMULADOR", color = p.dim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    Text("Filtro de vídeo", color = p.text, fontSize = 12.sp)
    ChipRow(listOf("Píxeles", "Suave", "CRT", "Terminal"), Settings.filter.intValue.coerceIn(0, 3)) { Settings.setFilter(it) }
    Text("Escala", color = p.text, fontSize = 12.sp)
    ChipRow(listOf("Ajustar", "Entera", "Estirar", "Llenar"), Settings.scale.intValue.coerceIn(0, 3)) { Settings.setScale(it) }
    SliderRow("Brillo", Settings.brightness.floatValue, 0.4f..1.4f, "${(Settings.brightness.floatValue * 100).toInt()}%", onChange = { Settings.setBrightness(it) })
    SliderRow("Volumen", Settings.volume.intValue.toFloat(), 0f..100f, "${Settings.volume.intValue}%", onChange = { Settings.setVolume(it.toInt()) })
    ToggleRow("Silenciar", Settings.muted.value) { Settings.setMuted(it) }
    Text("Velocidad del avance rápido", color = p.text, fontSize = 12.sp)
    ChipRow(listOf("x2", "x3", "x4"), (Settings.ffSpeed.intValue - 2).coerceIn(0, 2)) { Settings.setFfSpeed(it + 2) }
    ToggleRow("Mostrar FPS", Settings.showFps.value) { Settings.setShowFps(it) }
    SliderRow("Opacidad de los botones", Settings.padOpacity.floatValue, 0.1f..1f, "${(Settings.padOpacity.floatValue * 100).toInt()}%", onChange = { Settings.setPadOpacity(it) })

    Text("ESTA PANTALLA", color = p.dim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    SliderRow("Altura", Settings.dockHeight.floatValue, 0.18f..0.45f, "${(Settings.dockHeight.floatValue * 100).toInt()}%", onChange = { Settings.setDockHeight(it) })
    SliderRow("Transparencia", Settings.dockAlpha.floatValue, 0.3f..1f, "${(Settings.dockAlpha.floatValue * 100).toInt()}%", onChange = { Settings.setDockAlpha(it) })
    val bits = Settings.dockTabs.intValue
    ToggleRow("Pestaña Inicio", bits and 1 != 0) { Settings.setDockTabs(if (it) bits or 1 else bits and 1.inv()) }
    ToggleRow("Pestaña Pokédex", bits and 2 != 0) { Settings.setDockTabs(if (it) bits or 2 else bits and 2.inv()) }
    ToggleRow("Pestaña Logros", bits and 4 != 0) { Settings.setDockTabs(if (it) bits or 4 else bits and 4.inv()) }
    ToggleRow("Mostrar esta pantalla", true) { Settings.setDockOn(it) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DockButton("Menú completo", Modifier.weight(1f), actions.menu)
    }
}

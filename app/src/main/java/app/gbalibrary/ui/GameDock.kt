@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.gbalibrary.ui

import androidx.compose.animation.core.animateFloat
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.data.DataDir
import app.gbalibrary.data.Game
import app.gbalibrary.data.Profile
import app.gbalibrary.data.Settings
import app.gbalibrary.emu.LiveParty
import app.gbalibrary.savedata.PokeSave
import app.gbalibrary.savedata.PokeSaves
import app.gbalibrary.savedata.SaveMon
import app.gbalibrary.savedata.Species
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Acciones que la segunda pantalla puede pedirle al emulador. */
class DockActions(val quickSave: () -> Unit, val quickLoad: () -> Unit, val screenshot: () -> Unit, val menu: () -> Unit, val pickBg: () -> Unit, val saveMap: () -> Unit = {}, val pickVideo: () -> Unit = {}, val pickSongImage: () -> Unit = {})

/** Sube cuando el emulador guarda una captura del mapa de la region. */
object DockMap { val stamp = mutableIntStateOf(0) }

private const val T_HOME = 0
private const val T_DEX = 1
private const val T_BOX = 2
private const val T_ZONES = 3
private const val T_ACH = 4
private const val T_SET = 5
private const val T_MUSIC = 6
private const val T_MAP = 7
private const val T_VIDEO = 8

/**
 * Segunda pantalla tactil bajo el juego (modo vertical), al estilo PokeDaisy: cada pestana es una sola pantalla con el
 * Pokemon (o la lista) a la izquierda y la informacion a la derecha. Fuente, colores, fondo, altura y pestanas son configurables.
 */
@Composable
fun GameDock(game: Game, actions: DockActions, modifier: Modifier = Modifier) {
    DockThemed { DockBody(game, actions, modifier) }
}

@Composable
private fun DockBody(game: Game, actions: DockActions, modifier: Modifier) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(T_HOME) }
    var pinnedSlug by remember { mutableStateOf<String?>(null) }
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
    LaunchedEffect(game.id) { app.gbalibrary.emu.RegionMapRom.prefetch(ctx) }
    val live = remember(game.id) { LiveParty() }
    var liveParty by remember(game.id) { mutableStateOf<List<SaveMon>?>(null) }
    LaunchedEffect(tab, game.id) {
        if (tab != T_HOME || !isPoke) return@LaunchedEffect
        while (true) {
            liveParty = withContext(Dispatchers.Default) { try { live.read() } catch (e: Throwable) { null } }
            delay(500)
        }
    }
    var zone by remember(game.id) { mutableStateOf<LiveParty.Place?>(null) }
    LaunchedEffect(game.id) {
        if (!isPoke) return@LaunchedEffect
        while (true) {
            zone = withContext(Dispatchers.Default) { try { live.place() } catch (e: Throwable) { null } }
            delay(800)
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
    val version = remember(game.id) { Encounters.versionOf(game) }
    val hasEnc = remember { Encounters.available(ctx) }
    val zoneSlug = zone?.let { Encounters.locationOf(ctx.applicationContext, it.section) }
    val zoneLabel = zone?.let { if (zoneSlug != null) Encounters.pretty(zoneSlug) else "Sección ${it.section}" }

    val bits = Settings.dockTabs.intValue
    val portraitNow = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
    LaunchedEffect(Pip.kind.intValue) { if (Pip.kind.intValue == Pip.VIDEO && portraitNow) tab = T_VIDEO }
    val hasData = pokeSave != null
    val tabs = buildList {
        if (bits and 1 != 0) add(T_HOME to "Inicio")
        if (bits and 2 != 0 && hasData) add(T_DEX to "Pokédex")
        if (bits and 16 != 0 && hasData) add(T_BOX to "Cajas")
        if (bits and 32 != 0 && version != null && hasEnc) add(T_ZONES to "Zonas")
        if (bits and 4 != 0 && hasData) add(T_ACH to "Logros")
        if (bits and 128 != 0 && isPoke) add(T_MAP to "Mapa")
        if (bits and 64 != 0) add(T_MUSIC to "Música")
        if (bits and 256 != 0 && portraitNow) add(T_VIDEO to "Video")
        add(T_SET to "Ajustes")
    }
    val current = if (tabs.any { it.first == tab }) tab else tabs.first().first

    // imagen de fondo opcional
    val bgImage by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, Settings.dockBgStamp.intValue, Settings.dockBgImage.value) {
        value = if (!Settings.dockBgImage.value) null else withContext(Dispatchers.IO) {
            try { android.graphics.BitmapFactory.decodeFile(File(ctx.filesDir, "dock_bg.jpg").path)?.asImageBitmap() } catch (e: Throwable) { null }
        }
    }

    Box(modifier.background(p.bg)) {
        bgImage?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.matchParentSize().background(p.bg.copy(alpha = if (bgImage != null) 1f - Settings.dockAlpha.floatValue else 0f)))
        Column(Modifier.fillMaxSize()) {
            // barra superior: juego, reloj y bateria
            Row(
                Modifier.fillMaxWidth().background(p.card.copy(alpha = Settings.dockAlpha.floatValue)).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(game.title, color = p.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (zoneLabel != null) Text("📍 $zoneLabel", color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(clock, color = p.dim, fontSize = 11.sp)
                if (battery >= 0) BatteryBadge(battery)
            }
            Row(Modifier.weight(1f).fillMaxWidth()) {
                // categorias en vertical, a la izquierda
                Column(
                    Modifier.width(58.dp).fillMaxHeight().background(p.card.copy(alpha = 0.95f)).verticalScroll(rememberScrollState()).padding(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    tabs.forEach { (id, label) ->
                        val sel = id == current
                        Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (sel) p.accent else Color.Transparent)
                                .clickable { tab = id }.padding(vertical = 7.dp, horizontal = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (sel) p.onAccent else p.dim, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                val ps = pokeSave
                when (current) {
                    T_HOME -> HomeTab(game, isPoke, liveParty ?: ps?.party, liveParty != null, ps?.gen ?: 0, actions)
                    T_DEX -> ps?.let { DexTab(it, version) }
                    T_BOX -> ps?.let { BoxTab(it) }
                    T_ZONES -> ZonesTab(ps, version!!, pinnedSlug ?: zoneSlug, pinnedSlug?.let { Encounters.pretty(it) } ?: zoneLabel) { pinnedSlug = null }
                    T_MAP -> MapTab(game, actions, zone?.section) { slug -> pinnedSlug = slug; tab = T_ZONES }
                    T_MUSIC -> MusicTab(actions)
                    T_VIDEO -> VideoTab(actions)
                    T_ACH -> ps?.let { AchTab(game, it) }
                    else -> SettingsTab(actions)
                }
            }
            }
        }
    }
}

/** Icono de bateria con nivel y porcentaje. */
@Composable
private fun BatteryBadge(level: Int) {
    val p = LocalPalette.current
    val col = if (level <= 15) Color(0xFFFF5252) else p.dim
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        androidx.compose.foundation.Canvas(Modifier.size(width = 18.dp, height = 9.dp)) {
            val w = size.width - 2.5f; val h = size.height
            drawRoundRect(col, androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(2.5f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4f))
            drawRect(col, androidx.compose.ui.geometry.Offset(w, h * 0.3f), androidx.compose.ui.geometry.Size(2.5f, h * 0.4f))
            drawRoundRect(col, androidx.compose.ui.geometry.Offset(2.2f, 2.2f), androidx.compose.ui.geometry.Size((w - 4.4f) * level.coerceIn(0, 100) / 100f, h - 4.4f), androidx.compose.ui.geometry.CornerRadius(1f))
        }
        Text("$level%", color = col, fontSize = 10.sp)
    }
}

// ---------- piezas comunes ----------

@Composable
private fun Panel(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).background(p.card.copy(alpha = Settings.dockAlpha.floatValue * 0.6f))
            .border(1.dp, p.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(5.dp),
        content = content,
    )
}

@Composable
private fun TwoPane(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit, leftWeight: Float = 0.45f) {
    Row(Modifier.fillMaxSize().padding(horizontal = 2.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Panel(Modifier.weight(leftWeight).fillMaxHeight(), left)
        Panel(Modifier.weight(1f - leftWeight).fillMaxHeight(), right)
    }
}

@Composable
private fun MiniChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(
        label, color = if (selected) p.onAccent else p.text, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) p.accent else p.card).clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
private fun MiniButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(modifier.clip(RoundedCornerShape(7.dp)).background(p.accent.copy(alpha = 0.25f)).clickable(onClick = onClick).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Text(label, color = p.text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun Dim(text: String) { Text(text, color = LocalPalette.current.dim, fontSize = 10.sp) }

@Composable
private fun Types(types: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        types.forEach { t ->
            Text(PokeData.TYPE_ES[t] ?: t, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(PokeData.TYPE_COLOR[t] ?: 0xFF777777)).padding(horizontal = 6.dp, vertical = 1.dp))
        }
    }
}

private val STAT_SHORT = listOf("PS", "Ata", "Def", "AtE", "DeE", "Vel")

@Composable
private fun Stat(label: String, v: Int, max: Int, color: Color) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = p.dim, fontSize = 9.sp, modifier = Modifier.width(22.dp))
        Text(v.toString(), color = p.text, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
        Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33000000))) {
            Box(Modifier.fillMaxWidth((v.toFloat() / max).coerceIn(0.02f, 1f)).height(5.dp).background(color))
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

/** Informacion de un Pokemon concreto: sprite a la izquierda, datos a la derecha, estadisticas debajo. */
@Composable
private fun MonInfo(m: SaveMon, gen: Int) {
    val p = LocalPalette.current
    val ctx = LocalContext.current.applicationContext
    val info = if (m.egg) null else PokeData.get(ctx, m.dex)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (m.egg) EggSprite(64.dp) else PokeSprite(m.dex, 64.dp, shiny = m.shiny)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text((if (m.egg) "Huevo" else m.nick.ifBlank { m.name }) + if (m.shiny) " ★" else "", color = if (m.shiny) Color(0xFFFFD54F) else p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (!m.egg) Dim("#" + m.dex.toString().padStart(3, '0') + " " + m.name)
                info?.let { Types(it.types) }
                Dim((if (m.level > 0) "Nv ${m.level}" else "") + (if (m.nature >= 0) (if (m.level > 0) " · " else "") + m.natureName else ""))
                val st = statusLabel(m.status)
                if (st.isNotEmpty()) Text(st, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF8E24AA)).padding(horizontal = 4.dp))
            }
        }
        if (!m.egg) {
            val vals = m.stats ?: info?.stats
            if (vals != null) {
                StatHex(vals, if (m.stats != null) 300 else 150, m.nature, m.hp, p.accent, p.text)
                if (m.stats == null) Dim("Estadísticas base de la especie")
            }
            m.ivs?.let { Dim("IV  " + it.joinToString("/")) }
            m.evs?.let { Dim("EV  " + it.joinToString("/")) }
            if (m.level == 0 && gen == 3) Dim("Las cajas de Gen 3 no guardan nivel.")
        }
    }
}

// ---------- pestanas ----------

@Composable
private fun HomeTab(game: Game, isPoke: Boolean, party: List<SaveMon>?, isLive: Boolean, gen: Int, actions: DockActions) {
    val p = LocalPalette.current
    var sel by remember { mutableIntStateOf(0) }
    val actionsRow: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MiniButton("Guardar", Modifier.weight(1f), actions.quickSave)
            MiniButton("Cargar", Modifier.weight(1f), actions.quickLoad)
            MiniButton("Captura", Modifier.weight(1f), actions.screenshot)
            MiniButton("Menú", Modifier.weight(1f), actions.menu)
        }
    }
    if (!isPoke) {
        TwoPane(
            left = {
                Text(game.title, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 3)
                Dim("Tiempo jugado: ${formatPlayTime(game.playSeconds)}")
            },
            right = {
                Dim("ZOOM")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(1f, 1.5f, 2f, 3f).forEach { z -> MiniChip("x$z".replace(".0", ""), Settings.zoom.floatValue == z) { Settings.setZoom(z) } }
                }
                Spacer(Modifier.weight(1f))
                actionsRow()
            },
        )
        return
    }
    TwoPane(
        left = {
            if (party == null) Dim("Leyendo el equipo del juego…")
            else if (party.isEmpty()) Dim("Aún no tienes equipo. Aparecerá aquí con tu primer Pokémon.")
            else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                party.forEachIndexed { i, m ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (i == sel.coerceIn(0, party.size - 1)) p.accent.copy(alpha = 0.3f) else Color.Transparent)
                            .clickable { sel = i }.padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (m.egg) EggSprite(30.dp) else PokeSprite(m.dex, 30.dp, shiny = m.shiny)
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text((if (m.egg) "Huevo" else m.nick.ifBlank { m.name }) + if (m.shiny) "★" else "", color = if (m.shiny) Color(0xFFFFD54F) else p.text, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                if (m.level > 0) Text("${m.level}", color = p.dim, fontSize = 9.sp)
                            }
                            val max = m.stats?.getOrNull(0) ?: 0
                            if (m.hp >= 0 && max > 0) {
                                val f = (m.hp.toFloat() / max).coerceIn(0f, 1f)
                                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33000000))) {
                                    Box(Modifier.fillMaxWidth(f).height(4.dp).background(if (f > 0.5f) Color(0xFF4CD964) else if (f > 0.2f) Color(0xFFFFC107) else Color(0xFFFF5252)))
                                }
                            }
                        }
                    }
                }
            }
        },
        right = {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!party.isNullOrEmpty()) MonInfo(party[sel.coerceIn(0, party.size - 1)], gen) else Dim("Sin Pokémon seleccionado")
            }
            if (party != null && !isLive && party.isNotEmpty()) Dim("Datos del último guardado dentro del juego.")
            actionsRow()
        },
        leftWeight = 0.42f,
    )
}

@Composable
private fun DexTab(s: PokeSave, version: String?) {
    val p = LocalPalette.current
    val ctx = LocalContext.current.applicationContext
    var sel by remember { mutableIntStateOf(1) }
    val shinyDex = remember(s) { s.allMons.filter { it.shiny }.map { it.dex }.toSet() }
    TwoPane(
        left = {
            Dim("${s.ownedCount} capturados · ${s.seenCount} vistos de ${s.dexMax}")
            LazyVerticalGrid(GridCells.Adaptive(38.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items((1..s.dexMax).toList()) { n ->
                    val own = s.owned[n]; val seen = own || s.seen[n]
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(6.dp)).background(if (n == sel) p.accent.copy(alpha = 0.35f) else Color(0x22000000))
                            .clickable { sel = n },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (seen) PokeSprite(n, 34.dp, shiny = n in shinyDex, dim = !own) else Text("$n", color = p.dim.copy(alpha = 0.6f), fontSize = 8.sp)
                    }
                }
            }
        },
        right = {
            val own = s.owned[sel]; val seen = own || s.seen[sel]
            val info = PokeData.get(ctx, sel)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                DexHeader(sel, Species.name(sel), info?.types.orEmpty(), sel in shinyDex, seen, p.accent, p.text)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (own) "Capturado" else if (seen) "Visto" else "No encontrado", color = if (own) Color(0xFF4CD964) else p.dim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    if (seen) info?.let { Dim("${it.heightDm / 10f} m · ${it.weightHg / 10f} kg") }
                }
                if (sel in shinyDex) Text("★ Shiny en tu partida", color = Color(0xFFFFD54F), fontSize = 10.sp)
                if (seen) info?.let { i -> StatHex(i.stats, 150, -1, -1, p.accent, p.text); Dim("Total ${i.stats.sum()} (base)") }
                if (version != null) {
                    val enc = remember(sel, version) { Encounters.forSpecies(ctx, sel, version) }
                    Text("Dónde encontrarlo", color = p.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    if (enc.isEmpty()) Dim("Sin encuentros salvajes (evolución, regalo, intercambio o evento).")
                    enc.take(8).forEach { e ->
                        Dim(Encounters.pretty(e.area) + " · " + Encounters.methodEs(e.method) + " · Nv ${e.minL}" + (if (e.maxL != e.minL) "-${e.maxL}" else "") + " · ${e.chance}% " + Encounters.rarity(e.chance))
                    }
                    if (enc.size > 8) Dim("…y ${enc.size - 8} zonas más (pestaña Zonas)")
                }
            }
        },
        leftWeight = 0.42f,
    )
}

@Composable
private fun BoxTab(s: PokeSave) {
    val p = LocalPalette.current
    var bx by remember { mutableIntStateOf(s.boxes.indexOfFirst { it.isNotEmpty() }.coerceAtLeast(0)) }
    var sel by remember { mutableIntStateOf(0) }
    val box = s.boxes.getOrNull(bx).orEmpty()
    TwoPane(
        left = {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                s.boxes.forEachIndexed { i, b -> MiniChip("${i + 1}" + if (b.isNotEmpty()) "·${b.size}" else "", bx == i) { bx = i; sel = 0 } }
            }
            Spacer(Modifier.height(4.dp))
            if (box.isEmpty()) Dim("Caja vacía")
            LazyVerticalGrid(GridCells.Fixed(5), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(box.indices.toList()) { i ->
                    val m = box[i]
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(6.dp))
                            .background(if (i == sel) p.accent.copy(alpha = 0.35f) else if (m.shiny) Color(0x33FFD54F) else Color(0x22000000)).clickable { sel = i },
                        contentAlignment = Alignment.Center,
                    ) { if (m.egg) EggSprite(36.dp) else PokeSprite(m.dex, 36.dp, shiny = m.shiny) }
                }
            }
        },
        right = {
            if (box.isEmpty()) Dim("Elige una caja con Pokémon.") else MonInfo(box[sel.coerceIn(0, box.size - 1)], s.gen)
        },
        leftWeight = 0.5f,
    )
}

private class ZRow(val head: String?, val e: Encounters.Enc?, val pct: Int)

@Composable
private fun ZonesTab(s: PokeSave?, version: String, zoneSlug: String?, zoneLabel: String?, onBackToMine: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current.applicationContext
    val all = remember(version) { Encounters.areas(ctx, version) }
    // si se conoce la zona actual, solo se muestra esa (con sus pisos/salas si las tiene)
    val here = remember(all, zoneSlug) { if (zoneSlug == null) null else all.filter { it.first == "$zoneSlug-area" || it.first.startsWith("$zoneSlug-") } }
    val areas = here ?: all
    var sel by remember { mutableIntStateOf(0) }
    LaunchedEffect(zoneSlug) { sel = 0 }
    val cur = areas.getOrNull(sel.coerceIn(0, (areas.size - 1).coerceAtLeast(0)))
    val rows = remember(cur) {
        val out = ArrayList<ZRow>()
        cur?.second.orEmpty().groupBy { it.method }.toSortedMap().forEach { (m, l) ->
            val total = l.sumOf { it.chance }.coerceAtLeast(1)
            out.add(ZRow(Encounters.methodEs(m), null, 0))
            l.sortedByDescending { it.chance }.forEach { e -> out.add(ZRow(null, e, if (total > 100) (e.chance * 100f / total).let { v -> if (v < 1f) 1 else v.toInt() } else e.chance)) }
        }
        out
    }
    TwoPane(
        left = {
            if (zoneLabel != null) Text("📍 $zoneLabel", color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2, modifier = Modifier.clickable { onBackToMine() })
            else Dim("Zonas de ${version.replaceFirstChar { it.uppercase() }}")
            if (here != null && here.isEmpty()) Dim("Aquí no hay Pokémon salvajes.")
            if (here == null || here.size > 1) {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(areas) { i, a ->
                        Text(Encounters.pretty(a.first), color = if (i == sel) p.onAccent else p.text, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (i == sel) p.accent else Color.Transparent).clickable { sel = i }.padding(horizontal = 6.dp, vertical = 4.dp))
                    }
                }
            }
        },
        right = {
            if (rows.isEmpty() && !(here != null && here.isEmpty())) Dim("Sin datos de esta zona.")
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items2(rows) { r ->
                    val e = r.e
                    if (e == null) Text(r.head ?: "", color = p.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 3.dp))
                    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        PokeSprite(e.dex, 30.dp)
                        Column(Modifier.weight(1f)) {
                            val got = s?.owned?.getOrNull(e.dex) == true
                            Text(Species.name(e.dex) + if (got) " ✓" else "", color = if (got) Color(0xFF4CD964) else p.text, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Dim("Nv ${e.minL}" + (if (e.maxL != e.minL) "-${e.maxL}" else ""))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${r.pct}%", color = p.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Dim(Encounters.rarity(r.pct))
                        }
                    }
                }
            }
        },
        leftWeight = if (here != null && here.size <= 1) 0.3f else 0.38f,
    )
}

/** Barra fina (tiempo, volumen): linea de 3 dp con un punto pequeno. */
@Composable
private fun ThinBar(value: Float, modifier: Modifier = Modifier, onChange: (Float) -> Unit, onDone: () -> Unit = {}) {
    val p = LocalPalette.current
    var w by remember { mutableFloatStateOf(1f) }
    Box(
        modifier.height(16.dp).onSizeChanged { w = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) { detectTapGestures { o -> onChange((o.x / w).coerceIn(0f, 1f)); onDone() } }
            .pointerInput(Unit) { detectHorizontalDragGestures(onDragEnd = { onDone() }, onDragCancel = { onDone() }) { c, _ -> onChange((c.position.x / w).coerceIn(0f, 1f)) } },
        contentAlignment = Alignment.CenterStart,
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val cy = size.height / 2f; val v = value.coerceIn(0f, 1f)
            drawLine(p.dim.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(0f, cy), androidx.compose.ui.geometry.Offset(size.width, cy), strokeWidth = 2.5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(p.accent, androidx.compose.ui.geometry.Offset(0f, cy), androidx.compose.ui.geometry.Offset(size.width * v, cy), strokeWidth = 2.5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(p.accent, 4.5f, androidx.compose.ui.geometry.Offset((size.width * v).coerceIn(4.5f, size.width - 4.5f), cy))
        }
    }
}

@Composable
private fun MusicTab(actions: DockActions) {
    val p = LocalPalette.current
    val ctx = LocalContext.current.applicationContext
    var pos by remember { mutableIntStateOf(0) }
    var dur by remember { mutableIntStateOf(0) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var showList by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { pos = Music.positionMs(); dur = Music.durationMs(); delay(400) } }
    val art = Music.art.value
    val playing = Music.playing.value
    fun fmt(ms: Int) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
    var swipe by remember { mutableFloatStateOf(0f) }
    var discAng by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        var last = 0L
        while (playing) {
            androidx.compose.runtime.withFrameNanos { n ->
                if (last != 0L) discAng = (discAng + (n - last) / 1_000_000f * 0.1125f) % 360f
                last = n
            }
        }
    }
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(p.card.copy(alpha = 0.55f))
            .pointerInput(Unit) {
                // deslizar a la izquierda abre la lista (a la derecha), a la derecha la cierra
                detectHorizontalDragGestures(onDragStart = { swipe = 0f }, onDragEnd = { if (swipe < -50f) showList = true else if (swipe > 50f) showList = false }, onDragCancel = { }) { _, d -> swipe += d }
            },
    ) {
        // portada a la izquierda que se desvanece de verdad (mascara alfa) hasta desaparecer hacia la derecha
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(0.9f).clickable { showList = !showList }
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Black, 0.30f to Color.Black.copy(alpha = 0.75f), 0.75f to Color.Black.copy(alpha = 0.12f), 1f to Color.Transparent),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                },
        ) {
            if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.CenterStart)
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.MusicNote, null, tint = p.accent, modifier = Modifier.padding(start = 24.dp).size(48.dp))
            }
        }
        // disco giratorio abajo a la izquierda: gira mientras suena y al tocarlo pausa / reanuda
        Box(
            Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 8.dp).size(76.dp)
                .graphicsLayer { alpha = if (playing) 1f else 0.65f }
                .clip(androidx.compose.foundation.shape.CircleShape).clickable { Music.toggle(ctx) },
        ) { Disc(size = 76, angle = discAng) }
        Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.62f).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MiniChip("Reproductor", !showList) { showList = false }
                MiniChip("Lista (${Music.trackCount()})", showList) { showList = true }
                MiniChip("Portada", false) { actions.pickSongImage() }
            }
            Spacer(Modifier.height(4.dp))
            if (showList) {
                val titles = remember(Music.title.value) { Music.queueTitles(300) }
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    itemsIndexed(titles) { i, t ->
                        Text(t.ifBlank { "Pista ${i + 1}" }, color = if (i == 0) p.onAccent else p.text, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (i == 0) p.accent else Color.Transparent)
                                .clickable { if (i != 0) Music.change(i) }.padding(horizontal = 6.dp, vertical = 4.dp))
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
                Text(Music.title.value.ifBlank { "Sin música" }, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Dim(Music.artist.value.ifBlank { "Pulsa play para empezar" })
                Spacer(Modifier.height(4.dp))
                val frac = drag ?: if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
                ThinBar(frac, Modifier.fillMaxWidth(), onChange = { drag = it }, onDone = { drag?.let { Music.seekTo((it * dur).toInt()) }; drag = null })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Dim(fmt(pos)); Dim(fmt(dur)) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.SkipPrevious, null, tint = p.text, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(50)).clickable { Music.change(-1) }.padding(4.dp))
                    androidx.compose.material3.Icon(if (playing) androidx.compose.material.icons.Icons.Filled.Pause else androidx.compose.material.icons.Icons.Filled.PlayArrow, null, tint = p.onAccent,
                        modifier = Modifier.size(42.dp).clip(RoundedCornerShape(50)).background(p.accent).clickable { Music.toggle(ctx) }.padding(8.dp))
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.SkipNext, null, tint = p.text, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(50)).clickable { Music.change(1) }.padding(4.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Dim("Vol")
                    ThinBar(Settings.musicVolume.floatValue, Modifier.weight(1f), onChange = { Settings.setMusicVolume(it); Music.applyVolume() })
                }
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun VideoTab(actions: DockActions) {
    val p = LocalPalette.current
    val uri = Pip.ref.value
    val on = Pip.kind.intValue == Pip.VIDEO && uri.isNotEmpty()
    TwoPane(
        left = {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                if (on) key(uri) {
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { c ->
                            android.widget.VideoView(c).apply {
                                layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                                setVideoURI(android.net.Uri.parse(uri))
                                setOnPreparedListener { it.isLooping = true; start() }
                                setOnErrorListener { _, _, _ -> Pip.close(); true }
                            }
                        },
                        onRelease = { it.stopPlayback() },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else Text("Sin video", color = p.dim, fontSize = 11.sp)
            }
        },
        right = {
            Text("Video", color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Dim("Elige un video de la galería (guía, mapa, tutorial…). Se ve aquí, sin tapar el juego.")
            Spacer(Modifier.height(6.dp))
            MiniButton("Elegir video") { actions.pickVideo() }
            if (on) { Spacer(Modifier.height(4.dp)); MiniButton("Cerrar video") { Pip.close() } }
        },
        leftWeight = 0.62f,
    )
}

@Composable
private fun MapTab(game: Game, actions: DockActions, curSection: Int?, onOpenZone: (String) -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    // mapa interactivo leido de los datos del propio juego (Esmeralda, Rojo Fuego); el codigo se lee de la ROM en marcha
    var fromRom by remember(game.id) { mutableStateOf(game.title.contains("pok", ignoreCase = true)) }
    val rm by produceState<app.gbalibrary.emu.RegionMap?>(null, game.id) {
        while (true) {
            val code = withContext(Dispatchers.Default) { app.gbalibrary.emu.RegionMapRom.liveCode() }
            if (code != null) {
                if (!app.gbalibrary.emu.RegionMapRom.supported(code)) { fromRom = false; return@produceState }
                val m = withContext(Dispatchers.Default) { app.gbalibrary.emu.RegionMapRom.get(ctx.applicationContext, code) }
                if (m != null) { fromRom = true; value = m; return@produceState }
            }
            delay(1000)
        }
    }
    val file = File(ctx.filesDir, "map_${game.id.replace('/', '_')}.png")
    val img by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, DockMap.stamp.intValue) {
        value = withContext(Dispatchers.IO) { try { android.graphics.BitmapFactory.decodeFile(file.path)?.asImageBitmap() } catch (e: Throwable) { null } }
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var ox by remember { mutableFloatStateOf(0f) }
    var oy by remember { mutableFloatStateOf(0f) }
    var sel by remember { mutableStateOf<Int?>(null) }
    var box by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1, 1)) }
    val map = rm
    val blink = androidx.compose.animation.core.rememberInfiniteTransition(label = "me")
    val pulse by blink.animateFloat(initialValue = 0.4f, targetValue = 1f, animationSpec = androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(800), androidx.compose.animation.core.RepeatMode.Reverse), label = "p")
    TwoPane(
        left = {
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color.Black)
                    .onSizeChanged { box = it }
                    .pointerInput(map) { detectTransformGestures { _, pan, z, _ -> zoom = (zoom * z).coerceIn(1f, 6f); ox += pan.x; oy += pan.y } }
                    .pointerInput(map) {
                        detectTapGestures { tap ->
                            val m = map ?: return@detectTapGestures
                            val s0 = minOf(box.width.toFloat() / m.w, box.height.toFloat() / m.h)
                            val cx = box.width / 2f; val cy = box.height / 2f
                            // deshace zoom/desplazamiento y el ajuste de la imagen al recuadro
                            val lx = cx + (tap.x - cx - ox) / zoom; val ly = cy + (tap.y - cy - oy) / zoom
                            val ix = (lx - (box.width - m.w * s0) / 2f) / s0; val iy = (ly - (box.height - m.h * s0) / 2f) / s0
                            sel = m.sectionAt(ix, iy)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (map != null) {
                    val bm = remember(map) { map.bmp.asImageBitmap() }
                    Box(Modifier.fillMaxSize().graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = ox, translationY = oy)) {
                        Image(bm, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
                        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                            val s0 = minOf(size.width / map.w, size.height / map.h)
                            val offX = (size.width - map.w * s0) / 2f; val offY = (size.height - map.h * s0) / 2f
                            sel?.let { id -> map.cells(id).forEach { c ->
                                drawRect(Color.White.copy(alpha = 0.30f), androidx.compose.ui.geometry.Offset(offX + c[0] * s0, offY + c[1] * s0), androidx.compose.ui.geometry.Size(8 * s0, 8 * s0))
                                drawRect(Color.White, androidx.compose.ui.geometry.Offset(offX + c[0] * s0, offY + c[1] * s0), androidx.compose.ui.geometry.Size(8 * s0, 8 * s0), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2f * s0))
                            } }
                            curSection?.let { id -> map.cells(id).forEach { c ->
                                val cxp = offX + (c[0] + 4) * s0; val cyp = offY + (c[1] + 4) * s0
                                drawCircle(Color(0xFFFF3B5C).copy(alpha = pulse), 7f * s0, androidx.compose.ui.geometry.Offset(cxp, cyp))
                                drawCircle(Color.White, 7f * s0, androidx.compose.ui.geometry.Offset(cxp, cyp), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f * s0))
                            } }
                        }
                    }
                } else if (fromRom) Text("Leyendo el mapa del juego…", color = p.dim, fontSize = 11.sp)
                else {
                    val m = img
                    if (m != null) Image(m, null, Modifier.fillMaxSize().graphicsLayer(scaleX = zoom, scaleY = zoom, translationX = ox, translationY = oy), contentScale = ContentScale.Fit, filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
                    else Text("Sin mapa guardado", color = p.dim, fontSize = 11.sp)
                }
            }
        },
        right = {
            if (map != null) {
                val shown = sel ?: curSection
                val nm = shown?.let { map.nameOf(it) }
                Text(nm?.let { prettyPlace(it) } ?: "Toca un lugar del mapa", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                if (shown != null && shown == curSection) Text("📍 Estás aquí", color = Color(0xFFFF6B88), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                else if (curSection != null) Dim("Estás en: " + (map.nameOf(curSection)?.let { prettyPlace(it) } ?: "—"))
                val slug = shown?.let { Encounters.locationOf(ctx.applicationContext, it) }
                Spacer(Modifier.height(4.dp))
                if (slug != null) MiniButton("Pokémon de aquí") { onOpenZone(slug) }
                else if (shown != null) Dim("Sin datos de Pokémon salvajes.")
                Spacer(Modifier.height(4.dp))
                if (curSection != null) MiniButton("Mi ubicación") { sel = curSection; zoom = 1f; ox = 0f; oy = 0f }
                Spacer(Modifier.height(4.dp))
                MiniButton("Centrar") { zoom = 1f; ox = 0f; oy = 0f }
                Dim("Toca para saber qué lugar es. Pellizca para acercar.")
            } else {
                Text("Mapa de la región", color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Dim(if (fromRom) "Leyendo los datos del juego…" else "Abre en el juego el Mapa de la ciudad (objeto) o el mapa de Vuelo (Fly) y pulsa Guardar. Queda aquí para consultarlo con zoom sin abrirlo otra vez.")
                Spacer(Modifier.height(6.dp))
                if (!fromRom) MiniButton("Guardar mapa") { actions.saveMap() }
                Spacer(Modifier.height(4.dp))
                MiniButton("Centrar") { zoom = 1f; ox = 0f; oy = 0f }
                if (img != null) { Spacer(Modifier.height(4.dp)); MiniButton("Borrar") { file.delete(); DockMap.stamp.intValue++ } }
            }
        },
        leftWeight = 0.62f,
    )
}

/** "LITTLEROOT TOWN" -> "Littleroot Town". */
private fun prettyPlace(s: String): String = s.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

private fun <T> androidx.compose.foundation.lazy.LazyListScope.items2(list: List<T>, row: @Composable (T) -> Unit) {
    items(list.size) { i -> row(list[i]) }
}

@Composable
private fun AchTab(game: Game, s: PokeSave) {
    val p = LocalPalette.current
    val defs = remember(s) { PokeAchievements.defs(s.gen) }
    val earned = remember(s) { PokeAchievements.earned(s).map { it.key }.toSet() }
    TwoPane(
        left = {
            Text("${earned.size}/${defs.size}", color = p.accent, fontSize = 26.sp, fontWeight = FontWeight.Black)
            Dim("logros de este juego")
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33000000))) {
                Box(Modifier.fillMaxWidth(if (defs.isEmpty()) 0f else earned.size.toFloat() / defs.size).height(6.dp).background(p.accent))
            }
            Spacer(Modifier.height(4.dp))
            if (Profile.completeGames.containsKey(game.id)) Text("100% completado", color = Color(0xFFFFD54F), fontSize = 11.sp, fontWeight = FontWeight.Black)
        },
        right = {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items2(defs.sortedByDescending { it.key in earned }) { a ->
                    val got = a.key in earned
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (got) "✓" else "○", color = if (got) Color(0xFF4CD964) else p.dim, fontSize = 12.sp)
                        Column {
                            Text(a.name, color = if (got) p.text else p.dim, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Dim(a.desc)
                        }
                    }
                }
            }
        },
        leftWeight = 0.32f,
    )
}

@Composable
private fun ColorEdit(label: String, color: Int, onChange: (Int) -> Unit) {
    val p = LocalPalette.current
    val c = Color(color)
    val r = (c.red * 255).toInt(); val g = (c.green * 255).toInt(); val b = (c.blue * 255).toInt()
    fun make(rr: Int, gg: Int, bb: Int) = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(c).border(1.dp, p.dim, RoundedCornerShape(4.dp)))
        Text(label, color = p.text, fontSize = 10.sp, modifier = Modifier.width(44.dp))
        listOf(Color(0xFFFF5252), Color(0xFF4CD964), Color(0xFF64B5F6)).forEachIndexed { i, tint ->
            Slider(
                value = intArrayOf(r, g, b)[i].toFloat(), onValueChange = {
                    val v = it.toInt().coerceIn(0, 255)
                    onChange(when (i) { 0 -> make(v, g, b); 1 -> make(r, v, b); else -> make(r, g, v) })
                },
                valueRange = 0f..255f, modifier = Modifier.weight(1f).height(26.dp),
                colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint, inactiveTrackColor = Color(0x33000000)),
            )
        }
    }
}

@Composable
private fun Setting(label: String, value: String, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = p.text, fontSize = 10.sp)
            Text(value, color = p.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        content()
    }
}

@Composable
private fun SliderS(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val p = LocalPalette.current
    Slider(value, onChange, valueRange = range, modifier = Modifier.fillMaxWidth().height(26.dp),
        colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent, inactiveTrackColor = Color(0x33000000)))
}

@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = p.text, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Text(if (on) "SÍ" else "NO", color = if (on) p.onAccent else p.dim, fontSize = 9.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) p.accent else Color(0x33000000)).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@Composable
private fun SettingsTab(actions: DockActions) {
    val p = LocalPalette.current
    var cat by remember { mutableIntStateOf(0) }
    TwoPane(
        left = {
            listOf("Juego", "Aspecto", "Pantalla").forEachIndexed { i, n ->
                Text(n, color = if (cat == i) p.onAccent else p.text, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp).clip(RoundedCornerShape(8.dp)).background(if (cat == i) p.accent else Color(0x22000000)).clickable { cat = i }.padding(8.dp))
            }
            Spacer(Modifier.weight(1f))
            MiniButton("Menú completo", Modifier.fillMaxWidth(), actions.menu)
        },
        right = {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (cat) {
                    0 -> {
                        Setting("Filtro de vídeo", "") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                listOf("Píxeles", "Suave", "CRT", "Terminal").forEachIndexed { i, n -> MiniChip(n, Settings.filter.intValue == i) { Settings.setFilter(i) } }
                            }
                        }
                        Setting("Escala", "") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                listOf("Ajustar", "Entera", "Estirar", "Llenar").forEachIndexed { i, n -> MiniChip(n, Settings.scale.intValue == i) { Settings.setScale(i) } }
                            }
                        }
                        Setting("Zoom del juego", "x${"%.1f".format(Settings.zoom.floatValue)}") { SliderS(Settings.zoom.floatValue, 0.4f..4f) { Settings.setZoom(it) } }
                        Setting("Fondo junto al juego", "") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                listOf("Negro", "Color", "Difuminado").forEachIndexed { i, n -> MiniChip(n, Settings.emuBgMode.intValue == i) { Settings.setEmuBgMode(i) } }
                            }
                        }
                        if (Settings.emuBgMode.intValue == 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(0xFF1E1233, 0xFF14141A, 0xFF0F2A12, 0xFF260B0E, 0xFF070B1F, 0xFFEEF1F5).forEach { c ->
                                Box(Modifier.size(22.dp).clip(CircleShape).background(Color(c)).border(if (Settings.emuBgColor.intValue == c.toInt()) 2.dp else 0.dp, Color.White, CircleShape).clickable { Settings.setEmuBgColor(c.toInt()) })
                            }
                        }
                        Dim("Pellizca la pantalla del juego: menos de x1 la aleja (ves más fondo), más la acerca; con zoom, arrástrala para moverla.")
                        Setting("Brillo", "${(Settings.brightness.floatValue * 100).toInt()}%") { SliderS(Settings.brightness.floatValue, 0.4f..1.4f) { Settings.setBrightness(it) } }
                        Setting("Volumen", "${Settings.volume.intValue}%") { SliderS(Settings.volume.intValue.toFloat(), 0f..100f) { Settings.setVolume(it.toInt()) } }
                        Toggle("Silenciar", Settings.muted.value) { Settings.setMuted(it) }
                        Setting("Avance rápido", "x${Settings.ffSpeed.intValue}") {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { listOf(2, 3, 4).forEach { v -> MiniChip("x$v", Settings.ffSpeed.intValue == v) { Settings.setFfSpeed(v) } } }
                        }
                        Toggle("Mostrar FPS", Settings.showFps.value) { Settings.setShowFps(it) }
                        Setting("Opacidad de los botones", "${(Settings.padOpacity.floatValue * 100).toInt()}%") { SliderS(Settings.padOpacity.floatValue, 0.1f..1f) { Settings.setPadOpacity(it) } }
                    }
                    1 -> {
                        Setting("Estilo", "") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                DockStyles.presets.forEachIndexed { i, pr -> MiniChip(pr.name, Settings.dockPreset.intValue == i) { Settings.setDockPreset(i) } }
                                MiniChip("Personalizado", Settings.dockPreset.intValue == DockStyles.CUSTOM) {
                                    if (Settings.dockPreset.intValue != DockStyles.CUSTOM) {
                                        val (bg, card, acc) = DockStyles.colors()
                                        Settings.setDockColors(bg.toArgbInt(), card.toArgbInt(), acc.toArgbInt())
                                        Settings.setDockPreset(DockStyles.CUSTOM)
                                    }
                                }
                            }
                        }
                        if (Settings.dockPreset.intValue == DockStyles.CUSTOM) {
                            ColorEdit("Fondo", Settings.dockBgC.intValue) { Settings.setDockColors(it, Settings.dockCardC.intValue, Settings.dockAccC.intValue) }
                            ColorEdit("Paneles", Settings.dockCardC.intValue) { Settings.setDockColors(Settings.dockBgC.intValue, it, Settings.dockAccC.intValue) }
                            ColorEdit("Acento", Settings.dockAccC.intValue) { Settings.setDockColors(Settings.dockBgC.intValue, Settings.dockCardC.intValue, it) }
                        }
                        Setting("Fuente", "") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                DockStyles.fonts.forEachIndexed { i, n -> MiniChip(n, Settings.dockFont.intValue == i) { Settings.setDockFont(i) } }
                            }
                        }
                        Setting("Tamaño de letra", "${(Settings.dockFontScale.floatValue * 100).toInt()}%") { SliderS(Settings.dockFontScale.floatValue, 0.7f..1.4f) { Settings.setDockFontScale(it) } }
                        Setting("Transparencia de paneles", "${(Settings.dockAlpha.floatValue * 100).toInt()}%") { SliderS(Settings.dockAlpha.floatValue, 0.3f..1f) { Settings.setDockAlpha(it) } }
                        Setting("Imagen de fondo", if (Settings.dockBgImage.value) "puesta" else "ninguna") {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                MiniButton("Elegir imagen", Modifier.weight(1f), actions.pickBg)
                                if (Settings.dockBgImage.value) MiniButton("Quitar", Modifier.weight(1f)) { Settings.setDockBgImage(false) }
                            }
                        }
                    }
                    else -> {
                        Setting("Altura", "${(Settings.dockHeight.floatValue * 100).toInt()}%") { SliderS(Settings.dockHeight.floatValue, 0.18f..0.45f) { Settings.setDockHeight(it) } }
                        val bits = Settings.dockTabs.intValue
                        listOf(1 to "Inicio", 2 to "Pokédex", 16 to "Cajas", 32 to "Zonas", 4 to "Logros", 128 to "Mapa", 64 to "Música", 256 to "Video").forEach { (b, n) ->
                            Toggle("Pestaña $n", bits and b != 0) { Settings.setDockTabs(if (it) bits or b else bits and b.inv()) }
                        }
                        Toggle("Mostrar esta pantalla", true) { Settings.setDockOn(it) }
                        Dim("Si la ocultas, vuelve en Ajustes > Guardado.")
                    }
                }
            }
        },
        leftWeight = 0.26f,
    )
}

private fun Color.toArgbInt(): Int = this.toArgb()

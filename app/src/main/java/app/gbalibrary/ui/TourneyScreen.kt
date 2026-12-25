package app.gbalibrary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.data.Pawb
import app.gbalibrary.data.Tourney
import app.gbalibrary.savedata.Species
import kotlinx.coroutines.delay

/** Acceso global al torneo (botón de la barra lateral). */
object TourneyNav { val show = mutableStateOf(false) }

private val Gold = Color(0xFFFFD54A)
private val Up = Color(0xFF53E06B)
private val Navy = Color(0xFF0B1230)
private val Panel = Color(0xFF141C3D)
private val Edge = Color(0xFF2A3560)
private val BtnGreen = Color(0xFF22C55E)
private val STAT_COL = listOf(Color(0xFF6EE7A0), Color(0xFFF08A77), Color(0xFF7FB5F5), Color(0xFFB58CFF), Color(0xFF5FE0C0), Color(0xFFF5D26B))

private fun oddsText(o: Double) = if (o >= 10) "x${Math.round(o)}" else "x${Math.round(o * 10.0) / 10.0}"
private fun pct(p: Double) = "%.1f%%".format(java.util.Locale.US, p * 100).replace('.', ',')
private fun typeColor(t: String?) = Color((PokeData.TYPE_COLOR[t] ?: 0xFF8FA3B3))

@Composable
fun TourneyScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current.applicationContext
    var region by remember { mutableIntStateOf(0) }
    var run by remember { mutableStateOf<Tourney.Run?>(null) }
    var picks by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var stake by remember { mutableIntStateOf(25) }
    var phase by remember { mutableIntStateOf(0) } // 0 apuestas, 1 torneo, 2 resultado
    var pending by remember { mutableIntStateOf(0) }
    var totalBet by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf<String?>(null) }

    fun newField() {
        run = Tourney.create(ctx, region); picks = emptyMap()
        msg = if (run == null) "Faltan los datos de Pokémon (se descargan al compilar)" else null
    }
    fun collect() { if (pending > 0) { Pawb.earn(pending); pending = 0 } }
    LaunchedEffect(region) { newField() }
    DisposableEffect(Unit) { onDispose { collect() } }
    val back: () -> Unit = { collect(); if (phase == 0) onBack() else { phase = 0; newField() } }
    BackHandler { back() }

    fun start() {
        val r = run ?: return
        if (picks.isEmpty()) { msg = "Elige al menos un Pokémon para apostar"; return }
        val total = picks.values.sum()
        if (!Pawb.canAfford(total)) { msg = "Te faltan ${total - Pawb.balance.intValue} Pawb"; return }
        Pawb.spend(total)
        val pay = picks.entries.filter { it.key == r.champion }.sumOf { Math.round(it.value * r.odds[it.key]).toInt() }
        pending = pay; totalBet = total
        Tourney.record(ctx, pay > 0, pay - total)
        msg = null; phase = 1
    }

    Column(Modifier.fillMaxSize().screenBackdrop()) {
        if (phase != 1) ScreenHeader("Mundial de ${Tourney.regions[region].name}", back) {
            PawAmount(if (Pawb.devUnlimited.value) "∞" else "${Pawb.balance.intValue}", fontSize = 16.sp, iconSize = 18.dp)
        }
        val r = run
        when {
            r == null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(msg ?: "Preparando…", color = p.dim, textAlign = TextAlign.Center) }
            phase == 0 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tourney.regions.forEach { rg ->
                        Text(rg.name, color = if (region == rg.id) p.onAccent else p.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (region == rg.id) p.accent else p.card).clickable { Sfx.click(); region = rg.id }.padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                    Text("Ganados ${Tourney.won(ctx)}/${Tourney.played(ctx)} · neto ${Tourney.net(ctx)}", color = p.dim, fontSize = 10.sp, modifier = Modifier.padding(start = 6.dp))
                }
                Text("32 Pokémon, eliminatoria directa. Elige hasta ${Tourney.MAX_PICKS}: si tu elegido gana el torneo cobras la apuesta × cuota; si no, la pierdes.", color = p.dim, fontSize = 11.sp)
                val cols = if (LocalConfiguration.current.screenWidthDp > 600) 8 else 4
                val order = remember(r) { r.field.indices.sortedBy { r.odds[it] } }
                order.chunked(cols).forEach { rowIds ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowIds.forEach { i ->
                            FighterCard(r.field[i], r.odds[i], picks[i], Modifier.weight(1f)) {
                                Sfx.click()
                                picks = when {
                                    picks.containsKey(i) -> picks - i
                                    picks.size < Tourney.MAX_PICKS -> picks + (i to stake)
                                    else -> { msg = "Máximo ${Tourney.MAX_PICKS} Pokémon"; picks }
                                }
                            }
                        }
                        repeat(cols - rowIds.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Apuesta por Pokémon", color = p.dim, fontSize = 11.sp)
                    Tourney.STAKES.forEach { s ->
                        Text("$s", color = if (stake == s) p.onAccent else p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (stake == s) p.accent else p.card).clickable { Sfx.click(); stake = s; picks = picks.mapValues { s } }.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Total: ${picks.values.sum()} Pawb", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("¡A APOSTAR!", color = p.onPlay, fontWeight = FontWeight.Black, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(p.play).clickable { Sfx.enter(); start() }.padding(horizontal = 18.dp, vertical = 10.dp))
                    Text("Otros 32", color = p.text, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(p.card).clickable { Sfx.click(); newField() }.padding(horizontal = 12.dp, vertical = 10.dp))
                }
                msg?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp) }
            }
            phase == 1 -> TourneyShow(r, picks, onExit = back) { phase = 2; collect() }
            else -> TourneyResult(r, picks, totalBet = totalBet, onAgain = { phase = 0; newField() }, onExit = onBack)
        }
    }
}

@Composable
private fun FighterCard(m: Tourney.Mon, odds: Double, stake: Int?, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val sel = stake != null
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape).background(if (sel) Gold.copy(alpha = 0.16f) else p.card).border(if (sel) 2.dp else 0.dp, if (sel) Gold else Color.Transparent, shape)
            .clickable { onClick() }.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PokeSprite(m.dex, 48.dp)
        Text(Species.name(m.dex), color = p.text, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(oddsText(odds), color = Gold, fontFamily = DockStyles.Minecraft, fontSize = 13.sp)
        if (stake != null) Row(verticalAlignment = Alignment.CenterVertically) { PawIcon(10.dp, Gold); Text(" $stake", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        else Spacer(Modifier.height(13.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Reproducción del Mundial (misma estructura que el video: pestañas de ronda, VS, combate en estadio, "X le roba a Y")
// ---------------------------------------------------------------------------------------------

@Composable
private fun TypeChip(t: String, small: Boolean = false) {
    Text(PokeData.TYPE_ES[t] ?: t, color = Color(0xFF10162E), fontSize = if (small) 9.sp else 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(typeColor(t)).padding(horizontal = if (small) 6.dp else 9.dp, vertical = if (small) 1.dp else 3.dp))
}

@Composable
private fun TourneyShow(run: Tourney.Run, picks: Map<Int, Int>, onExit: () -> Unit, onDone: () -> Unit) {
    var cur by remember { mutableIntStateOf(0) }          // combates ya jugados
    var go by remember { mutableIntStateOf(0) }           // se incrementa con "Continuar"
    var playing by remember { mutableStateOf(false) }
    var mode by remember { mutableIntStateOf(0) }         // 0 enfrentamientos, 1 cuadro, 2 combate
    var listRound by remember { mutableIntStateOf(0) }
    var scene by remember { mutableIntStateOf(0) }        // 0 nada, 1 VS, 2 combate, 3 roba
    var duel by remember { mutableStateOf<Tourney.Duel?>(null) }
    var hpA by remember { mutableIntStateOf(0) }
    var hpB by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf("") }
    var popup by remember { mutableStateOf("") }
    var popEff by remember { mutableStateOf("") }
    var hitSide by remember { mutableIntStateOf(-1) }
    var hitTick by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var fast by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val nm = { i: Int -> Species.name(run.field[i].dex) }
    val finished = cur >= Tourney.TOTAL_MATCHES

    LaunchedEffect(hitTick) { if (hitTick > 0) { shake.snapTo(1f); shake.animateTo(0f, tween(if (fast) 60 else 380)) } }
    LaunchedEffect(go) {
        if (go == 0 || cur >= Tourney.TOTAL_MATCHES) return@LaunchedEffect
        suspend fun w(ms: Long) = delay(if (fast) ms / 6 else ms)
        playing = true; mode = 2
        val r = Tourney.roundOf(cur)
        val d = run.rounds[r][cur - Tourney.ROUND_OFFSET[r]]
        listRound = r; duel = d; revealed = false; popup = ""; popEff = ""; hitSide = -1
        scene = 1; w(2400)
        scene = 2; hpA = d.max0; hpB = d.max1
        msg = "¡${nm(d.b)} sale a la cancha!"; w(1100)
        msg = "¡${nm(d.a)} sale a la cancha!"; w(1100)
        for (h in d.hits) {
            val who = if (h.side == 0) d.a else d.b
            msg = "¡${nm(who)} usó ${h.move}!"; popup = ""; popEff = ""; w(800)
            hitSide = h.side; hpA = h.hp0; hpB = h.hp1
            popup = "${h.dmg}"
            popEff = when { h.eff == 0.0 -> "No afecta"; h.eff >= 2.0 -> "Muy eficaz"; h.eff <= 0.5 -> "Poco eficaz"; h.crit -> "¡Golpe crítico!"; else -> "" }
            hitTick++
            w(1000)
        }
        popup = ""; popEff = ""; hitSide = -1
        msg = "¡${nm(d.loser)} no puede continuar!"; w(1300)
        revealed = true
        msg = "¡${nm(d.winner)} gana el combate!"; w(1400)
        scene = 3; cur++; playing = false
        listRound = Tourney.roundOf(cur.coerceAtMost(Tourney.TOTAL_MATCHES - 1))
    }

    val known: (Int, Int) -> Boolean = { r, m -> r == 0 || ((Tourney.ROUND_OFFSET[r - 1] + 2 * m) < cur && (Tourney.ROUND_OFFSET[r - 1] + 2 * m + 1) < cur) }
    val alive = Tourney.SIZE - cur

    Column(Modifier.fillMaxSize().background(Navy)) {
        // cabecera: copa + nombre + pestañas de ronda con su progreso
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🏆", fontSize = 18.sp)
            Text("Mundial de ${Tourney.regions[run.region].name}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0..4) {
                    val on = listRound == r
                    val done = (cur - Tourney.ROUND_OFFSET[r]).coerceIn(0, Tourney.ROUND_SIZES[r])
                    Column(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) Color(0xFF2B3F7A) else Panel).clickable { listRound = r; if (mode == 2 && !playing) mode = 0 }.padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(Tourney.ROUND_NAMES[r], color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text("$done de ${Tourney.ROUND_SIZES[r]}", color = Color(0xFF9FB0D8), fontSize = 9.sp, maxLines = 1)
                    }
                }
            }
        }
        // contenido
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp)) {
            when (mode) {
                0 -> MatchList(run, listRound, cur, picks, alive, known)
                1 -> BracketView(run, cur, picks, known)
                else -> {
                    val d = duel
                    if (d == null || scene == 0) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Pulsa «Continuar» para el siguiente combate", color = Color(0xFF9FB0D8), fontSize = 13.sp) }
                    else when (scene) {
                        1 -> VsScene(run, d, Tourney.ROUND_NAMES[Tourney.roundOf((cur).coerceAtMost(Tourney.TOTAL_MATCHES - 1))], revealed)
                        2 -> BattleScene(run, d, hpA, hpB, msg, popup, popEff, hitSide, shake)
                        else -> StealScene(run, d)
                    }
                }
            }
        }
        // barra inferior
        Row(Modifier.fillMaxWidth().background(Color(0xFF0A0F26)).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.clip(RoundedCornerShape(8.dp)).background(Panel).padding(2.dp)) {
                listOf("Enfrentamientos", "Cuadro", "Combate").forEachIndexed { i, t ->
                    Text(t, color = Color.White, fontSize = 10.sp, fontWeight = if (mode == i) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (mode == i) Color(0xFF2B3F7A) else Color.Transparent).clickable { mode = i }.padding(horizontal = 7.dp, vertical = 6.dp))
                }
            }
            Text(
                when { playing -> "Combate en curso"; finished -> "El torneo terminó"; else -> "Quedan $alive en pie" },
                color = Color(0xFF9FB0D8), fontSize = 10.sp, maxLines = 2, modifier = Modifier.weight(1f),
            )
            Text("Simular", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, Edge, RoundedCornerShape(8.dp)).clickable(enabled = !playing && !finished) {
                    val r = Tourney.roundOf(cur)
                    cur = Tourney.ROUND_OFFSET[r] + Tourney.ROUND_SIZES[r]; scene = 0; mode = 0
                    listRound = Tourney.roundOf(cur.coerceAtMost(Tourney.TOTAL_MATCHES - 1))
                }.padding(horizontal = 10.dp, vertical = 8.dp))
            Text(
                if (finished) "Ver resultado" else if (playing) "En combate" else "Continuar", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (playing) Color(0xFF2E6B45) else BtnGreen).clickable(enabled = !playing) { if (finished) onDone() else go++ }.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Box {
                Text("Más ▾", color = Color.White, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, Edge, RoundedCornerShape(8.dp)).clickable { menu = !menu }.padding(horizontal = 10.dp, vertical = 8.dp))
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text(if (fast) "Velocidad normal" else "Combates rápidos") }, onClick = { fast = !fast; menu = false })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Simular todo el torneo") }, onClick = {
                        menu = false; if (!playing) { cur = Tourney.TOTAL_MATCHES; scene = 0; mode = 1; listRound = 4 }
                    })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Salir") }, onClick = { menu = false; onExit() })
                }
            }
        }
    }
}

/** Lista de enfrentamientos de una ronda (probabilidades reveladas al terminar). */
@Composable
private fun MatchList(run: Tourney.Run, round: Int, cur: Int, picks: Map<Int, Int>, alive: Int, known: (Int, Int) -> Boolean) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$alive  Quedan en pie", color = Color.White, fontFamily = DockStyles.Minecraft, fontSize = 15.sp)
        for (m in 0 until Tourney.ROUND_SIZES[round]) {
            val d = run.rounds[round][m]
            val played = Tourney.ROUND_OFFSET[round] + m < cur
            val kn = known(round, m)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Panel).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (side in 0..1) {
                        val idx = if (side == 0) d.a else d.b
                        val won = played && d.winner == idx
                        Row(
                            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (won) Gold.copy(alpha = 0.14f) else Color(0xFF10173A)).border(if (won) 1.5.dp else 0.dp, if (won) Gold else Color.Transparent, RoundedCornerShape(8.dp)).padding(6.dp).alpha(if (played && !won) 0.45f else 1f),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (kn) PokeSprite(run.field[idx].dex, 36.dp) else Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { Text("?", color = Color(0xFF9FB0D8), fontSize = 18.sp) }
                            Column(Modifier.weight(1f)) {
                                Text(if (kn) Species.name(run.field[idx].dex) + (if (picks.containsKey(idx)) " ★" else "") else "Por definir", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (played) pct(if (side == 0) d.pA else 1 - d.pA) else "?", color = if (won) Gold else Color(0xFF9FB0D8), fontFamily = DockStyles.Minecraft, fontSize = 13.sp)
                            }
                        }
                    }
                }
                if (played && d.stat >= 0) {
                    val before = if (d.winner == d.a) d.sa[d.stat] else d.sb[d.stat]
                    Text("${Species.name(run.field[d.winner].dex)} roba ${Tourney.STAT_ES[d.stat]} a ${Species.name(run.field[d.loser].dex)}: $before → ${d.value}", color = Color(0xFF9FB0D8), fontSize = 10.sp)
                }
            }
        }
    }
}

/** Cuadro completo: una columna por ronda. */
@Composable
private fun BracketView(run: Tourney.Run, cur: Int, picks: Map<Int, Int>, known: (Int, Int) -> Boolean) {
    val unit = 62.dp
    Row(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (r in 0..4) {
            Column(Modifier.width(112.dp).height(unit * 16), verticalArrangement = Arrangement.SpaceAround) {
                for (m in 0 until Tourney.ROUND_SIZES[r]) {
                    val d = run.rounds[r][m]
                    val played = Tourney.ROUND_OFFSET[r] + m < cur
                    val kn = known(r, m)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Panel).padding(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (side in 0..1) {
                            val idx = if (side == 0) d.a else d.b
                            val won = played && d.winner == idx
                            Row(Modifier.fillMaxWidth().alpha(if (played && !won) 0.4f else 1f).clip(RoundedCornerShape(6.dp)).background(if (won) Gold.copy(alpha = 0.2f) else Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
                                if (kn) PokeSprite(run.field[idx].dex, 24.dp) else Spacer(Modifier.size(24.dp))
                                Text(if (kn) Species.name(run.field[idx].dex) + (if (picks.containsKey(idx)) "★" else "") else "?", color = Color.White, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Pantalla "VS" diagonal con los colores de tipo de cada uno. */
@Composable
private fun VsScene(run: Tourney.Run, d: Tourney.Duel, roundName: String, revealed: Boolean) {
    val a = run.field[d.a]; val b = run.field[d.b]
    val ca = typeColor(a.types.firstOrNull()); val cb = typeColor(b.types.firstOrNull())
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
        val w = maxWidth; val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val x = size.width * 0.54f; val skew = size.width * 0.05f
            drawRect(Color(0xFF0B1230))
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(x + skew, 0f); lineTo(x - skew, size.height); lineTo(0f, size.height); close() }, Brush.verticalGradient(listOf(ca.copy(alpha = 0.95f), ca.copy(alpha = 0.55f))))
            drawPath(Path().apply { moveTo(x + skew + 14f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(x - skew + 14f, size.height); close() }, Brush.verticalGradient(listOf(cb.copy(alpha = 0.95f), cb.copy(alpha = 0.55f))))
        }
        val spr = minOf(w * 0.42f, h * 0.55f)
        Box(Modifier.align(Alignment.CenterStart).padding(start = w * 0.04f, bottom = h * 0.12f)) { PokeSprite(a.dex, spr) }
        Box(Modifier.align(Alignment.CenterEnd).padding(end = w * 0.04f, bottom = h * 0.12f)) { PokeSprite(b.dex, spr) }
        Text("VS", color = Color.White, fontFamily = DockStyles.Minecraft, fontSize = 34.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center).padding(bottom = h * 0.12f))
        Text("Ronda $roundName", color = Color(0xFF3A2A00), fontWeight = FontWeight.Black, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(Gold).padding(horizontal = 14.dp, vertical = 4.dp))
        for (side in 0..1) {
            val mon = if (side == 0) a else b
            Column(Modifier.align(if (side == 0) Alignment.BottomStart else Alignment.BottomEnd).padding(10.dp).width(w * 0.46f), horizontalAlignment = if (side == 0) Alignment.Start else Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("PROBABILIDAD DE GANAR", color = Color.White.copy(alpha = 0.8f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Text(if (revealed) pct(if (side == 0) d.pA else 1 - d.pA) else "?", color = Color.White, fontFamily = DockStyles.Minecraft, fontSize = 18.sp)
                Text(Species.name(mon.dex), color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp, maxLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { mon.types.forEach { TypeChip(it, small = true) } }
                Text(Tourney.moves(mon).joinToString(" · "), color = Color.White.copy(alpha = 0.9f), fontSize = 10.sp, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun HpBox(name: String, types: List<String>, hp: Int, max: Int, showNumbers: Boolean, modifier: Modifier) {
    val shown by animateIntAsState(hp, tween(450), label = "hp")
    val f = (shown.toFloat() / max).coerceIn(0f, 1f)
    Column(modifier.width(150.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFF7F7F2)).border(2.dp, Color(0xFF2C3550), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = Color(0xFF1B2238), fontWeight = FontWeight.Black, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f), overflow = TextOverflow.Ellipsis)
            types.forEach { Box(Modifier.padding(start = 3.dp).size(10.dp).clip(RoundedCornerShape(3.dp)).background(typeColor(it))) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PS", color = Color(0xFFE0A21B), fontSize = 9.sp, fontWeight = FontWeight.Black)
            Box(Modifier.padding(start = 4.dp).weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF3A4254))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(if (f > 0.5f) Color(0xFF3FD060) else if (f > 0.2f) Color(0xFFF0C030) else Color(0xFFF05A3A)))
            }
        }
        if (showNumbers) Text("$shown / $max", color = Color(0xFF1B2238), fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
    }
}

/** Combate en el estadio pixelado: público, césped, plataformas, cajas de PS y barra de mensajes. */
@Composable
private fun BattleScene(run: Tourney.Run, d: Tourney.Duel, hpA: Int, hpB: Int, msg: String, popup: String, popEff: String, hitSide: Int, shake: Animatable<Float, *>) {
    val a = run.field[d.a]; val b = run.field[d.b]
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
        val w = maxWidth; val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val W = size.width; val H = size.height
            drawRect(Brush.verticalGradient(listOf(Color(0xFF8CCBF5), Color(0xFFCDEBFF)), 0f, H * 0.3f))
            drawRect(Color.White, Offset(W * 0.6f, H * 0.07f), Size(W * 0.16f, H * 0.03f))
            // público: mosaico rosa / amarillo
            val rnd = java.util.Random(11)
            val top = H * 0.26f; val bot = H * 0.46f
            drawRect(Color(0xFF1F2440), Offset(0f, top), Size(W, bot - top))
            val cs = 8f
            var y = top
            while (y < bot) {
                var x = 0f
                while (x < W) {
                    val yellow = x > W * 0.62f
                    val pal = if (yellow) listOf(Color(0xFFD8D83A), Color(0xFFF2F26A), Color(0xFF8A8A24), Color(0xFFFFFFFF)) else listOf(Color(0xFFE0506A), Color(0xFFF58AA0), Color(0xFFFFFFFF), Color(0xFF3A3F6A))
                    drawRect(pal[rnd.nextInt(pal.size)], Offset(x, y), Size(cs - 1f, cs - 1f)); x += cs
                }
                y += cs
            }
            drawRect(Color(0xFF111522), Offset(0f, bot), Size(W, H * 0.04f))
            val gy = bot + H * 0.04f
            drawRect(Color(0xFF58C84A), Offset(0f, gy), Size(W, H - gy))
            var sy = gy; var alt = false
            while (sy < H) { if (alt) drawRect(Color(0xFF4DBA40), Offset(0f, sy), Size(W, H * 0.06f)); sy += H * 0.06f; alt = !alt }
            drawCircle(Color(0x88FFFFFF), H * 0.1f, Offset(W * 0.5f, H * 0.66f), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
            fun plat(cx: Float, cy: Float, rx: Float, ry: Float, edge: Color) {
                drawOval(edge, Offset(cx - rx, cy - ry + 4f), Size(rx * 2, ry * 2))
                drawOval(Color(0xFFEFE9C8), Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2))
            }
            plat(W * 0.70f, H * 0.58f, W * 0.17f, H * 0.032f, Color(0xFFC9A227))
            plat(W * 0.27f, H * 0.80f, W * 0.22f, H * 0.045f, Color(0xFF8E2A3B))
        }
        val sb = minOf(w * 0.3f, h * 0.34f); val sa = minOf(w * 0.36f, h * 0.42f)
        @Composable
        fun Sprite(mon: Tourney.Mon, size: Dp, cx: Dp, cy: Dp, side: Int, dir: Float) {
            Box(
                Modifier.offset(x = cx - size / 2, y = cy - size).graphicsLayer {
                    val s = shake.value
                    translationX = if (hitSide == 1 - side) s * 10f * kotlin.math.sin(s * 40f) else if (hitSide == side) s * 30f * dir else 0f
                    alpha = if (hitSide == 1 - side) 1f - 0.5f * s else 1f
                },
            ) { PokeSprite(mon.dex, size) }
        }
        Sprite(b, sb, w * 0.70f, h * 0.575f, 1, -1f)
        Sprite(a, sa, w * 0.27f, h * 0.79f, 0, 1f)
        HpBox(Species.name(b.dex), b.types, hpB, d.max1, false, Modifier.align(Alignment.TopStart).padding(8.dp))
        HpBox(Species.name(a.dex), a.types, hpA, d.max0, true, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = h * 0.20f))
        if (popup.isNotEmpty()) {
            val vx = if (hitSide == 0) w * 0.70f else w * 0.27f
            val vy = if (hitSide == 0) h * 0.38f else h * 0.55f
            Column(Modifier.offset(x = vx - 40.dp, y = vy - 30.dp).width(80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(popup, color = Color.White, fontFamily = DockStyles.Minecraft, fontSize = 30.sp, fontWeight = FontWeight.Black)
                if (popEff.isNotEmpty()) Text(popEff, color = Gold, fontWeight = FontWeight.Black, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        }
        Text("MUNDIAL DE ${Tourney.regions[run.region].name.uppercase()} ◆ ${Species.name(a.dex).uppercase()} VS ${Species.name(b.dex).uppercase()} ◆ ¡SUERTE A TODOS!", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.align(Alignment.TopStart).offset(y = h * 0.455f).fillMaxWidth().background(Color(0xFF111522)).padding(horizontal = 8.dp, vertical = 2.dp))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(h * 0.16f).background(Color(0xFF263A63)).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
            Text(msg, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2)
        }
    }
}

@Composable
private fun StatRow(name: String, color: Color, value: Int, hot: Boolean, struck: Boolean, tag: String?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(if (hot) Color(0x33FFD54A) else Color.Transparent).border(if (hot) 1.dp else 0.dp, if (hot) Gold else Color.Transparent, RoundedCornerShape(6.dp)).padding(horizontal = 4.dp, vertical = 2.dp).alpha(if (struck) 0.55f else 1f),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(name, color = color, fontSize = 10.sp, modifier = Modifier.width(54.dp), maxLines = 1)
        Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF080C20))) { Box(Modifier.fillMaxHeight().fillMaxWidth((value / 255f).coerceIn(0.04f, 1f)).background(color)) }
        Text("$value", color = color, fontSize = 12.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(28.dp), textAlign = TextAlign.End)
        if (tag != null) Text(tag, color = Gold, fontSize = 7.sp, fontWeight = FontWeight.Black, maxLines = 2, modifier = Modifier.width(34.dp))
    }
}

/** "X le roba a Y": dos tarjetas de estadísticas, la robada resaltada. */
@Composable
private fun StealScene(run: Tourney.Run, d: Tourney.Duel) {
    val w = run.field[d.winner]; val l = run.field[d.loser]
    val wStats = if (d.winner == d.a) d.sa else d.sb
    val lStats = if (d.winner == d.a) d.sb else d.sa
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            if (d.stat >= 0) "${Species.name(w.dex)} le roba a ${Species.name(l.dex)}" else "${Species.name(w.dex)} gana, pero no hay nada que robar",
            color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp, textAlign = TextAlign.Center,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (side in 0..1) {
                val mon = if (side == 0) l else w
                val win = side == 1
                val stats = if (win) wStats else lStats
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Panel).border(if (win) 2.dp else 1.dp, if (win) Gold else Edge, RoundedCornerShape(12.dp)).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PokeSprite(mon.dex, 52.dp)
                        Column {
                            Text(Species.name(mon.dex), color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1)
                            Text(if (win) "Ganó y elige" else "Eliminado", color = Color(0xFF9FB0D8), fontSize = 10.sp)
                        }
                    }
                    for (k in 0..5) {
                        val stolenHere = d.stat == k
                        val v = if (win && stolenHere) d.value else stats[k]
                        StatRow(Tourney.STAT_ES[k], STAT_COL[k], v, stolenHere, stolenHere && !win, if (win && stolenHere) "ROBADA de ${Species.name(l.dex)}" else null)
                    }
                    Spacer(Modifier.height(2.dp))
                    Tourney.moves(mon).forEach { mv ->
                        Text(mv, color = Color.White, fontSize = 10.sp, maxLines = 1, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFF0E1431)).padding(horizontal = 6.dp, vertical = 3.dp))
                    }
                }
            }
        }
        if (d.stat >= 0) Text("${Tourney.STAT_ES[d.stat]}: ${wStats[d.stat]} → ${d.value}", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TourneyResult(run: Tourney.Run, picks: Map<Int, Int>, totalBet: Int, onAgain: () -> Unit, onExit: () -> Unit) {
    val p = LocalPalette.current
    val champ = run.champion
    var win = 0
    picks.forEach { (i, s) -> if (i == champ) win += Math.round(s * run.odds[i]).toInt() }
    val net = win - totalBet
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("CAMPEÓN", color = Gold, fontFamily = DockStyles.Minecraft, fontSize = 18.sp)
        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Gold.copy(alpha = 0.15f)).border(2.dp, Gold, RoundedCornerShape(16.dp)).padding(8.dp)) { PokeSprite(run.field[champ].dex, 110.dp) }
        Text(Species.name(run.field[champ].dex), color = p.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in 0..5) {
                val base = run.field[champ].stats[s]; val fin = run.finalStats[champ][s]
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Tourney.STAT_ES[s], color = STAT_COL[s], fontSize = 9.sp)
                    Text("$fin", color = if (fin > base) Up else p.text, fontFamily = DockStyles.Minecraft, fontSize = 15.sp)
                    if (fin > base) Text("▲", color = Up, fontSize = 10.sp)
                }
            }
        }
        picks.forEach { (i, s) ->
            val ok = i == champ
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.card).padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PokeSprite(run.field[i].dex, 36.dp)
                Text(Species.name(run.field[i].dex), color = p.text, modifier = Modifier.weight(1f), maxLines = 1)
                Text(if (ok) "+${Math.round(s * run.odds[i])}" else "-$s", color = if (ok) Up else Color(0xFFFF6B6B), fontFamily = DockStyles.Minecraft, fontSize = 16.sp)
                PawIcon(14.dp, Gold)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (net >= 0) "Ganancia neta: +$net " else "Pérdida neta: $net ", color = if (net >= 0) Up else Color(0xFFFF6B6B), fontWeight = FontWeight.Black, fontSize = 16.sp)
            PawIcon(16.dp, Gold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Otro torneo", color = p.onPlay, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(p.play).clickable { Sfx.enter(); onAgain() }.padding(horizontal = 18.dp, vertical = 10.dp))
            Text("Salir", color = p.text, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(p.card).clickable { Sfx.click(); onExit() }.padding(horizontal = 18.dp, vertical = 10.dp))
        }
    }
}

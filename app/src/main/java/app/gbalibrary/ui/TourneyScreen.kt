package app.gbalibrary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
                Text("63 Pokémon: Previa de 62 y eliminatoria. Elige hasta ${Tourney.MAX_PICKS}: si tu elegido gana el torneo cobras la apuesta × cuota; si no, la pierdes.", color = p.dim, fontSize = 11.sp)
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
                    Text("Otros 63", color = p.text, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(p.card).clickable { Sfx.click(); newField() }.padding(horizontal = 12.dp, vertical = 10.dp))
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
    var stA by remember { mutableIntStateOf(0) }
    var stB by remember { mutableIntStateOf(0) }
    var abilPop by remember { mutableStateOf("") }
    var abilSide by remember { mutableIntStateOf(0) }
    var koSide by remember { mutableIntStateOf(-1) }
    var stg by remember { mutableStateOf(IntArray(10)) }
    var pillLabel by remember { mutableStateOf("HABILIDAD") }
    var statTxt by remember { mutableStateOf("") }
    var statSide by remember { mutableIntStateOf(0) }
    var hitTick by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var fast by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val fx = remember { Animatable(0f) }
    var fxOn by remember { mutableStateOf(false) }
    var fxType by remember { mutableStateOf("normal") }
    var fxSide by remember { mutableIntStateOf(0) }
    var fxTick by remember { mutableIntStateOf(0) }
    val nm = { i: Int -> Species.name(run.field[i].dex) }
    val finished = cur >= Tourney.TOTAL_MATCHES

    LaunchedEffect(hitTick) { if (hitTick > 0) { shake.snapTo(1f); shake.animateTo(0f, tween(if (fast) 60 else 380)) } }
    LaunchedEffect(fxTick) { if (fxTick > 0) { fxOn = true; fx.snapTo(0f); fx.animateTo(1f, tween(if (fast) 110 else 750)); fxOn = false } }
    LaunchedEffect(go) {
        if (go == 0 || cur >= Tourney.TOTAL_MATCHES) return@LaunchedEffect
        suspend fun w(ms: Long) = delay(if (fast) ms / 6 else ms)
        playing = true; mode = 2
        val r = Tourney.roundOf(cur)
        val d = run.rounds[r][cur - Tourney.ROUND_OFFSET[r]]
        listRound = r; duel = d; revealed = false; popup = ""; popEff = ""; hitSide = -1; stA = 0; stB = 0; abilPop = ""; koSide = -1; stg = IntArray(10); statTxt = ""; pillLabel = "HABILIDAD"
        scene = 1; w(2400)
        scene = 2; hpA = d.max0; hpB = d.max1
        fun fmt(s: String) = s.replace("{0}", nm(d.a)).replace("{1}", nm(d.b))
        suspend fun say(n: String) {
            if (n.startsWith("@") || n.startsWith("#")) {
                val side = n[1] - '0'
                abilSide = side
                if (n[0] == '@') { pillLabel = "HABILIDAD"; abilPop = run.field[if (side == 0) d.a else d.b].abilityEs }
                else { pillLabel = "OBJETO"; abilPop = (if (side == 0) d.iA else d.iB).ifEmpty { "Objeto" } }
                msg = fmt(n.substringAfter('|')); w(1700); abilPop = ""
            } else { msg = fmt(n); w(1400) }
        }
        val abA = run.field[d.a].abilityEs; val abB = run.field[d.b].abilityEs
        msg = "¡${nm(d.b)}${if (abB.isNotEmpty()) " ($abB)" else ""} sale a la cancha!"; w(1100)
        msg = "¡${nm(d.a)}${if (abA.isNotEmpty()) " ($abA)" else ""} sale a la cancha!"; w(1100)
        suspend fun stageFx(ns: IntArray) {
            var bi = -1; var bd = 0
            for (k in 0 until 10) { val dd = ns[k] - stg[k]; if (Math.abs(dd) > Math.abs(bd)) { bd = dd; bi = k } }
            stg = ns
            if (bi >= 0) { statSide = if (bi < 5) 0 else 1; statTxt = Tourney.STG_ES[bi % 5].uppercase() + (if (bd > 0) " ▲" else " ▼") + Math.abs(bd) }
        }
        for (n in d.intro) {
            say(n)
            if (n.contains("bajó el Ataque")) { stageFx(d.introStg); w(1100); statTxt = "" }
        }
        for (h in d.hits) {
            val who = if (h.side == 0) d.a else d.b
            if (h.skip != null) {
                popup = ""; popEff = ""
                if (h.skip.isNotEmpty()) { msg = fmt(h.skip); w(900) }
                hpA = h.hp0; hpB = h.hp1; stA = h.st0; stB = h.st1
                if (h.skip.isNotEmpty()) w(700)
                if (!stg.contentEquals(h.stg)) stageFx(h.stg)
                for (n in h.notes) say(n)
                if (statTxt.isNotEmpty()) { w(900); statTxt = "" }
                continue
            }
            msg = "¡${nm(who)} usó ${h.move.name}!"; popup = ""; popEff = ""; w(650)
            if (h.move.kind != "status") { fxType = h.move.type; fxSide = h.side; fxTick++; w(760) } else w(300)
            hitSide = h.side; hpA = h.hp0; hpB = h.hp1; stA = h.st0; stB = h.st1
            if (h.miss) { popup = ""; popEff = "¡Falló!" } else {
                popup = if (h.dmg > 0) "${h.dmg}" else ""
                popEff = when { h.eff == 0.0 -> "No afecta"; h.eff >= 2.0 -> "Muy eficaz"; h.eff <= 0.5 -> "Poco eficaz"; h.crit -> "¡Golpe crítico!"; else -> "" }
                if (h.crit && h.eff in 0.6..1.9) popEff = "¡Golpe crítico!"
                if (h.dmg > 0) hitTick++
            }
            if (!stg.contentEquals(h.stg)) stageFx(h.stg)
            w(900)
            for (n in h.notes) say(n)
            if (statTxt.isNotEmpty()) { w(700); statTxt = "" }
        }
        popup = ""; popEff = ""; hitSide = -1
        koSide = if (d.loser == d.a) 0 else 1
        msg = "¡${nm(d.loser)} no puede continuar!"; w(1500)
        revealed = true
        msg = "¡${nm(d.winner)} gana el combate!"; w(1400)
        scene = 3; cur++; playing = false
        listRound = Tourney.roundOf(cur.coerceAtMost(Tourney.TOTAL_MATCHES - 1))
    }

    val known: (Int, Int) -> Boolean = { r, m ->
        when {
            r == 0 -> true
            r == 1 && m == 15 -> Tourney.ROUND_OFFSET[0] + 30 < cur       // el cabeza de serie espera al último ganador de la previa
            else -> (Tourney.ROUND_OFFSET[r - 1] + 2 * m) < cur && (Tourney.ROUND_OFFSET[r - 1] + 2 * m + 1) < cur
        }
    }
    val alive = Tourney.SIZE - cur

    Column(Modifier.fillMaxSize().background(Navy)) {
        // cabecera: copa + nombre + pestañas de ronda con su progreso
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🏆", fontSize = 18.sp)
            Text("Mundial de ${Tourney.regions[run.region].name}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0..5) {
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
                0 -> MatchesScreen(run, listRound, cur, picks, alive, known)
                1 -> BracketView(run, cur, picks, known)
                else -> {
                    val d = duel
                    if (d == null || scene == 0) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Pulsa «Continuar» para el siguiente combate", color = Color(0xFF9FB0D8), fontSize = 13.sp) }
                    else when (scene) {
                        1 -> VsScene(run, d, Tourney.ROUND_NAMES[Tourney.roundOf((cur).coerceAtMost(Tourney.TOTAL_MATCHES - 1))], revealed)
                        2 -> BattleScene(run, d, hpA, hpB, stA, stB, stg, statTxt, statSide, abilPop, pillLabel, abilSide, koSide, msg, popup, popEff, hitSide, shake, fx, fxOn, fxType, fxSide)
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
                        menu = false; if (!playing) { cur = Tourney.TOTAL_MATCHES; scene = 0; mode = 1; listRound = 5 }
                    })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Salir") }, onClick = { menu = false; onExit() })
                }
            }
        }
    }
}

private fun duelAt(run: Tourney.Run, i: Int): Tourney.Duel { val r = Tourney.roundOf(i); return run.rounds[r][i - Tourney.ROUND_OFFSET[r]] }
private fun roundLabel(r: Int) = if (r == 0) "Ronda previa" else "Ronda de ${Tourney.ROUND_NAMES[r]}"

private fun moveNote(m: Tourney.Move): String {
    val l = ArrayList<String>()
    if (m.kind == "status") {
        val s = m.sup
        val ail = Regex("ail:(\\d)").find(s)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return when {
            s.startsWith("heal:") -> "cura ${s.substringAfter(':')}% de PS"
            s == "rest" -> "duerme y cura todo"
            s.startsWith("w:") -> "cambia el clima"
            ail > 0 -> "provoca " + listOf("", "quemadura", "parálisis", "veneno", "sueño", "congelación", "confusión")[ail]
            s.startsWith("self:") -> "sube estadísticas"
            else -> "baja estadísticas"
        }
    }
    when (m.kind) {
        "charge1", "charge2" -> l.add("2 turnos")
        "recharge" -> l.add("recarga después")
        "selfko" -> l.add("se debilita")
        "fix20", "fix40", "lvl", "psy", "half" -> l.add("daño fijo")
        "counter", "mirror" -> l.add("devuelve el daño")
        "roll", "thrash" -> l.add("varios turnos")
    }
    if (m.ail > 0) l.add("${m.ailPct}% ${listOf("", "quemar", "paralizar", "envenenar", "dormir", "congelar")[m.ail]}")
    if (m.prio > 0) l.add("prioridad +${m.prio}")
    if (m.hitsMax > 1) l.add("${m.hitsMin}-${m.hitsMax} golpes")
    if (m.drain > 0) l.add("absorbe PS")
    if (m.drain < 0) l.add("retroceso")
    if (m.flinch > 0) l.add("${m.flinch}% amedrentar")
    if (m.crit > 0) l.add("crítico alto")
    if (m.acc < 100) l.add("${m.acc}% precisión")
    if (m.power >= 120) l.add("mucha potencia")
    return if (l.isEmpty()) (if (m.physical) "físico" else "especial") else l.take(2).joinToString(" · ")
}

@Composable
private fun TypeDots(types: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        types.forEach { t ->
            Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(typeColor(t)), contentAlignment = Alignment.Center) {
                Text((PokeData.TYPE_ES[t] ?: t).take(1), color = Color(0xFF10162E), fontSize = 9.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun MatchSide(run: Tourney.Run, idx: Int, shown: Boolean, pctTxt: String, won: Boolean, lost: Boolean, star: Boolean, left: Boolean, modifier: Modifier) {
    val mon = run.field[idx]
    Row(modifier.alpha(if (lost) 0.45f else 1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (left) { if (shown) PokeSprite(mon.dex, 62.dp) else Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) { Text("?", color = Color(0xFF9FB0D8), fontSize = 26.sp) } }
        Column(Modifier.weight(1f), horizontalAlignment = if (left) Alignment.Start else Alignment.End) {
            Text(if (shown) Species.name(mon.dex) + (if (star) " ★" else "") else "Por definir", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(pctTxt, color = if (won) Up else Color(0xFFB4C0DC), fontFamily = DockStyles.Minecraft, fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        if (!left) { if (shown) PokeSprite(mon.dex, 62.dp) else Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) { Text("?", color = Color(0xFF9FB0D8), fontSize = 26.sp) } }
    }
}

/** Tarjeta de un enfrentamiento: degradado por tipos, VS, probabilidades reveladas al jugarse y resumen del robo. */
@Composable
private fun MatchCard(run: Tourney.Run, round: Int, m: Int, cur: Int, picks: Map<Int, Int>, known: Boolean, modifier: Modifier) {
    val d = run.rounds[round][m]
    val idx = Tourney.ROUND_OFFSET[round] + m
    val played = idx < cur
    val next = idx == cur
    val a = run.field[d.a]; val b = run.field[d.b]
    val ca = if (known) typeColor(a.types.firstOrNull()) else Color(0xFF2A3560)
    val cb = if (known) typeColor(b.types.firstOrNull()) else Color(0xFF2A3560)
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.clip(shape).background(Panel).border(if (next) 2.dp else 0.dp, if (next) Color.White else Color.Transparent, shape)) {
        Box(Modifier.fillMaxWidth().height(88.dp).background(Brush.horizontalGradient(listOf(ca.copy(alpha = 0.5f), Color(0xFF10173A), cb.copy(alpha = 0.5f))))) {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val aWon = played && d.winner == d.a; val bWon = played && d.winner == d.b
                MatchSide(run, d.a, known, if (played) pct(d.pA) else "?", aWon, played && !aWon, picks.containsKey(d.a), true, Modifier.weight(1f))
                Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (played) { Text(if (aWon) "◀" else "▶", color = Up, fontSize = 11.sp); Text("GANÓ", color = Color(0xFF9FB0D8), fontSize = 8.sp, fontWeight = FontWeight.Bold) }
                    else Text("VS", color = Color(0xFF9FB0D8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                MatchSide(run, d.b, known, if (played) pct(1 - d.pA) else "?", bWon, played && !bWon, picks.containsKey(d.b), false, Modifier.weight(1f))
            }
        }
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (known) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { TypeDots(a.types); Spacer(Modifier.weight(1f)); TypeDots(b.types) }
            when {
                played -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (d.stat >= 0) {
                            val before = if (d.winner == d.a) d.sa[d.stat] else d.sb[d.stat]
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(Color(0x33FFD54A)).border(1.dp, Color(0x88FFD54A), RoundedCornerShape(6.dp)).padding(5.dp)) {
                                Text("STAT ROBADA", color = Color(0xFFE0C060), fontSize = 7.sp, fontWeight = FontWeight.Black)
                                Text("${Tourney.STAT_ES[d.stat].take(3).uppercase()} $before → ${d.value}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        d.stolenMove?.let { mv ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(Color(0x33FFD54A)).border(1.dp, Color(0x88FFD54A), RoundedCornerShape(6.dp)).padding(5.dp)) {
                                Text("ATAQUE ROBADO", color = Color(0xFFE0C060), fontSize = 7.sp, fontWeight = FontWeight.Black)
                                Text(mv.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1)
                            }
                        }
                    }
                    Text(howText(run, d), color = Color.White, fontSize = 10.sp)
                }
                next -> Text("Próximo combate · probabilidades al terminar", color = Color(0xFF7F8FB8), fontSize = 9.sp)
                else -> Text("Pendiente de jugarse", color = Color(0xFF7F8FB8), fontSize = 9.sp)
            }
        }
    }
}

/** Panel lateral: «N Quedan en pie», ronda y, tras cada combate, resumen del último. */
@Composable
private fun InfoPanel(run: Tourney.Run, cur: Int, alive: Int, compact: Boolean, modifier: Modifier) {
    val r = Tourney.roundOf(cur.coerceAtMost(Tourney.TOTAL_MATCHES - 1))
    val n = (cur + 1 - Tourney.ROUND_OFFSET[r]).coerceIn(1, Tourney.ROUND_SIZES[r])
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Panel).padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("$alive", color = Color.White, fontFamily = DockStyles.Minecraft, fontSize = 34.sp, fontWeight = FontWeight.Black)
            Column {
                Text("Quedan en pie", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
                Text(if (cur >= Tourney.TOTAL_MATCHES) "Torneo terminado" else roundLabel(r), color = Color(0xFF9FB0D8), fontSize = 11.sp)
                if (cur < Tourney.TOTAL_MATCHES) Text("combate $n de ${Tourney.ROUND_SIZES[r]}", color = Color(0xFF9FB0D8), fontSize = 11.sp)
            }
        }
        if (compact) return@Column
        val last = if (cur > 0) duelAt(run, cur - 1) else null
        if (last == null) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Arranca la previa", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                Text("La juegan los 62 con menos stats. Pasan 31 y se arma el cuadro de 32. El que gana se lleva la mejor stat y un ataque de cobertura.", color = Color(0xFFD0D8F0), fontSize = 12.sp)
            }
        } else {
            val w = run.field[last.winner]; val l = run.field[last.loser]
            val winSide = if (last.winner == last.a) 0 else 1
            val wStats = if (winSide == 0) last.sa else last.sb
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).border(1.dp, Edge, RoundedCornerShape(12.dp)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PokeSprite(w.dex, 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(Species.name(w.dex), color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
                        Text("le ganó a ${Species.name(l.dex)}", color = Color(0xFF9FB0D8), fontSize = 11.sp)
                    }
                    PokeSprite(l.dex, 28.dp, dim = true)
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFFF2F4FA)).padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(pct(if (winSide == 0) last.pA else 1 - last.pA), color = Color(0xFF10162E), fontFamily = DockStyles.Minecraft, fontSize = 20.sp, fontWeight = FontWeight.Black)
                    Column { Text("PROBABILIDAD DE GANAR", color = Color(0xFF3A4568), fontSize = 8.sp, fontWeight = FontWeight.Black); Text("Antes de este combate", color = Color(0xFF3A4568), fontSize = 9.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color(0x33FFD54A)).border(1.dp, Color(0x88FFD54A), RoundedCornerShape(8.dp)).padding(6.dp)) {
                        Text("STAT ROBADA", color = Color(0xFFE0C060), fontSize = 8.sp, fontWeight = FontWeight.Black)
                        if (last.stat >= 0) {
                            Text(Tourney.STAT_ES[last.stat], color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            Text("${wStats[last.stat]} → ${last.value}", color = Gold, fontFamily = DockStyles.Minecraft, fontSize = 15.sp, fontWeight = FontWeight.Black)
                            Text("Origen: ${Species.name(l.dex)}", color = Color(0xFF9FB0D8), fontSize = 9.sp)
                        } else Text("Ninguna le sirve", color = Color.White, fontSize = 11.sp)
                    }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color(0x33FFD54A)).border(1.dp, Color(0x88FFD54A), RoundedCornerShape(8.dp)).padding(6.dp)) {
                        Text("ATAQUE ROBADO", color = Color(0xFFE0C060), fontSize = 8.sp, fontWeight = FontWeight.Black)
                        if (last.stolenMove != null) {
                            Text(last.stolenMove.name, color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            Text("de ${Species.name(l.dex)} · reemplaza a ${last.droppedMove?.name ?: "—"}", color = Color(0xFF9FB0D8), fontSize = 9.sp)
                            Text("Aprovecha mejor sus stats actuales.", color = Color(0xFF7F8FB8), fontSize = 8.sp)
                        } else Text("Ninguno le sirve, no toma ninguno", color = Color.White, fontSize = 11.sp)
                    }
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).border(1.dp, Edge, RoundedCornerShape(8.dp)).padding(6.dp)) {
                    Text("CÓMO GANÓ", color = Color(0xFF7FB5F5), fontSize = 8.sp, fontWeight = FontWeight.Black)
                    Text(howText(run, last), color = Color.White, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun MatchesScreen(run: Tourney.Run, round: Int, cur: Int, picks: Map<Int, Int>, alive: Int, known: (Int, Int) -> Boolean) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 640.dp
        val cols = if (maxWidth > 420.dp) 2 else 1
        val list: @Composable (Modifier) -> Unit = { mod ->
            Column(mod.verticalScroll(rememberScrollState()).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (0 until Tourney.ROUND_SIZES[round]).chunked(cols).forEach { ids ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ids.forEach { m -> MatchCard(run, round, m, cur, picks, known(round, m), Modifier.weight(1f)) }
                        repeat(cols - ids.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            list(Modifier.weight(1f).fillMaxHeight())
            InfoPanel(run, cur, alive, false, Modifier.width(290.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 8.dp, top = 6.dp))
        } else Column(Modifier.fillMaxSize()) {
            InfoPanel(run, cur, alive, true, Modifier.fillMaxWidth().padding(top = 6.dp))
            list(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/** Cuadro completo: una columna por ronda. */
@Composable
private fun BracketView(run: Tourney.Run, cur: Int, picks: Map<Int, Int>, known: (Int, Int) -> Boolean) {
    val unit = 46.dp
    Row(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (r in 0..5) {
            Column(Modifier.width(112.dp).height(unit * 31), verticalArrangement = Arrangement.SpaceAround) {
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

private fun effLabel(e: Double) = when { e == 0.0 -> "no afecta"; e >= 2.0 -> "superefectivo"; e <= 0.5 -> "poco efectivo"; else -> "" }

private fun howText(run: Tourney.Run, d: Tourney.Duel): String {
    val wn = Species.name(run.field[d.winner].dex)
    val winSide = if (d.winner == d.a) 0 else 1
    val sb = StringBuilder()
    if (d.firstSide == winSide) sb.append("$wn tomó la iniciativa. ")
    d.finisher?.let { f ->
        val e = effLabel(f.eff)
        sb.append("$wn remató con ${f.move.name}${if (e.isNotEmpty()) ", $e" else ""}. ")
    }
    sb.append("Terminó con ${d.winHp} de ${d.winMax} PS.")
    return sb.toString()
}

private fun fxPalette(type: String): Pair<Color, Color> = when (type) {
    "fire" -> Color(0xFFF57C2B) to Color(0xFFFFD54A)
    "water" -> Color(0xFF4FA3F5) to Color(0xFFB9E4FF)
    "electric" -> Color(0xFFFFE04A) to Color.White
    "grass" -> Color(0xFF4CC24A) to Color(0xFFA8E86A)
    "ice" -> Color(0xFF9FE4F5) to Color.White
    "fighting" -> Color(0xFFE0532B) to Color(0xFFFFB38A)
    "poison" -> Color(0xFFA24FD0) to Color(0xFFD8A0F5)
    "ground" -> Color(0xFFB58A4A) to Color(0xFFE0C080)
    "flying" -> Color(0xFFC7D4FF) to Color.White
    "psychic" -> Color(0xFFF25A9A) to Color(0xFFFFB0D0)
    "bug" -> Color(0xFF9DC21F) to Color(0xFFD8F06A)
    "rock" -> Color(0xFFA89868) to Color(0xFFD8C898)
    "ghost" -> Color(0xFF6B4FA0) to Color(0xFFB59BE0)
    "dragon" -> Color(0xFF5A4FE0) to Color(0xFF9FD0FF)
    "dark" -> Color(0xFF5A4A6A) to Color(0xFF9A8AAA)
    "steel" -> Color(0xFFB8C4D0) to Color.White
    else -> Color.White to Color(0xFFCCCCCC)
}

private val CONTACT = setOf("normal", "fighting", "steel", "flying", "dark")

/** Animación del ataque según el tipo del movimiento: proyectil / rayo / tajos / rocas y el estallido al impactar. */
private fun DrawScope.drawMoveFx(type: String, t: Float, from: Offset, to: Offset) {
    val (c1, c2) = fxPalette(type)
    val travel = (t / 0.6f).coerceIn(0f, 1f)
    val hitP = ((t - 0.55f) / 0.45f).coerceIn(0f, 1f)
    val dx = to.x - from.x; val dy = to.y - from.y
    val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    val nx = -dy / len; val ny = dx / len
    fun at(p: Float, off: Float) = Offset(from.x + dx * p + nx * off, from.y + dy * p + ny * off)
    when (type) {
        "electric" -> if (t < 0.75f) {
            var prev = from
            for (i in 1..9) {
                val p = i / 9f
                val off = if (i == 9) 0f else (if (i % 2 == 0) 26f else -26f) * (0.6f + 0.4f * kotlin.math.sin(t * 50f + i))
                val q = at(p, off)
                drawLine(c1, prev, q, 10f); drawLine(Color.White, prev, q, 3f); prev = q
            }
        }
        "fire", "water", "grass", "ice", "poison", "bug", "ghost", "psychic", "dragon" -> {
            val n = if (type == "dragon") 14 else 9
            for (i in 0 until n) {
                val p = (travel - i * 0.045f).coerceIn(0f, 1f)
                if (p <= 0f || p >= 1f) continue
                val off = if (type == "psychic") 0f else kotlin.math.sin(i * 1.9f + p * 8f) * 16f
                val c = at(p, off)
                val col = if (i % 2 == 0) c1 else c2
                when (type) {
                    "water", "poison", "ghost" -> drawCircle(col, 9f + (i % 3) * 3f, c)
                    "fire" -> drawCircle(col, 16f - i * 0.8f, c)
                    "grass" -> rotate(i * 40f + p * 200f, c) { drawRect(col, Offset(c.x - 10f, c.y - 4f), Size(20f, 8f)) }
                    "ice" -> rotate(45f, c) { drawRect(col, Offset(c.x - 7f, c.y - 7f), Size(14f, 14f)) }
                    "bug" -> drawRect(col, Offset(c.x - 4f, c.y - 2f), Size(16f, 4f))
                    "psychic" -> drawCircle(col.copy(alpha = 0.7f), 8f + i * 4f, c, style = Stroke(4f))
                    else -> drawCircle(col, 15f - i * 0.6f, c)
                }
            }
        }
        "rock" -> for (i in 0 until 5) {
            val y = to.y - 230f + 230f * travel
            rotate(i * 33f + t * 300f, Offset(to.x + (i - 2) * 30f, y)) { drawRect(if (i % 2 == 0) c1 else c2, Offset(to.x + (i - 2) * 30f - 12f, y - 12f), Size(24f, 24f)) }
        }
        "ground" -> if (t > 0.2f) for (i in 0 until 5) {
            val up = kotlin.math.sin((t - 0.2f).coerceIn(0f, 0.8f) / 0.8f * 3.14f) * 70f
            drawRect(if (i % 2 == 0) c1 else c2, Offset(to.x + (i - 2) * 26f - 11f, to.y + 50f - up), Size(22f, 22f + up * 0.4f))
        }
        "flying", "dark" -> if (t > 0.3f) {
            val a = ((t - 0.3f) / 0.4f).coerceIn(0f, 1f)
            for (k in 0..2) drawLine((if (k == 1) c2 else c1).copy(alpha = 1f - hitP * 0.6f), Offset(to.x - 50f + k * 28f, to.y - 60f), Offset(to.x - 50f + k * 28f + 50f * a, to.y - 60f + 120f * a), 9f)
        }
    }
    if (hitP > 0f) {
        val r = 22f + 90f * hitP
        drawCircle(c1.copy(alpha = (1f - hitP) * 0.85f), r, to, style = Stroke(10f * (1f - hitP) + 2f))
        for (k in 0 until 8) {
            val ang = k * 0.7854f + 0.2f
            val ca = kotlin.math.cos(ang); val sa = kotlin.math.sin(ang)
            drawLine(c2.copy(alpha = 1f - hitP), Offset(to.x + ca * r * 0.45f, to.y + sa * r * 0.45f), Offset(to.x + ca * r * 1.15f, to.y + sa * r * 1.15f), 6f)
        }
        if (type == "steel" || type == "normal") drawCircle(Color.White.copy(alpha = (1f - hitP) * 0.5f), r * 0.6f, to)
    }
}

/** Pantalla "VS" diagonal con los colores de tipo de cada uno. */
@Composable
private fun VsScene(run: Tourney.Run, d: Tourney.Duel, roundName: String, revealed: Boolean) {
    val a = run.field[d.a]; val b = run.field[d.b]
    val ca = typeColor(a.types.firstOrNull())
    var cb = typeColor(b.types.firstOrNull())
    if (a.types.firstOrNull() == b.types.firstOrNull()) cb = if (b.types.size > 1) typeColor(b.types[1]) else androidx.compose.ui.graphics.lerp(cb, Color(0xFFD9B83A), 0.6f)
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
        val w = maxWidth; val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val x = size.width * 0.54f; val skew = size.width * 0.05f
            drawRect(Color(0xFF0B1230))
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(x + skew, 0f); lineTo(x - skew, size.height); lineTo(0f, size.height); close() }, Brush.verticalGradient(listOf(ca.copy(alpha = 0.95f), ca.copy(alpha = 0.55f))))
            drawPath(Path().apply { moveTo(x + skew + 14f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height); lineTo(x - skew + 14f, size.height); close() }, Brush.verticalGradient(listOf(cb.copy(alpha = 0.95f), cb.copy(alpha = 0.55f))))
        }
        val spr = minOf(w * 0.40f, h * 0.62f) * 1.25f
        Box(Modifier.align(Alignment.TopStart).padding(start = w * 0.05f, top = h * 0.06f)) { PokeSprite(a.dex, spr) }
        Box(Modifier.align(Alignment.TopEnd).padding(end = w * 0.05f, top = h * 0.06f)) { PokeSprite(b.dex, spr) }
        Text("VS", color = Color.White, fontFamily = DockStyles.Minecraft, fontSize = 40.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center).padding(bottom = h * 0.12f))
        Text("Ronda $roundName", color = Color(0xFF3A2A00), fontWeight = FontWeight.Black, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(Gold).padding(horizontal = 14.dp, vertical = 4.dp))
        for (side in 0..1) {
            val mon = if (side == 0) a else b
            val mv = if (side == 0) d.ma else d.mb
            Column(Modifier.align(if (side == 0) Alignment.BottomStart else Alignment.BottomEnd).padding(10.dp).width(w * 0.46f), horizontalAlignment = if (side == 0) Alignment.Start else Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("PROBABILIDAD DE GANAR", color = Color.White.copy(alpha = 0.8f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Text(if (revealed) pct(if (side == 0) d.pA else 1 - d.pA) else "?", color = Color.White, fontFamily = DockStyles.Minecraft, fontSize = 18.sp)
                Text(Species.name(mon.dex), color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp, maxLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { mon.types.forEach { TypeChip(it, small = true) } }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    mv.forEach { m -> Text(m.name, color = Color.White, fontSize = 8.sp, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(typeColor(m.type).copy(alpha = 0.55f)).padding(horizontal = 4.dp, vertical = 2.dp)) }
                }
            }
        }
    }
}

@Composable
private fun HpBox(name: String, types: List<String>, ability: String, status: Int, stages: IntArray, hp: Int, max: Int, showNumbers: Boolean, modifier: Modifier) {
    val shown by animateIntAsState(hp, tween(450), label = "hp")
    val f = (shown.toFloat() / max).coerceIn(0f, 1f)
    Column(modifier.width(150.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFF7F7F2)).border(2.dp, Color(0xFF2C3550), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, color = Color(0xFF1B2238), fontWeight = FontWeight.Black, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f), overflow = TextOverflow.Ellipsis)
            if (status and 16 != 0) Text("CNF", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(end = 3.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFC060A8)).padding(horizontal = 3.dp))
            if (status and 15 > 0) {
                val (lab, col) = when (status and 15) { 1 -> "QUE" to Color(0xFFE8702A); 2 -> "PAR" to Color(0xFFD8B820); 3 -> "ENV" to Color(0xFFA040A0); 4 -> "DOR" to Color(0xFF7A8090); else -> "CON" to Color(0xFF58B8D8) }
                Text(lab, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(end = 3.dp).clip(RoundedCornerShape(3.dp)).background(col).padding(horizontal = 3.dp))
            }
            types.forEach { Box(Modifier.padding(start = 3.dp).size(10.dp).clip(RoundedCornerShape(3.dp)).background(typeColor(it))) }
        }
        if (stages.any { it != 0 }) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val labs = listOf("ATQ", "DEF", "AE", "DE", "VEL")
            stages.forEachIndexed { i, v -> if (v != 0) Text("${labs[i]}${if (v > 0) "▲" else "▼"}${Math.abs(v)}", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(if (v > 0) Color(0xFF2E9E4F) else Color(0xFFC03A3A)).padding(horizontal = 2.dp)) }
        }
        if (ability.isNotEmpty()) Text(ability, color = Color(0xFF5A6A8A), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PS", color = Color(0xFFE0A21B), fontSize = 9.sp, fontWeight = FontWeight.Black)
            Box(Modifier.padding(start = 4.dp).weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF3A4254))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(if (f > 0.5f) Color(0xFF3FD060) else if (f > 0.2f) Color(0xFFF0C030) else Color(0xFFF05A3A)))
            }
        }
        if (showNumbers) Text("$shown / $max", color = Color(0xFF1B2238), fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
    }
}

/** Combate en el estadio pixelado: público, césped, plataformas, cajas de PS, animación del ataque y barra de mensajes. */
@Composable
private fun BattleScene(
    run: Tourney.Run, d: Tourney.Duel, hpA: Int, hpB: Int, stA: Int, stB: Int, stg: IntArray, statTxt: String, statSide: Int, abilPop: String, pillLabel: String, abilSide: Int, koSide: Int, msg: String, popup: String, popEff: String, hitSide: Int, shake: Animatable<Float, *>,
    fx: Animatable<Float, *>, fxOn: Boolean, fxType: String, fxSide: Int,
) {
    val a = run.field[d.a]; val b = run.field[d.b]
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
        val w = maxWidth; val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val W = size.width; val H = size.height
            drawRect(Color.Black)
            fun plat(cx: Float, cy: Float, rx: Float, ry: Float) {
                drawOval(Color(0xFF1E2230), Offset(cx - rx, cy - ry + 4f), Size(rx * 2, ry * 2))
                drawOval(Color(0xFF0E1018), Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2))
            }
            plat(W * 0.70f, H * 0.56f, W * 0.17f, H * 0.032f)
            plat(W * 0.27f, H * 0.77f, W * 0.22f, H * 0.045f)
        }
        // letrero LED: el texto "quién vs quién" corre de izquierda a derecha
        val ledText = "MUNDIAL DE ${Tourney.regions[run.region].name.uppercase()}   ★   ${Species.name(a.dex).uppercase()}  VS  ${Species.name(b.dex).uppercase()}   ★   ¡SUERTE A TODOS!   ★   "
        val led = rememberInfiniteTransition(label = "led")
        val ledP by led.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "ledp")
        var ledW by remember { mutableIntStateOf(1) }
        Box(Modifier.align(Alignment.TopStart).offset(y = h * 0.42f).fillMaxWidth().height(22.dp).background(Color.Black).border(1.dp, Color(0xFF3A2A00)).clipToBounds()) {
            Text(ledText.repeat(6), color = Color(0xFFFFB000), fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false,
                modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true).onSizeChanged { ledW = (it.width / 6).coerceAtLeast(1) }
                    .graphicsLayer { translationX = -ledW * 3f + ledW * ledP }.align(Alignment.CenterStart))
        }
        val sb = minOf(w * 0.34f, h * 0.42f); val sa = minOf(w * 0.40f, h * 0.50f)
        val contact = fxType in CONTACT
        @Composable
        fun Sprite(mon: Tourney.Mon, size: Dp, cx: Dp, feet: Dp, side: Int, dir: Float) {
            val ko by animateFloatAsState(if (koSide == side) 1f else 0f, tween(800), label = "ko")
            Box(
                Modifier.offset(x = cx - size / 2, y = feet - size + size * 0.14f).graphicsLayer {
                    val s = shake.value
                    var tx = if (hitSide == 1 - side) s * 10f * kotlin.math.sin(s * 40f) else if (hitSide == side) s * 30f * dir else 0f
                    if (fxOn && fxSide == side && contact) tx += dir * 70f * kotlin.math.sin(fx.value * 3.14f)
                    translationX = tx
                    alpha = (if (hitSide == 1 - side) 1f - 0.5f * s else 1f) * (1f - ko)
                    translationY = ko * 80f
                },
            ) { PokeSprite(mon.dex, size) }
        }
        Sprite(b, sb, w * 0.70f, h * 0.56f, 1, -1f)
        Sprite(a, sa, w * 0.27f, h * 0.77f, 0, 1f)
        if (fxOn) Canvas(Modifier.fillMaxSize()) {
            val W = size.width; val H = size.height
            val aPos = Offset(W * 0.27f, H * 0.60f); val bPos = Offset(W * 0.70f, H * 0.40f)
            drawMoveFx(fxType, fx.value, if (fxSide == 0) aPos else bPos, if (fxSide == 0) bPos else aPos)
        }
        HpBox(Species.name(b.dex), b.types, b.abilityEs + (if (d.iB.isNotEmpty()) " · ${d.iB}" else ""), stB, stg.copyOfRange(5, 10), hpB, d.max1, false, Modifier.align(Alignment.TopStart).padding(8.dp))
        HpBox(Species.name(a.dex), a.types, a.abilityEs + (if (d.iA.isNotEmpty()) " · ${d.iA}" else ""), stA, stg.copyOfRange(0, 5), hpA, d.max0, true, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = h * 0.16f + 6.dp))
        if (popup.isNotEmpty() || popEff.isNotEmpty()) {
            val vx = if (hitSide == 0) w * 0.70f else w * 0.27f
            val vy = if (hitSide == 0) h * 0.30f else h * 0.50f
            Column(Modifier.offset(x = vx - 50.dp, y = vy - 30.dp).width(100.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (popup.isNotEmpty()) Text(popup, color = Color.White, fontFamily = DockStyles.Minecraft, fontSize = 32.sp, fontWeight = FontWeight.Black)
                if (popEff.isNotEmpty()) Text(popEff, color = Gold, fontWeight = FontWeight.Black, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        }
        if (hitSide >= 0 && (popEff.startsWith("Muy") || popEff.contains("crítico"))) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = shake.value * 0.28f)))
        if (statTxt.isNotEmpty()) {
            val sx = if (statSide == 0) w * 0.27f else w * 0.70f
            val sy = if (statSide == 0) h * 0.50f else h * 0.30f
            val up = statTxt.contains("▲")
            Text(statTxt, color = if (up) Color(0xFF6BFF8A) else Color(0xFFFF6B6B), fontWeight = FontWeight.Black, fontSize = 15.sp,
                modifier = Modifier.offset(x = sx - 50.dp, y = sy - 30.dp).width(100.dp).background(Color(0x99000000), RoundedCornerShape(6.dp)).padding(2.dp), textAlign = TextAlign.Center)
        }
        val pk by animateFloatAsState(if (abilPop.isNotEmpty()) 1f else 0f, tween(220), label = "pill")
        if (pk > 0.01f) Box(
            (if (abilSide == 1) Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 62.dp) else Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = h * 0.16f + 74.dp))
                .graphicsLayer { alpha = pk; scaleX = 0.7f + 0.3f * pk; scaleY = 0.7f + 0.3f * pk }
                .clip(RoundedCornerShape(6.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF1B1F3A), Color(0xFF4B2C7A)))).border(2.dp, Gold, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
        ) { Column { Text(pillLabel, color = Color(0xFFB9A8E8), fontSize = 8.sp, fontWeight = FontWeight.Bold); Text(abilPop.uppercase(), color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Black) } }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(h * 0.14f).background(Color(0xFF263A63)).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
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
        if (tag != null) Text(tag, color = Gold, fontSize = 7.sp, fontWeight = FontWeight.Black, maxLines = 2, modifier = Modifier.width(40.dp))
    }
}

@Composable
private fun MoveTile(m: Tourney.Move, hot: Boolean, struck: Boolean, tag: String?, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF0E1431)).border(if (hot) 1.5.dp else 0.dp, if (hot) Gold else Color.Transparent, RoundedCornerShape(8.dp)).padding(5.dp).alpha(if (struck) 0.45f else 1f),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(typeColor(m.type)), contentAlignment = Alignment.Center) {
            Text((PokeData.TYPE_ES[m.type] ?: m.type).take(1), color = Color(0xFF10162E), fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
        Column(Modifier.weight(1f)) {
            Text(m.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (tag != null) tag else moveNote(m), color = if (tag != null) Gold else Color(0xFF8FA0C8), fontSize = 8.sp, maxLines = 1, fontWeight = if (tag != null) FontWeight.Black else FontWeight.Normal)
        }
        Text(if (m.kind == "status") "—" else "${m.power}", color = Color(0xFFB4C0DC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

/** "X le roba a Y": tarjetas de estadísticas y movimientos con la animación del robo, y los cuadros de resumen. */
@Composable
private fun StealScene(run: Tourney.Run, d: Tourney.Duel) {
    val w = run.field[d.winner]; val l = run.field[d.loser]
    val winSide = if (d.winner == d.a) 0 else 1
    val wStats = if (winSide == 0) d.sa else d.sb
    val lStats = if (winSide == 0) d.sb else d.sa
    val wMoves = if (winSide == 0) d.ma else d.mb
    val lMoves = if (winSide == 0) d.mb else d.ma
    val t = remember(d) { Animatable(0f) }
    LaunchedEffect(d) { delay(700); t.animateTo(1f, tween(1100)) }
    val sumBefore = wStats.sum()
    val diff = if (d.stat >= 0) d.value - wStats[d.stat] else 0
    val wName = Species.name(w.dex); val lName = Species.name(l.dex)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (d.stat >= 0) "$wName le roba a $lName" else "$wName gana, pero no hay nada que robar", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp, textAlign = TextAlign.Center)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val bw = maxWidth
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (side in 0..1) {
                    val mon = if (side == 0) l else w
                    val win = side == 1
                    val stats = if (win) wStats else lStats
                    val moves = if (win) wMoves else lMoves
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Panel).border(if (win) 2.dp else 1.dp, if (win) Gold else Edge, RoundedCornerShape(12.dp)).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PokeSprite(mon.dex, 64.dp)
                            Column {
                                Text(Species.name(mon.dex), color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1)
                                Text(if (win) "Ganó y elige" else "Eliminado", color = Color(0xFF9FB0D8), fontSize = 10.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { mon.types.forEach { TypeChip(it, small = true) } }
                            }
                        }
                        for (k in 0..5) {
                            val here = d.stat == k
                            val v = if (win && here) (wStats[k] + (diff * t.value).toInt()) else stats[k]
                            StatRow(Tourney.STAT_ES[k], STAT_COL[k], v, here, here && !win, if (win && here) "ROBADA de $lName" else null)
                        }
                        Spacer(Modifier.height(2.dp))
                        moves.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                pair.forEach { mv ->
                                    val isNew = win && d.stolenMove === mv
                                    val taken = !win && d.stolenMove?.name == mv.name
                                    MoveTile(mv, hot = isNew || taken, struck = false, tag = if (isNew) "NUEVO" else if (taken) "ROBADO" else null, modifier = Modifier.weight(1f))
                                }
                                if (pair.size < 2) Spacer(Modifier.weight(1f))
                            }
                        }
                        if (win && d.stolenMove != null && d.droppedMove != null) MoveTile(d.droppedMove, hot = false, struck = true, tag = "SUELTA", modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            // la estadística "vuela" de la tarjeta del eliminado a la del ganador
            if (d.stat >= 0 && t.value in 0.02f..0.98f) {
                Row(
                    Modifier.offset(x = bw * (0.22f + 0.56f * t.value) - 60.dp, y = 150.dp - (40f * kotlin.math.sin(t.value * 3.14f)).dp).clip(RoundedCornerShape(10.dp)).background(Gold).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PokeSprite(l.dex, 22.dp)
                    Text("${Tourney.STAT_ES[d.stat].take(3).uppercase()} ${wStats[d.stat]} → ${d.value} (+$diff)", color = Color(0xFF10162E), fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
            }
        }
        // robo enorme
        if (d.stat >= 0 && diff >= 40) Column(Modifier.fillMaxWidth().alpha(t.value).clip(RoundedCornerShape(12.dp)).background(Color(0xEE0E1431)).border(2.dp, Gold, RoundedCornerShape(12.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("ROBO ENORME", color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Black)
            Text("¡+$diff en ${Tourney.STAT_ES[d.stat]}!", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
            Text("$wName pasa de ${wStats[d.stat]} a ${d.value} tras ganarle a $lName.", color = Color(0xFFD0D8F0), fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Robada · ${Tourney.STAT_ES[d.stat].take(3).uppercase()} ${wStats[d.stat]} → ${d.value}", color = Color(0xFFE0A070), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                d.stolenMove?.let { Text("Robado · ${it.name}", color = Color(0xFFE0A070), fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            }
        }
        // cuadros de resumen
        Row(Modifier.fillMaxWidth().alpha(t.value), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Panel).border(1.dp, Edge, RoundedCornerShape(10.dp)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("ESTADÍSTICA ROBADA", color = Color(0xFF9FB0D8), fontSize = 8.sp, fontWeight = FontWeight.Black)
                if (d.stat >= 0) {
                    Text("${Tourney.STAT_ES[d.stat]}:  ${wStats[d.stat]} → ${d.value}  (+$diff)", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Text("Suma de estadísticas:  $sumBefore → ${sumBefore + diff}", color = Color.White, fontSize = 11.sp)
                } else Text("Ninguna le sirve", color = Color.White, fontSize = 12.sp)
            }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Panel).border(1.dp, Edge, RoundedCornerShape(10.dp)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("MOVIMIENTO ROBADO", color = Color(0xFF9FB0D8), fontSize = 8.sp, fontWeight = FontWeight.Black)
                if (d.stolenMove != null) {
                    Text("${d.stolenMove.name}  (${if (d.stolenMove.kind == "status") "apoyo" else d.stolenMove.power.toString()})", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Text("Sustituye a ${d.droppedMove?.name ?: "—"}", color = Color.White, fontSize = 11.sp)
                } else Text("Ninguno le sirve, no toma ninguno", color = Color.White, fontSize = 12.sp)
                if (d.stolenItem != null) Text("OBJETO ROBADO: ${d.stolenItem}" + (d.droppedItem?.let { " (sustituye a $it)" } ?: ""), color = Color(0xFF8FE0A0), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1.3f).clip(RoundedCornerShape(10.dp)).background(Panel).border(1.dp, Edge, RoundedCornerShape(10.dp)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("CÓMO GANÓ", color = Color(0xFF9FB0D8), fontSize = 8.sp, fontWeight = FontWeight.Black)
                Text(howText(run, d), color = Color.White, fontSize = 11.sp)
            }
        }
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

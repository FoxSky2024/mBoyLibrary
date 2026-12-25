package app.gbalibrary.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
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
private val PIX get() = DockStyles.Minecraft
private val STAT_COL = listOf(Color(0xFFFF5959), Color(0xFFF5AC78), Color(0xFF7FD4FF), Color(0xFFB58CFF), Color(0xFFA7DB8D), Color(0xFFFA92B2))

private fun oddsText(o: Double) = "x" + (Math.round(o * 10.0) / 10.0).toString()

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
    BackHandler {
        collect()
        if (phase == 0) onBack() else { phase = 0; newField() }
    }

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
        ScreenHeader("Torneo Battle Royale", { collect(); if (phase == 0) onBack() else { phase = 0; newField() } }) {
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
                Text("Elige hasta ${Tourney.MAX_PICKS} Pokémon. Si tu elegido gana el torneo cobras la apuesta × cuota; si no, la pierdes.", color = p.dim, fontSize = 11.sp)
                for (g in 0..1) {
                    Text("GRUPO ${"AB"[g]}", color = Gold, fontFamily = PIX, fontSize = 13.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (k in 0..3) {
                            val i = g * 4 + k
                            FighterCard(r.field[i], r.odds[i], picks[i], Modifier.weight(1f)) {
                                Sfx.click()
                                picks = when {
                                    picks.containsKey(i) -> picks - i
                                    picks.size < Tourney.MAX_PICKS -> picks + (i to stake)
                                    else -> { msg = "Máximo ${Tourney.MAX_PICKS} Pokémon"; picks }
                                }
                            }
                        }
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
                    Text("Otros 8", color = p.text, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(p.card).clickable { Sfx.click(); newField() }.padding(horizontal = 12.dp, vertical = 10.dp))
                }
                msg?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp) }
            }
            phase == 1 -> TourneyShow(r) { phase = 2; collect() }
            else -> TourneyResult(r, picks, pending = 0, totalBet = totalBet,
                onAgain = { phase = 0; newField() }, onExit = onBack)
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
            .clickable { onClick() }.padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PokeSprite(m.dex, 56.dp)
        Text(Species.name(m.dex), color = p.text, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(oddsText(odds), color = Gold, fontFamily = PIX, fontSize = 14.sp)
        if (stake != null) Row(verticalAlignment = Alignment.CenterVertically) { PawIcon(11.dp, Gold); Text(" $stake", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        else Spacer(Modifier.height(14.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Reproducción del torneo (estilo "Battle Royale": cuadro a la izquierda, escenario, estadísticas robadas a la derecha)
// ---------------------------------------------------------------------------------------------

@Composable
private fun StageBg(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF070B24), Color(0xFF1B2A5E), Color(0xFF3B3F8C)), 0f, h * 0.75f))
        val rnd = java.util.Random(5)
        repeat(70) { drawRect(Color.White.copy(alpha = 0.25f + rnd.nextFloat() * 0.6f), Offset(rnd.nextFloat() * w, rnd.nextFloat() * h * 0.45f), Size(3f, 3f)) }
        // gradas con público
        val crowd = listOf(Color(0xFFB04A6A), Color(0xFF4A7AB0), Color(0xFFE0B04A), Color(0xFF6AB04A), Color(0xFF8A5AC8))
        val top = h * 0.58f
        drawRect(Color(0xFF14183A), Offset(0f, top - 6f), Size(w, h * 0.16f))
        val step = 9f
        var row = 0
        var y = top
        while (y < h * 0.72f) {
            var x = if (row % 2 == 0) 0f else step / 2
            while (x < w) { drawRect(crowd[((x / step).toInt() + row * 3) % crowd.size].copy(alpha = 0.75f), Offset(x, y), Size(5f, 5f)); x += step }
            y += step; row++
        }
        // césped
        val gy = h * 0.72f
        drawRect(Color(0xFF1E6B33), Offset(0f, gy), Size(w, h - gy))
        var sx = 0f; var alt = false
        while (sx < w) { if (alt) drawRect(Color(0xFF247A3B), Offset(sx, gy), Size(40f, h - gy)); sx += 40f; alt = !alt }
    }
}

@Composable
private fun Frame(dex: Int, fighting: Boolean, out: Boolean, size: Dp = 46.dp) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.size(size).alpha(if (out) 0.35f else 1f).clip(shape).background(Color(0xFF2A3A66)).border(if (fighting) 3.dp else 2.dp, if (fighting) Gold else Color(0xFF8FA3B3), shape),
        contentAlignment = Alignment.Center,
    ) { PokeSprite(dex, size - 6.dp, dim = false) }
}

/** Columna de iconos con las llaves y la flecha dorada hacia el escenario. */
@Composable
private fun Bracket(members: List<Int>, run: Tourney.Run, fa: Int, fb: Int, out: Set<Int>) {
    val cell = 46.dp; val gap = 8.dp
    val total = (cell + gap) * members.size - gap
    Box(Modifier.width(cell + 56.dp).height(total)) {
        Canvas(Modifier.fillMaxSize()) {
            val c = cell.toPx(); val g = gap.toPx(); val stroke = Stroke(width = 3f)
            val ys = members.indices.map { it * (c + g) + c / 2 }
            val line = Color(0xFFE8EEF5)
            val x1 = c + 4f; val x2 = c + 22f; val x3 = c + 38f
            if (members.size == 4) {
                for (k in 0..1) {
                    val a = ys[k * 2]; val b = ys[k * 2 + 1]
                    val path = Path().apply { moveTo(c, a); lineTo(x2, a); lineTo(x2, b); lineTo(c, b) }
                    drawPath(path, line, style = stroke)
                }
                val m0 = (ys[0] + ys[1]) / 2; val m1 = (ys[2] + ys[3]) / 2
                drawLine(line, Offset(x2, m0), Offset(x3, m0), 3f); drawLine(line, Offset(x2, m1), Offset(x3, m1), 3f)
                drawLine(line, Offset(x3, m0), Offset(x3, m1), 3f)
                val my = (m0 + m1) / 2
                val ar = Path().apply { moveTo(x3, my - 12f); lineTo(size.width, my); lineTo(x3, my + 12f); close() }
                drawPath(ar, Gold)
                drawRect(Gold, Offset(x3 - 4f, my - 4f), Size(10f, 8f))
            } else {
                val a = ys[0]; val b = ys[1]
                drawPath(Path().apply { moveTo(c, a); lineTo(x2, a); lineTo(x2, b); lineTo(c, b) }, line, style = stroke)
                val my = (a + b) / 2
                drawLine(line, Offset(x2, my), Offset(x3, my), 3f)
                drawPath(Path().apply { moveTo(x3, my - 12f); lineTo(size.width, my); lineTo(x3, my + 12f); close() }, Gold)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            members.forEach { Frame(run.field[it].dex, it == fa || it == fb, it in out, cell) }
        }
    }
}

@Composable
private fun StatPanels(items: List<Triple<Int, Int, Int>>, run: Tourney.Run, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { (stat, value, victim) ->
            androidx.compose.runtime.key(stat, victim) {
                var shown by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { shown = true }
                AnimatedVisibility(shown, enter = slideInHorizontally(tween(350)) { it } + fadeIn(tween(350))) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Frame(run.field[victim].dex, fighting = false, out = false, size = 40.dp)
                        Column {
                            Text(Tourney.STAT_ES[stat], color = STAT_COL[stat], fontFamily = PIX, fontSize = 12.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("$value", color = Gold, fontFamily = PIX, fontSize = 26.sp, fontWeight = FontWeight.Black)
                                Text("▲", color = Up, fontSize = 18.sp)
                            }
                            Box(Modifier.width(96.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x55FFFFFF))) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth((value / 255f).coerceIn(0.05f, 1f)).background(STAT_COL[stat]))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Fighter(dex: Int, name: String, hp: Float, size: Dp, out: Boolean, dir: Int, shake: Animatable<Float, *>, victim: Boolean, attacker: Boolean, dmgTxt: String) {
    val flip = remember { dir }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.alpha(if (out) 0.25f else 1f).graphicsLayer {
                    val s = shake.value
                    translationX = when {
                        victim -> s * 10f * kotlin.math.sin(s * 40f)
                        attacker -> s * 26f * flip
                        else -> 0f
                    }
                    alpha = if (victim) 1f - 0.5f * s else 1f
                },
            ) { PokeSprite(dex, size) }
            if (victim && dmgTxt.isNotEmpty()) Text(dmgTxt, color = Color(0xFFFF5959), fontFamily = PIX, fontSize = 20.sp, modifier = Modifier.graphicsLayer { alpha = shake.value; translationY = -40f * (1f - shake.value) - 30f })
        }
        Text(name, color = Color.White, fontFamily = PIX, fontSize = 12.sp, maxLines = 1)
        Box(Modifier.width(size).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x88000000))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(hp.coerceIn(0f, 1f)).background(if (hp > 0.5f) Up else if (hp > 0.2f) Gold else Color(0xFFFF5959)))
        }
    }
}

@Composable
private fun TourneyShow(run: Tourney.Run, onDone: () -> Unit) {
    var skip by remember { mutableStateOf(false) }
    var stage by remember { mutableIntStateOf(0) }
    var members by remember { mutableStateOf(run.groups[0].members.toList()) }
    var fa by remember { mutableIntStateOf(-1) }
    var fb by remember { mutableIntStateOf(-1) }
    var hpA by remember { mutableFloatStateOf(1f) }
    var hpB by remember { mutableFloatStateOf(1f) }
    var out by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var stolen by remember { mutableStateOf<Map<Int, List<Triple<Int, Int, Int>>>>(emptyMap()) }
    var focus by remember { mutableIntStateOf(-1) }
    var caption by remember { mutableStateOf("") }
    var hitSide by remember { mutableIntStateOf(-1) }
    var hitTick by remember { mutableIntStateOf(0) }
    var dmgTxt by remember { mutableStateOf("") }
    var champ by remember { mutableIntStateOf(-1) }
    val shake = remember { Animatable(0f) }
    val name = { i: Int -> Species.name(run.field[i].dex).uppercase() }

    LaunchedEffect(hitTick) { if (hitTick > 0) { shake.snapTo(1f); shake.animateTo(0f, tween(if (skip) 40 else 320)) } }
    LaunchedEffect(Unit) {
        suspend fun w(ms: Long) = delay(if (skip) 15L else ms)
        suspend fun playDuel(d: Tourney.Duel) {
            fa = d.a; fb = d.b; hpA = 1f; hpB = 1f; hitSide = -1; focus = d.a
            caption = "${name(d.a)}  VS  ${name(d.b)}"
            w(1100)
            for (h in d.hits) {
                hitSide = h.side; dmgTxt = (if (h.crit) "¡" else "") + "-" + h.dmg
                hpA = h.hp0 / 1000f; hpB = h.hp1 / 1000f
                hitTick++
                w(400)
            }
            out = out + d.loser
            caption = "¡${name(d.winner)} GANA!"
            w(800)
            focus = d.winner
            if (d.stat >= 0) {
                stolen = stolen + (d.winner to (stolen[d.winner].orEmpty() + Triple(d.stat, d.value, d.loser)))
                caption = "${name(d.winner)} ROBA ${Tourney.STAT_ES[d.stat]}"
                w(1300)
            }
        }
        for (g in 0..1) {
            stage = g; members = run.groups[g].members.toList(); out = emptySet(); fa = -1; fb = -1; focus = -1
            caption = "GRUPO ${"AB"[g]}"; w(1500)
            for (d in run.groups[g].duels) playDuel(d)
            caption = "¡${name(run.groups[g].winner)} PASA A LA FINAL!"; w(1600)
        }
        stage = 2; members = listOf(run.groups[0].winner, run.groups[1].winner); out = emptySet(); fa = -1; fb = -1
        caption = "¡GRAN FINAL!"; w(1800)
        playDuel(run.finalDuel)
        champ = run.champion
        caption = "¡CAMPEÓN: ${name(run.champion)}!"; w(2600)
        onDone()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 520.dp
        StageBg(Modifier.fillMaxSize())
        val spr = if (wide) 120.dp else 96.dp
        val panelItems = stolen[focus].orEmpty()
        val stageContent: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (fa >= 0 && fb >= 0) {
                    Fighter(run.field[fa].dex, name(fa), hpA, spr, fa in out, 1, shake, victim = hitSide == 1, attacker = hitSide == 0, dmgTxt = dmgTxt)
                    Spacer(Modifier.width(if (wide) 36.dp else 12.dp))
                    Fighter(run.field[fb].dex, name(fb), hpB, spr, fb in out, -1, shake, victim = hitSide == 0, attacker = hitSide == 1, dmgTxt = dmgTxt)
                } else if (champ >= 0) {
                    PokeSprite(run.field[champ].dex, spr * 1.3f)
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 44.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Bracket(members, run, fa, fb, out)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { stageContent() }
                StatPanels(panelItems, run, Modifier.width(170.dp))
            }
        } else {
            Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 44.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Bracket(members, run, fa, fb, out)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { stageContent() }
                }
                StatPanels(panelItems, run, Modifier.fillMaxWidth().height(120.dp))
            }
        }
        Text(caption, color = Color.White, fontFamily = PIX, fontSize = 17.sp, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 14.dp, vertical = 5.dp))
        Text(if (stage < 2) "GRUPO ${"AB"[stage]}" else "FINAL", color = Gold, fontFamily = PIX, fontSize = 12.sp, modifier = Modifier.align(Alignment.TopStart).padding(12.dp))
        if (!skip) Text("Saltar ▶▶", color = Color.White, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(50)).background(Color(0x66000000)).clickable { skip = true }.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

@Composable
private fun TourneyResult(run: Tourney.Run, picks: Map<Int, Int>, pending: Int, totalBet: Int, onAgain: () -> Unit, onExit: () -> Unit) {
    val p = LocalPalette.current
    val champ = run.champion
    var win = 0
    picks.forEach { (i, s) -> if (i == champ) win += Math.round(s * run.odds[i]).toInt() }
    val net = win - totalBet
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("CAMPEÓN", color = Gold, fontFamily = PIX, fontSize = 18.sp)
        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Gold.copy(alpha = 0.15f)).border(2.dp, Gold, RoundedCornerShape(16.dp)).padding(8.dp)) { PokeSprite(run.field[champ].dex, 110.dp) }
        Text(Species.name(run.field[champ].dex), color = p.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (s in 0..5) {
                val base = run.field[champ].stats[s]; val fin = run.finalStats[champ][s]
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Tourney.STAT_ES[s], color = STAT_COL[s], fontFamily = PIX, fontSize = 9.sp)
                    Text("$fin", color = if (fin > base) Up else p.text, fontFamily = PIX, fontSize = 15.sp)
                    if (fin > base) Text("▲", color = Up, fontSize = 10.sp)
                }
            }
        }
        picks.forEach { (i, s) ->
            val ok = i == champ
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.card).padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PokeSprite(run.field[i].dex, 36.dp)
                Text(Species.name(run.field[i].dex), color = p.text, modifier = Modifier.weight(1f), maxLines = 1)
                Text(if (ok) "+${Math.round(s * run.odds[i])}" else "-$s", color = if (ok) Up else Color(0xFFFF6B6B), fontFamily = PIX, fontSize = 16.sp)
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

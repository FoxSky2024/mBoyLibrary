package app.gbalibrary.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

private val HEX_NAMES = arrayOf("PS", "Ataque", "Defensa", "Velocidad", "Def. esp.", "Ataq. esp.")
// de arriba en sentido horario: PS, Ataque, Defensa, Velocidad, Def. esp., Ataq. esp. (indices del orden PS, Atk, Def, AtE, DeE, Vel)
private val HEX_ORDER = intArrayOf(0, 1, 2, 5, 4, 3)
// naturaleza: sube n/5 y baja n%5 sobre (Atk, Def, Vel, AtE, DeE)
private val NAT_STAT = intArrayOf(1, 2, 5, 3, 4)

/** Estadisticas en rombo (hexagono) como en los juegos recientes. [vals] va en orden PS, Atk, Def, AtE, DeE, Vel. */
@Composable
fun StatHex(vals: IntArray, max: Int, nature: Int = -1, hp: Int = -1, accent: Color, valueColor: Color, modifier: Modifier = Modifier) {
    if (vals.size < 6) return
    val label = Color(0xFFFFC21A)
    val up = if (nature in 0..24 && nature / 5 != nature % 5) NAT_STAT[nature / 5] else -1
    val down = if (nature in 0..24 && nature / 5 != nature % 5) NAT_STAT[nature % 5] else -1
    BoxWithConstraints(modifier.fillMaxWidth().height(150.dp)) {
        val cx = maxWidth / 2
        val cy = 75.dp
        val r = 44.dp
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(cx.toPx(), cy.toPx())
            val rp = r.toPx()
            fun pt(i: Int, k: Float): Offset {
                val a = Math.toRadians((-90.0 + 60.0 * i))
                return Offset(c.x + rp * k * cos(a).toFloat(), c.y + rp * k * sin(a).toFloat())
            }
            val outer = Path().apply { moveTo(pt(0, 1f).x, pt(0, 1f).y); for (i in 1..5) lineTo(pt(i, 1f).x, pt(i, 1f).y); close() }
            drawPath(outer, Color(0x33000000))
            for (i in 0..2) drawLine(Color(0x55FFFFFF), pt(i, 1f), pt(i + 3, 1f), strokeWidth = 1.dp.toPx())
            drawPath(outer, Color.White, style = Stroke(width = 1.6.dp.toPx()))
            val poly = Path()
            for (i in 0..5) {
                val t = (vals[HEX_ORDER[i]].toFloat() / max).coerceIn(0.05f, 1f)
                val q = pt(i, t)
                if (i == 0) poly.moveTo(q.x, q.y) else poly.lineTo(q.x, q.y)
            }
            poly.close()
            drawPath(poly, accent.copy(alpha = 0.55f))
            drawPath(poly, accent, style = Stroke(width = 1.4.dp.toPx()))
            for (i in 0..5) drawCircle(Color.White, 2.6.dp.toPx(), pt(i, 1f))
        }
        for (i in 0..5) {
            val a = Math.toRadians(-90.0 + 60.0 * i)
            val vx = cx + r * cos(a).toFloat()
            val vy = cy + r * sin(a).toFloat()
            val dx = when (i) { 1, 2 -> 30.dp; 4, 5 -> (-30).dp; else -> 0.dp }
            val dy = when (i) { 0 -> (-17).dp; 3 -> 17.dp; 1, 5 -> (-8).dp; else -> 8.dp }
            val s = HEX_ORDER[i]
            Box(Modifier.size(60.dp, 30.dp).offset(vx + dx - 30.dp, vy + dy - 15.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(HEX_NAMES[i], color = label, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (s == 0 && hp in 0..vals[0]) "$hp/${vals[0]}" else vals[s].toString(), color = valueColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (s == up) Text("▲", color = Color(0xFFFF4D6D), fontSize = 7.sp)
                        if (s == down) Text("▼", color = Color(0xFF3F8CFF), fontSize = 7.sp)
                    }
                }
            }
        }
    }
}

/** Cabecera de entrada de Pokedex: numero, nombre y tipo a la izquierda; sprite sobre un circulo y el numero grande de fondo a la derecha. */
@Composable
fun DexHeader(dex: Int, name: String, types: List<String>, shiny: Boolean, seen: Boolean, accent: Color, textColor: Color, subtitle: String = "", modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x66000000)).border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width - 62.dp.toPx(), size.height / 2f)
            drawCircle(accent.copy(alpha = 0.14f), 50.dp.toPx(), c)
            drawCircle(accent.copy(alpha = 0.35f), 50.dp.toPx(), c, style = Stroke(width = 1.dp.toPx()))
        }
        Text(dex.toString().padStart(4, '0'), color = Color.White.copy(alpha = 0.07f), fontSize = 52.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.CenterEnd).offset(x = 8.dp))
        if (seen) Box(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)) { PokeSprite(dex, 92.dp, shiny = shiny) }
        Column(Modifier.align(Alignment.CenterStart).padding(start = 10.dp).widthIn(max = 120.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("#" + dex.toString().padStart(4, '0'), color = Color(0xFF63D5FF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(if (seen) name else "???", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 1)
            if (subtitle.isNotEmpty()) Text(subtitle, color = textColor.copy(alpha = 0.6f), fontSize = 9.sp, maxLines = 1)
            if (seen) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                types.forEach { t ->
                    Text((PokeData.TYPE_ES[t] ?: t).uppercase(), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(PokeData.TYPE_COLOR[t] ?: 0xFF777777)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
        }
    }
}

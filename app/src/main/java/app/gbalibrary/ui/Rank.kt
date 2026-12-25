package app.gbalibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.data.Game
import app.gbalibrary.data.Profile

/**
 * Rango del perfil: suma el nivel del emulador (20 puntos por nivel) y los logros conseguidos, cada uno con el peso de su
 * dificultad (común 10 … legendario 100, platino 150). Ocho rangos; los intermedios se dividen en III, II y I.
 */
object Rank {
    class Tier(val name: String, val from: Int, val color: Color)

    val TIERS = listOf(
        Tier("Novato", 0, Color(0xFF8A94A3)), Tier("Bronce", 100, Color(0xFFCD8B4E)), Tier("Plata", 300, Color(0xFFC4CED8)),
        Tier("Oro", 700, Color(0xFFFFC83D)), Tier("Platino", 1400, Color(0xFFBFE3F5)), Tier("Diamante", 2600, Color(0xFF3FE0FF)),
        Tier("Maestro", 4500, Color(0xFFB77CFF)), Tier("Leyenda", 8000, Color(0xFFFF5C7A)),
    )

    class Info(
        val points: Int, val tier: Tier, val division: String, val frac: Float, val toNext: Int, val nextName: String,
        val levelPts: Int, val achPts: Int, val counts: Map<TRarity, Int>,
    ) { val label: String get() = if (division.isEmpty()) tier.name else "${tier.name} $division" }

    fun of(st: ProfileStats, @Suppress("UNUSED_PARAMETER") all: List<Game>): Info {
        val counts = LinkedHashMap<TRarity, Int>()
        TRarity.values().forEach { counts[it] = 0 }
        st.badges.forEach { counts.merge(badgeRarity(it.id), 1, Int::plus) }
        Profile.pokeUnlocked.keys.forEach { counts.merge(keyRarity(it.substringAfter('|')), 1, Int::plus) }
        counts.merge(TRarity.PLATINO, Profile.completeGames.size + (if (Profile.platinumDone) 1 else 0), Int::plus)
        val ach = counts.entries.sumOf { it.key.paw * it.value }
        val lv = st.level * 20
        val pts = lv + ach
        var ti = 0
        while (ti < TIERS.size - 1 && pts >= TIERS[ti + 1].from) ti++
        val t = TIERS[ti]
        if (ti == TIERS.size - 1) return Info(pts, t, "", 1f, 0, "", lv, ach, counts)
        val nextT = TIERS[ti + 1]
        val span = nextT.from - t.from
        val into = pts - t.from
        // Novato no tiene divisiones; el resto se parte en tres
        if (ti == 0) return Info(pts, t, "", into.toFloat() / span, nextT.from - pts, nextT.name, lv, ach, counts)
        val third = span / 3.0
        val d = (into / third).toInt().coerceIn(0, 2)
        val divName = listOf("III", "II", "I")[d]
        val dStart = t.from + (third * d).toInt()
        val dEnd = if (d == 2) nextT.from else t.from + (third * (d + 1)).toInt()
        return Info(pts, t, divName, ((pts - dStart).toFloat() / (dEnd - dStart)).coerceIn(0f, 1f), dEnd - pts, if (d == 2) nextT.name else "${t.name} ${listOf("II", "I")[d]}", lv, ach, counts)
    }
}

/** Insignia del rango (círculo con copa y el nombre). */
@Composable
fun RankBadge(info: Rank.Info, size: Int = 44) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(info.tier.color.copy(alpha = 0.28f)).border((size / 14).dp, info.tier.color, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Ic(Icons.Filled.EmojiEvents, size = (size * 0.55f).dp, tint = info.tier.color) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RankCard(st: ProfileStats, all: List<Game>) {
    val p = LocalPalette.current
    val r = Rank.of(st, all)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RankBadge(r, 50)
            Column(Modifier.weight(1f)) {
                Text("RANGO", color = p.dim, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(r.label, color = r.tier.color, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text("${r.points} puntos" + if (r.nextName.isNotEmpty()) "  ·  faltan ${r.toNext} para ${r.nextName}" else "  ·  rango máximo", color = p.dim, fontSize = 12.sp)
            }
        }
        LinearProgressIndicator(progress = { r.frac }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = r.tier.color)
        Text("Nivel ${st.level} → ${r.levelPts} pts  ·  logros → ${r.achPts} pts (según su dificultad)", color = p.dim, fontSize = 11.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TRarity.values().filter { (r.counts[it] ?: 0) > 0 }.forEach { t ->
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(p.card).border(1.dp, t.color.copy(alpha = 0.6f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(t.color))
                    Text("${t.label} ×${r.counts[t]}  (+${t.paw * (r.counts[t] ?: 0)})", color = p.text, fontSize = 10.sp)
                }
            }
        }
        Text(Rank.TIERS.joinToString("  ›  ") { "${it.name} ${it.from}" }, color = p.dim, fontSize = 9.sp)
    }
}

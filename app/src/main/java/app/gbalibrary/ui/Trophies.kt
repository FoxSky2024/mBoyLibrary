package app.gbalibrary.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.data.DataDir
import app.gbalibrary.data.Game
import app.gbalibrary.data.Profile
import java.io.File

/** Rareza de un logro (de comun a legendario) y el platino, que solo se da al completar todo un juego o todo el perfil. */
enum class TRarity(val label: String, val color: Color, val paw: Int) {
    COMUN("Común", Color(0xFFCD8B4E), 10),
    POCO("Poco común", Color(0xFFB8C4D0), 20),
    RARO("Raro", Color(0xFFFFC83D), 35),
    EPICO("Épico", Color(0xFFB77CFF), 60),
    LEGENDARIO("Legendario", Color(0xFF3FE0FF), 100),
    PLATINO("Platino", Color(0xFFE8F6FF), 150),
}

private val BADGE_RARITY = mapOf(
    "first" to TRarity.COMUN, "fav" to TRarity.COMUN, "shot" to TRarity.COMUN, "hab" to TRarity.COMUN,
    "coll" to TRarity.POCO, "h10" to TRarity.POCO, "save" to TRarity.POCO,
    "done" to TRarity.RARO, "lv10" to TRarity.RARO, "h100" to TRarity.EPICO,
)

fun badgeRarity(id: String): TRarity = BADGE_RARITY[id] ?: TRarity.COMUN

private val GENERIC_R = mapOf("g_first" to TRarity.COMUN, "g_back" to TRarity.COMUN, "g_save" to TRarity.POCO, "g_fav" to TRarity.COMUN,
    "g_30m" to TRarity.COMUN, "g_2h" to TRarity.POCO, "g_5h" to TRarity.RARO, "g_10h" to TRarity.EPICO, "g_20h" to TRarity.LEGENDARIO)

/** Rareza de la clave de un logro de juego (generico "g_…" o de Pokemon). */
fun keyRarity(key: String): TRarity = if (key.startsWith("g_")) GENERIC_R[key] ?: TRarity.COMUN else pokeRarity(key)

fun pokeRarity(key: String): TRarity = when (key) {
    "first", "party6", "dex10", "dex25", "pikachu" -> TRarity.COMUN
    "dex50", "starters", "eevee", "eeveelutions", "pichu", "gardevoir", "dragonite", "tyranitar" -> TRarity.POCO
    "dex100", "dex200", "lv100", "shiny1", "salamence", "metagross", "snorlax", "birds", "beasts", "lati" -> TRarity.RARO
    "dex300", "shiny3", "mewtwo", "lugia", "hooh", "kyogre", "groudon", "regis" -> TRarity.EPICO
    "dexall", "mew", "celebi", "jirachi", "deoxys", "rayquaza" -> TRarity.LEGENDARIO
    else -> TRarity.POCO
}

/** Un logro de un juego concreto: generico (tiempo, partidas guardadas…) o de Pokemon (leido del guardado). */
class GAch(val key: String, val name: String, val desc: String, val icon: ImageVector, val rarity: TRarity, val ok: Boolean)

object GameAchs {
    private fun hasSave(ctx: Context, g: Game): Boolean {
        val s = File(DataDir.saves(ctx), "${g.id}.sav")
        if (s.exists() && s.length() > 0) return true
        return try { DataDir.states(ctx).walkTopDown().maxDepth(2).any { it.isFile && it.name.startsWith(g.id) } } catch (e: Exception) { false }
    }

    /** Logros genericos de cualquier juego. */
    fun generic(ctx: Context, g: Game): List<GAch> = listOf(
        GAch("g_first", "Primera partida", "Abre el juego por primera vez", Icons.Filled.PlayArrow, TRarity.COMUN, g.launches >= 1 || g.playSeconds > 0),
        GAch("g_back", "Volviendo por más", "Abre el juego 5 veces", Icons.Filled.Replay, TRarity.COMUN, g.launches >= 5),
        GAch("g_save", "Partida guardada", "Guarda tu progreso", Icons.Filled.Save, TRarity.POCO, hasSave(ctx, g)),
        GAch("g_fav", "Favorito", "Márcalo como favorito", Icons.Filled.Favorite, TRarity.COMUN, g.favorite),
        GAch("g_30m", "Calentando", "30 minutos de juego", Icons.Filled.Schedule, TRarity.COMUN, g.playSeconds >= 1800),
        GAch("g_2h", "Enganchado", "2 horas de juego", Icons.Filled.Schedule, TRarity.POCO, g.playSeconds >= 7200),
        GAch("g_5h", "Dedicación", "5 horas de juego", Icons.Filled.Schedule, TRarity.RARO, g.playSeconds >= 18000),
        GAch("g_10h", "Maratón", "10 horas de juego", Icons.Filled.Schedule, TRarity.EPICO, g.playSeconds >= 36000),
        GAch("g_20h", "Leyenda", "20 horas de juego", Icons.Filled.Schedule, TRarity.LEGENDARIO, g.playSeconds >= 72000),
    )

    /** Todos los logros del juego: genericos + (si es Pokemon y se puede leer el guardado) los de Pokemon. */
    fun all(ctx: Context, g: Game, sav: app.gbalibrary.savedata.PokeSave?): List<GAch> {
        val out = ArrayList<GAch>(generic(ctx, g))
        if (sav != null) PokeAchievements.defs(sav.gen).forEach { out.add(GAch(it.key, it.name, it.desc, it.icon, pokeRarity(it.key), it.test(sav))) }
        return out
    }
}

/** Medalla/trofeo con el color de su rareza. */
@Composable
fun Medal(rarity: TRarity, icon: ImageVector, earned: Boolean, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val c = if (earned) rarity.color else Color(0xFF5A6370)
    Box(
        modifier.size(size).clip(CircleShape)
            .background(Brush.radialGradient(listOf(c.copy(alpha = if (earned) 0.95f else 0.25f), c.copy(alpha = if (earned) 0.45f else 0.12f))))
            .border(size / 14, c.copy(alpha = if (earned) 1f else 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Ic(if (earned) icon else Icons.Filled.Lock, size = size * 0.5f, tint = if (earned) Color(0xFF1B1F27) else Color(0xFF8B94A1))
    }
}

/** Sala de trofeos del perfil: insignias del perfil y, por juego, sus logros con rareza y el platino. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrophyRoom(all: List<Game>, st: ProfileStats) {
    val p = LocalPalette.current
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var filter by remember { mutableStateOf<TRarity?>(null) }
    var openGame by remember { mutableStateOf<String?>(null) }
    val gotBadges = st.badges.map { it.id }
    // desbloqueados por juego (clave "<id>|<logro>") y platinos de juego
    val perGame = all.map { g ->
        val keys = Profile.pokeUnlocked.keys.filter { it.startsWith(g.id + "|") }.map { it.substringAfter('|') }.toSet()
        g to keys
    }.filter { it.second.isNotEmpty() }.sortedByDescending { it.second.size }
    val platGames = all.count { Profile.completeGames.containsKey(it.id) }
    val counts = HashMap<TRarity, Int>()
    st.badges.forEach { counts.merge(badgeRarity(it.id), 1, Int::plus) }
    for ((_, keys) in perGame) keys.forEach { k ->
        counts.merge(keyRarity(k), 1, Int::plus)
    }
    if (Profile.platinumDone) counts.merge(TRarity.PLATINO, 1, Int::plus)
    counts.merge(TRarity.PLATINO, platGames, Int::plus)

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.panel).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("TROFEOS", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TRarity.values().reversed().forEach { r ->
                val sel = filter == r
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(if (sel) r.color.copy(alpha = 0.35f) else p.card)
                        .border(1.dp, r.color.copy(alpha = if (sel) 1f else 0.5f), RoundedCornerShape(50))
                        .clickable { filter = if (sel) null else r }.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(r.color))
                    Text("${r.label} ${counts[r] ?: 0}", color = p.text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        // perfil
        Text("PERFIL  ${gotBadges.size}/${AllBadges.size}" + if (Profile.platinumDone) "  ·  PLATINO" else "", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Profile.platinumDone && (filter == null || filter == TRarity.PLATINO)) TrophyCell("Platino", "Todos los logros del perfil", TRarity.PLATINO, Icons.Filled.EmojiEvents, true)
            AllBadges.filter { filter == null || filter == badgeRarity(it.id) }.forEach { b ->
                TrophyCell(b.name, b.desc, badgeRarity(b.id), b.icon, b.id in gotBadges)
            }
        }
        // juegos
        Text("JUEGOS  ·  $platGames platino${if (platGames == 1) "" else "s"}", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (perGame.isEmpty()) Text("Juega y consigue logros: aparecerán aquí, con su platino al completarlos todos.", color = p.dim, fontSize = 12.sp)
        perGame.forEach { (g, keys) ->
            val plat = Profile.completeGames.containsKey(g.id)
            val open = openGame == g.id
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.card).clickable { openGame = if (open) null else g.id }.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.width(30.dp).height(40.dp).clip(RoundedCornerShape(5.dp))) { CoverImage(g, Modifier.fillMaxSize()) }
                    Column(Modifier.weight(1f)) {
                        Text(g.title, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${keys.size} logros" + if (plat) "  ·  PLATINO" else "", color = if (plat) TRarity.PLATINO.color else p.dim, fontSize = 11.sp)
                    }
                    if (plat) Medal(TRarity.PLATINO, Icons.Filled.EmojiEvents, true, 34.dp)
                }
                if (open) {
                    val sav = remember(g.id) { try { File(DataDir.saves(ctx), "${g.id}.sav").takeIf { it.exists() }?.let { app.gbalibrary.savedata.PokeSaves.read(it) } } catch (e: Exception) { null } }
                    val list = GameAchs.all(ctx, g, sav).filter { filter == null || filter == it.rarity }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEach { a -> TrophyCell(a.name, a.desc, a.rarity, a.icon, a.key in keys) }
                    }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        keys.take(14).forEach { k ->
                            val r = keyRarity(k)
                            if (filter == null || filter == r) Box(Modifier.size(14.dp).clip(CircleShape).background(r.color))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrophyCell(name: String, desc: String, rarity: TRarity, icon: ImageVector, earned: Boolean) {
    val p = LocalPalette.current
    Row(
        Modifier.widthIn(min = 150.dp, max = 190.dp).clip(RoundedCornerShape(10.dp)).background(p.card).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Medal(rarity, icon, earned, 36.dp)
        Column(Modifier.weight(1f, fill = false)) {
            Text(name, color = if (earned) p.text else p.dim, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(desc, color = p.dim, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(rarity.label.uppercase(), color = rarity.color, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        }
    }
}

/** Portada con efecto platino: tinte plateado, brillo diagonal animado, marco y trofeo. */
@Composable
fun PlatinumCover(g: Game, modifier: Modifier = Modifier) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "plat")
    val sh by t.animateFloat(-0.4f, 1.4f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2600, easing = androidx.compose.animation.core.LinearEasing)), label = "sh")
    Box(modifier.border(2.dp, Brush.linearGradient(listOf(Color(0xFFF4F8FF), Color(0xFF8FA3BF), Color(0xFFE8EEF8))), RoundedCornerShape(8.dp))) {
        CoverImage(g, Modifier.fillMaxSize())
        Box(Modifier.matchParentSize().background(Color(0x3DBFD3F0)))
        Box(Modifier.matchParentSize().drawWithContent {
            drawContent()
            val x = size.width * sh
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0x99FFFFFF), Color.Transparent), start = Offset(x - size.width * 0.3f, 0f), end = Offset(x + size.width * 0.1f, size.height * 0.6f)))
        })
        Box(Modifier.align(Alignment.BottomEnd).padding(3.dp).size(18.dp).clip(CircleShape).background(Color(0xFFE5ECF6)), contentAlignment = Alignment.Center) {
            Ic(Icons.Filled.EmojiEvents, size = 12.dp, tint = Color(0xFF5A6B85))
        }
    }
}

package app.gbalibrary.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.drawWithContent
import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.data.Profile
import kotlinx.coroutines.delay

class AchToast(val title: String, val desc: String, val icon: ImageVector, val platinum: Boolean, val rarity: TRarity = if (platinum) TRarity.PLATINO else TRarity.COMUN)

/** Sonidos de logro: res/raw/achievement.wav y platinum.wav (acorde largo, como un platino). */
object AchSound {
    private var pool: SoundPool? = null
    private var idA = 0
    private var idP = 0
    private var loaded = 0

    fun init(ctx: Context) {
        if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(2)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .build()
        p.setOnLoadCompleteListener { _, _, st -> if (st == 0) loaded++ }
        idA = p.load(ctx.applicationContext, app.gbalibrary.R.raw.achievement, 1)
        idP = p.load(ctx.applicationContext, app.gbalibrary.R.raw.platinum, 1)
        pool = p
    }

    fun play(platinum: Boolean) {
        if (loaded >= 2) pool?.play(if (platinum) idP else idA, 0.55f, 0.55f, 1, 0, 1f)
    }
}

object Achievements {
    val queue = mutableStateListOf<AchToast>()

    /** Revisa los logros con las estadisticas actuales; encola avisos de los nuevos y del platino. */
    fun check(st: ProfileStats) {
        st.badges.forEach { b ->
            if (Profile.unlock(b.id)) queue.add(AchToast(b.name, b.desc, b.icon, false, badgeRarity(b.id)))
        }
        if (!Profile.platinumDone && AllBadges.all { Profile.unlocked.containsKey(it.id) }) {
            Profile.markPlatinum()
            queue.add(AchToast("Platino del perfil", "Has conseguido todos los logros", Icons.Filled.EmojiEvents, true, TRarity.PLATINO))
        }
    }
}

/** Aviso de logro (arriba, centrado): medalla del color de su rareza que "salta", brillo que cruza la tarjeta, destellos en los platinos y recompensa en Pawb. */
@Composable
fun AchievementToastHost() {
    val cur = Achievements.queue.firstOrNull()
    var visible by remember { mutableStateOf(false) }
    val shine = remember { androidx.compose.animation.core.Animatable(0f) }
    val life = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(cur) {
        if (cur != null) {
            app.gbalibrary.data.Pawb.earn(cur.rarity.paw)
            AchSound.play(cur.rarity >= TRarity.LEGENDARIO)
            visible = true
            shine.snapTo(0f); life.snapTo(1f)
            val show = if (cur.platinum) 4000 else 2800
            kotlinx.coroutines.coroutineScope {
                launch { shine.animateTo(1f, androidx.compose.animation.core.tween(1200, delayMillis = 450)) }
                launch { life.animateTo(0f, androidx.compose.animation.core.tween(show, easing = androidx.compose.animation.core.LinearEasing)) }
                delay(show.toLong())
            }
            visible = false
            delay(450)
            if (Achievements.queue.isNotEmpty()) Achievements.queue.removeAt(0)
        }
    }
    Box(Modifier.fillMaxSize().safeNoCutout().padding(top = 6.dp, start = 12.dp, end = 12.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = visible && cur != null,
            enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 260f)) { -it } + fadeIn(),
            exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(280)) { -it } + fadeOut(),
        ) {
            if (cur != null) {
                val c = cur.rarity.color
                val shape = RoundedCornerShape(12.dp)
                val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "ach")
                val glow by inf.animateFloat(0.3f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1000), androidx.compose.animation.core.RepeatMode.Reverse), label = "glow")
                val spin by inf.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(6000, easing = androidx.compose.animation.core.LinearEasing)), label = "spin")
                val pop = remember { androidx.compose.animation.core.Animatable(0.3f) }
                LaunchedEffect(cur) { pop.snapTo(0.3f); pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 300f)) }
                Column(
                    Modifier.widthIn(max = 230.dp).graphicsLayer { alpha = 0.92f }.clip(shape)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xF4161B26), Color(0xF4222A3A), c.copy(alpha = 0.30f).compositeOver(Color(0xF4161B26)))))
                        .border(1.5.dp, c.copy(alpha = 0.55f + 0.4f * glow), shape)
                        .drawWithContent {
                            drawContent()
                            val x = (size.width + 160f) * shine.value - 160f
                            drawRect(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.25f), Color.Transparent),
                                start = androidx.compose.ui.geometry.Offset(x, 0f), end = androidx.compose.ui.geometry.Offset(x + 160f, size.height)))
                            if (cur.rarity >= TRarity.EPICO) {
                                // destellos
                                for (i in 0 until 7) {
                                    val a = Math.toRadians((spin + i * 51.4)).toFloat()
                                    val cx = size.width * (0.14f + 0.07f * kotlin.math.cos(a * 1.0f)) + 14f * kotlin.math.cos(a * 2f)
                                    val cy = size.height * 0.5f + size.height * 0.44f * kotlin.math.sin(a)
                                    drawCircle(Color.White.copy(alpha = 0.15f + 0.5f * ((i + glow * 7).toInt() % 3) / 3f), 2.2f + (i % 3), androidx.compose.ui.geometry.Offset(cx, cy))
                                }
                            }
                            // tiempo restante
                            drawRect(c.copy(alpha = 0.9f), topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 3f), size = androidx.compose.ui.geometry.Size(size.width * life.value, 3f))
                        },
                ) {
                    Row(Modifier.padding(start = 8.dp, top = 6.dp, end = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Medal(cur.rarity, cur.icon, true, 34.dp, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = (1f - pop.value) * -30f })
                        Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text((if (cur.platinum) "PLATINO" else "LOGRO") + "  ·  " + cur.rarity.label.uppercase(), color = c, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, maxLines = 1)
                            Text(cur.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, fontFamily = AppFonts.Display)
                            Text(cur.desc, color = Color(0xFFB4C0CE), fontSize = 9.sp, maxLines = 1, lineHeight = 11.sp, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            PawAmount("+${cur.rarity.paw}", fontSize = 9.sp, iconSize = 10.dp)
                        }
                    }
                }
            }
        }
    }
}

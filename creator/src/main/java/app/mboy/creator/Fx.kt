package app.mboy.creator

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Particulas de los llaveros (mismas que la app principal): 0 ninguna, 1 brillo, 2 fuego, 3 nieve, 4 amor, 5 burbujas. */
val FxNames = listOf("Sin efecto", "Brillo", "Fuego", "Nieve", "Amor", "Burbujas")

fun DrawScope.drawSpark(x: Float, y: Float, r: Float, c: Color) {
    val q = r * 0.25f
    val p = Path().apply {
        moveTo(x, y - r); lineTo(x + q, y - q); lineTo(x + r, y); lineTo(x + q, y + q)
        lineTo(x, y + r); lineTo(x - q, y + q); lineTo(x - r, y); lineTo(x - q, y - q); close()
    }
    drawPath(p, c)
}

fun DrawScope.drawFx(fx: Int, sec: Float, burst: Float) {
    val w = size.width
    if (fx != 0) for (n in 0 until 12) {
        val seed = (n * 0.618034f) % 1f
        val seed2 = (n * 0.37f) % 1f
        val ph = (sec * 0.5f + n / 12f) % 1f
        val fade = sin(PI.toFloat() * ph)
        when (fx) {
            1 -> drawSpark(w * (0.05f + 0.9f * seed), w * (0.05f + 0.9f * seed2), w * 0.09f * fade, Color(0xFFFFF59D).copy(alpha = fade))
            2 -> {
                val c = androidx.compose.ui.graphics.lerp(Color(0xFFFFEB3B), Color(0xFFE53935), ph)
                drawCircle(c.copy(alpha = 1f - ph), w * 0.1f * (1f - ph) + 1f, Offset(w * (0.2f + 0.6f * seed) + sin(ph * 6.28f + n) * w * 0.04f, w * (1.0f - ph * 1.1f)))
            }
            3 -> drawCircle(Color.White.copy(alpha = 0.9f * fade), w * 0.045f, Offset(w * (0.05f + 0.9f * seed) + sin(ph * 6.28f + n) * w * 0.05f, w * (-0.1f + ph * 1.2f)))
            4 -> {
                val x = w * (0.1f + 0.8f * seed) + sin(ph * 6.28f + n) * w * 0.03f
                val y = w * (1.0f - ph * 1.2f)
                val r = w * 0.04f
                val c = Color(0xFFFF6F9C).copy(alpha = fade)
                drawCircle(c, r, Offset(x - r, y)); drawCircle(c, r, Offset(x + r, y))
                drawPath(Path().apply { moveTo(x - r * 2f, y + r * 0.3f); lineTo(x + r * 2f, y + r * 0.3f); lineTo(x, y + r * 2.6f); close() }, c)
            }
            else -> drawCircle(Color(0xFFB2EBF2).copy(alpha = 0.8f * fade), w * (0.03f + 0.04f * seed2), Offset(w * (0.1f + 0.8f * seed) + sin(ph * 6.28f + n) * w * 0.04f, w * (1.0f - ph * 1.2f)), style = Stroke(w * 0.015f))
        }
    }
    if (burst >= 0f) {
        val cx = w / 2f
        for (n in 0 until 14) {
            val a = n * 2f * PI.toFloat() / 14f
            val d = w * (0.2f + 0.75f * burst)
            drawSpark(cx + cos(a) * d, cx + sin(a) * d, w * 0.08f * (1f - burst) + 1f, (if (n % 2 == 0) Color(0xFFFFE082) else Color.White).copy(alpha = 1f - burst))
        }
        drawCircle(Color.White.copy(alpha = 0.6f * (1f - burst)), w * (0.3f + 0.6f * burst), Offset(cx, cx), style = Stroke(w * 0.03f))
    }
}


package app.gbalibrary.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import app.gbalibrary.data.Game
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Cartucho en 3D de verdad: un prisma con la portada en la cara frontal, proyectado con perspectiva.
 * Arrastra para girarlo en cualquier direccion; si no lo tocas, gira despacio.
 */
@Composable
fun Cart3D(game: Game, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val front = rememberBitmap(game, "front")
    var ry by remember { mutableFloatStateOf(-28f) }
    var rx by remember { mutableFloatStateOf(-10f) }
    var touching by remember { mutableStateOf(false) }
    // inercia al soltar, vuelta suave a la inclinacion de reposo y giro lento + cabeceo mientras nadie lo toca (como la ficha del juego)
    var yawVel by remember { mutableFloatStateOf(14f) }
    var pitchVel by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(touching) {
        var last = 0L
        var clock = 0f
        while (!touching) {
            androidx.compose.runtime.withFrameNanos { t ->
                if (last != 0L) {
                    val dt = ((t - last) / 1_000_000_000f).coerceAtMost(0.05f)
                    clock += dt
                    ry += yawVel * dt
                    yawVel += (14f - yawVel) * (1f - kotlin.math.exp(-1.6f * dt)) // frena hasta el giro lento
                    val target = -10f + 6f * sin(clock * 1.3f)
                    rx += pitchVel * dt
                    pitchVel *= kotlin.math.exp(-4f * dt)
                    rx += (target - rx) * (1f - kotlin.math.exp(-1.8f * dt))
                    rx = rx.coerceIn(-60f, 60f)
                }
                last = t
            }
        }
    }
    val side = Color(0xFF3A3A44)
    val bodyBack = Color(0xFF2E2E37)
    Canvas(
        modifier.pointerInput(Unit) {
            var lastT = 0L
            detectDragGestures(
                onDragStart = { touching = true; yawVel = 0f; pitchVel = 0f; lastT = 0L },
                onDragEnd = { touching = false },
                onDragCancel = { touching = false },
            ) { c, d ->
                c.consume()
                ry += d.x * 0.5f
                rx = (rx - d.y * 0.4f).coerceIn(-60f, 60f)
                val dt = if (lastT == 0L) 0.016f else ((c.uptimeMillis - lastT) / 1000f).coerceIn(0.004f, 0.1f)
                lastT = c.uptimeMillis
                // velocidad del gesto (suavizada) para que siga girando al soltar
                yawVel = (yawVel * 0.6f + (d.x * 0.5f / dt) * 0.4f).coerceIn(-900f, 900f)
                pitchVel = (pitchVel * 0.6f + (-d.y * 0.4f / dt) * 0.4f).coerceIn(-400f, 400f)
            }
        },
    ) {
        val a = 0.375f; val b = 0.5f; val c = 0.1f
        val vx = floatArrayOf(-a, a, a, -a, -a, a, a, -a)
        val vy = floatArrayOf(-b, -b, b, b, -b, -b, b, b)
        val vz = floatArrayOf(c, c, c, c, -c, -c, -c, -c)
        val cy = Math.toRadians(ry.toDouble()); val cxr = Math.toRadians(rx.toDouble())
        val sy = sin(cy).toFloat(); val cyy = cos(cy).toFloat(); val sx = sin(cxr).toFloat(); val cx2 = cos(cxr).toFloat()
        val scale = min(size.width, size.height) * 0.78f
        val cxs = size.width / 2f; val cys = size.height / 2f
        val dist = 3.4f
        fun rot(x: Float, y: Float, z: Float): FloatArray {
            val x1 = x * cyy + z * sy; val z1 = -x * sy + z * cyy
            val y2 = y * cx2 - z1 * sx; val z2 = y * sx + z1 * cx2
            return floatArrayOf(x1, y2, z2)
        }
        val px = FloatArray(8); val py = FloatArray(8); val pz = FloatArray(8)
        for (i in 0 until 8) {
            val r = rot(vx[i], vy[i], vz[i])
            val f = dist / (dist - r[2])
            px[i] = cxs + r[0] * f * scale; py[i] = cys + r[1] * f * scale; pz[i] = r[2]
        }
        // caras: indices (TL,TR,BR,BL vistos desde fuera) y normal
        class Face(val idx: IntArray, val n: FloatArray, val kind: Int)
        val faces = listOf(
            Face(intArrayOf(0, 1, 2, 3), floatArrayOf(0f, 0f, 1f), 0),
            Face(intArrayOf(5, 4, 7, 6), floatArrayOf(0f, 0f, -1f), 1),
            Face(intArrayOf(1, 5, 6, 2), floatArrayOf(1f, 0f, 0f), 2),
            Face(intArrayOf(4, 0, 3, 7), floatArrayOf(-1f, 0f, 0f), 2),
            Face(intArrayOf(4, 5, 1, 0), floatArrayOf(0f, -1f, 0f), 2),
            Face(intArrayOf(3, 2, 6, 7), floatArrayOf(0f, 1f, 0f), 2),
        )
        val vis = faces.mapNotNull { f ->
            val nr = rot(f.n[0], f.n[1], f.n[2])
            if (nr[2] <= 0f) null else Triple(f, nr[2], f.idx.map { pz[it] }.average())
        }.sortedBy { it.third }
        // sombra suave en el suelo
        drawOval(Color.Black.copy(alpha = 0.28f), Offset(cxs - scale * 0.38f, cys + scale * 0.56f), androidx.compose.ui.geometry.Size(scale * 0.76f, scale * 0.09f))
        for ((f, lum, _) in vis) {
            val path = Path().apply {
                moveTo(px[f.idx[0]], py[f.idx[0]]); lineTo(px[f.idx[1]], py[f.idx[1]]); lineTo(px[f.idx[2]], py[f.idx[2]]); lineTo(px[f.idx[3]], py[f.idx[3]]); close()
            }
            val k = 0.55f + 0.45f * lum
            when (f.kind) {
                0 -> {
                    val bmp = front?.asAndroidBitmap()
                    if (bmp != null) {
                        val m = android.graphics.Matrix()
                        val src = floatArrayOf(0f, 0f, bmp.width.toFloat(), 0f, bmp.width.toFloat(), bmp.height.toFloat(), 0f, bmp.height.toFloat())
                        val dst = floatArrayOf(px[0], py[0], px[1], py[1], px[2], py[2], px[3], py[3])
                        m.setPolyToPoly(src, 0, dst, 0, 4)
                        drawIntoCanvas { cv ->
                            cv.save()
                            cv.clipPath(path)
                            cv.nativeCanvas.drawBitmap(bmp, m, android.graphics.Paint().apply { isFilterBitmap = true; isAntiAlias = true })
                            cv.restore()
                        }
                    } else drawPath(path, p.card)
                    drawPath(path, Color.Black.copy(alpha = (1f - k) * 0.5f))
                }
                1 -> {
                    drawPath(path, Color(bodyBack.red * k, bodyBack.green * k, bodyBack.blue * k))
                    // etiqueta en la espalda: cuadro interior interpolado
                    fun lerp2(u: Float, v: Float): Offset {
                        val x0 = px[f.idx[0]] + (px[f.idx[1]] - px[f.idx[0]]) * u; val y0 = py[f.idx[0]] + (py[f.idx[1]] - py[f.idx[0]]) * u
                        val x1 = px[f.idx[3]] + (px[f.idx[2]] - px[f.idx[3]]) * u; val y1 = py[f.idx[3]] + (py[f.idx[2]] - py[f.idx[3]]) * u
                        return Offset(x0 + (x1 - x0) * v, y0 + (y1 - y0) * v)
                    }
                    val lab = Path().apply {
                        val a1 = lerp2(0.14f, 0.12f); val a2 = lerp2(0.86f, 0.12f); val a3 = lerp2(0.86f, 0.62f); val a4 = lerp2(0.14f, 0.62f)
                        moveTo(a1.x, a1.y); lineTo(a2.x, a2.y); lineTo(a3.x, a3.y); lineTo(a4.x, a4.y); close()
                    }
                    drawPath(lab, Color(p.accent.red * k, p.accent.green * k, p.accent.blue * k).copy(alpha = 0.85f))
                }
                else -> drawPath(path, Color(side.red * k, side.green * k, side.blue * k))
            }
            drawPath(path, Color.Black.copy(alpha = 0.55f), style = Stroke(width = 1.5f))
        }
    }
}

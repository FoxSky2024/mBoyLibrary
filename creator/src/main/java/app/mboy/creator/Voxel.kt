package app.mboy.creator

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.cos
import kotlin.math.sin

const val S = 32 // lado de cada vista y de cada rebanada

/**
 * Convenciones (S x S, ARGB):
 *  - FRENTE: x hacia la derecha, arriba de la imagen = arriba del objeto.
 *  - ATRAS: lo mismo visto desde detras (se usa espejado).
 *  - LADO: horizontal = profundidad (izquierda = frente), arriba = arriba del objeto.
 *  - ARRIBA: horizontal = x, arriba de la imagen = parte trasera del objeto.
 * Una vista totalmente vacia no limita el volumen.
 */
class Views(
    val front: IntArray = IntArray(S * S),
    val back: IntArray = IntArray(S * S),
    val side: IntArray = IntArray(S * S),
    val top: IntArray = IntArray(S * S),
) {
    fun all() = listOf(front, back, side, top)
}

private fun solid(a: IntArray, i: Int) = (a[i] ushr 24) > 127
private fun used(a: IntArray) = a.any { (it ushr 24) > 127 }

private fun dark(c: Int, f: Float): Int {
    val r = ((c shr 16 and 255) * f).toInt(); val g = ((c shr 8 and 255) * f).toInt(); val b = ((c and 255) * f).toInt()
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

/**
 * Voxels estilo Minecraft: solo Frente y Atras. Cada pixel del Frente se extruye hacia el centro y cada pixel de
 * Atras hacia el otro lado; los costados salen solos. Devuelve S rebanadas (suelo primero), cada una S x S, fila 0 = arriba de la rebanada.
 */
fun carve(v: Views, round: Boolean, depth: Int = 8): List<IntArray> {
    val uf = used(v.front); val ub = used(v.back)
    if (!uf && !ub) return List(S) { IntArray(S * S) }
    val d = depth.coerceIn(2, 28)
    val y0 = S / 2 - d / 2; val y1 = y0 + d // y0 = cara frontal, y1-1 = cara trasera
    val mid = y0 + d / 2
    val vol = Array(S) { Array(S) { BooleanArray(S) } } // [z][y][x]
    fun fSolid(r: Int, x: Int) = if (uf) solid(v.front, r * S + x) else solid(v.back, r * S + (S - 1 - x))
    fun bSolid(r: Int, x: Int) = if (ub) solid(v.back, r * S + (S - 1 - x)) else solid(v.front, r * S + x)
    for (z in 0 until S) for (y in y0 until y1) for (x in 0 until S) {
        val r = S - 1 - z
        vol[z][y][x] = if (y < mid) fSolid(r, x) else bSolid(r, x)
    }
    if (round) {
        for (z in 0 until S) {
            var ax = S; var bx = -1; var ay = S; var by = -1
            for (y in 0 until S) for (x in 0 until S) if (vol[z][y][x]) { ax = minOf(ax, x); bx = maxOf(bx, x); ay = minOf(ay, y); by = maxOf(by, y) }
            if (bx < 0) continue
            val cx = (ax + bx) / 2f; val cy = (ay + by) / 2f
            val rx = (bx - ax) / 2f + 0.5f; val ry = (by - ay) / 2f + 0.5f
            for (y in 0 until S) for (x in 0 until S) if (vol[z][y][x]) {
                val dx = (x - cx) / rx; val dy = (y - cy) / ry
                if (dx * dx + dy * dy > 1f) vol[z][y][x] = false
            }
        }
    }
    fun has(z: Int, y: Int, x: Int) = z in 0 until S && y in 0 until S && x in 0 until S && vol[z][y][x]
    val out = List(S) { IntArray(S * S) }
    for (z in 0 until S) for (y in 0 until S) for (x in 0 until S) {
        if (!vol[z][y][x]) continue
        val r = S - 1 - z
        val fc = v.front[r * S + x]; val bc = v.back[r * S + (S - 1 - x)]
        var col = when {
            y < mid && (fc ushr 24) > 127 -> fc
            y < mid && (bc ushr 24) > 127 -> dark(bc, 0.7f)
            y >= mid && ub && (bc ushr 24) > 127 -> bc
            y >= mid && (fc ushr 24) > 127 -> dark(fc, 0.7f)
            (fc ushr 24) > 127 -> fc
            (bc ushr 24) > 127 -> bc
            else -> 0xFF8A8A8A.toInt()
        }
        // sombreado tipo Minecraft por cubo expuesto
        col = when {
            !has(z + 1, y, x) -> light(col, 1.12f)
            !has(z, y, x - 1) || !has(z, y, x + 1) -> dark(col, 0.82f)
            else -> col
        }
        out[z][(S - 1 - y) * S + x] = col or (0xFF shl 24)
    }
    return out
}

private fun light(c: Int, f: Float): Int {
    val r = minOf(255, ((c shr 16 and 255) * f).toInt()); val g = minOf(255, ((c shr 8 and 255) * f).toInt()); val b = minOf(255, ((c and 255) * f).toInt())
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

fun slicesToBitmaps(slices: List<IntArray>): List<android.graphics.Bitmap> =
    slices.map { android.graphics.Bitmap.createBitmap(it, S, S, android.graphics.Bitmap.Config.ARGB_8888) }

/** Tira horizontal con todas las rebanadas (suelo = primera, a la izquierda). */
fun stripBitmap(slices: List<IntArray>): android.graphics.Bitmap {
    val bmp = android.graphics.Bitmap.createBitmap(S * slices.size, S, android.graphics.Bitmap.Config.ARGB_8888)
    slices.forEachIndexed { i, px -> bmp.setPixels(px, 0, S, i * S, 0, S, S) }
    return bmp
}

/**
 * Sprite stacking: cada rebanada se rota (yaw, grados), se aplasta por la inclinacion y se levanta segun su altura.
 * Mismo render que usa la app principal para los llaveros 3D.
 */
@Composable
fun Stack3D(slices: List<ImageBitmap>, yaw: Float, modifier: Modifier = Modifier, pitchDeg: Float = 52f, zoom: Float = 1f) {
    Canvas(modifier) {
        if (slices.isEmpty()) return@Canvas
        val pitch = Math.toRadians(pitchDeg.toDouble().coerceIn(-90.0, 90.0))
        val squash = sin(pitch).toFloat(); val lift = cos(pitch).toFloat()
        val ls = size.width / 1.55f * zoom // lado de la rebanada en pantalla
        val u = ls / S
        val cx = size.width / 2f
        val baseY = size.height * 0.5f + slices.size * u * lift * 0.5f
        // visto desde abajo (inclinacion negativa) las capas de arriba quedan delante: se dibujan al reves
        val order = if (squash >= 0f) slices.indices else slices.indices.reversed()
        // con poca inclinacion quedarian huecos entre rebanadas: cada una se repite en pasos intermedios
        val m = kotlin.math.ceil(lift / maxOf(kotlin.math.abs(squash), 0.2f)).toInt().coerceIn(1, 6)
        for (k in order) {
            val bmp = slices[k]
            for (j in 0 until m) {
                withTransform({
                    translate(cx, baseY - (k + j / m.toFloat()) * u * lift)
                    scale(1f, squash, Offset.Zero)
                    rotate(yaw, Offset.Zero)
                }) {
                    drawImage(bmp, dstOffset = IntOffset((-ls / 2f).toInt(), (-ls / 2f).toInt()), dstSize = IntSize(ls.toInt(), ls.toInt()), filterQuality = FilterQuality.None)
                }
            }
        }
    }
}

fun IntArray.toImage(): ImageBitmap = android.graphics.Bitmap.createBitmap(this, S, S, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()

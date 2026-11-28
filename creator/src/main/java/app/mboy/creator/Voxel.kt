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

/** Talla el volumen con las vistas y devuelve S rebanadas (suelo primero); cada una es S x S con fila 0 = parte trasera. */
fun carve(v: Views, round: Boolean): List<IntArray> {
    val uf = used(v.front); val us = used(v.side); val ut = used(v.top); val ub = used(v.back)
    // sin ninguna vista no hay nada que tallar
    if (!uf && !us && !ut) return List(S) { IntArray(S * S) }
    val vol = Array(S) { Array(S) { BooleanArray(S) } } // [z][y][x]
    for (z in 0 until S) for (y in 0 until S) for (x in 0 until S) {
        val r = S - 1 - z
        var ok = true
        if (uf && !solid(v.front, r * S + x)) ok = false
        if (ok && us && !solid(v.side, r * S + y)) ok = false
        if (ok && ut && !solid(v.top, (S - 1 - y) * S + x)) ok = false
        // sin vista lateral ni superior se usa un grosor por defecto
        if (ok && !us && !ut && (y < S / 2 - 6 || y > S / 2 + 5)) ok = false
        vol[z][y][x] = ok
    }
    if (round) { // cada capa se redondea a una elipse dentro de su caja
        for (z in 0 until S) {
            var x0 = S; var x1 = -1; var y0 = S; var y1 = -1
            for (y in 0 until S) for (x in 0 until S) if (vol[z][y][x]) { x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
            if (x1 < 0) continue
            val cx = (x0 + x1) / 2f; val cy = (y0 + y1) / 2f
            val rx = (x1 - x0) / 2f + 0.5f; val ry = (y1 - y0) / 2f + 0.5f
            for (y in 0 until S) for (x in 0 until S) if (vol[z][y][x]) {
                val dx = (x - cx) / rx; val dy = (y - cy) / ry
                if (dx * dx + dy * dy > 1f) vol[z][y][x] = false
            }
        }
    }
    val out = List(S) { IntArray(S * S) }
    for (z in 0 until S) for (y in 0 until S) for (x in 0 until S) {
        if (!vol[z][y][x]) continue
        val r = S - 1 - z
        val aboveFree = z == S - 1 || !vol[z + 1][y][x]
        val fc = v.front[r * S + x]; val bc = v.back[r * S + (S - 1 - x)]
        val tc = v.top[(S - 1 - y) * S + x]; val sc = v.side[r * S + y]
        val col = when {
            aboveFree && (tc ushr 24) > 127 -> tc
            y < S / 2 && (fc ushr 24) > 127 -> fc
            y >= S / 2 && ub && (bc ushr 24) > 127 -> bc
            y >= S / 2 && (fc ushr 24) > 127 -> dark(fc, 0.65f)
            (sc ushr 24) > 127 -> sc
            (fc ushr 24) > 127 -> fc
            (tc ushr 24) > 127 -> tc
            else -> 0xFF8A8A8A.toInt()
        }
        out[z][(S - 1 - y) * S + x] = col or (0xFF shl 24)
    }
    return out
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

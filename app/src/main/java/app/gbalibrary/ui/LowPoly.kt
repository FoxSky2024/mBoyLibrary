package app.gbalibrary.ui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Color normal y color emisivo (alfa 0xFE: sin iluminar) para los modelos low poly. */
internal fun lpRgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
internal fun lpEmi(r: Int, g: Int, b: Int) = (0xFE shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

/** Malla de triangulos con color plano (estetica PS1). Sin indices: 9 floats por triangulo. Z hacia arriba. */
internal class LpMesh {
    var n = 0
    var v = FloatArray(9 * 160)
    var c = IntArray(160)
    private var rotOn = false
    private var rpx = 0f; private var rpz = 0f; private var rc = 1f; private var rs = 0f

    fun clear() { n = 0 }

    /** Todo lo que se agregue dentro del bloque gira [ang] alrededor del eje Y que pasa por (px, pz): articulaciones. */
    fun withRotY(px: Float, pz: Float, ang: Float, block: () -> Unit) {
        rotOn = true; rpx = px; rpz = pz; rc = cos(ang); rs = sin(ang)
        block()
        rotOn = false
    }

    private fun put(o: Int, x: Float, y: Float, z: Float) {
        if (rotOn) {
            val dx = x - rpx; val dz = z - rpz
            v[o] = rpx + dx * rc + dz * rs; v[o + 1] = y; v[o + 2] = rpz - dx * rs + dz * rc
        } else { v[o] = x; v[o + 1] = y; v[o + 2] = z }
    }

    fun tri(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cx: Float, cy: Float, cz: Float, col: Int) {
        if (n >= c.size) { v = v.copyOf(v.size * 2); c = c.copyOf(c.size * 2) }
        val o = n * 9
        put(o, ax, ay, az); put(o + 3, bx, by, bz); put(o + 6, cx, cy, cz)
        c[n++] = col
    }

    fun quad(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cx: Float, cy: Float, cz: Float, dx: Float, dy: Float, dz: Float, col: Int) {
        tri(ax, ay, az, bx, by, bz, cx, cy, cz, col); tri(ax, ay, az, cx, cy, cz, dx, dy, dz, col)
    }

    fun box(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, col: Int) {
        val x0 = cx - sx / 2; val x1 = cx + sx / 2; val y0 = cy - sy / 2; val y1 = cy + sy / 2; val z0 = cz - sz / 2; val z1 = cz + sz / 2
        quad(x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, col) // abajo
        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, col) // arriba
        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, col)
        quad(x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, col)
        quad(x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1, col)
        quad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, col)
    }

    /** Piramide de base cuadrada (semilado r) cuyo apice esta [h] por encima (h > 0) o por debajo (h < 0) de la base. */
    fun pyramid(cx: Float, cy: Float, cz: Float, r: Float, h: Float, col: Int) {
        val ax = cx; val ay = cy; val az = cz + h
        tri(cx - r, cy - r, cz, cx + r, cy - r, cz, ax, ay, az, col)
        tri(cx + r, cy - r, cz, cx + r, cy + r, cz, ax, ay, az, col)
        tri(cx + r, cy + r, cz, cx - r, cy + r, cz, ax, ay, az, col)
        tri(cx - r, cy + r, cz, cx - r, cy - r, cz, ax, ay, az, col)
    }

    /** Esfera de pocos poligonos (seg x rings) con variacion de tono para que se vean las facetas. */
    fun sphere(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, seg: Int, rings: Int, col: Int) {
        fun px(i: Int, j: Int): FloatArray {
            val a = (i % seg) * 2f * Math.PI.toFloat() / seg
            val b = Math.PI.toFloat() * j / rings
            return floatArrayOf(cx + rx * sin(b) * cos(a), cy + ry * cos(b), cz + rz * sin(b) * sin(a))
        }
        for (j in 0 until rings) for (i in 0 until seg) {
            val p00 = px(i, j); val p10 = px(i + 1, j); val p01 = px(i, j + 1); val p11 = px(i + 1, j + 1)
            val k = (i * 7 + j * 3) % 4
            val cc = lpRgb(((col shr 16) and 255) - k * 7, ((col shr 8) and 255) - k * 7, (col and 255) - k * 8)
            if (j > 0) tri(p00[0], p00[1], p00[2], p10[0], p10[1], p10[2], p11[0], p11[1], p11[2], cc)
            if (j < rings - 1) tri(p00[0], p00[1], p00[2], p11[0], p11[1], p11[2], p01[0], p01[1], p01[2], cc)
        }
    }
}

/** Rasterizador por software con z-buffer. Las posiciones ya vienen proyectadas a pantalla (z = profundidad de camara). */
internal class LpRaster(val w: Int, val h: Int, val pix: IntArray) {
    val depth = FloatArray(w * h)

    fun clear() { java.util.Arrays.fill(depth, Float.MAX_VALUE) }

    fun tri(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, col: Int, wallZ: FloatArray?) {
        val area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if (abs(area) < 0.4f) return
        val minX = max(0, floor(min(x0, min(x1, x2))).toInt()); val maxX = min(w - 1, floor(max(x0, max(x1, x2))).toInt())
        val minY = max(0, floor(min(y0, min(y1, y2))).toInt()); val maxY = min(h - 1, floor(max(y0, max(y1, y2))).toInt())
        if (minX > maxX || minY > maxY) return
        val i0 = 1f / z0; val i1 = 1f / z1; val i2 = 1f / z2
        val inv = 1f / area
        for (y in minY..maxY) {
            val py = y + 0.5f
            for (x in minX..maxX) {
                val px = x + 0.5f
                val w0 = ((x1 - px) * (y2 - py) - (x2 - px) * (y1 - py)) * inv
                val w1 = ((x2 - px) * (y0 - py) - (x0 - px) * (y2 - py)) * inv
                val w2 = 1f - w0 - w1
                if (w0 < -0.001f || w1 < -0.001f || w2 < -0.001f) continue
                val z = 1f / (w0 * i0 + w1 * i1 + w2 * i2)
                if (wallZ != null && z >= wallZ[x]) continue
                val idx = y * w + x
                if (z >= depth[idx]) continue
                depth[idx] = z
                pix[idx] = col
            }
        }
    }
}

/** Modelos del juego, reconstruidos cada fotograma para animarlos. Unidades en celdas; +x = hacia adelante, z = arriba. */
internal object LpModels {
    private val FUR = lpRgb(22, 22, 30)
    private val FUR2 = lpRgb(40, 40, 52)

    /** Gato negro con linterna (el personaje del juego). Alto total ~0.45. */
    fun cat(m: LpMesh, t: Float, walking: Boolean) {
        val sw = if (walking) sin(t * 9f) * 0.6f else 0f
        m.box(0f, 0f, 0.20f, 0.36f, 0.18f, 0.17f, FUR)
        m.box(0.03f, 0f, 0.255f, 0.24f, 0.15f, 0.05f, FUR2)
        m.box(0.25f, 0f, 0.30f, 0.17f, 0.17f, 0.15f, FUR)
        m.pyramid(0.26f, 0.065f, 0.375f, 0.04f, 0.09f, FUR); m.pyramid(0.26f, -0.065f, 0.375f, 0.04f, 0.09f, FUR)
        m.pyramid(0.262f, 0.065f, 0.375f, 0.02f, 0.05f, lpRgb(90, 50, 70)); m.pyramid(0.262f, -0.065f, 0.375f, 0.02f, 0.05f, lpRgb(90, 50, 70))
        m.box(0.335f, 0.04f, 0.315f, 0.012f, 0.035f, 0.03f, lpEmi(255, 224, 102)); m.box(0.335f, -0.04f, 0.315f, 0.012f, 0.035f, 0.03f, lpEmi(255, 224, 102))
        // patas
        for ((i, p) in listOf(floatArrayOf(0.12f, 0.07f), floatArrayOf(0.12f, -0.07f), floatArrayOf(-0.12f, 0.07f), floatArrayOf(-0.12f, -0.07f)).withIndex()) {
            val s = if (i == 0 || i == 3) sw else -sw
            m.withRotY(p[0], 0.13f, s) { m.box(p[0], p[1], 0.065f, 0.06f, 0.055f, 0.13f, FUR2) }
        }
        // cola
        val wag = sin(t * 3f) * 0.03f
        m.box(-0.22f, wag, 0.24f, 0.07f, 0.05f, 0.05f, FUR); m.box(-0.27f, wag * 1.5f, 0.30f, 0.05f, 0.05f, 0.09f, FUR); m.box(-0.28f, wag * 2f, 0.37f, 0.05f, 0.05f, 0.07f, FUR2)
        // linterna: palito, marco y cristal emisivo
        m.box(0.30f, -0.12f, 0.19f, 0.015f, 0.015f, 0.17f, lpRgb(90, 58, 34))
        m.box(0.30f, -0.12f, 0.115f, 0.07f, 0.07f, 0.012f, lpRgb(50, 50, 50))
        m.box(0.30f, -0.12f, 0.065f, 0.055f, 0.055f, 0.07f, lpEmi(255, 210, 120))
        m.box(0.30f, -0.12f, 0.015f, 0.07f, 0.07f, 0.012f, lpRgb(50, 50, 50))
    }

    /** Monstruo alto y palido, de brazos largos. Alto total ~1.3. */
    fun monster(m: LpMesh, t: Float, chasing: Boolean) {
        val sw = if (chasing) sin(t * 6f) * 0.7f else sin(t * 2f) * 0.12f
        val skin = lpRgb(200, 192, 176); val dark = lpRgb(22, 16, 24)
        m.box(0f, 0f, 0.82f, 0.22f, 0.34f, 0.52f, dark)
        m.box(0.02f, 0f, 1.0f, 0.2f, 0.3f, 0.2f, lpRgb(190, 184, 170))
        // cabeza alargada con boca
        m.box(0.04f, 0f, 1.22f, 0.2f, 0.2f, 0.3f, skin)
        m.box(0.145f, 0f, 1.10f, 0.02f, 0.13f, 0.07f, lpRgb(6, 0, 4))
        for (i in -2..2) m.pyramid(0.16f, i * 0.025f, 1.135f, 0.012f, -0.03f, lpRgb(240, 236, 220))
        m.box(0.145f, 0.055f, 1.27f, 0.02f, 0.05f, 0.04f, lpEmi(255, 40, 30)); m.box(0.145f, -0.055f, 1.27f, 0.02f, 0.05f, 0.04f, lpEmi(255, 40, 30))
        m.box(0.14f, 0.055f, 1.27f, 0.02f, 0.08f, 0.07f, lpRgb(5, 0, 5)); m.box(0.14f, -0.055f, 1.27f, 0.02f, 0.08f, 0.07f, lpRgb(5, 0, 5))
        // brazos largos y garras
        for (side in intArrayOf(1, -1)) {
            val s = if (side == 1) sw else -sw
            m.withRotY(0.02f, 1.02f, s) {
                m.box(0.02f, side * 0.21f, 0.62f, 0.07f, 0.07f, 0.78f, skin)
                for (k in -1..1) m.pyramid(0.02f + k * 0.025f, side * 0.21f, 0.24f, 0.012f, -0.1f, lpRgb(230, 226, 210))
            }
        }
        // piernas
        for (side in intArrayOf(1, -1)) {
            val s = if (side == 1) -sw else sw
            m.withRotY(0f, 0.56f, s) { m.box(0f, side * 0.09f, 0.28f, 0.1f, 0.1f, 0.56f, dark) }
        }
    }

    /** Cofre de madera con bandas doradas. */
    fun chest(m: LpMesh, glint: Float) {
        m.box(0f, 0f, 0.09f, 0.30f, 0.22f, 0.17f, lpRgb(107, 62, 29))
        m.box(0f, 0f, 0.20f, 0.30f, 0.22f, 0.05f, lpRgb(125, 74, 34))
        m.box(0f, 0f, 0.235f, 0.26f, 0.18f, 0.03f, lpRgb(140, 84, 38))
        for (sx in floatArrayOf(-0.09f, 0.09f)) m.box(sx, 0f, 0.14f, 0.035f, 0.232f, 0.30f, lpRgb(201, 162, 39))
        val g = (170 + 85 * glint).toInt()
        m.box(0.155f, 0f, 0.17f, 0.02f, 0.05f, 0.06f, lpEmi(255, g, 80))
    }
}

/** Escena del jumpscare: cabeza low poly del monstruo, que se lanza hacia la camara y mueve la mandibula. */
internal class LpScare(val w: Int = 192, val h: Int = 108) {
    val pix = IntArray(w * h)
    val bmp: android.graphics.Bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    private val ras = LpRaster(w, h, pix)
    private val m = LpMesh()
    private var seed = 12345

    private fun head(open: Float) {
        m.clear()
        val pale = lpRgb(214, 207, 194)
        m.sphere(0f, 0.15f, 0f, 0.85f, 1.05f, 0.9f, 9, 6, pale)
        m.box(0f, 0.5f, 0.74f, 1.15f, 0.14f, 0.34f, lpRgb(176, 168, 152))
        for (sx in floatArrayOf(-0.36f, 0.36f)) {
            m.box(sx, 0.2f, 0.8f, 0.36f, 0.42f, 0.26f, lpRgb(8, 0, 8))
            m.box(sx, 0.2f, 0.9f, 0.22f, 0.26f, 0.05f, lpRgb(96, 8, 8))
            m.box(sx, 0.18f, 0.94f, 0.11f, 0.14f, 0.05f, lpEmi(255, 40, 30))
        }
        m.tri(0f, 0f, 0.98f, -0.11f, -0.34f, 0.9f, 0.11f, -0.34f, 0.9f, lpRgb(10, 0, 10))
        val jawY = -1.05f - open * 0.55f
        m.box(0f, -0.72f - open * 0.25f, 0.62f, 1.0f, 0.75f + open * 0.5f, 0.3f, lpRgb(8, 0, 4))
        for (i in -3..3) m.pyramid(i * 0.16f, -0.46f, 0.82f, 0.07f, -0.28f, lpRgb(238, 232, 214))
        m.box(0f, jawY, 0.45f, 0.95f, 0.22f, 0.85f, lpRgb(190, 182, 168))
        for (i in -3..3) m.pyramid(i * 0.16f, jawY + 0.1f, 0.82f, 0.06f, 0.24f, lpRgb(238, 232, 214))
    }

    /** Dibuja el cuadro del instante [t] (segundos desde el susto) en [bmp]. */
    fun render(t: Float) {
        java.util.Arrays.fill(pix, lpRgb(40 + (if ((t * 22f).toInt() % 2 == 0) 30 else 0), 0, 0))
        ras.clear()
        val open = 0.5f + 0.5f * sin(t * 38f)
        head(open)
        val yaw = sin(t * 31f) * 0.16f + sin(t * 7f) * 0.1f
        val pitch = sin(t * 23f) * 0.07f
        val camZ = 6.8f - 4.2f * min(1f, t * 4.2f)
        val f = h * 1.25f
        val cy = cos(yaw); val sy = sin(yaw); val cp = cos(pitch); val sp = sin(pitch)
        val sx = FloatArray(3); val sY = FloatArray(3); val sd = FloatArray(3)
        for (i in 0 until m.n) {
            var nx = 0f; var ny = 0f; var nz = 0f
            val px = FloatArray(3); val py = FloatArray(3); val pz = FloatArray(3)
            for (k in 0 until 3) {
                val x = m.v[i * 9 + k * 3]; val y = m.v[i * 9 + k * 3 + 1]; val z = m.v[i * 9 + k * 3 + 2]
                val x1 = x * cy + z * sy; val z1 = -x * sy + z * cy
                val y2 = y * cp - z1 * sp; val z2 = y * sp + z1 * cp
                px[k] = x1; py[k] = y2; pz[k] = z2
                val d = camZ - z2
                if (d < 0.3f) { sd[k] = -1f; continue }
                sx[k] = floor(w / 2f + f * x1 / d + 0.5f); sY[k] = floor(h / 2f - f * y2 / d + 0.5f); sd[k] = d
            }
            if (sd[0] < 0f || sd[1] < 0f || sd[2] < 0f) continue
            val ax = px[1] - px[0]; val ay = py[1] - py[0]; val az = pz[1] - pz[0]
            val bx = px[2] - px[0]; val by = py[2] - py[0]; val bz = pz[2] - pz[0]
            nx = ay * bz - az * by; ny = az * bx - ax * bz; nz = ax * by - ay * bx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            val lit = 0.42f + 0.58f * abs((nx * 0.1f + ny * 0.5f + nz * 0.86f) / len)
            val c0 = m.c[i]
            val col = if ((c0 ushr 24) == 0xFE) c0 or (0x01 shl 24) else {
                lpRgb((((c0 shr 16) and 255) * (lit * 1.1f)).toInt(), (((c0 shr 8) and 255) * lit * 0.85f).toInt(), (((c0) and 255) * lit * 0.8f).toInt())
            }
            ras.tri(sx[0], sY[0], sd[0], sx[1], sY[1], sd[1], sx[2], sY[2], sd[2], col, null)
        }
        // acabado PS1: color de 15 bits con tramado
        for (i in 0 until w * h) {
            val x = i % w; val y = i / w
            val d = (BAYER_LP[(y and 3) * 4 + (x and 3)])
            val c = pix[i]
            val r = min(255, ((c shr 16) and 255) + d) and 0xF8; val g = min(255, ((c shr 8) and 255) + d) and 0xF8; val b = min(255, (c and 255) + d) and 0xF8
            seed = seed xor (seed shl 13); seed = seed xor (seed ushr 17); seed = seed xor (seed shl 5)
            val noise = if ((seed and 0xFF) < 10) 90 else 0
            pix[i] = (0xFF shl 24) or (min(255, r + noise) shl 16) or (min(255, g + noise) shl 8) or min(255, b + noise)
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h)
    }
}

private val BAYER_LP = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

package app.gbalibrary.emu

import android.graphics.Bitmap

/**
 * Saca el mapa de la region directamente de los datos del juego (la ROM que esta ejecutando el emulador).
 * Solo conocemos las direcciones de Pokemon Esmeralda (ingles, BPEE): paleta, tiles de 8 bpp y mapa de tiles, estos dos comprimidos con LZ77 de la BIOS.
 */
object RegionMapRom {
    fun supported(code: String) = code == "BPEE"

    private const val ROM = 0x08000000
    private const val PAL = 0x59F73C   // 32 colores, sin comprimir
    private const val TILES = 0x59F77C // 233 tiles de 8 bpp (LZ77)
    private const val TILEMAP = 0x5E70C8 // 2 bloques de 32x32 entradas (LZ77)
    private const val PAL_BASE = 112   // el juego carga la paleta del mapa en el indice 0x70

    private fun read(off: Int, len: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var o = 0
        while (o < len) {
            val n = minOf(2048, len - o)
            val b = try { Mgba.readMem(ROM + off + o, n) } catch (e: Throwable) { null } ?: return null
            out.write(b); o += n
        }
        return out.toByteArray()
    }

    private fun lz77(d: ByteArray): ByteArray? {
        if (d.size < 4 || d[0].toInt() != 0x10) return null
        val n = (d[1].toInt() and 0xFF) or ((d[2].toInt() and 0xFF) shl 8) or ((d[3].toInt() and 0xFF) shl 16)
        if (n <= 0 || n > 0x10000) return null
        val out = ByteArray(n)
        var o = 0; var p = 4
        while (o < n) {
            if (p >= d.size) return null
            val f = d[p++].toInt() and 0xFF
            for (i in 0 until 8) {
                if (o >= n) break
                if (f and (0x80 shr i) != 0) {
                    if (p + 1 >= d.size) return null
                    val a = d[p].toInt() and 0xFF; val b = d[p + 1].toInt() and 0xFF; p += 2
                    val l = (a shr 4) + 3; val disp = ((a and 15) shl 8 or b) + 1
                    if (disp > o) return null
                    for (k in 0 until l) { if (o >= n) break; out[o] = out[o - disp]; o++ }
                } else {
                    if (p >= d.size) return null
                    out[o++] = d[p++]
                }
            }
        }
        return out
    }

    /** Mapa de Hoenn a 240x160 (sin ampliar), o null si no se pudo leer (el juego aun no esta en marcha, otra version, etc.). */
    fun build(): Bitmap? {
        val pal = read(PAL, 64) ?: return null
        val tiles = lz77(read(TILES, 0x1000) ?: return null) ?: return null
        val tm = lz77(read(TILEMAP, 0x1400) ?: return null) ?: return null
        if (tiles.size != 233 * 64 || tm.size != 0x1000) return null
        val cols = IntArray(32) {
            val v = (pal[it * 2].toInt() and 0xFF) or ((pal[it * 2 + 1].toInt() and 0xFF) shl 8)
            val r = (v and 31) * 255 / 31; val g = ((v shr 5) and 31) * 255 / 31; val b = ((v shr 10) and 31) * 255 / 31
            0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
        }
        val px = IntArray(240 * 160)
        for (ty in 0 until 20) for (tx in 0 until 30) {
            val i = (ty * 32 + tx) * 2
            val e = (tm[i].toInt() and 0xFF) or ((tm[i + 1].toInt() and 0xFF) shl 8)
            val t = e and 0x3FF; val hf = (e shr 10) and 1; val vf = (e shr 11) and 1
            if (t >= 233) continue
            for (y in 0 until 8) for (x in 0 until 8) {
                val sx = if (hf == 1) 7 - x else x; val sy = if (vf == 1) 7 - y else y
                val c = (tiles[t * 64 + sy * 8 + sx].toInt() and 0xFF) - PAL_BASE
                px[(ty * 8 + y) * 240 + tx * 8 + x] = if (c in 0..31) cols[c] else 0xFF000000.toInt()
            }
        }
        return Bitmap.createBitmap(px, 240, 160, Bitmap.Config.ARGB_8888)
    }
}

package app.gbalibrary.emu

import android.graphics.Bitmap

/** Mapa de la region leido de los datos del juego: imagen + cuadricula de secciones (rutas, ciudades…) + nombres. */
class RegionMap(
    val bmp: Bitmap,
    val grid: IntArray, val gw: Int, val gh: Int,
    val ox: Int, val oy: Int,
    val none: Int,
    val names: Map<Int, String>,
) {
    val w get() = bmp.width
    val h get() = bmp.height

    /** Seccion bajo un punto de la imagen (px), o null si es mar/vacio. */
    fun sectionAt(px: Float, py: Float): Int? {
        val q = (px / 8f).toInt() - ox; val r = (py / 8f).toInt() - oy
        if (q !in 0 until gw || r !in 0 until gh) return null
        val s = grid[r * gw + q]
        return if (s == none) null else s
    }

    /** Casillas (x, y, 8, 8 en px de imagen) que ocupa una seccion. */
    fun cells(section: Int): List<IntArray> {
        val out = ArrayList<IntArray>()
        for (r in 0 until gh) for (q in 0 until gw) if (grid[r * gw + q] == section) out.add(intArrayOf((q + ox) * 8, (r + oy) * 8))
        return out
    }

    fun nameOf(section: Int): String? = names[section]
}

/**
 * Saca el mapa de la region directamente de los datos del juego (la ROM que ejecuta el emulador), sin copiar nada del juego fuera del telefono.
 * Direcciones comprobadas contra los desensamblados pret: Esmeralda (BPEE) y Rojo Fuego v1.0 (BPRE, revision 0).
 */
object RegionMapRom {
    private const val ROM = 0x08000000
    private val cache = HashMap<String, RegionMap>()

    /** Codigo del juego que esta corriendo, leido de la cabecera de la ROM (la biblioteca puede no tenerlo). */
    fun liveCode(): String? = try { Mgba.readMem(ROM + 0xAC, 4)?.let { String(it, Charsets.US_ASCII) }?.takeIf { it.length == 4 && it[0].code in 32..126 } } catch (e: Throwable) { null }

    fun supported(code: String) = code == "BPEE" || code == "BPRE"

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

    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF
    private fun u16(b: ByteArray, i: Int) = u8(b, i) or (u8(b, i + 1) shl 8)
    private fun u32(b: ByteArray, i: Int) = u16(b, i) or (u16(b, i + 2) shl 16)

    private fun lz77(d: ByteArray): ByteArray? {
        if (d.size < 4 || d[0].toInt() != 0x10) return null
        val n = u8(d, 1) or (u8(d, 2) shl 8) or (u8(d, 3) shl 16)
        if (n <= 0 || n > 0x10000) return null
        val out = ByteArray(n)
        var o = 0; var p = 4
        while (o < n) {
            if (p >= d.size) return null
            val f = u8(d, p++)
            for (i in 0 until 8) {
                if (o >= n) break
                if (f and (0x80 shr i) != 0) {
                    if (p + 1 >= d.size) return null
                    val a = u8(d, p); val b = u8(d, p + 1); p += 2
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

    /** Texto de Pokemon Gen 3 -> String (solo lo que aparece en nombres de lugares). */
    private fun text(off: Int): String {
        val b = read(off, 32) ?: return ""
        val sb = StringBuilder()
        for (c in b) {
            val v = c.toInt() and 0xFF
            if (v == 0xFF) break
            sb.append(
                when (v) {
                    0x00 -> ' '
                    in 0xA1..0xAA -> '0' + (v - 0xA1)
                    0xAB -> '!'; 0xAC -> '?'; 0xAD -> '.'; 0xAE -> '-'
                    0xB1, 0xB2 -> '"'; 0xB3, 0xB4 -> '\''
                    0xB5 -> '♂'; 0xB6 -> '♀'; 0xB8 -> ','; 0xBA -> '/'
                    in 0xBB..0xD4 -> 'A' + (v - 0xBB)
                    in 0xD5..0xEE -> 'a' + (v - 0xD5)
                    0xF0 -> ':'
                    0x1B -> 'é'
                    else -> '?'
                },
            )
        }
        return sb.toString()
    }

    private fun color(v: Int): Int {
        val r = (v and 31) * 255 / 31; val g = ((v shr 5) and 31) * 255 / 31; val b = ((v shr 10) and 31) * 255 / 31
        return 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
    }

    /** Version del juego (0 = rev. original): cambia las direcciones. */
    private fun revision(): Int = (read(0xBC, 1)?.get(0)?.toInt() ?: -1) and 0xFF

    /**
     * Datos del juego: carpeta GBALibrary/GameData/<codigo>/ con el mapa ya extraido (map.png + map.json).
     * La primera vez se lee de la ROM del jugador y se guarda; despues se carga al instante, sin buscar nada dentro del juego.
     */
    fun get(ctx: android.content.Context, code: String): RegionMap? {
        cache[code]?.let { return it }
        synchronized(this) {
            cache[code]?.let { return it }
            val dir = java.io.File(app.gbalibrary.data.DataDir.root(ctx), "GameData/$code")
            var m = loadDisk(dir)
            if (m == null) {
                m = try { if (code == "BPEE") emerald() else if (code == "BPRE" && revision() == 0) fireRed() else null } catch (e: Throwable) { null }
                if (m != null) saveDisk(dir, m)
            }
            if (m != null) cache[code] = m
            return m
        }
    }

    /** Al entrar a un juego con datos: los prepara en segundo plano (si ya estan guardados solo los sube a memoria). */
    fun prefetch(ctx: android.content.Context) {
        val app = ctx.applicationContext
        Thread {
            repeat(40) {
                val c = liveCode()
                if (c != null) {
                    if (!supported(c) || get(app, c) != null) return@Thread
                }
                try { Thread.sleep(1500) } catch (e: Exception) { return@Thread }
            }
        }.start()
    }

    private const val PACK_VERSION = 1

    private fun saveDisk(dir: java.io.File, m: RegionMap) {
        try {
            dir.mkdirs()
            java.io.FileOutputStream(java.io.File(dir, "map.png")).use { m.bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val o = org.json.JSONObject()
            o.put("v", PACK_VERSION); o.put("gw", m.gw); o.put("gh", m.gh); o.put("ox", m.ox); o.put("oy", m.oy); o.put("none", m.none)
            o.put("grid", org.json.JSONArray(m.grid.toList()))
            val n = org.json.JSONObject(); m.names.forEach { (k, v) -> n.put(k.toString(), v) }; o.put("names", n)
            java.io.File(dir, "map.json").writeText(o.toString())
        } catch (e: Throwable) { /* sin cache: se vuelve a leer la proxima vez */ }
    }

    private fun loadDisk(dir: java.io.File): RegionMap? = try {
        val jf = java.io.File(dir, "map.json"); val pf = java.io.File(dir, "map.png")
        if (!jf.exists() || !pf.exists()) null else {
            val o = org.json.JSONObject(jf.readText())
            if (o.optInt("v") != PACK_VERSION) null else {
                val bmp = android.graphics.BitmapFactory.decodeFile(pf.path)
                val ga = o.getJSONArray("grid"); val gw = o.getInt("gw"); val gh = o.getInt("gh")
                val nm = o.getJSONObject("names"); val names = HashMap<Int, String>()
                nm.keys().forEach { k -> names[k.toInt()] = nm.getString(k) }
                if (bmp == null || ga.length() != gw * gh) null
                else RegionMap(bmp, IntArray(ga.length()) { ga.getInt(it) }, gw, gh, o.getInt("ox"), o.getInt("oy"), o.getInt("none"), names)
            }
        }
    } catch (e: Throwable) { null }

    private fun emerald(): RegionMap? {
        val pal = read(0x59F73C, 64) ?: return null
        val tiles = lz77(read(0x59F77C, 0x1000) ?: return null) ?: return null
        val tm = lz77(read(0x5A04E0, 0x600) ?: return null) ?: return null
        if (tiles.size != 233 * 64 || tm.size != 0x1000) return null
        val cols = IntArray(32) { color(u16(pal, it * 2)) }
        val px = IntArray(256 * 160)
        for (ty in 0 until 20) for (tx in 0 until 32) {
            val t = u8(tm, ty * 64 + tx)
            if (t >= 233) continue
            for (y in 0 until 8) for (x in 0 until 8) {
                val c = u8(tiles, t * 64 + y * 8 + x) - 112
                px[(ty * 8 + y) * 256 + tx * 8 + x] = if (c in 0..31) cols[c] else 0xFF000000.toInt()
            }
        }
        val layout = read(0x5A096C, 28 * 15) ?: return null
        val grid = IntArray(28 * 15) { u8(layout, it) }
        val entries = read(0x5A147C, 88 * 8) ?: return null
        val names = HashMap<Int, String>()
        for (i in 0 until 88) {
            val ptr = u32(entries, i * 8 + 4) - ROM
            if (ptr in 0 until 0x1000000) names[i] = text(ptr)
        }
        if (names[0] != "LITTLEROOT TOWN") return null
        return RegionMap(Bitmap.createBitmap(px, 256, 160, Bitmap.Config.ARGB_8888), grid, 28, 15, 1, 2, 213, names)
    }

    private fun fireRed(): RegionMap? {
        val pal = read(0x3EF2DC, 160) ?: return null
        val tiles = lz77(read(0x3EF61C, 0x1800) ?: return null) ?: return null
        val tm = lz77(read(0x3F089C, 0x500) ?: return null) ?: return null
        if (tiles.size != 10240 || tm.size != 1200) return null
        val cols = IntArray(80) { color(u16(pal, it * 2)) }
        val px = IntArray(240 * 160)
        for (ty in 0 until 20) for (tx in 0 until 30) {
            val e = u16(tm, (ty * 30 + tx) * 2)
            val t = e and 0x3FF; val hf = (e shr 10) and 1; val vf = (e shr 11) and 1; val bank = e shr 12
            if (t >= 320) continue
            for (y in 0 until 8) for (x in 0 until 8) {
                val sx = if (hf == 1) 7 - x else x; val sy = if (vf == 1) 7 - y else y
                val b = u8(tiles, t * 32 + sy * 4 + sx / 2)
                val c = if (sx and 1 == 1) b shr 4 else b and 15
                val idx = bank * 16 + c
                px[(ty * 8 + y) * 240 + tx * 8 + x] = if (idx < 80) cols[idx] else 0xFF000000.toInt()
            }
        }
        val layout = read(0x3F2490, 22 * 15) ?: return null
        val grid = IntArray(22 * 15) { u8(layout, it) }
        val table = read(0x3F1CAC, 109 * 4) ?: return null
        val names = HashMap<Int, String>()
        for (i in 0 until 109) {
            val ptr = u32(table, i * 4) - ROM
            if (ptr in 0 until 0x1000000) names[88 + i] = text(ptr)
        }
        if (names[88] != "PALLET TOWN") return null
        return RegionMap(Bitmap.createBitmap(px, 240, 160, Bitmap.Config.ARGB_8888), grid, 22, 15, 4, 4, 197, names)
    }
}

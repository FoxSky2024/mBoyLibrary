package app.gbalibrary.savedata

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Un Pokemon leido de un archivo de guardado. [level] = 0 si el formato no lo guarda (cajas de Gen 3). */
data class SaveMon(
    val dex: Int, val nick: String, val level: Int, val shiny: Boolean, val egg: Boolean,
    /** Estadisticas reales del Pokemon (solo equipo), orden PS, Atk, Def, At.Esp, Def.Esp, Vel. */
    val stats: IntArray? = null,
    /** IVs / EVs en el mismo orden (Gen 3). */
    val ivs: IntArray? = null, val evs: IntArray? = null,
    /** Naturaleza 0..24 (Gen 3) o -1. */
    val nature: Int = -1,
    /** Personalidad (Gen 3) o 0. */
    val pid: Int = 0,
    /** PS actuales (lectura en vivo) o -1; [status] = byte de estado (bits 0-2 sueno, 3 veneno, 4 quemado, 5 congelado, 6 paralisis, 7 toxico). */
    val hp: Int = -1,
    val status: Int = 0,
) {
    val name: String get() = Species.name(dex)
    val natureName: String get() = Species.NATURES.getOrNull(nature) ?: ""
}

/** Datos de un guardado de Pokemon (Gen 1, 2 o 3), solo lectura. */
class PokeSave(
    val gen: Int,
    val version: String,
    val trainer: String,
    val trainerId: Int,
    val playMinutes: Int,
    val party: List<SaveMon>,
    val boxes: List<List<SaveMon>>,
    /** Indices 1..dexMax (el 0 no se usa). */
    val owned: BooleanArray,
    val seen: BooleanArray,
    val dexMax: Int,
) {
    val ownedCount: Int get() = (1..dexMax).count { owned[it] }
    val seenCount: Int get() = (1..dexMax).count { seen[it] || owned[it] }
    val allMons: List<SaveMon> get() = party + boxes.flatten()
    val shinies: List<SaveMon> get() = allMons.filter { it.shiny }
    fun has(dex: Int): Boolean = dex in 1..dexMax && owned[dex]
    fun hasAll(vararg d: Int): Boolean = d.all { has(it) }
}

/**
 * Lectores de guardado de Pokemon de GB/GBC/GBA. Cada formato se valida con las sumas de comprobacion del
 * propio juego, asi que un archivo que no es de Pokemon (o esta danado) da null en vez de datos falsos.
 * Referencia de formatos: Bulbapedia, "Save data structure" (Generation I, II, III).
 */
object PokeSaves {
    fun read(f: File): PokeSave? {
        if (!f.exists()) return null
        val len = f.length()
        if (len < 0x8000L || len > 0x40000L) return null
        return try {
            val d = f.readBytes()
            if (d.size >= 0x1C000) Gen3Reader.read(d) else Gen1Reader.read(d) ?: Gen2Reader.read(d)
        } catch (e: Exception) {
            null
        }
    }
}

private fun u8(d: ByteArray, o: Int) = d[o].toInt() and 0xFF
private fun u16be(d: ByteArray, o: Int) = (u8(d, o) shl 8) or u8(d, o + 1)
private fun u16le(d: ByteArray, o: Int) = u8(d, o) or (u8(d, o + 1) shl 8)
private fun u32le(d: ByteArray, o: Int) = u16le(d, o) or (u16le(d, o + 2) shl 16)
private fun bit(d: ByteArray, base: Int, n: Int) = (u8(d, base + (n shr 3)) shr (n and 7)) and 1 == 1

private fun flags(d: ByteArray, base: Int, max: Int): BooleanArray {
    val a = BooleanArray(max + 1)
    for (n in 1..max) a[n] = bit(d, base, n - 1)
    return a
}

/** Texto de Gen 1 y 2: A-Z = 0x80.., a-z = 0xA0.., digitos 0xF6.., 0x50 = fin. */
private fun gbText(d: ByteArray, o: Int, len: Int): String {
    val sb = StringBuilder()
    for (i in 0 until len) {
        val c = u8(d, o + i)
        when (c) {
            0x50 -> return sb.toString()
            0x7F -> sb.append(' ')
            in 0x80..0x99 -> sb.append('A' + (c - 0x80))
            in 0xA0..0xB9 -> sb.append('a' + (c - 0xA0))
            in 0xF6..0xFF -> sb.append('0' + (c - 0xF6))
            0xE3 -> sb.append('-')
            0xE8 -> sb.append('.')
            else -> sb.append('?')
        }
    }
    return sb.toString()
}

/** Texto de Gen 3. */
private fun gba3Text(d: ByteArray, o: Int, len: Int): String {
    val sb = StringBuilder()
    for (i in 0 until len) {
        val c = u8(d, o + i)
        when (c) {
            0xFF -> return sb.toString()
            0x00 -> sb.append(' ')
            in 0xA1..0xAA -> sb.append('0' + (c - 0xA1))
            0xAB -> sb.append('!')
            0xAC -> sb.append('?')
            0xAD -> sb.append('.')
            0xAE -> sb.append('-')
            in 0xBB..0xD4 -> sb.append('A' + (c - 0xBB))
            in 0xD5..0xEE -> sb.append('a' + (c - 0xD5))
            else -> sb.append('?')
        }
    }
    return sb.toString()
}

// ------------------------------------------------------------------ Gen 1 (Rojo / Azul / Amarillo)
private object Gen1Reader {
    fun read(d: ByteArray): PokeSave? {
        if (d.size < 0x8000) return null
        var sum = 0
        for (i in 0x2598..0x3522) sum += u8(d, i)
        if (((sum.inv()) and 0xFF) != u8(d, 0x3523)) return null
        val count = u8(d, 0x2F2C)
        if (count > 6) return null
        // el nombre debe terminar con 0x50 y la lista de especies con 0xFF
        if ((0 until 11).none { u8(d, 0x2598 + it) == 0x50 }) return null
        if (u8(d, 0x2F2D + count) != 0xFF) return null
        val party = ArrayList<SaveMon>()
        for (i in 0 until count) {
            val dex = Species.fromGen1(u8(d, 0x2F2D + i))
            if (dex == 0) return null
            val m = 0x2F34 + i * 44
            party.add(SaveMon(dex, gbText(d, 0x307E + i * 11, 11), u8(d, m + 0x21), false, false,
                stats = intArrayOf(u16be(d, m + 0x22), u16be(d, m + 0x24), u16be(d, m + 0x26), u16be(d, m + 0x2A), u16be(d, m + 0x2A), u16be(d, m + 0x28))))
        }
        val cur = u8(d, 0x284C) and 0x7F
        val boxes = ArrayList<List<SaveMon>>()
        for (k in 0 until 12) {
            val base = if (k == cur) 0x30C0 else if (k < 6) 0x4000 + k * 0x462 else 0x6000 + (k - 6) * 0x462
            val n = u8(d, base)
            val list = ArrayList<SaveMon>()
            if (n <= 20) for (i in 0 until n) {
                val dex = Species.fromGen1(u8(d, base + 1 + i))
                if (dex == 0) continue
                list.add(SaveMon(dex, gbText(d, base + 0x386 + i * 11, 11), u8(d, base + 0x16 + i * 33 + 3), false, false))
            }
            boxes.add(list)
        }
        return PokeSave(
            1, "Rojo / Azul / Amarillo", gbText(d, 0x2598, 11), -1,
            u8(d, 0x2CED) * 60 + u8(d, 0x2CEF), party, boxes,
            flags(d, 0x25A3, 151), flags(d, 0x25B6, 151), 151,
        )
    }
}

// ------------------------------------------------------------------ Gen 2 (Oro / Plata / Cristal)
private object Gen2Reader {
    private class Layout(
        val name: String, val magicB: Int, val sumEnd: Int, val sumAt: Int, val owned: Int, val seen: Int,
        val party: Int, val curBoxNum: Int, val curBox: Int,
    )

    private val GS = Layout("Oro / Plata", 0x2D6B, 0x2D68, 0x2D69, 0x2A4C, 0x2A6C, 0x288A, 0x2724, 0x2D6C)
    private val CR = Layout("Cristal", 0x2D0F, 0x2B82, 0x2D0D, 0x2A27, 0x2A47, 0x2865, 0x2700, 0x2D10)

    fun read(d: ByteArray): PokeSave? {
        if (d.size < 0x8000) return null
        for (l in listOf(CR, GS)) read(d, l)?.let { return it }
        return null
    }

    private fun shiny(d: ByteArray, mon: Int): Boolean {
        val a = u8(d, mon + 0x15); val b = u8(d, mon + 0x16)
        val atk = a shr 4; val def = a and 15; val spd = b shr 4; val spc = b and 15
        return def == 10 && spd == 10 && spc == 10 && atk in intArrayOf(2, 3, 6, 7, 10, 11, 14, 15)
    }

    private fun read(d: ByteArray, l: Layout): PokeSave? {
        if (u8(d, 0x2008) != 0x63 || u8(d, l.magicB) != 0x7F) return null
        var sum = 0
        for (i in 0x2009..l.sumEnd) sum += u8(d, i)
        if ((sum and 0xFFFF) != u16le(d, l.sumAt)) return null
        val count = u8(d, l.party)
        if (count > 6) return null
        val party = ArrayList<SaveMon>()
        for (i in 0 until count) {
            val m = l.party + 8 + i * 48
            val dex = u8(d, m)
            if (dex !in 1..251) continue
            party.add(SaveMon(dex, gbText(d, l.party + 296 + 66 + i * 11, 11), u8(d, m + 0x1F), shiny(d, m), u8(d, l.party + 1 + i) == 0xFD,
                stats = intArrayOf(u16be(d, m + 0x24), u16be(d, m + 0x26), u16be(d, m + 0x28), u16be(d, m + 0x2C), u16be(d, m + 0x2E), u16be(d, m + 0x2A))))
        }
        val cur = u8(d, l.curBoxNum) and 0x0F
        val boxes = ArrayList<List<SaveMon>>()
        for (k in 0 until 14) {
            val base = if (k == cur) l.curBox else if (k < 7) 0x4000 + k * 0x450 else 0x6000 + (k - 7) * 0x450
            val n = u8(d, base)
            val list = ArrayList<SaveMon>()
            if (n <= 20) for (i in 0 until n) {
                val m = base + 0x16 + i * 32
                val dex = u8(d, m)
                if (dex !in 1..251) continue
                list.add(SaveMon(dex, gbText(d, base + 882 + i * 11, 11), u8(d, m + 0x1F), shiny(d, m), u8(d, base + 1 + i) == 0xFD))
            }
            boxes.add(list)
        }
        return PokeSave(
            2, l.name, gbText(d, 0x200B, 11), (u8(d, 0x2009) shl 8) or u8(d, 0x200A), 0, party, boxes,
            flags(d, l.owned, 251), flags(d, l.seen, 251), 251,
        )
    }
}

// ------------------------------------------------------------------ Gen 3 (Rubi / Zafiro / Esmeralda / Rojo Fuego / Verde Hoja)
private object Gen3Reader {
    private val SIZES = intArrayOf(3884, 3968, 3968, 3968, 3848, 3968, 3968, 3968, 3968, 3968, 3968, 3968, 3968, 2000)
    private val ORDERS = listOf(
        "GAEM", "GAME", "GEAM", "GEMA", "GMAE", "GMEA", "AGEM", "AGME", "AEGM", "AEMG", "AMGE", "AMEG",
        "EGAM", "EGMA", "EAGM", "EAMG", "EMGA", "EMAG", "MGAE", "MGEA", "MAGE", "MAEG", "MEGA", "MEAG",
    )

    /** Devuelve (indice de guardado, desplazamiento de cada seccion por id) del bloque en [base], o null si no es valido. */
    private fun slot(d: ByteArray, base: Int): Pair<Int, IntArray>? {
        val off = IntArray(14) { -1 }
        var idx = 0
        for (s in 0 until 14) {
            val o = base + s * 4096
            if (o + 4096 > d.size) return null
            val id = u16le(d, o + 0xFF4)
            if (id !in 0..13 || u32le(d, o + 0xFF8) != 0x08012025) return null
            var sum = 0L
            var i = 0
            while (i < SIZES[id]) { sum += (u32le(d, o + i).toLong() and 0xFFFFFFFFL); i += 4 }
            val ck = (((sum ushr 16) + (sum and 0xFFFF)) and 0xFFFF).toInt()
            if (ck != u16le(d, o + 0xFF6)) return null
            off[id] = o
            idx = u32le(d, o + 0xFFC)
        }
        return if (off.any { it < 0 }) null else idx to off
    }

    fun read(d: ByteArray): PokeSave? {
        val a = slot(d, 0)
        val b = slot(d, 0xE000)
        val pick = when {
            a != null && b != null -> if (b.first >= a.first) b else a
            else -> a ?: b
        } ?: return null
        val off = pick.second
        val s0 = off[0]; val s1 = off[1]
        val frlg = u32le(d, s0 + 0xAC) == 1
        val teamSizeAt = if (frlg) s1 + 0x34 else s1 + 0x234
        val teamAt = if (frlg) s1 + 0x38 else s1 + 0x238
        val tid = u32le(d, s0 + 0x0A)
        val team = u8(d, teamSizeAt).coerceAtMost(6)
        val party = ArrayList<SaveMon>()
        for (i in 0 until team) parseMon(d, teamAt + i * 100, tid, true)?.let { party.add(it) }
        // Buffer del PC: secciones 5..13 seguidas
        val pc = ByteArray(33744)
        var at = 0
        for (id in 5..13) {
            val n = if (id == 13) 2000 else 3968
            System.arraycopy(d, off[id], pc, at, n)
            at += n
        }
        val boxes = ArrayList<List<SaveMon>>()
        for (bx in 0 until 14) {
            val list = ArrayList<SaveMon>()
            for (sl in 0 until 30) parseMon(pc, 4 + (bx * 30 + sl) * 80, tid, false)?.let { list.add(it) }
            boxes.add(list)
        }
        val ver = if (frlg) "Rojo Fuego / Verde Hoja" else "Rubí / Zafiro / Esmeralda"
        return PokeSave(
            3, ver, gba3Text(d, s0, 7), tid and 0xFFFF, u16le(d, s0 + 0x0E) * 60 + u8(d, s0 + 0x10), party, boxes,
            flags(d, s0 + 0x28, 386), flags(d, s0 + 0x5C, 386), 386,
        )
    }

    /** Pokemon de 80 (caja) o 100 (equipo) bytes; los datos van cifrados con ID^personalidad y en orden segun la personalidad. */
    internal fun parseMon(d: ByteArray, o: Int, @Suppress("UNUSED_PARAMETER") tid: Int, party: Boolean): SaveMon? {
        val pid = u32le(d, o); val otId = u32le(d, o + 4)
        if (pid == 0 && otId == 0) return null
        val key = pid xor otId
        val data = IntArray(12) { u32le(d, o + 0x20 + it * 4) xor key }
        var sum = 0
        for (w in data) sum += (w and 0xFFFF) + (w ushr 16)
        if ((sum and 0xFFFF) != u16le(d, o + 0x1C)) return null
        val order = ORDERS[Integer.remainderUnsigned(pid, 24)]
        val g = order.indexOf('G') * 3
        val m = order.indexOf('M') * 3
        val species = data[g] and 0xFFFF
        val dex = Species.fromGen3(species)
        if (dex == 0) return null
        val egg = (data[m + 1] ushr 30) and 1 == 1
        val shiny = (((otId and 0xFFFF) xor (otId ushr 16) xor (pid and 0xFFFF) xor (pid ushr 16)) and 0xFFFF) < 8
        val level = if (party) u8(d, o + 0x54) else 0
        val ivw = data[m + 1]
        val ivs = intArrayOf(ivw and 31, (ivw ushr 5) and 31, (ivw ushr 10) and 31, (ivw ushr 20) and 31, (ivw ushr 25) and 31, (ivw ushr 15) and 31)
        val e = order.indexOf('E') * 3
        val e0 = data[e]; val e1 = data[e + 1]
        // EVs guardados como PS, Atk, Def, Vel, At.Esp, Def.Esp
        val evs = intArrayOf(e0 and 0xFF, (e0 ushr 8) and 0xFF, (e0 ushr 16) and 0xFF, e1 and 0xFF, (e1 ushr 8) and 0xFF, (e0 ushr 24) and 0xFF)
        val stats = if (party) intArrayOf(u16le(d, o + 0x58), u16le(d, o + 0x5A), u16le(d, o + 0x5C), u16le(d, o + 0x60), u16le(d, o + 0x62), u16le(d, o + 0x5E)) else null
        return SaveMon(dex, gba3Text(d, o + 8, 10), level, shiny, egg, stats, ivs, evs, Integer.remainderUnsigned(pid, 25), pid,
            if (party) u16le(d, o + 0x56) else -1, if (party) u8(d, o + 0x50) else 0)
    }
}


/** Lectura en vivo del equipo desde la RAM del emulador (mismos formatos que el guardado). */
object LivePokemon {
    /** Gen 3: [raw] = n * 100 bytes del equipo en RAM. null si algun Pokemon no valida su suma de comprobacion. */
    fun gen3Party(raw: ByteArray, n: Int): List<SaveMon>? {
        val out = ArrayList<SaveMon>()
        for (i in 0 until n) out.add(Gen3Reader.parseMon(raw, i * 100, 0, true) ?: return null)
        return out
    }

    class Found(val gen: Int, val off: Int)

    private fun hpOk(hp: Int, max: Int) = max in 4..999 && hp <= max

    private fun check1(w: ByteArray, p: Int, n: Int): Boolean {
        for (i in 0 until n) {
            val sp = u8(w, p + 1 + i)
            if (Species.fromGen1(sp) == 0) return false
            val m = p + 8 + i * 44
            if (u8(w, m) != sp) return false
            val lv = u8(w, m + 0x21)
            if (lv !in 1..100 || !hpOk(u16be(w, m + 1), u16be(w, m + 0x22))) return false
            if (u8(w, m + 4) and 0x80 != 0) return false
        }
        return true
    }

    private fun check2(w: ByteArray, p: Int, n: Int): Boolean {
        for (i in 0 until n) {
            val sp = u8(w, p + 1 + i)
            val m = p + 8 + i * 48
            val real = u8(w, m)
            if (real !in 1..251 || (sp != real && sp != 0xFD)) return false
            val lv = u8(w, m + 0x1F)
            if (lv !in 1..100 || !hpOk(u16be(w, m + 0x22), u16be(w, m + 0x24))) return false
        }
        return true
    }

    /** Busca el equipo en la WRAM de Game Boy ([w] = 0xC000..0xDFFF). Funciona con cualquier idioma de Rojo/Azul/Amarillo/Oro/Plata/Cristal. */
    fun findGb(w: ByteArray): Found? {
        for (p in 0..(w.size - 430)) {
            val n = u8(w, p)
            if (n !in 1..6 || u8(w, p + 1 + n) != 0xFF) continue
            if (check1(w, p, n)) return Found(1, p)
            if (check2(w, p, n)) return Found(2, p)
        }
        return null
    }

    /** Lee el equipo en [f]; null si ya no es valido (la posicion cambio). */
    fun parseGb(w: ByteArray, f: Found): List<SaveMon>? {
        val p = f.off
        val n = u8(w, p)
        if (n > 6 || p + 430 > w.size) return null
        if (n == 0) return emptyList()
        if (f.gen == 1) {
            if (!check1(w, p, n)) return null
            return (0 until n).map { i ->
                val m = p + 8 + i * 44
                SaveMon(Species.fromGen1(u8(w, p + 1 + i)), gbText(w, p + 338 + i * 11, 11), u8(w, m + 0x21), false, false,
                    stats = intArrayOf(u16be(w, m + 0x22), u16be(w, m + 0x24), u16be(w, m + 0x26), u16be(w, m + 0x2A), u16be(w, m + 0x2A), u16be(w, m + 0x28)),
                    hp = u16be(w, m + 1), status = u8(w, m + 4))
            }
        }
        if (!check2(w, p, n)) return null
        return (0 until n).map { i ->
            val m = p + 8 + i * 48
            val sh = run {
                val a = u8(w, m + 0x15); val b = u8(w, m + 0x16)
                (a and 15) == 10 && (b shr 4) == 10 && (b and 15) == 10 && (a shr 4) in intArrayOf(2, 3, 6, 7, 10, 11, 14, 15)
            }
            SaveMon(u8(w, m), gbText(w, p + 296 + 66 + i * 11, 11), u8(w, m + 0x1F), sh, u8(w, p + 1 + i) == 0xFD,
                stats = intArrayOf(u16be(w, m + 0x24), u16be(w, m + 0x26), u16be(w, m + 0x28), u16be(w, m + 0x2C), u16be(w, m + 0x2E), u16be(w, m + 0x2A)),
                hp = u16be(w, m + 0x22), status = u8(w, m + 0x20))
        }
    }
}

package app.gbalibrary.emu

import app.gbalibrary.savedata.LivePokemon
import app.gbalibrary.savedata.SaveMon

/**
 * Equipo en vivo leido de la RAM del emulador (mGBA: GBA y Game Boy / Color).
 * - GBA: direcciones conocidas de los juegos en ingles (Rubi, Zafiro, Esmeralda, Rojo Fuego, Verde Hoja); los datos se validan
 *   con la suma de comprobacion del propio juego, asi que una direccion equivocada da "sin datos" y no basura.
 * - Game Boy: se busca el bloque del equipo en la WRAM por su estructura, asi que vale para cualquier idioma.
 */
class LiveParty {
    private class Spec(val count: Int, val party: Int, val hdr: Int = 0)

    private var mode = 0 // 0 sin detectar, 1 GBA conocido, 2 Game Boy, -1 no compatible
    private var spec: Spec? = null
    private var found: LivePokemon.Found? = null
    private var lastTry = 0L

    private val specs = mapOf(
        "BPEE" to Spec(0x020244E9, 0x020244EC, 0x02037318),
        "BPRE" to Spec(0x02024029, 0x02024284, 0x02036DFC),
        "BPGE" to Spec(0x02024029, 0x02024284, 0x02036DFC),
        "AXVE" to Spec(0x03004350, 0x03004360),
        "AXPE" to Spec(0x03004350, 0x03004360),
    )

    /** true si esta lectura es posible para este juego. */
    val supported: Boolean get() = mode > 0

    /** Equipo actual; lista vacia si aun no hay; null si no se puede leer (todavia o este juego no es compatible). */
    fun read(): List<SaveMon>? {
        if (Native.isRetro) return null
        val now = System.currentTimeMillis()
        if (mode == 0) {
            if (now - lastTry < 1500) return null
            lastTry = now
            val h = try { Mgba.readMem(0x080000AC, 4) } catch (e: Throwable) { null }
            if (h != null) {
                spec = specs[String(h, Charsets.US_ASCII)]
                mode = if (spec != null) 1 else -1
            } else if (wram() != null) mode = 2
            if (mode <= 0) return null
        }
        return when (mode) {
            1 -> {
                val s = spec ?: return null
                val c = Mgba.readMem(s.count, 1) ?: return null
                val n = c[0].toInt() and 0xFF
                if (n > 6) return null
                if (n == 0) return emptyList()
                val raw = Mgba.readMem(s.party, 100 * n) ?: return null
                LivePokemon.gen3Party(raw, n)
            }
            2 -> {
                val w = wram() ?: return null
                var f = found
                var out = f?.let { LivePokemon.parseGb(w, it) }
                if (out == null && now - lastTry >= 1500) {
                    lastTry = now
                    f = LivePokemon.findGb(w)
                    found = f
                    out = f?.let { LivePokemon.parseGb(w, it) }
                }
                out ?: emptyList()
            }
            else -> null
        }
    }

    /** Lugar actual (cabecera del mapa en RAM, solo Esmeralda y Rojo Fuego / Verde Hoja en ingles). */
    class Place(val section: Int, val cave: Boolean, val weather: Int, val mapType: Int)

    fun place(): Place? {
        if (mode != 1) return null
        val s = spec ?: return null
        if (s.hdr == 0) return null
        val b = try { Mgba.readMem(s.hdr + 0x14, 4) } catch (e: Throwable) { null } ?: return null
        val sec = b[0].toInt() and 0xFF
        val type = b[3].toInt() and 0xFF
        if (sec > 0xC5 || type > 9) return null
        return Place(sec, (b[1].toInt() and 0xFF) != 0, b[2].toInt() and 0xFF, type)
    }

    private fun wram(): ByteArray? {
        val a = Mgba.readMem(0xC000, 4096) ?: return null
        val b = Mgba.readMem(0xD000, 4096) ?: return null
        return a + b
    }
}

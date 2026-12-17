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
    private class Spec(val count: Int, val party: Int)

    private var mode = 0 // 0 sin detectar, 1 GBA conocido, 2 Game Boy, -1 no compatible
    private var spec: Spec? = null
    private var found: LivePokemon.Found? = null
    private var lastTry = 0L

    private val specs = mapOf(
        "BPEE" to Spec(0x020244E9, 0x020244EC),
        "BPRE" to Spec(0x02024029, 0x02024284),
        "BPGE" to Spec(0x02024029, 0x02024284),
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

    private fun wram(): ByteArray? {
        val a = Mgba.readMem(0xC000, 4096) ?: return null
        val b = Mgba.readMem(0xD000, 4096) ?: return null
        return a + b
    }
}

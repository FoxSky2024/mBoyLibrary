package app.gbalibrary.data

import androidx.compose.ui.graphics.Color

/** Emulador externo al que se le entrega el juego. [activity] es opcional (si es null, lo resuelve Android dentro de [pkg]). */
data class EmulatorDef(val label: String, val pkg: String, val activity: String? = null)

/**
 * Una consola. Los sistemas integrados (GBA/GBC/GB/DS) los ejecuta el motor propio de la app (mGBA / melonDS);
 * los demas ([builtIn] = false) se lanzan con el emulador real instalado en el telefono.
 */
data class ConsoleDef(
    val id: String,
    /** Etiqueta corta: la que usan [app.gbalibrary.ui.systemOf], los chips de filtro y las insignias. */
    val short: String,
    val name: String,
    val maker: String,
    val extensions: Set<String>,
    val accent: Color,
    val bgTop: Color,
    val bgBottom: Color,
    val emulators: List<EmulatorDef>,
    val boxRatio: Float = 0.74f,
    /** Fragmentos (solo a-z0-9, minusculas) de nombre de carpeta para distinguir .iso compartidos. */
    val folderHints: List<String> = listOf(id),
    /** Carpeta de miniaturas en thumbnails.libretro.com (para las portadas automaticas). */
    val libretroDir: String = "",
    val builtIn: Boolean = false,
    /** Texto de "Starting in ..." para los integrados. */
    val engineLabel: String = "",
    /** Extensiones compartidas con otro sistema (.iso, .chd): solo cuentan si la ruta tiene una pista de carpeta de [folderHints]. */
    val hintOnlyExt: Set<String> = emptySet(),
)

object Systems {
    private val dolphin = EmulatorDef("Dolphin", "org.dolphinemu.dolphinemu", "org.dolphinemu.dolphinemu.ui.main.MainActivity")
    private val ppsspp = EmulatorDef("PPSSPP", "org.ppsspp.ppsspp", "org.ppsspp.ppsspp.PpssppActivity")
    private val ppssppGold = EmulatorDef("PPSSPP Gold", "org.ppsspp.ppssppgold", "org.ppsspp.ppssppgold.PpssppActivity")

    /** Sistemas que ya ejecuta la app por dentro. */
    val builtIn: List<ConsoleDef> = listOf(
        ConsoleDef("gba", "GBA", "Game Boy Advance", "Nintendo", setOf("gba", "agb"),
            Color(0xFF5C6BC0), Color(0xFF1F2459), Color(0xFF070816), emptyList(), 0.637f, emptyList(),
            "Nintendo - Game Boy Advance", true, "mGBA"),
        ConsoleDef("gbc", "GBC", "Game Boy Color", "Nintendo", setOf("gbc"),
            Color(0xFF26A69A), Color(0xFF0F4A44), Color(0xFF041412), emptyList(), 0.637f, emptyList(),
            "Nintendo - Game Boy Color", true, "mGBA"),
        ConsoleDef("gb", "GB", "Game Boy", "Nintendo", setOf("gb"),
            Color(0xFF9BBC0F), Color(0xFF3B4A12), Color(0xFF0B1004), emptyList(), 0.637f, emptyList(),
            "Nintendo - Game Boy", true, "mGBA"),
        ConsoleDef("nds", "DS", "Nintendo DS", "Nintendo", setOf("nds"),
            Color(0xFFAB47BC), Color(0xFF3B1A47), Color(0xFF0D0610), emptyList(), 0.72f, emptyList(),
            "Nintendo - Nintendo DS", true, "melonDS"),
        ConsoleDef("nes", "NES", "Nintendo Entertainment System", "Nintendo", setOf("nes"),
            Color(0xFFE53935), Color(0xFF4A1414), Color(0xFF100505), emptyList(), 0.72f, emptyList(),
            "Nintendo - Nintendo Entertainment System", true, "FCEUmm"),
        ConsoleDef("pce", "PCE", "PC Engine", "NEC", setOf("pce", "sgx"),
            Color(0xFFFF9800), Color(0xFF4A2A06), Color(0xFF100905), emptyList(), 0.72f, emptyList(),
            "NEC - PC Engine - TurboGrafx 16", true, "Beetle PCE Fast"),
        ConsoleDef("ps1", "PS1", "PlayStation", "Sony", setOf("chd", "pbp", "iso"),
            Color(0xFF78909C), Color(0xFF1F2A30), Color(0xFF07090A), emptyList(), 0.80f, emptyList(),
            "Sony - PlayStation", true, "PCSX ReARMed"),
        ConsoleDef("snes", "SNES", "Super Nintendo", "Nintendo", setOf("sfc", "smc"),
            Color(0xFF7E57C2), Color(0xFF2A1F4D), Color(0xFF0A0714), emptyList(), 0.72f, emptyList(),
            "Nintendo - Super Nintendo Entertainment System", true, "Snes9x"),
    )

    /** Sistemas que se lanzan con un emulador externo. */
    private val nethersx2 = EmulatorDef("NetherSX2 / AetherSX2", "xyz.aethersx2.android")
    private val armsx2 = EmulatorDef("ARMSX2", "come.nanodata.armsx2")

    val external: List<ConsoleDef> = listOf(
        ConsoleDef("ps2", "PS2", "PlayStation 2", "Sony", setOf("iso", "chd", "cso", "zso", "gz"),
            Color(0xFF3F51B5), Color(0xFF1A1F4D), Color(0xFF060818), listOf(nethersx2, armsx2), 0.72f,
            listOf("ps2", "playstation2", "sonyplaystation2"), "Sony - PlayStation 2", false, "",
            setOf("iso", "chd", "cso", "zso", "gz")),
    )

    val all: List<ConsoleDef> get() = builtIn + external

    fun externalById(id: String): ConsoleDef? = external.firstOrNull { it.id == id }

    /** Busca por etiqueta corta ("GBA", "GCN"...). */
    fun byShort(short: String): ConsoleDef? = all.firstOrNull { it.short == short }

    /** Extensiones que el escaner de sistemas externos tiene que mirar. */
    val externalExtensions: Set<String> by lazy { external.flatMap { it.extensions }.toSet() }

    /**
     * Elige la consola externa de un archivo: por extension y, si varias comparten extension (.iso),
     * por el nombre de las carpetas. Sin pista y con ambiguedad devuelve null (el archivo se ignora).
     */
    fun detectExternal(ext: String, pathHint: String): ConsoleDef? {
        val hint = pathHint.lowercase().filter { it.isLetterOrDigit() }
        val cands = external.filter { c -> ext in c.extensions && (ext !in c.hintOnlyExt || c.folderHints.any { it in hint }) }
        if (cands.size <= 1) return cands.firstOrNull()
        // gana la pista mas larga: "wiiu" antes que "wii"
        return cands.mapNotNull { c ->
            c.folderHints.filter { it in hint }.maxOfOrNull { it.length }?.let { c to it }
        }.maxByOrNull { it.second }?.first
    }
}

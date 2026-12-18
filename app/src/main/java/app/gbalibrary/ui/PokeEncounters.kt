package app.gbalibrary.ui

import android.content.Context
import app.gbalibrary.data.Game

/** Encuentros salvajes por zona (assets/encounters.txt, generado por el CI desde PokeAPI). */
object Encounters {
    class Enc(val dex: Int, val area: String, val version: String, val chance: Int, val method: String, val minL: Int, val maxL: Int)

    private var all: List<Enc>? = null

    @Synchronized
    private fun load(ctx: Context): List<Enc> {
        all?.let { return it }
        val out = ArrayList<Enc>()
        try {
            ctx.assets.open("encounters.txt").bufferedReader().useLines { lines ->
                lines.forEach { l ->
                    val f = l.split(';')
                    if (f.size >= 7) try {
                        out.add(Enc(f[0].toInt(), f[1], f[2], f[3].toIntOrNull() ?: 0, f[4], f[5].toIntOrNull() ?: 0, f[6].toIntOrNull() ?: 0))
                    } catch (e: Exception) { }
                }
            }
        } catch (e: Exception) { }
        all = out
        return out
    }

    private var locs: Map<Int, String>? = null
    /** Seccion del mapa de la region (RAM del juego) -> nombre de ubicacion de PokeAPI (o null). */
    fun locationOf(ctx: Context, section: Int): String? {
        val m = locs ?: try {
            ctx.assets.open("locations.txt").bufferedReader().readLines().mapNotNull {
                val p = it.split(';'); if (p.size == 2) (p[0].trim().toIntOrNull() ?: return@mapNotNull null) to p[1].trim() else null
            }.toMap()
        } catch (e: Exception) { emptyMap() }.also { locs = it }
        return m[section]
    }
    fun areasAt(ctx: Context, version: String, slug: String): List<Pair<String, List<Enc>>> =
        areas(ctx, version).filter { it.first == "$slug-area" || it.first.startsWith("$slug-") }

    fun available(ctx: Context): Boolean = load(ctx).isNotEmpty()

    /** Version de PokeAPI (red, blue, yellow, gold, silver, crystal, ruby, sapphire, emerald, firered, leafgreen) de un juego, o null. */
    fun versionOf(g: Game): String? {
        val t = (g.title + " " + g.fileName).lowercase()
        return when {
            "emerald" in t || "esmeralda" in t || g.code == "BPEE" -> "emerald"
            "fire" in t && "red" in t || "rojo fuego" in t || "firered" in t || g.code == "BPRE" -> "firered"
            "leaf" in t || "verde hoja" in t || "leafgreen" in t || g.code == "BPGE" -> "leafgreen"
            "ruby" in t || "rubi" in t || "rubí" in t || g.code == "AXVE" -> "ruby"
            "sapphire" in t || "zafiro" in t || g.code == "AXPE" -> "sapphire"
            "crystal" in t || "cristal" in t -> "crystal"
            "gold" in t || " oro" in t -> "gold"
            "silver" in t || "plata" in t -> "silver"
            "yellow" in t || "amarillo" in t -> "yellow"
            "blue" in t || "azul" in t -> "blue"
            "red" in t || "rojo" in t || "roja" in t -> "red"
            else -> null
        }
    }

    /** Zonas de una version con sus Pokemon, en orden natural (Ruta 2 antes que Ruta 10). */
    fun areas(ctx: Context, version: String): List<Pair<String, List<Enc>>> =
        load(ctx).filter { it.version == version }.groupBy { it.area }.toList().sortedWith { a, b -> natural(a.first, b.first) }

    fun forSpecies(ctx: Context, dex: Int, version: String): List<Enc> =
        load(ctx).filter { it.dex == dex && it.version == version }.sortedByDescending { it.chance }

    private fun natural(a: String, b: String): Int {
        val ra = Regex("\\d+|\\D+").findAll(a).map { it.value }.toList()
        val rb = Regex("\\d+|\\D+").findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(ra.size, rb.size)) {
            val x = ra[i]; val y = rb[i]
            val c = if (x[0].isDigit() && y[0].isDigit()) x.toLong().compareTo(y.toLong()) else x.compareTo(y)
            if (c != 0) return c
        }
        return ra.size - rb.size
    }

    private val WORDS = mapOf(
        "route" to "Ruta", "town" to "Pueblo", "city" to "Ciudad", "cave" to "Cueva", "forest" to "Bosque", "mt" to "Mt.", "mount" to "Monte",
        "tunnel" to "Túnel", "island" to "Isla", "lake" to "Lago", "sea" to "Mar", "path" to "Camino", "tower" to "Torre", "ruins" to "Ruinas",
        "of" to "de", "league" to "Liga", "victory" to "Victoria", "road" to "Camino", "desert" to "Desierto", "meadow" to "Prado", "garden" to "Jardín",
        "mansion" to "Mansión", "power" to "Energía", "plant" to "Planta", "safari" to "Zona Safari", "zone" to "Zona", "cliff" to "Acantilado",
    )

    fun pretty(slug: String): String {
        var s = slug.removeSuffix("-area")
        for (r in listOf("hoenn-", "kanto-", "johto-", "sevii-")) if (s.startsWith(r)) s = s.removePrefix(r)
        return s.split('-').joinToString(" ") { w -> WORDS[w] ?: w.replaceFirstChar { it.uppercase() } }
    }

    fun rarity(chance: Int): String = when {
        chance >= 30 -> "Común"
        chance >= 10 -> "Poco común"
        chance >= 5 -> "Raro"
        else -> "Muy raro"
    }

    fun methodEs(m: String): String = m.split('/').joinToString(", ") {
        when (it) {
            "walk" -> "Hierba/cueva"; "surf" -> "Surf"; "old-rod" -> "Caña vieja"; "good-rod" -> "Caña buena"; "super-rod" -> "Supercaña"
            "rock-smash" -> "Golpe roca"; "headbutt" -> "Cabezazo"; "gift" -> "Regalo"; "only-one" -> "Único"; "pokeflute" -> "Poké Flauta"
            "squirt-bottle" -> "Regadera"; "wailmer-pail" -> "Wailmer"; else -> it
        }
    }
}

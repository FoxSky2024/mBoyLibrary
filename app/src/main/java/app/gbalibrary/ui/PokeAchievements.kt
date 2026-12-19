package app.gbalibrary.ui

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.ui.graphics.vector.ImageVector
import app.gbalibrary.data.DataDir
import app.gbalibrary.data.Game
import app.gbalibrary.data.Profile
import app.gbalibrary.savedata.PokeSave
import app.gbalibrary.savedata.PokeSaves
import app.gbalibrary.savedata.Species
import java.io.File

class PokeAch(val key: String, val name: String, val desc: String, val icon: ImageVector, val test: (PokeSave) -> Boolean)

/**
 * Logros de los juegos de Pokemon (Gen 1-3), calculados leyendo el archivo de guardado: capturar ciertos
 * Pokemon, completar la Pokedex, conseguir un shiny, etc. Son por juego y por usuario, y no cuentan para el platino.
 */
object PokeAchievements {
    private fun names(vararg d: Int) = d.joinToString(", ") { Species.name(it) }

    private fun specific(key: String, name: String, vararg d: Int) =
        PokeAch(key, name, if (d.size == 1) "Captura a ${Species.name(d[0])}" else "Captura a ${names(*d)}", Icons.Filled.Verified) { it.hasAll(*d) }

    fun defs(gen: Int): List<PokeAch> {
        val out = ArrayList<PokeAch>()
        out.add(PokeAch("first", "Primera captura", "Captura tu primer Pokémon", Icons.Filled.Verified) { it.ownedCount >= 1 })
        val steps = when (gen) { 1 -> listOf(10, 25, 50, 100); 2 -> listOf(25, 50, 100, 200); else -> listOf(25, 50, 100, 200, 300) }
        steps.forEach { n -> out.add(PokeAch("dex$n", "Entrenador: $n", "Captura $n Pokémon distintos", Icons.Filled.EmojiEvents) { it.ownedCount >= n }) }
        val max = when (gen) { 1 -> 151; 2 -> 251; else -> 386 }
        out.add(PokeAch("dexall", "¡Pokédex completa!", "Captura los $max Pokémon", Icons.Filled.EmojiEvents) { it.ownedCount >= max })
        out.add(PokeAch("party6", "Equipo completo", "Lleva 6 Pokémon en el equipo", Icons.Filled.SportsEsports) { it.party.size >= 6 })
        out.add(PokeAch("lv100", "Nivel 100", "Ten un Pokémon de nivel 100 en el equipo", Icons.Filled.SportsEsports) { s -> s.party.any { it.level >= 100 } })
        if (gen >= 2) {
            out.add(PokeAch("shiny1", "¡Un shiny!", "Consigue un Pokémon shiny", Icons.Filled.Star) { it.shinies.isNotEmpty() })
            out.add(PokeAch("shiny3", "Cazador de shinys", "Consigue 3 Pokémon shiny", Icons.Filled.Star) { it.shinies.size >= 3 })
        }
        when (gen) {
            1 -> {
                out.add(specific("pikachu", "El ratón eléctrico", 25))
                out.add(specific("starters", "Iniciales de Kanto", 1, 4, 7))
                out.add(specific("eevee", "Eevee y sus evoluciones", 133, 134, 135, 136))
                out.add(specific("birds", "Aves legendarias", 144, 145, 146))
                out.add(specific("dragonite", "Dragón de Kanto", 149))
                out.add(specific("snorlax", "El gran durmiente", 143))
                out.add(specific("mewtwo", "Mewtwo", 150))
                out.add(specific("mew", "Mew", 151))
            }
            2 -> {
                out.add(specific("starters", "Iniciales de Johto", 152, 155, 158))
                out.add(specific("pichu", "Pichu", 172))
                out.add(specific("eeveelutions", "Espeon y Umbreon", 196, 197))
                out.add(specific("beasts", "Bestias legendarias", 243, 244, 245))
                out.add(specific("tyranitar", "Tyranitar", 248))
                out.add(specific("lugia", "Lugia", 249))
                out.add(specific("hooh", "Ho-Oh", 250))
                out.add(specific("celebi", "Celebi", 251))
            }
            else -> {
                out.add(specific("starters", "Iniciales de Hoenn", 252, 255, 258))
                out.add(specific("pikachu", "El ratón eléctrico", 25))
                out.add(specific("gardevoir", "Gardevoir", 282))
                out.add(specific("salamence", "Salamence", 373))
                out.add(specific("metagross", "Metagross", 376))
                out.add(specific("regis", "Los tres Regis", 377, 378, 379))
                out.add(specific("lati", "Latias y Latios", 380, 381))
                out.add(specific("kyogre", "Kyogre", 382))
                out.add(specific("groudon", "Groudon", 383))
                out.add(specific("rayquaza", "Rayquaza", 384))
                out.add(specific("jirachi", "Jirachi", 385))
                out.add(specific("deoxys", "Deoxys", 386))
            }
        }
        return out
    }

    /** Claves de los logros cumplidos por [s]. */
    fun earned(s: PokeSave): List<PokeAch> = defs(s.gen).filter { it.test(s) }

    /**
     * Lee el guardado de cada juego del usuario activo y desbloquea los logros nuevos. Devuelve los avisos
     * (maximo 3 por pasada: el resto se desbloquea sin avisar, para no llenar la pantalla).
     */
    /** Igual que [scan] para un solo juego (se usa mientras se juega, para avisar al instante como Steam). */
    fun scanGame(ctx: Context, g: Game): List<AchToast> = scan(ctx, listOf(g))

    fun scan(ctx: Context, games: List<Game>): List<AchToast> {
        val toasts = ArrayList<AchToast>()
        val dir = DataDir.saves(ctx)
        for (g in games) {
            val f = File(dir, "${g.id}.sav")
            val isPoke = Encounters.versionOf(g) != null
            val sav = if (f.exists() && f.length() >= 0x8000L) try { PokeSaves.read(f) } catch (e: Exception) { null } else null
            val list = GameAchs.all(ctx, g, sav)
            var last: GAch? = null
            for (a in list) {
                if (!a.ok) continue
                last = a
                if (Profile.unlockPoke("${g.id}|${a.key}") && toasts.size < 3) toasts.add(AchToast(a.name, "${g.title}: ${a.desc}", a.icon, false, a.rarity))
            }
            // platino del juego: todos sus logros; en los Pokemon hace falta poder leer el guardado
            val ready = !isPoke || sav != null
            if (ready && list.isNotEmpty() && list.all { it.ok } && Profile.markComplete(g.id)) {
                toasts.add(AchToast("Platino: ${g.title}", "Todos los logros del juego conseguidos", Icons.Filled.EmojiEvents, true, TRarity.PLATINO))
            }
        }
        return toasts
    }
}

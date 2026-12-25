package app.gbalibrary.data

import android.content.Context
import app.gbalibrary.ui.PokeData
import java.util.Random

/**
 * "Mundial" por regiones: eliminatoria de 32 Pokémon (16avos, octavos, cuartos, semis y final). Los combates se calculan
 * de antemano (la pantalla solo los reproduce): cada Pokémon ataca con un movimiento de su tipo con efectividad de tipos,
 * y el ganador roba la estadística del rival que más supera a la suya. Las cuotas salen de simular el torneo muchas veces.
 */
object Tourney {
    class Region(val id: Int, val name: String, val from: Int, val to: Int)

    val regions = listOf(Region(0, "Kanto", 1, 151), Region(1, "Johto", 152, 251), Region(2, "Hoenn", 252, 386))
    val STAT_ES = listOf("PS", "Ataque", "Defensa", "At. esp.", "Def. esp.", "Velocidad")
    val STAKES = listOf(10, 25, 50, 100)
    const val MAX_PICKS = 3
    const val SIZE = 32
    val ROUND_NAMES = listOf("16avos", "Octavos", "Cuartos", "Semis", "Final")
    val ROUND_SIZES = intArrayOf(16, 8, 4, 2, 1)
    val ROUND_OFFSET = intArrayOf(0, 16, 24, 28, 30)
    const val TOTAL_MATCHES = 31

    fun roundOf(match: Int): Int { var r = 0; while (r < 4 && match >= ROUND_OFFSET[r + 1]) r++; return r }

    class Mon(val dex: Int, val stats: IntArray, val types: List<String>) {
        fun copy() = Mon(dex, stats.copyOf(), types)
    }

    /** Un golpe: [side] 0 = el primero del duelo (a), 1 = el segundo (b). hp0/hp1 = vida restante tras el golpe. */
    class Hit(val side: Int, val dmg: Int, val hp0: Int, val hp1: Int, val crit: Boolean, val eff: Double, val move: String)

    /** Duelo entre dos del campo (índices). [stat] = estadística robada (-1 ninguna) y [value] su nuevo valor. [sa]/[sb] = estadísticas al empezar. */
    class Duel(val a: Int, val b: Int, val max0: Int, val max1: Int, val hits: List<Hit>, val winner: Int, val loser: Int,
               val stat: Int, val value: Int, val pA: Double, val sa: IntArray, val sb: IntArray)

    class Run(val region: Int, val field: List<Mon>, val rounds: List<List<Duel>>, val champion: Int, val odds: DoubleArray, val finalStats: List<IntArray>)

    // ---- tipos ----
    private val SUPER = mapOf(
        "normal" to listOf(), "fire" to listOf("grass", "ice", "bug", "steel"), "water" to listOf("fire", "ground", "rock"),
        "electric" to listOf("water", "flying"), "grass" to listOf("water", "ground", "rock"), "ice" to listOf("grass", "ground", "flying", "dragon"),
        "fighting" to listOf("normal", "ice", "rock", "dark", "steel"), "poison" to listOf("grass"), "ground" to listOf("fire", "electric", "poison", "rock", "steel"),
        "flying" to listOf("grass", "fighting", "bug"), "psychic" to listOf("fighting", "poison"), "bug" to listOf("grass", "psychic", "dark"),
        "rock" to listOf("fire", "ice", "flying", "bug"), "ghost" to listOf("psychic", "ghost"), "dragon" to listOf("dragon"),
        "dark" to listOf("psychic", "ghost"), "steel" to listOf("ice", "rock"),
    )
    private val RESIST = mapOf(
        "normal" to listOf("rock", "steel"), "fire" to listOf("fire", "water", "rock", "dragon"), "water" to listOf("water", "grass", "dragon"),
        "electric" to listOf("electric", "grass", "dragon"), "grass" to listOf("fire", "grass", "poison", "flying", "bug", "dragon", "steel"),
        "ice" to listOf("fire", "water", "ice", "steel"), "fighting" to listOf("poison", "flying", "psychic", "bug"),
        "poison" to listOf("poison", "ground", "rock", "ghost"), "ground" to listOf("grass", "bug"), "flying" to listOf("electric", "rock", "steel"),
        "psychic" to listOf("psychic", "steel"), "bug" to listOf("fire", "fighting", "poison", "flying", "ghost", "steel"),
        "rock" to listOf("fighting", "ground", "steel"), "ghost" to listOf("dark", "steel"), "dragon" to listOf("steel"),
        "dark" to listOf("fighting", "dark", "steel"), "steel" to listOf("fire", "water", "electric", "steel"),
    )
    private val IMMUNE = mapOf(
        "normal" to listOf("ghost"), "electric" to listOf("ground"), "fighting" to listOf("ghost"), "poison" to listOf("steel"),
        "ground" to listOf("flying"), "psychic" to listOf("dark"), "ghost" to listOf("normal"),
    )
    private val MOVES = mapOf(
        "normal" to ("Golpe Cuerpo" to "Hiperrayo"), "fire" to ("Puño Fuego" to "Lanzallamas"), "water" to ("Cascada" to "Surf"),
        "electric" to ("Puño Trueno" to "Rayo"), "grass" to ("Hoja Afilada" to "Energibola"), "ice" to ("Colmillo Hielo" to "Rayo Hielo"),
        "fighting" to ("Doble Patada" to "Onda Vacío"), "poison" to ("Puya Nociva" to "Bomba Lodo"), "ground" to ("Terremoto" to "Bofetón Lodo"),
        "flying" to ("Pico Taladro" to "Aire Afilado"), "psychic" to ("Cabezazo Zen" to "Psíquico"), "bug" to ("Megacuerno" to "Zumbido"),
        "rock" to ("Avalancha" to "Poder Pasado"), "ghost" to ("Garra Umbría" to "Bola Sombra"), "dragon" to ("Garra Dragón" to "Pulso Dragón"),
        "dark" to ("Triturar" to "Pulso Umbrío"), "steel" to ("Cabeza de Hierro" to "Foco Resplandor"),
    )

    fun effect(att: String, def: List<String>): Double {
        var e = 1.0
        for (d in def) {
            if (IMMUNE[att]?.contains(d) == true) return 0.0
            if (SUPER[att]?.contains(d) == true) e *= 2.0
            if (RESIST[att]?.contains(d) == true) e *= 0.5
        }
        return e
    }

    /** Los dos movimientos del Pokémon (físico, especial) según su primer tipo. */
    fun moves(m: Mon): List<String> {
        val t = m.types.firstOrNull() ?: "normal"
        val p = MOVES[t] ?: MOVES["normal"]!!
        return listOf(p.first, p.second)
    }

    private class Sim(val hits: List<Hit>, val aWins: Boolean, val max0: Int, val max1: Int)

    private fun sim(a: Mon, b: Mon, rnd: Random): Sim {
        val max0 = a.stats[0] * 2 + 40; val max1 = b.stats[0] * 2 + 40
        var h0 = max0; var h1 = max1
        val hits = ArrayList<Hit>()
        var turn = if (a.stats[5] > b.stats[5] || (a.stats[5] == b.stats[5] && rnd.nextBoolean())) 0 else 1
        var n = 0
        while (h0 > 0 && h1 > 0 && n < 60) {
            val att = if (turn == 0) a else b
            val def = if (turn == 0) b else a
            val physical = att.stats[1] >= att.stats[3]
            // el tipo propio que mejor le va contra el rival
            var type = att.types.firstOrNull() ?: "normal"; var eff = effect(type, def.types)
            for (t in att.types) { val e = effect(t, def.types); if (e > eff) { eff = e; type = t } }
            val pair = MOVES[type] ?: MOVES["normal"]!!
            val move = if (physical) pair.first else pair.second
            val power = if (physical) att.stats[1] else att.stats[3]
            val guard = (if (physical) def.stats[2] else def.stats[4]).coerceAtLeast(10)
            val crit = rnd.nextInt(16) == 0
            var d = power * 30.0 / guard * (0.85 + rnd.nextDouble() * 0.15) * eff
            if (crit) d *= 1.5
            val dmg = if (eff == 0.0) 0 else d.toInt().coerceAtLeast(3)
            if (turn == 0) h1 = (h1 - dmg).coerceAtLeast(0) else h0 = (h0 - dmg).coerceAtLeast(0)
            hits.add(Hit(turn, dmg, h0, h1, crit, eff, move))
            turn = 1 - turn; n++
        }
        val aWins = if (h0 <= 0 && h1 > 0) false else if (h1 <= 0 && h0 > 0) true else (h0 * 1000L / max0) >= (h1 * 1000L / max1)
        return Sim(hits, aWins, max0, max1)
    }

    private fun duel(field: Array<Mon>, ia: Int, ib: Int, rnd: Random, withProb: Boolean): Duel {
        val a = field[ia]; val b = field[ib]
        val s = sim(a, b, rnd)
        val pa = if (withProb) { val pr = Random(rnd.nextLong()); (0 until 100).count { sim(a, b, pr).aWins } / 100.0 } else 0.5
        val sa = a.stats.copyOf(); val sb = b.stats.copyOf()
        val w = if (s.aWins) ia else ib
        val l = if (s.aWins) ib else ia
        val win = field[w]; val lose = field[l]
        var best = -1; var diff = 0
        for (k in 0..5) { val dd = lose.stats[k] - win.stats[k]; if (dd > diff) { diff = dd; best = k } }
        var value = 0
        if (best >= 0) { value = lose.stats[best]; win.stats[best] = value }
        return Duel(ia, ib, s.max0, s.max1, s.hits, w, l, best, value, pa, sa, sb)
    }

    private fun playAll(base: List<Mon>, rnd: Random, withProb: Boolean): Run {
        val field = Array(base.size) { base[it].copy() }
        var alive = (0 until SIZE).toList()
        val rounds = ArrayList<List<Duel>>()
        while (alive.size > 1) {
            val ds = ArrayList<Duel>()
            for (k in alive.indices step 2) ds.add(duel(field, alive[k], alive[k + 1], rnd, withProb))
            rounds.add(ds)
            alive = ds.map { it.winner }
        }
        return Run(-1, base, rounds, alive[0], DoubleArray(base.size), field.map { it.stats.copyOf() })
    }

    /** Prepara un torneo nuevo de [region] (null si faltan los datos de especies). */
    fun create(ctx: Context, region: Int): Run? {
        val r = regions[region]
        val rnd = Random(System.nanoTime())
        val pool = (r.from..r.to).filter { PokeData.get(ctx, it) != null }.shuffled(rnd)
        if (pool.size < SIZE) return null
        val base = pool.take(SIZE).map { val i = PokeData.get(ctx, it)!!; Mon(it, i.stats.copyOf(), i.types) }
        val wins = IntArray(SIZE)
        val sim = Random(7L + base.sumOf { it.dex })
        val n = 400
        repeat(n) { wins[playAll(base, sim, false).champion]++ }
        val odds = DoubleArray(SIZE) { i ->
            val p = (wins[i] + 1.0) / (n + SIZE.toDouble())
            Math.round((0.9 / p).coerceIn(1.5, 99.0) * 10.0) / 10.0
        }
        val run = playAll(base, rnd, true)
        return Run(region, base, run.rounds, run.champion, odds, run.finalStats)
    }

    // ---- estadísticas simples guardadas en el dispositivo ----
    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("tourney", Context.MODE_PRIVATE)
    fun played(ctx: Context) = sp(ctx).getInt("played", 0)
    fun won(ctx: Context) = sp(ctx).getInt("won", 0)
    fun net(ctx: Context) = sp(ctx).getInt("net", 0)
    fun record(ctx: Context, anyWin: Boolean, net: Int) {
        val s = sp(ctx)
        s.edit().putInt("played", s.getInt("played", 0) + 1).putInt("won", s.getInt("won", 0) + if (anyWin) 1 else 0).putInt("net", s.getInt("net", 0) + net).apply()
    }
}

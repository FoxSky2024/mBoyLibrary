package app.gbalibrary.data

import android.content.Context
import app.gbalibrary.ui.PokeData
import java.util.Random

/**
 * Torneo "Battle Royale" por regiones: 8 Pokémon, dos grupos de 4 (semifinales + final de grupo) y una gran final.
 * El que gana un duelo roba la estadística más alta del derrotado. Todo el torneo se calcula de antemano
 * (la pantalla solo lo reproduce) y las cuotas salen de simular el torneo muchas veces.
 */
object Tourney {
    class Region(val id: Int, val name: String, val from: Int, val to: Int)

    val regions = listOf(Region(0, "Kanto", 1, 151), Region(1, "Johto", 152, 251), Region(2, "Hoenn", 252, 386))
    val STAT_ES = listOf("PS", "ATAQUE", "DEFENSA", "AT. ESP.", "DEF. ESP.", "VELOC.")
    val STAKES = listOf(10, 25, 50, 100)
    const val MAX_PICKS = 3

    class Mon(val dex: Int, val stats: IntArray) {
        fun copy() = Mon(dex, stats.copyOf())
    }

    /** Un golpe: [side] 0 = el primero del duelo, 1 = el segundo; hp0/hp1 = vida restante (0..1000). */
    class Hit(val side: Int, val dmg: Int, val hp0: Int, val hp1: Int, val crit: Boolean)

    /** Duelo entre dos Pokémon del campo (índices). [stat] = estadística robada (-1 ninguna) y [value] su nuevo valor. */
    class Duel(val a: Int, val b: Int, val hits: List<Hit>, val winner: Int, val loser: Int, val stat: Int, val value: Int)

    class Group(val members: IntArray, val duels: List<Duel>, val winner: Int)

    class Run(val region: Int, val field: List<Mon>, val groups: List<Group>, val finalDuel: Duel, val champion: Int,
              val odds: DoubleArray, val finalStats: List<IntArray>)

    private fun duel(field: Array<Mon>, ia: Int, ib: Int, rnd: Random): Duel {
        val a = field[ia]; val b = field[ib]
        val max0 = a.stats[0] * 2 + 60; val max1 = b.stats[0] * 2 + 60
        var h0 = max0; var h1 = max1
        val hits = ArrayList<Hit>()
        val aFirst = a.stats[5] > b.stats[5] || (a.stats[5] == b.stats[5] && rnd.nextBoolean())
        var turn = if (aFirst) 0 else 1
        var n = 0
        fun power(m: Mon) = maxOf(m.stats[1], m.stats[3])
        fun guard(m: Mon, vs: Mon) = if (vs.stats[1] >= vs.stats[3]) m.stats[2] else m.stats[4]
        while (h0 > 0 && h1 > 0 && n < 60) {
            val att = if (turn == 0) a else b
            val def = if (turn == 0) b else a
            val crit = rnd.nextInt(16) == 0
            var d = (power(att) * 34.0 / guard(def, att).coerceAtLeast(10)) * (0.85 + rnd.nextDouble() * 0.15)
            if (crit) d *= 1.5
            val dmg = d.toInt().coerceAtLeast(4)
            if (turn == 0) h1 = (h1 - dmg).coerceAtLeast(0) else h0 = (h0 - dmg).coerceAtLeast(0)
            hits.add(Hit(turn, dmg, (h0 * 1000L / max0).toInt(), (h1 * 1000L / max1).toInt(), crit))
            turn = 1 - turn; n++
        }
        val aWins = if (h0 <= 0 && h1 > 0) false else if (h1 <= 0 && h0 > 0) true else (h0 * 1000L / max0) >= (h1 * 1000L / max1)
        val w = if (aWins) ia else ib
        val l = if (aWins) ib else ia
        // roba la estadística del derrotado que más supera a la del ganador
        val win = field[w]; val lose = field[l]
        var best = -1; var diff = 0
        for (s in 0..5) { val dd = lose.stats[s] - win.stats[s]; if (dd > diff) { diff = dd; best = s } }
        var value = 0
        if (best >= 0) { value = lose.stats[best]; win.stats[best] = value }
        return Duel(ia, ib, hits, w, l, best, value)
    }

    private fun playGroup(field: Array<Mon>, m: IntArray, rnd: Random): Group {
        val d1 = duel(field, m[0], m[1], rnd)
        val d2 = duel(field, m[2], m[3], rnd)
        val d3 = duel(field, d1.winner, d2.winner, rnd)
        return Group(m, listOf(d1, d2, d3), d3.winner)
    }

    /** Juega un torneo completo sobre una copia del campo; devuelve (grupos, final, campeón, stats finales). */
    private fun playAll(base: List<Mon>, rnd: Random): Run {
        val field = Array(base.size) { base[it].copy() }
        val g1 = playGroup(field, intArrayOf(0, 1, 2, 3), rnd)
        val g2 = playGroup(field, intArrayOf(4, 5, 6, 7), rnd)
        val fin = duel(field, g1.winner, g2.winner, rnd)
        return Run(-1, base, listOf(g1, g2), fin, fin.winner, DoubleArray(base.size), field.map { it.stats.copyOf() })
    }

    /** Prepara un torneo nuevo de [region] (puede devolver null si faltan los datos de especies). */
    fun create(ctx: Context, region: Int): Run? {
        val r = regions[region]
        val rnd = Random(System.nanoTime())
        val pool = (r.from..r.to).filter { PokeData.get(ctx, it) != null }.shuffled(rnd)
        if (pool.size < 8) return null
        val base = pool.take(8).map { Mon(it, PokeData.get(ctx, it)!!.stats.copyOf()) }
        // cuotas: se simula el torneo 300 veces con la misma regla
        val wins = IntArray(8)
        val sim = Random(7L + base.sumOf { it.dex })
        repeat(300) { wins[playAll(base, sim).champion]++ }
        val odds = DoubleArray(8) { i ->
            val p = (wins[i] + 1.0) / (300 + 8.0)
            (Math.round((0.9 / p).coerceIn(1.2, 12.0) * 10.0) / 10.0)
        }
        val run = playAll(base, rnd)
        return Run(region, base, run.groups, run.finalDuel, run.champion, odds, run.finalStats)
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

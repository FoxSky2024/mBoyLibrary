package app.gbalibrary.data

import android.content.Context
import app.gbalibrary.ui.PokeData
import java.util.Random

/**
 * "Mundial" por regiones: eliminatoria de 32 Pokémon (16avos, octavos, cuartos, semis y final). Los combates se calculan
 * de antemano (la pantalla solo los reproduce). Cada Pokémon empieza con una "build" de 4 movimientos y en cada turno usa
 * el más útil contra su rival (potencia × tipo × STAB × efectividad × precisión). El ganador roba la estadística del
 * rival que más le sirve y, si le conviene, un movimiento (si ninguno le sirve, no toma ninguno).
 */
object Tourney {
    class Region(val id: Int, val name: String, val from: Int, val to: Int)

    val regions = listOf(Region(0, "Kanto", 1, 151), Region(1, "Johto", 152, 251), Region(2, "Hoenn", 252, 386))
    val STAT_ES = listOf("PS", "Ataque", "Defensa", "At. esp.", "Def. esp.", "Velocidad")
    val STAKES = listOf(10, 25, 50, 100)
    const val MAX_PICKS = 3
    /** 63 participantes: los 62 más débiles juegan la Previa (31 combates) y el más fuerte entra directo al cuadro de 32. */
    const val SIZE = 63
    val ROUND_NAMES = listOf("Previa", "16avos", "Octavos", "Cuartos", "Semis", "Final")
    val ROUND_SIZES = intArrayOf(31, 16, 8, 4, 2, 1)
    val ROUND_OFFSET = intArrayOf(0, 31, 47, 55, 59, 61)
    const val TOTAL_MATCHES = 62

    fun roundOf(match: Int): Int { var r = 0; while (r < 5 && match >= ROUND_OFFSET[r + 1]) r++; return r }

    class Move(val name: String, val type: String, val power: Int, val physical: Boolean, val acc: Int)

    class Mon(val dex: Int, val stats: IntArray, val types: List<String>, val moves: MutableList<Move>) {
        fun copy() = Mon(dex, stats.copyOf(), types, moves.toMutableList())
    }

    /** Un golpe: [side] 0 = el primero del duelo (a), 1 = el segundo (b). hp0/hp1 = vida restante tras el golpe. */
    class Hit(val side: Int, val dmg: Int, val hp0: Int, val hp1: Int, val crit: Boolean, val eff: Double, val move: Move, val miss: Boolean)

    /**
     * Duelo entre dos del campo (índices). [stat] = estadística robada (-1 ninguna) y [value] su nuevo valor.
     * [sa]/[sb] y [ma]/[mb] = estadísticas y movimientos al empezar. [stolenMove] = movimiento robado y [droppedMove] el que sustituye.
     */
    class Duel(val a: Int, val b: Int, val max0: Int, val max1: Int, val hits: List<Hit>, val winner: Int, val loser: Int,
               val stat: Int, val value: Int, val pA: Double, val sa: IntArray, val sb: IntArray,
               val ma: List<Move>, val mb: List<Move>, val stolenMove: Move?, val droppedMove: Move?,
               val firstSide: Int, val winHp: Int, val winMax: Int, val finisher: Hit?)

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

    fun effect(att: String, def: List<String>): Double {
        var e = 1.0
        for (d in def) {
            if (IMMUNE[att]?.contains(d) == true) return 0.0
            if (SUPER[att]?.contains(d) == true) e *= 2.0
            if (RESIST[att]?.contains(d) == true) e *= 0.5
        }
        return e
    }

    // ---- movimientos: nombre|potencia|F/E|precisión ----
    private val POOL: Map<String, List<Move>> = run {
        fun mv(type: String, s: String) = s.split("|").let { Move(it[0], type, it[1].toInt(), it[2] == "F", it[3].toInt()) }
        mapOf(
            "normal" to listOf("Golpe Cuerpo|85|F|100", "Doble Filo|120|F|100", "Triataque|80|E|100", "Hiperrayo|150|E|90"),
            "fire" to listOf("Puño Fuego|75|F|100", "Envite Ígneo|120|F|100", "Lanzallamas|90|E|100", "Llamarada|110|E|85"),
            "water" to listOf("Cascada|80|F|100", "Acua Cola|90|F|90", "Surf|90|E|100", "Hidrobomba|110|E|80"),
            "electric" to listOf("Puño Trueno|75|F|100", "Colmillo Rayo|65|F|95", "Rayo|90|E|100", "Trueno|110|E|70"),
            "grass" to listOf("Hoja Afilada|90|F|95", "Látigo Cepa|80|F|100", "Energibola|90|E|100", "Lluevehojas|130|E|90"),
            "ice" to listOf("Colmillo Hielo|65|F|95", "Puño Hielo|75|F|100", "Rayo Hielo|90|E|100", "Ventisca|110|E|70"),
            "fighting" to listOf("A Bocajarro|120|F|100", "Patada Salto|100|F|95", "Esfera Aural|80|E|100", "Onda Certera|120|E|70"),
            "poison" to listOf("Puya Nociva|80|F|100", "Cross Veneno|70|F|100", "Bomba Lodo|90|E|100", "Residuos|65|E|100"),
            "ground" to listOf("Terremoto|100|F|100", "Excavar|80|F|100", "Bofetón Lodo|65|E|100", "Tierra Viva|90|E|100"),
            "flying" to listOf("Pico Taladro|80|F|100", "Ave Brava|120|F|100", "Aire Afilado|75|E|95", "Vendaval|110|E|70"),
            "psychic" to listOf("Cabezazo Zen|80|F|90", "Psicocorte|70|F|100", "Psíquico|90|E|100", "Premonición|120|E|100"),
            "bug" to listOf("Megacuerno|120|F|85", "Tijera X|80|F|100", "Zumbido|90|E|100", "Pulso Bicho|90|E|100"),
            "rock" to listOf("Avalancha|75|F|90", "Roca Afilada|100|F|80", "Poder Pasado|60|E|100", "Joya de Luz|80|E|100"),
            "ghost" to listOf("Garra Umbría|70|F|100", "Golpe Fantasma|90|F|100", "Bola Sombra|80|E|100", "Tinieblas|70|E|100"),
            "dragon" to listOf("Garra Dragón|80|F|100", "Cola Dragón|60|F|90", "Pulso Dragón|85|E|100", "Cometa Draco|130|E|90"),
            "dark" to listOf("Triturar|80|F|100", "Juego Sucio|95|F|100", "Pulso Umbrío|80|E|100", "Rayo Umbrío|90|E|100"),
            "steel" to listOf("Cabeza de Hierro|80|F|100", "Puño Meteoro|90|F|90", "Cañón Destello|80|E|100", "Foco Resplandor|100|E|85"),
        ).mapValues { (t, l) -> l.map { mv(t, it) } }
    }
    val TYPES = POOL.keys.toList()

    /** Valor esperado de un movimiento de [m] (con sus estadísticas actuales) contra los tipos [vs]; defensas opcionales. */
    private fun score(m: Move, user: Mon, vs: List<String>, atkVs: Mon?): Double {
        val stab = if (m.type in user.types) 1.5 else 1.0
        val a = if (m.physical) user.stats[1] else user.stats[3]
        val d = if (atkVs == null) 80 else (if (m.physical) atkVs.stats[2] else atkVs.stats[4]).coerceAtLeast(10)
        return m.power * stab * effect(m.type, vs) * (m.acc / 100.0) * a.toDouble() / d
    }

    /** Build inicial: 2 movimientos del tipo propio y 2 de cobertura, según el lado fuerte (físico o especial). */
    private fun build(types: List<String>, stats: IntArray, rnd: Random): MutableList<Move> {
        val phys = stats[1] >= stats[3]
        val out = ArrayList<Move>()
        fun best(t: String, notIn: List<Move>): Move? = POOL[t]?.filter { it !in notIn }?.sortedByDescending { (if (it.physical == phys) 1.3 else 1.0) * it.power * it.acc / 100.0 }?.firstOrNull()
        val own = types.ifEmpty { listOf("normal") }
        best(own[0], out)?.let { out.add(it) }
        best(own.getOrElse(1) { own[0] }, out)?.let { out.add(it) }
        // cobertura: tipos que golpean fuerte a más tipos todavía no cubiertos
        val covered = HashSet<String>(); own.forEach { t -> TYPES.forEach { d -> if (effect(t, listOf(d)) >= 2.0) covered.add(d) } }
        while (out.size < 4) {
            val cand = TYPES.filter { t -> out.none { it.type == t } }.maxByOrNull { t ->
                TYPES.count { d -> d !in covered && effect(t, listOf(d)) >= 2.0 } + rnd.nextDouble() * 0.9
            } ?: break
            best(cand, out)?.let { out.add(it); TYPES.forEach { d -> if (effect(cand, listOf(d)) >= 2.0) covered.add(d) } } ?: break
        }
        return out
    }

    private class Sim(val hits: List<Hit>, val aWins: Boolean, val max0: Int, val max1: Int, val firstSide: Int)

    private fun sim(a: Mon, b: Mon, rnd: Random): Sim {
        val max0 = (a.stats[0] * 2).coerceAtLeast(40); val max1 = (b.stats[0] * 2).coerceAtLeast(40)
        var h0 = max0; var h1 = max1
        val hits = ArrayList<Hit>()
        val first = if (a.stats[5] > b.stats[5] || (a.stats[5] == b.stats[5] && rnd.nextBoolean())) 0 else 1
        var turn = first
        var n = 0
        while (h0 > 0 && h1 > 0 && n < 80) {
            val att = if (turn == 0) a else b
            val def = if (turn == 0) b else a
            // elige el movimiento más útil contra este rival
            val mv = att.moves.maxByOrNull { score(it, att, def.types, def) } ?: att.moves.first()
            val eff = effect(mv.type, def.types)
            val miss = rnd.nextInt(100) >= mv.acc
            val crit = rnd.nextInt(16) == 0
            var dmg = 0
            if (!miss && eff > 0.0) {
                val A = (if (mv.physical) att.stats[1] else att.stats[3]).toDouble()
                val D = (if (mv.physical) def.stats[2] else def.stats[4]).coerceAtLeast(10).toDouble()
                var d = (22.0 * mv.power * A / D / 50.0 + 2.0) * 0.35
                if (mv.type in att.types) d *= 1.5
                d *= eff * (0.85 + rnd.nextDouble() * 0.15)
                if (crit) d *= 1.5
                dmg = d.toInt().coerceAtLeast(1)
            }
            if (turn == 0) h1 = (h1 - dmg).coerceAtLeast(0) else h0 = (h0 - dmg).coerceAtLeast(0)
            hits.add(Hit(turn, dmg, h0, h1, crit && !miss, eff, mv, miss))
            turn = 1 - turn; n++
        }
        val aWins = if (h0 <= 0 && h1 > 0) false else if (h1 <= 0 && h0 > 0) true else (h0 * 1000L / max0) >= (h1 * 1000L / max1)
        return Sim(hits, aWins, max0, max1, first)
    }

    private fun duel(field: Array<Mon>, ia: Int, ib: Int, rnd: Random, withProb: Boolean): Duel {
        val a = field[ia]; val b = field[ib]
        val s = sim(a, b, rnd)
        val pa = if (withProb) { val pr = Random(rnd.nextLong()); (0 until 100).count { sim(a, b, pr).aWins } / 100.0 } else 0.5
        val sa = a.stats.copyOf(); val sb = b.stats.copyOf()
        val ma = a.moves.toList(); val mb = b.moves.toList()
        val w = if (s.aWins) ia else ib
        val l = if (s.aWins) ib else ia
        val win = field[w]; val lose = field[l]
        // estadística robada: la que más aporta al estilo del ganador (si no le sirve ninguna, no roba)
        val physBuild = win.moves.count { it.physical } >= 2
        val wts = doubleArrayOf(1.0, if (physBuild) 1.0 else 0.35, 1.0, if (physBuild) 0.35 else 1.0, 1.0, 1.0)
        var best = -1; var bestScore = 3.0
        for (k in 0..5) { val sc = (lose.stats[k] - win.stats[k]) * wts[k]; if (sc > bestScore) { bestScore = sc; best = k } }
        var value = 0
        if (best >= 0) { value = lose.stats[best]; win.stats[best] = value }
        // movimiento robado: solo si es claramente mejor que el peor que ya tiene
        var stolen: Move? = null; var dropped: Move? = null
        fun base(m: Move) = m.power * (if (m.type in win.types) 1.5 else 1.0) * (m.acc / 100.0) * (if (m.physical) win.stats[1] else win.stats[3]) / 100.0
        val worst = win.moves.minByOrNull { base(it) }
        if (worst != null) {
            fun useful(m: Move): Double = base(m) * (if (win.moves.any { it.type == m.type && it !== worst }) 1.0 else 1.25)
            val cand = lose.moves.filter { m -> win.moves.none { it.name == m.name } }.maxByOrNull { useful(it) }
            if (cand != null && useful(cand) > useful(worst) * 1.2) { stolen = cand; dropped = worst; win.moves.remove(worst); win.moves.add(cand) }
        }
        val last = s.hits.lastOrNull { it.dmg > 0 && (it.side == 0) == s.aWins }
        val wHp = if (s.aWins) s.hits.lastOrNull()?.hp0 ?: s.max0 else s.hits.lastOrNull()?.hp1 ?: s.max1
        return Duel(ia, ib, s.max0, s.max1, s.hits, w, l, best, value, pa, sa, sb, ma, mb, stolen, dropped,
            s.firstSide, wHp, if (s.aWins) s.max0 else s.max1, last)
    }

    private fun playAll(base: List<Mon>, rnd: Random, withProb: Boolean): Run {
        val field = Array(base.size) { base[it].copy() }
        var alive = (0 until SIZE - 1).toList()   // la Previa la juegan todos menos el último (el cabeza de serie)
        val rounds = ArrayList<List<Duel>>()
        var first = true
        while (true) {
            val ds = ArrayList<Duel>()
            for (k in alive.indices step 2) ds.add(duel(field, alive[k], alive[k + 1], rnd, withProb))
            rounds.add(ds)
            alive = ds.map { it.winner }
            if (first) { alive = alive + (SIZE - 1); first = false }
            if (alive.size == 1) break
        }
        return Run(-1, base, rounds, alive[0], DoubleArray(base.size), field.map { it.stats.copyOf() })
    }

    /** Prepara un torneo nuevo de [region] (null si faltan los datos de especies). */
    fun create(ctx: Context, region: Int): Run? {
        val r = regions[region]
        val rnd = Random(System.nanoTime())
        val pool = (r.from..r.to).filter { PokeData.get(ctx, it) != null }.shuffled(rnd)
        if (pool.size < SIZE) return null
        val all = pool.take(SIZE).map { val i = PokeData.get(ctx, it)!!; val st = i.stats.copyOf(); Mon(it, st, i.types, build(i.types, st, rnd)) }
        // el de más estadísticas totales es el cabeza de serie y va al final del campo
        val top = all.maxByOrNull { it.stats.sum() }!!
        val base = all.filter { it !== top } + top
        val wins = IntArray(SIZE)
        val sim = Random(7L + base.sumOf { it.dex })
        val n = 200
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

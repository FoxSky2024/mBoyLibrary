package app.gbalibrary.data

import android.content.Context
import app.gbalibrary.ui.PokeData
import java.util.Random

/**
 * "Mundial" por regiones: 63 Pokémon en su forma final (sin pre-evoluciones). Los combates se calculan de antemano (la pantalla
 * solo los reproduce) con las reglas de un combate Pokémon real a nivel 50: estadísticas con la fórmula oficial, daño de la
 * 3.ª generación (STAB, efectividad, crítico x2, variación 85-100 %), prioridad y velocidad, golpes múltiples, retroceso y
 * absorción, amedrentar y habilidades. Cada Pokémon solo aprende movimientos de su propia lista (PokeAPI). El ganador roba la
 * estadística que más le sirve y, si le conviene, un movimiento del rival aunque no pudiera aprenderlo (si no le sirve, no lo toma).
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

    /** En la 3.ª generación físico/especial depende del tipo del movimiento. */
    val PHYS_TYPES = setOf("normal", "fighting", "flying", "poison", "ground", "rock", "bug", "ghost", "steel")

    class Move(
        val name: String, val type: String, val power: Int, val physical: Boolean, val acc: Int,
        val prio: Int = 0, val drain: Int = 0, val hitsMin: Int = 1, val hitsMax: Int = 1, val crit: Int = 0, val flinch: Int = 0, val key: String = name,
    ) { val avgHits: Double get() = if (hitsMax <= 1) 1.0 else if (hitsMin == 2 && hitsMax == 5) 3.0 else (hitsMin + hitsMax) / 2.0 }

    class Mon(val dex: Int, val stats: IntArray, val types: List<String>, val moves: MutableList<Move>, val ability: String = "", val abilityEs: String = "") {
        fun copy() = Mon(dex, stats.copyOf(), types, moves.toMutableList(), ability, abilityEs)
    }

    /**
     * Un turno de un lado: [side] 0 = el primero del duelo (a), 1 = el segundo (b). hp0/hp1 = vida restante tras el golpe.
     * [notes] = avisos (habilidades, golpes múltiples, retroceso...) con {0}/{1} = nombre de a/b. Si [skip] no es null no hay ataque:
     * es un aviso (retrocedió, holgazanea, tormenta de arena...).
     */
    class Hit(val side: Int, val dmg: Int, val hp0: Int, val hp1: Int, val crit: Boolean, val eff: Double, val move: Move, val miss: Boolean,
              val notes: List<String> = emptyList(), val skip: String? = null)

    /**
     * Duelo entre dos del campo (índices). [stat] = estadística robada (-1 ninguna) y [value] su nuevo valor.
     * [sa]/[sb] y [ma]/[mb] = estadísticas y movimientos al empezar. [stolenMove] = movimiento robado y [droppedMove] el que sustituye.
     * [intro] = avisos de la entrada (clima, Intimidación).
     */
    class Duel(val a: Int, val b: Int, val max0: Int, val max1: Int, val hits: List<Hit>, val winner: Int, val loser: Int,
               val stat: Int, val value: Int, val pA: Double, val sa: IntArray, val sb: IntArray,
               val ma: List<Move>, val mb: List<Move>, val stolenMove: Move?, val droppedMove: Move?,
               val firstSide: Int, val winHp: Int, val winMax: Int, val finisher: Hit?, val intro: List<String> = emptyList())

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

    // ---- movimientos de reserva (solo si faltan los datos descargados): nombre|potencia|-|precisión ----
    private val POOL: Map<String, List<Move>> = run {
        fun mv(type: String, s: String) = s.split("|").let { Move(it[0], type, it[1].toInt(), type in PHYS_TYPES, it[3].toInt()) }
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

    // ---- datos descargados por el CI (PokeAPI): movimientos, quién los aprende, habilidades y evoluciones ----
    private const val LV = 50
    private fun hpOf(b: Int) = ((2 * b + 31) * LV / 100) + LV + 10
    private fun stOf(b: Int) = ((2 * b + 31) * LV / 100) + 5

    /** Movimientos que no se pueden reproducir con un turno sencillo (cargan, descansan, fijan el turno, daño fijo...). */
    private val BLOCKED = setOf(
        "explosion", "self-destruct", "hyper-beam", "blast-burn", "hydro-cannon", "frenzy-plant", "focus-punch", "dream-eater", "solar-beam",
        "sky-attack", "skull-bash", "razor-wind", "fly", "dig", "bounce", "dive", "future-sight", "doom-desire", "spit-up", "snore", "fake-out",
        "uproar", "rollout", "ice-ball", "thrash", "outrage", "petal-dance", "struggle", "sonic-boom", "dragon-rage", "night-shade", "seismic-toss",
        "psywave", "super-fang", "bide", "counter", "mirror-coat", "metal-burst", "beat-up", "pursuit", "sucker-punch", "magnitude", "present",
        "fury-cutter", "weather-ball", "eruption", "water-spout", "flail", "reversal", "low-kick", "hidden-power", "natural-gift",
        "wring-out", "crush-grip", "triple-kick", "payback", "revenge", "assurance", "frustration",
    )
    private val POWER_FIX = mapOf("return" to 102)
    private val DMG_TYPES = setOf("fire", "water", "grass", "electric", "psychic", "ice", "dragon", "dark")

    private object D {
        var loaded = false
        val moves = HashMap<String, Move>()
        val learn = HashMap<Int, List<String>>()
        val abil = HashMap<Int, List<String>>()
        val abilEs = HashMap<String, String>()
        val parents = HashSet<Int>()
        var haveParents = false
    }

    @Synchronized
    private fun load(ctx: Context) {
        if (D.loaded) return
        D.loaded = true
        fun lines(name: String, f: (List<String>) -> Unit) {
            try { ctx.assets.open(name).bufferedReader().useLines { ls -> ls.forEach { l -> try { f(l.split(';')) } catch (e: Exception) { } } } } catch (e: Exception) { }
        }
        lines("moves3.txt") { f ->
            if (f.size >= 11) {
                val key = f[0]; val type = f[2]
                val pw = POWER_FIX[key] ?: f[3].toInt()
                if (pw > 0 && key !in BLOCKED && (type in PHYS_TYPES || type in DMG_TYPES)) {
                    D.moves[key] = Move(f[1], type, pw, type in PHYS_TYPES, f[4].toInt().coerceIn(1, 100), f[5].toInt(), f[6].toInt(), f[7].toInt().coerceAtLeast(1), f[8].toInt().coerceAtLeast(1), f[9].toInt(), f[10].toInt(), key)
                }
            }
        }
        lines("pokemoves.txt") { f ->
            if (f.size >= 2) {
                val id = f[0].toInt()
                D.learn[id] = f[1].split(',').filter { it.isNotBlank() }
                if (f.size >= 3) D.abil[id] = f[2].split(',').mapNotNull { e -> e.split(':').let { p -> if (p.size == 2 && (p[0].toIntOrNull() ?: 999) <= 76) p[1] else null } }
            }
        }
        lines("abil3.txt") { f -> if (f.size >= 2) D.abilEs[f[0]] = f[1] }
        lines("evoparents.txt") { f -> if (f.size >= 2) { D.haveParents = true; f[1].toIntOrNull()?.let { D.parents.add(it) } } }
    }

    private fun isFinal(dex: Int) = !D.haveParents || dex !in D.parents

    /** Movimientos de daño que [dex] puede aprender de verdad (o, sin datos, los de reserva de sus tipos). */
    private fun learnable(dex: Int, types: List<String>): List<Move> {
        val l = D.learn[dex]
        val real = if (l != null && D.moves.isNotEmpty()) l.mapNotNull { D.moves[it] }.distinctBy { it.key } else emptyList()
        if (real.size >= 2) return real
        return (types + "normal").distinct().flatMap { POOL[it].orEmpty() }
    }

    private fun gen3Types(l: List<String>): List<String> = l.map { if (it == "fairy") "normal" else it }.distinct().ifEmpty { listOf("normal") }

    /** Valor de un movimiento para la build: potencia × golpes × precisión × STAB × estadística de ataque. */
    private fun worth(m: Move, types: List<String>, stats: IntArray): Double {
        val stab = if (m.type in types) 1.5 else 1.0
        val a = if (m.physical) stats[1] else stats[3]
        val recoil = if (m.drain < 0) 0.85 else 1.0
        return m.power * m.avgHits * (m.acc / 100.0) * stab * (a / 100.0) * recoil * (1.0 + 0.15 * m.crit) * (if (m.prio > 0) 1.1 else 1.0)
    }

    /** Build inicial: los mejores movimientos (con STAB) y de cobertura que ESE Pokémon puede aprender. */
    private fun build(dex: Int, types: List<String>, stats: IntArray, rnd: Random): MutableList<Move> {
        val cands = learnable(dex, types)
        if (cands.size <= 4) return cands.toMutableList()
        val out = ArrayList<Move>()
        val covered = HashSet<String>()
        while (out.size < 4) {
            val m = cands.filter { c -> out.none { it.key == c.key } }
                .maxByOrNull { c ->
                    val newCov = TYPES.count { d -> d !in covered && effect(c.type, listOf(d)) >= 2.0 }
                    worth(c, types, stats) * (1.0 + 0.04 * newCov) * (0.9 + rnd.nextDouble() * 0.2) * (if (out.any { it.type == c.type }) 0.5 else 1.0)
                } ?: break
            out.add(m); TYPES.forEach { d -> if (effect(m.type, listOf(d)) >= 2.0) covered.add(d) }
        }
        return out
    }

    private fun pickAbility(dex: Int, rnd: Random): Pair<String, String> {
        val l = D.abil[dex].orEmpty()
        if (l.isEmpty()) return "" to ""
        val k = l[rnd.nextInt(l.size)]
        return k to (D.abilEs[k] ?: k.replace('-', ' ').replaceFirstChar { it.uppercase() })
    }

    // ---- motor de combate ----
    private class Side(val m: Mon) {
        val max = if (m.dex == 292) 1 else hpOf(m.stats[0])
        var hp = max
        val ab = m.ability
        var atkSt = 0; var speSt = 0; var ff = false; var loaf = false; var flinch = false
    }
    private fun stageMul(s: Int) = if (s >= 0) (2 + s) / 2.0 else 2.0 / (2 - s)
    private fun spd(s: Side) = stOf(s.m.stats[5]) * stageMul(s.speSt)

    private fun absorbKind(def: Side, mv: Move, eff: Double): String? = when {
        def.ab == "levitate" && mv.type == "ground" -> "lev"
        def.ab == "flash-fire" && mv.type == "fire" -> "ff"
        def.ab == "water-absorb" && mv.type == "water" -> "wa"
        def.ab == "volt-absorb" && mv.type == "electric" -> "va"
        def.ab == "wonder-guard" && eff <= 1.0 -> "wg"
        else -> null
    }

    /** Daño de UN golpe antes del azar y del crítico (ya con STAB, efectividad, clima y habilidades). */
    private fun rawDmg(att: Side, def: Side, mv: Move, weather: Int, eff: Double): Double {
        var p = mv.power.toDouble()
        val ab = att.ab
        if (att.hp * 3 <= att.max && ((ab == "overgrow" && mv.type == "grass") || (ab == "blaze" && mv.type == "fire") || (ab == "torrent" && mv.type == "water") || (ab == "swarm" && mv.type == "bug"))) p *= 1.5
        if (att.ff && mv.type == "fire") p *= 1.5
        var a = (if (mv.physical) stOf(att.m.stats[1]) * stageMul(att.atkSt) else stOf(att.m.stats[3]).toDouble())
        if (mv.physical) { if (ab == "huge-power" || ab == "pure-power") a *= 2.0; if (ab == "hustle") a *= 1.5 }
        if (def.ab == "thick-fat" && (mv.type == "fire" || mv.type == "ice")) a *= 0.5
        val d = (if (mv.physical) stOf(def.m.stats[2]) else stOf(def.m.stats[4])).coerceAtLeast(5).toDouble()
        var dm = Math.floor(Math.floor(Math.floor(2.0 * LV / 5.0 + 2.0) * p * a / d) / 50.0) + 2.0
        if (weather == 1) dm *= if (mv.type == "water") 1.5 else if (mv.type == "fire") 0.5 else 1.0
        if (weather == 2) dm *= if (mv.type == "fire") 1.5 else if (mv.type == "water") 0.5 else 1.0
        if (mv.type in att.m.types) dm *= 1.5
        return Math.floor(dm * eff)
    }

    private fun accOf(att: Side, mv: Move): Double {
        var acc = mv.acc.toDouble()
        if (att.ab == "compound-eyes") acc *= 1.3
        if (att.ab == "hustle" && mv.physical) acc *= 0.8
        return acc.coerceAtMost(100.0)
    }

    private fun expected(att: Side, def: Side, mv: Move, weather: Int): Double {
        val eff = effect(mv.type, def.m.types)
        if (eff == 0.0 || absorbKind(def, mv, eff) != null) return 0.0
        val crit = when (mv.crit) { 0 -> 1.0 / 16; 1 -> 1.0 / 8; 2 -> 1.0 / 4; else -> 1.0 / 3 }
        return rawDmg(att, def, mv, weather, eff) * 0.925 * mv.avgHits * (accOf(att, mv) / 100.0) * (1.0 + crit) *
            (if (mv.drain < 0 && att.ab != "rock-head") 0.9 else 1.0) * (if (mv.flinch > 0) 1.05 else 1.0)
    }

    private fun pick(att: Side, def: Side, weather: Int): Move = att.m.moves.maxByOrNull { expected(att, def, it, weather) + it.prio * 0.01 } ?: att.m.moves.first()

    private class Sim(val hits: List<Hit>, val aWins: Boolean, val max0: Int, val max1: Int, val firstSide: Int, val intro: List<String>)

    private fun sim(a: Mon, b: Mon, rnd: Random): Sim {
        val s = arrayOf(Side(a), Side(b))
        val hits = ArrayList<Hit>(); val intro = ArrayList<String>()
        var weather = 0; var wLeft = 0
        val fastFirst = if (spd(s[0]) > spd(s[1]) || (spd(s[0]) == spd(s[1]) && rnd.nextBoolean())) listOf(0, 1) else listOf(1, 0)
        for (i in fastFirst) {
            when (s[i].ab) {
                "drizzle" -> { weather = 1; wLeft = 5; intro.add("{$i} (${s[i].m.abilityEs}) hizo que empezara a llover.") }
                "drought" -> { weather = 2; wLeft = 5; intro.add("{$i} (${s[i].m.abilityEs}) hizo brillar el sol.") }
                "sand-stream" -> { weather = 3; wLeft = 5; intro.add("{$i} (${s[i].m.abilityEs}) levantó una tormenta de arena.") }
            }
        }
        for (i in fastFirst) if (s[i].ab == "intimidate") {
            val f = s[1 - i]
            if (f.ab == "clear-body" || f.ab == "white-smoke" || f.ab == "hyper-cutter") intro.add("{$i} (${s[i].m.abilityEs}) no pudo bajar el Ataque de {${1 - i}} (${f.m.abilityEs}).")
            else { f.atkSt = (f.atkSt - 1).coerceAtLeast(-6); intro.add("{$i} (${s[i].m.abilityEs}) bajó el Ataque de {${1 - i}}.") }
        }
        var firstSide = -1
        var round = 0
        fun skipHit(i: Int, text: String) { hits.add(Hit(i, 0, s[0].hp, s[1].hp, false, 1.0, s[i].m.moves.first(), false, emptyList(), text)) }

        while (s[0].hp > 0 && s[1].hp > 0 && round < 60) {
            round++
            val mv = arrayOf(pick(s[0], s[1], weather), pick(s[1], s[0], weather))
            val order = if (mv[0].prio != mv[1].prio) (if (mv[0].prio > mv[1].prio) listOf(0, 1) else listOf(1, 0))
            else if (spd(s[0]) > spd(s[1])) listOf(0, 1) else if (spd(s[1]) > spd(s[0])) listOf(1, 0) else if (rnd.nextBoolean()) listOf(0, 1) else listOf(1, 0)
            if (firstSide < 0) firstSide = order[0]
            for ((k, i) in order.withIndex()) {
                val me = s[i]; val foe = s[1 - i]
                if (me.hp <= 0 || foe.hp <= 0) break
                if (me.flinch) { me.flinch = false; skipHit(i, "{$i} retrocedió y no pudo moverse."); continue }
                if (me.ab == "truant" && me.loaf) { me.loaf = false; skipHit(i, "{$i} está holgazaneando."); continue }
                if (me.ab == "truant") me.loaf = true
                val m = mv[i]
                val notes = ArrayList<String>()
                val eff = effect(m.type, foe.m.types)
                val acc = accOf(me, m)
                if (rnd.nextInt(100) >= acc) { hits.add(Hit(i, 0, s[0].hp, s[1].hp, false, eff, m, true)); continue }
                val ak = absorbKind(foe, m, eff)
                if (ak != null) {
                    when (ak) {
                        "lev" -> notes.add("{${1 - i}} (${foe.m.abilityEs}): ¡no le afectan los ataques de tipo Tierra!")
                        "wg" -> notes.add("{${1 - i}} (${foe.m.abilityEs}): ¡solo le hacen daño los ataques supereficaces!")
                        "ff" -> { foe.ff = true; notes.add("{${1 - i}} (${foe.m.abilityEs}) absorbió el fuego: ¡su Fuego se potencia!") }
                        else -> { val heal = (foe.max / 4).coerceAtLeast(1); foe.hp = (foe.hp + heal).coerceAtMost(foe.max); notes.add("{${1 - i}} (${foe.m.abilityEs}) absorbió el ataque y recuperó PS.") }
                    }
                    hits.add(Hit(i, 0, s[0].hp, s[1].hp, false, 0.0, m, false, notes)); continue
                }
                if (eff == 0.0) { hits.add(Hit(i, 0, s[0].hp, s[1].hp, false, 0.0, m, false)); continue }
                val n = if (m.hitsMax <= 1) 1 else if (m.hitsMin == 2 && m.hitsMax == 5) { val r = rnd.nextInt(8); if (r < 3) 2 else if (r < 6) 3 else if (r == 6) 4 else 5 } else m.hitsMin + rnd.nextInt(m.hitsMax - m.hitsMin + 1)
                val raw = rawDmg(me, foe, m, weather, eff)
                val critP = when (m.crit) { 0 -> 16; 1 -> 8; 2 -> 4; else -> 3 }
                var total = 0; var anyCrit = false; var done = 0
                for (j in 0 until n) {
                    if (foe.hp - total <= 0) break
                    var c = false
                    if (foe.ab != "battle-armor" && foe.ab != "shell-armor" && rnd.nextInt(critP) == 0) c = true
                    var d = raw * (0.85 + rnd.nextInt(16) / 100.0)
                    if (c) { d *= 2.0; anyCrit = true }
                    total += Math.floor(d).toInt().coerceAtLeast(1); done++
                }
                total = total.coerceAtMost(foe.hp)
                foe.hp -= total
                if (done > 1) notes.add("¡Golpeó $done veces!")
                if (m.drain > 0 && total > 0) { val heal = (total * m.drain / 100).coerceAtLeast(1); me.hp = (me.hp + heal).coerceAtMost(me.max); notes.add("{$i} absorbió energía de {${1 - i}}.") }
                if (m.drain < 0 && total > 0 && me.ab != "rock-head") { me.hp = (me.hp - (total * -m.drain / 100).coerceAtLeast(1)).coerceAtLeast(0); notes.add("{$i} se hirió por el retroceso.") }
                if (m.physical && foe.ab == "rough-skin" && total > 0 && me.hp > 0) { me.hp = (me.hp - (me.max / 16).coerceAtLeast(1)).coerceAtLeast(0); notes.add("{${1 - i}} (${foe.m.abilityEs}) hirió a {$i}.") }
                if (m.flinch > 0 && k == 0 && foe.hp > 0 && foe.ab != "inner-focus" && rnd.nextInt(100) < m.flinch * (if (me.ab == "serene-grace") 2 else 1)) foe.flinch = true
                hits.add(Hit(i, total, s[0].hp, s[1].hp, anyCrit, eff, m, false, notes))
            }
            if (s[0].hp <= 0 || s[1].hp <= 0) break
            // fin del turno: clima y Aceleración
            if (weather == 3) for (i in 0..1) {
                val t = s[i].m.types
                if (s[i].hp > 0 && s[i].ab != "sand-veil" && t.none { it == "rock" || it == "ground" || it == "steel" }) {
                    s[i].hp = (s[i].hp - (s[i].max / 16).coerceAtLeast(1)).coerceAtLeast(0); skipHit(i, "La tormenta de arena zarandea a {$i}.")
                }
            }
            if (wLeft > 0) { wLeft--; if (wLeft == 0) weather = 0 }
            for (i in 0..1) if (s[i].ab == "speed-boost" && s[i].hp > 0) s[i].speSt = (s[i].speSt + 1).coerceAtMost(6)
        }
        val max0 = s[0].max; val max1 = s[1].max
        val h0 = s[0].hp; val h1 = s[1].hp
        val aWins = if (h0 <= 0 && h1 > 0) false else if (h1 <= 0 && h0 > 0) true else (h0 * 1000L / max0) >= (h1 * 1000L / max1)
        return Sim(hits, aWins, max0, max1, if (firstSide < 0) 0 else firstSide, intro)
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
        val wts = doubleArrayOf(if (win.dex == 292) 0.0 else 1.0, if (physBuild) 1.0 else 0.35, 1.0, if (physBuild) 0.35 else 1.0, 1.0, 1.0)
        var best = -1; var bestScore = 3.0
        for (k in 0..5) {
            if (k == 0 && lose.dex == 292) continue
            val sc = (lose.stats[k] - win.stats[k]) * wts[k]
            if (sc > bestScore) { bestScore = sc; best = k }
        }
        var value = 0
        if (best >= 0) { value = lose.stats[best]; win.stats[best] = value }
        // movimiento robado: solo si es claramente mejor que el peor que ya tiene (aunque el ganador no pudiera aprenderlo)
        var stolen: Move? = null; var dropped: Move? = null
        fun base(m: Move) = worth(m, win.types, win.stats)
        val worst = win.moves.minByOrNull { base(it) }
        if (worst != null) {
            fun useful(m: Move): Double = base(m) * (if (win.moves.any { it.type == m.type && it !== worst }) 1.0 else 1.25)
            val cand = lose.moves.filter { m -> win.moves.none { it.key == m.key } }.maxByOrNull { useful(it) }
            if (cand != null && useful(cand) > useful(worst) * 1.2) { stolen = cand; dropped = worst; win.moves.remove(worst); win.moves.add(cand) }
        }
        val last = s.hits.lastOrNull { it.skip == null && it.dmg > 0 && (it.side == 0) == s.aWins }
        val wHp = if (s.aWins) s.hits.lastOrNull()?.hp0 ?: s.max0 else s.hits.lastOrNull()?.hp1 ?: s.max1
        return Duel(ia, ib, s.max0, s.max1, s.hits, w, l, best, value, pa, sa, sb, ma, mb, stolen, dropped,
            s.firstSide, wHp, if (s.aWins) s.max0 else s.max1, last, s.intro)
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
        load(ctx)
        val r = regions[region]
        val rnd = Random(System.nanoTime())
        val all0 = (r.from..r.to).filter { PokeData.get(ctx, it) != null }
        // solo formas finales (o Pokémon que no evolucionan); si no hay 63, se completa con otros
        val fin = all0.filter { isFinal(it) }.shuffled(rnd)
        val pool = if (fin.size >= SIZE) fin else fin + all0.filter { !isFinal(it) }.shuffled(rnd)
        if (pool.size < SIZE) return null
        val all = pool.take(SIZE).map {
            val i = PokeData.get(ctx, it)!!; val st = i.stats.copyOf(); val ty = gen3Types(i.types); val ab = pickAbility(it, rnd)
            Mon(it, st, ty, build(it, ty, st, rnd), ab.first, ab.second)
        }
        // el de más estadísticas totales es el cabeza de serie y va al final del campo
        val top = all.maxByOrNull { it.stats.sum() }!!
        val base = all.filter { it !== top } + top
        val wins = IntArray(SIZE)
        val sim = Random(7L + base.sumOf { it.dex })
        val n = 150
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

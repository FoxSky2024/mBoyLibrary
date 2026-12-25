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
        val kind: String = "", val ail: Int = 0, val ailPct: Int = 0,
    ) { val avgHits: Double get() = if (hitsMax <= 1) 1.0 else if (hitsMin == 2 && hitsMax == 5) 3.0 else (hitsMin + hitsMax) / 2.0 }

    class Mon(val dex: Int, val stats: IntArray, val types: List<String>, val moves: MutableList<Move>, val ability: String = "", val abilityEs: String = "") {
        fun copy() = Mon(dex, stats.copyOf(), types, moves.toMutableList(), ability, abilityEs)
    }

    /**
     * Un turno de un lado: [side] 0 = el primero del duelo (a), 1 = el segundo (b). hp0/hp1 = vida restante tras el golpe.
     * [notes] = avisos (habilidades, golpes múltiples, retroceso...) con {0}/{1} = nombre de a/b; si empiezan por "@N|" es una habilidad del lado N que se activa. [stg] = etapas [Ataque a, Velocidad a, Ataque b, Velocidad b]. [st0]/[st1] = estado (0 ninguno, 1 quemado, 2 paralizado, 3 envenenado, 4 dormido, 5 congelado). Si [skip] no es null no hay ataque:
     * es un aviso (retrocedió, holgazanea, tormenta de arena...).
     */
    class Hit(val side: Int, val dmg: Int, val hp0: Int, val hp1: Int, val crit: Boolean, val eff: Double, val move: Move, val miss: Boolean,
              val notes: List<String> = emptyList(), val skip: String? = null, val st0: Int = 0, val st1: Int = 0, val stg: IntArray = IntArray(4))

    /**
     * Duelo entre dos del campo (índices). [stat] = estadística robada (-1 ninguna) y [value] su nuevo valor.
     * [sa]/[sb] y [ma]/[mb] = estadísticas y movimientos al empezar. [stolenMove] = movimiento robado y [droppedMove] el que sustituye.
     * [intro] = avisos de la entrada (clima, Intimidación).
     */
    class Duel(val a: Int, val b: Int, val max0: Int, val max1: Int, val hits: List<Hit>, val winner: Int, val loser: Int,
               val stat: Int, val value: Int, val pA: Double, val sa: IntArray, val sb: IntArray,
               val ma: List<Move>, val mb: List<Move>, val stolenMove: Move?, val droppedMove: Move?,
               val firstSide: Int, val winHp: Int, val winMax: Int, val finisher: Hit?, val intro: List<String> = emptyList(), val introStg: IntArray = IntArray(4))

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
        "struggle", "bide", "beat-up", "present", "snore", "uproar", "fury-cutter", "low-kick", "natural-gift", "future-sight", "doom-desire",
        "spit-up", "weather-ball", "metal-burst", "frustration", "assurance", "sucker-punch",
    )
    private val KIND = mapOf(
        "sonic-boom" to "fix20", "dragon-rage" to "fix40", "night-shade" to "lvl", "seismic-toss" to "lvl", "psywave" to "psy", "super-fang" to "half",
        "counter" to "counter", "mirror-coat" to "mirror", "magnitude" to "mag", "eruption" to "erup", "water-spout" to "erup", "flail" to "flail", "reversal" to "flail",
        "wring-out" to "wring", "crush-grip" to "wring", "payback" to "payback", "revenge" to "revenge", "explosion" to "selfko", "self-destruct" to "selfko",
        "focus-punch" to "focus", "dream-eater" to "dream", "fake-out" to "fakeout", "rollout" to "roll", "ice-ball" to "roll",
        "thrash" to "thrash", "outrage" to "thrash", "petal-dance" to "thrash",
        "solar-beam" to "charge1", "sky-attack" to "charge1", "skull-bash" to "charge1", "razor-wind" to "charge1",
        "fly" to "charge2", "bounce" to "charge2", "dig" to "charge2", "dive" to "charge2",
        "hyper-beam" to "recharge", "blast-burn" to "recharge", "hydro-cannon" to "recharge", "frenzy-plant" to "recharge",
    )
    private val NOMINAL = mapOf("magnitude" to 70, "flail" to 40, "reversal" to 40, "wring-out" to 60, "crush-grip" to 60, "return" to 102, "hidden-power" to 70, "triple-kick" to 20)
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
                val key = f[0]
                val type = if (key == "hidden-power") "dark" else f[2]
                val kind = KIND[key] ?: ""
                val pw = NOMINAL[key] ?: if (kind in setOf("fix20", "fix40", "lvl", "psy", "half", "counter", "mirror")) 1 else f[3].toInt()
                if (pw > 0 && key !in BLOCKED && (type in PHYS_TYPES || type in DMG_TYPES)) {
                    val ail = if (f.size >= 13) when (f[11]) { "burn" -> 1; "paralysis" -> 2; "poison" -> 3; "sleep" -> 4; "freeze" -> 5; else -> 0 } else 0
                    val ailPct = if (f.size >= 13) f[12].toIntOrNull() ?: 0 else 0
                    val hits = if (key == "triple-kick") 3 else f[7].toInt().coerceAtLeast(1)
                    val hitsMax = if (key == "triple-kick") 3 else f[8].toInt().coerceAtLeast(1)
                    val prio = if (key == "fake-out") 1 else f[5].toInt()
                    D.moves[key] = Move(f[1], type, pw, type in PHYS_TYPES, f[4].toInt().coerceIn(1, 100), prio, f[6].toInt(), hits, hitsMax, f[9].toInt(), f[10].toInt(), key, kind, ail, ailPct)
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
    private val STATUS_ES = listOf("", "QUE", "PAR", "ENV", "DOR", "CON")
    private class Side(val m: Mon) {
        val max = if (m.dex == 292) 1 else hpOf(m.stats[0])
        var hp = max
        val ab = m.ability
        var atkSt = 0; var speSt = 0; var ff = false; var loaf = false; var flinch = false
        var st = 0; var slp = 0; var turns = 0
        var chargeMove: Move? = null; var invul = false; var recharge = false
        var lock: Move? = null; var lockLeft = 0; var rollN = 0
        var tookPhys = 0; var tookSpec = 0; var movedSecond = false; var selfKO = false
    }
    private fun stageMul(s: Int) = if (s >= 0) (2 + s) / 2.0 else 2.0 / (2 - s)
    private fun spd(s: Side, weather: Int = 0): Double {
        var v = stOf(s.m.stats[5]) * stageMul(s.speSt) * (if (s.st == 2) 0.25 else 1.0)
        if ((s.ab == "swift-swim" && weather == 1) || (s.ab == "chlorophyll" && weather == 2)) v *= 2.0
        return v
    }

    private fun absorbKind(def: Side, mv: Move, eff: Double): String? = when {
        def.ab == "levitate" && mv.type == "ground" -> "lev"
        def.ab == "flash-fire" && mv.type == "fire" -> "ff"
        def.ab == "water-absorb" && mv.type == "water" -> "wa"
        def.ab == "volt-absorb" && mv.type == "electric" -> "va"
        def.ab == "wonder-guard" && eff <= 1.0 -> "wg"
        else -> null
    }

    /** Potencia real del movimiento en este momento (los que dependen de la vida, el orden, el turno...). */
    private fun dynPower(att: Side, def: Side, mv: Move, weather: Int, rnd: Random?): Double {
        var p = mv.power.toDouble()
        when (mv.kind) {
            "mag" -> p = if (rnd == null) 70.0 else { val r = rnd.nextInt(100); when { r < 5 -> 10.0; r < 15 -> 30.0; r < 35 -> 50.0; r < 65 -> 70.0; r < 85 -> 90.0; r < 95 -> 110.0; else -> 150.0 } }
            "erup" -> p = (150.0 * att.hp / att.max).coerceAtLeast(1.0)
            "wring" -> p = (120.0 * def.hp / def.max).coerceAtLeast(1.0)
            "flail" -> { val x = 48 * att.hp / att.max; p = when { x <= 1 -> 200.0; x <= 4 -> 150.0; x <= 9 -> 100.0; x <= 16 -> 80.0; x <= 32 -> 40.0; else -> 20.0 } }
            "payback" -> p = if (att.movedSecond) 100.0 else 50.0
            "revenge" -> p = if (att.tookPhys + att.tookSpec > 0) 120.0 else 60.0
            "roll" -> p = mv.power * Math.pow(2.0, att.rollN.toDouble())
        }
        if (mv.key == "solar-beam" && weather == 1) p *= 0.5
        return p
    }

    /** Daño de UN golpe antes del azar y del crítico (ya con STAB, efectividad, clima, estados y habilidades). */
    private fun rawDmg(att: Side, def: Side, mv: Move, weather: Int, eff: Double, rnd: Random?): Double {
        var p = dynPower(att, def, mv, weather, rnd)
        val ab = att.ab
        if (att.hp * 3 <= att.max && ((ab == "overgrow" && mv.type == "grass") || (ab == "blaze" && mv.type == "fire") || (ab == "torrent" && mv.type == "water") || (ab == "swarm" && mv.type == "bug"))) p *= 1.5
        if (att.ff && mv.type == "fire") p *= 1.5
        var a = (if (mv.physical) stOf(att.m.stats[1]) * stageMul(att.atkSt) else stOf(att.m.stats[3]).toDouble())
        if (mv.physical) {
            if (ab == "huge-power" || ab == "pure-power") a *= 2.0
            if (ab == "hustle") a *= 1.5
            if (ab == "guts" && att.st != 0) a *= 1.5
        }
        if (def.ab == "thick-fat" && (mv.type == "fire" || mv.type == "ice")) a *= 0.5
        var d = (if (mv.physical) stOf(def.m.stats[2]) else stOf(def.m.stats[4])).coerceAtLeast(5).toDouble()
        if (mv.physical && def.ab == "marvel-scale" && def.st != 0) d *= 1.5
        if (mv.kind == "selfko") d *= 0.5
        var dm = Math.floor(Math.floor(Math.floor(2.0 * LV / 5.0 + 2.0) * p * a / d) / 50.0)
        if (att.st == 1 && mv.physical && ab != "guts") dm = Math.floor(dm / 2.0)
        dm += 2.0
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

    private fun fixedDmg(att: Side, def: Side, mv: Move, rnd: Random?): Int = when (mv.kind) {
        "fix20" -> 20
        "fix40" -> 40
        "lvl" -> LV
        "psy" -> LV * (50 + (rnd?.nextInt(101) ?: 50)) / 100
        "half" -> (def.hp / 2).coerceAtLeast(1)
        "counter" -> att.tookPhys * 2
        "mirror" -> att.tookSpec * 2
        else -> 0
    }
    private fun isFixed(mv: Move) = mv.kind in setOf("fix20", "fix40", "lvl", "psy", "half", "counter", "mirror")

    private fun expected(att: Side, def: Side, mv: Move, weather: Int): Double {
        if (mv.kind == "fakeout" && att.turns > 0) return 0.0
        if (mv.kind == "dream" && def.st != 4) return 0.0
        val eff = effect(mv.type, def.m.types)
        if (eff == 0.0 || absorbKind(def, mv, eff) != null) return 0.0
        if (mv.kind == "counter" || mv.kind == "mirror") return if (mv.kind == "counter" && att.tookPhys > 0 || mv.kind == "mirror" && att.tookSpec > 0) fixedDmg(att, def, mv, null).toDouble() else 0.0
        val acc = accOf(att, mv) / 100.0
        if (isFixed(mv)) return fixedDmg(att, def, mv, null) * acc
        val crit = when (mv.crit) { 0 -> 1.0 / 16; 1 -> 1.0 / 8; 2 -> 1.0 / 4; else -> 1.0 / 3 }
        var e = rawDmg(att, def, mv, weather, eff, null) * 0.925 * mv.avgHits * acc * (1.0 + crit)
        if (mv.drain < 0 && att.ab != "rock-head") e *= 0.9
        if (mv.flinch > 0) e *= 1.05
        if (mv.ail > 0 && def.st == 0) e *= 1.0 + mv.ailPct / 250.0
        when (mv.kind) {
            "charge1", "charge2" -> if (!(mv.key == "solar-beam" && weather == 2)) e *= 0.55
            "recharge" -> e *= 0.55
            "selfko" -> e = if (e >= def.hp) e else e * 0.3
            "focus" -> e *= 0.5
        }
        return e
    }

    private fun pick(att: Side, def: Side, weather: Int): Move = att.chargeMove ?: att.lock
        ?: att.m.moves.maxByOrNull { expected(att, def, it, weather) + it.prio * 0.01 } ?: att.m.moves.first()

    private class Sim(val hits: List<Hit>, val aWins: Boolean, val max0: Int, val max1: Int, val firstSide: Int, val intro: List<String>, val introStg: IntArray)

    private fun sim(a: Mon, b: Mon, rnd: Random): Sim {
        val s = arrayOf(Side(a), Side(b))
        val hits = ArrayList<Hit>(); val intro = ArrayList<String>()
        var weather = 0; var wLeft = 0
        fun H(i: Int, dmg: Int, crit: Boolean, eff: Double, m: Move, miss: Boolean, notes: List<String> = emptyList(), skip: String? = null) {
            hits.add(Hit(i, dmg, s[0].hp, s[1].hp, crit, eff, m, miss, notes, skip, s[0].st, s[1].st, intArrayOf(s[0].atkSt, s[0].speSt, s[1].atkSt, s[1].speSt)))
        }
        fun skipHit(i: Int, text: String, notes: List<String> = emptyList()) = H(i, 0, false, 1.0, s[i].m.moves.first(), false, notes, text)
        fun nm(i: Int) = "{$i}"
        fun ab(i: Int) = s[i].m.abilityEs

        /** Intenta provocar un estado a [ti]; devuelve los avisos (vacío si no pasó nada). [src] = quien lo provoca (para Sincronía). */
        fun inflict(ti: Int, kind: Int, src: Int, fromSync: Boolean = false): List<String> {
            val t = s[ti]
            if (t.st != 0 || t.hp <= 0) return emptyList()
            val types = t.m.types
            val block = when (kind) {
                1 -> "fire" in types || t.ab == "water-veil"
                2 -> t.ab == "limber"
                3 -> "poison" in types || "steel" in types || t.ab == "immunity"
                4 -> t.ab == "insomnia" || t.ab == "vital-spirit"
                else -> "ice" in types || t.ab == "magma-armor" || weather == 2
            }
            if (block) return if (t.ab in setOf("water-veil", "limber", "immunity", "insomnia", "vital-spirit", "magma-armor")) listOf("@$ti|La habilidad de {$ti} lo protege de los problemas de estado.") else emptyList()
            t.st = kind
            if (kind == 4) t.slp = 1 + rnd.nextInt(3)
            val out = arrayListOf(when (kind) { 1 -> "{$ti} se quemó."; 2 -> "{$ti} está paralizado: ¡quizá no pueda moverse!"; 3 -> "{$ti} fue envenenado."; 4 -> "{$ti} se durmió."; else -> "{$ti} fue congelado." })
            if (!fromSync && t.ab == "synchronize" && kind in 1..3 && src != ti) {
                val back = inflict(src, kind, ti, true)
                if (back.isNotEmpty()) { out.add("@$ti|La Sincronía de {$ti} devolvió el estado."); out.addAll(back) }
            }
            return out
        }

        val fastFirst = if (spd(s[0]) > spd(s[1]) || (spd(s[0]) == spd(s[1]) && rnd.nextBoolean())) listOf(0, 1) else listOf(1, 0)
        for (i in fastFirst) {
            when (s[i].ab) {
                "drizzle" -> { weather = 1; wLeft = 5; intro.add("@$i|La habilidad de {$i} hizo que empezara a llover.") }
                "drought" -> { weather = 2; wLeft = 5; intro.add("@$i|La habilidad de {$i} hizo brillar el sol.") }
                "sand-stream" -> { weather = 3; wLeft = 5; intro.add("@$i|La habilidad de {$i} levantó una tormenta de arena.") }
            }
        }
        for (i in fastFirst) {
            if (s[i].ab == "swift-swim" && weather == 1) intro.add("@$i|{$i} duplica su Velocidad con la lluvia.")
            if (s[i].ab == "chlorophyll" && weather == 2) intro.add("@$i|{$i} duplica su Velocidad con el sol.")
        }
        for (i in fastFirst) if (s[i].ab == "intimidate") {
            val f = s[1 - i]
            if (f.ab == "clear-body" || f.ab == "white-smoke" || f.ab == "hyper-cutter") intro.add("@${1 - i}|{${1 - i}} (${f.m.abilityEs}) impidió que le bajaran el Ataque.")
            else { f.atkSt = (f.atkSt - 1).coerceAtLeast(-6); intro.add("@$i|{$i} bajó el Ataque de {${1 - i}}.") }
        }
        val introStg = intArrayOf(s[0].atkSt, s[0].speSt, s[1].atkSt, s[1].speSt)
        var firstSide = -1
        var round = 0

        while (s[0].hp > 0 && s[1].hp > 0 && round < 70) {
            round++
            for (x in s) { x.tookPhys = 0; x.tookSpec = 0; x.movedSecond = false }
            val mv = arrayOf(pick(s[0], s[1], weather), pick(s[1], s[0], weather))
            val order = if (mv[0].prio != mv[1].prio) (if (mv[0].prio > mv[1].prio) listOf(0, 1) else listOf(1, 0))
            else if (spd(s[0], weather) > spd(s[1], weather)) listOf(0, 1) else if (spd(s[1], weather) > spd(s[0], weather)) listOf(1, 0) else if (rnd.nextBoolean()) listOf(0, 1) else listOf(1, 0)
            if (firstSide < 0) firstSide = order[0]
            s[order[1]].movedSecond = true
            for ((k, i) in order.withIndex()) {
                val me = s[i]; val foe = s[1 - i]
                if (me.hp <= 0 || foe.hp <= 0) break
                val m = mv[i]
                // ¿puede actuar?
                if (me.recharge) { me.recharge = false; skipHit(i, "{$i} debe recuperarse del esfuerzo."); continue }
                if (me.flinch) { me.flinch = false; me.chargeMove = null; me.invul = false; skipHit(i, "{$i} retrocedió y no pudo moverse."); continue }
                if (me.st == 4) {
                    if (me.slp > 0) { me.slp--; skipHit(i, "{$i} está profundamente dormido."); continue }
                    me.st = 0; skipHit(i, "¡{$i} se despertó!")
                }
                if (me.st == 5) {
                    if (rnd.nextInt(5) == 0) { me.st = 0; skipHit(i, "¡{$i} se descongeló!") } else { skipHit(i, "{$i} está congelado."); continue }
                }
                if (me.st == 2 && rnd.nextInt(4) == 0) { skipHit(i, "¡{$i} está paralizado! ¡No se puede mover!"); continue }
                if (me.ab == "truant" && me.loaf) { me.loaf = false; skipHit(i, "{$i} está holgazaneando."); continue }
                if (me.ab == "truant") me.loaf = true
                me.turns++
                // movimientos de dos turnos
                if ((m.kind == "charge1" || m.kind == "charge2") && me.chargeMove == null && !(m.key == "solar-beam" && weather == 2)) {
                    me.chargeMove = m; me.invul = m.kind == "charge2"
                    skipHit(i, when (m.key) {
                        "solar-beam" -> "{$i} absorbe luz solar."; "sky-attack" -> "{$i} está rodeado de una luz muy brillante."; "skull-bash" -> "{$i} agacha la cabeza."
                        "razor-wind" -> "{$i} levanta un remolino."; "fly" -> "{$i} voló muy alto."; "bounce" -> "{$i} saltó muy alto."; "dig" -> "{$i} se escondió bajo tierra."; else -> "{$i} se sumergió."
                    })
                    continue
                }
                if (me.chargeMove != null) { me.chargeMove = null; me.invul = false }
                if (m.kind == "focus" && me.tookPhys + me.tookSpec > 0) { skipHit(i, "¡{$i} perdió la concentración y no pudo atacar!"); continue }
                val notes = ArrayList<String>()
                val eff = effect(m.type, foe.m.types)
                val acc = accOf(me, m)
                if (foe.invul || rnd.nextInt(100) >= acc || (m.kind == "dream" && foe.st != 4) || (m.kind == "fakeout" && me.turns > 1)) {
                    me.lock = null; me.lockLeft = 0; me.rollN = 0
                    H(i, 0, false, eff, m, true); continue
                }
                val ak = absorbKind(foe, m, eff)
                if (ak != null && !isFixed(m)) {
                    when (ak) {
                        "lev" -> notes.add("@${1 - i}|{${1 - i}} flota: ¡no le afectan los ataques de tipo Tierra!")
                        "wg" -> notes.add("@${1 - i}|{${1 - i}}: ¡solo le hacen daño los ataques supereficaces!")
                        "ff" -> { foe.ff = true; notes.add("@${1 - i}|{${1 - i}} absorbió el fuego: ¡su Fuego se potencia!") }
                        else -> { val heal = (foe.max / 4).coerceAtLeast(1); foe.hp = (foe.hp + heal).coerceAtMost(foe.max); notes.add("@${1 - i}|{${1 - i}} absorbió el ataque y recuperó PS.") }
                    }
                    H(i, 0, false, 0.0, m, false, notes); continue
                }
                if (eff == 0.0 || ((m.kind == "counter" || m.kind == "mirror") && fixedDmg(me, foe, m, rnd) == 0)) {
                    me.lock = null; me.lockLeft = 0; me.rollN = 0
                    H(i, 0, false, 0.0, m, false); continue
                }
                var total = 0; var anyCrit = false
                if (isFixed(m)) {
                    total = fixedDmg(me, foe, m, rnd).coerceAtLeast(1).coerceAtMost(foe.hp)
                } else {
                    val n = if (m.hitsMax <= 1) 1 else if (m.hitsMin == 2 && m.hitsMax == 5) { val r = rnd.nextInt(8); if (r < 3) 2 else if (r < 6) 3 else if (r == 6) 4 else 5 } else m.hitsMin + rnd.nextInt(m.hitsMax - m.hitsMin + 1)
                    val raw = rawDmg(me, foe, m, weather, eff, rnd)
                    val critP = when (m.crit) { 0 -> 16; 1 -> 8; 2 -> 4; else -> 3 }
                    var done = 0
                    for (j in 0 until n) {
                        if (foe.hp - total <= 0) break
                        var c = false
                        if (foe.ab != "battle-armor" && foe.ab != "shell-armor" && rnd.nextInt(critP) == 0) c = true
                        var d = raw * (0.85 + rnd.nextInt(16) / 100.0)
                        if (c) { d *= 2.0; anyCrit = true }
                        total += Math.floor(d).toInt().coerceAtLeast(1); done++
                    }
                    total = total.coerceAtMost(foe.hp)
                    if (done > 1) notes.add("¡Golpeó $done veces!")
                }
                if (foe.ab == "sturdy" && foe.hp == foe.max && total >= foe.hp && foe.max > 1) { total = foe.hp - 1; notes.add("@${1 - i}|¡{${1 - i}} aguantó el golpe gracias a Robustez!") }
                foe.hp -= total
                if (m.physical) foe.tookPhys += total else foe.tookSpec += total
                if (m.drain > 0 && total > 0) { val heal = (total * m.drain / 100).coerceAtLeast(1); me.hp = (me.hp + heal).coerceAtMost(me.max); notes.add("{$i} absorbió energía de {${1 - i}}.") }
                if (m.drain < 0 && total > 0 && me.ab != "rock-head") { me.hp = (me.hp - (total * -m.drain / 100).coerceAtLeast(1)).coerceAtLeast(0); notes.add("{$i} se hirió por el retroceso.") }
                if (m.physical && foe.ab == "rough-skin" && total > 0 && me.hp > 0) { me.hp = (me.hp - (me.max / 16).coerceAtLeast(1)).coerceAtLeast(0); notes.add("@${1 - i}|La piel áspera de {${1 - i}} hirió a {$i}.") }
                // estados secundarios del movimiento y de contacto
                if (foe.hp > 0 && total > 0) {
                    if (m.ail > 0 && rnd.nextInt(100) < m.ailPct * (if (me.ab == "serene-grace") 2 else 1)) notes.addAll(inflict(1 - i, m.ail, i))
                    if (m.physical && me.st == 0 && me.hp > 0 && rnd.nextInt(100) < 30) {
                        val kind = when (foe.ab) { "static" -> 2; "flame-body" -> 1; "poison-point" -> 3; "effect-spore" -> listOf(4, 2, 3)[rnd.nextInt(3)]; else -> 0 }
                        if (kind > 0) { val r = inflict(i, kind, 1 - i); if (r.isNotEmpty()) { notes.add("@${1 - i}|La habilidad de {${1 - i}} contagió un problema de estado."); notes.addAll(r) } }
                    }
                    if (m.type == "fire" && foe.st == 5) { foe.st = 0; notes.add("¡{${1 - i}} se descongeló!") }
                }
                if (m.flinch > 0 && k == 0 && foe.hp > 0 && foe.ab != "inner-focus" && rnd.nextInt(100) < m.flinch * (if (me.ab == "serene-grace") 2 else 1)) foe.flinch = true
                // movimientos que se encadenan o dejan secuelas
                when (m.kind) {
                    "recharge" -> if (foe.hp > 0) me.recharge = true
                    "selfko" -> { me.hp = 0; me.selfKO = true; notes.add("{$i} se debilitó por la explosión.") }
                    "roll" -> { if (me.lock == null) { me.lock = m; me.lockLeft = 4 } else me.lockLeft--; me.rollN++; if (me.lockLeft <= 0 || foe.hp <= 0) { me.lock = null; me.rollN = 0 } }
                    "thrash" -> { if (me.lock == null) { me.lock = m; me.lockLeft = 1 + rnd.nextInt(2) } else me.lockLeft--; if (me.lockLeft <= 0 || foe.hp <= 0) me.lock = null }
                }
                H(i, total, anyCrit, eff, m, false, notes)
            }
            if (s[0].hp <= 0 || s[1].hp <= 0) break
            // fin del turno: clima, estados, Mudar y Aceleración
            for (i in 0..1) {
                val x = s[i]
                if (x.hp <= 0) continue
                if (weather == 3 && x.ab != "sand-veil" && x.m.types.none { it == "rock" || it == "ground" || it == "steel" }) {
                    x.hp = (x.hp - (x.max / 16).coerceAtLeast(1)).coerceAtLeast(0); skipHit(i, "La tormenta de arena zarandea a {$i}.")
                }
                if (x.hp > 0 && weather == 1 && x.ab == "rain-dish" && x.hp < x.max) { x.hp = (x.hp + (x.max / 16).coerceAtLeast(1)).coerceAtMost(x.max); skipHit(i, "", listOf("@$i|La habilidad de {$i} le devolvió PS con la lluvia.")) }
                if (x.hp > 0 && x.st == 1) { x.hp = (x.hp - (x.max / 8).coerceAtLeast(1)).coerceAtLeast(0); skipHit(i, "{$i} sufre las heridas de la quemadura.") }
                if (x.hp > 0 && x.st == 3) { x.hp = (x.hp - (x.max / 8).coerceAtLeast(1)).coerceAtLeast(0); skipHit(i, "{$i} sufre por el veneno.") }
                if (x.hp > 0 && x.st != 0 && x.ab == "shed-skin" && rnd.nextInt(3) == 0) { x.st = 0; skipHit(i, "", listOf("@$i|La habilidad de {$i} curó su problema de estado.")) }
            }
            if (s[0].hp <= 0 || s[1].hp <= 0) break
            if (wLeft > 0) { wLeft--; if (wLeft == 0) weather = 0 }
            for (i in 0..1) if (s[i].ab == "speed-boost" && s[i].hp > 0) { s[i].speSt = (s[i].speSt + 1).coerceAtMost(6); skipHit(i, "", listOf("@$i|¡La Aceleración de {$i} aumentó su Velocidad!")) }
        }
        val max0 = s[0].max; val max1 = s[1].max
        val h0 = s[0].hp; val h1 = s[1].hp
        val aWins = if (h0 <= 0 && h1 > 0) false else if (h1 <= 0 && h0 > 0) true
        else if (h0 <= 0 && h1 <= 0) (if (s[0].selfKO != s[1].selfKO) s[1].selfKO else true)
        else (h0 * 1000L / max0) >= (h1 * 1000L / max1)
        return Sim(hits, aWins, max0, max1, if (firstSide < 0) 0 else firstSide, intro, introStg)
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
            s.firstSide, wHp, if (s.aWins) s.max0 else s.max1, last, s.intro, s.introStg)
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

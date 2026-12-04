package app.gbalibrary.companion

import app.gbalibrary.emu.Mgba
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Un Pokemon del equipo leido de la memoria viva del juego. */
data class PartyMon(
    val species: Int, val speciesName: String, val nick: String, val level: Int,
    val hp: Int, val maxHp: Int, val status: Int, val egg: Boolean, val shiny: Boolean,
) {
    val statusLabel: String get() = when {
        status and 7 != 0 -> "DOR"
        status and 0x88 != 0 -> "VEN"
        status and 0x10 != 0 -> "QUE"
        status and 0x20 != 0 -> "CON"
        status and 0x40 != 0 -> "PAR"
        else -> ""
    }
}

/** Direcciones (EWRAM / IWRAM) del equipo en cada juego de Pokemon de GBA. */
class Gen3Spec(val name: String, val countAddr: Int, val partyAddr: Int)

/**
 * Lee el equipo de los juegos Pokemon de 3.ª generacion directamente de la RAM del emulador (como hace
 * PokeDaisy). Cada Pokemon ocupa 100 bytes; sus 48 bytes de datos van cifrados (XOR con ID ^ personalidad)
 * y en un orden que depende de la personalidad. La suma de comprobacion del propio juego valida la lectura,
 * asi que una direccion equivocada se descarta en vez de mostrar basura.
 */
object Gen3 {
    private val SPECS = mapOf(
        "BPEE" to Gen3Spec("Esmeralda", 0x020244E9, 0x020244EC),
        "BPRE" to Gen3Spec("Rojo Fuego", 0x02024029, 0x02024284),
        "BPGE" to Gen3Spec("Verde Hoja", 0x02024029, 0x02024284),
        "AXVE" to Gen3Spec("Rubi", 0x03004350, 0x03004360),
        "AXPE" to Gen3Spec("Zafiro", 0x03004350, 0x03004360),
    )

    /** Reconoce el juego por el codigo de la cabecera de la ROM (0x080000AC). */
    fun detect(): Gen3Spec? {
        val h = Mgba.readMem(0x080000AC, 4) ?: return null
        return SPECS[String(h, Charsets.US_ASCII)]
    }

    /** Equipo actual; lista vacia si no hay equipo todavia; null si la lectura no es fiable. */
    fun readParty(spec: Gen3Spec): List<PartyMon>? {
        val c = Mgba.readMem(spec.countAddr, 1) ?: return null
        val n = c[0].toInt() and 0xFF
        if (n > 6) return null
        if (n == 0) return emptyList()
        val raw = Mgba.readMem(spec.partyAddr, 100 * n) ?: return null
        val out = ArrayList<PartyMon>()
        for (i in 0 until n) out.add(parse(raw, i * 100) ?: return null)
        return out
    }

    private val ORDERS = listOf(
        "GAEM", "GAME", "GEAM", "GEMA", "GMAE", "GMEA", "AGEM", "AGME", "AEGM", "AEMG", "AMGE", "AMEG",
        "EGAM", "EGMA", "EAGM", "EAMG", "EMGA", "EMAG", "MGAE", "MGEA", "MAGE", "MAEG", "MEGA", "MEAG",
    )

    internal fun parse(raw: ByteArray, off: Int): PartyMon? {
        val b = ByteBuffer.wrap(raw, off, 100).order(ByteOrder.LITTLE_ENDIAN)
        fun u32(o: Int) = b.getInt(off + o)
        fun u16(o: Int) = b.getShort(off + o).toInt() and 0xFFFF
        val pid = u32(0); val otId = u32(4)
        val key = pid xor otId
        val data = IntArray(12) { u32(0x20 + it * 4) xor key }
        val order = ORDERS[Integer.remainderUnsigned(pid, 24)]
        fun sub(ch: Char) = order.indexOf(ch) * 3 // indice de palabra
        fun w16(wordBase: Int, byteOff: Int): Int {
            val w = data[wordBase + byteOff / 4]
            return (w ushr ((byteOff % 4) * 8)) and 0xFFFF
        }
        // suma de comprobacion: 24 palabras de 16 bits
        var sum = 0
        for (w in data) { sum += (w and 0xFFFF) + (w ushr 16) }
        if ((sum and 0xFFFF) != u16(0x1C)) return null
        val species = w16(sub('G'), 0)
        if (species == 0) return null
        val iv = data[sub('M') + 1]
        val egg = (iv ushr 30) and 1 == 1
        val level = raw[off + 0x54].toInt() and 0xFF
        val hp = u16(0x56); val maxHp = u16(0x58)
        if (level !in 1..100 || maxHp == 0 || hp > maxHp) return null
        val nick = decodeName(raw, off + 8, 10)
        val shiny = ((otId and 0xFFFF) xor (otId ushr 16) xor (pid and 0xFFFF) xor (pid ushr 16)) and 0xFFFF < 8
        return PartyMon(species, Species.name(species), nick, level, hp, maxHp, u32(0x50), egg, shiny)
    }

    /** Juego de caracteres propio de la 3.ª generacion. */
    private fun decodeName(a: ByteArray, o: Int, len: Int): String {
        val sb = StringBuilder()
        for (i in 0 until len) {
            val c = a[o + i].toInt() and 0xFF
            when (c) {
                0xFF -> return sb.toString()
                0x00 -> sb.append(' ')
                in 0xA1..0xAA -> sb.append('0' + (c - 0xA1))
                0xAB -> sb.append('!')
                0xAC -> sb.append('?')
                0xAD -> sb.append('.')
                0xAE -> sb.append('-')
                in 0xBB..0xD4 -> sb.append('A' + (c - 0xBB))
                in 0xD5..0xEE -> sb.append('a' + (c - 0xD5))
                else -> sb.append('?')
            }
        }
        return sb.toString()
    }
}

object Species {
    private val NAT = ("Bulbasaur Ivysaur Venusaur Charmander Charmeleon Charizard Squirtle Wartortle Blastoise Caterpie Metapod Butterfree " +
        "Weedle Kakuna Beedrill Pidgey Pidgeotto Pidgeot Rattata Raticate Spearow Fearow Ekans Arbok Pikachu Raichu Sandshrew Sandslash " +
        "Nidoran-F Nidorina Nidoqueen Nidoran-M Nidorino Nidoking Clefairy Clefable Vulpix Ninetales Jigglypuff Wigglytuff Zubat Golbat " +
        "Oddish Gloom Vileplume Paras Parasect Venonat Venomoth Diglett Dugtrio Meowth Persian Psyduck Golduck Mankey Primeape Growlithe " +
        "Arcanine Poliwag Poliwhirl Poliwrath Abra Kadabra Alakazam Machop Machoke Machamp Bellsprout Weepinbell Victreebel Tentacool " +
        "Tentacruel Geodude Graveler Golem Ponyta Rapidash Slowpoke Slowbro Magnemite Magneton Farfetch'd Doduo Dodrio Seel Dewgong " +
        "Grimer Muk Shellder Cloyster Gastly Haunter Gengar Onix Drowzee Hypno Krabby Kingler Voltorb Electrode Exeggcute Exeggutor " +
        "Cubone Marowak Hitmonlee Hitmonchan Lickitung Koffing Weezing Rhyhorn Rhydon Chansey Tangela Kangaskhan Horsea Seadra Goldeen " +
        "Seaking Staryu Starmie Mr.Mime Scyther Jynx Electabuzz Magmar Pinsir Tauros Magikarp Gyarados Lapras Ditto Eevee Vaporeon " +
        "Jolteon Flareon Porygon Omanyte Omastar Kabuto Kabutops Aerodactyl Snorlax Articuno Zapdos Moltres Dratini Dragonair Dragonite " +
        "Mewtwo Mew Chikorita Bayleef Meganium Cyndaquil Quilava Typhlosion Totodile Croconaw Feraligatr Sentret Furret Hoothoot Noctowl " +
        "Ledyba Ledian Spinarak Ariados Crobat Chinchou Lanturn Pichu Cleffa Igglybuff Togepi Togetic Natu Xatu Mareep Flaaffy Ampharos " +
        "Bellossom Marill Azumarill Sudowoodo Politoed Hoppip Skiploom Jumpluff Aipom Sunkern Sunflora Yanma Wooper Quagsire Espeon " +
        "Umbreon Murkrow Slowking Misdreavus Unown Wobbuffet Girafarig Pineco Forretress Dunsparce Gligar Steelix Snubbull Granbull " +
        "Qwilfish Scizor Shuckle Heracross Sneasel Teddiursa Ursaring Slugma Magcargo Swinub Piloswine Corsola Remoraid Octillery " +
        "Delibird Mantine Skarmory Houndour Houndoom Kingdra Phanpy Donphan Porygon2 Stantler Smeargle Tyrogue Hitmontop Smoochum " +
        "Elekid Magby Miltank Blissey Raikou Entei Suicune Larvitar Pupitar Tyranitar Lugia Ho-Oh Celebi").split(' ')

    /**
     * Ids internos 277..411: el orden nacional de Hoenn (252..386) con Chimecho movido al final
     * (por eso Beldum = 398 y Chimecho = 411).
     */
    private val HOENN = ("Treecko Grovyle Sceptile Torchic Combusken Blaziken Mudkip Marshtomp Swampert Poochyena Mightyena Zigzagoon " +
        "Linoone Wurmple Silcoon Beautifly Cascoon Dustox Lotad Lombre Ludicolo Seedot Nuzleaf Shiftry Taillow Swellow " +
        "Wingull Pelipper Ralts Kirlia Gardevoir Surskit Masquerain Shroomish Breloom Slakoth Vigoroth Slaking Nincada " +
        "Ninjask Shedinja Whismur Loudred Exploud Makuhita Hariyama Azurill Nosepass Skitty Delcatty Sableye Mawile " +
        "Aron Lairon Aggron Meditite Medicham Electrike Manectric Plusle Minun Volbeat Illumise Roselia Gulpin Swalot " +
        "Carvanha Sharpedo Wailmer Wailord Numel Camerupt Torkoal Spoink Grumpig Spinda Trapinch Vibrava Flygon Cacnea " +
        "Cacturne Swablu Altaria Zangoose Seviper Lunatone Solrock Barboach Whiscash Corphish Crawdaunt Baltoy Claydol " +
        "Lileep Cradily Anorith Armaldo Feebas Milotic Castform Kecleon Shuppet Banette Duskull Dusclops Tropius Absol " +
        "Wynaut Snorunt Glalie Spheal Sealeo Walrein Clamperl Huntail Gorebyss Relicanth Luvdisc Bagon Shelgon " +
        "Salamence Beldum Metang Metagross Regirock Regice Registeel Latias Latios Kyogre Groudon Rayquaza Jirachi " +
        "Deoxys Chimecho").split(' ')

    fun name(id: Int): String = when (id) {
        in 1..251 -> NAT.getOrNull(id - 1)
        in 277..411 -> HOENN.getOrNull(id - 277)
        else -> null
    } ?: "#$id"
}

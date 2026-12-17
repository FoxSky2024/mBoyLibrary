package app.gbalibrary.savedata

/** Nombres y numeros de especie (Pokedex nacional 1..386) y conversiones de los ids internos de cada generacion. */
object Species {
    private val NAMES = (
        "Bulbasaur Ivysaur Venusaur Charmander Charmeleon Charizard Squirtle Wartortle Blastoise Caterpie Metapod " +
        "Butterfree Weedle Kakuna Beedrill Pidgey Pidgeotto Pidgeot Rattata Raticate Spearow Fearow Ekans Arbok " +
        "Pikachu Raichu Sandshrew Sandslash Nidoran-F Nidorina Nidoqueen Nidoran-M Nidorino Nidoking Clefairy " +
        "Clefable Vulpix Ninetales Jigglypuff Wigglytuff Zubat Golbat Oddish Gloom Vileplume Paras Parasect " +
        "Venonat Venomoth Diglett Dugtrio Meowth Persian Psyduck Golduck Mankey Primeape Growlithe Arcanine " +
        "Poliwag Poliwhirl Poliwrath Abra Kadabra Alakazam Machop Machoke Machamp Bellsprout Weepinbell Victreebel " +
        "Tentacool Tentacruel Geodude Graveler Golem Ponyta Rapidash Slowpoke Slowbro Magnemite Magneton " +
        "Farfetch'd Doduo Dodrio Seel Dewgong Grimer Muk Shellder Cloyster Gastly Haunter Gengar Onix Drowzee " +
        "Hypno Krabby Kingler Voltorb Electrode Exeggcute Exeggutor Cubone Marowak Hitmonlee Hitmonchan Lickitung " +
        "Koffing Weezing Rhyhorn Rhydon Chansey Tangela Kangaskhan Horsea Seadra Goldeen Seaking Staryu Starmie " +
        "Mr.Mime Scyther Jynx Electabuzz Magmar Pinsir Tauros Magikarp Gyarados Lapras Ditto Eevee Vaporeon " +
        "Jolteon Flareon Porygon Omanyte Omastar Kabuto Kabutops Aerodactyl Snorlax Articuno Zapdos Moltres " +
        "Dratini Dragonair Dragonite Mewtwo Mew Chikorita Bayleef Meganium Cyndaquil Quilava Typhlosion Totodile " +
        "Croconaw Feraligatr Sentret Furret Hoothoot Noctowl Ledyba Ledian Spinarak Ariados Crobat Chinchou " +
        "Lanturn Pichu Cleffa Igglybuff Togepi Togetic Natu Xatu Mareep Flaaffy Ampharos Bellossom Marill " +
        "Azumarill Sudowoodo Politoed Hoppip Skiploom Jumpluff Aipom Sunkern Sunflora Yanma Wooper Quagsire Espeon " +
        "Umbreon Murkrow Slowking Misdreavus Unown Wobbuffet Girafarig Pineco Forretress Dunsparce Gligar Steelix " +
        "Snubbull Granbull Qwilfish Scizor Shuckle Heracross Sneasel Teddiursa Ursaring Slugma Magcargo Swinub " +
        "Piloswine Corsola Remoraid Octillery Delibird Mantine Skarmory Houndour Houndoom Kingdra Phanpy Donphan " +
        "Porygon2 Stantler Smeargle Tyrogue Hitmontop Smoochum Elekid Magby Miltank Blissey Raikou Entei Suicune " +
        "Larvitar Pupitar Tyranitar Lugia Ho-Oh Celebi Treecko Grovyle Sceptile Torchic Combusken Blaziken Mudkip " +
        "Marshtomp Swampert Poochyena Mightyena Zigzagoon Linoone Wurmple Silcoon Beautifly Cascoon Dustox Lotad " +
        "Lombre Ludicolo Seedot Nuzleaf Shiftry Taillow Swellow Wingull Pelipper Ralts Kirlia Gardevoir Surskit " +
        "Masquerain Shroomish Breloom Slakoth Vigoroth Slaking Nincada Ninjask Shedinja Whismur Loudred Exploud " +
        "Makuhita Hariyama Azurill Nosepass Skitty Delcatty Sableye Mawile Aron Lairon Aggron Meditite Medicham " +
        "Electrike Manectric Plusle Minun Volbeat Illumise Roselia Gulpin Swalot Carvanha Sharpedo Wailmer Wailord " +
        "Numel Camerupt Torkoal Spoink Grumpig Spinda Trapinch Vibrava Flygon Cacnea Cacturne Swablu Altaria " +
        "Zangoose Seviper Lunatone Solrock Barboach Whiscash Corphish Crawdaunt Baltoy Claydol Lileep Cradily " +
        "Anorith Armaldo Feebas Milotic Castform Kecleon Shuppet Banette Duskull Dusclops Tropius Chimecho Absol " +
        "Wynaut Snorunt Glalie Spheal Sealeo Walrein Clamperl Huntail Gorebyss Relicanth Luvdisc Bagon Shelgon " +
        "Salamence Beldum Metang Metagross Regirock Regice Registeel Latias Latios Kyogre Groudon Rayquaza Jirachi " +
        "Deoxys ").split(' ').filter { it.isNotEmpty() }

    /** Gen 1: id interno de especie -> numero de Pokedex (0 = no valido). */
    private val GEN1 = intArrayOf(0, 112, 115, 32, 35, 21, 100, 34, 80, 2, 103, 108, 102, 88, 94, 29, 31, 104, 111, 131, 59, 151, 130, 90, 72, 92, 123, 120, 9, 127, 114, 0, 0, 58, 95, 22, 16, 79, 64, 75, 113, 67, 122, 106, 107, 24, 47, 54, 96, 76, 0, 126, 0, 125, 82, 109, 0, 56, 86, 50, 128, 0, 0, 0, 83, 48, 149, 0, 0, 0, 84, 60, 124, 146, 144, 145, 132, 52, 98, 0, 0, 0, 37, 38, 25, 26, 0, 0, 147, 148, 140, 141, 116, 117, 0, 0, 27, 28, 138, 139, 39, 40, 133, 136, 135, 134, 66, 41, 23, 46, 61, 62, 13, 14, 15, 0, 85, 57, 51, 49, 87, 0, 0, 10, 11, 12, 68, 0, 55, 97, 42, 150, 143, 129, 0, 0, 89, 0, 99, 91, 0, 101, 36, 110, 53, 105, 0, 93, 63, 65, 17, 18, 121, 1, 3, 73, 0, 118, 119, 0, 0, 0, 0, 77, 78, 19, 20, 33, 30, 74, 137, 142, 0, 81, 0, 0, 4, 7, 5, 8, 6, 0, 0, 0, 0, 43, 44, 45, 69, 70, 71)

    val NATURES = listOf("Hardy", "Lonely", "Brave", "Adamant", "Naughty", "Bold", "Docile", "Relaxed", "Impish", "Lax", "Timid", "Hasty", "Serious", "Jolly", "Naive", "Modest", "Mild", "Quiet", "Bashful", "Rash", "Calm", "Gentle", "Sassy", "Careful", "Quirky")

    fun name(dex: Int): String = NAMES.getOrNull(dex - 1) ?: "#$dex"

    fun fromGen1(internal: Int): Int = GEN1.getOrNull(internal) ?: 0

    /** Gen 3: orden interno de especies de Hoenn (indices 277..411, segun Bulbapedia). */
    private val HOENN_ORDER = (
        "Treecko Grovyle Sceptile Torchic Combusken Blaziken Mudkip Marshtomp Swampert Poochyena Mightyena Zigzagoon Linoone Wurmple Silcoon Beautifly Cascoon Dustox Lotad Lombre Ludicolo Seedot Nuzleaf Shiftry Nincada Ninjask Shedinja Taillow Swellow Shroomish Breloom Spinda Wingull Pelipper Surskit Masquerain Wailmer Wailord Skitty Delcatty Kecleon Baltoy Claydol Nosepass Torkoal Sableye Barboach Whiscash Luvdisc Corphish Crawdaunt Feebas Milotic Carvanha Sharpedo Trapinch Vibrava Flygon Makuhita Hariyama Electrike Manectric Numel Camerupt Spheal Sealeo Walrein Cacnea Cacturne Snorunt Glalie Lunatone Solrock Azurill Spoink Grumpig Plusle Minun Mawile Meditite Medicham Swablu Altaria Wynaut Duskull Dusclops Roselia Slakoth Vigoroth Slaking Gulpin Swalot Tropius Whismur Loudred Exploud Clamperl Huntail Gorebyss Absol Shuppet Banette Seviper Zangoose Relicanth Aron Lairon Aggron Castform Volbeat Illumise Lileep Cradily Anorith Armaldo Ralts Kirlia Gardevoir Bagon Shelgon Salamence Beldum Metang Metagross Regirock Regice Registeel Kyogre Groudon Rayquaza Latias Latios Jirachi Deoxys Chimecho").split(' ')

    /** Gen 3: id interno -> Pokedex nacional (0 = no valido). */
    fun fromGen3(id: Int): Int = when (id) {
        in 1..251 -> id
        in 277..411 -> NAMES.indexOf(HOENN_ORDER[id - 277]) + 1
        else -> 0
    }
}

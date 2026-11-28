package com.wingedsheep.mtg.sets.definitions.nph.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity

/**
 * Glistener Elf — New Phyrexia #111 (canonical / earliest real printing, 2011)
 * {G} · Creature — Phyrexian Elf Warrior · 1/1
 *
 * Infect
 *
 * The infect stat-stick of the Mirrodin Besieged podfiler: [Keyword.INFECT] is the engine's own
 * keyword, so the -1/-1-counter and poison-counter halves of combat damage come from the rules
 * engine rather than from anything written here.
 */
val GlistenerElf = card("Glistener Elf") {
    manaCost = "{G}"
    colorIdentity = "G"
    typeLine = "Creature — Phyrexian Elf Warrior"
    power = 1
    toughness = 1
    oracleText = "Infect (This creature deals damage to creatures in the form of -1/-1 counters and " +
        "to players in the form of poison counters.)"

    keywords(Keyword.INFECT)

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "111"
        artist = "Steve Argyle"
        imageUri = "https://cards.scryfall.io/normal/front/8/b/8b94f4c6-b518-43b3-be52-e889d1f3ea38.jpg?1783941301"
    }
}

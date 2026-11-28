package com.wingedsheep.mtg.sets.definitions.zen.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GrantKeyword
import com.wingedsheep.sdk.scripting.ModifyStats
import com.wingedsheep.sdk.scripting.filters.unified.GroupFilter

/**
 * Guul Draz Vampire — Zendikar #93 (canonical / earliest real printing, 2009)
 * {B} · Creature — Vampire Rogue · 1/1
 *
 * As long as an opponent has 10 or less life, this creature gets +2/+1 and has intimidate.
 *
 * Homarid's counter-gated static body, gated instead on the life totals the podfiler actually races
 * to. Both halves of the continuous effect carry the same [Conditions.AnOpponentLifeAtMost] gate, so
 * the stats and the unblockability arrive and leave together — a 3/2 that only an artifact or a shared
 * color can answer.
 */
val GuulDrazVampire = card("Guul Draz Vampire") {
    manaCost = "{B}"
    colorIdentity = "B"
    typeLine = "Creature — Vampire Rogue"
    power = 1
    toughness = 1
    oracleText = "As long as an opponent has 10 or less life, this creature gets +2/+1 and has " +
        "intimidate. (It can't be blocked except by artifact creatures and/or creatures that share a " +
        "color with it.)"

    staticAbility {
        condition = Conditions.AnOpponentLifeAtMost(10)
        ability = ModifyStats(2, 1, GroupFilter.source())
    }

    staticAbility {
        condition = Conditions.AnOpponentLifeAtMost(10)
        ability = GrantKeyword(Keyword.INTIMIDATE, GroupFilter.source())
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "93"
        artist = "Steve Argyle"
        imageUri = "https://cards.scryfall.io/normal/front/f/3/f3c92575-1c97-48bf-801b-22f34040cf9a.jpg?1783942153"
    }
}

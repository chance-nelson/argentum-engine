package com.wingedsheep.mtg.sets.definitions.zen.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Vampire Hexmage — Zendikar #114 (canonical / earliest real printing, 2009)
 * {B}{B} · Creature — Vampire Shaman · 2/1
 *
 * First strike
 * Sacrifice this creature: Remove all counters from target permanent.
 *
 * The counter wipe is [Effects.RemoveAllCounters] on any permanent, which is the whole reason the
 * card is played: it clears +1/+1, level, quest, and lore counters in one sacrifice.
 */
val VampireHexmage = card("Vampire Hexmage") {
    manaCost = "{B}{B}"
    colorIdentity = "B"
    typeLine = "Creature — Vampire Shaman"
    power = 2
    toughness = 1
    oracleText = "First strike\n" +
        "Sacrifice this creature: Remove all counters from target permanent."

    keywords(Keyword.FIRST_STRIKE)

    activatedAbility {
        cost = Costs.SacrificeSelf
        val permanent = target(TargetFilter.Permanent)
        effect = Effects.RemoveAllCounters(permanent)
        description = "Remove all counters from target permanent"
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "114"
        artist = "Eric Deschamps"
        imageUri = "https://cards.scryfall.io/normal/front/9/3/93d2c4d1-6205-404a-b03d-995b90a3a33a.jpg?1783942148"
    }
}

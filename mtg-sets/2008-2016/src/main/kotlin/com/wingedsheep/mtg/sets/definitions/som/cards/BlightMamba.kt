package com.wingedsheep.mtg.sets.definitions.som.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Blight Mamba — Scars of Mirrodin #112 (canonical / earliest real printing, 2010)
 * {1}{G} · Creature — Phyrexian Snake · 1/1
 *
 * Infect
 * {1}{G}: Regenerate this creature.
 *
 * Jungle Troll's regeneration body with the infect keyword on top. [Effects.Regenerate] installs the
 * replacement shield for the next destruction effect, so the Mamba survives a single Mortify but not a
 * second one in the same resolution.
 */
val BlightMamba = card("Blight Mamba") {
    manaCost = "{1}{G}"
    colorIdentity = "G"
    typeLine = "Creature — Phyrexian Snake"
    power = 1
    toughness = 1
    oracleText = "Infect (This creature deals damage to creatures in the form of -1/-1 counters and " +
        "to players in the form of poison counters.)\n" +
        "{1}{G}: Regenerate this creature."

    keywords(Keyword.INFECT)

    activatedAbility {
        cost = Costs.Mana("{1}{G}")
        effect = Effects.Regenerate(EffectTarget.Self)
        description = "Regenerate this creature"
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "112"
        artist = "Drew Baker"
        imageUri = "https://cards.scryfall.io/normal/front/c/f/cf9b3335-565c-406d-bd94-f36974602552.jpg?1783941720"
    }
}

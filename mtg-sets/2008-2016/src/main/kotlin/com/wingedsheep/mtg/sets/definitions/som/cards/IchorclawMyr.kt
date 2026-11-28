package com.wingedsheep.mtg.sets.definitions.som.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Ichorclaw Myr — Scars of Mirrodin #166 (canonical / earliest real printing, 2010)
 * {2} · Artifact Creature — Phyrexian Myr · 1/1
 *
 * Infect
 * Whenever this creature becomes blocked, it gets +2/+2 until end of turn.
 *
 * Razorclaw Bear's block-reaction body with the infect keyword on top: [Triggers.self.becomesBlocked]
 * fires on the declaration of a blocker and [Effects.ModifyStats] ends with the turn, so the Myr
 * grows only after a block is legal — it never changes the blocker's own decision.
 */
val IchorclawMyr = card("Ichorclaw Myr") {
    manaCost = "{2}"
    colorIdentity = ""
    typeLine = "Artifact Creature — Phyrexian Myr"
    power = 1
    toughness = 1
    oracleText = "Infect (This creature deals damage to creatures in the form of -1/-1 counters and " +
        "to players in the form of poison counters.)\n" +
        "Whenever this creature becomes blocked, it gets +2/+2 until end of turn."

    keywords(Keyword.INFECT)

    triggeredAbility {
        trigger = Triggers.self.becomesBlocked()
        effect = Effects.ModifyStats(2, 2, EffectTarget.Self)
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "166"
        artist = "Eric Deschamps"
        imageUri = "https://cards.scryfall.io/normal/front/f/a/faef8b8b-2c45-4fed-b6ba-a8ac49c66330.jpg?1783941706"
    }
}

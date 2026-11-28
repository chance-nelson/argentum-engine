package com.wingedsheep.mtg.sets.definitions.zen.cards

import com.wingedsheep.sdk.core.CounterType
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Cosi's Trickster — Zendikar #45 (canonical / earliest real printing, 2009)
 * {U} · Creature — Merfolk Wizard · 1/1
 *
 * Whenever an opponent shuffles their library, you may put a +1/+1 counter on this creature.
 *
 * [Triggers.anOpponent] reads the shuffle event the rules engine emits when an opponent's search
 * finishes or Extirpate-like effects end, so the reward lands on the same resolution as the shuffle.
 * [optional] covers the printed "you may", and the counter is an ordinary [CounterType.PLUS_ONE_PLUS_ONE].
 */
val CosisTrickster = card("Cosi's Trickster") {
    manaCost = "{U}"
    colorIdentity = "U"
    typeLine = "Creature — Merfolk Wizard"
    power = 1
    toughness = 1
    oracleText = "Whenever an opponent shuffles their library, you may put a +1/+1 counter on this creature."

    triggeredAbility {
        trigger = Triggers.anOpponent.shufflesLibrary()
        optional = true
        effect = Effects.AddCounters(CounterType.PLUS_ONE_PLUS_ONE, 1, EffectTarget.Self)
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "45"
        artist = "Igor Kieryluk"
        imageUri = "https://cards.scryfall.io/normal/front/e/1/e1eb7372-481a-44a6-937d-21430ee02ff9.jpg?1783942165"
    }
}

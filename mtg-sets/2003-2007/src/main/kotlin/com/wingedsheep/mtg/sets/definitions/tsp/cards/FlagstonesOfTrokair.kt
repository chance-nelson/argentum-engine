package com.wingedsheep.mtg.sets.definitions.tsp.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.Subtype
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Patterns
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.TimingRule
import com.wingedsheep.sdk.scripting.effects.SearchDestination

/**
 * Flagstones of Trokair — Time Spiral #272 (canonical / earliest real printing, 2006)
 * Legendary Land
 *
 * {T}: Add {W}.
 * When Flagstones of Trokair is put into a graveyard from the battlefield, you may search your
 * library for a Plains card, put it onto the battlefield tapped, then shuffle.
 *
 * A land's own death trigger, so [Triggers.self.dies] — the CR 700.4 wording covers a noncreature
 * permanent "put into a graveyard from the battlefield". The replacement land is Kor Cartographer's
 * search: optional, named by subtype, onto the battlefield tapped, shuffling as part of the same
 * effect. Because the ability is put on the stack by a land's death, it resolves after the sacrifice
 * or destruction has finished, so a landfall trigger still sees Flagstones in the graveyard.
 */
val FlagstonesOfTrokair = card("Flagstones of Trokair") {
    manaCost = ""
    colorIdentity = "W"
    typeLine = "Legendary Land"
    oracleText = "{T}: Add {W}.\n" +
        "When Flagstones of Trokair is put into a graveyard from the battlefield, you may search " +
        "your library for a Plains card, put it onto the battlefield tapped, then shuffle."

    activatedAbility {
        cost = Costs.Tap
        effect = Effects.AddMana(Color.WHITE)
        manaAbility = true
        timing = TimingRule.ManaAbility
    }

    triggeredAbility {
        trigger = Triggers.self.dies()
        optional = true
        effect = Patterns.Library.searchLibrary(
            filter = GameObjectFilter.Land.withSubtype(Subtype.PLAINS),
            destination = SearchDestination.BATTLEFIELD,
            entersTapped = true
        )
        description = "When Flagstones of Trokair is put into a graveyard from the battlefield, " +
            "you may search your library for a Plains card, put it onto the battlefield tapped, " +
            "then shuffle."
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "272"
        artist = "Rob Alexander"
        imageUri = "https://cards.scryfall.io/normal/front/a/d/ad23cd0e-6871-4ba6-b5bf-cfd14f8f71b2.jpg?1783943194"
    }
}

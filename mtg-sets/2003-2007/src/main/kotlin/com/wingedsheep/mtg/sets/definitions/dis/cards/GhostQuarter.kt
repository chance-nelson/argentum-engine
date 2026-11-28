package com.wingedsheep.mtg.sets.definitions.dis.cards

import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Patterns
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.TimingRule
import com.wingedsheep.sdk.scripting.effects.SearchDestination
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter
import com.wingedsheep.sdk.scripting.references.Player

/**
 * Ghost Quarter — Dissension #173 (canonical / earliest real printing, 2006)
 * Land
 *
 * {T}: Add {C}.
 * {T}, Sacrifice this land: Destroy target land. Its controller may search their library for a
 * basic land card, put it onto the battlefield, then shuffle.
 *
 * Strip Mine's removal half with Field of Ruin's compensation: the destroyed land's controller —
 * [Player.ControllerOf] the target, resolved from its last-known information once the land is gone
 * (CR 608.2h) — gets the optional basic-land fetch. [Effects.May] inside [Effects.ForEachPlayer] so
 * `Player.You` inside the search rebinds to that player. Unlike its relatives the target is any
 * land, basic included.
 */
val GhostQuarter = card("Ghost Quarter") {
    manaCost = ""
    colorIdentity = ""
    typeLine = "Land"
    oracleText = "{T}: Add {C}.\n" +
        "{T}, Sacrifice this land: Destroy target land. Its controller may search their library " +
        "for a basic land card, put it onto the battlefield, then shuffle."

    activatedAbility {
        cost = Costs.Tap
        effect = Effects.AddColorlessMana(1)
        manaAbility = true
        timing = TimingRule.ManaAbility
    }

    activatedAbility {
        cost = Costs.Composite(Costs.Tap, Costs.SacrificeSelf)
        val land = target(TargetFilter.Land)
        effect = Effects.Destroy(land) then
            Effects.ForEachPlayer(
                Player.ControllerOf("the destroyed land"),
                listOf(
                    Effects.May(
                        Patterns.Library.searchLibrary(
                            filter = GameObjectFilter.BasicLand,
                            count = 1,
                            destination = SearchDestination.BATTLEFIELD
                        )
                    )
                )
            )
        description = "{T}, Sacrifice this land: Destroy target land. Its controller may search " +
            "their library for a basic land card, put it onto the battlefield, then shuffle."
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "173"
        artist = "Heather Hudson"
        imageUri = "https://cards.scryfall.io/normal/front/8/9/893eb7e4-5d8d-477b-aaa7-fb85ef2a54fc.jpg?1783943377"
    }
}

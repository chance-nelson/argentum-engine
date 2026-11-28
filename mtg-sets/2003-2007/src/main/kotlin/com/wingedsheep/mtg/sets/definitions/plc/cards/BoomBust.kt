package com.wingedsheep.mtg.sets.definitions.plc.cards

import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.CardLayout
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Boom // Bust — Planar Chaos #112 (canonical / earliest real printing, 2007)
 * split layout, red
 *
 * Boom {1}{R} Sorcery — Destroy target land you control and target land you don't control.
 * Bust  {5}{R} Sorcery — Destroy all lands.
 *
 * Cast either half separately. The two halves want two different destruction shapes: [Effects.Destroy]
 * over the pair of Boom's targets, [Effects.DestroyAll] for Bust's land wipe, so each face carries
 * its own `spell { }` block, exactly as [SpiteMalice] does.
 */
val BoomBust = card("Boom // Bust") {
    layout = CardLayout.SPLIT
    colorIdentity = "R"

    face("Boom") {
        manaCost = "{1}{R}"
        typeLine = "Sorcery"
        oracleText = "Destroy target land you control and target land you don't control."

        spell {
            val ownLand = target(TargetFilter.LandYouControl)
            val othersLand = target(TargetFilter(GameObjectFilter.Land.opponentControls()))
            effect = Effects.Destroy(ownLand) then Effects.Destroy(othersLand)
        }
    }

    face("Bust") {
        manaCost = "{5}{R}"
        typeLine = "Sorcery"
        oracleText = "Destroy all lands."

        spell {
            effect = Effects.DestroyAll(GameObjectFilter.Land)
        }
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "112"
        artist = "John Avon"
        imageUri = "https://cards.scryfall.io/normal/front/7/c/7ce986a4-5f82-4e7e-bef5-b49f05bf96a6.jpg?1783943145"
    }
}

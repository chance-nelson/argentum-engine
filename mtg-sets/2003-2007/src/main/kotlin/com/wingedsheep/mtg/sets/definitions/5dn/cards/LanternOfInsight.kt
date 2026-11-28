package com.wingedsheep.mtg.sets.definitions.`5dn`.cards

import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.PlayersRevealTopOfLibrary
import com.wingedsheep.sdk.dsl.Targets

/**
 * Lantern of Insight — Fifth Dawn #135 (canonical / earliest real printing, 2004)
 * {1} · Artifact
 *
 * Players play with the top card of their libraries revealed.
 * {T}, Sacrifice this artifact: Target player shuffles.
 *
 * The static half is the engine's own [PlayersRevealTopOfLibrary] — the all-players sibling of
 * `RevealTopOfLibrary`, so the reveal is public and information-only, granting no further permission.
 * The activated half is a plain [Effects.ShuffleLibrary] on a chosen player, which is what the
 * printed "Target player shuffles" abbreviates.
 */
val LanternOfInsight = card("Lantern of Insight") {
    manaCost = "{1}"
    colorIdentity = ""
    typeLine = "Artifact"
    oracleText = "Players play with the top card of their libraries revealed.\n" +
        "{T}, Sacrifice this artifact: Target player shuffles."

    staticAbility {
        ability = PlayersRevealTopOfLibrary
    }

    activatedAbility {
        cost = Costs.Composite(Costs.Tap, Costs.SacrificeSelf)
        val player = target(Targets.Player)
        effect = Effects.ShuffleLibrary(target = player)
        description = "Target player shuffles"
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "135"
        artist = "Greg Hildebrandt"
        imageUri = "https://cards.scryfall.io/normal/front/c/b/cb0e4c78-75fe-4692-b177-974b148f0614.jpg?1783944378"
    }
}

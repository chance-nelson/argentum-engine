package com.wingedsheep.mtg.sets.definitions.roe.cards

import com.wingedsheep.sdk.core.Subtype
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.ModifyStats
import com.wingedsheep.sdk.scripting.filters.unified.GroupFilter

/**
 * Broodwarden — Rise of the Eldrazi #181 (canonical / earliest real printing, 2010)
 * {3}{G}{G} · Creature — Eldrazi Drone · 4/4
 *
 * Eldrazi Spawn creatures you control get +2/+1.
 *
 * Zuberi, Golden Feather's static lord body aimed at the Spawn token's two creature subtypes. The
 * engine's predefined Spawn token carries Eldrazi and Spawn, so the filter picks up exactly the tokens
 * the card's own tribe produces and nothing else.
 */
val Broodwarden = card("Broodwarden") {
    manaCost = "{3}{G}{G}"
    colorIdentity = "G"
    typeLine = "Creature — Eldrazi Drone"
    power = 4
    toughness = 4
    oracleText = "Eldrazi Spawn creatures you control get +2/+1."

    staticAbility {
        ability = ModifyStats(
            powerBonus = 2,
            toughnessBonus = 1,
            filter = GroupFilter(
                GameObjectFilter.Creature
                    .withSubtype(Subtype.ELDRAZI)
                    .withSubtype("Spawn")
                    .youControl()
            ),
        )
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "181"
        artist = "Izzy"
        imageUri = "https://cards.scryfall.io/normal/front/d/3/d3a1ca42-0fb1-4962-8663-39fc07443aef.jpg?1783941966"
    }
}

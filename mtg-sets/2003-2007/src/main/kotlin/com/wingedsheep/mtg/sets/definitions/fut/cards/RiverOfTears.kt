package com.wingedsheep.mtg.sets.definitions.fut.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.TimingRule

/**
 * River of Tears — Future Sight #179
 * Land
 *
 * {T}: Add {U}. If you played a land this turn, add {B} instead.
 *
 * The two colours are one mana ability, not two: the land pays one tap and produces exactly one
 * mana, whose colour depends on the land-play event [Conditions.YouPlayedLandThisTurn] reads from
 * the per-player `LandsPlayedThisTurnComponent`. [Effects.If] with both branches is the house
 * spelling for "add A. If <condition>, add B instead." (Leafkin Druid).
 *
 * The condition is checked as the ability resolves and only counts lands *played* this turn — a
 * land put onto the battlefield by an effect was not played, so it does not flip the colour.
 */
val RiverOfTears = card("River of Tears") {
    manaCost = ""
    colorIdentity = "UB"
    typeLine = "Land"
    oracleText = "{T}: Add {U}. If you played a land this turn, add {B} instead."

    activatedAbility {
        cost = Costs.Tap
        effect = Effects.If(
            condition = Conditions.YouPlayedLandThisTurn(),
            then = Effects.AddMana(Color.BLACK),
            otherwise = Effects.AddMana(Color.BLUE)
        )
        manaAbility = true
        timing = TimingRule.ManaAbility
        description = "{T}: Add {U}. If you played a land this turn, add {B} instead."
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "179"
        artist = "Chris J. Anderson"
        imageUri = "https://cards.scryfall.io/normal/front/8/d/8d5b2058-99fc-4d9b-9e3d-056fa3fd1244.jpg?1783943087"
    }
}

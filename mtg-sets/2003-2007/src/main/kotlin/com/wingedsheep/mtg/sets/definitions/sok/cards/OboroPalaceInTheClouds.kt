package com.wingedsheep.mtg.sets.definitions.sok.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.TimingRule
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Oboro, Palace in the Clouds — Saviors of Kamigawa #164 (canonical / earliest real printing, 2005)
 * Legendary Land
 *
 * {T}: Add {U}.
 * {1}: Return Oboro to its owner's hand.
 *
 * The second ability is Ghost Town's self-bounce without its timing restriction: it is an ordinary
 * activated ability (not a mana ability), so it can be answered, and it moves the permanent itself
 * with [EffectTarget.Self] — "Oboro", not "this land", but the same object either way. Bouncing it
 * in response to removal is the whole point of the {1}.
 */
val OboroPalaceInTheClouds = card("Oboro, Palace in the Clouds") {
    manaCost = ""
    colorIdentity = "U"
    typeLine = "Legendary Land"
    oracleText = "{T}: Add {U}.\n{1}: Return Oboro to its owner's hand."

    activatedAbility {
        cost = Costs.Tap
        effect = Effects.AddMana(Color.BLUE)
        manaAbility = true
        timing = TimingRule.ManaAbility
    }

    activatedAbility {
        cost = Costs.Mana("{1}")
        effect = Effects.ReturnToHand(EffectTarget.Self)
        description = "{1}: Return Oboro to its owner's hand."
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "164"
        artist = "Rob Alexander"
        imageUri = "https://cards.scryfall.io/normal/front/f/f/ffc2d68e-6543-43ec-b67a-afff1325a32f.jpg?1783944128"
    }
}

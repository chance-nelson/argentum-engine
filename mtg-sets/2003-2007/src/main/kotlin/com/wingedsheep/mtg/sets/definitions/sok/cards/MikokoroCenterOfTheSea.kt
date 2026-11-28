package com.wingedsheep.mtg.sets.definitions.sok.cards

import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.TimingRule
import com.wingedsheep.sdk.scripting.references.Player
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Mikokoro, Center of the Sea — Saviors of Kamigawa #162 (canonical / earliest real printing, 2005)
 * Legendary Land
 *
 * {T}: Add {C}.
 * {2}, {T}: Each player draws a card.
 *
 * The draw is one [Effects.DrawCards] aimed at [Player.Each] — every player draws at once, so no
 * APNAP ordering is involved, which matches Mikokoro's rulings (all players draw simultaneously).
 */
val MikokoroCenterOfTheSea = card("Mikokoro, Center of the Sea") {
    manaCost = ""
    colorIdentity = ""
    typeLine = "Legendary Land"
    oracleText = "{T}: Add {C}.\n{2}, {T}: Each player draws a card."

    activatedAbility {
        cost = Costs.Tap
        effect = Effects.AddColorlessMana(1)
        manaAbility = true
        timing = TimingRule.ManaAbility
    }

    activatedAbility {
        cost = Costs.Composite(Costs.Mana("{2}"), Costs.Tap)
        effect = Effects.DrawCards(1, EffectTarget.PlayerRef(Player.Each))
        description = "{2}, {T}: Each player draws a card."
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "162"
        artist = "John Avon"
        imageUri = "https://cards.scryfall.io/normal/front/7/e/7ef72797-328e-4303-8ffb-9686086648b8.jpg?1783944129"
    }
}

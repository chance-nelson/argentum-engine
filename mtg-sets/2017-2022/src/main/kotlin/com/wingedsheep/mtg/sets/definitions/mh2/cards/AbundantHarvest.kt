package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Patterns
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.effects.EffectChoice

/**
 * Abundant Harvest
 * {G}
 * Sorcery
 * Choose land or nonland. Reveal cards from the top of your library until you reveal a card of the
 * chosen kind. Put that card into your hand and the rest on the bottom of your library in a random
 * order.
 *
 * Abundance does this exact reveal behind a draw replacement, with the order of the leftover cards
 * chosen by the player because its text says "any order". Here the text says **random**, which is
 * [Patterns.Library.revealUntilMatchToHand]'s own default, and the choice of kind is a free-standing
 * [Effects.ChooseAction] — the same pair of branches Abundance builds, without the replacement-effect
 * wrapper, because nothing here waits for a draw.
 *
 * The choice is mandatory and made before the reveal starts: there is no "if you do" and no way to
 * back out once you see what is on top. An empty library, or a library with no card of the chosen
 * kind, reveals everything, moves nothing to hand, and bottoms the lot in a random order — the
 * pattern's own behaviour when the match never comes.
 */
val AbundantHarvest = card("Abundant Harvest") {
    manaCost = "{G}"
    colorIdentity = "G"
    typeLine = "Sorcery"
    oracleText = "Choose land or nonland. Reveal cards from the top of your library until you reveal " +
        "a card of the chosen kind. Put that card into your hand and the rest on the bottom of your " +
        "library in a random order."

    spell {
        effect = Effects.ChooseAction(
            listOf(
                EffectChoice(
                    label = "Land",
                    effect = Patterns.Library.revealUntilMatchToHand(GameObjectFilter.Land)
                ),
                EffectChoice(
                    label = "Nonland",
                    effect = Patterns.Library.revealUntilMatchToHand(GameObjectFilter.Nonland)
                ),
            )
        )
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "147"
        artist = "Iris Compiet"
        flavorText = "\"Gaea knows what you need. Do you?\""
        imageUri = "https://cards.scryfall.io/normal/front/5/a/5ad86b17-3fed-418a-938c-c49adb409531.jpg?1783926837"
    }
}

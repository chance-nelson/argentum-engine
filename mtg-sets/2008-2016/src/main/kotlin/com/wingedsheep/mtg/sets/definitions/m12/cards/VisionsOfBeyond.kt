package com.wingedsheep.mtg.sets.definitions.m12.cards

import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.conditions.ComparisonOperator
import com.wingedsheep.sdk.scripting.references.Player

/**
 * Visions of Beyond — Magic 2012 #80 (canonical / earliest real printing, 2011)
 * {U} · Instant
 *
 * Draw a card. If a graveyard has twenty or more cards in it, draw three cards instead.
 *
 * The alternative cost is not a cost at all: the card draws once, and only the *number* depends on
 * the gate, so [DynamicAmounts.conditional] picks 3 or 1 as [Effects.DrawCards] reads its amount —
 * no duplicated effect and no second draw to suppress.
 *
 * "a graveyard" is any graveyard, including the caster's own and an opponent's, so the gate counts
 * players rather than naming one: [Conditions.CardsInGraveyardAtLeast] tests the graveyard of the
 * player it is read as, [DynamicAmounts.countPlayersWith] re-binds that reading over
 * [Player.Each], and [Conditions.CompareAmounts] turns "at least one such player" into the printed
 * condition. Same composition as Lupine Prototype's "a player has an empty hand" gate.
 */
val VisionsOfBeyond = card("Visions of Beyond") {
    manaCost = "{U}"
    colorIdentity = "U"
    typeLine = "Instant"
    oracleText = "Draw a card. If a graveyard has twenty or more cards in it, draw three cards instead."

    spell {
        val someGraveyardHasTwenty = Conditions.CompareAmounts(
            DynamicAmounts.countPlayersWith(
                scope = Player.Each,
                condition = Conditions.CardsInGraveyardAtLeast(20)
            ),
            ComparisonOperator.GTE,
            1
        )
        effect = Effects.DrawCards(DynamicAmounts.conditional(someGraveyardHasTwenty, 3, 1))
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "80"
        artist = "Terese Nielsen"
        flavorText = "\"The past is the foundation for all that exists in the present. We merely reconstruct what our ancestors have already discovered.\"\n—Sachimir, Sage of Memories"
        imageUri = "https://cards.scryfall.io/normal/front/7/5/75657d26-b0f8-4892-8684-533c103c921d.jpg?1783941085"
    }
}

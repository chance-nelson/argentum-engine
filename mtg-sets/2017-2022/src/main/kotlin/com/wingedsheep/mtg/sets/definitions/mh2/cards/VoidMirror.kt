package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.conditions.ComparisonOperator

/**
 * Void Mirror — Modern Horizons 2 #242 (canonical printing)
 * {2} · Artifact
 *
 * Whenever a player casts a spell, if no colored mana was spent to cast it, counter that spell.
 *
 * A cast trigger whose gate reads how that cast was *paid for*, not what the spell is.
 * [Triggers.anyPlayer] covers "a player" — every player, not just you or an opponent — and
 * [Effects.CounterTriggeringSpell] counters the spell that fired the trigger, the
 * `DecreeOfSilence` spelling rather than a targeted counter: the trigger names no target.
 *
 * The gate is [DynamicAmounts.colorsSpentOnTriggeringSpell], the number of distinct colors of mana
 * actually spent on the triggering cast, compared to zero. Color is what the oracle asks about, so
 * this is deliberately not a total-mana read: [com.wingedsheep.sdk.scripting.conditions.NoManaSpentToCast]
 * would also fire on a spell merely paid for with colorless mana, which Void Mirror must let
 * through. Colorless is not a color (CR 105.1) and never contributes to the count, so a spell paid
 * for entirely with colorless mana or with nothing at all is countered, and a spell paid for with a
 * single colored symbol is not.
 */
val VoidMirror = card("Void Mirror") {
    manaCost = "{2}"
    colorIdentity = ""
    typeLine = "Artifact"
    oracleText = "Whenever a player casts a spell, if no colored mana was spent to cast it, counter " +
        "that spell."

    triggeredAbility {
        trigger = Triggers.anyPlayer.casts()
        effect = Effects.If(
            condition = Conditions.CompareAmounts(
                DynamicAmounts.colorsSpentOnTriggeringSpell(),
                ComparisonOperator.EQ,
                0,
            ),
            then = Effects.CounterTriggeringSpell(),
        )
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "242"
        artist = "Colin Boyer"
        flavorText = "\"A mirror does more than reflect reality—it shapes it.\"\n—Niko Aris"
        imageUri = "https://cards.scryfall.io/normal/front/6/f/6f906219-7a6a-427b-93c4-4d958cbd171c.jpg?1783926799"
    }
}

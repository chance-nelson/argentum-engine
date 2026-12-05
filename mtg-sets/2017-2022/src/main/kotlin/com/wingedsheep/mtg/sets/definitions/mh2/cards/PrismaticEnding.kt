package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.conditions.ComparisonOperator
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Prismatic Ending — Modern Horizons 2 #25 (canonical printing)
 * {X}{W} · Sorcery
 *
 * Converge — Exile target nonland permanent if its mana value is less than or equal to the
 * number of colors of mana spent to cast this spell.
 *
 * Two existing atoms in the order the rules want them. [DynamicAmounts.colorsOfManaSpent] is the
 * converge read (`PainfulTruths`, `BrilliantSpectrum`): the distinct colors among the mana actually
 * spent, X folded in by the solver, colorless excluded (CR 105.1), zero for a copy or a free cast.
 * The gate is `QuagFeast`'s [Conditions.CompareAmounts] between [DynamicAmounts.manaValueOf] the
 * target and that count.
 *
 * The gate is an effect, not a target filter, because that is what the card is: "if its mana value
 * is…" sits in the effect sentence, so the check happens as the spell resolves and the permanent only
 * has to be a legal target at all (its own ruling: "The mana value is not a targeting condition. It
 * is checked only as the spell resolves"). A creature that grows in response, or a land that becomes
 * a creature, therefore escapes; a filter would have locked the number in at target time.
 */
val PrismaticEnding = card("Prismatic Ending") {
    manaCost = "{X}{W}"
    colorIdentity = "W"
    typeLine = "Sorcery"
    oracleText = "Converge — Exile target nonland permanent if its mana value is less than or equal " +
        "to the number of colors of mana spent to cast this spell."

    spell {
        val permanent = target(TargetFilter.NonlandPermanent)
        effect = Effects.If(
            condition = Conditions.CompareAmounts(
                left = DynamicAmounts.manaValueOf(permanent),
                operator = ComparisonOperator.LTE,
                right = DynamicAmounts.colorsOfManaSpent(),
            ),
            then = Effects.Exile(permanent),
        )
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "25"
        artist = "John Stanko"
        flavorText = "Right before his demise, he experienced a shattering revelation."
        imageUri = "https://cards.scryfall.io/normal/front/8/2/825969b9-3c70-4fca-8cab-696e9ca7cdb2.jpg?1783926888"
        ruling("2021-06-18", "The maximum number of colors of mana you can spend to cast a spell is five. Colorless is not a color. Note that the cost of a spell with converge may limit how many colors of mana you can spend.")
        ruling("2021-06-18", "If there are any alternative or additional costs to cast a spell with a converge ability, the colors of mana spent to pay those costs will count.")
        ruling("2021-06-18", "If you cast a spell with converge without spending any mana to cast it (perhaps because an effect allowed you to cast it without paying its mana cost), then the number of colors spent to cast it will be zero.")
        ruling("2021-06-18", "The mana value is not a targeting condition. It is checked only as the spell resolves.")
    }
}

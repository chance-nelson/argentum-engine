package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.core.ManaCost
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.CostZone
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.KeywordAbility
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Solitude — Modern Horizons 2 #32 (canonical printing)
 * {3}{W}{W} · Creature — Elemental Incarnation · 3 / 2
 *
 * Flash
 * Lifelink
 * When this creature enters, exile up to one other target creature. That creature's controller
 * gains life equal to its power.
 * Evoke—Exile a white card from your hand.
 *
 * Flash and lifelink are [Keyword.FLASH] and [Keyword.LIFELINK]. The removal half is
 * `LuminatePrimordial`'s grammar narrowed to one target: [TargetFilter.Creature] with
 * [otherThanTriggeringEntity] ("other" — Solitude may not be its own target) and `optional = true`
 * ("up to one"), then life to the target's controller ([EffectTarget.TargetController]) equal to
 * [DynamicAmounts.powerOf] that target. The life effect is listed *before* the exile and so reads
 * power while the creature is still on the battlefield; that ordering is what makes it right for a
 * creature whose power comes from a defining characteristic or an enters trigger, and it is the same
 * order `SwordsToPlowshares` and `LuminatePrimordial` use.
 *
 * The evoke cost is [Endurance]'s non-mana form: [ManaCost.ZERO] plus
 * [Costs.additional.ExileCards] of a white card from hand, paid like Force of Will's pitch.
 */
val Solitude = card("Solitude") {
    manaCost = "{3}{W}{W}"
    colorIdentity = "W"
    typeLine = "Creature — Elemental Incarnation"
    power = 3
    toughness = 2
    oracleText = "Flash\nLifelink\nWhen this creature enters, exile up to one other target creature. " +
        "That creature's controller gains life equal to its power.\n" +
        "Evoke—Exile a white card from your hand."

    keywords(Keyword.FLASH, Keyword.LIFELINK)
    keywordAbility(
        KeywordAbility.Evoke(
            cost = ManaCost.ZERO,
            additionalCost = Costs.additional.ExileCards(
                count = 1,
                filter = GameObjectFilter.Any.withColor(Color.WHITE),
                fromZone = CostZone.HAND,
            ),
        )
    )

    triggeredAbility {
        trigger = Triggers.self.enters()
        target(TargetFilter.Creature.otherThanTriggeringEntity(), optional = true)
        effect = Effects.ForEachTarget(
            Effects.GainLife(
                DynamicAmounts.powerOf(EffectTarget.ContextTarget(0)),
                EffectTarget.TargetController,
            ),
            Effects.Exile(EffectTarget.ContextTarget(0)),
        )
    }

    metadata {
        rarity = Rarity.MYTHIC
        collectorNumber = "32"
        artist = "Evan Shipard"
        imageUri = "https://cards.scryfall.io/normal/front/4/7/47a6234f-309f-4e03-9263-66da48b57153.jpg?1783926885"
        ruling("2021-06-18", "To determine the total cost of a spell, start with the mana cost or alternative cost you're paying (such as an evoke cost), add any cost increases, then apply any cost reductions. The mana value of the spell is determined by only its mana cost, no matter what the total cost to cast that spell was.")
        ruling("2021-06-18", "If you pay the evoke cost, you can have the creature's own triggered ability resolve before the evoke triggered ability. You can cast spells after that ability resolves but before you have to sacrifice the creature.")
    }
}

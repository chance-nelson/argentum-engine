package com.wingedsheep.mtg.sets.definitions.dst.cards

import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.dsl.namedFromVariable
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.effects.CardSource
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Echoing Truth — Darksteel #21 (canonical / earliest real printing, 2004)
 * {1}{U} · Instant
 *
 * Return target nonland permanent and all other permanents with the same name as that permanent
 * to their owners' hands.
 *
 * Detention Sphere's same-name sweep with the exile replaced by a bounce: the target leaves through
 * its own handle and [CardSource.BattlefieldMatching] with `excludeChosenTargets = true` collects
 * every other permanent of the captured name, any controller's, lands-included by name only if the
 * target itself was a name the target-share could match — the target filter keeps nonlands.
 */
val EchoingTruth = card("Echoing Truth") {
    manaCost = "{1}{U}"
    colorIdentity = "U"
    typeLine = "Instant"
    oracleText = "Return target nonland permanent and all other permanents with the same name as " +
        "that permanent to their owners' hands."

    spell {
        val permanent = target(TargetFilter.NonlandPermanent)
        effect = Effects.Pipeline {
            val chosen = gather(CardSource.ChosenTargets)
            val chosenName = storeCardName(chosen)
            val sameNamed = gather(
                CardSource.BattlefieldMatching(
                    filter = GameObjectFilter.Permanent.namedFromVariable(chosenName),
                    excludeChosenTargets = true,
                )
            )
            run(Effects.ReturnToHand(permanent))
            run(
                Effects.ForEachInCollection(
                    sameNamed,
                    Effects.ReturnToHand(EffectTarget.IterationEntity)
                )
            )
        }
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "21"
        artist = "Greg Staples"
        imageUri = "https://cards.scryfall.io/normal/front/4/a/4aefedd7-1bf5-4148-9084-d7d8f1138140.jpg?1783944450"
    }
}

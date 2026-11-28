package com.wingedsheep.mtg.sets.definitions.zen.cards

import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Vampire Lacerator — Zendikar #115 (canonical / earliest real printing, 2009)
 * {B} · Creature — Vampire Warrior · 2/2
 *
 * At the beginning of your upkeep, you lose 1 life unless an opponent has 10 or less life.
 *
 * The upkeep toll is an upkeep trigger with [Effects.If] inverted: the loss is the default branch and
 * the escape hatch is [Conditions.AnOpponentLifeAtMost]. That makes the card self-limiting in a fast
 * mirror — it stops draining you exactly when the life total it feeds on is already low.
 */
val VampireLacerator = card("Vampire Lacerator") {
    manaCost = "{B}"
    colorIdentity = "B"
    typeLine = "Creature — Vampire Warrior"
    power = 2
    toughness = 2
    oracleText = "At the beginning of your upkeep, you lose 1 life unless an opponent has 10 or less life."

    triggeredAbility {
        trigger = Triggers.you.beginningOf(Step.UPKEEP)
        effect = Effects.If(
            condition = Conditions.AnOpponentLifeAtMost(10),
            then = Effects.Nothing,
            otherwise = Effects.LoseLife(1, EffectTarget.Controller),
        )
        description = "Lose 1 life unless an opponent has 10 or less life"
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "115"
        artist = "Steve Argyle"
        imageUri = "https://cards.scryfall.io/normal/front/1/1/114eca6c-76de-4b87-8174-78e2d17ad0e3.jpg?1783942148"
    }
}

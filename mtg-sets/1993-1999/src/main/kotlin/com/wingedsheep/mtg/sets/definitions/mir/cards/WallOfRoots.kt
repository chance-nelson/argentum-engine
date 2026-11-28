package com.wingedsheep.mtg.sets.definitions.mir.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.CounterType
import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.ActivationRestriction
import com.wingedsheep.sdk.scripting.TimingRule

/**
 * Wall of Roots — Mirage #253 (canonical / earliest real printing, 1996)
 * {1}{G} · Creature — Plant Wall · 0/5
 *
 * Defender
 * Put a -0/-1 counter on this creature: Add {G}. Activate only once each turn.
 *
 * The counter is the activation cost ([Costs.PutCounterOnSelf]), not part of the effect, so it is
 * already on the Wall when the mana is produced and the ability pays for itself while it shrinks.
 * "Activate only once each turn" is a plain [ActivationRestriction.OncePerTurn]; the ability stays a
 * mana ability ([TimingRule.ManaAbility]) because a restriction on when it may be activated does not
 * take it out of the mana-ability class.
 */
val WallOfRoots = card("Wall of Roots") {
    manaCost = "{1}{G}"
    colorIdentity = "G"
    typeLine = "Creature — Plant Wall"
    power = 0
    toughness = 5
    oracleText = "Defender\n" +
        "Put a -0/-1 counter on this creature: Add {G}. Activate only once each turn."

    keywords(Keyword.DEFENDER)

    activatedAbility {
        cost = Costs.PutCounterOnSelf(CounterType.MINUS_ZERO_MINUS_ONE)
        effect = Effects.AddMana(Color.GREEN)
        manaAbility = true
        timing = TimingRule.ManaAbility
        restrictions = listOf(ActivationRestriction.OncePerTurn)
        description = "Put a -0/-1 counter on this creature: Add {G}. Activate only once each turn."
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "253"
        artist = "John Matson"
        imageUri = "https://cards.scryfall.io/normal/front/a/e/aeb151d2-c313-44d2-972e-33487f070c23.jpg?1783947057"
        ruling(
            "2004-10-04",
            "Wall of Roots' mana ability is a mana ability, so it can't be countered and no player " +
                "gets priority while it's resolving."
        )
    }
}

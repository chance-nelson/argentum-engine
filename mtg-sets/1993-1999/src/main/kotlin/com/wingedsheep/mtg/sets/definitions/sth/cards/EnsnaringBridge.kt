package com.wingedsheep.mtg.sets.definitions.sth.cards

import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.CantAttack
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.conditions.ComparisonOperator
import com.wingedsheep.sdk.scripting.filters.unified.GroupFilter
import com.wingedsheep.sdk.scripting.values.CardNumericProperty

/**
 * Ensnaring Bridge — Stronghold #133 (canonical / earliest real printing, 1998)
 * {3} · Artifact
 *
 * Creatures with power greater than the number of cards in your hand can't attack.
 *
 * The hand size is the *Bridge controller's* — CR 109.5 binds "your" in a static ability to the
 * controller of its source — so one empty-handed player locks down big creatures on both sides.
 * [DynamicAmounts.cardsInYourHand] reads that hand, and
 * [GameObjectFilter.compareNumericProperty] compares live power against it, so the check follows a
 * shape-shifter rather than snapshotting power. Per the 2020-08-07 ruling the comparison only runs
 * as attackers are declared; [CantAttack] is exactly that declaration-time gate, so an attacker
 * already announced stays in combat when the hand refill changes the number.
 */
val EnsnaringBridge = card("Ensnaring Bridge") {
    manaCost = "{3}"
    colorIdentity = ""
    typeLine = "Artifact"
    oracleText = "Creatures with power greater than the number of cards in your hand can't attack."

    staticAbility {
        ability = CantAttack(
            GroupFilter(
                GameObjectFilter.Creature.compareNumericProperty(
                    CardNumericProperty.POWER,
                    ComparisonOperator.GT,
                    DynamicAmounts.cardsInYourHand(),
                )
            )
        )
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "133"
        artist = "Pete Venters"
        imageUri = "https://cards.scryfall.io/normal/front/2/7/27d838a1-2739-45f7-a856-6202334fa76a.jpg?1783946540"
        ruling(
            "2020-08-07",
            "Ensnaring Bridge's effect checks the number of cards in your hand only while a player " +
                "(including you) is declaring attackers. Once a creature has legally attacked, changing " +
                "its power or the number of cards in your hand won't remove it from combat."
        )
    }
}

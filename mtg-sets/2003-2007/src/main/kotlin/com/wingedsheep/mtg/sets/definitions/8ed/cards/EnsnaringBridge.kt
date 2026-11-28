package com.wingedsheep.mtg.sets.definitions.`8ed`.cards

import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.CantAttack
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.conditions.ComparisonOperator
import com.wingedsheep.sdk.scripting.filters.unified.GroupFilter
import com.wingedsheep.sdk.scripting.values.CardNumericProperty

/**
 * Ensnaring Bridge — Eighth Edition #300 (earliest real printing this repository scaffolds; the
 * card's canonical Stronghold printing is not scaffolded)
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
        collectorNumber = "300"
        artist = "Ron Spencer"
        imageUri = "https://cards.scryfall.io/normal/front/d/f/df5dcf3e-9556-4e1e-929b-eff38abc989c.jpg?1783944636"
        ruling(
            "2020-08-07",
            "Ensnaring Bridge's effect checks the number of cards in your hand only while a player " +
                "(including you) is declaring attackers. Once a creature has legally attacked, changing " +
                "its power or the number of cards in your hand won't remove it from combat."
        )
    }
}

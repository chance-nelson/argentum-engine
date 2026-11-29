package com.wingedsheep.mtg.sets.definitions.wwk.cards

import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Targets
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.conditions.ComparisonOperator
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter
import com.wingedsheep.sdk.scripting.references.Player
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Searing Blaze
 * {R}{R}
 * Instant
 * Searing Blaze deals 1 damage to target player or planeswalker and 1 damage to target creature
 * that player or that planeswalker's controller controls.
 * Landfall — If you had a land enter the battlefield under your control this turn, Searing Blaze
 * deals 3 damage to that player or planeswalker and 3 damage to that creature instead.
 *
 * Three existing pieces, in the shape their own ancestors set. The target pair is Chandra,
 * Pyromaster's +1 and Ravager of the Fells': the second target is constrained by the first, so
 * its filter names the player just chosen — `targetPlayerControls(recipient)` when that target is
 * a player, `targetPlayerControls(EffectTarget.TargetController)` when it is a planeswalker and
 * the relevant player is that planeswalker's controller. Unlike Chandra's, this second target is
 * not "up to one" — the spell requires both, so nothing is optional.
 *
 * The landfall clause is Groundswell's, printed in this same set: not a trigger and not a
 * replacement, but a past-event read of the `LANDS_ENTERED_UNDER_CONTROL` turn tracker taken as
 * the spell resolves. Groundswell switches between two complete effects with an if/otherwise; here
 * both branches are the same two damage events with different numbers, so the conditional sits
 * inside the amount instead — one [DynamicAmounts.conditional] read, used by both. That is not a
 * shortcut: the card raises both numbers together or neither, so one read shared by both is the
 * only behaviour that matches the text.
 *
 * The land that lights the bonus need not still be on the battlefield, still be yours, or still be
 * a land when this resolves (Groundswell's ruling). A land played after this is cast but before it
 * resolves does count, for the same reason.
 */
val SearingBlaze = card("Searing Blaze") {
    manaCost = "{R}{R}"
    colorIdentity = "R"
    typeLine = "Instant"
    oracleText = "Searing Blaze deals 1 damage to target player or planeswalker and 1 damage to " +
        "target creature that player or that planeswalker's controller controls.\n" +
        "Landfall — If you had a land enter the battlefield under your control this turn, Searing " +
        "Blaze deals 3 damage to that player or planeswalker and 3 damage to that creature instead."

    spell {
        val recipient = target(Targets.PlayerOrPlaneswalker)
        val creature = target(
            TargetFilter(
                GameObjectFilter.Creature.targetPlayerControls(recipient) or
                    GameObjectFilter.Creature.targetPlayerControls(EffectTarget.TargetController)
            )
        )
        val blaze = DynamicAmounts.conditional(
            Conditions.CompareAmounts(
                DynamicAmounts.landsEnteredUnderControlThisTurn(Player.You),
                ComparisonOperator.GTE,
                1,
            ),
            3,
            1,
        )
        effect = Effects.DealDamage(blaze, recipient) then Effects.DealDamage(blaze, creature)
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "90"
        artist = "James Paick"
        flavorText = "\"The goblins call it 'second breakfast' — they eat it after the first one is already on fire.\""
        imageUri = "https://cards.scryfall.io/normal/front/3/0/301f13dd-39b8-4a93-9c05-3dc4fa1f1c75.jpg?1783942047"
    }
}

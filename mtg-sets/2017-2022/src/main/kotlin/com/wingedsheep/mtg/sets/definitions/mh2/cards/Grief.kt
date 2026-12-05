package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.core.ManaCost
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Targets
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.CostZone
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.KeywordAbility
import com.wingedsheep.sdk.scripting.effects.CardSource
import com.wingedsheep.sdk.scripting.effects.Chooser
import com.wingedsheep.sdk.scripting.predicates.CardPredicate

/**
 * Grief — Modern Horizons 2 #87 (canonical printing)
 * {2}{B}{B} · Creature — Elemental Incarnation · 3 / 2
 *
 * Menace
 * When this creature enters, target opponent reveals their hand. You choose a nonland card from
 * it. That player discards that card.
 * Evoke—Exile a black card from your hand.
 *
 * Three already-modelled shapes on one card. Menace is [Keyword.MENACE]. The hand attack is
 * `Addle`'s pipeline on an enters trigger instead of a spell: reveal, gather the hand, choose one
 * card with [Chooser.Controller] — "You choose", so the choice is the ability's controller's, not
 * the hand owner's — then discard what was chosen. The nonland filter is
 * [CardPredicate.Not] over [CardPredicate.IsLand], which is the oracle's "nonland card" including
 * lands that are also something else, so an animated land is safe.
 *
 * The evoke cost is wholly non-mana, [Endurance]'s spelling in the same set and the same card type:
 * a [ManaCost.ZERO] mana half plus the exile as evoke's bundled additional cost. Like Endurance,
 * Grief is on the stack while costs are paid and so can never exile itself.
 */
val Grief = card("Grief") {
    manaCost = "{2}{B}{B}"
    colorIdentity = "B"
    typeLine = "Creature — Elemental Incarnation"
    power = 3
    toughness = 2
    oracleText = "Menace\nWhen this creature enters, target opponent reveals their hand. You choose " +
        "a nonland card from it. That player discards that card.\n" +
        "Evoke—Exile a black card from your hand."

    keywords(Keyword.MENACE)
    keywordAbility(
        KeywordAbility.Evoke(
            cost = ManaCost.ZERO,
            additionalCost = Costs.additional.ExileCards(
                count = 1,
                filter = GameObjectFilter.Any.withColor(Color.BLACK),
                fromZone = CostZone.HAND,
            ),
        )
    )

    triggeredAbility {
        trigger = Triggers.self.enters()
        val opponent = target(Targets.Opponent)
        effect = Effects.Pipeline {
            run(Effects.RevealHand(opponent))
            val hand = gather(CardSource.FromZone(Zone.HAND, opponent.asPlayer))
            val toDiscard = chooseExactly(
                1,
                from = hand,
                chooser = Chooser.Controller,
                filter = GameObjectFilter(
                    cardPredicates = listOf(CardPredicate.Not(CardPredicate.IsLand)),
                ),
                prompt = "Choose a nonland card to discard",
                alwaysPrompt = true,
                showAllCards = true
            )
            discard(toDiscard, opponent.asPlayer)
        }
    }

    metadata {
        rarity = Rarity.MYTHIC
        collectorNumber = "87"
        artist = "Nicholas Gregory"
        imageUri = "https://cards.scryfall.io/normal/front/e/6/e6befbc4-1320-4f26-bd9f-b1814fedda10.jpg?1783926861"
        ruling("2021-06-18", "To determine the total cost of a spell, start with the mana cost or alternative cost you're paying (such as an evoke cost), add any cost increases, then apply any cost reductions. The mana value of the spell is determined by only its mana cost, no matter what the total cost to cast that spell was.")
        ruling("2021-06-18", "If you pay the evoke cost, you can have the creature's own triggered ability resolve before the evoke triggered ability. You can cast spells after that ability resolves but before you have to sacrifice the creature.")
    }
}

package com.wingedsheep.mtg.sets.definitions.roe.cards

import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Targets
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.effects.CardDestination
import com.wingedsheep.sdk.scripting.effects.CardSource
import com.wingedsheep.sdk.scripting.effects.Chooser
import com.wingedsheep.sdk.scripting.effects.ZonePlacement

/**
 * Perish the Thought — Rise of the Eldrazi #123 (canonical / earliest real printing, 2010)
 * {2}{B} · Sorcery
 *
 * Target opponent reveals their hand. You choose a card from it.
 * That player shuffles that card into their library.
 *
 * Duress's hand-peek pipeline with the discard replaced by a move to the owner's library at
 * [ZonePlacement.Shuffled], so the chosen card is lost without touching the graveyard and without
 * triggering discard or death effects. Any card qualifies, which makes the answer unconditioned: it
 * works on the five-drop and on the land alike.
 */
val PerishTheThought = card("Perish the Thought") {
    manaCost = "{2}{B}"
    colorIdentity = "B"
    typeLine = "Sorcery"
    oracleText = "Target opponent reveals their hand. You choose a card from it. " +
        "That player shuffles that card into their library."

    spell {
        val opponent = target(Targets.Opponent)
        effect = Effects.Pipeline {
            run(Effects.RevealHand(opponent))
            val hand = gather(CardSource.FromZone(Zone.HAND, opponent.asPlayer))
            val toRemove = chooseExactly(
                1,
                from = hand,
                chooser = Chooser.Controller,
                prompt = "Choose a card to shuffle into its owner's library",
                alwaysPrompt = true,
                showAllCards = true,
            )
            move(
                toRemove,
                CardDestination.ToZone(Zone.LIBRARY, player = opponent.asPlayer, placement = ZonePlacement.Shuffled),
            )
        }
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "123"
        artist = "Austin Hsu"
        imageUri = "https://cards.scryfall.io/normal/front/4/e/4e1dd413-6e5a-4e36-b1b0-eca39e132e38.jpg?1783941982"
    }
}

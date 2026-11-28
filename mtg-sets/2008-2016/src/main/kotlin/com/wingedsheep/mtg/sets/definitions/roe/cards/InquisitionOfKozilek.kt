package com.wingedsheep.mtg.sets.definitions.roe.cards

import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Targets
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.effects.CardSource
import com.wingedsheep.sdk.scripting.effects.Chooser

/**
 * Inquisition of Kozilek — Rise of the Eldrazi #115 (canonical / earliest real printing, 2010)
 * {B} · Sorcery
 *
 * Target player reveals their hand. You choose a nonland card from it with mana value 3 or less.
 * That player discards that card.
 *
 * Duress's hand-peek pipeline with the free-throwing filter widened to any nonland card up to three
 * mana. The reveal is a real [Effects.RevealHand], because the choice is public information, and the
 * discard goes through the pipeline's discard step so discard triggers see it.
 */
val InquisitionOfKozilek = card("Inquisition of Kozilek") {
    manaCost = "{B}"
    colorIdentity = "B"
    typeLine = "Sorcery"
    oracleText = "Target player reveals their hand. You choose a nonland card from it with mana value " +
        "3 or less. That player discards that card."

    spell {
        val player = target(Targets.Player)
        effect = Effects.Pipeline {
            run(Effects.RevealHand(player))
            val hand = gather(CardSource.FromZone(Zone.HAND, player.asPlayer))
            val toDiscard = chooseExactly(
                1,
                from = hand,
                chooser = Chooser.Controller,
                filter = GameObjectFilter.Nonland.manaValueAtMost(3),
                prompt = "Choose a nonland card with mana value 3 or less to discard",
                alwaysPrompt = true,
                showAllCards = true,
            )
            discard(toDiscard, player.asPlayer)
        }
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "115"
        artist = "Tomasz Jedruszek"
        imageUri = "https://cards.scryfall.io/normal/front/6/a/6a3ff5c3-0fdb-4d54-b4e5-ce7bad9953f0.jpg?1783941984"
    }
}

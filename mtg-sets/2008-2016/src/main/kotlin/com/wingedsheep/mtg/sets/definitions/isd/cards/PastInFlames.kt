package com.wingedsheep.mtg.sets.definitions.isd.cards

import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.KeywordAbility
import com.wingedsheep.sdk.scripting.effects.CardSource
import com.wingedsheep.sdk.scripting.references.Player
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Past in Flames
 * {3}{R}
 * Sorcery
 * Each instant and sorcery card in your graveyard gains flashback until end of turn. The flashback
 * cost is equal to its mana cost.
 * Flashback {4}{R}
 *
 * Will of the Jeskai's second mode is this card's main effect word for word, down to the gather of
 * the instant and sorcery cards in your graveyard as it resolves and the one
 * [Effects.GrantFlashback] per gathered card, and it settles the part the text leaves unsaid: with
 * no [KeywordAbility.flashback] cost argument the granted cost is read from **each card's own** mana
 * cost, so a Brainstorm in the graveyard flashes back for its cost and a Lightning Bolt for its.
 * That per-card read is the whole card — one shared cost would make it a different spell — so the
 * scenario test names two cards with different costs rather than checking that "a" card can be cast.
 *
 * The card's own flashback is the ordinary keyword grant: Past in Flames can flash back for {4}{R}
 * and re-runs the same grant, which is why the stack of them is a real play. Both halves live to the
 * end of the turn only, so a card left uncast in the graveyard loses the ability at cleanup
 * (ruling), and the grant is on the card, not on the spell — an instant or sorcery that goes to the
 * graveyard later this turn was not gathered and does not gain it.
 */
val PastInFlames = card("Past in Flames") {
    manaCost = "{3}{R}"
    colorIdentity = "R"
    typeLine = "Sorcery"
    oracleText = "Each instant and sorcery card in your graveyard gains flashback until end of turn. " +
        "The flashback cost is equal to its mana cost.\n" +
        "Flashback {4}{R} (You may cast this card from your graveyard for its flashback cost. Then " +
        "exile it.)"

    keywordAbility(KeywordAbility.flashback("{4}{R}"))

    spell {
        effect = Effects.Pipeline {
            val spells = gather(
                CardSource.FromZone(Zone.GRAVEYARD, Player.You, GameObjectFilter.InstantOrSorcery)
            )
            run(Effects.ForEachInCollection(spells, Effects.GrantFlashback(EffectTarget.IterationEntity)))
        }
    }

    metadata {
        rarity = Rarity.MYTHIC
        collectorNumber = "155"
        artist = "Anthony Jones"
        imageUri = "https://cards.scryfall.io/normal/front/2/3/23af6033-4930-48e4-821d-14cbbe1754b4.jpg?1783940931"
    }
}

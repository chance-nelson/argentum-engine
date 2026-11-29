package com.wingedsheep.mtg.sets.definitions.zen.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.effects.CardSource
import com.wingedsheep.sdk.scripting.references.Player

/**
 * Goblin Guide
 * {R}
 * Creature — Goblin Scout
 * 2/2
 * Haste
 * Whenever this creature attacks, defending player reveals the top card of their library. If it's a
 * land card, that player puts it into their hand.
 *
 * Feral Deceiver's second ability is the same read — a non-destructive pipeline gather of the top
 * card with `revealed = true`, so the card is shown to every player without ever leaving the
 * library, and the branch is a [GameObjectFilter.Land] test on what was revealed. Coiling Oracle
 * supplies the split that follows a reveal: [filterSplit] keeps the match in one slot and the rest
 * in another, and only the match moves.
 *
 * The rest is the only thing that differs, and it is the whole point of the card. Nothing is done
 * to a non-land: it stays on top, revealed and then unrevealed as the ability ends, because the
 * text asks for a reveal rather than a mill. The land goes to **its own player's** hand —
 * `Player.DefendingPlayer` on both the gather and the hand — so a trampled-over opponent digests
 * their own topdeck, and the attacker never touches their library. With the library empty the
 * reveal finds nothing, the filter matches nothing, and the ability does nothing.
 */
val GoblinGuide = card("Goblin Guide") {
    manaCost = "{R}"
    colorIdentity = "R"
    typeLine = "Creature — Goblin Scout"
    power = 2
    toughness = 2
    oracleText = "Haste\n" +
        "Whenever this creature attacks, defending player reveals the top card of their library. " +
        "If it's a land card, that player puts it into their hand."

    keywords(Keyword.HASTE)

    triggeredAbility {
        trigger = Triggers.self.attacks()
        effect = Effects.Pipeline {
            val revealed = gather(CardSource.TopOfLibrary(1, Player.DefendingPlayer), revealed = true)
            val (lands, notLands) = filterSplit(revealed, GameObjectFilter.Land)
            toHand(lands, player = Player.DefendingPlayer, revealed = true)
        }
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "126"
        artist = "Warren Mahy"
        flavorText = "\"I've been all over this world. I even remember some of those places.\""
        imageUri = "https://cards.scryfall.io/normal/front/b/2/b2e2a777-0705-4a37-937d-c6e020ebc0f0.jpg?1783942145"
    }
}

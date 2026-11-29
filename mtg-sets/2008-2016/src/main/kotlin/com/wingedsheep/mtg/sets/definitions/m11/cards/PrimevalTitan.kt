package com.wingedsheep.mtg.sets.definitions.m11.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.dsl.Patterns
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.effects.SearchDestination

/**
 * Primeval Titan
 * {4}{G}{G}
 * Creature — Giant
 * 6/6
 * Trample
 * Whenever this creature enters or attacks, you may search your library for up to two land cards,
 * put them onto the battlefield tapped, then shuffle.
 *
 * Its own M11 cycle already ships: Sun Titan is the shape for "enters **or** attacks" (not one
 * trigger event but two triggered abilities sharing one effect, each declared separately), and
 * Titania's Command's second mode is this card's effect clause for word for word, down to
 * `entersTapped = true` and `shuffleAfter = true`. Landcarts and Fetch lands taught the engine
 * that a land put onto the battlefield by an effect enters tapped only when the text says so —
 * here it says so, and the card has no way to put one in untapped at all.
 *
 * What the templating does not say: you may search for one land, or none. "Up to two" is one
 * `choose` with a maximum, not two choices, so an empty library or a hand that wants no more
 * lands costs no interaction and no card. The shuffle follows whether or not you found anything,
 * because the search was made.
 */
val PrimevalTitan = card("Primeval Titan") {
    manaCost = "{4}{G}{G}"
    colorIdentity = "G"
    typeLine = "Creature — Giant"
    power = 6
    toughness = 6
    oracleText = "Trample\n" +
        "Whenever this creature enters or attacks, you may search your library for up to two land " +
        "cards, put them onto the battlefield tapped, then shuffle."

    keywords(Keyword.TRAMPLE)

    val search = "Search your library for up to two land cards, put them onto the battlefield " +
        "tapped, then shuffle"

    triggeredAbility {
        trigger = Triggers.self.enters()
        effect = Patterns.Library.searchLibrary(
            filter = GameObjectFilter.Land,
            count = 2,
            destination = SearchDestination.BATTLEFIELD,
            entersTapped = true,
            shuffleAfter = true,
        )
        optional = true
        description = "Whenever this creature enters, you may $search."
    }

    triggeredAbility {
        trigger = Triggers.self.attacks()
        effect = Patterns.Library.searchLibrary(
            filter = GameObjectFilter.Land,
            count = 2,
            destination = SearchDestination.BATTLEFIELD,
            entersTapped = true,
            shuffleAfter = true,
        )
        optional = true
        description = "Whenever this creature attacks, you may $search."
    }

    metadata {
        rarity = Rarity.MYTHIC
        collectorNumber = "192"
        artist = "Aleksi Briclot"
        flavorText = "It never ceases to amaze me: the natural world really is quite dead."
        imageUri = "https://cards.scryfall.io/normal/front/f/e/feee9327-b937-46ba-a2aa-6c015ab6cdd5.jpg?1783941794"
    }
}

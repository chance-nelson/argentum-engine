package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.core.CardType
import com.wingedsheep.sdk.core.ManaCost
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.KeywordAbility

/**
 * Sojourner's Companion — Modern Horizons 2 #235 (canonical printing)
 * {7} · Artifact Creature — Salamander · 4 / 4
 *
 * Affinity for artifacts
 * Artifact landcycling {2} ({2}, Discard this card: Search your library for an artifact land card,
 * reveal it, put it into your hand, then shuffle.)
 *
 * Both halves are existing vocabulary. Affinity for a card type is
 * [KeywordAbility.Affinity] over [CardType.ARTIFACT] — the [com.wingedsheep.sdk.scripting.KeywordAbility.Affinity]
 * the Mirrodin cards print, so the cost drop is a real cost reduction at cast time, not a text note.
 *
 * "Artifact landcycling" is the [KeywordAbility.Cycling] that the typed-cycling factories build,
 * written out because no factory fits: [com.wingedsheep.sdk.scripting.KeywordAbility.typecycling]
 * searches by subtype ("Islandcycling"), and
 * [com.wingedsheep.sdk.scripting.KeywordAbility.basicLandcycling] is narrowed to *basic* lands. This
 * one searches by card type, so the filter is [GameObjectFilter.Artifact] and'd with
 * [GameObjectFilter.Land] — both conditions must hold, which is the oracle's "artifact land card"
 * and not the union. [KeywordAbility.Cycling.displayPrefix] carries the printed label.
 */
val SojournersCompanion = card("Sojourner's Companion") {
    manaCost = "{7}"
    colorIdentity = ""
    typeLine = "Artifact Creature — Salamander"
    power = 4
    toughness = 4
    oracleText = "Affinity for artifacts (This spell costs {1} less to cast for each artifact you " +
        "control.)\nArtifact landcycling {2} ({2}, Discard this card: Search your library for an " +
        "artifact land card, reveal it, put it into your hand, then shuffle.)"

    keywordAbility(KeywordAbility.Affinity(CardType.ARTIFACT))

    keywordAbility(
        KeywordAbility.Cycling(
            cost = ManaCost.parse("{2}"),
            searchFilter = GameObjectFilter.Artifact and GameObjectFilter.Land,
            displayPrefix = "Artifact landcycling",
        )
    )

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "235"
        artist = "Lius Lasahido"
        flavorText = "Before Phyrexia's corruption, many of Mirrodin's creatures were more curious " +
            "than cruel."
        imageUri = "https://cards.scryfall.io/normal/front/8/c/8c6af084-eee7-4259-a58b-a866e0cf171b.jpg?1783926801"
    }
}

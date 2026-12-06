package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.EventPattern
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.KeywordAbility
import com.wingedsheep.sdk.scripting.ProtectionScope
import com.wingedsheep.sdk.scripting.RedirectZoneChange
import com.wingedsheep.sdk.scripting.effects.CardSource
import com.wingedsheep.sdk.scripting.predicates.CardPredicate
import com.wingedsheep.sdk.scripting.references.Player

/**
 * Sanctifier en-Vec — Modern Horizons 2 #27 (canonical printing)
 * {W}{W} · Creature — Human Cleric · 2/2
 *
 * Three clauses, all keyed to the same quality — black or red — read at three different moments:
 * - the printed [KeywordAbility.Protection] over [ProtectionScope.Colors], the engine-projected
 *   quality (damage, enchant/equip, blocking, targeting — CR 702.16);
 * - the enters trigger, Rest in Peace's Gather → Move pipeline over every player's graveyard,
 *   narrowed by the card predicate pair below instead of [GameObjectFilter.Any];
 * - the reusable [RedirectZoneChange] graveyard → exile replacement (Leyline of the Void's shape)
 *   with the same narrowed filter, so a black or red permanent, spell or card *anywhere* is
 *   exiled instead of put into a graveyard.
 *
 * "Black or red" is the [CardPredicate.HasColor] pair joined with [GameObjectFilter.or]: one
 * branch per color, matched against whatever the object is as it stands — the projected colors
 * for a permanent on the battlefield (a color indicator counts), the base card elsewhere.
 */

/** Black or red, wherever the object is — the quality every clause of the card reads. */
private val blackOrRed: GameObjectFilter =
    GameObjectFilter.Any.withCardPredicate(CardPredicate.HasColor(Color.BLACK))
        .or(GameObjectFilter.Any.withCardPredicate(CardPredicate.HasColor(Color.RED)))

val SanctifierEnVec = card("Sanctifier en-Vec") {
    manaCost = "{W}{W}"
    colorIdentity = "W"
    typeLine = "Creature — Human Cleric"
    power = 2
    toughness = 2
    oracleText = "Protection from black and from red\n" +
        "When this creature enters, exile all cards that are black or red from all graveyards.\n" +
        "If a black or red permanent, spell, or card not on the battlefield would be put into a graveyard, exile it instead."

    keywordAbility(KeywordAbility.Protection(ProtectionScope.Colors(setOf(Color.BLACK, Color.RED))))

    // "When this creature enters, exile all black and red cards from all graveyards."
    triggeredAbility {
        trigger = Triggers.self.enters()
        effect = Effects.Pipeline {
            val blackOrRedInGraveyards = gather(
                CardSource.FromZone(
                    zone = Zone.GRAVEYARD,
                    player = Player.Each,
                    filter = blackOrRed,
                )
            )
            exile(blackOrRedInGraveyards)
        }
    }

    // "If a black or red permanent, spell, or card not on the battlefield would be put into a
    // graveyard, exile it instead." — from anywhere, every player's.
    replacementEffect(
        RedirectZoneChange(
            newDestination = Zone.EXILE,
            appliesTo = EventPattern.ZoneChangeEvent(
                filter = blackOrRed,
                to = Zone.GRAVEYARD,
            ),
        )
    )

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "27"
        artist = "Michael C. Hayes"
        imageUri = "https://cards.scryfall.io/normal/front/f/8/f8c3cca4-23c0-4c14-ab56-51ba011f5974.jpg"
    }
}

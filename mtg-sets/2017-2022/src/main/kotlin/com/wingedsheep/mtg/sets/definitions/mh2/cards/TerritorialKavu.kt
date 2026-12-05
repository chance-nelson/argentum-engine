package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Patterns
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.dsl.mode
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.effects.ModalEffect
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Territorial Kavu
 * {R}{G}
 * Creature — Kavu
 * * / *
 * Domain — Territorial Kavu's power and toughness are each equal to the number of basic land types
 * among lands you control.
 * Whenever this creature attacks, choose one —
 * • Discard a card. If you do, draw a card.
 * • Exile up to one target card from a graveyard.
 *
 * Domain is an ability word (CR 207.2c) with no meaning of its own; the count is
 * [DynamicAmounts.domain] over the lands you control, which is what `MatcaRioters` does with the
 * same star power-and-toughness frame — both halves read the one source, so no literal power or
 * toughness is printed and the number is live in every layer rather than frozen at entry.
 *
 * The attack trigger is a choice of modes, and the choice happens as the ability resolves, so both
 * halves sit inside one [ModalEffect.chooseOne]. The discard mode is [Patterns.Hand.rummage]: it
 * takes a card from your own hand and discards it, then draws, and the draw is skipped when there
 * was nothing to discard, which is what "if you do" requires. The graveyard mode targets a card in
 * any graveyard and is `optional = true` for "up to one".
 */
val TerritorialKavu = card("Territorial Kavu") {
    manaCost = "{R}{G}"
    colorIdentity = "RG"
    typeLine = "Creature — Kavu"
    oracleText = "Domain — Territorial Kavu's power and toughness are each equal to the number of " +
        "basic land types among lands you control.\n" +
        "Whenever this creature attacks, choose one —\n" +
        "• Discard a card. If you do, draw a card.\n" +
        "• Exile up to one target card from a graveyard."

    dynamicStats(DynamicAmounts.domain())

    triggeredAbility {
        trigger = Triggers.self.attacks()
        effect = ModalEffect.chooseOne(
            mode("Discard a card. If you do, draw a card") {
                effect = Patterns.Hand.rummage(1)
            },
            mode("Exile up to one target card from a graveyard") {
                val graveyardCard = target(
                    TargetFilter(GameObjectFilter.Any, zone = Zone.GRAVEYARD),
                    optional = true,
                )
                effect = Effects.Exile(graveyardCard)
            },
        )
        description = "Whenever this creature attacks, choose one — Discard a card. If you do, draw " +
            "a card, or exile up to one target card from a graveyard."
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "216"
        artist = "E. M. Gist"
        imageUri = "https://cards.scryfall.io/normal/front/2/6/2605df98-0b02-4aab-bc36-01e93c693743.jpg?1783926808"
    }
}

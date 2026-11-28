package com.wingedsheep.mtg.sets.definitions.plc.cards

import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Mana Tithe — Planar Chaos #25 (canonical / earliest real printing, 2007)
 * {W} · Instant
 *
 * Counter target spell unless its controller pays {1}.
 *
 * The same [Effects.CounterUnlessPays] shape as Convolute: the spell on the stack is the target and
 * the payer is that spell's controller, so the countering "suffer" half is offered to the opponent.
 */
val ManaTithe = card("Mana Tithe") {
    manaCost = "{W}"
    colorIdentity = "W"
    typeLine = "Instant"
    oracleText = "Counter target spell unless its controller pays {1}."

    spell {
        target(TargetFilter.SpellOnStack)
        effect = Effects.CounterUnlessPays("{1}")
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "25"
        artist = "Martina Pilcerova"
        imageUri = "https://cards.scryfall.io/normal/front/7/d/7d48d622-f397-4f31-b1a5-0c23f60aa71c.jpg?1783943165"
    }
}

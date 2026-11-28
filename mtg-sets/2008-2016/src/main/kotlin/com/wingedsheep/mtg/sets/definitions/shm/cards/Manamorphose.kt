package com.wingedsheep.mtg.sets.definitions.shm.cards

import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity

/**
 * Manamorphose — Shadowmoor #211 (canonical / earliest real printing, 2008)
 * {1}{R/G} · Instant
 *
 * Add two mana in any combination of colors.
 * Draw a card.
 *
 * Terrarion's two-mana-any-combination pool, offered by a one-rotating-card instant. The hybrid
 * symbol in [manaCost] is parsed by the engine, so the card is castable with either color alone, and
 * the two mana are ordinary pool mana — lost as the current step ends, exactly like the printed card.
 */
val Manamorphose = card("Manamorphose") {
    manaCost = "{1}{R/G}"
    colorIdentity = "RG"
    typeLine = "Instant"
    oracleText = "({R/G} can be paid with either {R} or {G}.)\n" +
        "Add two mana in any combination of colors.\n" +
        "Draw a card."

    spell {
        effect = Effects.AddManaInAnyCombination(2) then Effects.DrawCards(1)
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "211"
        artist = "Jeff Miracola"
        imageUri = "https://cards.scryfall.io/normal/front/5/0/50283122-b8c4-4fb3-8eba-6252b72222f4.jpg?1783942721"
    }
}

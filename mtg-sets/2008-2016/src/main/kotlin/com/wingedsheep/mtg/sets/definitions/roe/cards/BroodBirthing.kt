package com.wingedsheep.mtg.sets.definitions.roe.cards

import com.wingedsheep.sdk.core.Subtype
import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter

/**
 * Brood Birthing — Rise of the Eldrazi #138 (canonical / earliest real printing, 2010)
 * {1}{R} · Sorcery
 *
 * If you control an Eldrazi Spawn, create three 0/1 colorless Eldrazi Spawn creature tokens.
 * They have "Sacrifice this token: Add {C}." Otherwise, create one of those tokens.
 *
 * The branch is a plain [Effects.If] on a count of the Spawn tribe the card itself feeds: the same
 * [Conditions.YouControlAtLeast] test the engine uses for tribe thresholds, reading the token's two
 * subtypes. Both branches create predefined Spawns, so the mana sac ability comes with the tokens.
 */
val BroodBirthing = card("Brood Birthing") {
    manaCost = "{1}{R}"
    colorIdentity = "R"
    typeLine = "Sorcery"
    oracleText = "If you control an Eldrazi Spawn, create three 0/1 colorless Eldrazi Spawn creature " +
        "tokens. They have \"Sacrifice this token: Add {C}.\" Otherwise, create one of those tokens."

    spell {
        effect = Effects.If(
            condition = Conditions.YouControlAtLeast(
                1,
                GameObjectFilter.Creature.withSubtype(Subtype.ELDRAZI).withSubtype("Spawn"),
            ),
            then = Effects.CreateEldraziSpawn(3),
            otherwise = Effects.CreateEldraziSpawn(1),
        )
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "138"
        artist = "Anthony Francisco"
        imageUri = "https://cards.scryfall.io/normal/front/0/e/0e44f7ff-1cfa-4bc4-a0f7-9d71ba48a97a.jpg?1783941978"
    }
}

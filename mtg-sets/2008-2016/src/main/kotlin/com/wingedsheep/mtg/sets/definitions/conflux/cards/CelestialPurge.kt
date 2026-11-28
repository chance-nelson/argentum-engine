package com.wingedsheep.mtg.sets.definitions.conflux.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Celestial Purge — Alara Reborn #5 (canonical / earliest real printing, 2009)
 * {1}{W} · Instant
 *
 * Exile target black or red permanent.
 *
 * [withAnyColor] is an OR over colors, which is the printed test — a black-and-red permanent such as a
 * Grixis creature passes on either half. Exile rather than destroy keeps it out of reach of regeneration
 * and destroy-shields.
 */
val CelestialPurge = card("Celestial Purge") {
    manaCost = "{1}{W}"
    colorIdentity = "W"
    typeLine = "Instant"
    oracleText = "Exile target black or red permanent."

    spell {
        val t = target(TargetFilter(GameObjectFilter.Permanent.withAnyColor(Color.BLACK, Color.RED)))
        effect = Effects.Exile(t)
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "5"
        artist = "David Palumbo"
        imageUri = "https://cards.scryfall.io/normal/front/3/1/31c404e8-1241-4675-b259-fbbf1dba15c4.jpg?1783942494"
    }
}

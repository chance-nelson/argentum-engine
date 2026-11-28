package com.wingedsheep.mtg.sets.definitions.nph.cards

import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Mutagenic Growth — New Phyrexia #116 (canonical / earliest real printing, 2011)
 * {G/P} · Instant
 *
 * Target creature gets +2/+2 until end of turn.
 *
 * The phyrexis symbol in [manaCost] is parsed by the engine, so the same instant can be paid with
 * {G} or with 2 life; the body is a plain [Effects.ModifyStats] trick. That payment choice is why the
 * card is a legal kill-spell in a podfiler deck and not merely a pump.
 */
val MutagenicGrowth = card("Mutagenic Growth") {
    manaCost = "{G/P}"
    colorIdentity = "G"
    typeLine = "Instant"
    oracleText = "({G/P} can be paid with either {G} or 2 life.)\n" +
        "Target creature gets +2/+2 until end of turn."

    spell {
        val t = target(TargetFilter.Creature)
        effect = Effects.ModifyStats(2, 2, t)
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "116"
        artist = "Dave Kendall"
        imageUri = "https://cards.scryfall.io/normal/front/a/f/af2d23da-70a1-49ba-91bf-c110cc4bbedc.jpg?1783941300"
    }
}

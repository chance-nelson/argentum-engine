package com.wingedsheep.mtg.sets.definitions.tsp.cards

import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Might of Old Krosa — Time Spiral #204 (canonical / earliest real printing, 2006)
 * {G} · Instant
 *
 * Target creature gets +2/+2 until end of turn. If you cast this spell during your main phase,
 * that creature gets +4/+4 until end of turn instead.
 *
 * The "if you cast this spell during your main phase" clause is read at resolution with
 * [Conditions.IsYourMainPhase], the same reading TailSwipe uses: a spell can't leave the phase it
 * was cast in before it resolves, so the resolution-time phase is the cast-time phase. The bonus is
 * a whole-substitution ("instead"), so exactly one [Effects.ModifyStats] runs.
 */
val MightOfOldKrosa = card("Might of Old Krosa") {
    manaCost = "{G}"
    colorIdentity = "G"
    typeLine = "Instant"
    oracleText = "Target creature gets +2/+2 until end of turn. " +
        "If you cast this spell during your main phase, that creature gets +4/+4 until end of turn instead."

    spell {
        val creature = target(TargetFilter.Creature)
        effect = Effects.If(
            condition = Conditions.IsYourMainPhase,
            then = Effects.ModifyStats(4, 4, creature),
            otherwise = Effects.ModifyStats(2, 2, creature)
        )
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "204"
        artist = "Una Fricker"
        imageUri = "https://cards.scryfall.io/normal/front/7/b/7b7b2c47-2123-45c1-993c-e7a2c9438855.jpg?1783943210"
    }
}

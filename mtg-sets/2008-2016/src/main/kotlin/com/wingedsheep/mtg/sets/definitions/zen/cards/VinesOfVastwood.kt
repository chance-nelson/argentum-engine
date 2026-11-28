package com.wingedsheep.mtg.sets.definitions.zen.cards

import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.KeywordAbility
import com.wingedsheep.sdk.scripting.conditions.WasKicked
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Vines of Vastwood — Zendikar #193 (canonical / earliest real printing, 2009)
 * {G} · Instant
 *
 * Kicker {G}
 * Target creature can't be the target of spells or abilities your opponents control this turn.
 * If this spell was kicked, that creature gets +4/+4 until end of turn.
 *
 * Hexproof is exactly the printed protection — opponents' spells and abilities only — so
 * [Effects.GrantHexproof] carries the first clause and [WasKicked] gates the size bump on the same
 * target. Unkicked it still saves a creature from a counterspell or a bounce.
 */
val VinesOfVastwood = card("Vines of Vastwood") {
    manaCost = "{G}"
    colorIdentity = "G"
    typeLine = "Instant"
    oracleText = "Kicker {G} (You may pay an additional {G} as you cast this spell.)\n" +
        "Target creature can't be the target of spells or abilities your opponents control this turn. " +
        "If this spell was kicked, that creature gets +4/+4 until end of turn."

    keywordAbility(KeywordAbility.kicker("{G}"))

    spell {
        val t = target(TargetFilter.Creature)
        effect = Effects.GrantHexproof(t) then
            Effects.If(condition = WasKicked, then = Effects.ModifyStats(4, 4, t))
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "193"
        artist = "Christopher Moeller"
        imageUri = "https://cards.scryfall.io/normal/front/e/8/e8bd8b10-de86-4bb6-b49f-6ccb5297c81c.jpg?1783942129"
    }
}

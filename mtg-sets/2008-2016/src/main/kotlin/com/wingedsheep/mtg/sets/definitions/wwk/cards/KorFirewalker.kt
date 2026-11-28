package com.wingedsheep.mtg.sets.definitions.wwk.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.KeywordAbility
import com.wingedsheep.sdk.scripting.ProtectionScope

/**
 * Kor Firewalker — Worldwake #11 (canonical / earliest real printing, 2009)
 * {W}{W} · Creature — Kor Soldier · 2/2
 *
 * Protection from red
 * Whenever a player casts a red spell, you may gain 1 life.
 *
 * Hazerider Drake's protection wording, plus the Cycle land's pay-per-red-spell life gain. The trigger
 * watches every player's casts, so the Kor pays its owner back for the opponent's burn as it lands.
 */
val KorFirewalker = card("Kor Firewalker") {
    manaCost = "{W}{W}"
    colorIdentity = "W"
    typeLine = "Creature — Kor Soldier"
    power = 2
    toughness = 2
    oracleText = "Protection from red\n" +
        "Whenever a player casts a red spell, you may gain 1 life."

    keywordAbility(KeywordAbility.Protection(ProtectionScope.Color(Color.RED)))

    triggeredAbility {
        trigger = Triggers.anyPlayer.casts(GameObjectFilter.Any.withColor(Color.RED))
        optional = true
        effect = Effects.GainLife(1)
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "11"
        artist = "Matt Stewart"
        imageUri = "https://cards.scryfall.io/normal/front/b/c/bc3b88ad-9d65-4873-8527-8f420570aad3.jpg?1783942067"
    }
}

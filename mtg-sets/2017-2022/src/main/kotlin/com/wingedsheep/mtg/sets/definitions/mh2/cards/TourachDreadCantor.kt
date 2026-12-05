package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.CounterType
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Patterns
import com.wingedsheep.sdk.dsl.Targets
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.KeywordAbility
import com.wingedsheep.sdk.scripting.ProtectionScope
import com.wingedsheep.sdk.scripting.conditions.WasKicked
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Tourach, Dread Cantor
 * {1}{B}
 * Legendary Creature — Human Cleric
 * 2/1
 * Kicker {B}{B} (You may pay an additional {B}{B} as you cast this spell.)
 * Protection from white
 * Whenever an opponent discards a card, put a +1/+1 counter on Tourach.
 * When Tourach enters, if it was kicked, target opponent discards two cards at random.
 *
 * Kicker is one keyword with two halves, and each half is read at a different time. Declaring it
 * belongs to the cast, so it is a [KeywordAbility.kicker] and the engine records the choice on the
 * spell; [WasKicked] is how an enters trigger reads that record back, exactly as the Invitational
 * Emissaries gate their own enters effect. `VerduranEmissary` is the spelling for both.
 *
 * The counter trigger is a discard event by any opponent — one trigger per discarded card, so a
 * Hymn to Tourach that puts two cards in a graveyard grows him twice. The enters effect discards at
 * random, which is [Patterns.Hand.discardRandom] rather than a chosen discard: it takes cards from
 * the hand with no player choice, so an empty or one-card hand discards only what is there.
 */
val TourachDreadCantor = card("Tourach, Dread Cantor") {
    manaCost = "{1}{B}"
    colorIdentity = "B"
    typeLine = "Legendary Creature — Human Cleric"
    power = 2
    toughness = 1
    oracleText = "Kicker {B}{B} (You may pay an additional {B}{B} as you cast this spell.)\n" +
        "Protection from white\n" +
        "Whenever an opponent discards a card, put a +1/+1 counter on Tourach.\n" +
        "When Tourach enters, if it was kicked, target opponent discards two cards at random."

    keywordAbility(KeywordAbility.kicker("{B}{B}"))
    keywordAbility(KeywordAbility.Protection(ProtectionScope.Colors(setOf(Color.WHITE))))

    triggeredAbility {
        trigger = Triggers.anOpponent.discards()
        effect = Effects.AddCounters(CounterType.PLUS_ONE_PLUS_ONE, 1, EffectTarget.Self)
        description = "Whenever an opponent discards a card, put a +1/+1 counter on Tourach."
    }

    triggeredAbility {
        trigger = Triggers.self.enters()
        interveningIf = WasKicked
        val opponent = target(Targets.Opponent)
        effect = Patterns.Hand.discardRandom(2, opponent)
        description = "When Tourach enters, if it was kicked, target opponent discards two cards " +
            "at random."
    }

    metadata {
        rarity = Rarity.MYTHIC
        collectorNumber = "102"
        artist = "Greg Staples"
        imageUri = "https://cards.scryfall.io/normal/front/f/3/f3526751-0101-4d91-a496-c53cd92326e0.jpg?1783926855"
    }
}

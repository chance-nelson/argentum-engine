package com.wingedsheep.mtg.sets.definitions.eve.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.dsl.Patterns
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Flickerwisp
 * {1}{W}{W}
 * Creature — Elemental
 * 3/1
 * Flying
 * When this creature enters, exile another target permanent. Return that card to the battlefield
 * under its owner's control at the beginning of the next end step.
 *
 * The flicker. Both halves are the plain blink pattern — [Patterns.Exile.exileUntilEndStep] moves
 * the permanent to exile and files the return as a delayed trigger on the end step, which is what
 * "under its owner's control" asks for: the card comes back to whoever owns it, not to whoever
 * controlled it, and it returns as a new object. Skybind is the same pattern aimed at a restricted
 * permanent; here the only restriction is "another", which `otherThanTriggeringEntity()` carries so
 * Flickerwisp cannot blink itself with its own enters trigger.
 */
val Flickerwisp = card("Flickerwisp") {
    manaCost = "{1}{W}{W}"
    colorIdentity = "W"
    typeLine = "Creature — Elemental"
    power = 3
    toughness = 1
    oracleText = "Flying\n" +
        "When this creature enters, exile another target permanent. Return that card to the " +
        "battlefield under its owner's control at the beginning of the next end step."

    keywords(Keyword.FLYING)

    triggeredAbility {
        trigger = Triggers.self.enters()
        val permanent = target(TargetFilter.Permanent.otherThanTriggeringEntity())
        effect = Patterns.Exile.exileUntilEndStep(permanent)
        description = "When this creature enters, exile another target permanent. Return that card " +
            "to the battlefield under its owner's control at the beginning of the next end step."
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "6"
        artist = "Jeremy Enecio"
        imageUri = "https://cards.scryfall.io/normal/front/5/b/5bb3cb5c-8d66-4f5e-a9a9-917e6045f024.jpg?1783942694"
    }
}

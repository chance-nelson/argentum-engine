package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Targets
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity

/**
 * Unholy Heat (Modern Horizons 2 #145)
 * {R}
 * Instant
 * Unholy Heat deals 2 damage to target creature or planeswalker.
 * Delirium — Unholy Heat deals 6 damage instead if there are four or more card types among cards in
 * your graveyard.
 *
 * "6 damage instead" is one damage event whose amount is decided as the spell resolves, not two
 * events or a replacement — nothing has been dealt yet to replace. So the amount is
 * [DynamicAmounts.conditional] over [Conditions.Delirium], read at resolution like every other
 * damage amount on this spell. The target is the ordinary creature-or-planeswalker pair
 * ([Targets.CreatureOrPlaneswalker]).
 */
val UnholyHeat = card("Unholy Heat") {
    manaCost = "{R}"
    colorIdentity = "R"
    typeLine = "Instant"
    oracleText = "Unholy Heat deals 2 damage to target creature or planeswalker.\n" +
        "Delirium — Unholy Heat deals 6 damage instead if there are four or more card types among " +
        "cards in your graveyard."

    spell {
        val victim = target(Targets.CreatureOrPlaneswalker)
        effect = Effects.DealDamage(DynamicAmounts.conditional(Conditions.Delirium(), 6, 2), victim)
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "145"
        artist = "Kari Christensen"
        flavorText = "\"The devils use fire. Why shouldn't we?\""
        imageUri = "https://cards.scryfall.io/normal/front/2/b/2b73d294-6ab1-4051-9b0f-d8e335d37674.jpg?1783926838"
    }
}

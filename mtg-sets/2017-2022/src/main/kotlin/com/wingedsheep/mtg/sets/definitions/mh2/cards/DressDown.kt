package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.LoseAllAbilities
import com.wingedsheep.sdk.scripting.effects.SacrificeSelfEffect
import com.wingedsheep.sdk.scripting.filters.unified.GroupFilter

/**
 * Dress Down — Modern Horizons 2 #39 (canonical printing)
 * {1}{U} · Enchantment
 *
 * Flash
 * When this enchantment enters, draw a card.
 * Creatures lose all abilities.
 * At the beginning of the end step, sacrifice this enchantment.
 *
 * Four already-modelled shapes. [Keyword.FLASH] and [Effects.DrawCards] on the enters trigger are
 * ordinary; the lock is [LoseAllAbilities] over [GroupFilter.AllCreatures] — unscoped, because the
 * oracle names no controller, so it strips abilities from every creature on the battlefield, its
 * opponents' included. That is `OverwhelmingSplendor`'s static with the player scope removed. The
 * self-destruct is `UnderworldBreach`'s [SacrificeSelfEffect] on
 * [Triggers.anyPlayer] at [Step.END], which is what the unqualified "the end step" means: the end
 * step of every turn, not just its controller's (CR 603.2b, 800.4r).
 *
 * Its own rulings follow from that layering, and are recorded because they read as surprises:
 * an ability granted *after* Dress Down resolved is not taken away by it (a continuous effect in
 * layer 6 does not reach later-starting ones, CR 613.7b), and if something turns Dress Down into a
 * creature it loses its own end-step trigger along with everyone else's abilities.
 */
val DressDown = card("Dress Down") {
    manaCost = "{1}{U}"
    colorIdentity = "U"
    typeLine = "Enchantment"
    oracleText = "Flash\nWhen this enchantment enters, draw a card.\nCreatures lose all abilities.\n" +
        "At the beginning of the end step, sacrifice this enchantment."

    keywords(Keyword.FLASH)

    triggeredAbility {
        trigger = Triggers.self.enters()
        effect = Effects.DrawCards(1)
    }

    staticAbility {
        ability = LoseAllAbilities(filter = GroupFilter.AllCreatures)
    }

    triggeredAbility {
        trigger = Triggers.anyPlayer.beginningOf(Step.END)
        effect = SacrificeSelfEffect
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "39"
        artist = "Iain McCaig"
        imageUri = "https://cards.scryfall.io/normal/front/0/4/04f9f061-67b8-4427-9fcb-b3ccfee8fc5d.jpg?1783926882"
        ruling("2021-06-18", "If an effect grants a creature an ability after Dress Down has entered the battlefield, it won't lose that ability. For example, if a land becomes a creature while Dress Down is on the battlefield, it will still gain any abilities that the effect grants it.")
        ruling("2021-06-18", "If an effect causes Dress Down to become a creature, it will lose its own abilities along with all other creatures. This includes the triggered ability that causes it to be sacrificed at the beginning of the end step.")
    }
}

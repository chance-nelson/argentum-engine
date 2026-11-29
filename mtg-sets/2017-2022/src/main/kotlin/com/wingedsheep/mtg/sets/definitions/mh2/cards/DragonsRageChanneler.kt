package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Filters
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.GrantKeyword
import com.wingedsheep.sdk.scripting.ModifyStats
import com.wingedsheep.sdk.scripting.MustAttack
import com.wingedsheep.sdk.scripting.filters.unified.GroupFilter

/**
 * Dragon's Rage Channeler (Modern Horizons 2 #121)
 * {R}
 * Creature — Human Shaman
 * 1/1
 * Whenever you cast a noncreature spell, surveil 1.
 * Delirium — As long as there are four or more card types among cards in your graveyard, this
 * creature gets +2/+2, has flying, and attacks each combat if able.
 *
 * Delirium is an ability word with no rules meaning of its own, so the gate is written three times —
 * once per continuous effect it carries — with the one [Conditions.Delirium] the engine already
 * publishes for "four or more card types among cards in your graveyard". The `+2/+2` is Grim
 * Flayer's shape, the flying grant is Skyward Spider's (`GroupFilter.source()`), and the forced
 * attack is Haktos the Unscarred's [MustAttack], here behind the same gate: it is a restriction on
 * declaring attackers, not a keyword, so it is a third effect and not a fourth keyword.
 *
 * The surveil trigger fires on the *cast* event for any noncreature spell you cast, including this
 * creature spell once it is not on the stack — a permanent spell on the battlefield is a creature,
 * but its cast event was a creature spell, so casting DRC itself does not surveil.
 */
val DragonsRageChanneler = card("Dragon's Rage Channeler") {
    manaCost = "{R}"
    colorIdentity = "R"
    typeLine = "Creature — Human Shaman"
    power = 1
    toughness = 1
    oracleText = "Whenever you cast a noncreature spell, surveil 1. (Look at the top card of your " +
        "library. You may put that card into your graveyard.)\n" +
        "Delirium — As long as there are four or more card types among cards in your graveyard, " +
        "this creature gets +2/+2, has flying, and attacks each combat if able."

    triggeredAbility {
        trigger = Triggers.you.casts(GameObjectFilter.Noncreature)
        effect = Effects.Surveil(1)
    }

    staticAbility {
        ability = ModifyStats(2, 2, Filters.Self)
        condition = Conditions.Delirium()
    }

    staticAbility {
        ability = GrantKeyword(Keyword.FLYING, GroupFilter.source())
        condition = Conditions.Delirium()
    }

    staticAbility {
        ability = MustAttack()
        condition = Conditions.Delirium()
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "121"
        artist = "Martina Fačková"
        imageUri = "https://cards.scryfall.io/normal/front/4/c/4ced112a-e775-4f97-97b3-74877e9dce12.jpg?1783926848"
    }
}

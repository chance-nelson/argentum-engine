package com.wingedsheep.mtg.sets.definitions.som.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.ConditionalStaticAbility
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.GrantProtection
import com.wingedsheep.sdk.scripting.filters.unified.GroupFilter

/**
 * Etched Champion — Scars of Mirrodin #154 (canonical printing)
 * {3} · Artifact Creature — Soldier · 2 / 2
 *
 * Metalcraft — This creature has protection from each color as long as you control three or more
 * artifacts.
 *
 * Two already-modelled shapes, composed. "Metalcraft" is an ability word (CR 207.2c) with no rules
 * meaning of its own — there is no `Keyword.METALCRAFT`, and only the oracle line records the word;
 * what it introduces is an ordinary [ConditionalStaticAbility] gated by
 * [Conditions.YouControlAtLeast] over [GameObjectFilter.Artifact], exactly as `GhalmasWarden` in this
 * same set builds the word. "Protection from each color" is one [GrantProtection] per color, the
 * `SpectraWard` / `FavorOfTheMighty` spelling.
 *
 * [GroupFilter.source] scopes each grant to this creature — the default filter on [GrantProtection]
 * is the attached creature, which is right for an Aura and wrong here. Each color is gated on its
 * own copy of the metalcraft condition rather than one gate around five grants, because
 * [ConditionalStaticAbility] wraps a single [com.wingedsheep.sdk.scripting.StaticAbility]; the five
 * conditions are the same read, so they open and close together at the third artifact.
 */
val EtchedChampion = card("Etched Champion") {
    manaCost = "{3}"
    colorIdentity = ""
    typeLine = "Artifact Creature — Soldier"
    power = 2
    toughness = 2
    oracleText = "Metalcraft — This creature has protection from each color as long as you control " +
        "three or more artifacts. (It can't be blocked, targeted, dealt damage, or enchanted by " +
        "anything of a color.)"

    for (color in Color.entries) {
        staticAbility {
            ability = ConditionalStaticAbility(
                ability = GrantProtection(color, filter = GroupFilter.source()),
                condition = Conditions.YouControlAtLeast(3, GameObjectFilter.Artifact),
            )
        }
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "154"
        artist = "Matt Cavotta"
        flavorText = "Its predecessors were etched with the wisdom of ancients; its own etchings " +
            "bear warnings of a future fraught with war."
        imageUri = "https://cards.scryfall.io/normal/front/a/b/ab2242c2-7379-4fff-a745-d180685da6db.jpg?1783941710"
    }
}

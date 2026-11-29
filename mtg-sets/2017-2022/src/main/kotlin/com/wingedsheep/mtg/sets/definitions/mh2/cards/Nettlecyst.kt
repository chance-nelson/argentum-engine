package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.GrantDynamicStats
import com.wingedsheep.sdk.scripting.effects.CREATED_TOKENS
import com.wingedsheep.sdk.scripting.filters.unified.GroupFilter
import com.wingedsheep.sdk.scripting.references.Player
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Nettlecyst — Modern Horizons 2 #231 (canonical printing)
 * {3} · Artifact — Equipment
 *
 * Living weapon (When this Equipment enters, create a 0/0 black Phyrexian Germ creature token,
 * then attach this to it.)
 * Equipped creature gets +1/+1 for each artifact and/or enchantment you control.
 * Equip {2}
 *
 * Living weapon (CR 702.92) is the same create-then-attach enters trigger `Drossclaw` and
 * `MandibularKite` wire: the Germ publishes to [CREATED_TOKENS] and [Effects.AttachEquipment]
 * attaches this Equipment to it. The Germ is a 0/0, so it survives only through the bonus below.
 *
 * "For each artifact and/or enchantment you control" counts each permanent you control that is
 * either, once — [or] over the two type filters is that read, not the sum of two counts, which
 * would double-count an artifact creature that is also an enchantment. Because the bonus is a
 * count, not a constant, this is [GrantDynamicStats] rather than the fixed [com.wingedsheep.sdk.scripting.ModifyStats]
 * an ordinary Equipment prints; it is recomputed at projection, so the bonus tracks the board.
 */
val Nettlecyst = card("Nettlecyst") {
    manaCost = "{3}"
    colorIdentity = ""
    typeLine = "Artifact — Equipment"
    oracleText = "Living weapon (When this Equipment enters, create a 0/0 black Phyrexian Germ " +
        "creature token, then attach this to it.)\nEquipped creature gets +1/+1 for each artifact " +
        "and/or enchantment you control.\nEquip {2}"

    triggeredAbility {
        trigger = Triggers.self.enters()
        effect = Effects.CreateToken(
            power = 0,
            toughness = 0,
            colors = setOf(Color.BLACK),
            creatureTypes = setOf("Phyrexian", "Germ"),
            imageUri = "https://cards.scryfall.io/normal/front/5/e/5ec719dc-6b07-4b1d-a79c-84ebced33422.jpg?1783911115",
        ) then Effects.AttachEquipment(EffectTarget.PipelineTarget(CREATED_TOKENS, 0))
        description = "Living weapon (When this Equipment enters, create a 0/0 black Phyrexian " +
            "Germ creature token, then attach this to it.)"
    }

    staticAbility {
        ability = GrantDynamicStats(
            filter = GroupFilter.attachedCreature(),
            powerBonus = DynamicAmounts.battlefield(
                Player.You,
                GameObjectFilter.Artifact or GameObjectFilter.Enchantment,
            ).count(),
            toughnessBonus = DynamicAmounts.battlefield(
                Player.You,
                GameObjectFilter.Artifact or GameObjectFilter.Enchantment,
            ).count(),
        )
    }

    equipAbility("{2}")

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "231"
        artist = "Vincent Proce"
        imageUri = "https://cards.scryfall.io/normal/front/4/a/4a0bb5dc-75a6-4bd6-81f8-611197fb0fba.jpg?1783926803"
    }
}

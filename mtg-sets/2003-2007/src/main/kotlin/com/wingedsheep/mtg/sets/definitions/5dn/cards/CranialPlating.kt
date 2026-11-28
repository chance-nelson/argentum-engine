package com.wingedsheep.mtg.sets.definitions.`5dn`.cards

import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.GrantDynamicStats
import com.wingedsheep.sdk.scripting.filters.unified.GroupFilter
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter
import com.wingedsheep.sdk.scripting.references.Player
import com.wingedsheep.sdk.scripting.values.DynamicAmount

/**
 * Cranial Plating — Fifth Dawn #113 (canonical / earliest real printing, 2004)
 * {2} · Artifact — Equipment
 *
 * Equipped creature gets +1/+0 for each artifact you control.
 * {B}{B}: Attach this Equipment to target creature you control.
 * Equip {1}
 *
 * The bonus counts artifacts continuously, so [GrantDynamicStats] with a battlefield count is the
 * right shape — a fixed [com.wingedsheep.sdk.scripting.ModifyStats] would freeze the number at the
 * moment the Equipment landed. The count runs from `Player.You`, which in this static binds to the
 * Plating's controller, so a stolen Plating counts its new controller's artifacts. The second
 * ability is a re-anchor rather than an equip: it has no equip timing and works at instant speed,
 * so it is written as a plain activated ability with [Effects.AttachEquipment], while the printed
 * "Equip {1}" goes through [equipAbility] so the engine's equip rules see it.
 */
val CranialPlating = card("Cranial Plating") {
    manaCost = "{2}"
    colorIdentity = ""
    typeLine = "Artifact — Equipment"
    oracleText = "Equipped creature gets +1/+0 for each artifact you control.\n" +
        "{B}{B}: Attach this Equipment to target creature you control.\n" +
        "Equip {1}"

    staticAbility {
        ability = GrantDynamicStats(
            filter = GroupFilter.attachedCreature(),
            powerBonus = DynamicAmounts.battlefield(Player.You, GameObjectFilter.Artifact).count(),
            toughnessBonus = DynamicAmount.Fixed(0),
        )
    }

    activatedAbility {
        cost = Costs.Mana("{B}{B}")
        val creature = target(TargetFilter.CreatureYouControl)
        effect = Effects.AttachEquipment(creature)
        description = "Attach this Equipment to target creature you control"
    }

    equipAbility("{1}")

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "113"
        artist = "Adam Rex"
        imageUri = "https://cards.scryfall.io/normal/front/9/0/90ea95d0-9f95-462b-a080-22a5da7b2e97.jpg?1783944384"
    }
}

package com.wingedsheep.mtg.sets.definitions.dst.cards

import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.CostGating
import com.wingedsheep.sdk.scripting.CostModification
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.ModifySpellCost
import com.wingedsheep.sdk.scripting.SpellCostTarget

/**
 * Trinisphere — Darksteel #154 (canonical printing)
 * {3} · Artifact · Rare
 *
 * "As long as this artifact is untapped, each spell that would cost less than three mana to
 * cast costs three mana to cast."
 *
 * A floor on the assembled total, not a modifier: [CostModification.Minimum] is applied by
 * `CostCalculator.calculateEffectiveCost` after every increase and reduction and after the
 * optional payments are elected (CR 101.2, CR 601.2f), and the shortfall rides as generic mana —
 * the printed example, "{1}{B} … costs {2}{B}", falls out of the assembly, not out of this card.
 * [CostGating.SourceUntapped] is the "as long as this artifact is untapped" half: the gate reads
 * the source permanent's tap state at cast time, so tapping Trinisphere lifts the floor for casts
 * priced while it stays down.
 *
 * "Each spell" is anyone's: [SpellCostTarget.AnyCaster] — the floor taxes opponents' cheap spells
 * too, and never touches a spell whose total already reaches three.
 */
val Trinisphere = card("Trinisphere") {
    manaCost = "{3}"
    colorIdentity = ""
    typeLine = "Artifact"
    oracleText = "As long as this artifact is untapped, each spell that would cost less than three mana " +
        "to cast costs three mana to cast. (Additional mana in the cost may be paid with any color of " +
        "mana or colorless mana. For example, a spell that would cost {1}{B} to cast costs {2}{B} to cast instead.)"

    staticAbility {
        ability = ModifySpellCost(
            target = SpellCostTarget.AnyCaster(GameObjectFilter.Any),
            modification = CostModification.Minimum(3),
            gating = CostGating.SourceUntapped,
        )
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "154"
        artist = "Tim Hildebrandt"
        imageUri = "https://cards.scryfall.io/normal/front/d/4/d465597a-362e-4bd0-b547-f11d8807e597.jpg?1783944416"
    }
}
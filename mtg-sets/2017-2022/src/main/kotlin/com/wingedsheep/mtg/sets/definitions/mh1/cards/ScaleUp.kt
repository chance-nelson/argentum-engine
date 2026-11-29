package com.wingedsheep.mtg.sets.definitions.mh1.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.Duration
import com.wingedsheep.sdk.scripting.KeywordAbility
import com.wingedsheep.sdk.scripting.effects.Effect
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.filters.unified.GroupFilter
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Scale Up (Modern Horizons 1 #179)
 * {G}
 * Sorcery
 * Until end of turn, target creature you control becomes a green Wurm with base power and toughness 6/4.
 * Overload {4}{G}{G}
 *
 * Dragonshift's shape, with one clause fewer: no ability loss, so this touches layers 4, 5 and 7b and
 * leaves layer 6 alone — the creature keeps everything it does. One private builder is written for a
 * single [EffectTarget] and used twice, which is what keeps the overloaded branch honest: overload
 * changes who the effect is applied to, never what it does.
 *
 * The overloaded branch snapshots the creatures you control as it resolves
 * ([Effects.ForEachInGroup]), so a creature that enters under your control later this turn is
 * untouched — the same ruling Dragonshift carries.
 */
private fun scaleUp(creature: EffectTarget): Effect =
    Effects.SetCreatureSubtypes(setOf("Wurm"), creature, Duration.EndOfTurn) then
        Effects.ChangeColor(creature, setOf(Color.GREEN), Duration.EndOfTurn) then
        Effects.SetBasePowerAndToughness(6, 4, creature, Duration.EndOfTurn)

val ScaleUp = card("Scale Up") {
    manaCost = "{G}"
    colorIdentity = "G"
    typeLine = "Sorcery"
    oracleText = "Until end of turn, target creature you control becomes a green Wurm with base power " +
        "and toughness 6/4.\n" +
        "Overload {4}{G}{G} (You may cast this spell for its overload cost. If you do, change " +
        "\"target\" in its text to \"each.\")"

    keywordAbility(KeywordAbility.overload("{4}{G}{G}"))

    spell {
        val creature = target(TargetFilter.CreatureYouControl)
        effect = scaleUp(creature)

        overloadEffect = Effects.ForEachInGroup(
            filter = GroupFilter(GameObjectFilter.Creature.youControl()),
            effect = scaleUp(EffectTarget.IterationEntity)
        )
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "179"
        artist = "Suzanne Helmigh"
        imageUri = "https://cards.scryfall.io/normal/front/3/f/3f2d9bae-2753-486c-be79-2438208ac353.jpg?1783933093"
    }
}

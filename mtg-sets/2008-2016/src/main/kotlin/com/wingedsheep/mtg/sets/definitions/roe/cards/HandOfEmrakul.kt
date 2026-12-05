package com.wingedsheep.mtg.sets.definitions.roe.cards

import com.wingedsheep.sdk.core.ManaCost
import com.wingedsheep.sdk.core.Subtype
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.KeywordAbility
import com.wingedsheep.sdk.scripting.SelfAlternativeCost
import com.wingedsheep.sdk.scripting.references.Player
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Hand of Emrakul
 * {9}
 * Creature — Eldrazi
 * 7/7
 * You may sacrifice four Eldrazi Spawn rather than pay this spell's mana cost.
 * Annihilator 1 (Whenever this creature attacks, defending player sacrifices a permanent of their
 * choice.)
 *
 * The alternative cost is the Fireblast shape: a [SelfAlternativeCost] whose mana component is {0}
 * and whose whole price is a non-mana cost atom — here [Costs.additional.SacrificePermanent] over
 * four permanents. The Spawn is spelled by its two subtypes the way BroodBirthing reads the tribe,
 * because the token carries "Eldrazi" and "Spawn" separately, and a cost atom is charged only
 * against permanents the caster controls.
 *
 * Annihilator is display-only vocabulary, so the keyword carries no rules by itself: the attack
 * trigger beside it is the lowering, an edict on the defending player for one permanent
 * (`BreakerOfCreation` is the same lowering at N = 2). It triggers and resolves in the declare
 * attackers step, before blockers are declared.
 */
val HandOfEmrakul = card("Hand of Emrakul") {
    manaCost = "{9}"
    colorIdentity = ""
    typeLine = "Creature — Eldrazi"
    power = 7
    toughness = 7
    oracleText = "You may sacrifice four Eldrazi Spawn rather than pay this spell's mana cost.\n" +
        "Annihilator 1 (Whenever this creature attacks, defending player sacrifices a permanent of " +
        "their choice.)"

    selfAlternativeCost = SelfAlternativeCost(
        manaCost = ManaCost.parse("{0}"),
        additionalCosts = listOf(
            Costs.additional.SacrificePermanent(
                GameObjectFilter.Creature.withSubtype(Subtype.ELDRAZI).withSubtype("Spawn"),
                count = 4,
            )
        ),
    )

    keywordAbility(KeywordAbility.annihilator(1))

    // Annihilator 1 — the lowering of the display-only keyword ability above.
    triggeredAbility {
        trigger = Triggers.self.attacks()
        effect = Effects.Sacrifice(
            GameObjectFilter.Permanent,
            1,
            EffectTarget.PlayerRef(Player.DefendingPlayer),
        )
        description = "Annihilator 1"
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "5"
        artist = "Chippy"
        imageUri = "https://cards.scryfall.io/normal/front/8/4/84d602f4-5876-416a-95e5-821a285358bf.jpg?1783942012"
    }
}

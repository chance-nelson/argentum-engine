package com.wingedsheep.mtg.sets.definitions.m11.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.CardsInZonesCantBeTargeted
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.GrantCantBeCountered
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Autumn's Veil — Magic 2011 #162 (canonical printing)
 * {G} · Instant
 *
 * Spells you control can't be countered by blue or black spells this turn, and creatures you
 * control can't be the targets of blue or black spells this turn.
 *
 * Both halves are rules about the game rather than abilities of the things they protect (the
 * card's 2010-08-15 ruling: it "doesn't grant an ability to those spells or creatures; rather, it
 * affects the game rules"), so each is a [com.wingedsheep.sdk.scripting.StaticAbility] handed to
 * the caster for the turn the same way Display of Dominance's second mode is. That is what makes
 * them reach spells cast and creatures that enter *after* this one resolves.
 *
 * The target half is [CardsInZonesCantBeTargeted] over [GameObjectFilter.Creature] with
 * [CardsInZonesCantBeTargeted.spellFilter] set, so a blue or black *ability* may still aim at a
 * creature you control. Unqualified "blue or black spells" means anyone's, so the lock keeps its
 * default [com.wingedsheep.sdk.scripting.references.Player.Each] source scope — your own blue
 * spells are barred from your own creatures too.
 *
 * The counter half is [GrantCantBeCountered] with its counter-source filter set — the one reading
 * the engine had no word for until this card. It names the countering spell, not the spell being
 * protected, so the shield leaves every other counter standing: a red counterspell, a ward, an
 * enters-the-battlefield counter, and a blue spell's *ability* all still counter. And it only
 * stops the countering part: a blue or black spell aimed at a spell you control still resolves and
 * still does whatever else it does (the card's fourth ruling), because what fails here is the
 * counter, not the spell.
 */
val AutumnsVeil = card("Autumn's Veil") {
    manaCost = "{G}"
    colorIdentity = "G"
    typeLine = "Instant"
    oracleText = "Spells you control can't be countered by blue or black spells this turn, and " +
        "creatures you control can't be the targets of blue or black spells this turn."

    spell {
        effect = Effects.GrantStaticAbility(
            GrantCantBeCountered(
                filter = GameObjectFilter.Any.youControl(),
                counteredBy = GameObjectFilter.Any.withAnyColor(Color.BLUE, Color.BLACK)
            ),
            EffectTarget.Controller
        ) then Effects.GrantStaticAbility(
            CardsInZonesCantBeTargeted(
                zones = setOf(Zone.BATTLEFIELD),
                filter = GameObjectFilter.Creature.youControl(),
                spellFilter = GameObjectFilter.Any.withAnyColor(Color.BLUE, Color.BLACK)
            ),
            EffectTarget.Controller
        )
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "162"
        artist = "Kekai Kotaki"
        flavorText = "The rustling of leaves and a passing shadow are a dryad's only trace."
        imageUri = "https://cards.scryfall.io/normal/front/7/e/7e354ce5-b4c1-4a9c-99d1-7624301b594b.jpg?1783941801"

        ruling("2010-08-15", "After Autumn's Veil resolves, no new blue or black spell may be cast that turn targeting a creature you control.")
        ruling("2010-08-15", "Keep in mind that an Aura spell targets the permanent it will enchant (but an Aura on the battlefield doesn't target the permanent it's attached to).")
        ruling("2010-08-15", "Autumn's Veil itself may be countered by blue or black spells. Its effect doesn't apply until after it resolves.")
        ruling("2010-08-15", "After Autumn's Veil resolves, any spell you control that turn can still be targeted by spells that try to counter it (such as Cancel), regardless of their color. If those spells are blue or black at the time they would resolve, they will resolve, but the part of their effect that would counter the spell you control simply won't do anything. Any other effects those spells have will work as normal.")
        ruling("2010-08-15", "If a creature you control is being targeted by a spell when Autumn's Veil resolves, nothing happens right away. When that spell would resolve, its color is checked. If it's blue or black, that creature will be an illegal target for that spell, and will be unable to be affected by it. If all that spell's targets have become illegal by the time it would resolve, it won't resolve.")
        ruling("2010-08-15", "Autumn's Veil affects any spells and creatures you happen to control at any point during the rest of the turn, not just spells and creatures you control as it resolves. That's because it doesn't grant an ability to those spells or creatures; rather, it affects the game rules and states something that's now true about those spells and creatures.")
        ruling("2010-08-15", "Autumn's Veil has no effect on abilities. After it resolves, spells you control may be countered by abilities from blue or black sources, and creatures you control may be targeted by abilities from blue or black sources.")
    }
}

package com.wingedsheep.mtg.sets.definitions.plc.cards

import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.dsl.namedFromVariable
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.effects.CardSource
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter
import com.wingedsheep.sdk.scripting.references.Player
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Extirpate — Planar Chaos #71 (canonical / earliest real printing, 2007)
 * {B} · Instant · split second
 *
 * Choose target card in a graveyard other than a basic land card. Search its owner's graveyard,
 * hand, and library for all cards with the same name as that card and exile them. Then that player
 * shuffles.
 *
 * Lobotomy's name-capture across three zones, with the chosen card taken straight from a graveyard
 * instead of a revealed hand. The zones and the shuffle both belong to the *owner* of the targeted
 * card — [Player.OwnerOf] reads it off the chosen target, so a card exiled from an opponent's
 * graveyard hunts through that opponent's hand and library. [CardPredicate.Not] over
 * `IsBasicLand` is the printed "other than a basic land card" restriction, and
 * [Keyword.SPLIT_SECOND] is the engine's own keyword flag, so nothing here reimplements the
 * stack-locking rule.
 */
val Extirpate = card("Extirpate") {
    manaCost = "{B}"
    colorIdentity = "B"
    typeLine = "Instant"
    oracleText = "Split second (As long as this spell is on the stack, players can't cast spells or " +
        "activate abilities that aren't mana abilities.)\n" +
        "Choose target card in a graveyard other than a basic land card. Search its owner's graveyard, " +
        "hand, and library for all cards with the same name as that card and exile them. Then that " +
        "player shuffles."

    keywords(Keyword.SPLIT_SECOND)

    spell {
        val graveyardCard = target(
            TargetFilter(GameObjectFilter.Any.nonbasic(), zone = Zone.GRAVEYARD)
        )
        val owner = Player.OwnerOf("target card in a graveyard")
        effect = Effects.Pipeline {
            val chosen = gather(CardSource.ChosenTargets)
            val chosenName = storeCardName(chosen)
            val toExile = gather(
                CardSource.FromMultipleZones(
                    zones = listOf(Zone.GRAVEYARD, Zone.HAND, Zone.LIBRARY),
                    player = owner,
                    filter = GameObjectFilter.Any.namedFromVariable(chosenName)
                ),
                search = true
            )
            exile(toExile, owner = owner)
            run(Effects.ShuffleLibrary(target = EffectTarget.PlayerRef(owner)))
        }
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "71"
        artist = "Jon Foster"
        imageUri = "https://cards.scryfall.io/normal/front/2/6/2608b5fc-3b58-4b02-aef1-35d885b16b01.jpg?1783943155"
    }
}

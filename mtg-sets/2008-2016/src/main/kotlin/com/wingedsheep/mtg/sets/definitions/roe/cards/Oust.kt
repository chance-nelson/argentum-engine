package com.wingedsheep.mtg.sets.definitions.roe.cards

import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter
import com.wingedsheep.sdk.scripting.references.Player
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Oust — Rise of the Eldrazi #40 (canonical / earliest real printing, 2010)
 * {W} · Sorcery
 *
 * Put target creature into its owner's library second from the top. Its controller gains 3 life.
 *
 * [Effects.PutIntoLibraryNthFromTop] with position 1 is the engine's "second from the top" — the card
 * keeps its identity, so Oust dodges destroy-shields and leaves nothing behind for enters-the-graveyard
 * triggers, at the price of handing the opponent known top-of-library information.
 */
val Oust = card("Oust") {
    manaCost = "{W}"
    colorIdentity = "W"
    typeLine = "Sorcery"
    oracleText = "Put target creature into its owner's library second from the top. " +
        "Its controller gains 3 life."

    spell {
        val t = target(TargetFilter.Creature)
        effect = Effects.PutIntoLibraryNthFromTop(t, 1) then
            Effects.GainLife(3, EffectTarget.PlayerRef(Player.ControllerOf("target creature")))
    }

    metadata {
        rarity = Rarity.UNCOMMON
        collectorNumber = "40"
        artist = "Mike Bierek"
        imageUri = "https://cards.scryfall.io/normal/front/0/7/07313dd3-d0dc-40ca-98a3-fa4d39e5bcae.jpg?1783942004"
    }
}

package com.wingedsheep.mtg.sets.definitions.mh1.cards

import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.PreventActivatedAbilities

/**
 * Collector Ouphe (Modern Horizons 1 #158)
 * {1}{G}
 * Creature — Ouphe
 * 2/2
 * Activated abilities of artifacts can't be activated.
 *
 * Cursed Totem's static with the filter moved from creatures to artifacts — the engine states "of
 * [filter]" as one [PreventActivatedAbilities], so the card is that one argument. The rulings that
 * follow from it are Cursed Totem's, read for artifacts: it stops mana abilities of artifacts too
 * (Manabarbs-style taps for mana included), it says nothing about activated abilities of artifact
 * *cards* in other zones (cycling, unearth, mechanic-abilities on a card in the graveyard), and it
 * leaves static and triggered abilities of artifacts alone.
 */
val CollectorOuphe = card("Collector Ouphe") {
    manaCost = "{1}{G}"
    colorIdentity = "G"
    typeLine = "Creature — Ouphe"
    power = 2
    toughness = 2
    oracleText = "Activated abilities of artifacts can't be activated."

    staticAbility {
        ability = PreventActivatedAbilities(GameObjectFilter.Artifact)
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "158"
        artist = "Filip Burburan"
        flavorText = "\"He steals power from treasure after treasure, and what does it do for the ouphe? Nothing.\"\n—Jhoira"
        imageUri = "https://cards.scryfall.io/normal/front/0/8/085107a2-c1ec-473c-81d8-23e5a7197776.jpg?1783933099"
    }
}

package com.wingedsheep.mtg.sets.definitions.nph.cards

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
 * Surgical Extraction — New Phyrexia #74 (canonical / earliest real printing, 2011)
 * {B/P} · Instant
 *
 * Extirpate's body with two differences, and nothing else.
 *
 * The first is the amount. Extirpate exiles *all* the cards it finds; this exiles *any number*, so
 * [chooseAnyNumber] puts the count in the controller's hands — including zero, which is legal and
 * sometimes wanted, since exiling an opponent's only copy of a card can be worse for a player who
 * would rather it stay where it can be recurred (CR 118.4, CR 701.24a). The names still come from
 * the target card, not from what the player picks, so the choice can never widen the search to a
 * different name.
 *
 * The second is the price. [manaCost] is `{B/P}`: `ManaCost.parse` reads Phyrexian symbols directly,
 * as it does for Dismember and Mutagenic Growth in this same package, and a Phyrexian pip always
 * contributes 1 to mana value whichever way it is paid (CR 107.4f, 2024-06-07 ruling), so no
 * special-casing follows. Paying 2 life instead of mana is not a cost the game can decline, and it
 * does not change what the spell is: it stays a black instant with mana value 1.
 *
 * Everything else is inherited from Extirpate's reading: `nonbasic()` is the printed "other than a
 * basic land card" restriction, [Player.OwnerOf] takes the hunt to the *owner* of the targeted card
 * rather than to an opponent by assumption, the three-zone search is one [CardSource.FromMultipleZones]
 * so a card is found in whichever zone it is in, and the shuffle is that same owner's — a search of a
 * library obliges its owner to shuffle it afterwards (CR 701.23b).
 */
val SurgicalExtraction = card("Surgical Extraction") {
    manaCost = "{B/P}"
    colorIdentity = "B"
    typeLine = "Instant"
    oracleText = "({B/P} can be paid with either {B} or 2 life.)\n" +
        "Choose target card in a graveyard other than a basic land card. Search its owner's graveyard, " +
        "hand, and library for any number of cards with the same name as that card and exile them. " +
        "Then that player shuffles."

    spell {
        val graveyardCard = target(
            TargetFilter(GameObjectFilter.Any.nonbasic(), zone = Zone.GRAVEYARD)
        )
        val owner = Player.OwnerOf("target card in a graveyard")
        effect = Effects.Pipeline {
            val chosen = gather(CardSource.ChosenTargets)
            val chosenName = storeCardName(chosen)
            val candidates = gather(
                CardSource.FromMultipleZones(
                    zones = listOf(Zone.GRAVEYARD, Zone.HAND, Zone.LIBRARY),
                    player = owner,
                    filter = GameObjectFilter.Any.namedFromVariable(chosenName)
                ),
                search = true
            )
            val toExile = chooseAnyNumber(candidates)
            exile(toExile, owner = owner)
            run(Effects.ShuffleLibrary(target = EffectTarget.PlayerRef(owner)))
        }
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "74"
        artist = "Steven Belledin"
        imageUri = "https://cards.scryfall.io/normal/front/d/c/dca7e072-edb5-4f7e-bdec-a3a393053c80.jpg?1783941310"
    }
}

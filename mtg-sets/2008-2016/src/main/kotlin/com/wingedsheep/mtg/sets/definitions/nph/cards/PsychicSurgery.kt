package com.wingedsheep.mtg.sets.definitions.nph.cards

import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.effects.CardOrder
import com.wingedsheep.sdk.scripting.effects.CardSource
import com.wingedsheep.sdk.scripting.references.Player

/**
 * Psychic Surgery — New Phyrexia #44 (canonical / earliest real printing, 2011)
 * {1}{U} · Enchantment
 *
 * Whenever an opponent shuffles their library, you may look at the top two cards of that library.
 * You may exile one of those cards. Then put the rest on top of that library in any order.
 *
 * Three words carry the whole card, and all three are references rather than effects.
 *
 * "an opponent shuffles" is [Triggers.anOpponent]'s shuffle trigger — the same one Psychogenic Probe
 * rides. It fires only on a shuffle caused by a spell or ability (CR 701.24), so neither the shuffle
 * that sets the game up (CR 103.2) nor a mulligan (CR 103.5) pays out, while a fetch land that
 * searches and then shuffles fires it even though its search held cards out of the randomization
 * (CR 701.24b).
 *
 * "their library" — the shuffler's own library, never mine — is [Player.TriggeringPlayer], which a
 * shuffle trigger binds to the player who shuffled, exactly as Psychogenic Probe uses it for
 * "that player". Reading the wrong library here would be a legal-looking bug: the trigger would
 * still fire, and I would still get to sort two cards, just not anyone's.
 *
 * "in any order" is [CardOrder.ControllerChooses] on [toLibraryTop]. Order is chosen, not preserved,
 * because the cards leave the library and come back: taking them out and putting them back is a new
 * ordering decision (CR 701.24a, cf. Ransack's two ordered piles). [chooseUpToSplit] with a count
 * of one is the printed "you may exile one": the choice may be empty, and whatever is not exiled is
 * still returned, so the split keeps both halves rather than discarding the remainder. [optional]
 * covers the earlier "you may" — declining leaves the library untouched.
 */
val PsychicSurgery = card("Psychic Surgery") {
    manaCost = "{1}{U}"
    colorIdentity = "U"
    typeLine = "Enchantment"
    oracleText = "Whenever an opponent shuffles their library, you may look at the top two cards of " +
        "that library. You may exile one of those cards. Then put the rest on top of that library in " +
        "any order."

    triggeredAbility {
        trigger = Triggers.anOpponent.shufflesLibrary()
        optional = true
        effect = Effects.Pipeline {
            val looked = gather(CardSource.TopOfLibrary(2, Player.TriggeringPlayer))
            val (exiled, rest) = chooseUpToSplit(
                1,
                from = looked,
                selectedLabel = "Exile one of those cards",
                remainderLabel = "Put the rest on top of that library in any order"
            )
            exile(exiled, owner = Player.TriggeringPlayer)
            toLibraryTop(rest, Player.TriggeringPlayer, order = CardOrder.ControllerChooses)
        }
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "44"
        artist = "Anthony Francisco"
        imageUri = "https://cards.scryfall.io/normal/front/5/1/51ea9a6d-d6ca-48cb-adac-958ad0e7440c.jpg?1783941319"
    }
}

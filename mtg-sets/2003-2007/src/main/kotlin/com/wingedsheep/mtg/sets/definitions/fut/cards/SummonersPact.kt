package com.wingedsheep.mtg.sets.definitions.fut.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Patterns
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.effects.DelayedTriggerTiming
import com.wingedsheep.sdk.scripting.references.Player
import com.wingedsheep.sdk.scripting.targets.EffectTarget

/**
 * Summoner's Pact — Future Sight #139 (canonical / earliest real printing, 2007)
 * {0} · Instant · green color indicator
 *
 * Search your library for a green creature card, reveal it, put it into your hand, then shuffle.
 * At the beginning of your next upkeep, pay {2}{G}{G}. If you don't, you lose the game.
 *
 * The [Patterns.Library.searchLibrary] recipe covers the whole tutor line, including the reveal and
 * the shuffle, and the upkeep bill is the Pact-of-Negation delayed trigger ([Effects.PayOrSuffer])
 * one cost symbol away. Like its sibling it prints {0} and takes its colour from the [colorIndicator]
 * (CR 903.4), so the identity stays green even with no coloured symbols in the mana cost.
 */
val SummonersPact = card("Summoner's Pact") {
    manaCost = "{0}"
    colorIdentity = "G"
    colorIndicator = "G"
    typeLine = "Instant"
    oracleText = "Search your library for a green creature card, reveal it, put it into your hand, " +
        "then shuffle.\n" +
        "At the beginning of your next upkeep, pay {2}{G}{G}. If you don't, you lose the game."

    spell {
        effect = Patterns.Library.searchLibrary(
            filter = GameObjectFilter.Creature.withColor(Color.GREEN),
            reveal = true
        ) then Effects.CreateDelayedTrigger(
            step = Step.UPKEEP,
            timing = DelayedTriggerTiming.NEXT_TURN,
            fireOnPlayer = EffectTarget.PlayerRef(Player.You),
            effect = Effects.PayOrSuffer(
                cost = Costs.pay.Mana("{2}{G}{G}"),
                suffer = Effects.LoseGame(),
                consequenceDescription = "lose the game",
            ),
        )
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "139"
        artist = "Chippy"
        imageUri = "https://cards.scryfall.io/normal/front/9/4/948b026c-cfce-462b-afb6-7a383bd121de.jpg?1783943096"
    }
}

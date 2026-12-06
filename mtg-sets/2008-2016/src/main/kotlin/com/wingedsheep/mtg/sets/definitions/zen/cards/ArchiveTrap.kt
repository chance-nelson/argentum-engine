package com.wingedsheep.mtg.sets.definitions.zen.cards

import com.wingedsheep.sdk.core.ManaCost
import com.wingedsheep.sdk.dsl.Conditions
import com.wingedsheep.sdk.dsl.Patterns
import com.wingedsheep.sdk.dsl.Targets
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.SelfAlternativeCost

/**
 * Archive Trap — Zendikar #41 (canonical printing)
 * {3}{U}{U} · Instant — Trap · {0} when the gate is open
 *
 * If an opponent searched their library this turn, you may pay {0} rather than pay this spell's
 * mana cost.
 * Target opponent mills thirteen cards.
 *
 * The gate is [SelfAlternativeCost.condition] over
 * [com.wingedsheep.sdk.scripting.conditions.PlayerSearchedLibraryThisTurn] — the trap reads the
 * turn's search history (the record the "whenever a player searches their library" triggers read),
 * checked when actions are enumerated and again when the cast is authorized (Blasphemous Edict's
 * shape), so a search that happened in response to the cast can still open the trap. "An opponent"
 * is existential over every opponent, and a forbidden search (Shadow of Doubt) never opens it.
 *
 * "Target opponent mills thirteen cards" is Mind Sculpt's shape — the same Gather → Move pipeline
 * over the chosen opponent's library at thirteen.
 */
val ArchiveTrap = card("Archive Trap") {
    manaCost = "{3}{U}{U}"
    colorIdentity = "U"
    typeLine = "Instant — Trap"
    oracleText = "If an opponent searched their library this turn, you may pay {0} rather than " +
        "pay this spell's mana cost.\nTarget opponent mills thirteen cards."

    selfAlternativeCost = SelfAlternativeCost(
        manaCost = ManaCost.parse("{0}"),
        condition = Conditions.AnOpponentSearchedLibraryThisTurn
    )

    spell {
        val opponent = target(Targets.Opponent)
        effect = Patterns.Library.mill(13, opponent)
    }

    metadata {
        rarity = Rarity.RARE
        collectorNumber = "41"
        artist = "Jason Felix"
        imageUri = "https://cards.scryfall.io/normal/front/6/7/67bb2ca9-32b8-442d-b6a0-d624a87f5af8.jpg"
    }
}
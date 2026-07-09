package com.wingedsheep.ai.engine

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class DeckMatchRunnerTest : FunSpec({
    test("runs a match between two decks and captures a play log") {
        val runner = DeckMatchRunner()

        val result = runner.runMatch(
            deckA = DeckDefinition(
                name = "Aggro A",
                cards = mapOf("Mountain" to 14, "Raging Goblin" to 3, "Hill Giant" to 3)
            ),
            deckB = DeckDefinition(
                name = "Aggro B",
                cards = mapOf("Mountain" to 14, "Raging Goblin" to 3, "Hill Giant" to 3)
            ),
            seed = 42L,
            maxTurns = 50,
            maxIterations = 2500,
        )

        result.completed shouldBe true
        result.error.shouldBeNull()
        result.turns shouldBeGreaterThan 0
        result.log.shouldNotBeEmpty()
        result.finalLifeTotals.size shouldBe 2
    }
})
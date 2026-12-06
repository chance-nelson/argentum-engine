package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.core.AlternativeCostType
import com.wingedsheep.engine.core.CastSpell
import com.wingedsheep.engine.core.SelectCardsDecision
import com.wingedsheep.engine.legalactions.LegalAction
import com.wingedsheep.engine.state.components.stack.ChosenTarget
import com.wingedsheep.engine.support.GameTestDriver
import com.wingedsheep.engine.support.TestCards
import com.wingedsheep.mtg.sets.definitions.lea.cards.DemonicTutor
import com.wingedsheep.mtg.sets.definitions.zen.cards.ArchiveTrap
import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.Phase
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.model.Deck
import com.wingedsheep.sdk.model.EntityId
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/**
 * Scenario tests for Archive Trap (Zendikar #41):
 *   "If an opponent searched their library this turn, you may pay {0} rather than pay this
 *    spell's mana cost.
 *    Target opponent mills thirteen cards."
 *
 * The gate reads the turn's library-search history (`PlayerSearchedLibraryThisTurn`, stamped by
 * the same record the "whenever a player searches their library" triggers read), so these tests
 * pin its three edges: the {0} alternative is hidden while nobody has searched, the trap owner's
 * *own* search does not open it ("an opponent"), and an opponent's search does — after which the
 * trap casts for free with no mana at all and mills thirteen. The printed-cost path mills the
 * same thirteen.
 */
class ArchiveTrapScenarioTest : FunSpec({

    fun createDriver(): GameTestDriver {
        val driver = GameTestDriver()
        driver.registerCards(TestCards.all + listOf(ArchiveTrap, DemonicTutor))
        return driver
    }

    fun startTurn(driver: GameTestDriver): EntityId {
        driver.initMirrorMatch(deck = Deck.of("Plains" to 40), startingLife = 20)
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN)
        return driver.activePlayer!!
    }

    /** True when the enumerator is currently offering the {0} self-alternative cast of [cardId]. */
    fun altCastOffered(driver: GameTestDriver, player: EntityId, cardId: EntityId): Boolean =
        driver.legalActions(player).any { legal: LegalAction ->
            val action = legal.action
            action is CastSpell &&
                action.cardId == cardId &&
                action.useAlternativeCost &&
                action.alternativeCostType == AlternativeCostType.SELF_ALTERNATIVE
        }

    /** Answer selection decisions and pass until the stack is empty. */
    fun resolveEverything(driver: GameTestDriver) {
        var safety = 0
        while (safety < 60 && driver.stackSize > 0) {
            val pending = driver.pendingDecision
            when {
                pending is SelectCardsDecision ->
                    driver.submitCardSelection(pending.playerId, pending.options.take(pending.minSelections))
                else -> driver.bothPass()
            }
            safety++
        }
    }

    /** [caster] casts and resolves Demonic Tutor — they search their library (CR 701.23). */
    fun castDemonicTutor(driver: GameTestDriver, caster: EntityId) {
        val tutor = driver.putCardInHand(caster, "Demonic Tutor")
        driver.giveMana(caster, Color.BLACK, 1)
        driver.giveColorlessMana(caster, 1)
        driver.castSpell(caster, tutor).error shouldBe null
        resolveEverything(driver)
    }

    test("the {0} alternative is not offered while no opponent has searched this turn") {
        val driver = createDriver()
        val you = startTurn(driver)

        val trap = driver.putCardInHand(you, "Archive Trap")
        altCastOffered(driver, you, trap) shouldBe false

        // …and the gate is enforced on authorization, not just in the enumerator.
        driver.submit(
            CastSpell(
                playerId = you,
                cardId = trap,
                useAlternativeCost = true,
                alternativeCostType = AlternativeCostType.SELF_ALTERNATIVE
            )
        ).error shouldBe "Alternative cost is not available: if an opponent searched their library this turn"
    }

    test("the trap owner's own search does not open the gate — it reads an opponent's searches") {
        val driver = createDriver()
        val you = startTurn(driver)

        castDemonicTutor(driver, you) // you searched your own library

        val trap = driver.putCardInHand(you, "Archive Trap")
        altCastOffered(driver, you, trap) shouldBe false
    }

    test("an opponent's search opens the gate: the trap casts for {0} with no mana and mills thirteen") {
        val driver = createDriver()
        val you = startTurn(driver)
        val opp = driver.getOpponent(you)

        val trap = driver.putCardInHand(you, "Archive Trap")

        // End your turn — Demonic Tutor is a sorcery, so the search happens on the opponent's turn,
        // which is exactly the window the trap's gate opens in.
        driver.passPriorityUntil(Phase.ENDING)
        driver.passPriorityUntil(Phase.PRECOMBAT_MAIN) // now the opponent's turn

        castDemonicTutor(driver, opp) // the opponent searched their library

        altCastOffered(driver, you, trap) shouldBe true

        driver.passPriority(opp) // hand the trap's owner priority on the opponent's turn

        // No mana was ever given to the trap's owner — the cast is the {0} alternative.
        driver.submit(
            CastSpell(
                playerId = you,
                cardId = trap,
                targets = listOf(ChosenTarget.Player(opp)),
                useAlternativeCost = true,
                alternativeCostType = AlternativeCostType.SELF_ALTERNATIVE
            )
        ).error shouldBe null
        resolveEverything(driver)

        // Thirteen milled, plus the Demonic Tutor that resolved and went to its owner's graveyard.
        driver.getGraveyard(opp).size shouldBe 14
    }

    test("the printed-cost cast mills thirteen too") {
        val driver = createDriver()
        val you = startTurn(driver)
        val opp = driver.getOpponent(you)

        val trap = driver.putCardInHand(you, "Archive Trap")
        driver.giveMana(you, Color.BLUE, 2)
        driver.giveColorlessMana(you, 3)
        driver.castSpell(you, trap, targets = listOf(opp)).error shouldBe null
        resolveEverything(driver)

        driver.getGraveyard(opp).size shouldBe 13
    }
})
package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.support.GameTestDriver
import com.wingedsheep.engine.support.TestCards
import com.wingedsheep.mtg.sets.definitions.mh2.cards.SanctifierEnVec
import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.model.Deck
import com.wingedsheep.sdk.model.EntityId
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import com.wingedsheep.engine.core.Outcome

/**
 * Scenario tests for Sanctifier en-Vec (Modern Horizons 2 #27):
 *   "Protection from black and from red
 *    When this creature enters, exile all cards that are black or red from all graveyards.
 *    If a black or red permanent, spell, or card not on the battlefield would be put into a
 *    graveyard, exile it instead."
 *
 * Every clause reads one quality — black or red — so the tests pin all three reads: the ETB
 * sweep takes the red card and leaves the green one in each graveyard, the graveyard replacement
 * exiles the red *spell* while the green creature it kills stays dead in the graveyard (the
 * over-broad matcher would have exiled the creature too), and the printed protection shrugs off
 * the red spell's damage.
 */
class SanctifierEnVecScenarioTest : FunSpec({

    fun createDriver(): GameTestDriver {
        val driver = GameTestDriver()
        driver.registerCards(TestCards.all)
        driver.registerCards(listOf(SanctifierEnVec))
        return driver
    }

    fun startTurn(driver: GameTestDriver): EntityId {
        driver.initMirrorMatch(deck = Deck.of("Plains" to 40), startingLife = 20)
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN)
        return driver.activePlayer!!
    }

    test("the ETB exiles the black and red cards from both graveyards and leaves the rest") {
        val driver = createDriver()
        val you = startTurn(driver)
        val opp = driver.getOpponent(you)

        val yourBolt = driver.putCardInGraveyard(you, "Lightning Bolt") // red — exiled
        val yourBears = driver.putCardInGraveyard(you, "Grizzly Bears") // green — stays
        val oppBlade = driver.putCardInGraveyard(opp, "Doom Blade") // black — exiled
        val oppLions = driver.putCardInGraveyard(opp, "Savannah Lions") // white — stays

        val sanctifier = driver.putCardInHand(you, "Sanctifier en-Vec")
        driver.giveMana(you, Color.WHITE, 2)
        driver.castSpell(you, sanctifier).outcome shouldBe Outcome.Done
        driver.bothPass() // Sanctifier resolves and enters
        driver.bothPass() // the ETB sweep resolves

        driver.getExile(you) shouldContain yourBolt
        driver.getGraveyard(you) shouldContain yourBears
        driver.getExile(opp) shouldContain oppBlade
        driver.getGraveyard(opp) shouldContain oppLions
    }

    test("a red spell killed at the table is exiled; the green creature it kills stays dead") {
        val driver = createDriver()
        val you = startTurn(driver)
        val opp = driver.getOpponent(you)

        driver.putPermanentOnBattlefield(you, "Sanctifier en-Vec")
        val bears = driver.putCreatureOnBattlefield(opp, "Grizzly Bears") // 2/2 green

        val bolt = driver.putCardInHand(you, "Lightning Bolt") // red — exiled when it resolves
        driver.giveMana(you, Color.RED, 1)
        driver.castSpell(you, bolt, targets = listOf(bears)).outcome shouldBe Outcome.Done
        driver.bothPass() // Bolt resolves: Bears die, Bolt heads home

        driver.getGraveyard(opp) shouldContain bears // green — the redirect must not fire
        driver.getGraveyard(you) shouldNotContain bolt
        driver.getExile(you) shouldContain bolt
    }

    test("protection from red keeps a Lightning Bolt from targeting it (CR 702.16c)") {
        val driver = createDriver()
        val you = startTurn(driver)
        val opp = driver.getOpponent(you)

        driver.putPermanentOnBattlefield(you, "Sanctifier en-Vec")

        val bolt = driver.putCardInHand(opp, "Lightning Bolt")
        driver.giveMana(opp, Color.RED, 1)
        driver.passPriority(you) // hand the opponent priority on your turn
        // A red source can't target a permanent with protection from red, so the cast is illegal.
        (driver.castSpell(opp, bolt, targets = listOf(driver.findPermanent(you, "Sanctifier en-Vec")!!)).outcome is Outcome.Rejected) shouldBe true

        driver.getHand(opp) shouldContain bolt // it never left the hand
        driver.getExile(opp) shouldNotContain bolt
    }
})
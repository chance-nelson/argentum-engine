package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.support.GameTestDriver
import com.wingedsheep.engine.support.TestCards
import com.wingedsheep.mtg.sets.definitions.rtr.cards.DryadMilitant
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
 * Scenario tests for Dryad Militant (Return to Ravnica #214):
 *   "If an instant or sorcery card would be put into a graveyard from anywhere, exile it instead."
 *
 * The filter is `Or(IsInstant, IsSorcery)` over a card predicate pair the zone-change replacement
 * matcher used to wave through — these tests pin the fix: the redirect fires on instants *and*
 * sorceries (both branches of the Or, stack → graveyard and resolved-sorcery paths) and does
 * **not** fire on the creature Doom Blade kills alongside the sorcery (regression: the
 * over-broad matcher exiled everything that moved to a graveyard).
 */
class DryadMilitantScenarioTest : FunSpec({

    fun createDriver(): GameTestDriver {
        val driver = GameTestDriver()
        driver.registerCards(TestCards.all)
        driver.registerCards(listOf(DryadMilitant))
        return driver
    }

    fun startTurn(driver: GameTestDriver): EntityId {
        driver.initMirrorMatch(deck = Deck.of("Plains" to 40), startingLife = 20)
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN)
        return driver.activePlayer!!
    }

    test("a resolved instant is exiled instead of going to its owner's graveyard") {
        val driver = createDriver()
        val you = startTurn(driver)

        driver.putPermanentOnBattlefield(you, "Dryad Militant")
        val bolt = driver.putCardInHand(you, "Lightning Bolt")
        driver.giveMana(you, Color.RED, 1)
        driver.castSpell(you, bolt, targets = listOf(you)).outcome shouldBe Outcome.Done
        driver.bothPass() // Bolt resolves and would head to the graveyard

        driver.getGraveyard(you) shouldNotContain bolt
        driver.getExile(you) shouldContain bolt
    }

    test("an opponent's resolved instant is exiled under the opponent's exile") {
        val driver = createDriver()
        val you = startTurn(driver)
        val opp = driver.getOpponent(you)

        driver.putPermanentOnBattlefield(you, "Dryad Militant")
        val bolt = driver.putCardInHand(opp, "Lightning Bolt")
        driver.giveMana(opp, Color.RED, 1)
        driver.passPriority(you) // hand the opponent priority on your turn
        driver.castSpell(opp, bolt, targets = listOf(you)).outcome shouldBe Outcome.Done
        driver.bothPass()

        driver.getGraveyard(opp) shouldNotContain bolt
        driver.getExile(opp) shouldContain bolt
    }

    test("the creature Doom Blade kills stays in the graveyard; the sorcery is exiled") {
        val driver = createDriver()
        val you = startTurn(driver)
        val opp = driver.getOpponent(you)

        driver.putPermanentOnBattlefield(you, "Dryad Militant")
        val victim = driver.putCreatureOnBattlefield(opp, "Savannah Lions") // 1/1, nonblack

        val blade = driver.putCardInHand(you, "Doom Blade")
        driver.giveMana(you, Color.BLACK, 1)
        driver.giveColorlessMana(you, 1)
        driver.castSpell(you, blade, targets = listOf(victim)).outcome shouldBe Outcome.Done
        driver.bothPass() // Doom Blade resolves — creature dies, sorcery heads home

        // The regression: the creature is NOT an instant or sorcery, so the redirect must not fire.
        driver.getGraveyard(opp) shouldContain victim
        // The sorcery itself is, so it is exiled instead (the IsSorcery branch of the Or).
        driver.getGraveyard(you) shouldNotContain blade
        driver.getExile(you) shouldContain blade
    }
})
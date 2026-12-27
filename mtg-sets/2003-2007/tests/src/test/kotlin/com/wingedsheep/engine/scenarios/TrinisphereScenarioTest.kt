package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.support.GameTestDriver
import com.wingedsheep.engine.support.TestCards
import com.wingedsheep.mtg.sets.definitions.dst.cards.Trinisphere
import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.ManaCost
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.core.Subtype
import com.wingedsheep.sdk.model.CardDefinition
import com.wingedsheep.sdk.model.Deck
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

/**
 * Trinisphere (DST #154) — {3} Artifact.
 *
 * "As long as this artifact is untapped, each spell that would cost less than three mana to
 * cast costs three mana to cast."
 *
 * The floor is a claim about the *assembled total*, so the tests price casts, not effects:
 *
 * 1. A {1} spell under the floor cannot be cast for 2 and can be cast for 3 — the shortfall
 *    rides as generic ([CostModification.MinimumMana]).
 * 2. The printed example: a {1}{B} spell becomes {2}{B}, so 1 generic + 1 black is not enough
 *    but 3 mana in any mix is.
 * 3. A spell that already reaches three is untouched — the floor is a minimum, never a set.
 * 4. Tapping the sphere lifts it: the same {1} spell casts for 2 while Trinisphere is tapped.
 * 5. "Each spell" is everyone's: an opponent's cheap cast is floored too.
 *
 * The cast is the observation: [GameTestDriver.castSpell] routes through the cost calculator's
 * validation, so "not enough mana" is the floor being charged, and a resolved permanent is the
 * floor being paid.
 */
class TrinisphereScenarioTest : FunSpec({

    /** {1} Creature — the spell the floor lifts to {3}. */
    val cheapBear = CardDefinition.creature(
        name = "Floor Test Bear",
        manaCost = ManaCost.parse("{1}"),
        subtypes = setOf(Subtype("Bear")),
        power = 2,
        toughness = 2,
    )

    /** {1}{B} Creature — the printed example's shape, {1}{B} → {2}{B}. */
    val cheapProbe = CardDefinition.creature(
        name = "Floor Test Probe",
        manaCost = ManaCost.parse("{1}{B}"),
        subtypes = setOf(Subtype("Probe")),
        power = 1,
        toughness = 1,
    )

    /** {3} Creature — already at the floor; untouched by it. */
    val threeDrop = CardDefinition.creature(
        name = "Floor Test Three Drop",
        manaCost = ManaCost.parse("{3}"),
        subtypes = setOf(Subtype("Bear")),
        power = 3,
        toughness = 3,
    )

    fun newDriver(): GameTestDriver {
        val driver = GameTestDriver()
        driver.registerCards(TestCards.all + listOf(Trinisphere, cheapBear, cheapProbe, threeDrop))
        driver.initMirrorMatch(deck = Deck.of("Mountain" to 40), skipMulligans = true, startingPlayer = 0)
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN)
        return driver
    }

    test("a spell under the floor costs three: 2 mana is refused, 3 mana casts it") {
        val driver = newDriver()
        driver.putPermanentOnBattlefield(driver.player1, "Trinisphere")

        val bear = driver.putCardInHand(driver.player1, "Floor Test Bear")
        driver.giveColorlessMana(driver.player1, 2)
        withClue("{1} under a {3} floor cannot be cast for its printed 2") {
            driver.castSpell(driver.player1, bear).error shouldNotBe null
        }

        driver.giveColorlessMana(driver.player1, 1)
        withClue("the shortfall is generic: 3 mana casts it") {
            driver.castSpell(driver.player1, bear).error shouldBe null
        }
        var rounds = 0
        while (bear in driver.state.stack && rounds < 6) {
            driver.bothPass()
            rounds++
        }
        driver.findPermanent(driver.player1, "Floor Test Bear") shouldNotBe null
    }

    test("the printed example: {1}{B} becomes {2}{B}, paid in any mix reaching three") {
        val driver = newDriver()
        driver.putPermanentOnBattlefield(driver.player1, "Trinisphere")

        val probe = driver.putCardInHand(driver.player1, "Floor Test Probe")
        // 1 generic + 1 black = the printed cost, two mana: still under the floor.
        driver.giveColorlessMana(driver.player1, 1)
        driver.giveMana(driver.player1, Color.BLACK, 1)
        withClue("{1}{B} under the floor is not castable for {1}{B}") {
            driver.castSpell(driver.player1, probe).error shouldNotBe null
        }

        // The third mana may be any color or colorless — here colorless, proving the {2} half.
        driver.giveColorlessMana(driver.player1, 1)
        driver.castSpell(driver.player1, probe).error shouldBe null
    }

    test("a spell that already costs three is untouched") {
        val driver = newDriver()
        driver.putPermanentOnBattlefield(driver.player1, "Trinisphere")

        val big = driver.putCardInHand(driver.player1, "Floor Test Three Drop")
        driver.giveColorlessMana(driver.player1, 3)
        withClue("the floor is a minimum, never a set") {
            driver.castSpell(driver.player1, big).error shouldBe null
        }
    }

    test("tapping Trinisphere lifts the floor") {
        val driver = newDriver()
        val sphere = driver.putPermanentOnBattlefield(driver.player1, "Trinisphere")
        driver.tapPermanent(sphere)

        val bear = driver.putCardInHand(driver.player1, "Floor Test Bear")
        driver.giveColorlessMana(driver.player1, 2)
        withClue("as long as it is *untapped*: a tapped Trinisphere charges nothing") {
            driver.castSpell(driver.player1, bear).error shouldBe null
        }
    }

    test("the floor taxes every caster, not just its controller") {
        val driver = newDriver()
        driver.putPermanentOnBattlefield(driver.player1, "Trinisphere")

        // Move to the opponent's main phase: they cast, the sphere is mine.
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN, driver.player2)
        val bear = driver.putCardInHand(driver.player2, "Floor Test Bear")
        driver.giveColorlessMana(driver.player2, 2)
        withClue("\"each spell\" — the opponent's {1} cast is floored to {3} too") {
            driver.castSpell(driver.player2, bear).error shouldNotBe null
        }
    }
})
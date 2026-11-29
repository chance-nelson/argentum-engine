package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.core.CastSpell
import com.wingedsheep.engine.core.Outcome
import com.wingedsheep.engine.core.PaymentStrategy
import com.wingedsheep.engine.state.ZoneKey
import com.wingedsheep.engine.state.components.stack.ChosenTarget
import com.wingedsheep.engine.support.GameTestDriver
import com.wingedsheep.engine.support.TestCards
import com.wingedsheep.mtg.sets.definitions.isd.cards.PastInFlames
import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.model.Deck
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

/**
 * Past in Flames (ISD #155) — {3}{R} Sorcery.
 *
 * "Each instant and sorcery card in your graveyard gains flashback until end of turn. The flashback
 *  cost is equal to its mana cost.
 *  Flashback {4}{R}"
 *
 * The card is the per-card cost read, so that is what these tests pin. Every granted flashback is
 * read from **that card's** own mana cost, not from a shared cost and not from Past in Flames' own
 * {4}{R}: with one red mana in the pool a {R} Lightning Bolt casts from the graveyard and a {1}{B}
 * Doom Blade does not. A grant that read one amount for the whole group would fail that test in one
 * direction or the other.
 *
 * The grant also respects the three bounds the text implies: instants and sorceries in *your*
 * graveyard only, nothing that arrives after it resolves, and nothing after the turn ends.
 */
class PastInFlamesScenarioTest : FunSpec({

    fun newDriver(): GameTestDriver {
        val driver = GameTestDriver()
        driver.registerCards(TestCards.all)
        driver.registerCard(PastInFlames)
        driver.initMirrorMatch(deck = Deck.of("Mountain" to 40), skipMulligans = true, startingPlayer = 0)
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN)
        return driver
    }

    fun castPastInFlames(driver: GameTestDriver, me: com.wingedsheep.sdk.model.EntityId) {
        driver.giveMana(me, Color.RED, 4)
        val pif = driver.putCardInHand(me, "Past in Flames")
        driver.submit(
            CastSpell(me, pif, paymentStrategy = PaymentStrategy.FromPool)
        ).error shouldBe null
        driver.bothPass()
    }

    test("each instant and sorcery in your graveyard gains flashback; nothing else does") {
        val driver = newDriver()
        val me = driver.player1
        val opp = driver.player2

        val bolt = driver.putCardInGraveyard(me, "Lightning Bolt")
        val doomBlade = driver.putCardInGraveyard(me, "Doom Blade")
        val lions = driver.putCardInGraveyard(me, "Savannah Lions")
        val oppBolt = driver.putCardInGraveyard(opp, "Lightning Bolt")

        castPastInFlames(driver, me)

        val granted = driver.state.grantedKeywordAbilities.map { it.entityId }.toSet()
        (bolt in granted) shouldBe true
        (doomBlade in granted) shouldBe true
        withClue("a creature card is not an instant or sorcery") {
            (lions in granted) shouldBe false
        }
        withClue("your graveyard only") {
            (oppBolt in granted) shouldBe false
        }
    }

    test("the flashback cost is each card's own mana cost, not one shared cost") {
        val driver = newDriver()
        val me = driver.player1
        val opp = driver.player2

        val bolt = driver.putCardInGraveyard(me, "Lightning Bolt") // {R}
        val doomBlade = driver.putCardInGraveyard(me, "Doom Blade") // {1}{B}

        castPastInFlames(driver, me)

        // One red mana: enough for Bolt's own cost, not enough for Doom Blade's {1}{B}. If the grant
        // read a single amount for the whole graveyard, one of these two casts would go the wrong way.
        driver.giveMana(me, Color.RED, 1)
        withClue("Doom Blade's own cost is {1}{B}, which a single red mana cannot pay") {
            driver.submit(
                CastSpell(
                    me, doomBlade,
                    targets = listOf(ChosenTarget.Permanent(driver.putCreatureOnBattlefield(opp, "Savannah Lions"))),
                    useAlternativeCost = true,
                    paymentStrategy = PaymentStrategy.FromPool,
                )
            ).error shouldNotBe null
            driver.state.stack.size shouldBe 0
        }

        driver.submit(
            CastSpell(
                me, bolt,
                targets = listOf(ChosenTarget.Player(opp)),
                useAlternativeCost = true,
                paymentStrategy = PaymentStrategy.FromPool,
            )
        ).outcome shouldBe Outcome.Done
        driver.bothPass()

        withClue("Bolt cast for its own {R} resolves") {
            driver.getLifeTotal(opp) shouldBe 17
        }
        withClue("a card flashed back is exiled as it resolves") {
            driver.state.getZone(ZoneKey(me, Zone.EXILE)).contains(bolt) shouldBe true
        }
    }

    test("a card that reaches the graveyard after it resolves is not granted") {
        val driver = newDriver()
        val me = driver.player1
        val opp = driver.player2

        castPastInFlames(driver, me)

        val lions = driver.putCreatureOnBattlefield(me, "Savannah Lions")
        val bolt = driver.putCardInHand(me, "Lightning Bolt")
        driver.giveMana(me, Color.RED, 1)
        driver.submit(
            CastSpell(
                me, bolt,
                targets = listOf(ChosenTarget.Permanent(lions)),
                paymentStrategy = PaymentStrategy.FromPool,
            )
        ).error shouldBe null
        driver.bothPass() // Bolt resolves, kills the 1/1; both cards are in the graveyard now

        val granted = driver.state.grantedKeywordAbilities.map { it.entityId }.toSet()
        withClue("the gather happened as Past in Flames resolved, not later") {
            (lions in granted) shouldBe false
            (bolt in granted) shouldBe false
        }
    }

    test("the grant ends at end of turn") {
        val driver = newDriver()
        val me = driver.player1

        val bolt = driver.putCardInGraveyard(me, "Lightning Bolt")

        castPastInFlames(driver, me)
        driver.state.grantedKeywordAbilities.any { it.entityId == bolt } shouldBe true

        driver.passPriorityUntil(Step.UPKEEP, maxPasses = 300)
        driver.state.grantedKeywordAbilities.any { it.entityId == bolt } shouldBe false
    }

    test("Past in Flames' own flashback is {4}{R} and re-runs the grant") {
        val driver = newDriver()
        val me = driver.player1

        val bolt = driver.putCardInGraveyard(me, "Lightning Bolt")
        val pif = driver.putCardInGraveyard(me, "Past in Flames")

        driver.state.grantedKeywordAbilities.any { it.entityId == bolt } shouldBe false

        driver.giveMana(me, Color.RED, 5) // {4}{R}
        driver.submit(
            CastSpell(
                me, pif,
                useAlternativeCost = true,
                paymentStrategy = PaymentStrategy.FromPool,
            )
        ).outcome shouldBe Outcome.Done
        driver.bothPass()

        withClue("the second copy of the effect runs from the graveyard") {
            driver.state.grantedKeywordAbilities.any { it.entityId == bolt } shouldBe true
        }
        withClue("flashed back, it is exiled") {
            driver.state.getZone(ZoneKey(me, Zone.EXILE)).contains(pif) shouldBe true
        }
    }
})

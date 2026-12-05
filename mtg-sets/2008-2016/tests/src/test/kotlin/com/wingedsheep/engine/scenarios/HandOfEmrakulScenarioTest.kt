package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.core.AlternativeCostType
import com.wingedsheep.engine.core.CastSpell
import com.wingedsheep.engine.core.PaymentStrategy
import com.wingedsheep.engine.state.ZoneKey
import com.wingedsheep.engine.state.components.identity.CardComponent
import com.wingedsheep.engine.support.GameTestDriver
import com.wingedsheep.engine.support.TestCards
import com.wingedsheep.mtg.sets.definitions.roe.cards.HandOfEmrakul
import com.wingedsheep.mtg.sets.tokens.PredefinedTokens
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.model.Deck
import com.wingedsheep.sdk.model.EntityId
import com.wingedsheep.sdk.scripting.AdditionalCostPayment
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

/**
 * Hand of Emrakul (ROE #5) — {9}, 7/7 Eldrazi with "You may sacrifice four Eldrazi Spawn rather
 * than pay this spell's mana cost" and Annihilator 1.
 *
 * The alternative cost is the whole point of the card and the whole point of this test. Its price is
 * four permanents that carry both "Eldrazi" and "Spawn" — the two subtypes the predefined token
 * actually has — and nothing else, so two things can only be checked by paying it: that a legal
 * payment of four Spawns is accepted for a nine-mana spell with an empty mana pool, and that three
 * Spawns plus one ordinary creature is not. The second case is the filter, and a cast that only
 * looked like a sacrifice cost would pass the first case and fail it.
 */
class HandOfEmrakulScenarioTest : FunSpec({

    fun newDriver(): GameTestDriver {
        val driver = GameTestDriver()
        driver.registerCards(TestCards.all + listOf(HandOfEmrakul, PredefinedTokens.EldraziSpawn))
        driver.initMirrorMatch(deck = Deck.of("Swamp" to 40), skipMulligans = true, startingPlayer = 0)
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN)
        return driver
    }

    fun forSpawnCost(driver: GameTestDriver, caster: EntityId, spell: EntityId, paid: List<EntityId>) =
        driver.submit(
            CastSpell(
                playerId = caster,
                cardId = spell,
                useAlternativeCost = true,
                alternativeCostType = AlternativeCostType.SELF_ALTERNATIVE,
                additionalCostPayment = AdditionalCostPayment(sacrificedPermanents = paid),
                paymentStrategy = PaymentStrategy.FromPool,
            )
        )

    fun spawnTokens(driver: GameTestDriver, owner: EntityId): List<EntityId> =
        driver.state.getZone(ZoneKey(owner, Zone.BATTLEFIELD)).filter { id ->
            val card = driver.state.getEntity(id)?.get<CardComponent>()
            card?.name == "Eldrazi Spawn"
        }

    test("four Eldrazi Spawn pay the alternative cost and the Hand arrives") {
        val driver = newDriver()
        val me = driver.player1
        val paid = List(4) { driver.putCreatureOnBattlefield(me, "Eldrazi Spawn") }
        val spell = driver.putCardInHand(me, "Hand of Emrakul")

        forSpawnCost(driver, me, spell, paid).error shouldBe null
        var rounds = 0
        while (spell in driver.state.stack && rounds < 6) {
            driver.bothPass()
            rounds++
        }

        withClue("the four Spawns paid the cost and are gone") {
            spawnTokens(driver, me).size shouldBe 0
        }
        withClue("a nine-mana Eldrazi is on the battlefield with an empty mana pool") {
            driver.findPermanent(me, "Hand of Emrakul") shouldNotBe null
        }
    }

    test("three Eldrazi Spawn and one other creature do not pay it") {
        val driver = newDriver()
        val me = driver.player1
        val spawns = List(3) { driver.putCreatureOnBattlefield(me, "Eldrazi Spawn") }
        val bear = driver.putCreatureOnBattlefield(me, "Grizzly Bears")
        val spell = driver.putCardInHand(me, "Hand of Emrakul")

        forSpawnCost(driver, me, spell, spawns + bear).error shouldNotBe null

        withClue("the Hand stays in hand — a non-Spawn cannot fill the fourth slot") {
            driver.findPermanent(me, "Hand of Emrakul") shouldBe null
            (spell in driver.state.getHand(me)) shouldBe true
        }
        withClue("and nothing was sacrificed") {
            spawnTokens(driver, me).size shouldBe 3
            driver.findPermanent(me, "Grizzly Bears") shouldNotBe null
        }
    }
})

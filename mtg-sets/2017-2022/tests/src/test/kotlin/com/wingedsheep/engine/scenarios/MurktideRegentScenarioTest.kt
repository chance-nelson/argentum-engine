package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.core.CastSpell
import com.wingedsheep.engine.core.PaymentStrategy
import com.wingedsheep.engine.state.components.battlefield.CountersComponent
import com.wingedsheep.engine.state.components.stack.ChosenTarget
import com.wingedsheep.engine.support.GameTestDriver
import com.wingedsheep.engine.support.TestCards
import com.wingedsheep.mtg.sets.definitions.mh2.cards.MurktideRegent
import com.wingedsheep.sdk.core.CounterType
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Deck
import com.wingedsheep.sdk.model.EntityId
import com.wingedsheep.sdk.scripting.AlternativePaymentChoice
import com.wingedsheep.sdk.scripting.GameObjectFilter
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

/**
 * Murktide Regent (MH2 #52) — {5}{U}{U} 3/3 Dragon, Delve, Flying.
 *
 * Two readings of the delve payment, and they answer different questions:
 *
 * 1. **Enters-with count** — "for each instant and sorcery card exiled with it". The payment
 *    record is type-agnostic (any card can be delved), so the narrowing lives in the read:
 *    `CastChoice(DELVED_CARDS, filter = InstantOrSorcery)`. Test 1 delves two instants/sorceries
 *    and two creatures and demands exactly two counters; an implementation that counted the whole
 *    record passes test 2's setup and fails test 1, and one that counted only creatures passes
 *    nothing. Test 2 is the complement: a delve of only creature cards enters at zero.
 *
 * 2. **Graveyard-departure trigger** — "Whenever an instant or sorcery card leaves your
 *    graveyard". Per-card wording over `changesZone(from = GRAVEYARD)`, scoped to the controller's
 *    own graveyard. Test 3 fires it with a real exile; test 4 is the type negative (a creature
 *    leaving does nothing); test 5 is the ownership negative (an instant leaving an *opponent's*
 *    graveyard does nothing).
 *
 * The casts run through the real delve payment
 * ([AlternativePaymentChoice] with `delvedCards`), so the counters are read off a permanent that
 * actually entered — the enters-with replacement is the path under test.
 */
class MurktideRegentScenarioTest : FunSpec({

    /** An instant and a sorcery for the graveyard — the two card types the count admits. */
    val testBolt = card("Murktide Test Bolt") {
        manaCost = "{R}"
        typeLine = "Instant"
        oracleText = "Murktide Test Bolt deals 2 damage to any target."
    }

    val testRitual = card("Murktide Test Ritual") {
        manaCost = "{1}{U}"
        typeLine = "Sorcery"
        oracleText = "Draw a card."
    }

    /** A creature for the graveyard — the type both readings must exclude. */
    val testBear = card("Murktide Test Bear") {
        manaCost = "{1}{G}"
        typeLine = "Creature — Bear"
        power = 2
        toughness = 2
        oracleText = "Murktide Test Bear is a 2/2 Bear."
    }

    /**
     * The exile that makes a graveyard card "leave": a {1} sorcery that exiles a target card in
     * its controller's graveyard. Its own effect is irrelevant; only the zone change it causes is.
     */
    val testGrudge = card("Murktide Test Grudge") {
        manaCost = "{1}"
        typeLine = "Sorcery"
        oracleText = "Exile target card in your graveyard."
        spell {
            val target = target(
                TargetFilter(GameObjectFilter.Any.ownedByYou(), zone = Zone.GRAVEYARD)
            )
            effect = Effects.Move(target, Zone.EXILE, fromZone = Zone.GRAVEYARD)
        }
    }

    fun newDriver(): GameTestDriver {
        val driver = GameTestDriver()
        driver.registerCards(TestCards.all + listOf(MurktideRegent, testBolt, testRitual, testBear, testGrudge))
        driver.initMirrorMatch(deck = Deck.of("Island" to 40), skipMulligans = true, startingPlayer = 0)
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN)
        return driver
    }

    fun plusOneCounters(driver: GameTestDriver, entityId: EntityId): Int =
        driver.state.getEntity(entityId)?.get<CountersComponent>()?.getCount(CounterType.PLUS_ONE_PLUS_ONE) ?: 0

    /** Cast [card] for [player] with exactly [delve] exiled from the graveyard, and resolve it. */
    fun castDelving(driver: GameTestDriver, player: EntityId, card: EntityId, delve: List<EntityId>) {
        repeat(7) { driver.putLandOnBattlefield(player, "Island") }
        driver.submit(
            CastSpell(
                playerId = player,
                cardId = card,
                paymentStrategy = PaymentStrategy.AutoPay,
                alternativePayment = AlternativePaymentChoice(delvedCards = delve),
            )
        ).error shouldBe null
        var rounds = 0
        while (card in driver.state.stack && rounds < 6) {
            driver.bothPass()
            rounds++
        }
    }

    test("enters with a +1/+1 counter for each instant and sorcery card exiled with it") {
        val driver = newDriver()
        val regent = driver.putCardInHand(driver.player1, "Murktide Regent")
        val bolt = driver.putCardInGraveyard(driver.player1, "Murktide Test Bolt")
        val ritual = driver.putCardInGraveyard(driver.player1, "Murktide Test Ritual")
        val bear1 = driver.putCardInGraveyard(driver.player1, "Murktide Test Bear")
        val bear2 = driver.putCardInGraveyard(driver.player1, "Murktide Test Bear")

        castDelving(driver, driver.player1, regent, listOf(bolt, ritual, bear1, bear2))

        val permanent = driver.findPermanent(driver.player1, "Murktide Regent")
        permanent shouldNotBe null
        // Two instants/sorceries among the four delved; the two bears pay but do not count.
        plusOneCounters(driver, permanent!!) shouldBe 2
    }

    test("a delve of only creature cards enters with no counters") {
        val driver = newDriver()
        val regent = driver.putCardInHand(driver.player1, "Murktide Regent")
        val bear1 = driver.putCardInGraveyard(driver.player1, "Murktide Test Bear")
        val bear2 = driver.putCardInGraveyard(driver.player1, "Murktide Test Bear")

        castDelving(driver, driver.player1, regent, listOf(bear1, bear2))

        val permanent = driver.findPermanent(driver.player1, "Murktide Regent")
        permanent shouldNotBe null
        plusOneCounters(driver, permanent!!) shouldBe 0
    }

    test("an instant or sorcery card leaving your graveyard puts a +1/+1 counter on it") {
        val driver = newDriver()
        driver.putPermanentOnBattlefield(driver.player1, "Murktide Regent")
        val bolt = driver.putCardInGraveyard(driver.player1, "Murktide Test Bolt")
        val grudge = driver.putCardInHand(driver.player1, "Murktide Test Grudge")
        driver.giveColorlessMana(driver.player1, 2)

        driver.castSpellWithTargets(
            driver.player1, grudge,
            listOf(ChosenTarget.Card(bolt, driver.player1, Zone.GRAVEYARD))
        ).error shouldBe null
        // Resolve the grudge, then Murktide's departure trigger above it.
        var rounds = 0
        while (driver.state.stack.isNotEmpty() && rounds < 8) {
            driver.bothPass()
            rounds++
        }

        driver.state.getZone(com.wingedsheep.engine.state.ZoneKey(driver.player1, Zone.GRAVEYARD))
            .contains(bolt) shouldBe false
        val regent = driver.findPermanent(driver.player1, "Murktide Regent")!!
        plusOneCounters(driver, regent) shouldBe 1
    }

    test("a creature card leaving your graveyard does not trigger it") {
        val driver = newDriver()
        driver.putPermanentOnBattlefield(driver.player1, "Murktide Regent")
        val bear = driver.putCardInGraveyard(driver.player1, "Murktide Test Bear")
        val grudge = driver.putCardInHand(driver.player1, "Murktide Test Grudge")
        driver.giveColorlessMana(driver.player1, 2)

        driver.castSpellWithTargets(
            driver.player1, grudge,
            listOf(ChosenTarget.Card(bear, driver.player1, Zone.GRAVEYARD))
        ).error shouldBe null
        var rounds = 0
        while (driver.state.stack.isNotEmpty() && rounds < 8) {
            driver.bothPass()
            rounds++
        }

        val regent = driver.findPermanent(driver.player1, "Murktide Regent")!!
        plusOneCounters(driver, regent) shouldBe 0
    }

    test("an instant or sorcery card leaving an opponent's graveyard does not trigger it") {
        val driver = newDriver()
        driver.putPermanentOnBattlefield(driver.player1, "Murktide Regent")
        // Move to the opponent's main phase: they cast the exile, the Regent is mine.
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN, driver.player2)
        val bolt = driver.putCardInGraveyard(driver.player2, "Murktide Test Bolt")
        val grudge = driver.putCardInHand(driver.player2, "Murktide Test Grudge")
        driver.giveColorlessMana(driver.player2, 2)

        driver.castSpellWithTargets(
            driver.player2, grudge,
            listOf(ChosenTarget.Card(bolt, driver.player2, Zone.GRAVEYARD))
        ).error shouldBe null
        var rounds = 0
        while (driver.state.stack.isNotEmpty() && rounds < 8) {
            driver.bothPass()
            rounds++
        }

        val regent = driver.findPermanent(driver.player1, "Murktide Regent")!!
        plusOneCounters(driver, regent) shouldBe 0
    }
})
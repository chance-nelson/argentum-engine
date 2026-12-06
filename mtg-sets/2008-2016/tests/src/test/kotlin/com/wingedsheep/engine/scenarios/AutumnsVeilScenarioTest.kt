package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.state.ZoneKey
import com.wingedsheep.engine.support.GameTestDriver
import com.wingedsheep.engine.support.TestCards
import com.wingedsheep.mtg.sets.definitions.m11.cards.AutumnsVeil
import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.ManaCost
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.core.Subtype
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.CardDefinition
import com.wingedsheep.sdk.model.CardScript
import com.wingedsheep.sdk.model.Deck
import com.wingedsheep.sdk.model.EntityId
import com.wingedsheep.sdk.scripting.effects.CounterEffect
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter
import com.wingedsheep.sdk.scripting.targets.TargetObject
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

/**
 * Autumn's Veil (M11 #162) — {G} Instant.
 *
 * "Spells you control can't be countered by blue or black spells this turn, and creatures you
 * control can't be the targets of blue or black spells this turn."
 *
 * The counter half is the new vocabulary: [com.wingedsheep.sdk.scripting.GrantCantBeCountered]
 * with its `counteredBy` axis, granted to the caster for the turn. Three facts pin the axis, and
 * each test breaks a different wrong implementation:
 *
 * 1. A **blue counter spell** fails against your spell, and the countering spell still resolves
 *    (the card's fourth ruling: only the counter part does nothing) — test 1.
 * 2. A **red counter spell** still counters — an implementation that read the *countered* spell's
 *    colour, or ignored the filter entirely, fails here — test 2.
 * 3. A **blue ability** still counters — the card says "spells", and the 2010-08-15 ruling says
 *    the veil "has no effect on abilities"; the shield narrows to counter *spells*, never to
 *    abilities of matching-colour sources — test 3.
 *
 * Test 4 is the "you control" half of the filter: the shield covers your spells, so the opponent's
 * spells stay counterable by your own blue spells.
 */
class AutumnsVeilScenarioTest : FunSpec({

    /** {R} Instant — "Counter target spell." The red counter the veil must not stop. */
    val redCounter = CardDefinition.instant(
        name = "Veil Test Red Counter",
        manaCost = ManaCost.parse("{R}"),
        oracleText = "Counter target spell.",
        script = CardScript.spell(
            effect = CounterEffect(),
            TargetObject(filter = TargetFilter.SpellOnStack)
        )
    )

    /**
     * A blue source whose {U} ability counters a spell — the ruling-7 shape: an ability, never a
     * spell, so the shield (which names blue or black *spells*) leaves it standing.
     */
    val blueAbilityCounter = card("Veil Test Blue Ability") {
        manaCost = "{1}{U}"
        typeLine = "Creature — Test"
        power = 2
        toughness = 2
        oracleText = "{U}: Counter target spell."
        activatedAbility {
            cost = Costs.Mana("{U}")
            target(TargetFilter.SpellOnStack)
            effect = Effects.CounterSpell()
            description = "{U}: Counter target spell."
        }
    }

    fun newDriver(): GameTestDriver {
        val driver = GameTestDriver()
        driver.registerCards(TestCards.all + listOf(AutumnsVeil, redCounter, blueAbilityCounter))
        driver.initMirrorMatch(deck = Deck.of("Forest" to 40), skipMulligans = true, startingPlayer = 0)
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN)
        return driver
    }

    fun castVeil(driver: GameTestDriver, player: EntityId) {
        val veil = driver.putCardInHand(player, "Autumn's Veil")
        driver.giveMana(player, Color.GREEN, 1)
        driver.castSpell(player, veil).error shouldBe null
        var rounds = 0
        while (veil in driver.state.stack && rounds < 6) {
            driver.bothPass()
            rounds++
        }
        driver.findCardInHand(player, "Autumn's Veil") shouldBe null
    }

    fun inGraveyard(driver: GameTestDriver, owner: EntityId, card: EntityId): Boolean =
        card in driver.state.getZone(ZoneKey(owner, Zone.GRAVEYARD))

    /**
     * Cast the lions for player1, let [counter] answer from the opponent's hand while the lions
     * are on the stack, then resolve both. Priority travels the way the rules send it: the caster
     * passes, the responder casts, everyone passes.
     */
    fun castLionsIntoAnswer(driver: GameTestDriver, counter: EntityId): EntityId {
        val me = driver.player1
        val lions = driver.putCardInHand(me, "Savannah Lions")
        driver.giveMana(me, Color.WHITE, 1)
        driver.castSpell(me, lions).error shouldBe null
        driver.passPriority(me)

        driver.submit(
            com.wingedsheep.engine.core.CastSpell(
                playerId = driver.player2,
                cardId = counter,
                targets = listOf(com.wingedsheep.engine.state.components.stack.ChosenTarget.Spell(lions)),
                paymentStrategy = com.wingedsheep.engine.core.PaymentStrategy.FromPool,
            )
        ).error shouldBe null

        var rounds = 0
        while (driver.state.stack.isNotEmpty() && rounds < 8) {
            driver.bothPass()
            rounds++
        }
        return lions
    }

    test("a blue counter spell cannot counter your spell, and still resolves") {
        val driver = newDriver()
        castVeil(driver, driver.player1)
        val counterspell = driver.putCardInHand(driver.player2, "Counterspell")
        driver.giveMana(driver.player2, Color.BLUE, 2)

        val lions = castLionsIntoAnswer(driver, counterspell)

        withClue("the veil stops the counter, not the countering spell") {
            driver.findPermanent(driver.player1, "Savannah Lions") shouldNotBe null
            inGraveyard(driver, driver.player1, lions) shouldBe false
            // The blue Counterspell resolved — only its counter part did nothing.
            inGraveyard(driver, driver.player2, counterspell) shouldBe true
        }
    }

    test("a red counter spell still counters your spell") {
        val driver = newDriver()
        castVeil(driver, driver.player1)
        val red = driver.putCardInHand(driver.player2, "Veil Test Red Counter")
        driver.giveMana(driver.player2, Color.RED, 1)

        val lions = castLionsIntoAnswer(driver, red)

        withClue("the shield names blue and black; a red counter lands") {
            driver.findPermanent(driver.player1, "Savannah Lions") shouldBe null
            inGraveyard(driver, driver.player1, lions) shouldBe true
        }
    }

    test("an ability of a blue source still counters your spell") {
        val driver = newDriver()
        castVeil(driver, driver.player1)
        driver.putCreatureOnBattlefield(driver.player2, "Veil Test Blue Ability")
        driver.giveMana(driver.player2, Color.BLUE, 1)

        val me = driver.player1
        val lions = driver.putCardInHand(me, "Savannah Lions")
        driver.giveMana(me, Color.WHITE, 1)
        driver.castSpell(me, lions).error shouldBe null
        driver.passPriority(me)

        val source = driver.findPermanent(driver.player2, "Veil Test Blue Ability")!!
        val abilityId = driver.cardRegistry.requireCard("Veil Test Blue Ability")
            .activatedAbilities.first().id
        driver.submit(
            com.wingedsheep.engine.core.ActivateAbility(
                playerId = driver.player2,
                sourceId = source,
                abilityId = abilityId,
                targets = listOf(
                    com.wingedsheep.engine.state.components.stack.ChosenTarget.Spell(lions)
                ),
                paymentStrategy = com.wingedsheep.engine.core.PaymentStrategy.FromPool,
            )
        ).error shouldBe null
        var rounds = 0
        while (driver.state.stack.isNotEmpty() && rounds < 8) {
            driver.bothPass()
            rounds++
        }

        withClue("the 2010-08-15 ruling: the veil has no effect on abilities") {
            driver.findPermanent(driver.player1, "Savannah Lions") shouldBe null
            inGraveyard(driver, me, lions) shouldBe true
        }
    }

    test("the shield covers your spells only — an opponent's spell stays counterable") {
        val driver = newDriver()
        castVeil(driver, driver.player1)

        // Move to the opponent's main phase: they cast, you answer with your own blue spell.
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN, driver.player2)
        val theirLions = driver.putCardInHand(driver.player2, "Savannah Lions")
        driver.giveMana(driver.player2, Color.WHITE, 1)
        driver.castSpell(driver.player2, theirLions).error shouldBe null
        driver.passPriority(driver.player2)

        val counterspell = driver.putCardInHand(driver.player1, "Counterspell")
        driver.giveMana(driver.player1, Color.BLUE, 2)
        driver.submit(
            com.wingedsheep.engine.core.CastSpell(
                playerId = driver.player1,
                cardId = counterspell,
                targets = listOf(com.wingedsheep.engine.state.components.stack.ChosenTarget.Spell(theirLions)),
                paymentStrategy = com.wingedsheep.engine.core.PaymentStrategy.FromPool,
            )
        ).error shouldBe null

        var rounds = 0
        while (driver.state.stack.isNotEmpty() && rounds < 8) {
            driver.bothPass()
            rounds++
        }

        withClue("\"Spells you control\" — the opponent's lions are not covered") {
            driver.findPermanent(driver.player2, "Savannah Lions") shouldBe null
            inGraveyard(driver, driver.player2, theirLions) shouldBe true
        }
    }
})
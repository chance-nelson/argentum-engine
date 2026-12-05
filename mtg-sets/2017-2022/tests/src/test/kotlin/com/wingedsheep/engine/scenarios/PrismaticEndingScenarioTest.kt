package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.core.CastSpell
import com.wingedsheep.engine.core.PaymentStrategy
import com.wingedsheep.engine.state.ZoneKey
import com.wingedsheep.engine.state.components.stack.ChosenTarget
import com.wingedsheep.engine.support.GameTestDriver
import com.wingedsheep.engine.support.TestCards
import com.wingedsheep.mtg.sets.definitions.mh2.cards.PrismaticEnding
import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.model.Deck
import com.wingedsheep.sdk.model.EntityId
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

/**
 * Prismatic Ending (MH2 #25) — {X}{W}, Sorcery.
 *
 * "Converge — Exile target nonland permanent if its mana value is less than or equal to the number
 * of colors of mana spent to cast this spell."
 *
 * What this card has and `SunderingArchaic` does not is the position of the gate. Sundering Archaic
 * reads "exile target nonland permanent … *with* mana value less than or equal to …", which is a
 * targeting restriction, so it carries
 * [com.wingedsheep.sdk.scripting.predicates.CardPredicate.ManaValueAtMostColorsSpent] on its target.
 * Prismatic Ending reads "…**if** its mana value is…", which is an effect condition, and its own
 * ruling spells the difference out: "The mana value is not a targeting condition. It is checked only
 * as the spell resolves." Test 2 is that ruling: a 2-mana permanent is a legal target for a
 * one-color cast, so the spell resolves and the permanent is simply still there. With the gate on the
 * target instead of in the effect, that cast would have been refused outright — the one outcome that
 * separates the two readings.
 *
 * Tests 1 and 3 are the boundary on both sides of "or equal to": two colors exile a 2-mana permanent
 * and leave a 3-mana one. Test 4 pins the read as *colors* rather than pips from inside a condition,
 * which is worth its own check because a condition resolves an amount through a different path than
 * the effect beside it — this batch found a counter gate reading zero where the same amount read
 * correctly in an effect.
 */
class PrismaticEndingScenarioTest : FunSpec({

    fun newDriver(): GameTestDriver {
        val driver = GameTestDriver()
        driver.registerCards(TestCards.all + listOf(PrismaticEnding))
        driver.initMirrorMatch(deck = Deck.of("Plains" to 40), skipMulligans = true, startingPlayer = 0)
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN)
        return driver
    }

    /**
     * Cast Prismatic Ending with [x] as X at [permanent], paying only what is already in the pool,
     * then pass until the spell leaves the stack so the caller reads the effect, not a pending spell.
     */
    fun castEnding(driver: GameTestDriver, x: Int, permanent: EntityId): EntityId {
        val caster = driver.player1
        val spell = driver.putCardInHand(caster, "Prismatic Ending")
        driver.submit(
            CastSpell(
                caster, spell,
                targets = listOf(ChosenTarget.Permanent(permanent)),
                xValue = x,
                paymentStrategy = PaymentStrategy.FromPool,
            )
        ).error shouldBe null
        var rounds = 0
        while (spell in driver.state.stack && rounds < 6) {
            driver.bothPass()
            rounds++
        }
        return spell
    }

    fun inExile(driver: GameTestDriver, owner: EntityId, permanent: EntityId): Boolean =
        permanent in driver.state.getZone(ZoneKey(owner, Zone.EXILE))

    test("two colors spent exile a permanent whose mana value equals that count") {
        val driver = newDriver()
        val me = driver.player1
        val golem = driver.putCreatureOnBattlefield(me, "Artifact Creature") // {2}, mana value 2
        // {X}{W} with X = 1 is {1}{W}: the {W} paid white, the generic pip paid green → 2 colors.
        driver.giveMana(me, Color.WHITE, 1)
        driver.giveMana(me, Color.GREEN, 1)

        castEnding(driver, x = 1, permanent = golem)

        withClue("2 colors spent, mana value 2 → equal is within the limit") {
            inExile(driver, me, golem) shouldBe true
        }
    }

    test("two colors spent do not exile a permanent one mana value above that count") {
        val driver = newDriver()
        val me = driver.player1
        val myr = driver.putCreatureOnBattlefield(me, "Palladium Myr") // {3}, mana value 3
        driver.giveMana(me, Color.WHITE, 1)
        driver.giveMana(me, Color.GREEN, 1)

        castEnding(driver, x = 1, permanent = myr)

        withClue("3 is above 2 → the spell resolves and does nothing") {
            inExile(driver, me, myr) shouldBe false
            driver.findPermanent(me, "Palladium Myr") shouldNotBe null
        }
    }

    test("a 2-mana permanent is a legal target for a one-color cast, and the effect does nothing") {
        val driver = newDriver()
        val me = driver.player1
        val golem = driver.putCreatureOnBattlefield(me, "Artifact Creature")
        // X = 0 → the total cost is {W}: one color, less than the target's mana value.
        driver.giveMana(me, Color.WHITE, 1)

        val spell = castEnding(driver, x = 0, permanent = golem)

        withClue("the spell resolved, so the 2-mana permanent was a legal target") {
            (spell in driver.state.getZone(ZoneKey(me, Zone.GRAVEYARD))) shouldBe true
        }
        withClue("one color is below 2 → not exiled") {
            inExile(driver, me, golem) shouldBe false
            driver.findPermanent(me, "Artifact Creature") shouldNotBe null
        }
    }

    test("colorless mana spent on X adds no color") {
        val driver = newDriver()
        val me = driver.player1
        val golem = driver.putCreatureOnBattlefield(me, "Artifact Creature")
        // X = 2 → {2}{W}: three pips of mana spent, one color.
        driver.giveMana(me, Color.WHITE, 1)
        driver.giveColorlessMana(me, 2)

        castEnding(driver, x = 2, permanent = golem)

        withClue("colors, not pips: one color never reaches a mana value of 2") {
            inExile(driver, me, golem) shouldBe false
            driver.findPermanent(me, "Artifact Creature") shouldNotBe null
        }
    }
})

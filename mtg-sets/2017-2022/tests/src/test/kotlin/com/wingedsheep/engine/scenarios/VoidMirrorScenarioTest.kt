package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.state.ZoneKey
import com.wingedsheep.engine.support.GameTestDriver
import com.wingedsheep.engine.support.TestCards
import com.wingedsheep.mtg.sets.definitions.mh2.cards.VoidMirror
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
 * Void Mirror (MH2 #242) — {2}, Artifact.
 *
 * "Whenever a player casts a spell, if no colored mana was spent to cast it, counter that spell."
 *
 * The load-bearing fact is *what the cast was paid with*, not what the spell is. Tests 2 and 3 are
 * the pair that pins it: test 2 casts the same colorless card (Frogmite, {4}) that test 1 casts, and
 * the only thing that differs is the mana in the pool — colorless is countered, colored is not. An
 * implementation that asked the spell "are you colorless?" instead of reading its payment passes
 * test 1 and fails test 2. Test 3 covers the reverse confusion, so a colored spell paid normally is
 * never caught. Test 4 covers the other half of the trigger: "a player" is every player, so an
 * opponent's colorless-funded cast is countered by a mirror its controller does not even own. Test 5
 * is the control for the whole file — with no mirror on the battlefield the same cast resolves, so a
 * counter can only come from the card.
 *
 * Every cast here runs through [settle], not a bare pass cycle. A cast trigger sits on the stack
 * *above* its own spell (CR 603.3i), so one pass resolves the ability and leaves the spell waiting;
 * a test that stops there reads a still-on-the-stack spell as a countered one and passes every
 * counter case by accident while failing every not-countered case. [settle] passes until the spell
 * leaves the stack, and each case then reads where the spell went, so "countered" and "has not
 * resolved yet" cannot be confused.
 */
class VoidMirrorScenarioTest : FunSpec({

    fun newDriver(startingPlayer: Int = 0): GameTestDriver {
        val driver = GameTestDriver()
        driver.registerCards(TestCards.all)
        driver.registerCard(VoidMirror)
        driver.initMirrorMatch(
            deck = Deck.of("Mountain" to 40),
            skipMulligans = true,
            startingPlayer = startingPlayer,
        )
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN)
        return driver
    }

    /** Put Void Mirror onto the battlefield for [owner] without casting it, so it never self-triggers. */
    fun placeMirror(driver: GameTestDriver, owner: EntityId) {
        driver.putPermanentOnBattlefield(owner, "Void Mirror") shouldNotBe null
    }

    /**
     * Pass priority until [spell] leaves the stack — resolving the cast trigger above it first — so
     * the caller can read the cast's real outcome instead of an unresolved stack.
     */
    fun settle(driver: GameTestDriver, spell: EntityId) {
        var rounds = 0
        while (spell in driver.state.stack && rounds < 6) {
            driver.bothPass()
            rounds++
        }
    }

    fun inGraveyard(driver: GameTestDriver, owner: EntityId, spell: EntityId): Boolean =
        spell in driver.state.getZone(ZoneKey(owner, Zone.GRAVEYARD))

    /** Cast Frogmite ({4}, a colorless spell) for [caster] out of whatever is in the pool. */
    fun castFrogmite(driver: GameTestDriver, caster: EntityId): EntityId {
        val frogmite = driver.putCardInHand(caster, "Frogmite")
        driver.castSpell(caster, frogmite).error shouldBe null
        settle(driver, frogmite)
        return frogmite
    }

    test("a spell paid for with colorless mana is countered") {
        val driver = newDriver()
        val me = driver.player1
        placeMirror(driver, me)
        driver.giveColorlessMana(me, 4)

        val frogmite = castFrogmite(driver, me)

        withClue("colorless mana spent → the mirror counters the spell") {
            driver.findPermanent(me, "Frogmite") shouldBe null
            inGraveyard(driver, me, frogmite) shouldBe true
        }
    }

    test("the same colorless spell paid for with colored mana is NOT countered") {
        val driver = newDriver()
        val me = driver.player1
        placeMirror(driver, me)
        // {4} is generic: colored mana pays it legally. Nothing here changed about the spell.
        driver.giveMana(me, Color.RED, 4)

        val frogmite = castFrogmite(driver, me)

        withClue("colored mana spent on a colorless spell → no counter") {
            driver.findPermanent(me, "Frogmite") shouldNotBe null
            inGraveyard(driver, me, frogmite) shouldBe false
        }
    }

    test("a colored spell paid for with its own color is NOT countered") {
        val driver = newDriver()
        val me = driver.player1
        placeMirror(driver, me)
        driver.giveMana(me, Color.WHITE, 1)

        val lions = driver.putCardInHand(me, "Savannah Lions")
        driver.castSpell(me, lions).error shouldBe null
        settle(driver, lions)

        withClue("colored mana spent → the mirror leaves it alone") {
            driver.findPermanent(me, "Savannah Lions") shouldNotBe null
            inGraveyard(driver, me, lions) shouldBe false
        }
    }

    test("an opponent's colorless-funded cast is countered too") {
        val driver = newDriver()
        val me = driver.player1
        val opp = driver.player2
        placeMirror(driver, me)

        // Move to the opponent's main phase: they cast, the mirror is mine.
        driver.passPriorityUntil(Step.PRECOMBAT_MAIN, opp)
        driver.giveColorlessMana(opp, 4)

        val frogmite = castFrogmite(driver, opp)

        withClue("the trigger reads every player, not just the mirror's controller") {
            driver.findPermanent(opp, "Frogmite") shouldBe null
            inGraveyard(driver, opp, frogmite) shouldBe true
        }
    }

    test("without the mirror on the battlefield the same cast resolves") {
        val driver = newDriver()
        val me = driver.player1
        driver.giveColorlessMana(me, 4)

        val frogmite = castFrogmite(driver, me)

        withClue("colorless payment is legal on its own — only the mirror counters it") {
            driver.findPermanent(me, "Frogmite") shouldNotBe null
            inGraveyard(driver, me, frogmite) shouldBe false
        }
    }
})

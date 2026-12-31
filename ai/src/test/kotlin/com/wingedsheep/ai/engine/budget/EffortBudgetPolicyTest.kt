package com.wingedsheep.ai.engine.budget

import com.wingedsheep.engine.legalactions.LegalAction
import com.wingedsheep.engine.state.GameState
import com.wingedsheep.sdk.model.EntityId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class EffortBudgetPolicyTest : FunSpec({
    val state = GameState()
    val seat = EntityId("seat")

    test("nominal effort preserves the profile quotas without either clock stop") {
        val policy = EffortBudgetPolicy(16, LegacyBudgetPolicy)
        val action = policy.budgetFor(state, seat, emptyList())
        val decision = policy.budgetForDecision(state, seat)

        for (budget in listOf(action, decision)) {
            budget.allowances shouldBe SearchAllowances.LEGACY
            budget.effort shouldBe 16
            budget.expired() shouldBe false
            budget.combatExpired() shouldBe false
        }
    }

    test("effort scales positive quotas and retains the profile tier and zero allowances") {
        val base = SearchAllowances.LEGACY.copy(blockSimulations = 0, rolloutPlayouts = 0)
        val delegate = object : BudgetPolicy {
            override fun budgetFor(
                state: GameState, playerId: EntityId, meaningfulActions: List<LegalAction>,
            ) = DecisionBudget(BudgetTier.CRITICAL, base, 1, startNanos = 0)

            override fun budgetForDecision(state: GameState, playerId: EntityId) =
                budgetFor(state, playerId, emptyList())
        }

        val small = EffortBudgetPolicy(1, delegate).budgetForDecision(state, seat)
        val large = EffortBudgetPolicy(32, delegate).budgetForDecision(state, seat)
        small.tier shouldBe BudgetTier.CRITICAL
        small.allowances.targetCandidates shouldBe 1
        small.allowances.attackSearchIterations shouldBe 1
        small.allowances.blockSimulations shouldBe 0
        large.allowances.targetCandidates shouldBe 16
        large.allowances.attackSearchIterations shouldBe 6
        large.allowances.rolloutPlayouts shouldBe 0
        large.expired() shouldBe false
    }

    test("invalid effort fails instead of selecting a time-limited fallback") {
        for (effort in listOf(Int.MIN_VALUE, -1, 0, 1025, Int.MAX_VALUE)) {
            shouldThrow<IllegalArgumentException> { EffortBudgetPolicy(effort, LegacyBudgetPolicy) }
        }
    }
})

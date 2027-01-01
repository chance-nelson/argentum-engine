package com.wingedsheep.ai.engine.budget

import com.wingedsheep.engine.legalactions.LegalAction
import com.wingedsheep.engine.state.GameState
import com.wingedsheep.sdk.model.EntityId

/**
 * REPLAY-v1: scale a profile's existing per-decision work quotas, never its wall-clock allowance.
 * The delegate retains tier selection and heuristics; nominal effort 16 retains its search counts.
 * Positive quotas round to the nearest integer (half up), with a floor of one; zero stays zero.
 */
class EffortBudgetPolicy(
    val effort: Int,
    private val delegate: BudgetPolicy,
) : BudgetPolicy {
    init {
        require(effort in 1..MAX_EFFORT) { "effort must be between 1 and $MAX_EFFORT" }
    }

    override fun budgetFor(
        state: GameState,
        playerId: EntityId,
        meaningfulActions: List<LegalAction>,
    ): DecisionBudget = fixedWork(delegate.budgetFor(state, playerId, meaningfulActions))

    override fun budgetForDecision(state: GameState, playerId: EntityId): DecisionBudget =
        fixedWork(delegate.budgetForDecision(state, playerId))

    private fun fixedWork(base: DecisionBudget): DecisionBudget {
        val allowances = base.allowances.copy(
            targetCandidates = scaled(base.allowances.targetCandidates),
            blockSimulations = scaled(base.allowances.blockSimulations),
            attackSearchIterations = scaled(base.allowances.attackSearchIterations),
            rolloutPlayouts = scaled(base.allowances.rolloutPlayouts),
        )

        return DecisionBudget(base.tier, allowances, DecisionBudget.UNBOUNDED_MILLIS, effort = effort)
    }

    private fun scaled(value: Int): Int = if (value <= 0) 0 else
        ((value.toLong() * effort + DEFAULT_EFFORT / 2) / DEFAULT_EFFORT)
            .coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()

    override fun toString(): String = "$VERSION(effort=$effort, base=$delegate)"

    companion object {
        const val VERSION = "seed-effort-v1"
        const val DEFAULT_EFFORT = 16
        const val MAX_EFFORT = 1024
    }
}

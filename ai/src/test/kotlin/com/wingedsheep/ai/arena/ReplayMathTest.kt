package com.wingedsheep.ai.arena

import com.wingedsheep.ai.engine.evaluation.DueBack
import com.wingedsheep.ai.engine.evaluation.StatRelevance
import com.wingedsheep.ai.engine.rollout.WinProbability
import com.wingedsheep.engine.core.GameMath
import com.wingedsheep.engine.mechanics.dexterity.FlipPhysics
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ReplayMathTest : FunSpec({
    test("strict replay numeric transcript is independent of warmup") {
        fun transcript() = (1..127).flatMap { index ->
            listOf(
                WinProbability.squash((index - 64) * 0.173125, math = GameMath.REPLAY),
                WinProbability.logit(index / 128.0, math = GameMath.REPLAY),
                StatRelevance.softPower(index * 1000, GameMath.REPLAY),
                DueBack.waited(index % 30, GameMath.REPLAY),
                FlipPhysics.scatter(index * 13.125, 4.0 + index / 64.0, GameMath.REPLAY),
                GameMath.REPLAY.sqrt(index * 0.173125),
                GameMath.REPLAY.hypot(index * 1.73125, index - 64.0),
                GameMath.REPLAY.atan2(index - 64.0, index * 1.73125),
                GameMath.REPLAY.cos(index * 0.173125),
                GameMath.REPLAY.sin(index * 0.173125),
                GameMath.REPLAY.toRadians(index * 123.125),
            ).map(Double::toBits)
        }
        val cold = transcript()

        repeat(200) { transcript() shouldBe cold }

        println("REPLAY-NUMERIC " + ReplaySpec.hash(cold.joinToString(",").toByteArray(Charsets.UTF_8)))
    }
})

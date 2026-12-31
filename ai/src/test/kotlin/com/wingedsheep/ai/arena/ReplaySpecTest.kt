package com.wingedsheep.ai.arena

import com.wingedsheep.engine.state.GameState
import com.wingedsheep.engine.state.ZoneKey
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.model.EntityId
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ReplaySpecTest : FunSpec({
    test("state hashing sorts structured maps and sets, not ordered zone contents") {
        val a = EntityId("a")
        val b = EntityId("b")
        val library = ZoneKey(a, Zone.LIBRARY)
        val hand = ZoneKey(b, Zone.HAND)
        val state = GameState(
            zones = linkedMapOf(library to listOf(a, b), hand to emptyList()),
            priorityPassedBy = linkedSetOf(a, b),
        )
        val reordered = state.copy(
            zones = linkedMapOf(hand to emptyList(), library to listOf(a, b)),
            priorityPassedBy = linkedSetOf(b, a),
        )

        ReplaySpec.hashState(reordered) shouldBe ReplaySpec.hashState(state)
        (ReplaySpec.hashState(state.copy(zones = mapOf(library to listOf(b, a), hand to emptyList())))
            != ReplaySpec.hashState(state)) shouldBe true
    }
})

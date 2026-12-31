package com.wingedsheep.engine.core

import com.wingedsheep.engine.state.GameState

/** Replay uses specified algorithms, not CPU/JIT-specific transcendental intrinsics. */
enum class GameMath {
    LEGACY, REPLAY;

    fun exp(value: Double): Double = if (this == REPLAY) StrictMath.exp(value) else Math.exp(value)
    fun ln(value: Double): Double = if (this == REPLAY) StrictMath.log(value) else Math.log(value)
    fun pow(value: Double, exponent: Double): Double =
        if (this == REPLAY) StrictMath.pow(value, exponent) else Math.pow(value, exponent)
    fun sqrt(value: Double): Double = if (this == REPLAY) StrictMath.sqrt(value) else Math.sqrt(value)
    fun cos(value: Double): Double = if (this == REPLAY) StrictMath.cos(value) else Math.cos(value)
    fun sin(value: Double): Double = if (this == REPLAY) StrictMath.sin(value) else Math.sin(value)
    fun hypot(x: Double, y: Double): Double = if (this == REPLAY) StrictMath.hypot(x, y) else Math.hypot(x, y)
    fun atan2(y: Double, x: Double): Double = if (this == REPLAY) StrictMath.atan2(y, x) else Math.atan2(y, x)
    fun toRadians(value: Double): Double =
        if (this == REPLAY) StrictMath.toRadians(value) else Math.toRadians(value)
}

val GameState.math: GameMath get() = if (deterministicMath) GameMath.REPLAY else GameMath.LEGACY

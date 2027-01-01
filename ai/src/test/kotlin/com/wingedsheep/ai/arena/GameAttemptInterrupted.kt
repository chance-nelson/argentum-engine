package com.wingedsheep.ai.arena

/** Machine-time interruption is an unsuccessful attempt, never a deterministic game outcome. */
class GameAttemptInterrupted(message: String) : RuntimeException(message)

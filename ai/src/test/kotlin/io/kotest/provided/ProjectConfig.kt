package io.kotest.provided

import com.wingedsheep.ai.arena.fullCatalogRegistry
import com.wingedsheep.engine.support.HangGuardedProjectConfig

/**
 * Project-wide Kotest config for `:ai` tests — installs the shared anti-hang guard so a runaway
 * test (e.g. an AI search or simulation that loops) fails fast instead of pinning a core for hours.
 * Benchmarks (`-Dbenchmark=true`) opt out of the guard automatically.
 *
 * Also warms the full-catalog card registry once at kotest startup. Loading every card definition
 * (31k+ objects with compiled effect trees) costs more than the shared per-test timeout on a cold
 * JVM, so the first test class to touch the catalog used to be killed by the hang guard. Warming
 * here runs outside any per-test timeout, and every spec then shares [fullCatalogRegistry].
 */
class ProjectConfig : HangGuardedProjectConfig() {
    init {
        val started = System.nanoTime()
        fullCatalogRegistry.value
        System.err.println(
            "[ProjectConfig] full-catalog registry warmed in " +
                "${(System.nanoTime() - started) / 1_000_000} ms",
        )
    }
}
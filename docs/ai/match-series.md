# Match Series — Bot-vs-Bot Games From Deck Files

`just match-series` plays a configurable number of games between bots, where each bot **is a deck
file**: a Forge `.dck` or a JSON decklist supplied per bot. Every action in every game is logged.
Explicit seed-and-effort mode supports deterministic replay; legacy timed runs remain available
but are not guaranteed reproducible from a seed alone.

```bash
# One .dck and one .json deck, 10 games, seats swapped (positional: BOTS GAMES SEED)
just match-series "aggro=deck_database/dck/3Tjs.dck,control=deck_database/json/8aYz.json" 10 7

# Three bots: every pair plays GAMES games (3 matchups x GAMES total)
just match-series "a=d1.dck,b=d2.dck,c=d3.json" 6

# Read a run back — win rates, game length, draw reasons, action histogram
just match-series-report ai/build/match-series
```

## Candidate-vs-pool mode (`match-series-vs-pool`)

```
just match-series-vs-pool "cand1=d1.dck,cand2=d2.dck" "ref1=r1.dck,ref2=r2.json" 6 7
```

Every candidate plays every pool deck — and nothing else; candidates never meet each other, and
pool decks never meet each other. This is the shape a deck-evolution loop measures fitness with:

candidates = the generation's decks, pool = a fixed reference field kept constant across
generations. Seeds key on the **pool deck alone**, so every candidate faces the same shuffled
games against the same opponent — comparisons between candidates are paired, and seed noise
cancels out of the difference. `results.csv` and the analyzer work unchanged; `run.properties`
records `mode=vs-pool` plus the pool names and paths.

Both entry points are `MatchSeriesBenchmark` (`ai/src/test/.../arena/`); the `just` recipes map
flags onto the system properties documented in its KDoc. Beyond `GAMES` and `SEED`, the recipe
takes `AGENT` (any arena agent; `live` by default — the profile real players face), `OUT` (run
directory; relative paths resolve under `:ai`, so the default lands in `ai/build/match-series`;
an absolute path is passed through as-is — `tools/deck_ga.py` in mtg-bot relies on that),
`MAX_TURNS`, `THREADS` (concurrent games), and `TIMEOUT_SEC` (per-game wall-clock cap, 0 to
disable).

## Batch mode (`match-series-batch`)

The unit a distributed client pulls from the command-and-control queue (see
`mtg-bot/docs/distributed-ga.md`): a JSON spec of **unrelated games**, each self-contained —
its own two decks as card→count maps, seed, agent, turn cap and timeout. One JVM plays the
whole batch on a thread pool; `results.csv` and the per-game JSONL logs keep the series
formats, with logs named by `gameId` so repeated pairs never overwrite each other.

```json
{
  "outDir": "/work/batch-1", "threads": 8,
  "games": [
    {"gameId": "g7-c3-r1-0", "seed": 123456789,
     "deckA": {"name": "g7_c03", "cards": {"Lightning Bolt": 4, "Forest": 24}},
     "deckB": {"name": "ref1", "cards": {"Counterspell": 4, "Island": 24}},
     "agent": "live", "maxTurns": 50, "timeoutSec": 900,
     "effort": 16, "effortVersion": "seed-effort-v1"}
  ]
}
```

`just match-series-batch SPEC [OUT] [THREADS]` runs it; `outDir`/`threads` in the spec win
over the recipe fallbacks. Decks are validated against the registry before the first game —
a bad card name is a spec error, not a game result. The runaway watchdog applies with the
batch's longest per-game cap.

### Feed mode

A batch keeps its slots idle while its slowest game finishes, and every batch pays JVM startup
and the card registry again. A spec with a `feedDir` (and no games) starts one long-lived run
instead:

```json
{"feedDir": "/work/s1/feed", "outDir": "/work/s1/out", "threads": 8, "clientPid": 1, "games": []}
```

- **In:** the client drops batch specs (only `games` is read) into `feedDir` as `*.json`, by
  atomic rename. They are played in name order on the shared pool and deleted once read.
- **Out:** `finished.jsonl` in `outDir` gets one line per game, `{"gameId", "row"}` or
  `{"gameId", "error"}`, after its log in `games/` is complete. There is no `results.csv`.
- **End:** a file named `CLOSE` in `feedDir` lets the games in flight finish and ends the run. If
  `clientPid` is set and that process is gone, the run stops at once.

An invalid deck or a crashing game reports an error for that game only. The runaway watchdog
judges each game by its own cap, and still halts the JVM.

## Deck files

| Shape | Example |
|---|---|
| Forge `.dck` | `[metadata]` / `[Main]` / `[Side]` sections, `4 Card Name` lines |
| Moxfield `.json` | `{"name": ..., "cards": [{"name": ..., "quantity": N}], "sideboard": [...]}` |
| Server `.json` | `{"name": ..., "mainboard": {"Name": N}, "sideboard": {...}}` |
| Flat `.json` | `{"Name": N, ...}` |

The bot's name is the `name=path` prefix, else the file's `Name=` metadata, else the file name.
Names must be unique. Every card name is validated against the full card catalog **before the
first game** — a deck naming a card the engine does not implement is a configuration error that
fails the run with the offenders listed, never a lost result mid-series.

## What a run writes

Into `matchSeriesDir` (default `ai/build/match-series`):

- `run.properties` — the whole config, written before the first game.
- `results.csv` — one row per finished game, appended and flushed as games complete: matchup,
  seat bots, seed, winner, turns, actions, duration, life totals, illegal-action count, draw
  reason, exception, and the game's `actionStreamHash`. A killed run keeps every game it
  finished; the report says PARTIAL when fewer games than planned are present.
- `games/game-<matchup>-<g>.jsonl` — the full action log, one JSON object per line:
  - `meta` — seed, both deck files and lists, agent, caps;
  - `setup` — the engine's initialization events (shuffles, opening draws);
  - `action` — every processed action **and** decision: the serialized `GameAction` or
    `PendingDecision`, the AI's `DecisionResponse`, the processor's verdict (`error`), and the
    engine's response events;
  - `end` — winner, turns, actions, life, draw reason, illegal actions, `actionStreamHash`.
- `analysis.json` — written by the report (see below).

## Reproducibility

### Explicit REPLAY-v1

Set `effort` to an integer in **1..1024** and `effortVersion` to **`seed-effort-v1`**
on every batch/feed game. Omitting the version with an explicit effort resolves to that version;
unknown versions, invalid efforts, and a version without an effort are configuration errors.
For series recipes, supply JVM properties:

```bash
JAVA_TOOL_OPTIONS="-DmatchSeriesEffort=16 -DmatchSeriesEffortVersion=seed-effort-v1" \
    just match-series "a=d1.dck,b=d2.dck" 6 7 live
```

Effort is **per decision**, not a game-wide counter or a runtime conversion from milliseconds.
The profile still chooses its tier and heuristics. Each positive targeting, blocking, attack-search
and rollout allowance becomes `max(1, floor((allowance * effort + 8) / 16))`; zero remains zero.
Existing algorithms retain their local counter scopes: bounds reset for each decision/search
invocation, including nested searches, rather than sharing a new game-wide token pool. Total work
therefore also depends deterministically on the position and candidate count. Exhausted rollout candidates
retain static evaluations; exhaustion cannot select a clock-dependent partial result. Decision and
combat clock exits are disabled. **16 preserves declared profile quotas**, not necessarily the work
historically completed before a timeout; it is a compatibility starting point, not a calibrated
claim of equivalent strength or higher throughput.

The replay contract fixes seed, effort/version, decks and seats, resolved agent/profile/budget and
evaluation weights, engine/runtime dependencies, registry, and deterministic limits. Deck maps are
sorted before initialization; the seeded engine and state/seat/decision-derived AI randomness
determine play. Mulligans are skipped. `maxTurns` is per seat; the engine-defined action/stuck caps
remain deterministic outcomes. CPU speed, elapsed duration, worker count and completion order are
not replay inputs.

Explicit effort also initializes immutable `GameState.deterministicMath=true`. Evaluation,
rollout probabilities and seeded flip aiming/physics then use `StrictMath` algorithms rather than
CPU/JIT-dependent transcendental intrinsics. Copies, saved states, restarts and subgames retain the
mode; there is no global or thread-local switch. Direct engine/AI callers outside the arena must
initialize this flag as well as counted effort for every AI seat to use the complete contract.
Legacy states default to false, omit the field in snapshots, and retain their existing arithmetic.
Replay color ties and color-weight aggregation also use enum order, not hash-set/hash-map order.

Each effort-mode log's `meta` contains the complete `replaySpec` and its full SHA-256
`replaySpecHash`. It includes sorted mainboards/sideboards, seats, limits, actual evaluation-weight
hash, and registry and build fingerprints. The build fingerprint covers logical project
class/resource contents, runtime dependency JARs, JVM runtime version and vendor, not absolute paths
or timestamps. Use the same runtime build when comparing hosts.

`actionStreamHash` is a full SHA-256 of newline-delimited canonical processed-action records
(including rejected actions and fallback actions), followed by the stable `END` summary. Records
include seat, turn, step, complete action/decision/response and acceptance; diagnostic error text,
events and timing are excluded. Canonical serialization sorts maps and sets, including polymorphic
components, but preserves ordered lists. `end.finalStateHash` covers the complete serialized final
state. Compare **all three hashes**, plus outcomes, rather than duration or attempt diagnostics.

Replay proof JSON uses the reserved discriminator `@replayType`, so effect payloads such as
`Modification.AddType.type` cannot collide with polymorphic tags. Descriptor-aware canonicalization
uses each encoder's discriminator and serializers module; card definitions retain their normal
card-JSON format. Ordinary engine/server serialization is unchanged. Proof hashes are artifact-specific:
evidence from a build using the previous replay encoder does not certify the corrected build.

Wall-time timeouts, watchdogs and engine exceptions are **interrupted/non-final attempts** in this
mode: no result row or `end` record may become fitness evidence. Retry the same complete spec.
Feed mode suppresses repeated completed IDs with the same spec, rejects a different spec for an
already claimed ID, and releases interrupted claims for retry. Replay batch IDs must contain only
letters, digits, `_`, `.` or `-`, so log filenames cannot collide through sanitization.

Regression checks cover reordered games/deck maps, one versus two game threads, deliberate action
delays, secret choices, canonical state/response ordering, and retry/interruption behavior. These are
bounded fixtures, not proof of unchanged AI strength or a universal cross-machine guarantee.
Numeric regressions compare exact bits before and after warmup; fresh JVM checks must also compare
interpreted and compiled execution on the same artifact and runtime.
Keep REPLAY-v1 measurements separate from legacy LIVE baselines.

`ReplayMathTest` is a short, independent numeric probe. Save its XML after each of these runs
and compare the `REPLAY-NUMERIC` digest; the second flag affects only the test JVM, not Gradle:

```bash
just test-class ReplayMathTest -PquickTestJvm=false --no-daemon --max-workers=2
just test-class ReplayMathTest -PquickTestJvm=false -PaiTestJvmArgs=-Xint --no-daemon --max-workers=2
```

The override removes `test-class`'s default C1-only shortcut from the compiled comparison.

CI also exports **REPLAY-RUNTIME-v1**: the ordered test runtime classpath, exact compiled
classes/resources and dependency JARs. Independently compiled copies of the same source can
have different fingerprints; matching their action/state hashes is not same-spec proof.
Download the `replay-evidence-*` artifact, verify its archive checksum, and extract it into
a dedicated directory. Use the same recorded JDK runtime version/vendor.

`just replay-runtime` creates a local equivalent under `ai/build/replay-runtime`. To run
an exported runtime without recompiling its game classes:

```bash
just test-class MatchSeriesEffortTest -PquickTestJvm=false \
    -PreplayRuntimeDir=/absolute/path/to/replay-runtime \
    -x compileKotlin -x compileJava -x processResources \
    -x compileTestKotlin -x compileTestJava -x processTestResources
```

The override also changes test discovery to the exported test classes. Classpath order,
resource identity and JAR names are retained; fingerprint validation is not relaxed.
Use `ReplayMathTest` with the same flags and `-PaiTestJvmArgs=-Xint` for the short
interpreted comparison. Build/bootstrap time is not a game-throughput measurement.

The checked-in `ai/src/test/resources/arena/replay-v1-batch.json` is the synthetic
32-card, six-turn regression fixture, **not** a format-legal or representative strength benchmark.
Run it in separate JVMs with different CPU/thread settings; keep output directories distinct:

```bash
JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=1 \
    just match-series-batch "$PWD/ai/src/test/resources/arena/replay-v1-batch.json" /tmp/replay-one 1
JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2 \
    just match-series-batch "$PWD/ai/src/test/resources/arena/replay-v1-batch.json" /tmp/replay-two 2
```

### Calibration measurements

`just effort-calibration SPEC MODE TRIALS OUT` runs a separate **CALIBRATION-v1** raw-arena
workload with full canonical hashes but no full event JSONL logs. It does not measure production
C2 throughput. `MODE=legacy` gives both seats the timed profile; `replay` gives both explicit
effort; `mixed` gives one each, crossing agent/deck assignments and both seats for each seed.
Mixed games share strict arithmetic, including the timed seat, but that seat's clock exits remain:
they are strength/cost comparisons, not deterministic REPLAY-v1 games.
The supplied batch games must declare the candidate effort/version. `TRIALS` uses seeds
`fixtureSeed + 17 * trial`; mixed mode produces four games per fixture/seed, the others two.
Two warmup games (four in mixed mode) are excluded. Interruptions/exceptions abort without
being counted as outcomes. The manifest, per-game records and completion summary remain on disk.

```bash
just effort-calibration "$PWD/ai/src/test/resources/arena/calibration-v1-creature-mirror.json" mixed 4 /tmp/effort-mixed
```

The 60-card creature mirror is a narrow calibration fixture, not a metagame sample. Report draws
and completed/limited games separately, and use fixture/seed clusters when estimating uncertainty:
the four mixed games are paired, not independent Bernoulli trials. Run unprofiled phases separately
on the same host with no competing builds, repeat rate measurements, and keep profiler rates separate.
Neither a small pilot nor unchanged tactical regressions establishes general non-inferiority.
An optional fifth `INSIGHTS=true` argument is allowed only with `MODE=replay`; it records the
insight sink's reported scored-option/unique-combat-option counts, not every inner simulation
or search iteration. These are **diagnostic** runs with separately labeled rates. Never use
recording to compare timed strength or claim unprofiled throughput.

### Legacy compatibility

An absent/null effort retains historical profiles, time-limited move selection, timeout draws and
the truncated 16-character action hash. `MatchSeriesTest` covers repeatability of its bounded
fixtures, not seed-only reproducibility under arbitrary load. **`TIMEOUT_SEC=0` does not disable
the legacy AI's decision/combat clocks.** Historical `LEGACY_V0` remains frozen.

The cap is checked between actions. A single action can burn CPU with no suspension point — an
AI rollout resolving a deep choice tree — and no cancellation reaches it. For that case a
watchdog thread halts the whole run (exit 3) if any game thread is still alive 60s past its
cap, printing a `RUNAWAY-GAME` marker and every thread stack first, so the log shows exactly
where the game was stuck. A halved run is a failed run by design: the pathology belongs in the
log, not in a silently missing result.

## Analysis

`just match-series-report DIR` reads `results.csv` + the game logs and writes `analysis.json`
beside them, printing:

- a per-bot table — games, W/L/D, win rate, average turns/actions/duration, illegal actions;
- the draw/end-reason histogram (a `maxTurns`-heavy series says the decks stall each other;
  a `timeout`-heavy one is machine-bound, not deck-bound);
- an action-type histogram counted from the serialized actions themselves, plus the decisions
  answered — a deck's play pattern without opening a single log by hand.

Win rate counts draws against the bot (`wins / games`), the conservative reading.

## Relationship to the arena

The series runs on `TableGameRunner` — the arena's single game loop — so stuck detection, draw
taxonomy, and illegal-action recovery are the ones every other harness has vetted. Where the
arena compares **agents** over generated sealed pools, the match series compares **decks** over
supplied files; where the arena reports win shares with confidence intervals, the series reports
raw per-bot records plus the action logs behind them.

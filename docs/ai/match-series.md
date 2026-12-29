# Match Series — Bot-vs-Bot Games From Deck Files

`just match-series` plays a configurable number of games between bots, where each bot **is a deck
file**: a Forge `.dck` or a JSON decklist supplied per bot. Every action in every game is logged,
every run is reproducible from its seed, and every finished (or killed) run is analyzable after
the fact.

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
     "agent": "live", "maxTurns": 50, "timeoutSec": 900}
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

The same config replays the same games. Three things make that true, and `MatchSeriesTest` pins
them byte-for-byte (same seed → identical logs; different seed → different games):

1. **The engine's randomness is seeded.** `GameConfig.seed` drives turn order, library shuffles,
   coin flips, and every "at random" choice. Game seeds derive from the series seed by a fixed
   formula, so a rerun needs nothing but the same flags.
2. **The AI does not read a clock.** Rollout seeds derive from the root state
   (`RolloutCandidateEvaluator`), the same property the arena's thread-count invariance rests on.
3. **Mulligans are skipped** (as everywhere in the arena harness), so no decision depends on
   information the seat order chose.

The one exception is `TIMEOUT_SEC`: a game ended by its wall-clock cap depends on machine load
and is **not** reproducible from its seed. The default cap is 900s so one runaway game cannot
hold a run hostage; every capped game is a `timeout(...)` draw, counted in its row and in the
report. Pass `TIMEOUT_SEC=0` for a strictly reproducible run.

The cap is checked between actions. A single action can burn CPU with no suspension point — an
AI rollout resolving a deep choice tree — and no cancellation reaches it. For that case a
watchdog thread halts the whole run (exit 3) if any game thread is still alive 60s past its
cap, printing a `RUNAWAY-GAME` marker and every thread stack first, so the log shows exactly
where the game was stuck. A halved run is a failed run by design: the pathology belongs in the
log, not in a silently missing result.

The `actionStreamHash` on every row is a SHA-256 over the game's action/decision stream — compare
two runs' hashes to confirm they replayed the same games without diffing whole logs.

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

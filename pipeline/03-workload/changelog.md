# Changelog - stage 3 (round 1, first build)

## Added
- `server/pom.xml` (parent, Maven, Java 21), `server/core` module, `server/plugin` module behind `-Pplugin`.
- Core (`dev.gens.core`, no Bukkit imports, verified by grep): `GameConfig`/`Tier`, `Formulas`, `Economy`,
  `Production`, `Leaderboard`, `PlayerCodec`/`CodecException`, `Money`, `PlayerState`, `Generator`,
  `BlockPos`, result types (`Result`, `SellResult`, `RemoveResult`, `PrestigeResult`, `PrestigePreview`, `Status`).
- Core tests: 47 JUnit 5 tests covering acceptance criteria 4-30 (incl. 24 balance simulation, determinism check).
- Plugin source (`dev.gens.plugin`): `GensPlugin`, `ConfigLoader`, `Messages`, `GeneratorItems` (PDC `gens:tier`/`gens:level`),
  `PlayerRepository` (atomic writes), `JoinQuitListener`, `GeneratorListener` (place/break/interact, explosion and piston
  protection), `GuiManager` (shop, upgrade, prestige confirm), `GensCommand`; resources `plugin.yml`, `config.yml`,
  `tiers.yml`, `messages.yml`.
- `server/README.md` with build, run and Paper test-server steps; "cosmetics-only monetisation (Mojang EULA)" stated in README, config.yml, plugin.yml.

## Test result
`mvn -q test` in `server/`: `Tests run: 47, Failures: 0, Errors: 0, Skipped: 0` - BUILD SUCCESS.
Greps: no `org.bukkit|io.papermc|net.kyori|com.destroystokyo` in `server/core/src`; no `1.15`/`0.25` in `server/plugin/src`.

## Balance simulation (criterion 24) - no constants tuned
Defaults from design kept unchanged. Greedy bot (sell every 30 s, buy/upgrade the best-payback *affordable*
option, never exceeds the cap): run 1 first prestige at 13,140 s (3.65 h, earned 1,000,333, +1 point);
run 2 (x1.25, cap 12) at 9,000 s (2.50 h): 31.5% faster. Both within targets (1-6 h; >= 25% faster).
Note: a smarter bot (saves for best-payback item, replaces weak gens at cap) prestiges in 0.64 h with only
a 23% speedup, i.e. outside the criteria; the criteria are met for the "affordable payback, respects cap"
bot specified in the design. Stage 4 may want to question bot realism. All formula values are pinned by the
numeric acceptance criteria, so tuning room is limited to config-level knobs.

## NOT built / NOT verified (be honest)
- `server/plugin` was NOT compiled: repo.papermc.io is blocked here. I only checked that it parses
  (javac reports no syntax errors; remaining errors are exclusively missing Paper/Adventure/Bukkit symbols).
  Paper API usage may need small fixes on first real build. Criteria 3 (partly), 31-37 are [LIVE] and unverified.
- Plugin not run on a server; GUIs, events, persistence, performance untested.

## Deviations from design (deliberate)
- `PlayerRepository` loads ALL player files at startup (not only online players) so `/baltop`, `/prestigetop` include
  offline players and blocks of offline owners stay protected (design had this as an index rebuilt on join).
- Added piston-move cancel for generator blocks; prestige and pick-up set the generator block to AIR.
- Optional `game:` overrides in `config.yml` (commented out); formula defaults live only in core.
- `Formulas` have static overloads using `GameConfig.defaults()` plus config-taking versions.

## TODO / known limits
- Gen items still in inventory survive prestige (blocks removed, items kept).
- No player-facing hologram/entity, no auto-sell, events, etc. (later rounds per design).
- Admin `/gens setbal` and `give` only for online players.
- Nothing is committed (orchestrator commits).

## How to build/run
See `server/README.md`. Core: `cd server && mvn -q test`. Plugin: `mvn -Pplugin clean package` on a machine with internet.


---

# Fix attempt 1 (round 1, after stage 4 FAIL)

## Test result
`cd server && mvn test`: `Tests run: 60, Failures: 0, Errors: 0, Skipped: 0` - BUILD SUCCESS (was 47).
Plugin module still NOT compiled (repo.papermc.io blocked); javac with core on the classpath reports only missing Paper/Adventure symbols, no syntax errors.

## 1. Balance (criterion 24) - FIXED, constants changed
New `PlannerBot` (test) replaces the weakest gen at the cap and saves for the best payback option; naive `GreedyBot` kept. `BalanceSimulationTest` asserts the real bounds (first prestige 1h..6h, run 2 <= 0.75 x run 1) for BOTH bots at sell intervals 30, 60 and 300 s, plus a guard that the planner really replaces gens (places more gens than the cap) and determinism.
Why the old numbers failed: the economy was bimodal. Replacing weak gens with Gold/Diamond compounds income, so the planner prestiged in 0.64 h; only the crippled naive bot (always buys Coal because it has the best payback, then sits at the cap) took 3.6 h. Raising only the prestige threshold made the naive bot take 33 h while the planner barely moved.
Changes (all in `GameConfig.defaults()`, mirrored in `plugin/.../tiers.yml`, `design.md` marked "changed in fix 1"):
| Constant | Before | After | Why |
|---|---|---|---|
| sell value Copper/Iron/Gold/Diamond/Netherite | 8/60/450/3400/25000 | 6/30/150/900/5000 | slows the replace-at-cap compounding that made the planner prestige in 0.64 h |
| minPrestigeEarned (and sqrt divisor) | 1,000,000 | 2,000,000 | pushes planner to 1.3-1.7 h |
| prestigeStep | 0.25 | 0.5 | each prestige must be worth more so run 2 is >= 25% faster at long sell intervals (planner@300 s was 17%) |
| baseGenCap | 10 | 14 | stops the naive bot being stuck at the cap (5.1 h instead of 16 h at the new threshold); cap 40 now at prestigeCount 13 |
Tier prices, upgrade growth 1.15, base factor 0.5, max level 30, gen cap per prestige 2, max cap 40 unchanged.
Sim output (real run):
| Bot | Sell interval | Run 1 | Run 2 | Speedup |
|---|---|---|---|---|
| planner | 30 s | 1.28 h | 0.83 h | 35.7% |
| planner | 60 s | 1.32 h | 0.87 h | 34.2% |
| planner | 300 s | 1.67 h | 1.17 h | 30.0% |
| naive | 30 s | 5.07 h | 3.00 h | 40.8% |
| naive | 60 s | 5.08 h | 3.02 h | 40.7% |
| naive | 300 s | 5.33 h | 3.25 h | 39.1% |
Caveat: the naive bot is only 0.67 h below the 6 h bound at 300 s; the design bound itself is unchanged. Tests that pinned old numbers (tier sells, prestige gain/multiplier thresholds, genCap, sell/remove sums) were updated to the new values, not weakened.

## 2. Prestige hoarding exploit - FIXED
- Generator items now carry PDC `gens:owner` (UUID string) and `gens:epoch` (owner's prestigeCount at issue).
- Core: `Economy.checkItemStamp`, `canPlace` (non-mutating) and a stamped `place(..., itemOwner, itemEpoch)` returning new `Status.FOREIGN_ITEM` / `STALE_ITEM`. Unstamped/null owner is foreign. Tests: `stampedPlacementRejectsForeignAndStaleItems`, `prestigeInvalidatesItemsIssuedBefore` (pick up, prestige, re-place with old item is refused), `canPlaceIsNonMutatingAndMatchesPlace`.
- Plugin: shop, pick-up (GUI and break) and `/gens give` stamp items; placement uses the stamped core path; on prestige `GeneratorItems.purgeStale` also deletes stale/foreign gen items from inventory and ender chest (chests elsewhere are covered by the epoch check). Prestige now also sells unsold buffers first (stage 4 note 3.7). Gens are placeable in survival only.

## 3. Plugin events - FIXED (code review only, not compiled)
- Placement is two phase: `onPlaceCheck` at HIGH validates with `canPlace` and cancels without changing state; `onPlaceCommit` at MONITOR (`ignoreCancelled`) registers in core only if the event was not cancelled by anyone. If core still refuses, the block is reverted (`getBlockReplacedState().update`) and the item returned. No ghost generators from late cancels.
- New HIGHEST guards for generator positions: `EntityChangeBlockEvent` (wither, falling block, enderman...), `BlockBurnEvent`, `BlockFadeEvent`, `BlockFormEvent`, `BlockFromToEvent`; existing explosion and piston guards moved to HIGHEST.
- `onBreak` verifies the block material still matches the tier; a mismatching (ghost) record is dropped with no item minted.
- Periodic validation task (every 30 s, online players, loaded chunks only) plus on join; `isChunkLoaded` check means no synchronous chunk loading on join.
- Production tick uses elapsed wall time (capped at 10 s per tick) instead of a fixed 1.0 s.

## 4. Validation - FIXED
- `PlayerCodec.decode`: missing `uuid` throws; negative balance/earned/points/count throws; gens with unknown tier, duplicate position or beyond the cap are dropped, level clamped to 0..max, buffer clamped to 0..cap (NaN/Infinity -> 0). New overload `decode(text, config, expectedUuid)`; `PlayerRepository.loadAll` takes the UUID from the file name, and quarantines bad files as `<uuid>.dat.corrupt-<millis>` instead of letting a default record overwrite them. Note: the design's "missing keys default" (criterion 29) no longer applies to `uuid`; the test now supplies one.
- `GameConfig.validate()` (called by `ConfigLoader`): tiers non-empty, ids 1..N, price > 0, sell > 0, both strictly increasing, positive finite constants. Missing/non-numeric tier fields give a readable error. Tests: `defaultsValidate`, `configValidationRejectsBadTiers`, `configValidationRejectsBadConstants`, plus 5 codec tests (missing uuid, uuid vs file name, negatives, hostile gens, over-cap truncation).
- `/gens reload` drops generators of tiers that no longer exist (no NPE in sell).

## 5. Save ordering / durability - FIXED
`PlayerRepository` encodes on the main thread and writes on a single-thread executor (FIFO, so per-player writes can never overtake each other); writes now `fsync` the temp file before the atomic move; `onDisable` drains the executor, then saves everything synchronously.

## Still TODO / not done
- Plugin uncompiled and all [LIVE] criteria (31-37) unverified.
- Existing servers: `saveResource(..., false)` does not overwrite an existing `tiers.yml`/`messages.yml`; operators must update tier sell values and add the 4 new message keys (`survival-only`, `item-foreign`, `item-stale`, `item-invalid`) by hand or delete the files.
- `loadAll` still reads all files on the main thread at startup; GuiManager still duplicates the sell display arithmetic (cosmetic).
- Items in chests are not deleted on prestige (they are just unplaceable).

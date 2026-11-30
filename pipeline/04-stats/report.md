VERDICT: PASS

# Stage 4 report - round 1, fix attempt 1 retest

Real player data: `pipeline/04-stats/input/` is empty. No retention, session or generator-usage analysis was done, and no charts were made. Nothing was invented.

## 1. Build and tests (run by me, `cd server && mvn test`)
```
Tests run: 5,  Failures: 0 - LeaderboardTest
Tests run: 23, Failures: 0 - EconomyTest
Tests run: 14, Failures: 0 - FormulasTest
Tests run: 13, Failures: 0 - PlayerCodecTest
Tests run: 5,  Failures: 0 - BalanceSimulationTest
Tests run: 60, Failures: 0, Errors: 0, Skipped: 0  /  BUILD SUCCESS
```
Criterion 1 (at least 40 tests) is met. Greps are clean: no Bukkit/Paper/Adventure import in `core/src`, and no `1.15` or `0.25` literal in `plugin/src`. `tiers.yml` sell values, the `config.yml` comments and `messages.yml` (the 4 new keys are present) all match `GameConfig.defaults()`.
The plugin module was not compiled (repo.papermc.io is blocked). Everything about it is code review only, against the Paper 1.21.x API. I found no API misuse. `BlockFormEvent`, `BlockFromToEvent`, `EntityChangeBlockEvent`, `getBlockReplacedState().update(true,false)` and PDC usage are all valid.

## 2. Previous FAILs

| Previous FAIL | Now | Evidence |
|---|---|---|
| 3.1 Balance, criterion 24 (the planner bot prestiged in 0.64 h) | FIXED | My independent bot gives the results below. Builder's sim: `BalanceSimulationTest` now tests both bots at 30/60/300 s. Constants: sell 6/30/150/900/5000, minPrestige 2M, step 0.5, baseGenCap 14. |
| 3.2 Prestige item hoarding | FIXED | `Economy.checkItemStamp/canPlace/place(stamped)`. Tests `stampedPlacementRejectsForeignAndStaleItems`, `prestigeInvalidatesItemsIssuedBefore` and `canPlaceIsNonMutatingAndMatchesPlace` pass. Items carry owner+epoch PDC. A pre-prestige or foreign item is rejected at both HIGH and commit. Prestige also purges inventory and ender chest (`GeneratorItems.purgeStale`). Items in chests are only unplaceable, which is acceptable. |
| 3.3 Ghost gens via cancelled placement | FIXED (review) | `GeneratorListener.onPlaceCheck` (HIGH) is non-mutating, and `onPlaceCommit` (MONITOR, ignoreCancelled) registers. A late cancel by any plugin therefore leaves no record. If core refuses at commit, the block is reverted and the item returned. |
| 3.4 Destroyed blocks leave ghost gens | FIXED (review) | HIGHEST guards: EntityChangeBlock, BlockBurn, BlockFade, BlockForm, BlockFromTo, both explosions and both pistons. `onBreak` checks the material. `validateGens` runs on join and every 30 s, loaded chunks only. Survival-only placement. The gen blocks are all non-gravity solid blocks, so the coverage is sufficient. |
| 3.5 Unvalidated codec/config | FIXED | `PlayerCodecTest` (13 tests) covers missing uuid, uuid vs file name, negatives, hostile gens and over-cap truncation. `GameConfig.validate()` is called by ConfigLoader and tested (`configValidation*`). `loadAll` takes the UUID from the file name and quarantines bad files. |
| 3.6 Save ordering | FIXED (review) | Encoding is on the main thread, writes go through a single-thread FIFO executor, with an fsync of the temp file before ATOMIC_MOVE. `onDisable` drains the executor, then calls `saveNow`, so the final snapshot is the newest. |
| 3.7 Notes (chunk force-load on join, fixed 1.0 s tick, buffers lost on prestige) | FIXED | `isChunkLoaded` guard. Wall-clock dt capped at 10 s. `sell` runs before `prestige`. |

### Balance retest: independent bots (scratchpad `Smart.java`, `Rush.java`, core classes only, new defaults)
Not the builder's `PlannerBot`. Mine buys, upgrades or replaces by best payback and saves for that choice.

| Bot | Sell interval | Run 1 | Run 2 | Speedup | Run 3 |
|---|---|---|---|---|---|
| naive (no replace) | 30 s | 5.05 h | 2.99 h | 41% | 2.03 h |
| naive | 300 s | 5.33 h | 3.25 h | 39% | 2.25 h |
| replace-at-cap | 5 s | 1.25 h | 0.80 h | 36% | 0.57 h |
| replace-at-cap | 30 s | 1.28 h | 0.83 h | 36% | 0.60 h |
| replace-at-cap | 300 s | 1.67 h | 1.17 h | 30% | 0.92 h |
| upgrade-only, coal/copper fill | 30 s | 5.05 h | 2.99 h | 41% | |
| upgrade-only | 300 s | 5.33 h | 2.67 h | 50% | |

These match the builder's figures. The naive bot at 300 s is 5.33 h, inside 1-6 h (0.67 h margin). Criterion 24 PASSES for the intended 5-300 s sell range, and the sim test now guards the replace path (`plannerActuallyReplacesAtTheCap`).
Caveats, not defects:
- Extreme 30-minute sell intervals: naive 21.5 h, planner 3.5 h with only 14% speedup. This is dominated by coarse time quantisation, outside the tested range, and not a realistic play pattern.
- By run 3 the planner prestiges in about 35 minutes. This is the intended snowball, and the criterion only constrains runs 1 and 2.
- The naive-bot margin to 6 h is thin. Any future retune of the sell values needs the sim re-run.

## 3. Acceptance criteria
| # | Result | Evidence |
|---|---|---|
| 1 | PASS | 60 tests, 0 failures |
| 2 | PASS | grep of `core/src` is clean |
| 3 | PASS (review) | Greps clean, plugin.yml and all classes present. `GuiManager` still duplicates the sell display arithmetic (cosmetic). |
| 4-10 | PASS | FormulasTest (14 tests, updated to the new constants) |
| 11-19 | PASS | EconomyTest (23 tests) |
| 20 | PASS | EconomyTest.offlineCatchUp |
| 21-23 | PASS | prestigeBlockedBelowMinimum, prestigeResetsAndKeeps, repeatedPrestigeBlocked |
| 24 | PASS | See the balance table above |
| 25-27 | PASS | LeaderboardTest |
| 28-30 | PASS | PlayerCodecTest (stricter now: a missing uuid throws, and the test supplies one) |
| 31 | UNTESTED | Needs `kill -9` mid-autosave on a live server. Review: fsync, ATOMIC_MOVE and a single writer are correct. |
| 32 | UNTESTED | Needs a live restart. Review: join validation looks correct. |
| 33-35, 37 | UNTESTED | Live only. Review shows no remaining defects (section 4). |
| 36 | UNTESTED | Live only (Spark with 20 players x 40 gens). The tick is O(gens) arithmetic and validation is loaded-chunks-only every 30 s. |
| 38, 39 | PASS | `cosmetics` is only read in PlayerState/PlayerCodec. README and config carry the EULA text. |

## 4. New-code review (placement, saving, prestige): no blocking defects
Low-severity notes, none blocking:
1. **Shared position index.** `canPlace` checks only the placer's own gens, and `indexAdd` overwrites by position. If a gen block was destroyed by something uncovered (WorldEdit, `/setblock`) and another player places the same material there before the owner's record is validated, the old owner's later pick-up or prestige calls `indexRemove(pos)` and `removeBlock(pos)` on the new owner's block. This is very narrow, and offline owners are never validated. Fix: in `canPlace` or the commit phase, refuse a position that is in `blockOwners`, and have `removeBlock` verify the owner or material.
2. **Prestige `removeBlock`** calls `getBlockAt`, which can load a chunk synchronously if the gens are far away. At most 14-40 blocks, once per prestige, so it is acceptable.
3. **Operator upgrade path.** `saveResource(..., false)` and `saveDefaultConfig` do not overwrite an existing `tiers.yml` or `messages.yml`, so an existing server keeps the old sell values and lacks the 4 new message keys (they print "missing message: ..."). There are no existing deployments in this repo. Document it in the README when releasing.
4. **Config reload.** `dropUnknownTiers` removes the records but leaves the physical blocks behind. Cosmetic.
5. **Item commit race (checked, OK).** On a commit refusal, `addItem` runs before vanilla consumes the placed item. The stack merges, then is decremented, which is correct. `saveNow` in `onDisable` runs after the executor drains, so there is no older-snapshot race.
6. `loadAll` reads all files on the main thread at startup (known, low).

## 5. Test quality
`BalanceSimulationTest` now asserts the real bounds for two bots at three intervals, with a guard that the planner replaces. It is deterministic. The numeric tests were updated to the new constants, not loosened (I diffed the thresholds against the changelog table and they match). Gap: plugin-level behaviour (events, GUI, PDC) has no automated coverage here, hence UNTESTED.

## 6. What a live server would need (UNTESTED)
A Paper 1.21.x server with the plugin built (`mvn -Pplugin clean package` where repo.papermc.io is reachable). Run: kill -9 during autosave, a restart round trip, shop and place/break flow, WorldGuard cancel on place (3.3), wither, TNT and pistons near gens, the prestige hoarding attempt, and Spark with 20 players x 40 gens.

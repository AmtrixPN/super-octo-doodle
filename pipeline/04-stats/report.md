VERDICT: FAIL

# Stage 4 report - round 1, fix attempt 0

Real player data: `pipeline/04-stats/input/` does not exist / is empty. No retention, session or generator-usage analysis was done, and no charts were made. Nothing was invented.

## 1. Build and tests (run by me, `cd server && mvn -q test`)
```
Tests run: 3,  Failures: 0, Errors: 0, Skipped: 0 - BalanceSimulationTest
Tests run: 20, Failures: 0, Errors: 0, Skipped: 0 - EconomyTest
Tests run: 11, Failures: 0, Errors: 0, Skipped: 0 - FormulasTest
Tests run: 5,  Failures: 0, Errors: 0, Skipped: 0 - LeaderboardTest
Tests run: 8,  Failures: 0, Errors: 0, Skipped: 0 - PlayerCodecTest
```
47 tests, all green, exit 0 (criterion 1 needs at least 40). Greps for criteria 2 and 3 are clean: no Bukkit/Paper/Adventure imports in core, and no `1.15` or `0.25` in plugin sources.
The plugin module was not compiled (repo.papermc.io is blocked). Everything about it below is code review only.

## 2. Acceptance criteria
| # | Result | Evidence |
|---|---|---|
| 1 | PASS | 47 tests, 0 failures |
| 2 | PASS | grep of core/src is empty |
| 3 | PASS (review) | plugin.yml api-version '1.21' and the main class, listeners, commands, GUIs and repository are present. No literal `1.15`/`0.25`. GuiManager lines ~140 and ~147 re-derive `ips*sell*mult` and `floor(buffer)*sell*mult` for display only. This is cosmetic duplication, and a display/Economy mismatch is possible if the sell formula changes. |
| 4-10 | PASS | FormulasTest: defaultTiersMatchDesign, newPlayerDefaults, itemsPerSecond, upgradeCostValues, upgradeCostStrictlyIncreasingAndMaxThrows, prestigeGainValues, prestigeGainMonotonicNonNegative, prestigeMultiplier, genCap |
| 11-14 | PASS | EconomyTest: placeFailsAtCapAndOnOccupied, upgradeInsufficientNoChange, upgradeDeductsExactly, upgradeAtMaxFails, buyChecksBalance, removeReturnsGenAndCreditsBuffer |
| 15-19 | PASS | EconomyTest: tickAccumulates, bufferCapped, sellExactSumAndFractionKept, sellAppliesPrestigeMultiplierOnce, sellNothing |
| 20 | PASS | EconomyTest.offlineCatchUp (2 h, 30 days -> 28,800 s, future lastSeen -> 0). The test asserts the returned seconds, so the 8 h cap is genuinely checked. |
| 21-23 | PASS | prestigeBlockedBelowMinimum, prestigeResetsAndKeeps, repeatedPrestigeBlocked |
| 24 | FAIL | See 3.1. The test passes only because the bot never replaces generators at the cap. |
| 25-27 | PASS | LeaderboardTest (5 tests) |
| 28-30 | PASS | PlayerCodecTest, Formulas.moneySaturates. Weakness: the codec does not validate decoded values (see 3.5). |
| 31 | UNTESTED, risk | Needs `kill -9` mid-autosave on a live server. Review: temp file plus ATOMIC_MOVE is correct for `kill -9`, but there is no fsync and writes can arrive out of order (3.6). |
| 32 | UNTESTED | Needs a live restart. Review: the join validation works but has problems (3.5, 3.7). |
| 33-35, 37 | UNTESTED | Live only. Code review found problems in 34 (3.2, 3.3, 3.4). |
| 36 | UNTESTED | Live only. The production tick is O(gens) arithmetic and looks cheap. |
| 38, 39 | PASS | `cosmetics` is only read in PlayerState/PlayerCodec. README and config.yml carry the "cosmetics-only monetisation (Mojang EULA)" text. |

## 3. Failures and defects, with why and fix

### 3.1 Balance (criterion 24): FAIL
The builder noted that a smarter bot prestiges in 0.64 h. I reproduced this with my own planner bot (scratchpad `Smart.java`, using core classes only). It buys, upgrades or replaces the weakest generator at the cap, whichever has the best payback, and saves for that choice:

| Bot | Sell interval | Run 1 | Run 2 | Run 3 |
|---|---|---|---|---|
| No replacing (the builder's bot) | 30 s | 3.64 h | 2.48 h (32% faster) | 1.82 h |
| Replaces weakest gen at cap | 30 s | **0.64 h** | 0.49 h (**23%** faster) | 0.40 h |
| Replaces weakest gen at cap | 60 s | 0.68 h | 0.53 h (22% faster) | 0.45 h |
| Replaces weakest gen at cap | 300 s | 1.00 h | 0.83 h (17% faster) | 0.75 h |

- **Why the existing test is not enough:** `GreedyBot` hard-codes "never replaces" at the cap (`if (p.gens().size() >= cap) continue;`). It therefore gets stuck with 10 weak gens, which is the only reason it lands at 3.65 h. Swapping weak gens for better ones is the most obvious thing a real player does, and a guide or wiki would teach it. A player doing this misses the 1 h floor, and the second-run speedup falls below the 25% target. By run 3 prestige takes about 24 minutes. The criterion text ("best affordable payback") is met only by an artificially crippled bot, so I count this as a real FAIL, not a bot-realism quibble.
- **The economy is bimodal:** once top tiers are reachable, income compounds. In my runs, raising `minPrestigeEarned` alone does not fix it. At 10M the planner bot takes 1.07 h and 24% faster, while the naive bot takes 33 h. At 5M it is 0.89 h versus 16.7 h.
- **Fix:**
  1. Make the sim test use the replace-at-cap planner bot as the benchmark, and keep the naive bot as a lower bound. Require the planner bot to prestige in 1-6 h (and, say, the naive bot in under about 12 h).
  2. Tune structurally. Candidates: a bigger `minPrestigeEarned` (about 10M) together with `prestigeStep` of 0.5 (planner run 2 is then 35% faster at a 30 s interval, though only 24% at 300 s) and a higher base gen cap or cheaper mid tiers so the naive bot is not stuck. Alternatively, make high tiers steeper or add a cap/slot cost so replacement is expensive.
  3. Re-run both bots at 30 s and 300 s sell intervals.

### 3.2 Prestige does not reset generators (item hoarding): FAIL, severe exploit
The builder lists "Gen items still in inventory survive prestige" under TODO, but it is a design violation (criterion 22 and the design rule "prestige resets all generators"), not a limitation. Exploit: before confirming prestige, pick up every generator through the upgrade GUI "Pick up" button or by breaking it. This sells the buffer and returns the item with tier and level intact. Then prestige and re-place everything. Netherite L30 gens are kept for free, and the cap has grown. Generator items have no owner or epoch, so they can also be handed to alts or friends.
- **Fix:** put a `prestigeCount` epoch plus the owner UUID in the item PDC and reject placement when they do not match the player's current state. Optionally also strip gen items from the inventory on prestige. Chests and ender chests are why the epoch check is needed.

### 3.3 Ghost generators / duplication via cancelled placement: FAIL (code review)
`GeneratorListener.onPlace` runs at `HIGH` with `ignoreCancelled=true` and registers the generator in core before the event is final. A protection plugin at `HIGH` that loads later, or any plugin at `HIGHEST`, can still cancel the placement. The player then keeps the item, but the generator is registered with no block. It earns money and uses cap, and it is only dropped at the owner's next join. The player can repeat this until the cap is full, getting up to 10 income-producing gens from one item.
- **Fix:** register at `MONITOR`, only when `!e.isCancelled()`, or register on `HIGH` and remove again on `MONITOR` if cancelled.

### 3.4 Generator blocks destroyed by uncovered events: FAIL (code review)
Only `EntityExplodeEvent`, `BlockExplodeEvent`, and piston extend/retract are covered. There is no `EntityChangeBlockEvent` handler (wither, which also fires it), and no `BlockBurn/Fade/Form` guard. A destroyed block leaves a ghost generator that keeps earning and whose position stays protected. The block is gone but the item cannot be recovered.
- **Fix:** add `EntityChangeBlockEvent` cancel for owned positions. Also verify the block type in `onBreak`, and periodically validate online players' gens (not only on join).
- Also worth handling: creative-mode pick-block (middle click) is harmless because the clone has no PDC. Creative players can still delete or duplicate stacks, so gens should be survival-only.

### 3.5 Corrupt or hand-edited data is not validated: medium
- `PlayerCodec.decode` accepts any tier, level or buffer, and a missing `uuid` key silently becomes `UUID(0,0)`.
- `JoinQuitListener` calls `plugin.style(tier)`, which throws `IndexOutOfBounds` for an unknown tier. That makes the join handler throw, and `Economy.sell` NPEs on `config.tier(...)`.
- Negative balance, NaN or negative buffer, duplicate positions, and gen counts above the cap are also accepted.
- A zero-length or truncated file (power loss, because there is no fsync) decodes to a fresh default player under the zero UUID, and the real player's data is then silently overwritten. `PlayerRepository.loadAll` should take the UUID from the file name and treat a missing uuid as corrupt.
- **Fix:** validate on decode (clamp or skip bad gens) and tolerate removed tiers.
- Tier prices or sells of 0, or negative values, in `tiers.yml` / `config.yml` (ConfigLoader does no validation) allow buy-then-sell money printing. Validate positivity and that prices and sell values increase.

### 3.6 Persistence ordering: low-medium
`saveAsync` encodes on the main thread and writes on the async pool. The `synchronized` write only serialises the writes, not their order. A quit save and an autosave can overtake each other, and an older snapshot could end up on disk. `onDisable` saves everything synchronously, which masks this for clean shutdowns. Use a single-thread executor or a per-player version counter.

### 3.7 Other review notes
- The join validation calls `getBlockAt` for up to 40 recorded positions, which force-loads chunks synchronously on join.
- The production tick assumes exactly 1 s per 20 ticks. Under lag, production runs slower than real time. Use elapsed wall time.
- Prestige silently discards unsold buffers. Consider an auto-sell before the reset.
- `loadAll` reads every player file on the main thread at startup.

## 4. Economy exploit review (core)
- **Rounding:** `sell` floors once, after summing. Multipliers are multiples of 0.25, so they are exact in binary. Fractional buffers are kept, so there is no value creation or loss from rounding. `sellOne` floors per generator, so it never pays more than `sell`.
- **Overflow and negatives:** `Money.add` saturates correctly. `upgradeCost` at most 50M*0.5*1.15^29 is about 1.4e9. The `sell` double-to-long cast is safe. Prestige points are int, but reaching int overflow needs about 4e18 earned, which saturation prevents.
- **Offline catch-up:** bounded by 8 h and the buffer cap. It cannot be repeated because `lastSeen` is rewritten on join, quit, autosave and disable. It only fills buffers, which is not an exploit. Players with no `lastSeen` get nothing.
- **Remove and re-place:** no gain (buffer is sold at the floor, then restarts at 0).
- **GUI clicks:** all clicks and drags in plugin inventories are cancelled, including hotbar swaps and double-click collect. No GUI item can be taken.
- The only core-level economy gap is 3.2 (prestige keeps items).

## 5. Test quality
- Mostly real: the numeric criteria are asserted against explicit constants. The prestige and codec tests compare full state.
- `BalanceSimulationTest` is the weak one (see 3.1). It encodes the criterion with a bot chosen to pass it, and it does not exercise cap replacement.
- `economyNeverReadsCosmetics` is a thin behavioural check only.
- Gaps: no tests for hostile or invalid codec data (3.5), none for prestige/inventory interaction (it is plugin-level), none of tier or config validation.

## 6. What a live server would need (UNTESTED items)
Criteria 31-37: a Paper 1.21.x server with the plugin built (`mvn -Pplugin clean package` where repo.papermc.io is reachable). Run: `kill -9` during autosave; a restart round trip; the shop and place/break flow; explosions, pistons, wither and TNT near generators; a protection plugin such as WorldGuard to reproduce 3.3; the prestige hoarding exploit (3.2); and Spark timings with 20 players x 40 gens.

## 7. Required for the next round (stage 3)
1. Fix the balance so the replace-at-cap planner bot lands in 1-6 h with a second run at least 25% faster, and update `GreedyBot`/the sim test accordingly (3.1).
2. Make prestige reset generator items, via the epoch/owner PDC check (3.2).
3. Fix the placement registration priority (3.3) and add `EntityChangeBlockEvent` protection (3.4).
4. Validate decoded data and config (3.5), and take the UUID from the file name.
5. Fix save ordering (3.6).

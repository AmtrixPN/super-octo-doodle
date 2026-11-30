# Design (round 1) - Generators server, Paper 1.21.x, Java 21

Inputs: `pipeline/01-data/findings.md` (cited as F#), `data.csv`. `server/` was empty. Evidence is LOW-MEDIUM; numbers below are starting values, all in config so stage 3/4 can tune them.

Build split (forced by blocked PaperMC repo):
- `server/core` : pure Java 21, zero Bukkit/Paper imports, JUnit 5. All game rules live here. Builds and tests in this container.
- `server/plugin` : thin Paper adapter, depends on core. Cannot compile here; any criterion needing it is marked [LIVE].

## 1. Feature list

| # | Feature | Finding | Scope | Lives in |
|---|---|---|---|---|
| 1 | 6 generator tiers (price ladder, higher tier = higher sell value) | F3 | MVP | core |
| 2 | Place/break generator blocks, items keep level | F8 (place first gen in seconds) | MVP | plugin + core |
| 3 | Production tick, per-gen buffer with cap | F3 | MVP | core |
| 4 | Upgrade levels 0-30, cost 1.15x per level | F3 (1.1-1.15x typical) | MVP | core |
| 5 | /sell all buffers, global prestige multiplier applied | F4 | MVP | core |
| 6 | Prestige: reset for permanent multiplier + higher gen cap, sqrt-shaped gain | F1 (core loop; tiny gains = complaint) | MVP | core |
| 7 | /baltop and /prestigetop leaderboards | F2 | MVP | core |
| 8 | Per-player generator cap (10 base, +2 per prestige, max 40) | perf + progression hook | MVP | core |
| 9 | Offline-safe save: atomic per-player file, autosave, save on quit/disable, capped offline catch-up | robustness | MVP | core codec + plugin IO |
| 10 | Starting balance 100 = exactly one Tier 1 gen (first gen in seconds) | F8 | MVP | core |
| 11 | Cosmetic-only monetisation hook: `cosmetics` set per player (gen skin id, name tag), no gameplay effect, no store in MVP | Monetization section | MVP (data field only) | core |
| 12 | Timed global multiplier events | F5 | later | |
| 13 | Auto-sell / auto-collect upgrade (earned in game) | F7 | later | |
| 14 | Danger zone with 2x loot | F6 | later | |
| 15 | Player shop / auction | F4 | later | |
| 16 | Seasons / wipes | F5 | later | |

Explicit non-goals (F "avoid"): paid multipliers, paid gens, paid sell boosts, paid prestige skips. Nothing purchasable affects numbers.

### Tier table (config `tiers.yml`, mirrored in `GameConfig` defaults)
Every gen produces 1 item/second at level 0. Item sell value is what separates tiers.

| Tier | Name | Block | Price | Sell/item | Payback at L0 |
|---|---|---|---|---|---|
| 1 | Coal | COAL_BLOCK | 100 | 1 | 100 s |
| 2 | Copper | COPPER_BLOCK | 1,200 | 6 | 200 s |
| 3 | Iron | IRON_BLOCK | 15,000 | 30 | 500 s |
| 4 | Gold | GOLD_BLOCK | 200,000 | 150 | 1,333 s |
| 5 | Diamond | DIAMOND_BLOCK | 3,000,000 | 900 | 3,333 s |
| 6 | Netherite | NETHERITE_BLOCK | 50,000,000 | 5,000 | 10,000 s |

(sell values of tiers 2-6, payback column: changed in fix 1)

### Formulas (all in core, `Formulas` class, pure static)
- Items per second of a gen: `1.0 * (1 + 0.25 * level)`.
- Upgrade cost from level L to L+1: `ceil(price * 0.5 * 1.15^L)`, L in 0..29, max level 30.
- Buffer cap per gen: 3,600 items (1 h of level 0). Production stops at cap (fractional items allowed in buffer, `double`).
- Sell of one gen: `floor(floor(buffer) * sellValue * prestigeMultiplier)` summed over gens, then truncated to `long` once per sell. Buffer keeps the fractional remainder.
- Prestige multiplier: `1 + 0.5 * prestigePoints` (changed in fix 1, was 0.25).
- Prestige requirement: `runEarned >= 2,000,000` (changed in fix 1, was 1,000,000) (money earned by selling since last prestige, not balance).
- Prestige gain (points): `floor(sqrt(runEarned / 2,000,000))`. 2M -> 1, 8M -> 2, 200M -> 10 (changed in fix 1).
- Gen cap: `min(40, 14 + 2 * prestigeCount)` (changed in fix 1, base was 10; 40 reached at prestigeCount 13).
- Generator items carry owner UUID + prestige epoch (prestigeCount) in PDC; placement requires owner == player and epoch == current prestigeCount (added in fix 1).
- Prestige resets: balance (to 100), all generators, runEarned. Keeps: prestigePoints, prestigeCount, lifetimeEarned, cosmetics, name.
- Offline catch-up on join: `elapsed = min(now - lastSeen, 8 h)`; run production for that many seconds; the buffer cap bounds the result. Negative elapsed (clock skew) = 0.
- Money is `long`; saturating add at `Long.MAX_VALUE / 2`.

## 2. Style guide

Theme: "industrial mine / forge". Clean, short, numbers-forward. Money always with thousands separators and short suffix in GUIs (1.2K, 3.4M, 50B, 2.1T), full separators in chat confirmations.

Palette (MiniMessage):
| Role | Tag | Use |
|---|---|---|
| Primary / brand | `<gradient:#f7b733:#fc4a1a>` | server name, titles |
| Money | `<#55ff55>` (green) | all $ amounts |
| Prestige | `<#d17bff>` (purple) | points, multipliers, prestige |
| Tier names | Coal `<#555555>`, Copper `<#e07b39>`, Iron `<#d8d8d8>`, Gold `<#ffd24a>`, Diamond `<#4ae3ff>`, Netherite `<#6b4a5e>` | gen names |
| Info text | `<gray>` | labels |
| Error | `<#ff5555>` | refusals |
| Success | `<#55ff55>` | confirmations |

Message prefix: `<gradient:#f7b733:#fc4a1a><bold>GENS</bold></gradient> <dark_gray>»</dark_gray> ` . Tone: terse, second person, one line, no emoji. Examples:
- `Sold <#55ff55>$12,450</#55ff55> from 7 generators <gray>(x1.50 prestige)</gray>`
- `<#ff5555>You need $1,200 for a Copper Generator.`
- `<#ff5555>Generator cap reached (10/10). Prestige to raise it.`
- `Prestige complete! +<#d17bff>2 points</#d17bff>, multiplier now <#d17bff>x1.50</#d17bff>.`

All text lives in `messages.yml` (MiniMessage strings with `<placeholders>`), no hard-coded strings in listeners.

Naming: item names `<tier colour>Coal Generator <gray>[Lv 4]`; lore lists output/s, sell value, level. Gen item and placed block both carry PDC keys `gens:tier` (int) and `gens:level` (int). Plugin name `Gens`, package `dev.gens`, core package `dev.gens.core`.

### GUI sketches (54-slot / 27-slot chests, titles in brand gradient)

Generator upgrade GUI (27 slots, opens on right-click of own gen):
```
[ . ][ . ][ . ][ . ][GEN][ . ][ . ][ . ][ . ]
[ . ][ . ][SELL][ . ][UPG][ . ][PICK][ . ][ . ]
[ . ][ . ][ . ][ . ][CLS][ . ][ . ][ . ][ . ]
```
GEN: tier block with lore (level, items/s, buffer x/3600, $/s). SELL: sell this gen's buffer. UPG: next level cost and new output, green if affordable else red; shows "MAX". PICK: pick up gen (auto-sells its buffer, returns item with level).

Shop GUI `/gens` (27 slots): 6 tier icons in slots 10-15 (+ slot 22 prestige star, slot 26 close). Locked look (barrier name, red lore) not used in MVP; every tier is buyable when affordable (price in lore, green/red). Buying gives the gen item to inventory (no auto-place).

Prestige confirm (9 slots): left red "Cancel", centre star with lore "Gain +N points, multiplier x A -> x B, resets balance and generators", right green "Confirm".

## 3. Architecture

### Layout
```
server/
  pom.xml                  parent (packaging pom, modules core, plugin, Java 21)
  core/pom.xml             junit-jupiter 5.10+, surefire; NO paper deps
  core/src/main/java/dev/gens/core/...
  core/src/test/java/dev/gens/core/...
  plugin/pom.xml           paper-api 1.21.x (provided), repo.papermc.io, shade/none; depends on core
  plugin/src/main/java/dev/gens/plugin/...
  plugin/src/main/resources/{plugin.yml,config.yml,tiers.yml,messages.yml}
```
Build tool: Maven (installed in container). `mvn -pl core test` must pass offline-of-PaperMC. Plugin module is excluded from the default reactor via a profile (`-Pplugin`) so `mvn test` at root works here.

### core classes (package `dev.gens.core`)
- `GameConfig` (record): tiers list, formulas constants (growth 1.15, output per level 0.25, prestige step 0.25, base cap 10, cap per prestige 2, max cap 40, buffer cap 3600, min prestige 1M, start balance 100, max offline seconds 28800). `GameConfig.defaults()` returns table above.
- `Tier` (record): `int id, String name, long price, long sellValue`.
- `Formulas`: static pure functions listed above (`upgradeCost`, `itemsPerSecond`, `prestigeGain`, `prestigeMultiplier`, `genCap`).
- `BlockPos` (record): `String world, int x, int y, int z`.
- `Generator`: `UUID id? no -> BlockPos pos, int tier, int level, double buffer`.
- `PlayerState`: `UUID uuid, String name, long balance, long runEarned, long lifetimeEarned, int prestigePoints, int prestigeCount, long lastSeenEpochSec, Set<String> cosmetics, List<Generator> gens`. Mutated only through `Economy`.
- `Economy` (stateless service over `GameConfig`): `Result buy(PlayerState, tier)` returns price check (item grant is plugin side), `Result place(PlayerState, tier, level, BlockPos)` (checks cap, duplicate pos), `Result remove(PlayerState, BlockPos)` -> returns removed Generator after auto-selling its buffer, `Result upgrade(PlayerState, BlockPos)`, `SellResult sell(PlayerState)`, `SellResult sellOne(PlayerState, BlockPos)`, `PrestigeResult prestige(PlayerState)`, `PrestigePreview previewPrestige(PlayerState)`.
- `Production`: `void tick(PlayerState, double seconds)` advances all gens; `void catchUp(PlayerState, long nowEpochSec)` applies capped offline time and sets lastSeen.
- `Leaderboard`: `List<Entry> topBalance(Collection<PlayerState>, int n)`, `topPrestige(...)`. Sort: value desc, then name case-insensitive asc, then UUID asc (deterministic). Offline players included (plugin keeps a lightweight in-memory index loaded from files at startup).
- `PlayerCodec`: `String encode(PlayerState)` / `PlayerState decode(String)`. Line based `key=value`, first line `version=1`, one `gen=world,x,y,z,tier,level,buffer` line per gen. Unknown keys ignored, missing keys default, corrupt numeric -> `CodecException`. No external libs.
- `Money` (formatting): `short(long)` (1.2K...), `full(long)` with separators.

### plugin classes (package `dev.gens.plugin`, no logic beyond translation)
- `GensPlugin` (JavaPlugin): load config -> `GameConfig`, create `PlayerRepository`, register listeners/commands, schedule tasks.
- `PlayerRepository`: `ConcurrentHashMap<UUID, PlayerState>` for online players; files at `plugins/Gens/players/<uuid>.dat` (PlayerCodec text); write = temp file + `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)`; async writes via scheduler, synchronous on disable.
- `ProductionTask`: `runTaskTimer(plugin, 20, 20)` -> for each online player `Production.tick(state, 1.0)`; one tick per second, main thread, O(total gens).
- `AutosaveTask`: every 6000 ticks (5 min) async snapshot-encode then write.
- `JoinQuitListener`: load or create (start balance 100), `catchUp`, show summary; on quit save and unload.
- `GeneratorListener`: BlockPlaceEvent (read PDC from item, `Economy.place`, cancel on failure), BlockBreakEvent (own gen only, cancel drops, `Economy.remove`, give item with level), PlayerInteractEvent right-click opens upgrade GUI, explosion events remove placed gen blocks from the blast list (gens are not destructible in MVP). Non-owners cannot break or open. Placed block positions are indexed `BlockPos -> UUID owner` in memory for lookup (rebuilt on join).
- `GuiManager` + `ShopGui`, `UpgradeGui`, `PrestigeGui`: InventoryHolder-based, cancel all clicks, call Economy, re-render.
- Commands (Brigadier or plain `CommandExecutor`, builder's choice):
  | Command | Permission | Default |
  |---|---|---|
  | `/gens` (open shop) | `gens.use` | true |
  | `/sell` | `gens.use` | true |
  | `/prestige` | `gens.use` | true |
  | `/baltop` | `gens.use` | true |
  | `/prestigetop` | `gens.use` | true |
  | `/gens give <player> <tier> [level]` | `gens.admin` | op |
  | `/gens reload` | `gens.admin` | op |
  | `/gens setbal <player> <amount>` | `gens.admin` | op |
- Storage of gen item: PDC on ItemMeta and, when placed, the owner-state record is the source of truth (block has no TileState PDC for plain blocks). On server start, positions in player files are not re-validated until the owner joins; on join, any recorded gen whose block is no longer the expected material is dropped from state and the player is told.
- Config files: `config.yml` (autosave interval, baltop size 10, formula constants), `tiers.yml`, `messages.yml`.
- Performance guard: max 40 gens/player, tick is arithmetic only, no per-gen entities or holograms in MVP.

## 4. Player journey

First 5 minutes: join with $100 and a chat hint ("/gens to buy your first generator"). Buy Coal Generator for exactly $100, place it (income $1/s). Within 100 s they own the money for the second coal gen; at ~2 min /sell feels like a loop. Upgrade GUI shows the next level is cheap (50 for coal), so first clicks are quick wins. By minute 5 about 3-4 coal gens, first upgrades, Copper in sight (1,200).

First hour: climb Copper then Iron; hit gen cap 10 and must choose which tiers to keep/pick up (cap forces quality over quantity). Check /baltop to see rivals. Goal text on the shop star: "Earn $1,000,000 this run to prestige". Target (to verify by simulation): first prestige reachable roughly 1.5-4 h of online time for an efficient player.

Day 3: 2-4 prestiges done, multiplier x1.5-2.0, cap 14-18, Gold/Diamond tiers; second run clearly faster (target >=25% shorter than run 1), so the reset feels rewarding (F1). Competition via /baltop and /prestigetop; cosmetic gen skins/tags (later monetisation, F: monetization) as vanity goals. Return hooks: buffers fill while offline up to 1 h per gen (collect on join), leaderboard position, next tier price, prestige preview "+N points available". Events/auto-sell are the planned round-2 retention layer.

## 5. Acceptance criteria

Legend: [CORE] = JUnit test in `server/core`, runnable here via `mvn -f server/pom.xml -pl core test`. [LIVE] = needs a Paper server (not testable here; stage 4 should mark as UNVERIFIED, not FAIL, if absent). [BUILD] = build/inspection.

Build and structure
1. [BUILD] `mvn -f server/pom.xml -pl core test` exits 0, with at least 40 passing tests and 0 failures.
2. [BUILD] `grep -rE "org\.bukkit|io\.papermc|net\.kyori|com\.destroystokyo" server/core/src` returns nothing.
3. [BUILD] `server/plugin` contains `plugin.yml` (api-version 1.21), main class, listeners, commands, GUIs, repository; all game math calls into `dev.gens.core` (no duplicated formulas: grep for `1.15` and `0.25` in plugin sources finds nothing).

Config and tiers
4. [CORE] `GameConfig.defaults()` has exactly 6 tiers with prices 100; 1,200; 15,000; 200,000; 3,000,000; 50,000,000 and sell values 1; 6; 30; 150; 900; 5,000 (tiers 2-6 changed in fix 1), strictly increasing.
5. [CORE] A new `PlayerState` has balance 100, 0 gens, 0 prestige, runEarned 0.

Formulas
6. [CORE] `itemsPerSecond(level)` = 1.0 at L0, 1.25 at L1, 8.5 at L30.
7. [CORE] `upgradeCost(tier1, 0) == 50`; `upgradeCost(tier1, 10) == 203`; cost strictly increasing in level for every tier; `upgradeCost` at level 30 throws or returns `MAX` result (no cost beyond max level).
8. [CORE] `prestigeGain(1_999_999) == 0`; `prestigeGain(2_000_000) == 1`; `prestigeGain(8_000_000) == 2`; `prestigeGain(200_000_000) == 10` (changed in fix 1); never negative; monotonic non-decreasing.
9. [CORE] `prestigeMultiplier(0) == 1.0`, `(2) == 2.0`, `(10) == 6.0` (changed in fix 1).
10. [CORE] `genCap(0)==14`, `genCap(1)==16`, `genCap(13)==40`, `genCap(100)==40` (changed in fix 1).

Placement, cap, upgrade
11. [CORE] Placing a gen when `gens.size() == genCap` returns a failure result and leaves state unchanged; placing at an occupied `BlockPos` fails.
12. [CORE] Upgrade with insufficient balance fails with no state change; with sufficient balance deducts exactly `upgradeCost` and increments level by 1; at level 30 it fails with "max level".
13. [CORE] `buy(tier)` with balance < price fails and leaves balance unchanged; with balance >= price deducts exactly the price (starting balance 100 buys a Coal gen leaving 0).
14. [CORE] `remove` returns the Generator with its tier and level intact and credits the floor of its buffer value to balance and `runEarned`.

Production and selling
15. [CORE] One Coal L0 gen, `tick(60.0)` -> buffer 60.0; `tick` split into 60 x 1.0 gives the same buffer within 1e-9.
16. [CORE] Buffer never exceeds 3,600 regardless of tick size (e.g. `tick(100000)` -> 3600.0).
17. [CORE] `sell` with 3 gens of different tiers and buffers, multiplier 1.0, returns the exact expected sum; balance, `runEarned`, `lifetimeEarned` all increase by that sum; buffers keep only the fractional part.
18. [CORE] `sell` with prestigePoints 2 yields exactly 1.5x (floored once at the end) compared to 0 points on identical state.
19. [CORE] `sell` with empty buffers returns amount 0 and a "nothing to sell" status; state unchanged.
20. [CORE] Offline catch-up: lastSeen 2 h ago -> production runs for 7,200 s then caps; lastSeen 30 days ago -> only 28,800 s applied (with 3,600 buffer cap results equal); lastSeen in the future -> 0 s applied; lastSeen updated to now.

Prestige
21. [CORE] `prestige` with runEarned < 2,000,000 fails with no state change; `previewPrestige` reports gain 0.
22. [CORE] `prestige` with runEarned 8,000,000 gives +2 points, +1 prestigeCount, balance reset to 100, gens cleared, runEarned 0; lifetimeEarned, cosmetics and name unchanged.
23. [CORE] After prestige, repeated prestige is blocked until a fresh 2,000,000 is earned.
24. [CORE] Balance simulation (fix 1: tested with BOTH a naive never-replace bot and a replace-aware planner bot that replaces the weakest gen at the cap and saves for the best option, at sell intervals 30/60/300 s): a deterministic greedy bot (buys the best affordable payback tier or upgrade, sells every 30 s, respects cap) reaches first prestige within 1 h to 6 h simulated time, and its second run (with the points from the first) finishes at least 25% faster than the first. If out of range, builder tunes constants in `GameConfig.defaults()` and records final values in its report.

Leaderboard
25. [CORE] `topBalance(players, 10)` returns the 10 richest in descending order; fewer than 10 players returns all; ties broken by name case-insensitive then UUID; stable across repeated calls and input order shuffles.
26. [CORE] `topPrestige` orders by prestigePoints desc then lifetimeEarned desc then name.
27. [CORE] Leaderboard includes players with no gens and offline players (pure function of the collection given).

Persistence
28. [CORE] `PlayerCodec.decode(encode(p))` equals `p` for: new player, player with 40 gens across all tiers/levels/fractional buffers, prestiged player, player with cosmetics, and a name containing `=` or unicode.
29. [CORE] `decode` of text with unknown extra keys succeeds; with a non-numeric balance throws `CodecException`; with missing keys uses defaults; with `version` greater than supported throws `CodecException`.
30. [CORE] Money saturates: adding to a balance near `Long.MAX_VALUE / 2` does not overflow or go negative.
31. [LIVE] Player files are written via temp file + atomic move; killing the server mid-autosave leaves either old or new file, never a truncated one (inspect `players/` after `kill -9`).
32. [LIVE] Join, place 3 gens, quit, restart server, rejoin: gens, levels, balance restored; recorded gens whose block is missing are dropped with a message.

Plugin behaviour (live)
33. [LIVE] New player receives $100 and `/gens` shop; buying Coal removes $100 and gives a named, lored Coal Generator item with PDC tier=1, level=0.
34. [LIVE] Placing the item registers the gen and income starts; breaking it returns the item with its level preserved and sells its buffer; another player cannot break or open it; explosions do not destroy it.
35. [LIVE] `/sell`, `/prestige` (confirm GUI), `/baltop`, `/prestigetop` work and print the formatted messages from `messages.yml`; admin commands denied without `gens.admin`.
36. [LIVE] 20 online players with 40 gens each: production task averages under 1 ms per run (Spark or timings).
37. [LIVE] Server shutdown saves all online players (no data loss since last autosave).

Policy
38. [BUILD] No class, config key, or command grants purchasable gameplay advantage; the only monetisation field is `cosmetics` (set of string ids) and nothing in `Economy`/`Production`/`Formulas` reads it.
39. [BUILD] README or config comments state "cosmetics-only monetisation (Mojang EULA)".

## 6. Handoff notes for builder (stage 3)
- Start with core + tests (criteria 1-30), then plugin adapter; keep the plugin thin and uncompiled-here, so keep it small and conventional (Paper API 1.21.x, `plugin.yml`, no NMS).
- Plugin module behind Maven profile so root `mvn test` works without PaperMC repo.
- Record any tuned constants and the simulation result (criterion 24) in `pipeline/03-workload/`.

## Summary
1. MVP = 6 gen tiers (Coal..Netherite), upgrade to L30, /sell, sqrt-gain prestige with x(1+0.25p) multiplier and larger cap, /baltop and /prestigetop, per-player cap 10 (+2 per prestige, max 40), atomic per-player save with capped offline catch-up.
2. Architecture: Maven multi-module; `server/core` pure Java (Economy, Production, Formulas, Leaderboard, PlayerCodec) and `server/plugin` thin Paper adapter.
3. Style: forge-themed MiniMessage palette (orange gradient brand, green money, purple prestige, tier colours), terse one-line messages in `messages.yml`, 3 small chest GUIs.
4. 39 numbered acceptance criteria; 30 checkable by core JUnit/greps here, 9 marked [LIVE], including a balance simulation (first prestige 1-6 h, run 2 at least 25% faster).
5. Monetisation is cosmetics-only (data field, no store in MVP); events, auto-sell, danger zone, auction, seasons deferred to later rounds.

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

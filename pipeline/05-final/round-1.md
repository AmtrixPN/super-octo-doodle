# Round 1 final - Generators server (Paper 1.21.x, Java 21)

Stage 4 verdict: PASS after one fix attempt. 60 core tests green. Plugin module written but NOT compiled (repo.papermc.io blocked in the build container). Live criteria 31-37 UNTESTED. No real player data exists.

## 1. Was it worth it?

**Score: 6 / 10.**

What stage 1 said would make a gens server pop, versus what exists:

| Stage 1 finding | Built and passing? |
|---|---|
| Prestige with a felt payoff (F1) | Yes, in core. Stage 4 re-simulated it independently: first prestige in 1-6 h, run 2 is 30-50% faster. Run 2 and run 3 are meaningfully faster, so the payoff is felt. Tested, not played. |
| Leaderboards (F2) | Yes, /baltop and /prestigetop, with offline players included. Core-tested. |
| Clear tier ladder, costs steeper than output (F3) | Yes. 6 tiers, Coal to Netherite, upgrade levels 0-30. |
| Low-friction onboarding (F8) | Written (starting balance, /gens shop, place and earn). Unverified live. |
| Cosmetics-only monetisation (Mojang EULA) | Yes. Only a `cosmetics` data field exists. No store yet. Stated in README, config.yml and plugin.yml. |
| Player economy and auctions (F4), events (F5), danger zone (F6), quests and auto-sell (F7) | Not built. Deferred by design. |

Reasoning for 6:
- For: the economy is the hard part to get right, and it is the part that is verified. It is pure Java with 60 passing tests, a balance simulation checked by an independent bot, and anti-exploit fixes (prestige item hoarding, ghost gens, save ordering). That is a solid base.
- Against, and honestly large: the product a player touches (the Paper plugin, with its events, GUIs, persistence and performance) has never been compiled or run. Compile errors against the Paper API are likely on the first real build. Stage 1 was built from search snippets only, since page fetches were blocked, so "what makes gens servers pop" is design direction, not evidence. No hook feature (danger zone, events) exists, and the category is saturated with dead servers (130 listed on minecraftservers.org, most near-empty). Video scripts 1, 2, 3 and 5 are producible from what exists. Script 4 is not.
- It is worth continuing, but it is not a launchable server yet. A 6 reflects a strong verified core and an unverified shell.

## 2. How does it look?

A new player joins and sees, in chat (prefix is an orange gradient "GENS" plus a dark-grey chevron):
- `Welcome! You start with $<balance>. Use /gens to buy your first generator.`
- Returning player: `Welcome back! Your generators produced for <time> while you were away. Use /sell.`

Commands: `/gens` (opens the shop GUI; admins also get `give`, `reload` and `setbal`), `/sell`, `/prestige`, `/baltop`, `/prestigetop`. `gens.use` defaults to true and `gens.admin` to op.

Three small chest GUIs: the shop ("Generators"), the per-generator upgrade GUI ("Generator") and a purple prestige confirm ("Prestige").

Generators are real blocks, one per tier: Coal block (tier 1, price 100, sell 1), Copper (1,200, 6), Iron (15,000, 30), Gold (200,000, 150), Diamond (3,000,000, 900) and Netherite (50,000,000, 5,000). Tier names carry their own colours. The generator item stores its tier and level in PDC and is stamped with its owner and prestige epoch.

Typical messages, quoted from `messages.yml`:
- `Bought a <name> for $<price>. Place it to start earning.`
- `Placed <name> (<count>/<cap>).`
- `Sold $<amount> from <count> generators (x<mult> prestige)`
- `Upgraded <name> to level <level> for $<price>.`
- `Earn $<needed> this run to prestige (you have $<have>).`
- `Prestige complete! +<points> points, multiplier now x<mult>.`
- Errors are terse red lines such as `Generator cap reached (<count>/<cap>). Prestige to raise it.` and `Generators cannot be destroyed.` (explosion protection).

Pacing, as simulated: first prestige after about 1.3 to 5.3 hours of play, depending on how efficiently the player plays. Run 2 is about 30-50% faster, and by run 3 an expert prestiges in about 35 minutes. Prestige is gated at $2,000,000 earned in the run, and the base generator cap is 14. The look and feel above is read from code and config. Nobody has seen it on a screen.

## 3. Ready-to-launch checklist

Done:
- [x] Core game rules, 60 JUnit tests green (`cd server && mvn test`).
- [x] Balance simulation within targets, independently confirmed by stage 4.
- [x] Anti-exploit: prestige item stamping and purge, ghost-gen guards (explosions, pistons, burn, fade, fluid), validation on join and every 30 s.
- [x] Persistence by design: encoded on main thread, single FIFO writer, fsync plus ATOMIC_MOVE, drain on disable. Bad files are quarantined.
- [x] Cosmetics-only monetisation stated in README, config and plugin.yml.
- [x] Plugin source, plugin.yml, config.yml, tiers.yml, messages.yml, README with build and run steps.

Left, in order. Steps 1-4 are for a human on a machine with normal internet:
1. **Build the plugin** on a machine that can reach repo.papermc.io: `cd server && mvn -Pplugin clean package` (see `server/README.md`). Expect to fix a few Paper/Adventure API compile errors on the first build. The jar lands in `server/plugin/target/`.
2. **Run a Paper 1.21.4 test server.** Drop the jar in `plugins/`, accept the EULA, start it, and join with a real client.
3. **Check acceptance criteria 31-37** (see `pipeline/04-stats/report.md`). Roughly:
   - 31: `kill -9` the server during an autosave, restart, and confirm no data corruption.
   - 32: restart round trip. Gens and balance come back, and missing blocks are reported on join.
   - 33-35, 37: shop, place and break flow, upgrade GUI, WorldGuard cancel on place, wither, TNT and pistons near gens, and the prestige item-hoarding attempt.
   - 36: Spark profile with about 20 players x 40 gens.
4. **Put real data in `pipeline/04-stats/input/`** for round 2. Use the server logs and player counts: joins, session lengths, who prestiged and when, and /baltop snapshots. Stage 4 did no retention or usage analysis because the folder was empty.
5. Needs a host (VPS or managed Paper hosting), a domain, and a server list entry (minecraftservers.org etc.).
6. Needs videos recorded (section 5) once the server runs.
7. Non-blocking, before a public launch: README note on the manual tiers.yml and messages.yml migration (see Next round).

## 4. Next round (brief for the loop)

Top three improvements:

1. **Get the plugin compiled and live-tested, then analyze real data.** Evidence: stage 4 marks criteria 31-37 UNTESTED, and stage 1 and stage 4 both name missing live data as the biggest gap. Do the human steps in section 3 first. Round 2 stage 1 should then use that data (retention, where players stall, whether the 1-6 h first prestige feels right) instead of snippets. If page fetches are available, also pull live player counts for top gens servers, Reddit threads and TikTok view data.
2. **Add one clip-able hook feature, most likely the danger zone or timed events.** Evidence: F5 and F6 (events, a 2x-loot risk zone) are the differentiators from dead clone servers, and video script 4 cannot be shot without it. A timed global multiplier event is the cheapest start. Both must stay non-pay-to-win.
3. **Cosmetic shop and monetisation path.** Evidence: F-monetisation. The `cosmetics` field exists with no store. Gen skins, name colours, tags and effects are the only EULA-safe revenue. Do this after the hook feature, since it needs players first.

Non-blocking notes carried over from stage 4 (do these alongside the above; none is a launch blocker):
- **Cross-player position index.** `canPlace` checks only the placer's own gens and `indexAdd` overwrites by position. If a gen block is destroyed by something uncovered (WorldEdit, /setblock) and another player places there before the owner is validated, the old owner's later pick-up or prestige can remove the new owner's block. Fix: refuse a position already in `blockOwners` in `canPlace` or at commit, and make `removeBlock` verify owner or material.
- **Manual tiers.yml / messages.yml migration.** `saveResource(..., false)` does not overwrite existing files. An existing server keeps old sell values and lacks the 4 new message keys (it prints "missing message: ..."). Document it in the README, or add a config-version check.
- **loadAll on the main thread.** All player files are read at startup. Fine for a small server. Move it off-thread, or load lazily with an index, if the player count grows.
- Smaller: `dropUnknownTiers` on reload leaves physical blocks behind. `removeBlock` can load a chunk synchronously during prestige (14-40 blocks, acceptable). The balance margin of the naive bot to 6 h is thin (0.67 h), so any sell-value retune must re-run the simulation.

## 5. Marketing pack

Three scripts from stage 1, refined to what was built. Do not record anything until the plugin runs live. Use real footage from the test server, since the generators are normal blocks.

**1. "From 1 coal gen to prestige"** (15-25 s, vertical). Hook (0-2 s): balance counter ticking $100 to $2,000,000 in text on screen. Shots: buy the first Coal gen from the /gens shop and place it; /sell and the green `Sold $...` message; upgrade level-ups; tier unlocks Copper then Iron then Gold in the shop; end on the prestige confirm GUI. Caption: "How long until your first prestige?" On-screen: "Day 1". Tags: #minecraft #gens #fyp #minecraftserver #shorts. Stays honest: first prestige really is 1-6 h of play, so show the speed-up (a time-lapse cut is fine and should be labelled as such).

**2. "I prestiged and it was worth it"** (15-25 s). Hook: the purple Prestige GUI plus "RESET?" text. Shots: confirm; the gens vanish; `Prestige complete! +<points> points, multiplier now x<mult>`; then a speed-run back to the old spot, with a stat card "Run 1: first prestige ... / Run 2: about 30-50% faster" using the numbers from the real test. Caption: "Prestige actually pays off". This answers the main complaint from stage 1 (resets with tiny gains).

**3. "Free to play, you can't buy a win"** (15-20 s). Hook text: "This gens server literally can't be bought". Shots: scroll /gens, the shop shows only gens bought with in-game money; /baltop with the top player; and, once the cosmetic shop exists (round 2), the skins and tags. Caption: "Skill and time only". Only record this after the cosmetic shop is real. Until then, use the /baltop part only. Make no cosmetics claims on screen for items that don't exist yet, and disclose any paid creator deals.

Dropped for now: script 3 of stage 1 ("richest player", needs a populated leaderboard), script 4 (danger zone, not built). The "1 billion" claim in stage 1 script 1 was changed, since the real ladder tops out lower than that in early play.

## 6. Summary of limits (honesty box)
- Stage 1 evidence: search snippets only. Treat "what makes gens pop" as hypotheses.
- Plugin: written, reviewed by stage 4, never compiled or run.
- Live criteria 31-37: untested. No player data of any kind.

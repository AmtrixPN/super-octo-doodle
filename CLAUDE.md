# super-octo-doodle

## 5-agent pipeline
Five Sonnet subagents in `.claude/agents/` run in a loop. Start it with `/pipeline <brief>`.

| # | Agent | Folder | Question it answers |
|---|---|---|---|
| 1 | data-researcher | `pipeline/01-data/` | What's trending and why? (sources, CSV, charts, video scripts) |
| 2 | integration-designer | `pipeline/02-integration/` | How does it fit in, and what style works? |
| 3 | builder | `pipeline/03-workload/` + `server/` | Build it, and improve what we already have |
| 4 | stats-tester | `pipeline/04-stats/` | Does it work? If not, why not? |
| 5 | finalizer | `pipeline/05-final/` | Was it worth it, and how does it look? |

Loop rule: stage 4 `VERDICT: FAIL` sends work back to stage 3 (max 2 fix attempts per round). Stage 5's "Next round" becomes the next brief.

Real player data goes in `pipeline/04-stats/input/` (server logs, player counts). Agents never invent player data.

## Current project: Generators server
Minecraft Paper 1.21.x generators server, built from scratch in `server/`.
- `server/core` — pure Java game logic with JUnit tests (builds anywhere).
- `server/plugin` — Paper plugin. Needs `repo.papermc.io` reachable to compile.

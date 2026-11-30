---
description: Run the 5-agent loop (data → integration → workload → stats → final) on a project brief
argument-hint: <project brief> [--rounds N]
---

Run the 5-stage agent pipeline on this brief: $ARGUMENTS

Default max rounds: 2 (override with `--rounds N`). Max fix attempts per round: 2.

For each round N:
1. Agent `data-researcher` — brief + round N. Skip on fix attempts.
2. Agent `integration-designer` — round N.
3. Agent `builder` — round N.
4. Agent `stats-tester` — round N. Read the first line of `pipeline/04-stats/report.md`.
   - `VERDICT: FAIL` and fix attempts left → go back to step 3 (builder fixes the FAILs), then step 4 again.
   - Otherwise continue.
5. Agent `finalizer` — round N.
6. Commit everything with message `pipeline: round N — <verdict>`.
7. If another round is allowed, the next round's brief is the "Next round" section of `pipeline/05-final/LATEST.md`.

Run stages one at a time — each reads the previous stage's folder. After each stage, tell the user in one line what it produced. At the end, summarize the verdict, the score from the finalizer, and what needs a human (live server, real players, recording videos).

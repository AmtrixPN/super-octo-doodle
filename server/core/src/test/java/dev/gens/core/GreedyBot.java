package dev.gens.core;

import java.util.UUID;

/**
 * Deterministic greedy simulation bot. Uses only Economy/Production/Formulas. Every second it ticks
 * production; every {@code sellInterval} seconds it sells and then spends on the candidate with the best
 * payback (waiting/saving if that candidate is not yet affordable).
 */
final class GreedyBot {
    final GameConfig cfg;
    final Economy eco;
    final Production prod;
    final int sellInterval;
    int posCounter = 0;

    GreedyBot(GameConfig cfg, int sellInterval) {
        this.cfg = cfg;
        this.eco = new Economy(cfg);
        this.prod = new Production(cfg);
        this.sellInterval = sellInterval;
    }

    /** Plays one run until prestige is available; returns elapsed seconds (or -1 if maxSeconds exceeded). */
    long playRun(PlayerState p, long maxSeconds) {
        long t = 0;
        while (t < maxSeconds) {
            prod.tick(p, 1.0);
            t++;
            if (t % sellInterval == 0) {
                eco.sell(p);
                if (eco.previewPrestige(p).available()) {
                    return t;
                }
                spend(p);
            }
        }
        return -1;
    }

    private BlockPos nextPos() {
        return new BlockPos("sim", posCounter++, 64, 0);
    }

    private double income(int tier, int level) {
        return Formulas.itemsPerSecond(cfg, level) * cfg.tier(tier).sellValue();
    }

    private void spend(PlayerState p) {
        for (int guard = 0; guard < 1000; guard++) {
            int cap = Formulas.genCap(cfg, p.prestigeCount());
            double bestPb = Double.MAX_VALUE;
            Runnable bestAction = null;
            long bestCost = 0;

            // Candidate: buy a new tier (only below the cap)
            for (Tier t : cfg.tiers()) {
                double gain = income(t.id(), 0);
                if (p.gens().size() >= cap) {
                    continue; // respects the cap: never replaces
                }
                if (gain <= 0) {
                    continue;
                }
                double pb = t.price() / gain;
                if (t.price() <= p.balance() && pb < bestPb) {
                    bestPb = pb;
                    bestCost = t.price();
                    final int tid = t.id();
                    bestAction = () -> {
                        eco.buy(p, tid);
                        eco.place(p, tid, 0, nextPos());
                    };
                }
            }
            // Candidate: upgrade a generator
            for (Generator g : p.gens()) {
                if (g.level() >= cfg.maxLevel()) {
                    continue;
                }
                long cost = Formulas.upgradeCost(cfg, cfg.tier(g.tier()), g.level());
                double gain = income(g.tier(), g.level() + 1) - income(g.tier(), g.level());
                double pb = cost / gain;
                if (cost <= p.balance() && pb < bestPb) {
                    bestPb = pb;
                    bestCost = cost;
                    final BlockPos pos = g.pos();
                    bestAction = () -> eco.upgrade(p, pos);
                }
            }
            if (bestAction == null) {
                return; // nothing affordable
            }
            bestAction.run();
        }
    }

    static PlayerState newPlayer(GameConfig cfg) {
        return PlayerState.create(UUID.randomUUID(), "bot", cfg);
    }
}

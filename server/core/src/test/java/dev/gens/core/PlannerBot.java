package dev.gens.core;

import java.util.UUID;

/**
 * Replace-aware planner bot. Every {@code sellInterval} seconds it sells, then picks the single best-payback
 * option among: buy a new gen (below cap), upgrade a gen, or REPLACE the weakest gen with a better tier
 * (at the cap, or any time it pays back faster). If the best option is not affordable yet it saves for it
 * (spends nothing). Uses only Economy/Production/Formulas.
 */
final class PlannerBot {
    final GameConfig cfg;
    final Economy eco;
    final Production prod;
    final int sellInterval;
    int posCounter = 0;

    PlannerBot(GameConfig cfg, int sellInterval) {
        this.cfg = cfg;
        this.eco = new Economy(cfg);
        this.prod = new Production(cfg);
        this.sellInterval = sellInterval;
    }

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

    private double income(int tier, int level) {
        return Formulas.itemsPerSecond(cfg, level) * cfg.tier(tier).sellValue();
    }

    private void spend(PlayerState p) {
        for (int guard = 0; guard < 1000; guard++) {
            int cap = Formulas.genCap(cfg, p.prestigeCount());
            boolean atCap = p.gens().size() >= cap;
            double bestPb = Double.MAX_VALUE;
            long bestCost = 0;
            Runnable best = null;

            Generator weakest = null;
            for (Generator g : p.gens()) {
                if (weakest == null || income(g.tier(), g.level()) < income(weakest.tier(), weakest.level())) {
                    weakest = g;
                }
            }
            for (Tier t : cfg.tiers()) {
                final int tid = t.id();
                if (!atCap) {
                    double pb = t.price() / income(tid, 0);
                    if (pb < bestPb) {
                        bestPb = pb;
                        bestCost = t.price();
                        best = () -> {
                            eco.buy(p, tid);
                            eco.place(p, tid, 0, new BlockPos("sim", posCounter++, 64, 0));
                        };
                    }
                } else if (weakest != null && income(tid, 0) > income(weakest.tier(), weakest.level())) {
                    // replace: the removed gen's buffer is auto-sold by remove(); its upgrade levels are lost
                    double gain = income(tid, 0) - income(weakest.tier(), weakest.level());
                    double pb = t.price() / gain;
                    if (pb < bestPb) {
                        bestPb = pb;
                        bestCost = t.price();
                        final BlockPos wp = weakest.pos();
                        best = () -> {
                            eco.remove(p, wp);
                            eco.buy(p, tid);
                            eco.place(p, tid, 0, new BlockPos("sim", posCounter++, 64, 0));
                        };
                    }
                }
            }
            for (Generator g : p.gens()) {
                if (g.level() >= cfg.maxLevel()) {
                    continue;
                }
                long cost = Formulas.upgradeCost(cfg, cfg.tier(g.tier()), g.level());
                double gain = income(g.tier(), g.level() + 1) - income(g.tier(), g.level());
                double pb = cost / gain;
                if (pb < bestPb) {
                    bestPb = pb;
                    bestCost = cost;
                    final BlockPos pos = g.pos();
                    best = () -> eco.upgrade(p, pos);
                }
            }
            if (best == null || bestCost > p.balance()) {
                return; // save for the best option
            }
            best.run();
        }
    }

    static PlayerState newPlayer(GameConfig cfg) {
        return PlayerState.create(UUID.randomUUID(), "planner", cfg);
    }
}

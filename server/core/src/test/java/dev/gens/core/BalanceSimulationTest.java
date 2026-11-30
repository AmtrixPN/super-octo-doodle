package dev.gens.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/**
 * Criterion 24 against two bots: the naive best-payback bot that never replaces a generator at the cap
 * (lower bound) and the replace-aware planner (what a guide-reading player does). BOTH must land the first
 * prestige in 1h..6h and the second run must be at least 25% faster, at several sell intervals.
 */
class BalanceSimulationTest {
    private static final long MAX = 200L * 3600;

    private record Runs(long run1, long run2) {
        double speedup() { return 1.0 - (double) run2 / run1; }
    }

    private static Runs play(String label, int interval, boolean planner) {
        GameConfig cfg = GameConfig.defaults();
        PlayerState p = GreedyBot.newPlayer(cfg);
        long r1, r2;
        if (planner) {
            PlannerBot b = new PlannerBot(cfg, interval);
            r1 = b.playRun(p, MAX);
            assertTrue(r1 > 0, label + " run 1 never reached prestige");
            assertTrue(b.eco.prestige(p).ok());
            r2 = b.playRun(p, MAX);
        } else {
            GreedyBot b = new GreedyBot(cfg, interval);
            r1 = b.playRun(p, MAX);
            assertTrue(r1 > 0, label + " run 1 never reached prestige");
            assertTrue(b.eco.prestige(p).ok());
            r2 = b.playRun(p, MAX);
        }
        assertTrue(r2 > 0, label + " run 2 never reached prestige");
        Runs r = new Runs(r1, r2);
        System.out.printf("SIM %-8s interval=%3ds run1=%.2fh run2=%.2fh speedup=%.1f%%%n",
                label, interval, r1 / 3600.0, r2 / 3600.0, 100.0 * r.speedup());
        return r;
    }

    private static void assertCriterion(String label, int interval, boolean planner) {
        Runs r = play(label, interval, planner);
        assertTrue(r.run1() >= 3600 && r.run1() <= 6 * 3600,
                label + "@" + interval + "s first prestige at " + r.run1() + "s outside 1h..6h");
        assertTrue(r.run2() >= 3600 * 0.5, label + " run 2 implausibly short: " + r.run2());
        assertTrue(r.run2() <= 0.75 * r.run1(),
                label + "@" + interval + "s run 2 (" + r.run2() + "s) not >=25% faster than run 1 (" + r.run1() + "s)");
    }

    @Test
    void naiveBotFirstPrestigeWithinTargetAndSecondRunFaster() {
        for (int iv : new int[] {30, 60, 300}) {
            assertCriterion("naive", iv, false);
        }
    }

    @Test
    void replaceAwarePlannerFirstPrestigeWithinTargetAndSecondRunFaster() {
        for (int iv : new int[] {30, 60, 300}) {
            assertCriterion("planner", iv, true);
        }
    }

    @Test
    void plannerActuallyReplacesAtTheCap() {
        // Guards against the planner degenerating into the naive bot (the original test's weakness).
        GameConfig cfg = GameConfig.defaults();
        PlannerBot b = new PlannerBot(cfg, 30);
        PlayerState p = PlannerBot.newPlayer(cfg);
        assertTrue(b.playRun(p, MAX) > 0);
        assertTrue(b.posCounter > Formulas.genCap(cfg, 0),
                "planner placed only " + b.posCounter + " gens: it never replaced anything");
    }

    @Test
    void simulationIsDeterministic() {
        GameConfig cfg = GameConfig.defaults();
        assertEquals(new GreedyBot(cfg, 30).playRun(GreedyBot.newPlayer(cfg), MAX),
                new GreedyBot(cfg, 30).playRun(GreedyBot.newPlayer(cfg), MAX));
        assertEquals(new PlannerBot(cfg, 30).playRun(PlannerBot.newPlayer(cfg), MAX),
                new PlannerBot(cfg, 30).playRun(PlannerBot.newPlayer(cfg), MAX));
    }

    @Test
    void startingBalanceBuysExactlyOneCoalGen() {
        GameConfig cfg = GameConfig.defaults();
        PlayerState p = GreedyBot.newPlayer(cfg);
        assertTrue(new Economy(cfg).buy(p, 1).ok());
        assertEquals(0, p.balance());
    }
}

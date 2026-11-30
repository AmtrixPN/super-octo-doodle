package dev.gens.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BalanceSimulationTest {
    @Test
    void firstPrestigeWithinTargetAndSecondRunFaster() {
        GameConfig cfg = GameConfig.defaults();
        GreedyBot bot = new GreedyBot(cfg, 30);
        PlayerState p = GreedyBot.newPlayer(cfg);

        long run1 = bot.playRun(p, 24 * 3600);
        assertTrue(run1 > 0, "run 1 never reached prestige");
        long earned1 = p.runEarned();
        assertTrue(bot.eco.prestige(p).ok());

        long run2 = bot.playRun(p, 24 * 3600);
        assertTrue(run2 > 0, "run 2 never reached prestige");

        System.out.printf("SIM run1=%ds (%.2fh, earned %d, points after=%d) run2=%ds (%.2fh) speedup=%.1f%%%n",
                run1, run1 / 3600.0, earned1, p.prestigePoints(), run2, run2 / 3600.0,
                100.0 * (1.0 - (double) run2 / run1));

        assertTrue(run1 >= 3600 && run1 <= 6 * 3600, "first prestige at " + run1 + "s outside 1h..6h");
        assertTrue(run2 <= 0.75 * run1, "run 2 (" + run2 + "s) not >=25% faster than run 1 (" + run1 + "s)");
    }

    @Test
    void simulationIsDeterministic() {
        GameConfig cfg = GameConfig.defaults();
        long a = new GreedyBot(cfg, 30).playRun(GreedyBot.newPlayer(cfg), 24 * 3600);
        long b = new GreedyBot(cfg, 30).playRun(GreedyBot.newPlayer(cfg), 24 * 3600);
        assertEquals(a, b);
    }

    @Test
    void startingBalanceBuysExactlyOneCoalGen() {
        GameConfig cfg = GameConfig.defaults();
        PlayerState p = GreedyBot.newPlayer(cfg);
        assertTrue(new Economy(cfg).buy(p, 1).ok());
        assertEquals(0, p.balance());
    }
}

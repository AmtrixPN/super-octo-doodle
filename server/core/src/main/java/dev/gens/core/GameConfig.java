package dev.gens.core;

import java.util.List;

/**
 * All tunable game constants. Defaults mirror pipeline/02-integration/design.md, with any
 * balance tuning recorded in pipeline/03-workload/changelog.md.
 */
public record GameConfig(
        List<Tier> tiers,
        double upgradeGrowth,          // upgrade cost multiplier per level
        double upgradeBaseFactor,      // first upgrade costs price * this
        int maxLevel,
        double baseItemsPerSecond,
        double outputPerLevel,         // extra output fraction per level
        double bufferCap,              // items per generator
        double prestigeStep,           // multiplier gain per prestige point
        long minPrestigeEarned,        // runEarned needed to prestige (also the sqrt divisor)
        int baseGenCap,
        int genCapPerPrestige,
        int maxGenCap,
        long startBalance,
        long maxOfflineSeconds) {

    public GameConfig {
        tiers = List.copyOf(tiers);
    }

    public static GameConfig defaults() {
        return new GameConfig(
                List.of(
                        new Tier(1, "Coal", 100L, 1L),
                        new Tier(2, "Copper", 1_200L, 8L),
                        new Tier(3, "Iron", 15_000L, 60L),
                        new Tier(4, "Gold", 200_000L, 450L),
                        new Tier(5, "Diamond", 3_000_000L, 3_400L),
                        new Tier(6, "Netherite", 50_000_000L, 25_000L)),
                1.15, 0.5, 30, 1.0, 0.25, 3600.0,
                0.25, 1_000_000L, 10, 2, 40, 100L, 8L * 3600L);
    }

    /** Tier by 1-based id, or null if unknown. */
    public Tier tier(int id) {
        if (id < 1 || id > tiers.size()) {
            return null;
        }
        return tiers.get(id - 1);
    }
}

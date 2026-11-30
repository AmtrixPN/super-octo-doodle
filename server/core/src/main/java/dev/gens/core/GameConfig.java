package dev.gens.core;

import java.util.List;

/**
 * All tunable game constants. Defaults mirror pipeline/02-integration/design.md, with any
 * balance tuning recorded in pipeline/03-workload/changelog.md (changed in fix 1: tier sell values 2-6,
 * prestigeStep 0.5, minPrestigeEarned 2M, baseGenCap 14).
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
                        new Tier(2, "Copper", 1_200L, 6L),
                        new Tier(3, "Iron", 15_000L, 30L),
                        new Tier(4, "Gold", 200_000L, 150L),
                        new Tier(5, "Diamond", 3_000_000L, 900L),
                        new Tier(6, "Netherite", 50_000_000L, 5_000L)),
                1.15, 0.5, 30, 1.0, 0.25, 3600.0,
                0.5, 2_000_000L, 14, 2, 40, 100L, 8L * 3600L);
    }

    /**
     * Rejects configs that would allow money printing or crashes: no tiers, ids not 1..N, price or sell value
     * <= 0, prices or sell values not strictly increasing, non-positive or non-finite constants.
     *
     * @throws IllegalArgumentException with a human-readable reason
     */
    public GameConfig validate() {
        if (tiers.isEmpty()) {
            throw new IllegalArgumentException("no tiers defined");
        }
        Tier prev = null;
        for (int i = 0; i < tiers.size(); i++) {
            Tier t = tiers.get(i);
            if (t.id() != i + 1) {
                throw new IllegalArgumentException("tier ids must run 1..N in order, got " + t.id() + " at index " + i);
            }
            if (t.name() == null || t.name().isBlank()) {
                throw new IllegalArgumentException("tier " + t.id() + " has no name");
            }
            if (t.price() <= 0) {
                throw new IllegalArgumentException("tier " + t.id() + " price must be > 0, got " + t.price());
            }
            if (t.sellValue() <= 0) {
                throw new IllegalArgumentException("tier " + t.id() + " sell value must be > 0, got " + t.sellValue());
            }
            if (prev != null && (t.price() <= prev.price() || t.sellValue() <= prev.sellValue())) {
                throw new IllegalArgumentException("tier " + t.id() + " price and sell value must exceed tier " + prev.id());
            }
            prev = t;
        }
        requirePositive("upgradeGrowth", upgradeGrowth);
        requirePositive("upgradeBaseFactor", upgradeBaseFactor);
        requirePositive("baseItemsPerSecond", baseItemsPerSecond);
        requirePositive("outputPerLevel", outputPerLevel);
        requirePositive("bufferCap", bufferCap);
        requirePositive("prestigeStep", prestigeStep);
        if (maxLevel < 1 || minPrestigeEarned < 1 || baseGenCap < 1 || genCapPerPrestige < 0 || maxGenCap < baseGenCap
                || startBalance < 0 || maxOfflineSeconds < 0) {
            throw new IllegalArgumentException("level/cap/prestige/balance/offline constants out of range");
        }
        return this;
    }

    private static void requirePositive(String name, double v) {
        if (!(v > 0) || !Double.isFinite(v)) {
            throw new IllegalArgumentException(name + " must be a finite number > 0, got " + v);
        }
    }

    /** Tier by 1-based id, or null if unknown. */
    public Tier tier(int id) {
        if (id < 1 || id > tiers.size()) {
            return null;
        }
        return tiers.get(id - 1);
    }
}

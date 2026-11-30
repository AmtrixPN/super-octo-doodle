package dev.gens.core;

/** Pure static game math. The plugin must call these; never duplicate formulas elsewhere. */
public final class Formulas {
    private Formulas() {}

    public static double itemsPerSecond(GameConfig c, int level) {
        return c.baseItemsPerSecond() * (1.0 + c.outputPerLevel() * level);
    }

    public static double itemsPerSecond(int level) {
        return itemsPerSecond(GameConfig.defaults(), level);
    }

    /** Cost of going from {@code level} to {@code level + 1}. Throws for level outside 0..maxLevel-1. */
    public static long upgradeCost(GameConfig c, Tier tier, int level) {
        if (level < 0 || level >= c.maxLevel()) {
            throw new IllegalArgumentException("no upgrade from level " + level);
        }
        return (long) Math.ceil(tier.price() * c.upgradeBaseFactor() * Math.pow(c.upgradeGrowth(), level));
    }

    public static long upgradeCost(Tier tier, int level) {
        return upgradeCost(GameConfig.defaults(), tier, level);
    }

    public static double prestigeMultiplier(GameConfig c, int points) {
        return 1.0 + c.prestigeStep() * points;
    }

    public static double prestigeMultiplier(int points) {
        return prestigeMultiplier(GameConfig.defaults(), points);
    }

    /** Points gained for a run: floor(sqrt(runEarned / minPrestigeEarned)); 0 below the minimum. */
    public static int prestigeGain(GameConfig c, long runEarned) {
        if (runEarned < c.minPrestigeEarned()) {
            return 0;
        }
        return (int) Math.floor(Math.sqrt((double) runEarned / (double) c.minPrestigeEarned()));
    }

    public static int prestigeGain(long runEarned) {
        return prestigeGain(GameConfig.defaults(), runEarned);
    }

    public static int genCap(GameConfig c, int prestigeCount) {
        return Math.min(c.maxGenCap(), c.baseGenCap() + c.genCapPerPrestige() * prestigeCount);
    }

    public static int genCap(int prestigeCount) {
        return genCap(GameConfig.defaults(), prestigeCount);
    }
}

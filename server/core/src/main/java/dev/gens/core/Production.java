package dev.gens.core;

/** Time-based buffer filling. Arithmetic only. */
public final class Production {
    private final GameConfig config;

    public Production(GameConfig config) {
        this.config = config;
    }

    /** Advances every generator by {@code seconds}; buffers are clamped to the cap. */
    public void tick(PlayerState p, double seconds) {
        if (seconds <= 0) {
            return;
        }
        for (Generator g : p.gens()) {
            double next = g.buffer() + Formulas.itemsPerSecond(config, g.level()) * seconds;
            g.setBuffer(Math.min(config.bufferCap(), next));
        }
    }

    /**
     * Applies offline production for min(now - lastSeen, maxOffline) seconds (negative = 0) and
     * sets lastSeen to now. Returns the seconds applied.
     */
    public long catchUp(PlayerState p, long nowEpochSec) {
        long elapsed = 0;
        if (p.lastSeenEpochSec() > 0) {
            elapsed = Math.max(0, Math.min(nowEpochSec - p.lastSeenEpochSec(), config.maxOfflineSeconds()));
        }
        tick(p, (double) elapsed);
        p.setLastSeenEpochSec(nowEpochSec);
        return elapsed;
    }
}

package dev.gens.core;

import java.util.Objects;

/** A placed generator. Mutable: level and buffer change over time. */
public final class Generator {
    private final BlockPos pos;
    private final int tier;
    private int level;
    private double buffer;

    public Generator(BlockPos pos, int tier, int level, double buffer) {
        this.pos = Objects.requireNonNull(pos);
        this.tier = tier;
        this.level = level;
        this.buffer = buffer;
    }

    public BlockPos pos() { return pos; }
    public int tier() { return tier; }
    public int level() { return level; }
    public double buffer() { return buffer; }
    public void setLevel(int level) { this.level = level; }
    public void setBuffer(double buffer) { this.buffer = buffer; }

    @Override
    public boolean equals(Object o) {
        return o instanceof Generator g && g.pos.equals(pos) && g.tier == tier && g.level == level
                && Double.compare(g.buffer, buffer) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(pos, tier, level, buffer);
    }

    @Override
    public String toString() {
        return "Generator[" + pos + ", tier=" + tier + ", level=" + level + ", buffer=" + buffer + "]";
    }
}

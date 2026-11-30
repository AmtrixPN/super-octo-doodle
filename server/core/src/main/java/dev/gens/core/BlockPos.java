package dev.gens.core;

/** World-qualified block position (pure data, no Bukkit types). */
public record BlockPos(String world, int x, int y, int z) {
}

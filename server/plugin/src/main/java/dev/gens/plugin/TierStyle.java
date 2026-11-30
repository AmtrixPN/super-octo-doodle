package dev.gens.plugin;

import org.bukkit.Material;

/** Presentation data for a tier (the numbers live in core's Tier). */
public record TierStyle(int id, String name, Material block, String color) {
}

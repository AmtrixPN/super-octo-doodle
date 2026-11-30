package dev.gens.core;

/** One generator tier. Higher id = higher price and higher sell value per item. */
public record Tier(int id, String name, long price, long sellValue) {
}

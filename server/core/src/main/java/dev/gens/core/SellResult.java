package dev.gens.core;

/** Result of a sell: money credited, generators that had something to sell, multiplier applied. */
public record SellResult(Status status, long amount, int gensSold, double multiplier) {
    public boolean ok() { return status == Status.OK; }
}

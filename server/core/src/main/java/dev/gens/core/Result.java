package dev.gens.core;

/** Generic result: status plus the money amount involved (price paid, upgrade cost, ...). */
public record Result(Status status, long amount) {
    public boolean ok() { return status == Status.OK; }
}

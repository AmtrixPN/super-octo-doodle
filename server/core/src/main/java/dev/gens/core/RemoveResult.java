package dev.gens.core;

/** Result of removing a generator: the generator (tier/level intact) and money credited from its buffer. */
public record RemoveResult(Status status, Generator generator, long credited) {
    public boolean ok() { return status == Status.OK; }
}

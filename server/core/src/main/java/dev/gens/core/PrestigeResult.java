package dev.gens.core;

public record PrestigeResult(Status status, int pointsGained, double oldMultiplier, double newMultiplier) {
    public boolean ok() { return status == Status.OK; }
}

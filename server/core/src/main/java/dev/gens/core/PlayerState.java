package dev.gens.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** Per-player game state. Mutated only through {@link Economy} and {@link Production}. */
public final class PlayerState {
    private final UUID uuid;
    private String name;
    private long balance;
    private long runEarned;
    private long lifetimeEarned;
    private int prestigePoints;
    private int prestigeCount;
    private long lastSeenEpochSec;
    private final Set<String> cosmetics = new TreeSet<>(); // cosmetic only, never read by game rules
    private final List<Generator> gens = new ArrayList<>();

    public PlayerState(UUID uuid, String name, long startBalance) {
        this.uuid = Objects.requireNonNull(uuid);
        this.name = Objects.requireNonNull(name);
        this.balance = startBalance;
    }

    public static PlayerState create(UUID uuid, String name, GameConfig config) {
        return new PlayerState(uuid, name, config.startBalance());
    }

    public static PlayerState create(UUID uuid, String name) {
        return create(uuid, name, GameConfig.defaults());
    }

    public UUID uuid() { return uuid; }
    public String name() { return name; }
    public void setName(String name) { this.name = Objects.requireNonNull(name); }
    public long balance() { return balance; }
    public void setBalance(long balance) { this.balance = balance; }
    public long runEarned() { return runEarned; }
    public void setRunEarned(long v) { this.runEarned = v; }
    public long lifetimeEarned() { return lifetimeEarned; }
    public void setLifetimeEarned(long v) { this.lifetimeEarned = v; }
    public int prestigePoints() { return prestigePoints; }
    public void setPrestigePoints(int v) { this.prestigePoints = v; }
    public int prestigeCount() { return prestigeCount; }
    public void setPrestigeCount(int v) { this.prestigeCount = v; }
    public long lastSeenEpochSec() { return lastSeenEpochSec; }
    public void setLastSeenEpochSec(long v) { this.lastSeenEpochSec = v; }
    public Set<String> cosmetics() { return cosmetics; }
    public List<Generator> gens() { return gens; }

    @Override
    public boolean equals(Object o) {
        return o instanceof PlayerState p && p.uuid.equals(uuid) && p.name.equals(name)
                && p.balance == balance && p.runEarned == runEarned && p.lifetimeEarned == lifetimeEarned
                && p.prestigePoints == prestigePoints && p.prestigeCount == prestigeCount
                && p.lastSeenEpochSec == lastSeenEpochSec && p.cosmetics.equals(cosmetics)
                && p.gens.equals(gens);
    }

    @Override
    public int hashCode() {
        return Objects.hash(uuid, name, balance, runEarned, lifetimeEarned, prestigePoints, prestigeCount,
                lastSeenEpochSec, cosmetics, gens);
    }

    @Override
    public String toString() {
        return "PlayerState[" + name + " bal=" + balance + " gens=" + gens.size() + "]";
    }
}

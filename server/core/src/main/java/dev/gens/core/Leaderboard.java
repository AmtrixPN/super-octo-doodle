package dev.gens.core;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Deterministic leaderboards: pure functions of the collection given. */
public final class Leaderboard {
    private Leaderboard() {}

    public record Entry(UUID uuid, String name, long value, long secondary) {}

    private static final Comparator<Entry> TIE = Comparator
            .comparing((Entry e) -> e.name().toLowerCase(java.util.Locale.ROOT))
            .thenComparing(Entry::uuid);

    private static final Comparator<Entry> BAL = Comparator.comparingLong(Entry::value).reversed().thenComparing(TIE);

    private static final Comparator<Entry> PRESTIGE = Comparator.comparingLong(Entry::value).reversed()
            .thenComparing(Comparator.comparingLong(Entry::secondary).reversed()).thenComparing(TIE);

    public static List<Entry> topBalance(Collection<PlayerState> players, int n) {
        return players.stream()
                .map(p -> new Entry(p.uuid(), p.name(), p.balance(), 0))
                .sorted(BAL).limit(Math.max(0, n)).toList();
    }

    public static List<Entry> topPrestige(Collection<PlayerState> players, int n) {
        return players.stream()
                .map(p -> new Entry(p.uuid(), p.name(), p.prestigePoints(), p.lifetimeEarned()))
                .sorted(PRESTIGE).limit(Math.max(0, n)).toList();
    }
}

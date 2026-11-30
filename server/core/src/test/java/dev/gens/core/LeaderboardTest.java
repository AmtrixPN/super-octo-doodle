package dev.gens.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LeaderboardTest {
    private static PlayerState p(int n, String name, long bal) {
        PlayerState s = new PlayerState(new UUID(0, n), name, bal);
        return s;
    }

    @Test
    void topTenDescending() {
        List<PlayerState> all = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            all.add(p(i, "P" + i, i * 100L));
        }
        var top = Leaderboard.topBalance(all, 10);
        assertEquals(10, top.size());
        assertEquals(2400, top.get(0).value());
        assertEquals(1500, top.get(9).value());
        for (int i = 1; i < 10; i++) {
            assertTrue(top.get(i - 1).value() >= top.get(i).value());
        }
    }

    @Test
    void fewerThanNReturnsAll() {
        assertEquals(3, Leaderboard.topBalance(List.of(p(1, "a", 1), p(2, "b", 2), p(3, "c", 3)), 10).size());
        assertEquals(0, Leaderboard.topBalance(List.of(), 10).size());
    }

    @Test
    void tieBreakNameThenUuidAndShuffleStable() {
        List<PlayerState> all = new ArrayList<>(List.of(
                p(5, "bob", 100), p(2, "Alice", 100), p(9, "alice", 100), p(1, "Zed", 100), p(7, "carl", 500)));
        var expected = Leaderboard.topBalance(all, 10);
        assertEquals("carl", expected.get(0).name());
        assertEquals(new UUID(0, 2), expected.get(1).uuid()); // Alice (uuid 2) before alice (uuid 9)
        assertEquals(new UUID(0, 9), expected.get(2).uuid());
        assertEquals("bob", expected.get(3).name());
        assertEquals("Zed", expected.get(4).name());
        Random r = new Random(1);
        for (int i = 0; i < 20; i++) {
            Collections.shuffle(all, r);
            assertEquals(expected, Leaderboard.topBalance(all, 10));
        }
    }

    @Test
    void prestigeOrder() {
        PlayerState a = p(1, "a", 0);
        a.setPrestigePoints(3);
        a.setLifetimeEarned(100);
        PlayerState b = p(2, "b", 0);
        b.setPrestigePoints(3);
        b.setLifetimeEarned(500);
        PlayerState c = p(3, "c", 0);
        c.setPrestigePoints(5);
        PlayerState d = p(4, "A", 0);
        d.setPrestigePoints(3);
        d.setLifetimeEarned(100);
        var top = Leaderboard.topPrestige(List.of(a, b, c, d), 10);
        assertEquals(List.of("c", "b", "a", "A"), top.stream().map(Leaderboard.Entry::name).toList());
    }

    @Test
    void includesPlayersWithNoGens() {
        PlayerState s = p(1, "idle", 0);
        assertTrue(s.gens().isEmpty());
        assertEquals(1, Leaderboard.topBalance(List.of(s), 10).size());
        assertEquals(1, Leaderboard.topPrestige(List.of(s), 10).size());
    }
}

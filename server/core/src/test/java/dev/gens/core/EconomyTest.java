package dev.gens.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class EconomyTest {
    private final GameConfig cfg = GameConfig.defaults();
    private final Economy eco = new Economy(cfg);
    private final Production prod = new Production(cfg);

    private PlayerState player() {
        return PlayerState.create(UUID.randomUUID(), "Steve", cfg);
    }

    private static BlockPos pos(int i) {
        return new BlockPos("world", i, 64, 0);
    }

    @Test
    void placeFailsAtCapAndOnOccupied() {
        PlayerState p = player();
        for (int i = 0; i < 14; i++) {
            assertTrue(eco.place(p, 1, 0, pos(i)).ok());
        }
        PlayerState before = copy(p);
        assertEquals(Status.CAP_REACHED, eco.place(p, 1, 0, pos(99)).status());
        assertEquals(before, p);

        PlayerState q = player();
        assertTrue(eco.place(q, 1, 0, pos(0)).ok());
        PlayerState qb = copy(q);
        assertEquals(Status.OCCUPIED, eco.place(q, 2, 0, pos(0)).status());
        assertEquals(qb, q);
    }

    @Test
    void capGrowsWithPrestige() {
        PlayerState p = player();
        p.setPrestigeCount(1);
        for (int i = 0; i < 16; i++) {
            assertTrue(eco.place(p, 1, 0, pos(i)).ok());
        }
        assertEquals(Status.CAP_REACHED, eco.place(p, 1, 0, pos(50)).status());
    }

    @Test
    void stampedPlacementRejectsForeignAndStaleItems() {
        PlayerState p = player();
        UUID other = UUID.randomUUID();
        // foreign owner, null owner
        assertEquals(Status.FOREIGN_ITEM, eco.place(p, 1, 0, pos(0), other, 0).status());
        assertEquals(Status.FOREIGN_ITEM, eco.place(p, 1, 0, pos(0), null, 0).status());
        assertTrue(p.gens().isEmpty());
        // right owner, current epoch
        assertTrue(eco.place(p, 1, 0, pos(0), p.uuid(), 0).ok());
    }

    @Test
    void prestigeInvalidatesItemsIssuedBefore() {
        // The hoarding exploit: pick everything up (items keep tier/level), prestige, re-place.
        PlayerState p = player();
        int epochWhenIssued = p.prestigeCount();
        eco.place(p, 6, 30, pos(0), p.uuid(), epochWhenIssued);
        eco.remove(p, pos(0));                      // "pick up": the item (stamped epoch 0) is in the inventory
        p.setRunEarned(2_000_000);
        assertTrue(eco.prestige(p).ok());
        assertEquals(Status.STALE_ITEM, eco.place(p, 6, 30, pos(1), p.uuid(), epochWhenIssued).status());
        assertTrue(p.gens().isEmpty());
        // an item issued after the prestige is fine
        assertTrue(eco.place(p, 1, 0, pos(1), p.uuid(), p.prestigeCount()).ok());
    }

    @Test
    void canPlaceIsNonMutatingAndMatchesPlace() {
        PlayerState p = player();
        PlayerState before = copy(p);
        assertEquals(Status.OK, eco.canPlace(p, 1, 0, pos(0), p.uuid(), 0));
        assertEquals(before, p);
        assertEquals(Status.FOREIGN_ITEM, eco.canPlace(p, 1, 0, pos(0), UUID.randomUUID(), 0));
        assertEquals(Status.STALE_ITEM, eco.canPlace(p, 1, 0, pos(0), p.uuid(), 3));
        assertEquals(Status.INVALID_TIER, eco.canPlace(p, 99, 0, pos(0), p.uuid(), 0));
        assertEquals(Status.INVALID_LEVEL, eco.canPlace(p, 1, 31, pos(0), p.uuid(), 0));
        assertTrue(eco.place(p, 1, 0, pos(0), p.uuid(), 0).ok());
        assertEquals(Status.OCCUPIED, eco.canPlace(p, 1, 0, pos(0), p.uuid(), 0));
    }

    @Test
    void upgradeInsufficientNoChange() {
        PlayerState p = player();
        p.setBalance(49);
        eco.place(p, 1, 0, pos(0));
        PlayerState before = copy(p);
        Result r = eco.upgrade(p, pos(0));
        assertEquals(Status.INSUFFICIENT_FUNDS, r.status());
        assertEquals(before, p);
    }

    @Test
    void upgradeDeductsExactly() {
        PlayerState p = player();
        p.setBalance(1000);
        eco.place(p, 1, 0, pos(0));
        Result r = eco.upgrade(p, pos(0));
        assertTrue(r.ok());
        assertEquals(50, r.amount());
        assertEquals(950, p.balance());
        assertEquals(1, p.gens().get(0).level());
    }

    @Test
    void upgradeAtMaxFails() {
        PlayerState p = player();
        p.setBalance(Long.MAX_VALUE / 4);
        eco.place(p, 1, 30, pos(0));
        long bal = p.balance();
        assertEquals(Status.MAX_LEVEL, eco.upgrade(p, pos(0)).status());
        assertEquals(bal, p.balance());
        assertEquals(30, p.gens().get(0).level());
    }

    @Test
    void upgradeMissingGen() {
        assertEquals(Status.NOT_FOUND, eco.upgrade(player(), pos(0)).status());
    }

    @Test
    void buyChecksBalance() {
        PlayerState p = player();
        p.setBalance(99);
        assertEquals(Status.INSUFFICIENT_FUNDS, eco.buy(p, 1).status());
        assertEquals(99, p.balance());
        PlayerState s = player();
        assertTrue(eco.buy(s, 1).ok());
        assertEquals(0, s.balance());
        assertEquals(Status.INVALID_TIER, eco.buy(s, 7).status());
    }

    @Test
    void removeReturnsGenAndCreditsBuffer() {
        PlayerState p = player();
        eco.place(p, 2, 5, pos(0));
        p.gens().get(0).setBuffer(10.9);
        long bal = p.balance();
        RemoveResult r = eco.remove(p, pos(0));
        assertTrue(r.ok());
        assertEquals(2, r.generator().tier());
        assertEquals(5, r.generator().level());
        assertEquals(60, r.credited()); // floor(10.9)=10 * 6
        assertEquals(bal + 60, p.balance());
        assertEquals(60, p.runEarned());
        assertEquals(60, p.lifetimeEarned());
        assertTrue(p.gens().isEmpty());
        assertEquals(Status.NOT_FOUND, eco.remove(p, pos(0)).status());
    }

    @Test
    void tickAccumulates() {
        PlayerState p = player();
        eco.place(p, 1, 0, pos(0));
        prod.tick(p, 60.0);
        assertEquals(60.0, p.gens().get(0).buffer(), 1e-9);

        PlayerState q = player();
        eco.place(q, 1, 0, pos(0));
        for (int i = 0; i < 60; i++) {
            prod.tick(q, 1.0);
        }
        assertEquals(p.gens().get(0).buffer(), q.gens().get(0).buffer(), 1e-9);
    }

    @Test
    void bufferCapped() {
        PlayerState p = player();
        eco.place(p, 1, 0, pos(0));
        prod.tick(p, 100000);
        assertEquals(3600.0, p.gens().get(0).buffer());
        prod.tick(p, 1);
        assertEquals(3600.0, p.gens().get(0).buffer());
    }

    @Test
    void sellExactSumAndFractionKept() {
        PlayerState p = player();
        eco.place(p, 1, 0, pos(0));
        eco.place(p, 2, 0, pos(1));
        eco.place(p, 3, 0, pos(2));
        p.gens().get(0).setBuffer(10.5);  // 10 * 1
        p.gens().get(1).setBuffer(7.25);  // 7 * 6 = 42
        p.gens().get(2).setBuffer(3.75);  // 3 * 30 = 90
        long bal = p.balance();
        SellResult r = eco.sell(p);
        assertTrue(r.ok());
        assertEquals(142, r.amount());
        assertEquals(3, r.gensSold());
        assertEquals(bal + 142, p.balance());
        assertEquals(142, p.runEarned());
        assertEquals(142, p.lifetimeEarned());
        assertEquals(0.5, p.gens().get(0).buffer(), 1e-9);
        assertEquals(0.25, p.gens().get(1).buffer(), 1e-9);
        assertEquals(0.75, p.gens().get(2).buffer(), 1e-9);
    }

    @Test
    void sellAppliesPrestigeMultiplierOnce() {
        PlayerState a = player();
        PlayerState b = player();
        b.setPrestigePoints(2);
        for (PlayerState p : new PlayerState[] {a, b}) {
            eco.place(p, 1, 0, pos(0));
            eco.place(p, 2, 0, pos(1));
            p.gens().get(0).setBuffer(7);
            p.gens().get(1).setBuffer(3);
        }
        long base = eco.sell(a).amount(); // 7 + 18 = 25
        long boosted = eco.sell(b).amount();
        assertEquals(25, base);
        assertEquals((long) Math.floor(25 * 2.0), boosted); // 50
    }

    @Test
    void sellNothing() {
        PlayerState p = player();
        eco.place(p, 1, 0, pos(0));
        p.gens().get(0).setBuffer(0.9);
        PlayerState before = copy(p);
        SellResult r = eco.sell(p);
        assertEquals(Status.NOTHING_TO_SELL, r.status());
        assertEquals(0, r.amount());
        assertEquals(before, p);
        assertEquals(Status.NOTHING_TO_SELL, eco.sell(player()).status());
    }

    @Test
    void sellOneOnlyThatGen() {
        PlayerState p = player();
        eco.place(p, 1, 0, pos(0));
        eco.place(p, 1, 0, pos(1));
        p.gens().get(0).setBuffer(5);
        p.gens().get(1).setBuffer(5);
        assertEquals(5, eco.sellOne(p, pos(0)).amount());
        assertEquals(0, p.gens().get(0).buffer());
        assertEquals(5, p.gens().get(1).buffer());
    }

    @Test
    void offlineCatchUp() {
        long now = 1_000_000_000L;
        PlayerState p = player();
        eco.place(p, 1, 0, pos(0));
        p.setLastSeenEpochSec(now - 7200);
        assertEquals(7200, prod.catchUp(p, now));
        assertEquals(3600.0, p.gens().get(0).buffer()); // 7200 s of production, capped
        assertEquals(now, p.lastSeenEpochSec());

        PlayerState q = player();
        eco.place(q, 2, 10, pos(0));
        q.setLastSeenEpochSec(now - 30L * 86400);
        assertEquals(28800, prod.catchUp(q, now));
        assertEquals(3600.0, q.gens().get(0).buffer());

        PlayerState f = player();
        eco.place(f, 1, 0, pos(0));
        f.setLastSeenEpochSec(now + 5000);
        assertEquals(0, prod.catchUp(f, now));
        assertEquals(0.0, f.gens().get(0).buffer());
        assertEquals(now, f.lastSeenEpochSec());
    }

    @Test
    void offlineCatchUpPartial() {
        PlayerState p = player();
        eco.place(p, 1, 0, pos(0));
        p.setLastSeenEpochSec(1000);
        prod.catchUp(p, 1000 + 120);
        assertEquals(120.0, p.gens().get(0).buffer(), 1e-9);
    }

    @Test
    void prestigeBlockedBelowMinimum() {
        PlayerState p = player();
        p.setRunEarned(1_999_999);
        eco.place(p, 1, 0, pos(0));
        PlayerState before = copy(p);
        assertEquals(0, eco.previewPrestige(p).gain());
        assertFalse(eco.previewPrestige(p).available());
        assertEquals(Status.PRESTIGE_NOT_READY, eco.prestige(p).status());
        assertEquals(before, p);
    }

    @Test
    void prestigeResetsAndKeeps() {
        PlayerState p = player();
        p.setRunEarned(8_000_000);
        p.setLifetimeEarned(9_000_000);
        p.setBalance(555);
        p.cosmetics().add("skin_gold");
        eco.place(p, 1, 0, pos(0));
        PrestigeResult r = eco.prestige(p);
        assertTrue(r.ok());
        assertEquals(2, r.pointsGained());
        assertEquals(1.0, r.oldMultiplier(), 1e-12);
        assertEquals(2.0, r.newMultiplier(), 1e-12);
        assertEquals(2, p.prestigePoints());
        assertEquals(1, p.prestigeCount());
        assertEquals(100, p.balance());
        assertTrue(p.gens().isEmpty());
        assertEquals(0, p.runEarned());
        assertEquals(9_000_000, p.lifetimeEarned());
        assertTrue(p.cosmetics().contains("skin_gold"));
        assertEquals("Steve", p.name());
    }

    @Test
    void repeatedPrestigeBlocked() {
        PlayerState p = player();
        p.setRunEarned(2_000_000);
        assertTrue(eco.prestige(p).ok());
        assertEquals(Status.PRESTIGE_NOT_READY, eco.prestige(p).status());
        p.setRunEarned(2_000_000);
        assertTrue(eco.prestige(p).ok());
        assertEquals(2, p.prestigePoints());
        assertEquals(2, p.prestigeCount());
    }

    @Test
    void economyNeverReadsCosmetics() {
        PlayerState a = player();
        PlayerState b = player();
        b.cosmetics().add("x");
        for (PlayerState p : new PlayerState[] {a, b}) {
            eco.place(p, 1, 0, pos(0));
            prod.tick(p, 50);
            eco.sell(p);
        }
        assertEquals(a.balance(), b.balance());
    }

    static PlayerState copy(PlayerState p) {
        try {
            return PlayerCodec.decode(PlayerCodec.encode(p));
        } catch (CodecException e) {
            throw new AssertionError(e);
        }
    }
}

package dev.gens.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FormulasTest {
    private final GameConfig c = GameConfig.defaults();

    @Test
    void defaultTiersMatchDesign() {
        long[] prices = {100, 1_200, 15_000, 200_000, 3_000_000, 50_000_000};
        long[] sells = {1, 6, 30, 150, 900, 5_000};
        assertEquals(6, c.tiers().size());
        for (int i = 0; i < 6; i++) {
            assertEquals(prices[i], c.tiers().get(i).price());
            assertEquals(sells[i], c.tiers().get(i).sellValue());
            assertEquals(i + 1, c.tiers().get(i).id());
            if (i > 0) {
                assertTrue(prices[i] > prices[i - 1]);
                assertTrue(sells[i] > sells[i - 1]);
            }
        }
    }

    @Test
    void newPlayerDefaults() {
        PlayerState p = PlayerState.create(java.util.UUID.randomUUID(), "A");
        assertEquals(100, p.balance());
        assertEquals(0, p.gens().size());
        assertEquals(0, p.prestigePoints());
        assertEquals(0, p.runEarned());
    }

    @Test
    void itemsPerSecond() {
        assertEquals(1.0, Formulas.itemsPerSecond(0), 1e-12);
        assertEquals(1.25, Formulas.itemsPerSecond(1), 1e-12);
        assertEquals(8.5, Formulas.itemsPerSecond(30), 1e-12);
    }

    @Test
    void upgradeCostValues() {
        Tier t1 = c.tier(1);
        assertEquals(50, Formulas.upgradeCost(t1, 0));
        assertEquals(203, Formulas.upgradeCost(t1, 10));
    }

    @Test
    void upgradeCostStrictlyIncreasingAndMaxThrows() {
        for (Tier t : c.tiers()) {
            for (int l = 1; l < c.maxLevel(); l++) {
                assertTrue(Formulas.upgradeCost(t, l) > Formulas.upgradeCost(t, l - 1), t.name() + " L" + l);
            }
            assertThrows(IllegalArgumentException.class, () -> Formulas.upgradeCost(t, 30));
            assertThrows(IllegalArgumentException.class, () -> Formulas.upgradeCost(t, -1));
        }
    }

    @Test
    void prestigeGainValues() {
        assertEquals(0, Formulas.prestigeGain(1_999_999));
        assertEquals(1, Formulas.prestigeGain(2_000_000));
        assertEquals(2, Formulas.prestigeGain(8_000_000));
        assertEquals(10, Formulas.prestigeGain(200_000_000));
        assertEquals(0, Formulas.prestigeGain(0));
        assertEquals(0, Formulas.prestigeGain(-5));
    }

    @Test
    void prestigeGainMonotonicNonNegative() {
        int prev = 0;
        for (long r = 0; r < 400_000_000L; r += 123_457) {
            int g = Formulas.prestigeGain(r);
            assertTrue(g >= 0);
            assertTrue(g >= prev);
            prev = g;
        }
    }

    @Test
    void prestigeMultiplier() {
        assertEquals(1.0, Formulas.prestigeMultiplier(0), 1e-12);
        assertEquals(2.0, Formulas.prestigeMultiplier(2), 1e-12);
        assertEquals(6.0, Formulas.prestigeMultiplier(10), 1e-12);
    }

    @Test
    void genCap() {
        assertEquals(14, Formulas.genCap(0));
        assertEquals(16, Formulas.genCap(1));
        assertEquals(40, Formulas.genCap(13));
        assertEquals(38, Formulas.genCap(12));
        assertEquals(40, Formulas.genCap(100));
    }

    @Test
    void moneySaturates() {
        long near = Money.MAX - 5;
        assertEquals(Money.MAX, Money.add(near, 1_000_000));
        assertEquals(Money.MAX, Money.add(Money.MAX, Long.MAX_VALUE));
        assertTrue(Money.add(near, Long.MAX_VALUE) >= 0);
        assertEquals(0, Money.add(5, -100));
    }

    @Test
    void moneyFormatting() {
        assertEquals("999", Money.shortForm(999));
        assertEquals("1K", Money.shortForm(1_000));
        assertEquals("1.2K", Money.shortForm(1_234));
        assertEquals("3.4M", Money.shortForm(3_456_789));
        assertEquals("50B", Money.shortForm(50_000_000_000L));
        assertEquals("2.1T", Money.shortForm(2_100_000_000_000L));
        assertEquals("999.9K", Money.shortForm(999_999));
        assertEquals("12,450", Money.full(12_450));
    }

    private static GameConfig withTiers(java.util.List<Tier> t) {
        GameConfig d = GameConfig.defaults();
        return new GameConfig(t, d.upgradeGrowth(), d.upgradeBaseFactor(), d.maxLevel(), d.baseItemsPerSecond(),
                d.outputPerLevel(), d.bufferCap(), d.prestigeStep(), d.minPrestigeEarned(), d.baseGenCap(),
                d.genCapPerPrestige(), d.maxGenCap(), d.startBalance(), d.maxOfflineSeconds());
    }

    @Test
    void defaultsValidate() {
        assertDoesNotThrow(() -> GameConfig.defaults().validate());
    }

    @Test
    void configValidationRejectsBadTiers() {
        java.util.List<Tier> ok = GameConfig.defaults().tiers();
        assertThrows(IllegalArgumentException.class, () -> withTiers(java.util.List.of()).validate());
        // price <= 0
        assertThrows(IllegalArgumentException.class,
                () -> withTiers(java.util.List.of(new Tier(1, "A", 0, 1))).validate());
        assertThrows(IllegalArgumentException.class,
                () -> withTiers(java.util.List.of(new Tier(1, "A", -5, 1))).validate());
        // sell <= 0 (buy-then-sell money printing otherwise)
        assertThrows(IllegalArgumentException.class,
                () -> withTiers(java.util.List.of(new Tier(1, "A", 10, 0))).validate());
        // not increasing
        assertThrows(IllegalArgumentException.class, () -> withTiers(java.util.List.of(
                new Tier(1, "A", 100, 5), new Tier(2, "B", 50, 9))).validate());
        assertThrows(IllegalArgumentException.class, () -> withTiers(java.util.List.of(
                new Tier(1, "A", 100, 5), new Tier(2, "B", 500, 5))).validate());
        // bad ids
        assertThrows(IllegalArgumentException.class, () -> withTiers(java.util.List.of(
                new Tier(2, "A", 100, 5))).validate());
        assertEquals(6, ok.size());
    }

    @Test
    void configValidationRejectsBadConstants() {
        GameConfig d = GameConfig.defaults();
        GameConfig zeroStep = new GameConfig(d.tiers(), d.upgradeGrowth(), d.upgradeBaseFactor(), d.maxLevel(),
                d.baseItemsPerSecond(), d.outputPerLevel(), d.bufferCap(), 0.0, d.minPrestigeEarned(),
                d.baseGenCap(), d.genCapPerPrestige(), d.maxGenCap(), d.startBalance(), d.maxOfflineSeconds());
        assertThrows(IllegalArgumentException.class, zeroStep::validate);
        GameConfig nanBuf = new GameConfig(d.tiers(), d.upgradeGrowth(), d.upgradeBaseFactor(), d.maxLevel(),
                d.baseItemsPerSecond(), d.outputPerLevel(), Double.NaN, d.prestigeStep(), d.minPrestigeEarned(),
                d.baseGenCap(), d.genCapPerPrestige(), d.maxGenCap(), d.startBalance(), d.maxOfflineSeconds());
        assertThrows(IllegalArgumentException.class, nanBuf::validate);
        GameConfig zeroMin = new GameConfig(d.tiers(), d.upgradeGrowth(), d.upgradeBaseFactor(), d.maxLevel(),
                d.baseItemsPerSecond(), d.outputPerLevel(), d.bufferCap(), d.prestigeStep(), 0L,
                d.baseGenCap(), d.genCapPerPrestige(), d.maxGenCap(), d.startBalance(), d.maxOfflineSeconds());
        assertThrows(IllegalArgumentException.class, zeroMin::validate);
    }
}

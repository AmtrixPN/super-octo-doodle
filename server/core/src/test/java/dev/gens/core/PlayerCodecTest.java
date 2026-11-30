package dev.gens.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlayerCodecTest {
    private static void roundTrip(PlayerState p) throws CodecException {
        assertEquals(p, PlayerCodec.decode(PlayerCodec.encode(p)));
    }

    @Test
    void newPlayer() throws Exception {
        roundTrip(PlayerState.create(UUID.randomUUID(), "Steve"));
    }

    @Test
    void fortyGens() throws Exception {
        PlayerState p = PlayerState.create(UUID.randomUUID(), "Big");
        p.setBalance(123_456_789L);
        for (int i = 0; i < 40; i++) {
            p.gens().add(new Generator(new BlockPos("world_nether", i, -64 + i, -i * 3), 1 + i % 6, i % 31,
                    i * 1.0 / 7.0 + 0.123456789));
        }
        roundTrip(p);
    }

    @Test
    void prestigedAndCosmetics() throws Exception {
        PlayerState p = PlayerState.create(UUID.randomUUID(), "Pres");
        p.setPrestigePoints(12);
        p.setPrestigeCount(5);
        p.setRunEarned(77);
        p.setLifetimeEarned(9_999_999_999L);
        p.setLastSeenEpochSec(1_700_000_000L);
        p.cosmetics().add("skin_gold");
        p.cosmetics().add("tag,with=odd chars");
        roundTrip(p);
    }

    @Test
    void trickyNames() throws Exception {
        for (String n : new String[] {"a=b=c", "Ünï©ödé☃", "100%", "line\nbreak", "%0A", "x%2Cy"}) {
            roundTrip(PlayerState.create(UUID.randomUUID(), n));
        }
        PlayerState w = PlayerState.create(UUID.randomUUID(), "W");
        w.gens().add(new Generator(new BlockPos("my,world=1", 1, 2, 3), 1, 0, 0));
        roundTrip(w);
    }

    @Test
    void unknownKeysIgnored() throws Exception {
        PlayerState p = PlayerState.create(UUID.randomUUID(), "A");
        String txt = PlayerCodec.encode(p) + "futureThing=42\nanother=x\n";
        assertEquals(p, PlayerCodec.decode(txt));
    }

    @Test
    void corruptNumberThrows() {
        assertThrows(CodecException.class, () -> PlayerCodec.decode("version=1\nbalance=abc\n"));
        assertThrows(CodecException.class, () -> PlayerCodec.decode("version=1\ngen=w,1,2,3,x,0,0.0\n"));
        assertThrows(CodecException.class, () -> PlayerCodec.decode("version=1\ngen=w,1,2\n"));
    }

    @Test
    void futureVersionThrows() {
        assertThrows(CodecException.class, () -> PlayerCodec.decode("version=2\nbalance=5\n"));
    }

    @Test
    void missingKeysDefault() throws Exception {
        PlayerState p = PlayerCodec.decode("version=1\nname=Bob\n");
        assertEquals("Bob", p.name());
        assertEquals(100, p.balance());
        assertEquals(0, p.prestigePoints());
        assertTrue(p.gens().isEmpty());
        PlayerState empty = PlayerCodec.decode("");
        assertEquals(100, empty.balance());
    }
}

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
        p.setPrestigeCount(13); // cap 40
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
        String id = "uuid=00000000-0000-0000-0000-000000000042\n";
        PlayerState p = PlayerCodec.decode("version=1\n" + id + "name=Bob\n");
        assertEquals("Bob", p.name());
        assertEquals(100, p.balance());
        assertEquals(0, p.prestigePoints());
        assertTrue(p.gens().isEmpty());
        assertEquals(100, PlayerCodec.decode(id).balance());
    }

    private static final String ID = "uuid=00000000-0000-0000-0000-000000000042\n";

    @Test
    void missingUuidIsCorrupt() {
        assertThrows(CodecException.class, () -> PlayerCodec.decode(""));
        assertThrows(CodecException.class, () -> PlayerCodec.decode("version=1\nname=Bob\nbalance=5\n"));
    }

    @Test
    void uuidMustMatchFileName() throws Exception {
        PlayerState p = PlayerState.create(UUID.randomUUID(), "A");
        String txt = PlayerCodec.encode(p);
        assertEquals(p, PlayerCodec.decode(txt, GameConfig.defaults(), p.uuid()));
        assertThrows(CodecException.class, () -> PlayerCodec.decode(txt, GameConfig.defaults(), UUID.randomUUID()));
    }

    @Test
    void negativeScalarsRejected() {
        for (String k : new String[] {"balance", "runEarned", "lifetimeEarned", "prestigePoints", "prestigeCount"}) {
            assertThrows(CodecException.class, () -> PlayerCodec.decode(ID + k + "=-1\n"), k);
        }
    }

    @Test
    void hostileGeneratorsAreRepaired() throws Exception {
        String txt = ID
                + "gen=w,0,0,0,99,0,1.0\n"          // unknown tier: dropped
                + "gen=w,1,0,0,1,500,1.0\n"         // level clamped to 30
                + "gen=w,2,0,0,1,0,NaN\n"           // NaN buffer -> 0
                + "gen=w,3,0,0,1,0,-5.0\n"          // negative buffer -> 0
                + "gen=w,4,0,0,1,0,999999999.0\n"   // buffer clamped to cap
                + "gen=w,4,0,0,2,0,1.0\n"           // duplicate position: dropped
                + "gen=w,5,0,0,0,0,1.0\n"           // tier 0: dropped
                + "gen=w,6,0,0,-3,0,1.0\n";         // negative tier: dropped
        PlayerState p = PlayerCodec.decode(txt);
        assertEquals(4, p.gens().size());
        assertEquals(30, p.gens().get(0).level());
        assertEquals(0.0, p.gens().get(1).buffer());
        assertEquals(0.0, p.gens().get(2).buffer());
        assertEquals(GameConfig.defaults().bufferCap(), p.gens().get(3).buffer());
        for (Generator g : p.gens()) {
            assertNotNull(GameConfig.defaults().tier(g.tier()));
        }
    }

    @Test
    void genCountAboveCapTruncated() throws Exception {
        StringBuilder sb = new StringBuilder(ID);
        for (int i = 0; i < 50; i++) {
            sb.append("gen=w,").append(i).append(",0,0,1,0,0.0\n");
        }
        assertEquals(Formulas.genCap(0), PlayerCodec.decode(sb.toString()).gens().size());
    }
}

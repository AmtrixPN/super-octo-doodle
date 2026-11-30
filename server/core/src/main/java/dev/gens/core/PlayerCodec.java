package dev.gens.core;

import java.util.UUID;

/**
 * Line based key=value text format, version 1. Unknown keys are ignored, missing keys default,
 * corrupt numbers throw {@link CodecException}. Values escape %, CR and LF as %25 %0D %0A.
 */
public final class PlayerCodec {
    public static final int VERSION = 1;

    private PlayerCodec() {}

    public static String encode(PlayerState p) {
        StringBuilder sb = new StringBuilder();
        line(sb, "version", Integer.toString(VERSION));
        line(sb, "uuid", p.uuid().toString());
        line(sb, "name", esc(p.name()));
        line(sb, "balance", Long.toString(p.balance()));
        line(sb, "runEarned", Long.toString(p.runEarned()));
        line(sb, "lifetimeEarned", Long.toString(p.lifetimeEarned()));
        line(sb, "prestigePoints", Integer.toString(p.prestigePoints()));
        line(sb, "prestigeCount", Integer.toString(p.prestigeCount()));
        line(sb, "lastSeen", Long.toString(p.lastSeenEpochSec()));
        for (String c : p.cosmetics()) {
            line(sb, "cosmetic", esc(c));
        }
        for (Generator g : p.gens()) {
            BlockPos b = g.pos();
            line(sb, "gen", esc(b.world()).replace(",", "%2C") + "," + b.x() + "," + b.y() + "," + b.z() + ","
                    + g.tier() + "," + g.level() + "," + Double.toString(g.buffer()));
        }
        return sb.toString();
    }

    public static PlayerState decode(String text) throws CodecException {
        return decode(text, GameConfig.defaults());
    }

    /** Like {@link #decode(String, GameConfig)} but also requires the stored uuid to equal {@code expected}. */
    public static PlayerState decode(String text, GameConfig config, UUID expected) throws CodecException {
        PlayerState p = decode(text, config);
        if (!p.uuid().equals(expected)) {
            throw new CodecException("uuid " + p.uuid() + " does not match expected " + expected);
        }
        return p;
    }

    /**
     * Decodes and validates. Required: a {@code uuid} key. Scalars that are negative throw. Hostile or stale
     * generator lines are repaired rather than trusted: unknown tier or duplicate position are skipped, level is
     * clamped to 0..maxLevel, buffer to 0..bufferCap (NaN/Infinity become 0), and gens beyond the cap are dropped.
     */
    public static PlayerState decode(String text, GameConfig config) throws CodecException {
        UUID uuid = null;
        PlayerState p = null;
        // First pass collects scalar fields so ordering of keys does not matter.
        String name = "";
        long balance = config.startBalance(), run = 0, life = 0, seen = 0;
        int points = 0, count = 0;
        java.util.List<String> cos = new java.util.ArrayList<>();
        java.util.List<String> gens = new java.util.ArrayList<>();
        for (String raw : text.split("\n", -1)) {
            String ln = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (ln.isEmpty()) {
                continue;
            }
            int eq = ln.indexOf('=');
            if (eq <= 0) {
                continue; // not key=value: ignore
            }
            String k = ln.substring(0, eq);
            String v = ln.substring(eq + 1);
            switch (k) {
                case "version" -> {
                    int ver = (int) num(k, v);
                    if (ver > VERSION) {
                        throw new CodecException("unsupported version " + ver);
                    }
                }
                case "uuid" -> {
                    try {
                        uuid = UUID.fromString(v);
                    } catch (IllegalArgumentException e) {
                        throw new CodecException("bad uuid: " + v, e);
                    }
                }
                case "name" -> name = unesc(v);
                case "balance" -> balance = num(k, v);
                case "runEarned" -> run = num(k, v);
                case "lifetimeEarned" -> life = num(k, v);
                case "prestigePoints" -> points = (int) num(k, v);
                case "prestigeCount" -> count = (int) num(k, v);
                case "lastSeen" -> seen = num(k, v);
                case "cosmetic" -> cos.add(unesc(v));
                case "gen" -> gens.add(v);
                default -> { /* unknown key: ignore */ }
            }
        }
        if (uuid == null) {
            throw new CodecException("missing uuid");
        }
        if (balance < 0 || run < 0 || life < 0 || points < 0 || count < 0) {
            throw new CodecException("negative balance/earned/prestige value");
        }
        p = new PlayerState(uuid, name, balance);
        p.setRunEarned(run);
        p.setLifetimeEarned(life);
        p.setPrestigePoints(points);
        p.setPrestigeCount(count);
        p.setLastSeenEpochSec(Math.max(0, seen));
        p.cosmetics().addAll(cos);
        int cap = Formulas.genCap(config, count);
        java.util.Set<BlockPos> seenPos = new java.util.HashSet<>();
        for (String g : gens) {
            String[] f = g.split(",", -1);
            if (f.length != 7) {
                throw new CodecException("bad gen line: " + g);
            }
            try {
                BlockPos pos = new BlockPos(unesc(f[0]), Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]));
                int tier = Integer.parseInt(f[4]);
                int level = Integer.parseInt(f[5]);
                double buf = Double.parseDouble(f[6]);
                if (config.tier(tier) == null || p.gens().size() >= cap || !seenPos.add(pos)) {
                    continue; // removed tier, over cap or duplicate position: drop
                }
                level = Math.max(0, Math.min(config.maxLevel(), level));
                buf = Double.isFinite(buf) ? Math.max(0.0, Math.min(config.bufferCap(), buf)) : 0.0;
                p.gens().add(new Generator(pos, tier, level, buf));
            } catch (NumberFormatException e) {
                throw new CodecException("bad gen line: " + g, e);
            }
        }
        return p;
    }

    private static long num(String k, String v) throws CodecException {
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            throw new CodecException("non-numeric " + k + ": " + v, e);
        }
    }

    private static void line(StringBuilder sb, String k, String v) {
        sb.append(k).append('=').append(v).append('\n');
    }

    private static String esc(String s) {
        return s.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A");
    }

    private static String unesc(String s) {
        return s.replace("%2C", ",").replace("%0A", "\n").replace("%0D", "\r").replace("%25", "%");
    }
}

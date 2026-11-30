package dev.gens.core;

import java.util.Locale;

/** Money helpers: saturating add and formatting. */
public final class Money {
    /** Balances never exceed this. */
    public static final long MAX = Long.MAX_VALUE / 2;

    private Money() {}

    /** Saturating add into [0, MAX]. */
    public static long add(long a, long b) {
        if (b > 0 && a > MAX - b) {
            return MAX;
        }
        long r = a + b;
        return r < 0 ? 0 : Math.min(r, MAX);
    }

    /** Full chat form with thousands separators, e.g. 12,450. */
    public static String full(long v) {
        return String.format(Locale.ROOT, "%,d", v);
    }

    /** GUI short form: 999, 1.2K, 3.4M, 50B, 2.1T (truncated, never rounded up). */
    public static String shortForm(long v) {
        if (v < 1000) {
            return Long.toString(v);
        }
        String[] suffix = {"K", "M", "B", "T"};
        double unit = 1e3;
        int idx = 0;
        while (idx < suffix.length - 1 && v >= unit * 1000) {
            unit *= 1000;
            idx++;
        }
        double tenths = Math.floor(v / unit * 10.0) / 10.0;
        String num = (tenths == Math.floor(tenths))
                ? Long.toString((long) tenths)
                : String.format(Locale.ROOT, "%.1f", tenths);
        return num + suffix[idx];
    }
}

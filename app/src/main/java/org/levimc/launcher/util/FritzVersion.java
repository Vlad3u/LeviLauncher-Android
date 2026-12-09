package org.levimc.launcher.util;

import java.math.BigInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Version format for this fork, independent of Android APIs. */
public final class FritzVersion {
    private static final Pattern VERSION = Pattern.compile("^v?([0-9]+(?:\\.[0-9]+){0,3})(?:-fritz\\.([0-9]+))?$");
    private FritzVersion() {}

    public static boolean isForkVersion(String value) {
        if (value == null) return false;
        Matcher match = VERSION.matcher(value);
        return match.matches() && match.group(2) != null;
    }

    private static Matcher parse(String value) {
        Matcher match = VERSION.matcher(value == null ? "" : value);
        if (!match.matches()) throw new IllegalArgumentException("Unsupported version: " + value);
        return match;
    }

    public static int compare(String a, String b) {
        Matcher x = parse(a), y = parse(b);
        String[] left = x.group(1).split("\\."), right = y.group(1).split("\\.");
        for (int i = 0; i < Math.max(left.length, right.length); i++) {
            BigInteger l = new BigInteger(i < left.length ? left[i] : "0");
            BigInteger r = new BigInteger(i < right.length ? right[i] : "0");
            int order = l.compareTo(r);
            if (order != 0) return order;
        }
        // The unsuffixed upstream base is revision zero of this fork's numbering.
        return new BigInteger(x.group(2) == null ? "0" : x.group(2))
                .compareTo(new BigInteger(y.group(2) == null ? "0" : y.group(2)));
    }
}

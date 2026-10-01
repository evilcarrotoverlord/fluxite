package com.fluxite.energy;

import java.util.Locale;

/** Formats large FE values with SI prefixes (k/M/G/T/P; no "B" - giga is used instead),
 *  falling back to scientific notation for values beyond P. */
public final class FeFormat {

    private FeFormat() {}

    private static final String[] SUFFIXES = {"", "k", "M", "G", "T", "P"};

    public static String format(long value) {
        if (value < 1000) return Long.toString(value);

        double v = value;
        int suffixIndex = 0;
        while (v >= 1000.0 && suffixIndex < SUFFIXES.length - 1) {
            v /= 1000.0;
            suffixIndex++;
        }

        if (v >= 1000.0) {
            // Out of named suffixes while still >= 1000: use scientific notation.
            return String.format(Locale.ROOT, "%.3e", (double) value);
        }

        // Locale.ROOT: otherwise "%.2f" uses the system locale, e.g. "7,11" on German systems.
        String formatted = v < 10 ? String.format(Locale.ROOT, "%.2f", v)
                : v < 100 ? String.format(Locale.ROOT, "%.1f", v)
                : String.format(Locale.ROOT, "%.0f", v);
        return formatted + SUFFIXES[suffixIndex];
    }
}

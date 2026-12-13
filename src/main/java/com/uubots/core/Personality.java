package com.uubots.core;

/** talk = chance to comment, retreatAt = health fraction, ticksPerChar = typing speed. */
public enum Personality {
    TOXIC(0.9, 0.20, 1.0, 0.04),
    FRIENDLY(0.8, 0.35, 1.5, 0.03),
    SWEATY(0.6, 0.35, 0.9, 0.03),
    FUNNY(0.85, 0.30, 1.4, 0.08),
    SILENT(0.1, 0.30, 2.0, 0.01),
    RAGE(0.8, 0.10, 0.8, 0.12),
    PRO(0.5, 0.30, 1.2, 0.01),
    NOOB(0.75, 0.45, 2.5, 0.20);

    public final double talk, retreatAt, ticksPerChar, typo;

    Personality(double talk, double retreatAt, double ticksPerChar, double typo) {
        this.talk = talk; this.retreatAt = retreatAt; this.ticksPerChar = ticksPerChar; this.typo = typo;
    }

    public static Personality parse(String s, Personality fallback) {
        for (Personality p : values()) if (p.name().equalsIgnoreCase(s)) return p;
        return fallback;
    }
}

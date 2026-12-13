package com.uubots.core;

/** reaction/cooldown are in ticks (20 = 1 second); the other values are chances from 0 to 1. */
public enum Difficulty {
    EASY(14, 24, 0.55, 0.05, 0.02, 0.05, 0.95),
    NORMAL(10, 18, 0.70, 0.20, 0.08, 0.20, 1.05),
    HARD(7, 14, 0.82, 0.40, 0.15, 0.40, 1.15),
    EXPERT(5, 13, 0.90, 0.60, 0.25, 0.55, 1.22),
    PRO(3, 12, 0.95, 0.75, 0.35, 0.70, 1.30),
    GODLIKE(1, 11, 1.00, 0.95, 0.50, 0.90, 1.38);

    public final int reaction, cooldown;
    public final double accuracy, strafe, jumpCrit, block, speed;

    Difficulty(int reaction, int cooldown, double accuracy, double strafe, double jumpCrit, double block, double speed) {
        this.reaction = reaction; this.cooldown = cooldown; this.accuracy = accuracy;
        this.strafe = strafe; this.jumpCrit = jumpCrit; this.block = block; this.speed = speed;
    }

    public static Difficulty parse(String s, Difficulty fallback) {
        for (Difficulty d : values()) if (d.name().equalsIgnoreCase(s)) return d;
        return fallback;
    }
}

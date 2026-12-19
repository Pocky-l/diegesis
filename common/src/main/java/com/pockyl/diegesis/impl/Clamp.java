package com.pockyl.diegesis.impl;

/**
 * The clamp of {@code Mth} before Minecraft 26.4 removed it. Unlike {@link Math#clamp}, it never throws when
 * {@code min > max}: the value is raised to {@code min} first and then lowered to {@code max}.
 */
public final class Clamp {
    private Clamp() {
    }

    public static int clamp(int value, int min, int max) {
        return value < min ? min : Math.min(value, max);
    }

    public static long clamp(long value, long min, long max) {
        return value < min ? min : Math.min(value, max);
    }

    public static float clamp(float value, float min, float max) {
        return value < min ? min : Math.min(value, max);
    }

    public static double clamp(double value, double min, double max) {
        return value < min ? min : Math.min(value, max);
    }
}

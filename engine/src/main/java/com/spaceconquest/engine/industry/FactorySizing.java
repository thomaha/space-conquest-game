package com.spaceconquest.engine.industry;

/** Shared size policy; application technologies own the size-one physical bills and process ratings. */
public final class FactorySizing {
    public static final int MAX_SIZE = 10;
    public static final double GROWTH_FACTOR = 1.5;
    private FactorySizing() {}
    public static double multiplier(int size) {
        if (size < 1 || size > MAX_SIZE) throw new IllegalArgumentException("Factory size must be between 1 and " + MAX_SIZE);
        return Math.pow(GROWTH_FACTOR, size - 1);
    }
}

package com.spaceconquest.engine;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Quantizes physical mass and grid power to the simulation's whole-unit resolution. */
public final class PhysicalUnitRounding {
    private PhysicalUnitRounding() {}

    public static double kilograms(double value) {
        return Double.isFinite(value) ? Math.floor(value + 0.5) : value;
    }

    public static double kilowatts(double value) {
        return Double.isFinite(value) ? Math.floor(value + 0.5) : value;
    }

    public static double kilowattHours(double value) {
        return Double.isFinite(value) ? Math.floor(value + 0.5) : value;
    }

    public static Map<String, Double> kilograms(Map<String, Double> values) {
        if (values == null || values.isEmpty()) return Map.of();
        var rounded = new HashMap<String, Double>();
        for (var entry : values.entrySet())
            rounded.put(Objects.requireNonNull(entry.getKey()), kilograms(Objects.requireNonNull(entry.getValue())));
        return Collections.unmodifiableMap(rounded);
    }

    public static Map<String, Double> kilowatts(Map<String, Double> values) {
        if (values == null || values.isEmpty()) return Map.of();
        var rounded = new HashMap<String, Double>();
        for (var entry : values.entrySet())
            rounded.put(Objects.requireNonNull(entry.getKey()), kilowatts(Objects.requireNonNull(entry.getValue())));
        return Collections.unmodifiableMap(rounded);
    }
}

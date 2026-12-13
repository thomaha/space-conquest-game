package com.spaceconquest.engine;

import java.util.HashMap;
import java.util.Map;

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
        values.forEach((material, mass) -> rounded.put(material, kilograms(mass)));
        return Map.copyOf(rounded);
    }

    public static Map<String, Double> kilowatts(Map<String, Double> values) {
        if (values == null || values.isEmpty()) return Map.of();
        var rounded = new HashMap<String, Double>();
        values.forEach((load, power) -> rounded.put(load, kilowatts(power)));
        return Map.copyOf(rounded);
    }
}

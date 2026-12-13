package com.spaceconquest.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record Moon(
    String id,
    String name,
    String description,
    double mass,
    double gravity,
    double distance,
    double diameter,
    String atmosphere,
    boolean hasLiquidWater,
    double waterLevel,
    List<String> resources,
    List<Population> populations,
    double geothermalPotentialIndex,
    boolean activeVolcanism
) {
    public Moon(String id, String name, String description, double mass, double gravity,
                double distance, double diameter, String atmosphere, boolean hasLiquidWater,
                double waterLevel, List<String> resources, List<Population> populations,
                double geothermalPotentialIndex) {
        this(id, name, description, mass, gravity, distance, diameter, atmosphere,
                hasLiquidWater, waterLevel, resources, populations, geothermalPotentialIndex, false);
    }

    public Moon(String id, String name, String description, double mass, double gravity,
                double distance, double diameter, String atmosphere, boolean hasLiquidWater,
                double waterLevel, List<String> resources, List<Population> populations) {
        this(id, name, description, mass, gravity, distance, diameter, atmosphere,
                hasLiquidWater, waterLevel, resources, populations, 0.0, false);
    }

    public Moon {
        if (!Double.isFinite(geothermalPotentialIndex) || geothermalPotentialIndex < 0)
            throw new IllegalArgumentException("Moon geothermal potential must be finite and non-negative");
        if (activeVolcanism && geothermalPotentialIndex == 0)
            throw new IllegalArgumentException("Active volcanism requires geothermal potential");
        resources = immutableList(resources);
        populations = immutableList(populations);
    }

    private static <T> List<T> immutableList(List<T> values) {
        return values == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(values));
    }
}

package com.spaceconquest.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record Planet(
    String id,
    String name,
    String description,
    double mass,
    double gravity,
    double distance,
    double inclination,
    double diameter,
    String type,
    String atmosphere,
    boolean hasLiquidWater,
    double waterLevel,
    List<String> resources,
    List<Moon> moons,
    List<Population> populations,
    double geothermalPotentialIndex,
    boolean activeVolcanism
) {
    public Planet(String id, String name, String description, double mass, double gravity, double distance,
                  double inclination, double diameter, String type, String atmosphere, boolean hasLiquidWater,
                  double waterLevel, List<String> resources, List<Moon> moons, List<Population> populations,
                  double geothermalPotentialIndex) {
        this(id, name, description, mass, gravity, distance, inclination, diameter, type, atmosphere,
                hasLiquidWater, waterLevel, resources, moons, populations, geothermalPotentialIndex, false);
    }

    public Planet(String id, String name, String description, double mass, double gravity, double distance,
                  double inclination, double diameter, String type, String atmosphere, boolean hasLiquidWater,
                  double waterLevel, List<String> resources, List<Moon> moons, List<Population> populations) {
        this(id, name, description, mass, gravity, distance, inclination, diameter, type, atmosphere,
                hasLiquidWater, waterLevel, resources, moons, populations, 0.0, false);
    }

    public Planet {
        if (!Double.isFinite(geothermalPotentialIndex) || geothermalPotentialIndex < 0)
            throw new IllegalArgumentException("Geothermal potential index must be finite and non-negative");
        if (activeVolcanism && geothermalPotentialIndex == 0)
            throw new IllegalArgumentException("Active volcanism requires geothermal potential");
        resources = immutableList(resources);
        moons = immutableList(moons);
        populations = immutableList(populations);
    }

    private static <T> List<T> immutableList(List<T> values) {
        return values == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(values));
    }
}

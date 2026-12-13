package com.spaceconquest.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record SolarSystem(
    String id,
    String name,
    String description,
    double x,
    double y,
    double z,
    double sunMass,
    double sunDiameter,
    String sunColor,
    List<Planet> planets,
    List<AsteroidBelt> asteroidBelts,
    double ageBillionsOfYears
) {
    public SolarSystem(String id, String name, String description, double x, double y, double z,
                       double sunMass, double sunDiameter, String sunColor,
                       List<Planet> planets, List<AsteroidBelt> asteroidBelts) {
        this(id, name, description, x, y, z, sunMass, sunDiameter, sunColor,
                planets, asteroidBelts, 4.5);
    }

    public SolarSystem {
        if (!Double.isFinite(ageBillionsOfYears) || ageBillionsOfYears < 0)
            throw new IllegalArgumentException("System age must be finite and non-negative");
        planets = immutableList(planets);
        asteroidBelts = immutableList(asteroidBelts);
    }

    private static <T> List<T> immutableList(List<T> values) {
        return values == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(values));
    }
}

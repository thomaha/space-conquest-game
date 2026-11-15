package com.spaceconquest.engine;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class AsteroidBeltGenerationTest {
    private static final double STAR_MASS = 1.989e30;

    @Test void generatedInnerBeltNeedsAGiantAnchorAndPlanetaryClearance() throws IOException {
        var planets = List.of(planet("inner", 1.5e8, 6e24), planet("outer", 7.8e8, 1.9e27));
        var belts = AsteroidBeltGeneration.generate("sys", STAR_MASS, 1,
                planets, DataModelLoader.loadMaterials(), new FixedRandom(0, .99));
        assertEquals(1, belts.size());
        assertEquals("Asteroid belt", belts.getFirst().name());
        assertTrue(belts.getFirst().distanceKm() > planets.getFirst().distance());
        assertTrue(belts.getFirst().distanceKm() < planets.getLast().distance());
        assertTrue(AsteroidBeltGeneration.dynamicallyStable(system(planets, belts), belts.getFirst()));

        var noGiant = List.of(planet("inner", 1.5e8, 6e24), planet("outer", 7.8e8, 6e24));
        assertTrue(AsteroidBeltGeneration.generate("quiet", STAR_MASS, 1,
                noGiant, DataModelLoader.loadMaterials(), new FixedRandom(.99, .99)).isEmpty());

        var migratingGiant = List.of(planet("inner", .5 * SolarRadiation.AU_KM, 6e24),
                planet("hot_giant", 1.5 * SolarRadiation.AU_KM, 1.9e27));
        assertTrue(AsteroidBeltGeneration.generate("hot", STAR_MASS, 1,
                migratingGiant, DataModelLoader.loadMaterials(), new FixedRandom(.99, .99)).isEmpty());
    }

    @Test void generatedOuterBeltOrbitsBeyondTheMajorPlanetsAndUsesIcyResources() throws IOException {
        var planets = List.of(planet("earth", 1.5e8, 6e24), planet("giant", 7.8e8, 1.9e27));
        var belt = AsteroidBeltGeneration.generate("sys", STAR_MASS, 1,
                planets, DataModelLoader.loadMaterials(), new FixedRandom(.99, 0)).getFirst();
        assertEquals("Outer icy belt", belt.name());
        assertTrue(belt.distanceKm() > planets.getLast().distance());
        assertTrue(belt.resources().stream().allMatch(resource -> resource.endsWith("_ice")));
        assertTrue(AsteroidBeltGeneration.dynamicallyStable(system(planets, List.of(belt)), belt));
    }

    @Test void solBeltOrbitsAreStableAndProceduralSystemsCanHaveNoBelts() throws IOException {
        var sol = DataModelLoader.loadSolarSystems().getFirst();
        assertTrue(sol.asteroidBelts().stream().allMatch(belt -> AsteroidBeltGeneration.dynamicallyStable(sol, belt)));
        assertTrue(AsteroidBeltGeneration.INNER_BELT_CHANCE >= .01 && AsteroidBeltGeneration.INNER_BELT_CHANCE <= .04);
        assertTrue(AsteroidBeltGeneration.OUTER_BELT_CHANCE > AsteroidBeltGeneration.INNER_BELT_CHANCE);
    }

    @Test void proceduralGalaxyGenerationAddsOptionalStableBelts() throws IOException {
        var systems = new GalaxyGenerator().generate(120, GameStartScenario.PRE_SPACE_FLIGHT);
        long withBelts = systems.stream().filter(system -> !system.asteroidBelts().isEmpty()).count();
        assertTrue(withBelts > 0);
        assertTrue(withBelts < systems.size());
        assertTrue(systems.stream().allMatch(system -> system.asteroidBelts().stream()
                .allMatch(belt -> belt.distanceKm() != null && AsteroidBeltGeneration.dynamicallyStable(system, belt))));
    }

    private Planet planet(String id, double distance, double mass) {
        return new Planet(id, id, "", mass, 1, distance, 0, 10000, "terrestrial", "none", false, 0,
                List.of(), List.of(), List.of());
    }

    private SolarSystem system(List<Planet> planets, List<AsteroidBelt> belts) {
        return new SolarSystem("sys", "System", "", 0, 0, 0, STAR_MASS, 1.4e6, "yellow", planets, belts);
    }

    private static final class FixedRandom extends Random {
        private static final long serialVersionUID = 1L;
        private final double[] values;
        private int index;
        private FixedRandom(double... values) { this.values = values; }
        @Override public double nextDouble() { return values[Math.min(index++, values.length - 1)]; }
        @Override public int nextInt(int bound) { return 0; }
    }
}

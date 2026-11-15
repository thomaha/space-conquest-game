package com.spaceconquest.frontend;

import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.biome.BiomeAdjacencyProcessor;
import com.spaceconquest.engine.biome.PlanetBiomeGrid;
import com.spaceconquest.engine.industry.GeologicalDeposit;

import java.util.List;

/**
 * Unified adapter model representing a planetary body (either a Planet or a Moon)
 * within a star system, providing calculated colonization state, population aggregates,
 * habitability metrics and sorting/filtering properties.
 */
public record PlanetaryBodyEntry(
        String id,
        String name,
        String systemId,
        String systemName,
        boolean isMoon,
        String parentPlanetName,
        Planet planet,
        Moon moon,
        long totalPopulation,
        boolean isColonized,
        boolean isColonizable,
        double gravity,
        double diameter,
        int resourceCount,
        PlanetBiomeGrid biomeGrid
) {
    public String nameFieldId() {
        return "body." + id + ".name";
    }

    public String localizedName() {
        return LocalizationCatalog.textOr(nameFieldId(), name);
    }

    public String systemNameFieldId() {
        return "system." + systemId + ".name";
    }

    public String localizedSystemName() {
        return LocalizationCatalog.textOr(systemNameFieldId(), systemName);
    }

    public String localizedAtmosphere() {
        return atmosphereName(getAtmosphere());
    }

    public static String atmosphereName(String atmosphere) {
        if (atmosphere == null || atmosphere.isBlank()) return LocalizationCatalog.text("atmosphere.none.name");
        String key = atmosphere.toLowerCase(java.util.Locale.ROOT).replace('-', '_').replace(' ', '_');
        return LocalizationCatalog.textOr("atmosphere." + key + ".name", LocalizationCatalog.text("atmosphere.unknown.name"));
    }

    public static String typeName(String type) {
        if (type == null || type.isBlank()) return LocalizationCatalog.text("planet.type.unknown.name");
        String key = type.toLowerCase(java.util.Locale.ROOT).replace('-', '_').replace(' ', '_');
        return LocalizationCatalog.textOr("planet.type." + key + ".name", LocalizationCatalog.text("planet.type.unknown.name"));
    }

    public List<String> localizedResources() {
        return resourceNames(getResources());
    }

    public static List<String> resourceNames(List<String> resources) {
        return resources == null ? List.of() : resources.stream().map(MaterialDisplayNames::name).toList();
    }

    public static PlanetaryBodyEntry fromPlanet(Planet p, SolarSystem system, List<GeologicalDeposit> allDeposits) {
        if (p == null) return null;
        long pop = calculatePopulation(p.populations());
        boolean colonized = pop > 0;
        int resCount = p.resources() != null ? p.resources().size() : 0;
        // Colonizable: uncolonized, solid surface (not gas/ice giant), gravity within survivable range (0.5 m/s² - 30.0 m/s²)
        boolean isGas = p.type() != null && (p.type().equalsIgnoreCase("GAS_GIANT") || p.type().equalsIgnoreCase("ICE_GIANT"));
        boolean colonizable = !colonized && !isGas && p.gravity() >= 0.5 && p.gravity() <= 30.0;

        BiomeAdjacencyProcessor proc = new BiomeAdjacencyProcessor();
        PlanetBiomeGrid grid = proc.generateDefaultGrid(p, discoveredDeposits(allDeposits));

        return new PlanetaryBodyEntry(
                p.id(),
                p.name(),
                system != null ? system.id() : "",
                system != null ? system.name() : "",
                false,
                null,
                p,
                null,
                pop,
                colonized,
                colonizable,
                p.gravity(),
                p.diameter(),
                resCount,
                grid
        );
    }

    public static PlanetaryBodyEntry fromMoon(Moon m, Planet parentPlanet, SolarSystem system, List<GeologicalDeposit> allDeposits) {
        if (m == null) return null;
        long pop = calculatePopulation(m.populations());
        boolean colonized = pop > 0;
        int resCount = m.resources() != null ? m.resources().size() : 0;
        boolean colonizable = !colonized && m.gravity() >= 0.5 && m.gravity() <= 30.0;

        BiomeAdjacencyProcessor proc = new BiomeAdjacencyProcessor();
        // Moons use the same grid generation logic but need to be treated as a generic terrestrial/barren body
        // We create a temporary Planet representation for the processor to consume
        Planet dummyPlanet = new Planet(
                m.id(), m.name(), m.description(), m.mass(), m.gravity(), m.distance(),
                0.0, m.diameter(), "MOON", m.atmosphere(), m.hasLiquidWater(),
                m.waterLevel(), m.resources(), List.of(), m.populations()
        );
        PlanetBiomeGrid grid = proc.generateDefaultGrid(dummyPlanet, discoveredDeposits(allDeposits));

        return new PlanetaryBodyEntry(
                m.id(),
                m.name(),
                system != null ? system.id() : "",
                system != null ? system.name() : "",
                true,
                parentPlanet != null ? parentPlanet.name() : "",
                null,
                m,
                pop,
                colonized,
                colonizable,
                m.gravity(),
                m.diameter(),
                resCount,
                grid
        );
    }

    private static long calculatePopulation(List<Population> populations) {
        if (populations == null || populations.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (Population pop : populations) {
            if (pop.ageGroups() != null) {
                for (Long count : pop.ageGroups().values()) {
                    if (count != null) {
                        total += count;
                    }
                }
            }
        }
        return total;
    }

    private static List<GeologicalDeposit> discoveredDeposits(List<GeologicalDeposit> deposits) {
        if (deposits == null || deposits.isEmpty()) return List.of();
        return deposits.stream().filter(GeologicalDeposit::isDiscovered).toList();
    }

    public String getAtmosphere() {
        if (planet != null) return planet.atmosphere() != null ? planet.atmosphere() : "None";
        if (moon != null) return moon.atmosphere() != null ? moon.atmosphere() : "None";
        return "None";
    }

    public boolean hasLiquidWater() {
        if (planet != null) return planet.hasLiquidWater();
        if (moon != null) return moon.hasLiquidWater();
        return false;
    }

    public String getBodyType() {
        if (planet != null) return planet.type() != null ? planet.type() : "Planetary body";
        return "Moon";
    }

    public List<String> getResources() {
        if (planet != null && planet.resources() != null) return planet.resources();
        if (moon != null && moon.resources() != null) return moon.resources();
        return List.of();
    }
}

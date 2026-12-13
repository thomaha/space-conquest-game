package com.spaceconquest.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;

/** Places optional minor-body belts on star-centered circular orbits with conservative planetary clearances. */
public final class AsteroidBeltGeneration {
    public static final double INNER_BELT_CHANCE = 0.02;
    public static final double OUTER_BELT_CHANCE = 0.30;
    private static final double AU_KM = SolarRadiation.AU_KM;
    private static final double MIN_CLEARANCE_AU = 0.02;
    private static final double GIANT_PLANET_MIN_MASS_KG = 1.0e26;

    private AsteroidBeltGeneration() {}

    public static List<AsteroidBelt> generate(String systemId, double starMassKg, double luminosity,
                                              List<Planet> planets, List<Material> naturalMaterials,
                                              RandomGenerator random) {
        if (systemId == null || systemId.isBlank() || planets == null || naturalMaterials == null || random == null) return List.of();
        var belts = new ArrayList<AsteroidBelt>();
        Double inner = stableInnerGap(starMassKg, luminosity, planets);
        if (inner != null && random.nextDouble() < INNER_BELT_CHANCE)
            belts.add(new AsteroidBelt(systemId + "_inner_belt", "Asteroid belt", "A compact rocky belt in a stable planetary gap.",
                    resources(naturalMaterials, false, random), List.of(), inner));
        if (random.nextDouble() < OUTER_BELT_CHANCE) {
            double outer = stableOuterOrbit(starMassKg, luminosity, planets);
            if (Double.isFinite(outer) && outer > 0)
                belts.add(new AsteroidBelt(systemId + "_outer_belt", "Outer icy belt", "A cold planetesimal belt beyond the major planets.",
                        resources(naturalMaterials, true, random), List.of(), outer));
        }
        return List.copyOf(belts);
    }

    public static AsteroidBelt guaranteedOuterBelt(String systemId, double starMassKg, double luminosity,
                                                    List<Planet> planets, List<Material> naturalMaterials,
                                                    RandomGenerator random) {
        if (systemId == null || systemId.isBlank() || planets == null || naturalMaterials == null || random == null)
            return null;
        double orbit = stableOuterOrbit(starMassKg, luminosity, planets);
        if (!Double.isFinite(orbit) || orbit <= 0) return null;
        return new AsteroidBelt(systemId + "_outer_belt", "Outer icy belt",
                "A cold planetesimal belt beyond the major planets.", resources(naturalMaterials, true, random),
                List.of(), orbit);
    }

    public static boolean dynamicallyStable(SolarSystem system, AsteroidBelt belt) {
        return system != null && belt != null && belt.distanceKm() != null
                && stableAgainstPlanets(system.sunMass(), system.planets(), belt.distanceKm());
    }

    public static boolean stableAgainstPlanets(double starMassKg, List<Planet> planets, double orbitKm) {
        if (!Double.isFinite(starMassKg) || starMassKg <= 0 || planets == null || !Double.isFinite(orbitKm) || orbitKm <= 0) return false;
        return planets.stream().filter(planet -> Double.isFinite(planet.distance()) && planet.distance() > 0)
                .allMatch(planet -> Math.abs(orbitKm - planet.distance()) > clearanceKm(starMassKg, planet));
    }

    private static Double stableInnerGap(double starMassKg, double luminosity, List<Planet> planets) {
        if (!Double.isFinite(starMassKg) || starMassKg <= 0) return null;
        double snowLine = Double.isFinite(luminosity) && luminosity > 0 ? 2.7 * Math.sqrt(luminosity) * AU_KM : 0;
        var sorted = planets.stream().filter(planet -> Double.isFinite(planet.distance()) && planet.distance() > 0)
                .sorted(Comparator.comparingDouble(Planet::distance)).toList();
        double selected = Double.NaN, widest = 0;
        for (int index = 0; index + 1 < sorted.size(); index++) {
            var inner = sorted.get(index); var outer = sorted.get(index + 1);
            if (snowLine <= 0 || outer.mass() < GIANT_PLANET_MIN_MASS_KG
                    || outer.distance() < snowLine || outer.distance() > snowLine * 2.5) continue;
            double low = inner.distance() + clearanceKm(starMassKg, inner);
            double high = outer.distance() - clearanceKm(starMassKg, outer);
            if (high - low > widest && high - low >= 0.25 * AU_KM) {
                double candidate = (low + high) / 2;
                if (candidate <= snowLine * 1.8 && stableAgainstPlanets(starMassKg, sorted, candidate)) {
                    selected = candidate;
                    widest = high - low;
                }
            }
        }
        return Double.isFinite(selected) ? selected : null;
    }

    private static double stableOuterOrbit(double starMassKg, double luminosity, List<Planet> planets) {
        double snowLine = Double.isFinite(luminosity) && luminosity > 0 ? 2.7 * Math.sqrt(luminosity) * AU_KM : 0;
        double orbit = Math.max(10 * AU_KM, snowLine * 2.5);
        var outermost = planets.stream().filter(planet -> Double.isFinite(planet.distance()) && planet.distance() > 0)
                .max(Comparator.comparingDouble(Planet::distance)).orElse(null);
        if (outermost != null) orbit = Math.max(orbit, outermost.distance() + clearanceKm(starMassKg, outermost) * 1.5);
        return stableAgainstPlanets(starMassKg, planets, orbit) ? orbit : Double.NaN;
    }

    private static double clearanceKm(double starMassKg, Planet planet) {
        double hill = planet.mass() > 0 && Double.isFinite(planet.mass())
                ? planet.distance() * Math.cbrt(planet.mass() / (3 * starMassKg)) : 0;
        return Math.max(MIN_CLEARANCE_AU * AU_KM, 5 * hill);
    }

    private static List<String> resources(List<Material> materials, boolean icy, RandomGenerator random) {
        var candidates = materials.stream().filter(Material::foundInNature)
                .filter(material -> !icy || material.id().endsWith("_ice") || material.id().equals("water_ice"))
                .map(Material::id).distinct().sorted().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        if (candidates.isEmpty()) candidates = materials.stream().filter(Material::foundInNature).map(Material::id)
                .distinct().sorted().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        var selected = new ArrayList<String>();
        int count = Math.min(candidates.size(), 2 + random.nextInt(4));
        while (selected.size() < count && !candidates.isEmpty()) selected.add(candidates.remove(random.nextInt(candidates.size())));
        return List.copyOf(selected);
    }
}

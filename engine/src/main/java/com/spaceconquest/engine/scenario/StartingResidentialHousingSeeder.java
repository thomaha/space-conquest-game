package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.RespirationPolicy;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.ResidentialBuildingCatalog;
import com.spaceconquest.engine.economy.ResidentialHousing;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Seeds declared pre-existing housing assets for inhabited starting bodies. */
public final class StartingResidentialHousingSeeder {
    private static final Map<String, com.spaceconquest.engine.Race> RACES = loadRaces();

    public GameState seed(GameState state, GameStartScenario scenario) {
        var setup = StartingResidentialHousingSetup.load();
        var systems = indexSystems(state.solarSystems());
        var sheets = state.planetaryBalanceSheets().stream().map(sheet -> {
            var body = findBody(systems.get(sheet.systemId()), sheet.planetId());
            if (body == null || body.populations().isEmpty()) return sheet;
            return sheet.withResidentialHousing(seedBody(body.atmosphere(), body.populations(), scenario, setup));
        }).toList();
        return state.toBuilder().planetaryBalanceSheets(sheets).build();
    }

    private record Body(String atmosphere, List<Population> populations) {}

    private static Map<String, SolarSystem> indexSystems(List<SolarSystem> systems) {
        var index = new HashMap<String, SolarSystem>();
        systems.forEach(system -> index.put(system.id(), system));
        return index;
    }

    private static Body findBody(SolarSystem system, String bodyId) {
        if (system == null || bodyId == null) return null;
        for (Planet planet : system.planets()) {
            if (planet.id().equals(bodyId)) return new Body(planet.atmosphere(), planet.populations());
            for (Moon moon : planet.moons()) if (moon.id().equals(bodyId))
                return new Body(moon.atmosphere(), moon.populations());
        }
        return null;
    }

    private static ResidentialHousing seedBody(String atmosphere, List<Population> populations,
            GameStartScenario scenario, StartingResidentialHousingSetup setup) {
        double ratio = setup.scenarioCapacityRatio().get(scenario);
        var profiles = RespirationPolicy.load();
        var residentsByApplication = new TreeMap<String, Long>();
        long totalResidents = 0;
        for (Population population : populations) {
            var race = RACES.get(population.raceId());
            if (race == null) continue;
            String profileId = profiles.profileIdForRace(race);
            boolean ambientMatch = profiles.profiles().get(profileId).matchesAtmosphere(atmosphere);
            String applicationId = ambientMatch ? setup.ambientHousingApplicationId()
                    : setup.enclosedHousingApplicationByProfile().get(profileId);
            long count = population.totalCount();
            totalResidents = Math.addExact(totalResidents, count);
            residentsByApplication.merge(applicationId, count, Math::addExact);
        }
        var capacities = new TreeMap<String, Long>();
        var materialMass = new TreeMap<String, Double>();
        for (var entry : residentsByApplication.entrySet()) {
            var capability = ResidentialBuildingCatalog.find(entry.getKey());
            double target = entry.getValue() * ratio;
            long units = (long) Math.ceil(target / capability.capacityResidents());
            long capacity = Math.multiplyExact(units, capability.capacityResidents());
            if (capacity == 0) continue;
            capacities.put(entry.getKey(), capacity);
            var bill = capability.defaultMaterialOption().materialsKg();
            bill.forEach((material, kg) -> materialMass.merge(material, kg * units, Double::sum));
        }
        return housing(totalResidents, capacities, materialMass);
    }

    private static Map<String, com.spaceconquest.engine.Race> loadRaces() {
        try {
            var races = new HashMap<String, com.spaceconquest.engine.Race>();
            com.spaceconquest.engine.DataModelLoader.loadRaces().forEach(race -> races.put(race.id(), race));
            return Map.copyOf(races);
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    private static ResidentialHousing housing(long totalResidents, Map<String, Long> capacities,
                                               Map<String, Double> materialMass) {
        long totalCapacity = capacities.values().stream().mapToLong(Long::longValue).sum();
        var lots = new ArrayList<OreLot>();
        materialMass.forEach((material, kg) -> lots.add(new OreLot(material,
                "opening-housing:" + material, kg, OreAssay.standard(material))));
        var stock = new OreInventory(lots);
        return new ResidentialHousing(-1, totalCapacity, Math.min(totalCapacity, totalResidents), capacities,
                Map.of(), stock, stock, OreInventory.empty(), Map.of());
    }
}

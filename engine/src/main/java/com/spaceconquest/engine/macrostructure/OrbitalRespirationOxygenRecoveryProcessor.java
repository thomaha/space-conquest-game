package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.RespirationPolicy;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Converts captured respiratory carbon dioxide and water into oxygen and methane at Sabatier stoichiometry. */
public final class OrbitalRespirationOxygenRecoveryProcessor {
    private static final double CO2_KG_PER_OXYGEN_KG = 44.0 / 64.0;
    private static final double WATER_KG_PER_OXYGEN_KG = 36.0 / 64.0;
    private static final double METHANE_KG_PER_OXYGEN_KG = 16.0 / 64.0;
    private static final double EPSILON = 1e-8;

    public GameState process(GameState state, List<Race> races) {
        Map<String, Race> raceById = new HashMap<>();
        races.forEach(race -> raceById.put(race.id(), race));
        var stations = state.orbitalStations().stream().map(station -> recover(station, raceById)).toList();
        return state.withOrbitalStations(stations);
    }

    private OrbitalStation recover(OrbitalStation station, Map<String, Race> races) {
        if (!station.isOperational() || station.populations().isEmpty()) return station;
        double oxygenDemand = oxygenDemand(station, races);
        double recoveryFraction = station.modules().stream().filter(StationModule::isOnline)
                .filter(module -> StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type()))
                .map(StationModule::resourceRecovery).filter(java.util.Objects::nonNull)
                .mapToDouble(OrbitalResourceRecovery::respirationOxygenRecoveryFraction).max().orElse(0);
        if (oxygenDemand <= EPSILON || recoveryFraction <= 0) return station;
        double desiredOxygenKg = oxygenDemand * recoveryFraction;
        String carbonId = carbonDioxideMaterialId(station, races);
        String oxygenId = oxygenMaterialId(station, races);
        String waterId = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load().potableMaterialId();
        if (carbonId.isBlank() || oxygenId.isBlank()) return station;
        double carbonKg = station.storedCargoKg().getOrDefault(carbonId, 0.0);
        double waterKg = station.storedCargoKg().getOrDefault(waterId, 0.0);
        double oxygenKg = Math.min(desiredOxygenKg, Math.min(carbonKg / CO2_KG_PER_OXYGEN_KG,
                waterKg / WATER_KG_PER_OXYGEN_KG));
        if (oxygenKg <= EPSILON) return station;
        String methaneId = station.modules().stream().filter(StationModule::isOnline)
                .filter(module -> StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type()))
                .map(StationModule::resourceRecovery).filter(java.util.Objects::nonNull)
                .filter(capability -> capability.respirationOxygenRecoveryFraction() > 0)
                .map(OrbitalResourceRecovery::respirationMethaneMaterialId).filter(id -> !id.isBlank())
                .findFirst().orElse(null);
        if (methaneId == null) return station;
        var cargo = new HashMap<>(station.storedCargoKg());
        subtract(cargo, carbonId, oxygenKg * CO2_KG_PER_OXYGEN_KG);
        subtract(cargo, waterId, oxygenKg * WATER_KG_PER_OXYGEN_KG);
        cargo.merge(oxygenId, oxygenKg, Double::sum);
        cargo.merge(methaneId, oxygenKg * METHANE_KG_PER_OXYGEN_KG, Double::sum);
        return station.withCargo(cargo);
    }

    private double oxygenDemand(OrbitalStation station, Map<String, Race> races) {
        double required = 0;
        for (var population : station.populations()) {
            Race race = races.get(population.raceId());
            if (race == null) continue;
            RespirationPolicy.Profile profile = RespirationPolicy.load().forRace(race);
            for (var gas : profile.requiredKg(population.totalCount()).entrySet())
                if (gas.getKey().contains("oxygen")) required += gas.getValue();
        }
        return required;
    }

    private String oxygenMaterialId(OrbitalStation station, Map<String, Race> races) {
        return station.populations().stream().map(population -> races.get(population.raceId()))
                .filter(java.util.Objects::nonNull).map(RespirationPolicy.load()::forRace)
                .flatMap(profile -> profile.requiredKg(1).keySet().stream())
                .filter(id -> id.contains("oxygen")).findFirst().orElse("");
    }

    private String carbonDioxideMaterialId(OrbitalStation station, Map<String, Race> races) {
        return station.populations().stream().map(population -> races.get(population.raceId()))
                .filter(java.util.Objects::nonNull).map(RespirationPolicy.load()::forRace)
                .flatMap(profile -> profile.exhaustKg(1).keySet().stream())
                .filter(id -> id.contains("carbon_dioxide")).findFirst().orElse("");
    }

    private void subtract(Map<String, Double> cargo, String material, double amount) {
        double remaining = cargo.getOrDefault(material, 0.0) - amount;
        if (remaining <= EPSILON) cargo.remove(material);
        else cargo.put(material, remaining);
    }
}

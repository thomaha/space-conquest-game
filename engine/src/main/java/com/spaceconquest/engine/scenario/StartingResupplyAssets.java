package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.ship.ShipMissionProfile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

/** Scenario data for physical spacecraft available to resupply opening orbitals. */
public record StartingResupplyAssets(Map<GameStartScenario, List<Vessel>> vessels) {
    public StartingResupplyAssets {
        vessels = vessels == null ? Map.of() : Map.copyOf(vessels);
    }

    public record Vessel(String idSuffix, String name, String designId, List<String> moduleIds,
                         String hullMaterialId, String armorMaterialId, double armorThicknessCm,
                         Integer hullCapacity, double initialFuelFraction, Map<String, Double> initialCargoKg,
                         ShipMissionProfile missionProfile, String returnProtectionMaterialId) {
        public Vessel {
            moduleIds = moduleIds == null ? List.of() : List.copyOf(moduleIds);
            initialCargoKg = initialCargoKg == null ? Map.of() : Map.copyOf(initialCargoKg);
            missionProfile = missionProfile == null ? ShipMissionProfile.GENERAL_PURPOSE : missionProfile;
            if (blank(idSuffix) || blank(name) || blank(designId) || moduleIds.isEmpty()
                    || blank(hullMaterialId) || blank(armorMaterialId)
                    || !Double.isFinite(armorThicknessCm) || armorThicknessCm < 0
                    || hullCapacity == null || hullCapacity < 1
                    || !Double.isFinite(initialFuelFraction) || initialFuelFraction < 0 || initialFuelFraction > 1
                    || missionProfile == ShipMissionProfile.ORBITAL_FREIGHT_SHUTTLE
                    && (returnProtectionMaterialId == null || returnProtectionMaterialId.isBlank())
                    || initialCargoKg.values().stream().anyMatch(amount -> amount == null || !Double.isFinite(amount) || amount < 0))
                throw new IllegalArgumentException("Invalid starting resupply vessel definition");
        }

        private static boolean blank(String value) { return value == null || value.isBlank(); }
    }

    public static StartingResupplyAssets load() {
        try (var input = StartingResupplyAssets.class.getResourceAsStream("/starting_resupply_assets.json")) {
            if (input == null) throw new IOException("Missing starting resupply assets");
            return new ObjectMapper().readValue(input, new TypeReference<>() {});
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}

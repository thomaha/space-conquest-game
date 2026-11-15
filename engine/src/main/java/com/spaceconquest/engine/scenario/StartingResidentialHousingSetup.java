package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.RespirationPolicy;
import com.spaceconquest.engine.economy.ResidentialBuildingCatalog;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

/** Scenario-declared initial housing coverage and atmosphere-specific building applications. */
public record StartingResidentialHousingSetup(String ambientHousingApplicationId,
        Map<String, String> enclosedHousingApplicationByProfile,
        Map<GameStartScenario, Double> scenarioCapacityRatio) {
    public StartingResidentialHousingSetup {
        enclosedHousingApplicationByProfile = Map.copyOf(enclosedHousingApplicationByProfile);
        scenarioCapacityRatio = Map.copyOf(scenarioCapacityRatio);
        if (ambientHousingApplicationId == null || ambientHousingApplicationId.isBlank()
                || !scenarioCapacityRatio.keySet().containsAll(java.util.List.of(GameStartScenario.values()))
                || scenarioCapacityRatio.values().stream().anyMatch(ratio -> !Double.isFinite(ratio) || ratio < 0)
                || !enclosedHousingApplicationByProfile.keySet().containsAll(RespirationPolicy.load().profiles().keySet()))
            throw new IllegalArgumentException("Invalid starting housing setup");
        var ambient = ResidentialBuildingCatalog.find(ambientHousingApplicationId);
        if (ambient == null) throw new IllegalArgumentException("Unknown starting ambient housing application: "
                + ambientHousingApplicationId);
        if (ambient.providesArtificialAtmosphere())
            throw new IllegalArgumentException("Starting ambient housing application is profile-specific: "
                    + ambientHousingApplicationId + " (" + ambient.artificialAtmosphereProfileId() + ")");
        enclosedHousingApplicationByProfile.forEach((profileId, applicationId) -> {
            var capability = ResidentialBuildingCatalog.find(applicationId);
            if (capability == null || !profileId.equals(capability.artificialAtmosphereProfileId()))
                throw new IllegalArgumentException("Starting housing application does not provide profile " + profileId);
        });
    }

    public static StartingResidentialHousingSetup load() { return Loaded.VALUE; }
    private static final class Loaded {
        static final StartingResidentialHousingSetup VALUE = read();
        private static StartingResidentialHousingSetup read() {
            try (var input = StartingResidentialHousingSetup.class.getResourceAsStream("/starting_residential_housing.json")) {
                if (input == null) throw new IOException("Missing starting residential housing setup");
                var mapper = new ObjectMapper();
                var data = mapper.readTree(input);
                var applications = mapper.convertValue(data.path("enclosedHousingApplicationByProfile"),
                        new TypeReference<Map<String, String>>() {});
                var ratios = mapper.convertValue(data.path("scenarioCapacityRatio"),
                        new TypeReference<Map<String, Double>>() {});
                var scenarioRatios = new java.util.EnumMap<GameStartScenario, Double>(GameStartScenario.class);
                ratios.forEach((name, ratio) -> scenarioRatios.put(GameStartScenario.valueOf(name), ratio));
                var setup = new StartingResidentialHousingSetup(data.get("ambientHousingApplicationId").textValue(),
                        applications, scenarioRatios);
                var profiles = RespirationPolicy.load().profiles().keySet();
                if (!setup.enclosedHousingApplicationByProfile().keySet().containsAll(profiles))
                    throw new IllegalArgumentException("Missing enclosed housing application for a respiration profile");
                return setup;
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}

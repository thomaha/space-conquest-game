package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameStartScenario;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

/** Scenario data for orbital infrastructure present at campaign start. */
public record StartingOrbitalAssets(Map<GameStartScenario, Station> stations) {
    public StartingOrbitalAssets {
        stations = stations == null ? Map.of() : Map.copyOf(stations);
    }

    public record Station(String idSuffix, String name, String blueprintId, String orbit,
                          double parkingAltitudeKm, List<String> moduleTemplateIds,
                          int crewCount, int provisionsDays) {
        public Station {
            moduleTemplateIds = moduleTemplateIds == null ? List.of() : List.copyOf(moduleTemplateIds);
            if (idSuffix == null || idSuffix.isBlank() || name == null || name.isBlank()
                    || blueprintId == null || blueprintId.isBlank()
                    || !"HOME_PLANET".equals(orbit)
                    || !Double.isFinite(parkingAltitudeKm) || parkingAltitudeKm <= 0
                    || crewCount < 0 || provisionsDays < 0)
                throw new IllegalArgumentException("Invalid starting orbital station definition");
        }
    }

    public static StartingOrbitalAssets load() {
        try (var input = StartingOrbitalAssets.class.getResourceAsStream("/starting_orbital_assets.json")) {
            if (input == null) throw new IOException("Missing starting orbital assets");
            return new ObjectMapper().readValue(input, new TypeReference<>() {});
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}

package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Map;

/** Data-owned geological endowments used by generated starting economies. */
public record StartingGeologySetup(String ironMaterialId, String iceMaterialId,
                                   double ironReserveKg, double ironGrade,
                                   Map<String, Double> homeReservePopulationShares,
                                   double minimumHomeReserveKg, double homeReservePopulationMultiplier,
                                   double variationBase, int variationSteps, double variationStep,
                                   double iceMinimumReserveKg, double iceReservePerPersonKg, double iceGrade) {
    public StartingGeologySetup {
        homeReservePopulationShares = Map.copyOf(homeReservePopulationShares);
        if (ironMaterialId == null || ironMaterialId.isBlank() || iceMaterialId == null || iceMaterialId.isBlank()
                || !Double.isFinite(ironReserveKg) || ironReserveKg <= 0
                || !Double.isFinite(ironGrade) || ironGrade <= 0
                || !Double.isFinite(minimumHomeReserveKg) || minimumHomeReserveKg < 0
                || !Double.isFinite(homeReservePopulationMultiplier) || homeReservePopulationMultiplier < 0
                || !Double.isFinite(variationBase) || variationBase <= 0 || variationSteps < 1
                || !Double.isFinite(variationStep) || variationStep < 0
                || !Double.isFinite(iceMinimumReserveKg) || iceMinimumReserveKg < 0
                || !Double.isFinite(iceReservePerPersonKg) || iceReservePerPersonKg < 0
                || !Double.isFinite(iceGrade) || iceGrade <= 0
                || homeReservePopulationShares.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0))
            throw new IllegalArgumentException("Invalid starting geology configuration");
    }

    public static StartingGeologySetup load() { return Loaded.SETUP; }

    public GeologicalDeposit ironDeposit(Planet home, Empire empire) {
        if (!home.resources().contains(ironMaterialId)) return null;
        return new GeologicalDeposit("dep_" + home.id() + "_" + ironMaterialId, home.id(), ironMaterialId,
                ironReserveKg, ironReserveKg, ironGrade, true, empire.id());
    }

    public java.util.List<GeologicalDeposit> homeDeposits(Planet home, Empire empire) {
        double population = home.populations().stream().mapToLong(Population::totalCount).sum();
        var deposits = new ArrayList<GeologicalDeposit>();
        homeReservePopulationShares.forEach((material, share) -> {
            if (!home.resources().contains(material)) return;
            double variation = variationBase + Math.floorMod((home.id() + material).hashCode(), variationSteps) * variationStep;
            double reserve = Math.max(minimumHomeReserveKg, population * homeReservePopulationMultiplier * share * variation);
            deposits.add(new GeologicalDeposit("dep_" + home.id() + "_" + material, home.id(), material,
                    reserve, reserve, variation, true, empire.id()));
        });
        return java.util.List.copyOf(deposits);
    }

    public GeologicalDeposit iceDeposit(Planet body, Empire empire) {
        if (body.hasLiquidWater() || !body.resources().contains(iceMaterialId)) return null;
        double population = body.populations().stream().mapToLong(Population::totalCount).sum();
        double reserve = Math.max(iceMinimumReserveKg, population * iceReservePerPersonKg);
        return new GeologicalDeposit("dep_" + body.id() + "_" + iceMaterialId, body.id(), iceMaterialId,
                reserve, reserve, iceGrade, true, empire.id());
    }

    private static final class Loaded {
        static final StartingGeologySetup SETUP = read();
        private static StartingGeologySetup read() {
            try (var input = StartingGeologySetup.class.getResourceAsStream("/starting_geology.json")) {
                if (input == null) throw new IOException("Missing starting geology definitions");
                return new ObjectMapper().readValue(input, new TypeReference<>() {});
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}

package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameStartScenario;
import java.io.*;
import java.util.*;

/** Scenario choices and finite endowments, separate from technological process definitions. */
public record OpeningIndustryDefinition(GameStartScenario scenario, String empireId, Map<String, Integer> roots,
        List<String> replaceApplications, Map<String, String> suppliers, String powerApplication,
        double powerReserveFactor, int inputReserveDays, Map<String, Integer> externalReserveDays,
        int depositReserveDays, int operatingReserveDays, double treasuryReserveFraction,
        int maximumUnits, int maximumPasses, List<String> residentDemandMaterials, Map<String, String> residentWasteServices,
        double residentServiceCapacityFactor, Map<String, Double> householdProductionFractions) {
    public OpeningIndustryDefinition {
        roots = Map.copyOf(roots); replaceApplications = List.copyOf(replaceApplications);
        suppliers = Map.copyOf(suppliers); externalReserveDays = Map.copyOf(externalReserveDays);
        residentDemandMaterials = residentDemandMaterials == null ? List.of() : List.copyOf(residentDemandMaterials);
        residentWasteServices = residentWasteServices == null ? Map.of() : Map.copyOf(residentWasteServices);
        householdProductionFractions = householdProductionFractions == null ? Map.of() : Map.copyOf(householdProductionFractions);
        if (!suppliers.keySet().containsAll(householdProductionFractions.keySet())
                || householdProductionFractions.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0 || v > 1))
            throw new IllegalArgumentException("Invalid opening household production fractions");
        residentServiceCapacityFactor = residentServiceCapacityFactor == 0 ? 1 : residentServiceCapacityFactor;
        if (!Double.isFinite(residentServiceCapacityFactor) || residentServiceCapacityFactor < 1)
            throw new IllegalArgumentException("Invalid resident service capacity factor");
        if (scenario == null || empireId == null || empireId.isBlank() || roots.isEmpty()
                || roots.values().stream().anyMatch(n -> n < 1) || powerApplication == null
                || !Double.isFinite(powerReserveFactor) || powerReserveFactor < 1 || inputReserveDays < 1
                || externalReserveDays.values().stream().anyMatch(n -> n < 1) || depositReserveDays < 1
                || operatingReserveDays < 1 || !Double.isFinite(treasuryReserveFraction)
                || treasuryReserveFraction < 0 || treasuryReserveFraction >= 1 || maximumUnits < 1 || maximumPasses < 1
                || externalReserveDays.keySet().stream().anyMatch(suppliers::containsKey))
            throw new IllegalArgumentException("Invalid opening industry definition");
    }

    public com.spaceconquest.engine.economy.HouseholdDemandPolicy.Needs householdTarget(
            com.spaceconquest.engine.economy.HouseholdDemandPolicy.Needs replacement) {
        return new com.spaceconquest.engine.economy.HouseholdDemandPolicy.Needs(
                replacement.consumerKg() * householdProductionFractions.getOrDefault("consumer_goods", 1.0),
                replacement.luxuryKg() * householdProductionFractions.getOrDefault("luxury_goods", 1.0));
    }

    public static List<OpeningIndustryDefinition> load() { return Loaded.DEFINITIONS; }
    private static final class Loaded {
        static final List<OpeningIndustryDefinition> DEFINITIONS = read();
        private static List<OpeningIndustryDefinition> read() {
            try (var input = OpeningIndustryDefinition.class.getResourceAsStream("/opening_industry.json")) {
                if (input == null) throw new IOException("Missing opening industry definitions");
                return List.copyOf(new ObjectMapper().readValue(input, new TypeReference<List<OpeningIndustryDefinition>>() {}));
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}

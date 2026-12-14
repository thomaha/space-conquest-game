package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameStartScenario;
import java.io.*;
import java.util.*;

/** Scenario choices and finite endowments, separate from technological process definitions. */
public record OpeningIndustryDefinition(GameStartScenario scenario, String empireId, Map<String, Integer> roots,
        Map<String, Map<String, Integer>> conditionalRoots,
        List<String> replaceApplications, Map<String, String> suppliers,
        Map<String, Map<String, Double>> outputSupplierShares, List<String> geologyOwnedDepositMaterials,
        String powerApplication,
        double powerReserveFactor, int inputReserveDays, Map<String, Integer> externalReserveDays,
        int depositReserveDays, int operatingReserveDays, double treasuryReserveFraction,
        int maximumUnits, int maximumPasses, List<String> residentDemandMaterials, Map<String, String> residentWasteServices,
        double residentServiceCapacityFactor, double residentWasteServiceCapacityFactor,
        Map<String, Double> householdProductionFractions,
        Map<String, Double> householdProductionCapacityMultiplierByMaterial,
        Map<String, Double> residentAnnualOutputKgPerResident,
        Map<String, Map<String, Double>> residentAnnualOutputSupplierShares,
        Map<String, Map<String, Double>> householdProductionSupplierShares,
        boolean seedMunicipalLegacyAssets,
        List<String> coproductMaterials,
        Map<String, String> corporationOwnedApplications) {
    public OpeningIndustryDefinition {
        roots = Map.copyOf(roots); replaceApplications = List.copyOf(replaceApplications);
        var conditional = new TreeMap<String, Map<String, Integer>>();
        if (conditionalRoots != null) conditionalRoots.forEach((resource, applications) ->
                conditional.put(resource, Map.copyOf(applications)));
        conditionalRoots = Map.copyOf(conditional);
        suppliers = Map.copyOf(suppliers); externalReserveDays = Map.copyOf(externalReserveDays);
        corporationOwnedApplications = corporationOwnedApplications == null
                ? Map.of() : Map.copyOf(corporationOwnedApplications);
        outputSupplierShares = normalizedShares(outputSupplierShares, "output supplier");
        coproductMaterials = coproductMaterials == null ? List.of() : List.copyOf(coproductMaterials);
        geologyOwnedDepositMaterials = geologyOwnedDepositMaterials == null ? List.of() : List.copyOf(geologyOwnedDepositMaterials);
        residentDemandMaterials = residentDemandMaterials == null ? List.of() : List.copyOf(residentDemandMaterials);
        residentWasteServices = residentWasteServices == null ? Map.of() : Map.copyOf(residentWasteServices);
        householdProductionFractions = householdProductionFractions == null ? Map.of() : Map.copyOf(householdProductionFractions);
        householdProductionCapacityMultiplierByMaterial = householdProductionCapacityMultiplierByMaterial == null
                ? Map.of() : Map.copyOf(householdProductionCapacityMultiplierByMaterial);
        residentAnnualOutputKgPerResident = residentAnnualOutputKgPerResident == null
                ? Map.of() : Map.copyOf(residentAnnualOutputKgPerResident);
        var householdShares = normalizedShares(householdProductionSupplierShares,
                "household production supplier");
        householdProductionSupplierShares = householdShares;
        var supplierShares = new TreeMap<String, Map<String, Double>>();
        if (residentAnnualOutputSupplierShares != null) residentAnnualOutputSupplierShares.forEach((material, shares) -> {
            if (material == null || material.isBlank() || shares == null || shares.isEmpty()
                    || shares.keySet().stream().anyMatch(id -> id == null || id.isBlank())
                    || shares.values().stream().anyMatch(v -> v == null || !Double.isFinite(v) || v <= 0)
                    || Math.abs(shares.values().stream().mapToDouble(Double::doubleValue).sum() - 1) > 1e-9)
                throw new IllegalArgumentException("Invalid opening output supplier shares for " + material);
            supplierShares.put(material, Map.copyOf(shares));
        });
        residentAnnualOutputSupplierShares = Map.copyOf(supplierShares);
        if (!householdProductionFractions.keySet().containsAll(householdProductionSupplierShares.keySet()))
            throw new IllegalArgumentException("Household supplier shares require a production fraction");
        if (!suppliers.keySet().containsAll(householdProductionFractions.keySet())
                || householdProductionFractions.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0 || v > 1))
            throw new IllegalArgumentException("Invalid opening household production fractions");
        if (!suppliers.keySet().containsAll(householdProductionCapacityMultiplierByMaterial.keySet())
                || householdProductionCapacityMultiplierByMaterial.values().stream()
                .anyMatch(v -> !Double.isFinite(v) || v < 1))
            throw new IllegalArgumentException("Invalid opening household production capacity multipliers");
        if (!suppliers.keySet().containsAll(residentAnnualOutputKgPerResident.keySet())
                || residentAnnualOutputKgPerResident.values().stream().anyMatch(v -> !Double.isFinite(v) || v <= 0))
            throw new IllegalArgumentException("Invalid opening resident industrial output targets");
        if (!residentAnnualOutputKgPerResident.keySet().containsAll(residentAnnualOutputSupplierShares.keySet()))
            throw new IllegalArgumentException("Opening supplier shares require an annual output target");
        residentServiceCapacityFactor = residentServiceCapacityFactor == 0 ? 1 : residentServiceCapacityFactor;
        if (!Double.isFinite(residentServiceCapacityFactor) || residentServiceCapacityFactor < 1)
            throw new IllegalArgumentException("Invalid resident service capacity factor");
        residentWasteServiceCapacityFactor = residentWasteServiceCapacityFactor == 0
                ? residentServiceCapacityFactor : residentWasteServiceCapacityFactor;
        if (!Double.isFinite(residentWasteServiceCapacityFactor) || residentWasteServiceCapacityFactor < 1)
            throw new IllegalArgumentException("Invalid resident waste-service capacity factor");
        if (scenario == null || empireId == null || empireId.isBlank() || roots.isEmpty()
                || roots.values().stream().anyMatch(n -> n < 1) || powerApplication == null
                || conditionalRoots.entrySet().stream().anyMatch(entry -> entry.getKey().isBlank()
                        || entry.getValue().isEmpty() || entry.getValue().values().stream().anyMatch(n -> n < 1))
                || !Double.isFinite(powerReserveFactor) || powerReserveFactor < 1 || inputReserveDays < 1
                || externalReserveDays.values().stream().anyMatch(n -> n < 1) || depositReserveDays < 1
                || operatingReserveDays < 1 || !Double.isFinite(treasuryReserveFraction)
                || treasuryReserveFraction < 0 || treasuryReserveFraction >= 1 || maximumUnits < 1 || maximumPasses < 1
                || externalReserveDays.keySet().stream().anyMatch(suppliers::containsKey)
                || !suppliers.values().containsAll(corporationOwnedApplications.keySet())
                || corporationOwnedApplications.values().stream().anyMatch(role -> role == null || role.isBlank())
                || coproductMaterials.stream().anyMatch(id -> id == null || id.isBlank())
                || coproductMaterials.stream().anyMatch(suppliers::containsKey)
                || coproductMaterials.stream().anyMatch(externalReserveDays::containsKey))
            throw new IllegalArgumentException("Invalid opening industry definition");
    }

    private static Map<String, Map<String, Double>> normalizedShares(
            Map<String, Map<String, Double>> source, String label) {
        var normalized = new TreeMap<String, Map<String, Double>>();
        if (source != null) source.forEach((material, shares) -> {
            if (material == null || material.isBlank() || shares == null || shares.isEmpty()
                    || shares.keySet().stream().anyMatch(id -> id == null || id.isBlank())
                    || shares.values().stream().anyMatch(value -> value == null || !Double.isFinite(value) || value <= 0)
                    || Math.abs(shares.values().stream().mapToDouble(Double::doubleValue).sum() - 1) > 1e-9)
                throw new IllegalArgumentException("Invalid " + label + " shares for " + material);
            normalized.put(material, Map.copyOf(shares));
        });
        return Map.copyOf(normalized);
    }

    public com.spaceconquest.engine.economy.HouseholdDemandPolicy.Needs householdTarget(
            com.spaceconquest.engine.economy.HouseholdDemandPolicy.Needs replacement) {
        return new com.spaceconquest.engine.economy.HouseholdDemandPolicy.Needs(
                replacement.consumerKg() * householdProductionFractions.getOrDefault("consumer_goods", 1.0),
                replacement.luxuryKg() * householdProductionFractions.getOrDefault("luxury_goods", 1.0));
    }

    boolean replacesExistingFacility(String applicationId) {
        return replaceApplications.contains(applicationId) || roots.containsKey(applicationId);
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

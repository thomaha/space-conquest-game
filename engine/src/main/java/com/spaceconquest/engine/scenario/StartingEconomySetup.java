package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameStartScenario;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

/** Data-owned starting facility lineups and corporate groups. */
public record StartingEconomySetup(List<Facility> facilities,
                                   Map<GameStartScenario, List<Facility>> scenarioFacilities,
                                   Map<GameStartScenario, List<String>> scenarioStartingTechnologies,
                                   Map<GameStartScenario, Map<String, Integer>> scenarioStartingGenerations,
                                   List<CorporationGroup> corporationGroups,
                                   List<HouseholdAssembly> householdAssemblies,
                                   Map<String, String> workforceOutputMaterials,
                                   Map<String, List<String>> workforceSupplierPriority,
                                   Map<GameStartScenario, Map<String, List<String>>> scenarioWorkforceSupplierPriority,
                                   List<String> excludedBasicDemandMaterials,
                                   double tierThroughputMultiplier,
                                   Map<GameStartScenario, Double> scenarioThroughputMultiplier,
                                   double workforceSafetyMargin,
                                   Map<GameStartScenario, Integer> scenarioTiers,
                                   double householdCreditsPerPerson, double empireTreasuryCreditsPerPerson,
                                   int householdLiquidityReserveDays,
                                   double corporateCreditsPerPerson, double minimumCorporateCapital,
                                   int maximumSupplierDepth, int maximumWorkersPerFacility,
                                   int initialMarketDays, int liveChainReserveDays, List<String> liveChainMaterials,
                                   Map<String, Integer> materialReserveDays,
                                   List<String> householdIntermediateMaterials, double industrialStockMinimumKg,
                                   double hubTransactionTariff, double hubMinimumStorageKg, double hubStorageCapacityMultiplier,
                                   double fallbackFoodKgPerPerson, double powerReserveFactor,
                                   String supplementalPowerApplication, String supplementalPowerFacilityIdSuffix,
                                   String fallbackFoodMaterial, int intermediateReserveDays,
                                   String householdConsumerGoodsMaterial, String householdLuxuryGoodsMaterial,
                                   String publicOwnerRole, String facilityIdPrefix, String corporationIdPrefix,
                                   String hiveSocietyMarker, String openingHouseholdOwnerId,
                                   List<String> hiveExcludedApplications) {
    public StartingEconomySetup {
        facilities = List.copyOf(facilities);
        scenarioFacilities = scenarioFacilities.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> List.copyOf(e.getValue())));
        scenarioStartingTechnologies = scenarioStartingTechnologies.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> List.copyOf(e.getValue())));
        scenarioStartingGenerations = scenarioStartingGenerations == null ? Map.of()
                : scenarioStartingGenerations.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                        Map.Entry::getKey, entry -> Map.copyOf(entry.getValue())));
        corporationGroups = List.copyOf(corporationGroups);
        householdAssemblies = List.copyOf(householdAssemblies);
        workforceOutputMaterials = Map.copyOf(workforceOutputMaterials);
        workforceSupplierPriority = workforceSupplierPriority.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> List.copyOf(e.getValue())));
        scenarioWorkforceSupplierPriority = scenarioWorkforceSupplierPriority == null ? Map.of()
                : scenarioWorkforceSupplierPriority.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                        Map.Entry::getKey, e -> e.getValue().entrySet().stream().collect(
                                java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> List.copyOf(entry.getValue())))));
        excludedBasicDemandMaterials = List.copyOf(excludedBasicDemandMaterials);
        scenarioThroughputMultiplier = Map.copyOf(scenarioThroughputMultiplier);
        scenarioTiers = Map.copyOf(scenarioTiers);
        liveChainMaterials = List.copyOf(liveChainMaterials);
        materialReserveDays = materialReserveDays == null ? Map.of() : Map.copyOf(materialReserveDays);
        householdIntermediateMaterials = List.copyOf(householdIntermediateMaterials);
        hiveExcludedApplications = List.copyOf(hiveExcludedApplications);
        if (!Double.isFinite(tierThroughputMultiplier) || tierThroughputMultiplier <= 0
                || !Double.isFinite(workforceSafetyMargin) || workforceSafetyMargin < 1
                || !scenarioStartingTechnologies.keySet().containsAll(java.util.Arrays.asList(GameStartScenario.values()))
                || scenarioStartingTechnologies.values().stream().flatMap(List::stream)
                .anyMatch(technology -> technology == null || technology.isBlank())
                || !scenarioTiers.keySet().containsAll(java.util.Arrays.asList(GameStartScenario.values()))
                || scenarioTiers.values().stream().anyMatch(tier -> tier < 1)
                || householdCreditsPerPerson < 0 || empireTreasuryCreditsPerPerson < 0
                || householdLiquidityReserveDays < 1
                || corporateCreditsPerPerson < 0 || minimumCorporateCapital < 0
                || maximumSupplierDepth < 1 || maximumWorkersPerFacility < 1
                || initialMarketDays < 1 || liveChainReserveDays < 1 || industrialStockMinimumKg < 0
                || materialReserveDays.values().stream().anyMatch(days -> days < 1)
                || hubTransactionTariff < 0 || hubMinimumStorageKg < 0 || hubStorageCapacityMultiplier < 1
                || fallbackFoodKgPerPerson < 0 || !Double.isFinite(powerReserveFactor) || powerReserveFactor < 1
                || supplementalPowerApplication == null || supplementalPowerApplication.isBlank()
                || supplementalPowerFacilityIdSuffix == null || supplementalPowerFacilityIdSuffix.isBlank()
                || fallbackFoodMaterial == null || fallbackFoodMaterial.isBlank() || intermediateReserveDays < 1
                || householdConsumerGoodsMaterial == null || householdConsumerGoodsMaterial.isBlank()
                || householdLuxuryGoodsMaterial == null || householdLuxuryGoodsMaterial.isBlank()
                || publicOwnerRole == null || publicOwnerRole.isBlank() || facilityIdPrefix == null || facilityIdPrefix.isBlank()
                || corporationIdPrefix == null || corporationIdPrefix.isBlank() || hiveSocietyMarker == null || hiveSocietyMarker.isBlank()
                || openingHouseholdOwnerId == null || openingHouseholdOwnerId.isBlank())
            throw new IllegalArgumentException("Invalid starting workforce configuration");
    }

    public record Facility(String id, String application, String ownerRole, String ownership,
                           Integer workers, String job, int workerDivisor, String profession) {
        public Facility {
            workerDivisor = workerDivisor == 0 ? 1 : workerDivisor;
            if (id == null || id.isBlank() || application == null || application.isBlank()
                    || ownerRole == null || ownerRole.isBlank() || ownership == null || ownership.isBlank()
                    || (workers == null) == (job == null) || workers != null && workers < 0
                    || job != null && job.isBlank() || workerDivisor < 1 || profession == null || profession.isBlank())
                throw new IllegalArgumentException("Invalid starting facility definition: " + id);
        }

        int workerCount(Map<String, Integer> jobs) {
            return workers != null ? workers : Math.floorDiv(jobs.getOrDefault(job, 0), workerDivisor);
        }
    }

    public record CorporationGroup(String role, String orientation) {
        public CorporationGroup {
            if (role == null || role.isBlank() || orientation == null || orientation.isBlank())
                throw new IllegalArgumentException("Invalid starting corporation group");
        }
    }

    public record HouseholdAssembly(String application, String outputMaterial, String needsField) {}

    public List<Facility> facilitiesFor(GameStartScenario scenario) {
        return java.util.stream.Stream.concat(facilities.stream(), scenarioFacilities.getOrDefault(scenario, List.of()).stream()).toList();
    }

    public List<String> startingTechnologies(GameStartScenario scenario) {
        return StartingResearchKnowledge.expandDiscoveries(scenarioStartingTechnologies.getOrDefault(scenario, List.of()));
    }

    public double throughput(GameStartScenario scenario, int tier) {
        return Math.pow(tierThroughputMultiplier, tier - 1)
                * scenarioThroughputMultiplier.getOrDefault(scenario, 1.0);
    }

    public int tier(GameStartScenario scenario) { return scenarioTiers.get(scenario); }

    public List<String> supplierPriority(GameStartScenario scenario, String material) {
        return scenarioWorkforceSupplierPriority.getOrDefault(scenario, Map.of())
                .getOrDefault(material, workforceSupplierPriority.getOrDefault(material, List.of()));
    }

    public static StartingEconomySetup load() { return Loaded.SETUP; }
    private static final class Loaded {
        static final StartingEconomySetup SETUP = read();
        private static StartingEconomySetup read() {
            try (var input = StartingEconomySetup.class.getResourceAsStream("/starting_economy.json")) {
                if (input == null) throw new IOException("Missing starting economy definitions");
                return new ObjectMapper().readValue(input, new TypeReference<>() {});
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}

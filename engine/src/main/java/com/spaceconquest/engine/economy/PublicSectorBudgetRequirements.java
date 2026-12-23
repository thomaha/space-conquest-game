package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Profession;
import com.spaceconquest.engine.GameState;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Daily full-coverage costs derived from modeled public staffing and service obligations. */
public record PublicSectorBudgetRequirements(double education, double lawAndOrder,
                                             double healthServices, double welfare, double publicServices, double infrastructure,
                                             double planetaryMilitias) {
    private static final PublicSectorStaffingPolicy STAFFING = PublicSectorStaffingPolicy.load();
    private static final HealthWorkforcePolicy HEALTH = HealthWorkforcePolicy.load();
    private static final ServiceCategoryPolicy SERVICE_CATEGORIES = ServiceCategoryPolicy.load();
    private static final PublicSectorServicePolicy SERVICE_SUPPORT = PublicSectorServicePolicy.load();

    public static PublicSectorBudgetRequirements forPopulation(long residents) {
        return forPopulation(residents, ServiceSectorPolicy.load().householdServiceRequirementShare());
    }

    public static PublicSectorBudgetRequirements forPopulation(long residents, double householdServiceShare) {
        return forPopulation(residents, householdServiceShare, PlanetaryTransportPolicy.publicTransportShare());
    }

    public static PublicSectorBudgetRequirements forPopulation(long residents, double householdServiceShare,
                                                               double publicTransportShare) {
        return forPopulation(residents, householdServiceShare, publicTransportShare,
                PlanetaryTransportPolicy.referenceBiofuelShare());
    }

    public static PublicSectorBudgetRequirements forPopulation(long residents, double householdServiceShare,
            double publicTransportShare, double transportBiofuelShare) {
        double people = Math.max(0, residents);
        Map<String, Double> serviceSupport = serviceSupportRequirements(residents);
        double education = payroll(people, WorkforceSkillPolicy.teacherTargetPerResident(), "teacher")
                + payroll(people, WorkforceSkillPolicy.scientistTargetPerResident(), "scientist")
                + serviceSupport.get("education");
        double law = payroll(people, STAFFING.policePerResident(), "police")
                + serviceSupport.get("law");
        double health = payroll(people, HEALTH.requiredWorkersPerResident(), "medical_worker")
                + serviceSupport.get("health");
        double publicServices = payroll(people, STAFFING.bureaucratsPerResident(), "bureaucrat")
                + serviceSupport.get("services")
                + residentPublicServiceRequirement(null, "", residents, householdServiceShare);
        double infrastructure = payroll(people, STAFFING.engineersPerResident(), "engineer")
                + payroll(people, STAFFING.techniciansPerResident(), "technician")
                + serviceSupport.get("infrastructure")
                + people * PlanetaryTransportPolicy.publicTransportCostPerResidentDay(null, List.of(),
                publicTransportShare, transportBiofuelShare);
        double militia = payroll(people, STAFFING.soldiersPerResident(), "soldier")
                + serviceSupport.get("militia");
        return new PublicSectorBudgetRequirements(education, law, health, 0, publicServices, infrastructure, militia);
    }

    /** Full-target daily service-sector support cost included in each operating sector's requirement. */
    public static Map<String, Double> serviceSupportRequirements(long residents) {
        double people = Math.max(0, residents);
        double educationWorkers = people * (WorkforceSkillPolicy.teacherTargetPerResident()
                + WorkforceSkillPolicy.scientistTargetPerResident());
        double infrastructureWorkers = people * (STAFFING.engineersPerResident()
                + STAFFING.techniciansPerResident());
        double bureaucratWorkers = people * STAFFING.bureaucratsPerResident();
        return Map.of(
                "education", SERVICE_SUPPORT.dailyCostCredits("education", educationWorkers),
                "law", SERVICE_SUPPORT.dailyCostCredits("law", people * STAFFING.policePerResident()),
                "health", SERVICE_SUPPORT.dailyCostCredits("health", people * HEALTH.requiredWorkersPerResident()),
                "welfare", SERVICE_SUPPORT.dailyCostCredits("welfare", 0),
                "services", SERVICE_SUPPORT.dailyCostCredits("services", bureaucratWorkers),
                "infrastructure", SERVICE_SUPPORT.dailyCostCredits("infrastructure", infrastructureWorkers),
                "militia", SERVICE_SUPPORT.dailyCostCredits("militia", people * STAFFING.soldiersPerResident()));
    }

    /** Full daily requirements including modeled infrastructure upkeep and material replacement. */
    public static PublicSectorBudgetRequirements forSystem(GameState state, String systemId, String empireId,
                                                            long residents, double householdServiceShare) {
        double share = state.systemEconomies().stream().filter(economy -> economy.systemId().equals(systemId))
                .mapToDouble(SystemEconomy::publicTransportShare)
                .findFirst().orElse(PlanetaryTransportPolicy.publicTransportShare());
        return forSystem(state, systemId, empireId, residents, householdServiceShare, share);
    }

    public static PublicSectorBudgetRequirements forSystem(GameState state, String systemId, String empireId,
            long residents, double householdServiceShare, double publicTransportShare) {
        double biofuelShare = state.systemEconomies().stream().filter(value -> value.systemId().equals(systemId))
                .mapToDouble(SystemEconomy::transportBiofuelShare).findFirst()
                .orElse(PlanetaryTransportPolicy.referenceBiofuelShare());
        return forSystem(state, systemId, empireId, residents, householdServiceShare, publicTransportShare,
                biofuelShare);
    }

    public static PublicSectorBudgetRequirements forSystem(GameState state, String systemId, String empireId,
            long residents, double householdServiceShare, double publicTransportShare, double transportBiofuelShare) {
        Set<String> surfaceBodies = PlanetaryTransportPolicy.planetarySurfaceBodyIds(state.solarSystems(), systemId);
        long surfaceResidents = PlanetaryTransportPolicy.planetarySurfacePopulation(state, systemId);
        var base = forPopulation(residents, householdServiceShare, 0.0, transportBiofuelShare);
        double infrastructure = base.infrastructure();
        infrastructure += surfaceResidents * PlanetaryTransportPolicy.publicTransportCostPerResidentDay(null,
                List.of(), publicTransportShare, transportBiofuelShare);
        double education = base.education(), law = base.lawAndOrder(), health = base.healthServices();
        double publicServices = base.publicServices() - residentPublicServiceRequirement(null, "", residents,
                householdServiceShare);
        double militia = base.planetaryMilitias();
        double welfare = state.householdAccounts().stream()
                .filter(account -> systemId.equals(account.systemId()) && empireId.equals(account.empireId()))
                .mapToDouble(account -> Math.max(0, account.welfareClaimCredits())).sum();
        for (String body : bodies(state, systemId)) {
            long bodyPopulation = population(state, body, systemId);
            if (bodyPopulation <= 0) continue;
            publicServices += residentPublicServiceRequirement(state, body, bodyPopulation,
                    householdServiceShare);
            var sheet = state.planetaryBalanceSheets().stream().filter(value -> body.equals(value.planetId())
                    && systemId.equals(value.systemId()) && empireId.equals(value.empireId())).findFirst().orElse(null);
            var assets = sheet == null ? Map.<String, Map<String, Double>>of()
                    : MunicipalAssetReplacementDemand.bySector(sheet.municipalMaterials().sectorAssets(), state.turn());
            double localTransportAdjustment = surfaceBodies.contains(body)
                    ? bodyPopulation * (PlanetaryTransportPolicy.publicTransportCostPerResidentDay(body,
                    state.commercialHubs(), publicTransportShare, transportBiofuelShare)
                    - PlanetaryTransportPolicy.publicTransportCostPerResidentDay(null, List.of(),
                    publicTransportShare, transportBiofuelShare)) : 0.0;
            infrastructure += infrastructureUpkeep(state, body) + MunicipalAssetReplacementDemand.budgetCost(
                    assets.getOrDefault("infrastructure", Map.of()))
                    + localTransportAdjustment;
            education += MunicipalAssetReplacementDemand.budgetCost(assets.getOrDefault("education", Map.of()));
            law += MunicipalAssetReplacementDemand.budgetCost(assets.getOrDefault("law", Map.of()));
            health += MunicipalAssetReplacementDemand.budgetCost(assets.getOrDefault("health", Map.of()));
            militia += MunicipalAssetReplacementDemand.budgetCost(assets.getOrDefault("militia", Map.of()));
        }
        return new PublicSectorBudgetRequirements(education, law, health, welfare, publicServices, infrastructure, militia);
    }

    private static double infrastructureUpkeep(GameState state, String bodyId) {
        return 50.0 + state.powerGrids().stream().filter(grid -> bodyId.equalsIgnoreCase(grid.entityId()))
                .mapToDouble(grid -> grid.batteryCapacityKwh() * 0.01).findFirst().orElse(0.0);
    }

    public static double nonPayrollDeliveryNeed(GameState state, String bodyId, String systemId,
                                                String empireId, long bodyPopulation, SystemEconomy economy) {
        if (economy == null || bodyPopulation <= 0) return 0;
        double need = residentPublicServiceRequirement(state, bodyId, bodyPopulation,
                economy.householdServiceRequirementShare()) * economy.publicServicesAllocation();
        need += publicSectorServiceSupportNeed(state, bodyId, systemId, empireId, economy);
        if (PlanetaryTransportPolicy.planetarySurfaceBodyIds(state.solarSystems(), systemId).contains(bodyId))
            need += PlanetaryTransportPolicy.publicTransportCostPerResidentDay(bodyId, state.commercialHubs(),
                    economy.publicTransportShare(), economy.transportBiofuelShare())
                    * economy.infrastructureAllocation();
        var sheet = state.planetaryBalanceSheets().stream().filter(value -> bodyId.equals(value.planetId())
                && systemId.equals(value.systemId()) && empireId.equals(value.empireId())).findFirst().orElse(null);
        if (sheet == null) return need;
        for (var entry : MunicipalAssetReplacementDemand.bySector(sheet.municipalMaterials().sectorAssets(), state.turn()).entrySet()) {
            double allocation = switch (entry.getKey()) {
                case "education" -> economy.educationAllocation();
                case "law" -> economy.lawAndOrderAllocation();
                case "health" -> economy.healthAndWelfareAllocation();
                case "services" -> economy.publicServicesAllocation();
                case "infrastructure" -> economy.infrastructureAllocation();
                case "militia" -> economy.planetaryMilitiasAllocation();
                default -> 0.0;
            };
            need += MunicipalAssetReplacementDemand.budgetCost(entry.getValue()) * allocation;
        }
        return need;
    }

    public static double publicSectorServiceSupportNeed(GameState state, String bodyId, String systemId,
                                                        String empireId, SystemEconomy economy) {
        Map<String, Long> workers = new java.util.HashMap<>();
        for (var account : state.householdAccounts()) {
            if (!bodyId.equals(account.bodyId()) || !systemId.equals(account.systemId())
                    || !empireId.equals(account.empireId())) continue;
            long publicWorkers = account.employment().publicWorkers();
            String sector = SERVICE_SUPPORT.sectorForProfession(account.professionId());
            if (sector != null && publicWorkers > 0) workers.merge(sector, publicWorkers, Long::sum);
        }
        double need = 0.0;
        for (String sector : List.of("education", "law", "health", "services", "infrastructure", "militia")) {
            need += SERVICE_SUPPORT.dailyCostCredits(sector, workers.getOrDefault(sector, 0L))
                    * economy.allocationForSector(sector);
        }
        return need;
    }

    /** Public share of resident-facing service costs using each body's actual household strata. */
    public static double residentPublicServiceRequirement(GameState state, String bodyId, long residents,
                                                          double householdServiceShare) {
        return residentServiceRequirementCredits(state, bodyId, residents)
                * (1.0 - Math.clamp(householdServiceShare, 0.0, 1.0));
    }

    public static double residentServiceRequirementCredits(GameState state, String bodyId, long residents) {
        return residentServiceCost(state, bodyId, residents, false);
    }

    public static double residentServiceInputCostCredits(GameState state, String bodyId, long residents) {
        return residentServiceCost(state, bodyId, residents, true);
    }

    private static double residentServiceCost(GameState state, String bodyId, long residents, boolean inputOnly) {
        if (residents <= 0) return 0.0;
        var counts = new java.util.HashMap<String, Long>();
        if (state != null) {
            var householdPolicy = HouseholdDemandPolicy.load();
            state.householdAccounts().stream().filter(account -> bodyId.equals(account.bodyId()))
                    .forEach(account -> counts.merge(account.incomeStratum(),
                            account.headcount(), Long::sum));
        }
        long counted = counts.values().stream().mapToLong(Long::longValue).sum();
        if (counted > residents) {
            double scale = (double) residents / counted;
            counts.replaceAll((stratum, count) -> (long) Math.floor(count * scale));
            counted = counts.values().stream().mapToLong(Long::longValue).sum();
        }
        counts.merge("basic", Math.max(0, residents - counted), Long::sum);
        double fullRequirement = counts.entrySet().stream().mapToDouble(entry ->
                inputOnly
                        ? SERVICE_CATEGORIES.operatingInputCostCredits(
                                SERVICE_CATEGORIES.residentDemand(entry.getValue(), entry.getKey()))
                        : SERVICE_CATEGORIES.residentRequirementCredits(entry.getValue(), entry.getKey())).sum();
        return fullRequirement;
    }

    private static long population(GameState state, String bodyId, String systemId) {
        for (var system : state.solarSystems()) if (systemId.equals(system.id())) {
            for (var planet : system.planets()) {
                if (bodyId.equals(planet.id())) return count(planet.populations());
                for (var moon : planet.moons()) if (bodyId.equals(moon.id())) return count(moon.populations());
            }
            for (var belt : system.asteroidBelts()) if (bodyId.equals(belt.id())) return count(belt.populations());
        }
        return state.orbitalStations().stream().filter(station -> bodyId.equals(station.id())
                && systemId.equals(station.systemId())).mapToLong(station -> count(station.populations())).findFirst().orElse(0);
    }

    private static java.util.Set<String> bodies(GameState state, String systemId) {
        var bodies = new java.util.TreeSet<String>();
        for (var system : state.solarSystems()) if (systemId.equals(system.id())) {
            for (var planet : system.planets()) {
                bodies.add(planet.id());
                planet.moons().forEach(moon -> bodies.add(moon.id()));
            }
            system.asteroidBelts().forEach(belt -> bodies.add(belt.id()));
        }
        state.orbitalStations().stream().filter(station -> systemId.equals(station.systemId()))
                .forEach(station -> bodies.add(station.id()));
        return bodies;
    }

    private static long count(java.util.List<com.spaceconquest.engine.Population> populations) {
        return populations == null ? 0 : populations.stream().mapToLong(com.spaceconquest.engine.Population::totalCount).sum();
    }

    public double total() {
        return education + lawAndOrder + healthServices + welfare + publicServices + infrastructure + planetaryMilitias;
    }

    public double fundedTotal(SystemEconomy economy) {
        return education * economy.educationAllocation()
                + lawAndOrder * economy.lawAndOrderAllocation()
                + healthServices * economy.healthAndWelfareAllocation()
                + welfare * economy.welfareAllocation()
                + publicServices * economy.publicServicesAllocation()
                + infrastructure * economy.infrastructureAllocation()
                + planetaryMilitias * economy.planetaryMilitiasAllocation();
    }

    private static double payroll(double residents, double workersPerResident, String profession) {
        return residents * workersPerResident * Profession.getBaseWageForProfession(profession);
    }
}

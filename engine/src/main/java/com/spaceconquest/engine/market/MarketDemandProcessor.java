package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.technology.ApplicationProduction;
import com.spaceconquest.engine.industry.FacilityManufacturingCapacity;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.PowerPlantCatalog;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.PropulsionCatalog;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipCargoAvailability;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.economy.HouseholdAccount;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Refreshes local desired demand from current residents and staffed production capacity. */
public class MarketDemandProcessor {
    private record Residents(List<Population> populations, String atmosphere, boolean hive, boolean orbital,
                             boolean planetarySurface) {}
    private record MarketWorldIndex(Map<String, String> systemsByBody, Map<String, Set<String>> bodiesBySystem,
                                    Map<String, FleetLocation.Site> hubSitesByEntity,
                                    Map<String, Residents> residentsByBody) {}
    private record ManagedGoodsCache(List<Race> races, Set<String> goods) {}
    private record FacilityMarketDemand(Map<String, Double> inputsKgPerDay,
                                        Set<String> primaryOutputs) {}

    private final PopulationProcessor populationProcessor = new PopulationProcessor();
    private volatile ManagedGoodsCache managedGoodsCache;

    public List<CommercialHub> refresh(GameState state, List<Race> races) {
        return refresh(state, races, true);
    }

    /** Refreshes opening use without adding demand to refill market stockpiles. */
    public List<CommercialHub> refreshOpeningUse(GameState state, List<Race> races) {
        return refresh(state, races, false);
    }

    private List<CommercialHub> refresh(GameState state, List<Race> races, boolean includeStockpileRefill) {
        Map<String, OrbitalStation> stationsById = stationIndex(state.orbitalStations());
        Map<String, List<OrbitalStation>> stationsBySystem = stationsBySystem(state.orbitalStations());
        Map<String, Empire> ownersBySystem = ownersBySystem(state.empires());
        MarketWorldIndex world = marketWorldIndex(state, stationsBySystem, ownersBySystem);
        Map<String, String> systemsByBody = world.systemsByBody();
        Map<String, Set<String>> bodiesBySystem = world.bodiesBySystem();
        Map<String, FleetLocation.Site> hubSitesByEntity = world.hubSitesByEntity();
        Map<FleetLocation.Site, List<Fleet>> fleetsBySite = fleetsBySite(state.fleets());
        Map<String, ShipDesign> designsById = new HashMap<>();
        state.shipDesigns().forEach(design -> designsById.putIfAbsent(design.id(), design));
        Map<String, Race> raceById = new HashMap<>();
        for (Race race : races) raceById.put(race.id(), race);
        Map<String, Residents> residents = world.residentsByBody();
        Map<String, List<HouseholdAccount>> householdAccountsByBody = householdAccountsByBody(state.householdAccounts());
        Set<String> managedGoods = managedGoods(races);
        Map<String, IndustrialFacility> facilitiesById = facilitiesById(state.industrialFacilities());
        var openingPopulationCounts = new HashMap<String, Long>();
        residents.forEach((bodyId, population) -> openingPopulationCounts.put(bodyId,
                population.populations().stream().mapToLong(Population::totalCount).sum()));
        Set<String> hubEntities = state.commercialHubs().stream().map(CommercialHub::entityId)
                .collect(java.util.stream.Collectors.toSet());
        Map<String, Map<String, Double>> constructionDemand = constructionDemand(state, facilitiesById,
                systemsByBody, bodiesBySystem, stationsBySystem, hubEntities);
        Map<String, Map<String, Double>> surveyDemand =
                com.spaceconquest.engine.industry.SurveyOperations.suppliesDemandByBody(state);
        var hubs = ensureIndustrialSiteHubs(state, stationsById.keySet(), systemsByBody);
        var facilitiesByHub = MarketFacilityIndex.byHub(state, hubs);
        var openingOutputDemandByBody = OpeningIndustryMarketDemand.byBody(state, openingPopulationCounts);
        var developmentRequestsByHub = com.spaceconquest.engine.logistics.SupplyDevelopmentDemand
                .requestsByHub(state, systemsByBody);
        long marketTimingStart = MarketPerformanceDiagnostics.start();
        var result = MarketWorkPool.invoke(() -> {
        var work = hubs.size() >= 4 ? hubs.parallelStream() : hubs.stream();
        return work.map(hub -> {
            Map<String, Double> demand = new HashMap<>();
            Residents local = residents.get(hub.entityId());
            long householdTimingStart = MarketPerformanceDiagnostics.start();
            Map<String, Double> householdDemand = new HashMap<>();
            var localHouseholdAccounts = householdAccountsByBody.getOrDefault(hub.entityId(), List.of());
            if (local != null && !local.hive()) {
                var foodPolicy = com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load();
                Map<String, Double> preferredFoodDemand = foodPolicy.residentFood(hub.entityId(),
                        local.populations(), localHouseholdAccounts, raceById);
                Map<String, Double> pantryFoodOffset = householdPantryFoodOffset(localHouseholdAccounts,
                        raceById, local, foodPolicy);
                double availablePreferredFoodShare = availablePreferredFoodShare(hub, preferredFoodDemand,
                        pantryFoodOffset);
                for (Population population : local.populations()) {
                    Race race = raceById.get(population.raceId());
                    Map<String, Double> basics = new HashMap<>(race == null
                            ? com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load()
                                    .stapleFoodRequirement(population.totalCount())
                            : populationProcessor.calculateDailyMarketRequirements(
                                    population.totalCount(), race, local.atmosphere(), local.orbital()));
                    if (race != null) {
                        String stapleId = foodPolicy.subsistenceFood().materialId();
                        double offset = 0;
                        long coveredPeople = 0;
                        for (var account : localHouseholdAccounts) {
                            if (!account.raceId().equals(population.raceId())) continue;
                            offset += foodPolicy.expectedStapleDemandOffsetForStratum(account.incomeStratum(),
                                    account.headcount(), basics);
                            coveredPeople += account.headcount();
                        }
                        long unassignedPeople = Math.max(0, population.totalCount() - coveredPeople);
                        offset += foodPolicy.expectedStapleDemandOffset("laborer", unassignedPeople, basics);
                        double stapleOffset = offset * availablePreferredFoodShare;
                        basics.computeIfPresent(stapleId, (id, kg) -> Math.max(0, kg - stapleOffset));
                    }
                    basics.forEach((resource, kg) -> householdDemand.merge(resource, kg, Double::sum));
                }
                com.spaceconquest.engine.economy.HouseholdDemandPolicy.load()
                        .residents(hub.entityId(), "", local.populations(), localHouseholdAccounts).materialsKg()
                        .forEach((resource, kg) -> householdDemand.merge(resource, kg, Double::sum));
                preferredFoodDemand.forEach((resource, kg) -> householdDemand.merge(resource, kg, Double::sum));
                pantryFoodOffset.forEach((resource, kg) -> householdDemand.computeIfPresent(resource,
                        (id, demandKg) -> Math.max(0, demandKg - kg)));
            }
            var priceResponse = MarketDemandPriceResponsePolicy.current();
            householdDemand.replaceAll((resource, requestedKg) ->
                    priceResponse.adjustedDemand(resource, requestedKg, hub));
            householdDemand.forEach((resource, kg) -> demand.merge(resource, kg, Double::sum));
            if (local != null && !local.hive()) {
                long residentsOnBody = local.populations().stream().mapToLong(Population::totalCount).sum();
                residentServiceOperatingInputDemand(state, hub.entityId(), residentsOnBody).forEach((resource, kg) ->
                        demand.merge(resource, kg, Double::sum));
                if (local.planetarySurface())
                    com.spaceconquest.engine.economy.PlanetaryTransportPolicy.dailyFuelDemandKg(residentsOnBody,
                            com.spaceconquest.engine.economy.PlanetaryTransportPolicy.biofuelShare(state, hub.entityId()))
                            .forEach((resource, kg) -> demand.merge(resource, kg, Double::sum));
            }
            MarketPerformanceDiagnostics.finish("household_demand_by_hub",
                    local == null ? 0 : local.populations().size(), householdTimingStart);
            long facilityTimingStart = MarketPerformanceDiagnostics.start();
            OrbitalStation station = stationsById.get(hub.entityId());
            orbitalRecoveryDemand(station, demand);
            if (station != null) {
                com.spaceconquest.engine.macrostructure.OrbitalStationMaintenance.dailyMaterialRequirements(station)
                        .forEach((material, kg) -> demand.merge(material, kg, Double::sum));
                com.spaceconquest.engine.macrostructure.OrbitalReactorFuelResupply
                        .dailyFuelDemand(station).forEach((fuelId, dailyKg) -> {
                            double targetKg = Math.min(station.fuelStorageCapacityKg(), dailyKg * 30.0);
                            double reserveNeedKg = Math.max(0.0, targetKg
                                    - station.storedFuelKg().getOrDefault(fuelId, 0.0)) / 30.0;
                            demand.merge(fuelId, dailyKg + reserveNeedKg, Double::sum);
                        });
            }
            com.spaceconquest.engine.economy.MunicipalAssetReplacementDemand.plannedDailyUse(state, hub.entityId())
                    .forEach((material, kg) -> demand.merge(material, kg, Double::sum));
            for (var battery : state.auxiliaryForces().batteries()) {
                if (!hub.entityId().equals(battery.battery().planetId())
                        || !com.spaceconquest.engine.combat.BatteryMaintenance.accessible(
                        state, battery.ownerEntityId(), battery.battery())) continue;
                com.spaceconquest.engine.combat.BatteryMaintenance.dailyMaterialRequirements(battery.battery())
                        .forEach((material, kg) -> demand.merge(material, kg, Double::sum));
            }
            var localFacilities = facilitiesByHub.getOrDefault(hub.id(), List.of());
            var facilityWork = localFacilities.size() >= 4
                    ? localFacilities.parallelStream() : localFacilities.stream();
            var facilityDemands = facilityWork.map(facility -> facilityDemand(state, facility, hub)).toList();
            var locallyProducedMaterials = new java.util.HashSet<String>();
            for (FacilityMarketDemand facilityDemand : facilityDemands) {
                facilityDemand.inputsKgPerDay().forEach((resource, kg) -> demand.merge(resource, kg, Double::sum));
                locallyProducedMaterials.addAll(facilityDemand.primaryOutputs());
            }
            MarketPerformanceDiagnostics.finish("facility_demand_by_hub",
                    localFacilities.size(), facilityTimingStart);
            long otherDemandTimingStart = MarketPerformanceDiagnostics.start();
            constructionDemand.getOrDefault(hub.entityId(), Map.of()).forEach((resource, kg) ->
                    demand.merge(resource, kg, Double::sum));
            surveyDemand.getOrDefault(hub.entityId(), Map.of())
                    .forEach((resource, kg) -> demand.merge(resource, kg, Double::sum));
            shipFuelDemand(state, hub, demand, designsById, fleetsBySite, hubSitesByEntity);
            developmentRequestsByHub.getOrDefault(hub.id(), Map.of())
                    .forEach((id, kg) -> demand.merge(id, kg, Double::sum));
            MarketPerformanceDiagnostics.finish("other_demand_by_hub", 1, otherDemandTimingStart);
            long orderTimingStart = MarketPerformanceDiagnostics.start();
            var orders = new MarketOrderUpdates(hub.activeOrders());
            var totalUseDemand = new HashMap<>(OpeningIndustryMarketDemand.withBenchmarkFloor(demand,
                    openingOutputDemandByBody.getOrDefault(hub.entityId(), Map.of())));
            if (local != null && !local.hive()) includeDurableWithdrawals(totalUseDemand, hub, state.turn());
            var orderDemand = new HashMap<>(MarketGradeDemandPolicy.routeToLocalProductionGrades(
                    totalUseDemand, locallyProducedMaterials, com.spaceconquest.engine.industry.MaterialGradePolicy.catalog()));
            if (includeStockpileRefill) addStockpileDemand(state, hub, orderDemand, locallyProducedMaterials);
            Set<String> stockpileGoods = MarketStockpilePolicy.baseTargetsKg().keySet();
            for (String resource : managedGoods) updateDemandOrder(orders, orderDemand, resource);
            for (String resource : stockpileGoods)
                if (!managedGoods.contains(resource)) updateDemandOrder(orders, orderDemand, resource);
            for (String resource : hub.stockTargets().keySet())
                if (!managedGoods.contains(resource) && !stockpileGoods.contains(resource))
                    updateDemandOrder(orders, orderDemand, resource);
            for (String resource : orderDemand.keySet())
                if (!managedGoods.contains(resource) && !stockpileGoods.contains(resource)
                        && !hub.stockTargets().containsKey(resource))
                    updateDemandOrder(orders, orderDemand, resource);
            OrbitalStation cargoStation = station != null && station.marketStorageCapacityKg() > 0
                    ? station : null;
            if (cargoStation != null) cargoStation.storedCargoKg().keySet().forEach(material ->
                    com.spaceconquest.engine.logistics.OrbitalStationFreight
                            .applyMarketStock(orders, material, cargoStation));
            MarketPerformanceDiagnostics.finish("order_assembly_by_hub",
                    managedGoods.size() + stockpileGoods.size(), orderTimingStart);
            double storedWeight = cargoStation == null ? hub.currentStoredWeightKg()
                    : cargoStation.storedCargoMassKg();
            if (!orders.changed() && storedWeight == hub.currentStoredWeightKg()) return hub;
            return new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                    hub.storageCapacityKg(), storedWeight, hub.logisticsRangeUnits(),
                    orders.immutableOrders(), hub.stockTargets(), hub.stockHistory(), hub.reservedTradeFuel(),
                    hub.transactionProfitMarginRate());
        }).toList();
        });
        MarketPerformanceDiagnostics.finish("demand_by_hub", hubs.size(), marketTimingStart);
        return result;
    }

    /** Optional purchases only become known at settlement. Gross withdrawals already include
     * household, service and industrial buyers, so compare them with total use before refill. */
    static void includeDurableWithdrawals(Map<String, Double> dailyUse, CommercialHub hub, long turn) {
        for (String material : com.spaceconquest.engine.economy.HouseholdDemandPolicy.load().durables().keySet()) {
            var average = hub.stockHistory().average(material, turn);
            if (average.observedDays() > 0)
                dailyUse.merge(material, average.dailyWithdrawalKg(), Math::max);
        }
    }

    private Map<String, Double> householdPantryFoodOffset(List<HouseholdAccount> accounts,
            Map<String, Race> races, Residents local,
            com.spaceconquest.engine.economy.HouseholdNeedsPolicy foodPolicy) {
        Map<String, Double> offsets = new HashMap<>();
        for (HouseholdAccount account : accounts) {
            Race race = races.get(account.raceId());
            Map<String, Double> needs = race == null
                    ? foodPolicy.stapleFoodRequirement(account.headcount())
                    : populationProcessor.calculateDailyMarketRequirements(account.headcount(), race,
                            local.atmosphere(), local.orbital());
            Map<String, Double> dailyFood = new HashMap<>();
            String staple = foodPolicy.subsistenceFood().materialId();
            double stapleNeed = needs.getOrDefault(staple, 0.0);
            if (stapleNeed > 0) dailyFood.put(staple, stapleNeed);
            if (needs.containsKey(foodPolicy.qualityFoodEligibilityMaterial())) {
                String stratum = account.incomeStratum();
                long people = account.headcount();
                addFoodNeed(dailyFood, foodPolicy.basicFood().materialId(),
                        foodPolicy.foodKgForStratum(false, stratum, people, needs));
                addFoodNeed(dailyFood, foodPolicy.luxuryFood().materialId(),
                        foodPolicy.foodKgForStratum(true, stratum, people, needs)
                                + foodPolicy.extraExclusiveFoodKgForStratum(stratum, people, needs));
                addFoodNeed(dailyFood, foodPolicy.animalSourceFood().materialId(),
                        foodPolicy.animalSourceKgForStratum(stratum, people, needs));
            }
            account.foodPantry().stockKg().forEach((material, stockKg) -> {
                double usedToday = Math.min(stockKg, dailyFood.getOrDefault(material, 0.0));
                if (usedToday > 0) offsets.merge(material, usedToday, Double::sum);
            });
        }
        return Map.copyOf(offsets);
    }

    private void addFoodNeed(Map<String, Double> dailyFood, String material, double kg) {
        if (kg > 0) dailyFood.merge(material, kg, Double::sum);
    }

    private double availablePreferredFoodShare(CommercialHub hub, Map<String, Double> expectedFood,
                                               Map<String, Double> pantryFood) {
        double expected = expectedFood.values().stream().mapToDouble(Double::doubleValue).sum();
        if (expected <= 0) return 0;
        double available = expectedFood.entrySet().stream().mapToDouble(entry -> {
            MarketOrder order = hub.activeOrders().get(entry.getKey());
            double marketStock = order == null ? 0 : Math.max(0, order.supplyKg());
            return Math.min(entry.getValue(), marketStock + pantryFood.getOrDefault(entry.getKey(), 0.0));
        }).sum();
        return Math.clamp(available / expected, 0, 1);
    }

    private Map<String, OrbitalStation> stationIndex(List<OrbitalStation> stations) {
        Map<String, OrbitalStation> indexed = new HashMap<>();
        stations.forEach(station -> indexed.putIfAbsent(station.id(), station));
        return Map.copyOf(indexed);
    }

    private Map<String, List<HouseholdAccount>> householdAccountsByBody(List<HouseholdAccount> accounts) {
        Map<String, List<HouseholdAccount>> indexed = new HashMap<>();
        for (HouseholdAccount account : accounts)
            indexed.computeIfAbsent(account.bodyId(), ignored -> new java.util.ArrayList<>()).add(account);
        indexed.replaceAll((body, local) -> List.copyOf(local));
        return Map.copyOf(indexed);
    }

    private Map<String, List<OrbitalStation>> stationsBySystem(List<OrbitalStation> stations) {
        Map<String, List<OrbitalStation>> indexed = new HashMap<>();
        for (OrbitalStation station : stations)
            indexed.computeIfAbsent(station.systemId(), ignored -> new java.util.ArrayList<>()).add(station);
        indexed.replaceAll((system, local) -> List.copyOf(local));
        return Map.copyOf(indexed);
    }

    private List<CommercialHub> ensureIndustrialSiteHubs(GameState state, Set<String> stationIds,
                                                          Map<String, String> systemsByBody) {
        List<CommercialHub> hubs = new java.util.ArrayList<>(state.commercialHubs());
        Set<String> hubBodies = new HashSet<>();
        hubs.forEach(hub -> hubBodies.add(hub.entityId()));
        for (var system : state.solarSystems()) {
            for (var belt : system.asteroidBelts()) {
                if (belt.populations().isEmpty() || !hubBodies.add(belt.id())) continue;
                hubs.add(new CommercialHub("hub_" + belt.id(), belt.id(),
                        0.05, 500_000.0, 0.0, 10.0, Map.of()));
            }
        }
        for (IndustrialFacility facility : state.industrialFacilities()) {
            boolean stationSite = stationIds.contains(facility.planetId());
            if (stationSite || !systemsByBody.containsKey(facility.planetId())
                    || hubBodies.contains(facility.planetId()))
                continue;
            hubs.add(new CommercialHub("hub_" + facility.planetId(), facility.planetId(),
                    0.05, 500_000.0, 0.0, 10.0, Map.of()));
            hubBodies.add(facility.planetId());
        }
        return List.copyOf(hubs);
    }

    private void orbitalRecoveryDemand(OrbitalStation station, Map<String, Double> demand) {
        if (station == null || !station.isOperational()) return;
        boolean hasOnlineFarm = station.modules().stream().anyMatch(module -> module.isOnline()
                && com.spaceconquest.engine.macrostructure.StationModule.TYPE_HYDROPONIC_FOOD.equalsIgnoreCase(module.type())
                && module.cultivationFacilityCapacitySlots() > 0);
        if (!hasOnlineFarm) return;
        station.modules().stream().filter(com.spaceconquest.engine.macrostructure.StationModule::isOnline)
                .map(com.spaceconquest.engine.macrostructure.StationModule::resourceRecovery)
                .filter(java.util.Objects::nonNull).forEach(capability -> demand.merge(
                        capability.wastewaterMaterialId(), capability.wastewaterCapacityKgPerDay(), Double::sum));
    }

    private Map<String, Double> residentServiceOperatingInputDemand(GameState state, String bodyId, long residents) {
        if (residents <= 0) return Map.of();
        var policy = com.spaceconquest.engine.economy.ServiceSectorPolicy.load();
        double price = MarketProcessor.basePricePerKg(policy.operatingInputMaterialId());
        if (price <= 0.0) return Map.of();
        double inputCredits = settledServiceInputRequirement(state, bodyId, residents);
        double inputKg = inputCredits / price;
        return inputKg <= 0.0 ? Map.of() : Map.of(policy.operatingInputMaterialId(), inputKg);
    }

    private double settledServiceInputRequirement(GameState state, String bodyId, long residents) {
        var deliveryRecord = state.businessLedger().serviceDeliveryRecord(bodyId);
        if (deliveryRecord.lastSettledTurn() >= 0 && !deliveryRecord.categoryResults().isEmpty()) {
            var requiredByCategory = new HashMap<String, Double>();
            deliveryRecord.categoryResults().forEach((category, result) ->
                    requiredByCategory.put(category, result.requestedUnits()));
            return com.spaceconquest.engine.economy.ServiceCategoryPolicy.load()
                    .operatingInputCostCredits(requiredByCategory);
        }
        return com.spaceconquest.engine.economy.PublicSectorBudgetRequirements
                .residentServiceInputCostCredits(state, bodyId, residents);
    }

    private void addStockpileDemand(GameState state, CommercialHub hub, Map<String, Double> demand,
                                    Set<String> locallyProducedMaterials) {
        var targetsByLocalGrade = MarketGradeDemandPolicy.routeStockpileTargetsToLocalProductionGrades(
                MarketStockpilePolicy.baseTargetsKg(), locallyProducedMaterials,
                com.spaceconquest.engine.industry.MaterialGradePolicy.catalog());
        targetsByLocalGrade.forEach((resource, target) -> {
            if ("purified_water".equals(resource)
                    && MarketStoragePolicy.surfaceWaterOnDemand(state, hub.entityId())) return;
            if (hub.stockTargets().containsKey(resource)) return;
            MarketOrder order = hub.activeOrders().get(resource);
            double currentSupply = order == null ? 0.0 : order.supplyKg();
            double targetKg = Math.max(target, demand.getOrDefault(resource, 0.0)
                    * MarketStockpilePolicy.refillHorizonDays());
            double replenishment = Math.max(0.0, targetKg - currentSupply)
                    / MarketStockpilePolicy.refillHorizonDays();
            if (replenishment > 0.0) demand.merge(resource, replenishment, Double::sum);
        });
        hub.stockTargets().forEach((resource, target) -> {
            if ("purified_water".equals(resource)
                    && MarketStoragePolicy.surfaceWaterOnDemand(state, hub.entityId())) return;
            double requested = com.spaceconquest.engine.logistics.HubReplenishment.requestedKg(state, hub, resource, null);
            if (requested > 0) demand.merge(resource,
                    requested / MarketStockpilePolicy.refillHorizonDays(), Double::sum);
        });
    }

    private void updateDemandOrder(Map<String, MarketOrder> orders, Map<String, Double> demand,
                                   String resource) {
        MarketOrder old = orders.get(resource);
        double desired = Math.max(0.0, demand.getOrDefault(resource, 0.0));
        if (old == null && desired <= 0.0) return;
        if (old != null && Double.compare(old.demandKg(), desired) == 0) return;
        orders.put(resource, new MarketOrder(resource, old == null ? 0.0 : old.supplyKg(), desired,
                old == null ? MarketProcessor.basePricePerKg(resource) : old.pricePerKg(),
                old == null ? 0.0 : old.shortcomingScore(),
                old == null ? null : old.oreInventory()));
    }

    private FacilityMarketDemand facilityDemand(GameState state, IndustrialFacility facility, CommercialHub hub) {
        Map<String, Double> demand = new HashMap<>();
        com.spaceconquest.engine.industry.FacilityMaintenancePolicy.dailyMaterialRequirements(state, facility)
                .forEach((material, kg) -> demand.merge(material, kg, Double::sum));
        var service = com.spaceconquest.engine.logistics.InfrastructureService.find(facility.applicationId());
        if (service != null && service.capability().driveId() != null && facility.tier() > 0)
            PropulsionCatalog.drive(service.capability().driveId())
                    .propellantMaterials(service.capability().fuelStockKgPerTier() * facility.tier())
                    .forEach((material, kg) -> demand.merge(material, kg, Double::sum));
        if (service != null && service.capability().driveId() != null)
            return new FacilityMarketDemand(Map.copyOf(demand), Set.of());
        PowerPlantCatalog.Plant plant = PowerPlantCatalog.forFacility(facility);
        if (plant != null) {
            int requestedWorkers = inputDemandWorkers(state, facility);
            if (com.spaceconquest.engine.industry.PowerGenerationProcessor.researchAllows(state, facility, plant)
                    && facility.tier() > 0 && requestedWorkers > 0
                    && FacilityManufacturingCapacity.canOperate(state, facility)
                    && plant.fuelMaterialId() != null) {
                double scale = com.spaceconquest.engine.industry.GenerationCapacity.scale(facility, plant,
                        requestedWorkers);
                demand.merge(plant.fuelMaterialId(), plant.fuelKgPerTierDay() * scale, Double::sum);
            }
            return new FacilityMarketDemand(Map.copyOf(demand), Set.of());
        }
        var facilityPlan = IndustryRecipeCatalog.planForFacility(state, facility);
        IndustryRecipeCatalog.Recipe recipe = facilityPlan.recipe();
        if (recipe == null || !IndustryRecipeCatalog.isUnlocked(state, facility)
                || facility.tier() < recipe.minTier()
                || !FacilityManufacturingCapacity.canOperate(state, facility))
            return new FacilityMarketDemand(Map.copyOf(demand), Set.of());
        int requestedWorkers = inputDemandWorkers(state, facility);
        double batches;
        if (com.spaceconquest.engine.industry.ProductionWork.definition(facility.applicationId()) != null)
            batches = com.spaceconquest.engine.industry.ProductionWork.quote(state, facility,
                    requestedWorkers, facilityPlan).batchesPerDay();
        else batches = com.spaceconquest.engine.industry.ProductionWork.legacyBatchesPerDay(
                state, facility, recipe, requestedWorkers);
        double requestedBatches = Math.min(batches,
                com.spaceconquest.engine.industry.FactoryOutputStorage.maximumBatches(state, facility, recipe));
        final double demandBackedBatches = Math.min(requestedBatches,
                com.spaceconquest.engine.industry.FactoryStaffing.replenishmentBatches(state, facility, recipe, hub));
        recipe.inputsKg().forEach((resource, kg) ->
                demand.merge(resource, demandBackedBatches * kg, Double::sum));
        // Route material demand to any locally installed output that can run.
        // Conditioning this on demand-backed batches creates a circular startup
        // gap for maintenance demand: the producer is only recognized after it
        // already has market demand, but the demand is stored under a lower grade.
        Set<String> primaryOutputs = requestedBatches <= 0 ? Set.of() : recipe.primaryOutputMaterials();
        return new FacilityMarketDemand(Map.copyOf(demand), primaryOutputs);
    }

    static int inputDemandWorkers(GameState state, IndustrialFacility facility) {
        int allocated = Math.max(0, facility.allocatedWorkers());
        var priorDecision = state.businessLedger().operatingDecisions().get(facility.id());
        if (priorDecision == null) return allocated;
        return priorDecision.operate() ? Math.min(allocated, priorDecision.requestedWorkers()) : 0;
    }

    private Map<String, IndustrialFacility> facilitiesById(List<IndustrialFacility> facilities) {
        Map<String, IndustrialFacility> indexed = new HashMap<>();
        facilities.forEach(facility -> indexed.putIfAbsent(facility.id(), facility));
        return Map.copyOf(indexed);
    }

    private Map<String, Map<String, Double>> constructionDemand(GameState state,
            Map<String, IndustrialFacility> facilitiesById, Map<String, String> systemsByBody,
            Map<String, Set<String>> bodiesBySystem, Map<String, List<OrbitalStation>> stationsBySystem,
            Set<String> hubEntities) {
        Map<String, Map<String, Double>> byBody = new HashMap<>();
        for (var project : state.expansionProjects()) {
            IndustrialFacility facility = facilitiesById.get(project.facilityId());
            if (facility == null) continue;
            Map<String, Double> demand = byBody.computeIfAbsent(facility.planetId(),
                    ignored -> new HashMap<>());
            project.requiredMaterialsKg().forEach((resource, total) -> {
                double remaining = Math.max(0.0,
                        total - project.consumedMaterialsKg().getOrDefault(resource, 0.0));
                demand.merge(resource, remaining / 30.0, Double::sum);
            });
        }
        for (var order : state.shipConstructionOrders()) {
            Map<String, Double> demand = byBody.computeIfAbsent(order.yardBodyId(),
                    ignored -> new HashMap<>());
            order.requiredMaterialsKg().forEach((resource, total) -> {
                double remaining = Math.max(0.0,
                        total - order.consumedMaterialsKg().getOrDefault(resource, 0.0));
                demand.merge(resource, remaining / 30.0, Double::sum);
            });
        }
        for (var project : state.constructionProjects()) {
            String body = com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject
                    .TYPE_SPACE_ELEVATOR.equalsIgnoreCase(project.targetStructureType())
                    ? localHubBody(project.targetSystemId(), project.targetCelestialId(), bodiesBySystem, hubEntities)
                    : orbitalHubEntity(project.targetSystemId(), project.targetStationId() == null
                            ? project.targetCelestialId() : project.targetStationId(), stationsBySystem, hubEntities);
            if (body == null) continue;
            Map<String, Double> demand = byBody.computeIfAbsent(body, ignored -> new HashMap<>());
            project.requiredMaterialsKg().forEach((resource, total) -> demand.merge(resource,
                    Math.max(0.0, total - project.consumedMaterialsKg()
                            .getOrDefault(resource, 0.0)) / 30.0, Double::sum));
        }
        for (var mega : state.megastructures()) {
            if (mega.isFullyConstructed()) continue;
            String body = orbitalHubEntity(mega.systemId(), mega.targetCelestialId(), stationsBySystem,
                    hubEntities);
            if (body == null) continue;
            Map<String, Double> demand = byBody.computeIfAbsent(body, ignored -> new HashMap<>());
            mega.requiredMaterialsKg().forEach((resource, total) -> demand.merge(resource,
                    Math.max(0.0, total - mega.consumedMaterialsKg()
                            .getOrDefault(resource, 0.0)) / 30.0, Double::sum));
        }
        for (var project : state.terraformingProjects()) {
            if (project.isCompleted()) continue;
            String systemId = systemsByBody.get(project.planetId());
            String body = localHubBody(systemId, project.planetId(), bodiesBySystem, hubEntities);
            if (body == null) continue;
            Map<String, Double> demand = byBody.computeIfAbsent(body, ignored -> new HashMap<>());
            project.requiredMaterialsKg().forEach((resource, total) -> demand.merge(resource,
                    Math.max(0.0, total - project.consumedMaterialsKg()
                            .getOrDefault(resource, 0.0)) / 30.0, Double::sum));
        }
        return byBody;
    }

    private String localHubBody(String systemId, String bodyId, Map<String, Set<String>> bodiesBySystem,
                                Set<String> hubEntities) {
        return systemId != null && bodyId != null && hubEntities.contains(bodyId)
                && bodiesBySystem.getOrDefault(systemId, Set.of()).contains(bodyId) ? bodyId : null;
    }

    private String orbitalHubEntity(String systemId, String siteId,
                                    Map<String, List<OrbitalStation>> stationsBySystem,
                                    Set<String> hubEntities) {
        if (systemId == null) return null;
        String planetaryFallback = null;
        for (OrbitalStation station : stationsBySystem.getOrDefault(systemId, List.of())) {
            boolean matchesSite = siteId == null || siteId.equals(systemId) || siteId.equals(station.id())
                    || siteId.equals(station.planetOrbitId());
            if (!matchesSite) continue;
            if (hubEntities.contains(station.id())) return station.id();
            if (planetaryFallback == null && hubEntities.contains(station.planetOrbitId()))
                planetaryFallback = station.planetOrbitId();
        }
        return planetaryFallback;
    }

    private Map<FleetLocation.Site, List<Fleet>> fleetsBySite(List<Fleet> fleets) {
        Map<FleetLocation.Site, List<Fleet>> indexed = new HashMap<>();
        for (Fleet fleet : fleets) {
            if (fleet.hasInterstellarOrder() || fleet.location().inTransit()) continue;
            indexed.computeIfAbsent(fleet.location().current(), ignored -> new java.util.ArrayList<>()).add(fleet);
        }
        indexed.replaceAll((site, local) -> List.copyOf(local));
        return Map.copyOf(indexed);
    }

    private void shipFuelDemand(GameState state, CommercialHub hub, Map<String, Double> demand,
                                Map<String, ShipDesign> designsById,
                                Map<FleetLocation.Site, List<Fleet>> fleetsBySite,
                                Map<String, FleetLocation.Site> hubSitesByEntity) {
        FleetLocation.Site hubSite = hubSitesByEntity.get(hub.entityId());
        if (hubSite == null) return;
        addFleetFuelDemand(state, fleetsBySite.getOrDefault(hubSite, List.of()), designsById, demand);
        if (hubSite.kind() == FleetLocation.Kind.SURFACE)
            addFleetFuelDemand(state, fleetsBySite.getOrDefault(FleetLocation.Site.orbit(hub.entityId()), List.of()),
                    designsById, demand);
    }

    private void addFleetFuelDemand(GameState state, List<Fleet> fleets, Map<String, ShipDesign> designsById,
                                    Map<String, Double> demand) {
        for (Fleet fleet : fleets) {
            for (ShipInstance ship : fleet.ships()) {
                ShipDesign design = designsById.get(ship.designId());
                if (design == null) continue;
                PropulsionCatalog.Drive drive = PropulsionCatalog.mainDrive(
                        design.equippedModuleIds());
                if (drive == null) continue;
                double missingPropellant = Math.max(0.0,
                        design.fuelCapacityKg() - ship.currentFuelKg());
                if (missingPropellant > 0.0)
                    drive.propellantMaterials(missingPropellant / 30.0).forEach(
                            (material, quantity) -> demand.merge(material, quantity, Double::sum));
                PropulsionCatalog.ReactorFuel reactor =
                        PropulsionCatalog.preferredReactorFuel(drive, ship, design);
                if (reactor == null || reactor.kgPerPropellantKg() <= 0.0) continue;
                double missingReactor = Math.max(0.0,
                        design.fuelCapacityKg() * reactor.kgPerPropellantKg()
                                - ShipCargoAvailability.ownerCargoKg(state, ship, reactor.materialId()));
                if (missingReactor > 0.0)
                    demand.merge(reactor.materialId(), missingReactor / 30.0, Double::sum);
            }
        }
    }

    private Map<String, Empire> ownersBySystem(List<Empire> empires) {
        Map<String, Empire> owners = new HashMap<>();
        for (Empire empire : empires)
            empire.controlledSystemIds().forEach(systemId -> owners.putIfAbsent(systemId, empire));
        return Map.copyOf(owners);
    }

    private MarketWorldIndex marketWorldIndex(GameState state,
            Map<String, List<OrbitalStation>> stationsBySystem, Map<String, Empire> ownersBySystem) {
        Map<String, String> systems = new HashMap<>();
        Map<String, Set<String>> bodiesBySystem = new HashMap<>();
        Map<String, FleetLocation.Site> sites = new HashMap<>();
        Map<String, FleetLocation.Site> beltSites = new HashMap<>();
        Map<String, FleetLocation.Site> surfaceSites = new HashMap<>();
        Map<String, Residents> residents = new HashMap<>();
        for (var station : state.orbitalStations()) {
            systems.putIfAbsent(station.id(), station.systemId());
            sites.putIfAbsent(station.id(), FleetLocation.Site.docked(station.id()));
        }
        for (var system : state.solarSystems()) {
            Empire owner = ownersBySystem.get(system.id());
            boolean hive = owner != null && owner.societyStructure() != null
                    && owner.societyStructure().toLowerCase().contains("hive");
            Set<String> bodyIds = new HashSet<>();
            for (var belt : system.asteroidBelts()) {
                systems.putIfAbsent(belt.id(), system.id());
                bodyIds.add(belt.id());
                beltSites.put(belt.id(), FleetLocation.Site.deepSpace(belt.id()));
            }
            for (var planet : system.planets()) {
                systems.putIfAbsent(planet.id(), system.id());
                bodyIds.add(planet.id());
                surfaceSites.putIfAbsent(planet.id(), FleetLocation.Site.surface(planet.id()));
                residents.put(planet.id(), new Residents(planet.populations(), planet.atmosphere(), hive, false, true));
                for (var moon : planet.moons()) {
                    systems.putIfAbsent(moon.id(), system.id());
                    bodyIds.add(moon.id());
                    surfaceSites.putIfAbsent(moon.id(), FleetLocation.Site.surface(moon.id()));
                    residents.put(moon.id(), new Residents(moon.populations(), moon.atmosphere(), hive, false, true));
                }
            }
            for (var belt : system.asteroidBelts())
                residents.put(belt.id(), new Residents(belt.populations(), "none", hive, false, false));
            for (var station : stationsBySystem.getOrDefault(system.id(), List.of()))
                residents.put(station.id(), new Residents(station.populations(), "none", hive, true, false));
            bodiesBySystem.putIfAbsent(system.id(), Set.copyOf(bodyIds));
        }
        beltSites.forEach(sites::put);
        surfaceSites.forEach(sites::putIfAbsent);
        return new MarketWorldIndex(Map.copyOf(systems), Map.copyOf(bodiesBySystem), Map.copyOf(sites),
                Map.copyOf(residents));
    }

    private Set<String> managedGoods(List<Race> races) {
        List<Race> raceKey = List.copyOf(races);
        ManagedGoodsCache cached = managedGoodsCache;
        if (cached != null && cached.races().equals(raceKey)) return cached.goods();
        synchronized (this) {
            cached = managedGoodsCache;
            if (cached != null && cached.races().equals(raceKey)) return cached.goods();
            Set<String> goods = computeManagedGoods(raceKey);
            managedGoodsCache = new ManagedGoodsCache(raceKey, goods);
            return goods;
        }
    }

    private Set<String> computeManagedGoods(List<Race> races) {
        Set<String> resources = new HashSet<>(Set.of("food_matrix", "consumer_goods", "luxury_goods"));
        for (Race race : races) {
            resources.addAll(populationProcessor.calculateDailyMarketRequirements(1_000, race, "none").keySet());
        }
        for (IndustryRecipeCatalog.Recipe recipe : IndustryRecipeCatalog.allDefinedRecipes()) {
            resources.addAll(recipe.inputsKg().keySet());
            resources.addAll(recipe.outputsKg().keySet());
            if (recipe.refineryProcess() != null) {
                resources.addAll(recipe.refineryProcess().products()); resources.addAll(recipe.refineryProcess().feedstocks());
                recipe.refineryProcess().profiles().forEach(p -> resources.addAll(p.reagentsKg().keySet()));
            }
        }
        return Set.copyOf(resources);
    }

}

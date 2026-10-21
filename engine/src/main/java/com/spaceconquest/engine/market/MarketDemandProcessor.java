package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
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
import com.spaceconquest.engine.ship.FleetPositioning;
import com.spaceconquest.engine.ship.PropulsionCatalog;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Refreshes local desired demand from current residents and staffed production capacity. */
public class MarketDemandProcessor {
    private record Residents(List<Population> populations, String atmosphere, boolean hive) {}

    private final PopulationProcessor populationProcessor = new PopulationProcessor();

    public List<CommercialHub> refresh(GameState state, List<Race> races) {
        Map<String, Race> raceById = new HashMap<>();
        for (Race race : races) raceById.put(race.id(), race);
        Map<String, Residents> residents = residentsByBody(state);
        Set<String> managedGoods = managedGoods(races);
        Map<String, Map<String, Double>> constructionDemand = constructionDemand(state);
        Map<String, Corporation> corporations = new HashMap<>();
        for (Corporation corporation : state.corporations()) corporations.put(corporation.id(), corporation);
        Map<String, Empire> empires = new HashMap<>();
        for (Empire empire : state.empires()) empires.put(empire.id(), empire);

        return ensureIndustrialSiteHubs(state).stream().map(hub -> {
            Map<String, Double> demand = new HashMap<>();
            Residents local = residents.get(hub.entityId());
            if (local != null && !local.hive()) {
                for (Population population : local.populations()) {
                    Race race = raceById.get(population.raceId());
                    Map<String, Double> basics = race == null
                            ? Map.of("food_matrix", population.totalCount() * 0.1)
                            : populationProcessor.calculateDailyMarketRequirements(
                                    population.totalCount(), race, local.atmosphere());
                    basics.forEach((resource, kg) -> demand.merge(resource, kg, Double::sum));
                }
                com.spaceconquest.engine.economy.HouseholdDemandPolicy.load()
                        .residents(hub.entityId(), "", local.populations(), state.householdAccounts()).materialsKg()
                        .forEach((resource, kg) -> demand.merge(resource, kg, Double::sum));
                com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load()
                        .residentFood(hub.entityId(), local.populations(), state.householdAccounts(), raceById)
                        .forEach((resource, kg) -> demand.merge(resource, kg, Double::sum));
            }
            for (IndustrialFacility facility : state.industrialFacilities()) {
                if (!hub.entityId().equals(facility.planetId())) continue;
                Empire owner = technologyOwner(facility, empires, corporations);
                var service = com.spaceconquest.engine.logistics.InfrastructureService.find(facility.applicationId());
                if (service != null && service.capability().driveId() != null && facility.tier() > 0) {
                    PropulsionCatalog.drive(service.capability().driveId())
                            .propellantMaterials(service.capability().fuelStockKgPerTier() * facility.tier()).forEach(
                                    (material, quantity) -> demand.merge(material, quantity,
                                            Double::sum));
                    continue;
                }
                PowerPlantCatalog.Plant plant = PowerPlantCatalog.forFacility(facility);
                if (plant != null) {
                    if (owner != null && facility.tier() > 0 && facility.allocatedWorkers() > 0
                            && owner.unlockedTechIds().contains("electricity")
                            && owner.unlockedTechIds().contains(plant.requiredTechnology())
                            && FacilityManufacturingCapacity.canOperate(state, facility)
                            && plant.fuelMaterialId() != null) {
                        double scale = com.spaceconquest.engine.industry.GenerationCapacity.scale(facility, plant, facility.allocatedWorkers());
                        demand.merge(plant.fuelMaterialId(),
                                plant.fuelKgPerTierDay() * scale, Double::sum);
                    }
                    continue;
                }
                IndustryRecipeCatalog.Recipe recipe = IndustryRecipeCatalog.forFacility(state, facility);
                if (!IndustryRecipeCatalog.isUnlocked(state, facility, owner)
                        || facility.tier() < recipe.minTier()
                        || !FacilityManufacturingCapacity.canOperate(state, facility)) continue;
                double batches = Math.max(0, facility.allocatedWorkers())
                        * facility.getEffectiveThroughputMultiplier()
                        * ApplicationProduction.modifiers(state, owner.id(), facility.applicationId()).effectMultiplier()
                        * recipe.technologyMultiplier(owner) / recipe.workersPerBatch();
                if (com.spaceconquest.engine.industry.ProductionWork.definition(facility.applicationId()) != null)
                    batches = com.spaceconquest.engine.industry.ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay();
                double requestedBatches = Math.min(batches, com.spaceconquest.engine.industry.FactoryOutputStorage.maximumBatches(state, facility, recipe));
                recipe.inputsKg().forEach((resource, kg) ->
                        demand.merge(resource, requestedBatches * kg, Double::sum));
            }
            constructionDemand.getOrDefault(hub.entityId(), Map.of()).forEach((resource, kg) ->
                    demand.merge(resource, kg, Double::sum));
            com.spaceconquest.engine.industry.SurveyOperations.suppliesDemand(state, hub.entityId())
                    .forEach((resource, kg) -> demand.merge(resource, kg, Double::sum));
            shipFuelDemand(state, hub, demand);
            com.spaceconquest.engine.logistics.SupplyDevelopmentDemand.requests(state, hub.id()).forEach((id, kg) -> demand.merge(id, kg, Double::sum));
            Map<String, MarketOrder> orders = new HashMap<>(hub.activeOrders());
            addStockpileDemand(state, hub, demand);
            Set<String> allGoods = new HashSet<>(managedGoods);
            allGoods.addAll(hub.stockTargets().keySet());
            allGoods.addAll(demand.keySet());
            for (String resource : allGoods) {
                MarketOrder old = orders.get(resource);
                double desired = Math.max(0.0, demand.getOrDefault(resource, 0.0));
                if (old == null && desired <= 0.0) continue;
                orders.put(resource, new MarketOrder(resource, old == null ? 0.0 : old.supplyKg(),
                        desired, old == null ? MarketProcessor.basePricePerKg(resource) : old.pricePerKg(),
                        old == null ? 0.0 : old.shortcomingScore(), old == null ? null : old.withSupply(old == null ? 0.0 : old.supplyKg()).oreInventory()));
            }
            return new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                    hub.storageCapacityKg(), hub.currentStoredWeightKg(), hub.logisticsRangeUnits(),
                    Map.copyOf(orders), hub.stockTargets(), hub.stockHistory(), hub.reservedTradeFuel());
        }).toList();
    }

    private List<CommercialHub> ensureIndustrialSiteHubs(GameState state) {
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
            boolean stationSite = state.orbitalStations().stream()
                    .anyMatch(station -> facility.planetId().equals(station.id()));
            if (stationSite || com.spaceconquest.engine.industry.ConstructionMaterials
                    .systemForBody(state, facility.planetId()) == null
                    || hubBodies.contains(facility.planetId()))
                continue;
            hubs.add(new CommercialHub("hub_" + facility.planetId(), facility.planetId(),
                    0.05, 500_000.0, 0.0, 10.0, Map.of()));
            hubBodies.add(facility.planetId());
        }
        return List.copyOf(hubs);
    }

    private void addStockpileDemand(GameState state, CommercialHub hub, Map<String, Double> demand) {
        MarketStockpilePolicy.baseTargetsKg().forEach((resource, target) -> {
            if (hub.stockTargets().containsKey(resource)) return;
            MarketOrder order = hub.activeOrders().get(resource);
            double currentSupply = order == null ? 0.0 : order.supplyKg();
            double targetKg = Math.max(target, demand.getOrDefault(resource, 0.0)
                    * 30.0);
            double replenishment = Math.max(0.0, targetKg - currentSupply)
                    / 30.0;
            if (replenishment > 0.0) demand.merge(resource, replenishment, Double::sum);
        });
        hub.stockTargets().forEach((resource, target) -> {
            double requested = com.spaceconquest.engine.logistics.HubReplenishment.requestedKg(state, hub, resource, null);
            if (requested > 0) demand.merge(resource, requested / 30.0, Double::sum);
        });
    }

    private Map<String, Map<String, Double>> constructionDemand(GameState state) {
        Map<String, Map<String, Double>> byBody = new HashMap<>();
        for (var project : state.expansionProjects()) {
            IndustrialFacility facility = state.industrialFacilities().stream()
                    .filter(item -> project.facilityId().equals(item.id())).findFirst().orElse(null);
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
                    ? com.spaceconquest.engine.industry.ConstructionMaterials.bodyForSystem(
                    state, project.targetSystemId(), project.targetCelestialId())
                    : com.spaceconquest.engine.industry.ConstructionMaterials.orbitalHubEntity(
                    state, project.targetSystemId(), project.targetStationId() == null
                            ? project.targetCelestialId() : project.targetStationId());
            if (body == null) continue;
            Map<String, Double> demand = byBody.computeIfAbsent(body, ignored -> new HashMap<>());
            project.requiredMaterialsKg().forEach((resource, total) -> demand.merge(resource,
                    Math.max(0.0, total - project.consumedMaterialsKg()
                            .getOrDefault(resource, 0.0)) / 30.0, Double::sum));
        }
        for (var mega : state.megastructures()) {
            if (mega.isFullyConstructed()) continue;
            String body = com.spaceconquest.engine.industry.ConstructionMaterials.orbitalHubEntity(
                    state, mega.systemId(), mega.targetCelestialId());
            if (body == null) continue;
            Map<String, Double> demand = byBody.computeIfAbsent(body, ignored -> new HashMap<>());
            mega.requiredMaterialsKg().forEach((resource, total) -> demand.merge(resource,
                    Math.max(0.0, total - mega.consumedMaterialsKg()
                            .getOrDefault(resource, 0.0)) / 30.0, Double::sum));
        }
        for (var project : state.terraformingProjects()) {
            if (project.isCompleted()) continue;
            String systemId = com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(
                    state, project.planetId());
            String body = com.spaceconquest.engine.industry.ConstructionMaterials.bodyForSystem(
                    state, systemId, project.planetId());
            if (body == null) continue;
            Map<String, Double> demand = byBody.computeIfAbsent(body, ignored -> new HashMap<>());
            project.requiredMaterialsKg().forEach((resource, total) -> demand.merge(resource,
                    Math.max(0.0, total - project.consumedMaterialsKg()
                            .getOrDefault(resource, 0.0)) / 30.0, Double::sum));
        }
        return byBody;
    }

    private void shipFuelDemand(GameState state, CommercialHub hub,
                                Map<String, Double> demand) {
        FleetLocation.Site hubSite = FleetPositioning.hubSite(state, hub);
        if (hubSite == null) return;
        for (Fleet fleet : state.fleets()) {
            if (fleet.hasInterstellarOrder() || fleet.location().inTransit()
                    || !(fleet.location().isAt(hubSite)
                    || hubSite.kind() == FleetLocation.Kind.SURFACE
                    && fleet.location().isAt(FleetLocation.Site.orbit(hub.entityId()))))
                continue;
            for (ShipInstance ship : fleet.ships()) {
                ShipDesign design = state.shipDesigns().stream()
                        .filter(item -> ship.designId().equals(item.id()))
                        .findFirst().orElse(null);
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
                                - ship.storedCargoKg().getOrDefault(reactor.materialId(), 0.0));
                if (missingReactor > 0.0)
                    demand.merge(reactor.materialId(), missingReactor / 30.0, Double::sum);
            }
        }
    }

    private Map<String, Residents> residentsByBody(GameState state) {
        Map<String, Residents> bodies = new HashMap<>();
        for (var system : state.solarSystems()) {
            Empire owner = state.empires().stream()
                    .filter(empire -> empire.controlledSystemIds().contains(system.id()))
                    .findFirst().orElse(null);
            boolean hive = owner != null && owner.societyStructure() != null
                    && owner.societyStructure().toLowerCase().contains("hive");
            for (var planet : system.planets()) {
                bodies.put(planet.id(), new Residents(planet.populations(), planet.atmosphere(), hive));
                for (var moon : planet.moons()) {
                    bodies.put(moon.id(), new Residents(moon.populations(), moon.atmosphere(), hive));
                }
            }
            for (var belt : system.asteroidBelts())
                bodies.put(belt.id(), new Residents(belt.populations(), "none", hive));
            for (var station : state.orbitalStations()) {
                if (system.id().equals(station.systemId()))
                    bodies.put(station.id(), new Residents(station.populations(), "none", hive));
            }
        }
        return bodies;
    }

    private Set<String> managedGoods(List<Race> races) {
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
        return resources;
    }

    private Empire technologyOwner(IndustrialFacility facility, Map<String, Empire> empires,
                                   Map<String, Corporation> corporations) {
        if (!IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) {
            return empires.get(facility.ownerEntityId());
        }
        Corporation corporation = corporations.get(facility.ownerEntityId());
        return corporation == null ? null : empires.get(corporation.empireId());
    }
}

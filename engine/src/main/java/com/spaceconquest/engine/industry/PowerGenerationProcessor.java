package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.technology.ApplicationProduction;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.market.MarketHubPricing;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.SolarRadiation;
import com.spaceconquest.engine.economy.MarketAccount;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Buys reactor fuel and measures staffed generation on each local grid. */
public class PowerGenerationProcessor {
    private final Map<String, PowerPlantCatalog.Plant> plants;
    private record BodyEnvironment(SolarSystem system, double orbitalDistanceKm,
                                   String atmosphere, boolean liquidWater) {}
    private record PowerFacility(IndustrialFacility facility, PowerPlantCatalog.Plant plant,
                                 Empire technologyOwner) {}
    public PowerGenerationProcessor() { this(PowerPlantCatalog.all()); }
    public PowerGenerationProcessor(Map<String, PowerPlantCatalog.Plant> plants) { this.plants = Map.copyOf(plants); }
    public record Result(List<Empire> empires, List<Corporation> corporations,
                         List<CommercialHub> hubs, List<MarketAccount> marketAccounts,
                         List<IndustryAccount> accounts, Map<String, Double> generationKw,
                         List<IndustryAccount> industryAccounts) {}

    public Result process(GameState state, Map<String, Integer> paidWorkers,
                          Map<String, Double> paidWages) {
        return process(state, paidWorkers, paidWages, true);
    }
    /** A rated-capacity probe may disable dispatch; ordinary simulation and pricing always follow demand. */
    public Result process(GameState state, Map<String, Integer> paidWorkers,
                          Map<String, Double> paidWages, boolean followDemand) {
        return process(state, paidWorkers, paidWages, followDemand, null);
    }

    public Result process(GameState state, Map<String, Integer> paidWorkers,
                          Map<String, Double> paidWages, boolean followDemand,
                          MarketPurchaseQueue sharedPurchases) {
        Ledger ledger = new Ledger(state, sharedPurchases);
        List<PowerFacility> powerFacilities = powerFacilities(state, ledger);
        boolean needsBodyEnvironment = powerFacilities.stream().anyMatch(installed ->
                installed.plant().environment() != PowerPlantCatalog.Environment.ANY);
        Map<String, BodyEnvironment> environments = needsBodyEnvironment
                ? environmentIndex(state.solarSystems()) : Map.of();
        Map<String, Double> stationGeneration = orbitalStationGeneration(state);
        var environmentByFacility = new HashMap<String, Double>();
        var modifierByFacility = new HashMap<String, Double>();
        var dispatch = followDemand ? dispatchFractions(state, paidWorkers, ledger, powerFacilities, stationGeneration,
                environments, environmentByFacility, modifierByFacility) : Map.<String, Double>of();
        List<IndustryAccount> accounts = new ArrayList<>();
        Map<String, Double> generation = new HashMap<>(stationGeneration);
        for (PowerFacility installed : powerFacilities) {
            IndustrialFacility facility = installed.facility();
            PowerPlantCatalog.Plant plant = installed.plant();
            int staffed = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                    ? facility.allocatedWorkers() : paidWorkers.getOrDefault(facility.id(), 0);
            double wages = paidWages.getOrDefault(facility.id(), 0.0);
            double kw = 0.0;
            double fuelCost = 0.0;
            Empire technologyOwner = installed.technologyOwner();
            if (technologyOwner != null && technologyOwner.unlockedTechIds().contains("electricity")
                    && technologyOwner.unlockedTechIds().contains(plant.requiredTechnology())
                    && ApplicationProduction.isAvailable(technologyOwner, facility.applicationId())
                    && staffed > 0 && facility.tier() > 0
                    && FacilityManufacturingCapacity.canOperate(state, facility)) {
                double environment = environmentByFacility.computeIfAbsent(facility.id(),
                        ignored -> environmentFactor(environments, facility, plant));
                double scale = GenerationCapacity.scale(facility, plant, staffed);
                if (followDemand) scale *= dispatch.getOrDefault(facility.id(), 0.0);
                kw = PowerPlantCatalog.effectiveKwPerTier(plant, facility) * scale * environment
                        * modifierByFacility.computeIfAbsent(facility.id(), ignored ->
                                ApplicationProduction.modifiersForFacility(state, facility).effectMultiplier());
                if (plant.fuelMaterialId() != null && kw > 0.0) {
                    double[] fuel = ledger.buyFuel(facility, plant.fuelMaterialId(),
                            plant.fuelKgPerTierDay() * scale);
                    kw *= fuel[0];
                    fuelCost = fuel[1];
                }
            }
            generation.merge(facility.planetId(), kw, Double::sum);
            accounts.add(ledger.cash.withDay(new IndustryAccount(facility.id(), Map.of(), Map.of(), Map.of(),
                    fuelCost, wages, 0.0, 0.0, kw * 24.0, 0.0).withPaidWorkers(staffed)));
        }
        return new Result(List.copyOf(ledger.empires.values()), List.copyOf(ledger.corporations.values()),
                List.copyOf(ledger.hubs.values()), List.copyOf(ledger.accounts.values()),
                List.copyOf(accounts), Map.copyOf(generation), ledger.cash.snapshot());
    }

    private List<PowerFacility> powerFacilities(GameState state, Ledger ledger) {
        var eligible = new ArrayList<PowerFacility>();
        for (var facility : state.industrialFacilities()) {
            var plant = plant(facility);
            if (plant != null) eligible.add(new PowerFacility(facility, plant, ledger.technologyOwner(facility)));
        }
        return List.copyOf(eligible);
    }

    private Map<String, Double> dispatchFractions(GameState state, Map<String, Integer> paidWorkers, Ledger ledger,
                                                   List<PowerFacility> powerFacilities,
                                                   Map<String, Double> stationGeneration,
                                                   Map<String, BodyEnvironment> environments,
                                                   Map<String, Double> environmentByFacility,
                                                   Map<String, Double> modifierByFacility) {
        var capacity = new HashMap<>(stationGeneration);
        var availability = new HashMap<String, Double>();
        for (var installed : powerFacilities) {
            var facility = installed.facility(); var plant = installed.plant(); var owner = installed.technologyOwner();
            if (owner == null || !owner.unlockedTechIds().contains("electricity")
                    || !owner.unlockedTechIds().contains(plant.requiredTechnology()) || !ApplicationProduction.isAvailable(owner, facility.applicationId())
                    || !FacilityManufacturingCapacity.canOperate(state, facility)) continue;
            int staffed = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()) ? facility.allocatedWorkers() : paidWorkers.getOrDefault(facility.id(), 0);
            double scale = GenerationCapacity.scale(facility, plant, staffed);
            double fraction = availableFuelFraction(ledger, facility, plant, scale);
            availability.put(facility.id(), fraction);
            double environment = environmentFactor(environments, facility, plant);
            double modifier = ApplicationProduction.modifiersForFacility(state, facility).effectMultiplier();
            environmentByFacility.put(facility.id(), environment);
            modifierByFacility.put(facility.id(), modifier);
            capacity.merge(facility.planetId(), PowerPlantCatalog.effectiveKwPerTier(plant, facility)
                    * scale * fraction * environment * modifier, Double::sum);
        }
        var result = new HashMap<String, Double>();
        var storedGridsByBody = firstGridByBody(state);
        var stationCapacityByBody = stationStorageByBody(state);
        var facilityIndexByBody = facilitiesByBody(state);
        Map<String, Integer> projectedWorkers = projectedProtectedWorkers(state, paidWorkers);
        for (var grid : new PowerProcessor().balanceDay(state, capacity, projectedWorkers).grids()) {
            var storage = storedGridsByBody.get(grid.entityId());
            double batteryCapacity = Math.max(storage == null ? 0 : storage.batteryCapacityKwh(),
                    stationCapacityByBody.getOrDefault(grid.entityId(), 0.0));
            double chargingKw = storage == null ? 0 : Math.max(0, batteryCapacity - storage.currentStoredKwh()) / 24;
            double available = capacity.getOrDefault(grid.entityId(), 0.0);
            double fraction = available <= 0 ? 0 : Math.clamp((grid.totalDemandKw() + chargingKw) / available, 0, 1);
            for (var facility : facilityIndexByBody.getOrDefault(grid.entityId(), List.of()))
                result.put(facility.id(), fraction * availability.getOrDefault(facility.id(), 0.0));
        }
        return Map.copyOf(result);
    }

    private Map<String, Integer> projectedProtectedWorkers(GameState state, Map<String, Integer> paidWorkers) {
        var projected = new HashMap<>(paidWorkers);
        for (var facility : state.industrialFacilities()) {
            var definition = PowerProcessor.factoryDefinition(facility);
            if (definition == null || definition.shedDuringBrownout()
                    || !FacilityManufacturingCapacity.canOperate(state, facility)) continue;
            projected.merge(facility.id(), Math.max(0, facility.allocatedWorkers()), Math::max);
        }
        return projected;
    }

    private Map<String, PowerGridState> firstGridByBody(GameState state) {
        var indexed = new HashMap<String, PowerGridState>();
        for (var grid : state.powerGrids()) indexed.putIfAbsent(grid.entityId(), grid);
        return indexed;
    }

    private Map<String, Double> stationStorageByBody(GameState state) {
        var indexed = new HashMap<String, Double>();
        for (var station : state.orbitalStations()) for (var module : station.modules())
            if (module.isOnline()) indexed.merge(station.id(), module.powerStorageCapacityKwh(), Double::sum);
        return indexed;
    }

    private Map<String, List<IndustrialFacility>> facilitiesByBody(GameState state) {
        var indexed = new HashMap<String, List<IndustrialFacility>>();
        for (var facility : state.industrialFacilities())
            indexed.computeIfAbsent(facility.planetId(), ignored -> new ArrayList<>()).add(facility);
        indexed.replaceAll((body, facilities) -> List.copyOf(facilities));
        return indexed;
    }

    private Map<String, Double> orbitalStationGeneration(GameState state) {
        var generation = new HashMap<String, Double>();
        state.orbitalStations().stream().filter(com.spaceconquest.engine.macrostructure.OrbitalStation::isOperational)
                .forEach(station -> generation.put(station.id(), Math.max(0, station.currentPowerGenerationKw())));
        return generation;
    }
    private double availableFuelFraction(Ledger ledger, IndustrialFacility facility, PowerPlantCatalog.Plant plant, double scale) {
        if (plant.fuelMaterialId() == null || plant.fuelKgPerTierDay() * scale <= 0) return 1;
        var hub = ledger.marketHub(facility);
        var fuel = hub == null ? null : hub.activeOrders().get(plant.fuelMaterialId());
        if (fuel == null) return 0;
        double required = plant.fuelKgPerTierDay() * scale;
        double fraction = Math.clamp(fuel.supplyKg() / required, 0, 1);
        double cost = required * Math.max(0, com.spaceconquest.engine.market.MarketTariffPolicy
                .quote(ledger.state, hub, facility.ownerEntityId(), fuel.pricePerKg(),
                        IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()))
                .totalPricePerKg());
        return cost <= 0 || IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()) ? fraction
                : Math.min(fraction, Math.clamp(ledger.ownerBalance(facility) / cost, 0, 1));
    }

    public static double environmentFactor(List<SolarSystem> systems, IndustrialFacility facility) {
        return environmentFactor(systems, facility, PowerPlantCatalog.forFacility(facility));
    }
    private PowerPlantCatalog.Plant plant(IndustrialFacility facility) {
        return DevelopedFactory.installation(facility) == null ? plants.get(facility.applicationId()) : PowerPlantCatalog.forFacility(facility);
    }

    public static double environmentFactor(List<SolarSystem> systems, IndustrialFacility facility, PowerPlantCatalog.Plant plant) {
        if (plant == null) return 0;
        BodyEnvironment body = findEnvironment(systems, facility.planetId());
        if (body == null) return plant.environment() == PowerPlantCatalog.Environment.ANY ? 1 : 0;
        return environmentFactor(body.system(), plant, body.orbitalDistanceKm(),
                body.atmosphere(), body.liquidWater());
    }

    private static BodyEnvironment findEnvironment(List<SolarSystem> systems, String bodyId) {
        for (SolarSystem system : systems) for (Planet planet : system.planets()) {
            if (planet.id().equals(bodyId)) return new BodyEnvironment(system, planet.distance(),
                    planet.atmosphere(), planet.hasLiquidWater());
            for (Moon moon : planet.moons()) if (moon.id().equals(bodyId))
                return new BodyEnvironment(system, planet.distance(), moon.atmosphere(), moon.hasLiquidWater());
        }
        return null;
    }

    private static Map<String, BodyEnvironment> environmentIndex(List<SolarSystem> systems) {
        var indexed = new HashMap<String, BodyEnvironment>();
        for (SolarSystem system : systems) {
            for (Planet planet : system.planets()) {
                var environment = new BodyEnvironment(system, planet.distance(),
                        planet.atmosphere(), planet.hasLiquidWater());
                indexed.putIfAbsent(planet.id(), environment);
                for (Moon moon : planet.moons()) indexed.putIfAbsent(moon.id(),
                        new BodyEnvironment(system, planet.distance(), moon.atmosphere(), moon.hasLiquidWater()));
            }
        }
        return indexed;
    }

    private static double environmentFactor(Map<String, BodyEnvironment> environments,
                                            IndustrialFacility facility, PowerPlantCatalog.Plant plant) {
        if (plant == null) return 0;
        BodyEnvironment body = environments.get(facility.planetId());
        if (body == null) return plant.environment() == PowerPlantCatalog.Environment.ANY ? 1 : 0;
        return environmentFactor(body.system(), plant, body.orbitalDistanceKm(),
                body.atmosphere(), body.liquidWater());
    }

    private static double environmentFactor(SolarSystem system, PowerPlantCatalog.Plant plant, double orbitalDistanceKm,
                                     String atmosphere, boolean hasLiquidWater) {
        return switch (plant.environment()) {
            case SOLAR -> SolarRadiation.factor(system, orbitalDistanceKm)
                    * ("none".equalsIgnoreCase(atmosphere) ? 1.0 : plant.atmosphericTransmission());
            case ATMOSPHERE -> "none".equalsIgnoreCase(atmosphere) ? 0.0 : 1.0;
            case LIQUID_WATER -> hasLiquidWater ? 1.0 : 0.0;
            case ANY -> 1.0;
        };
    }

    private static final class Ledger {
        private final GameState state;
        private final Map<String, Empire> empires = new LinkedHashMap<>();
        private final Map<String, Corporation> corporations = new LinkedHashMap<>();
        private final Map<String, CommercialHub> hubs = new LinkedHashMap<>();
        private final Map<String, MarketAccount> accounts = new LinkedHashMap<>();
        private final IndustryOperatingLedger cash;
        private MarketPurchaseQueue purchases;

        private Ledger(GameState state, MarketPurchaseQueue sharedPurchases) {
            this.state = state;
            cash = new IndustryOperatingLedger(state.industryAccounts());
            for (Empire empire : state.empires()) empires.put(empire.id(), empire);
            for (Corporation corporation : state.corporations()) corporations.put(corporation.id(), corporation);
            for (CommercialHub hub : state.commercialHubs()) hubs.put(hub.id(), hub.observeDay(state.turn()));
            for (MarketAccount account : state.marketAccounts()) accounts.put(account.hubId(), account);
            purchases = sharedPurchases;
        }

        private MarketPurchaseQueue purchases() {
            if (purchases == null) purchases = openingPurchases(state);
            return purchases;
        }

        private MarketPurchaseQueue openingPurchases(GameState state) {
            Map<MarketPurchaseQueue.StockKey, Double> stock = new HashMap<>();
            for (var hub : state.commercialHubs()) for (var order : hub.activeOrders().values())
                stock.put(new MarketPurchaseQueue.StockKey(hub.id(), order.resourceId()), order.supplyKg());
            Map<String, Double> credits = new HashMap<>();
            for (var facility : state.industrialFacilities()) if (PowerPlantCatalog.forFacility(facility) != null)
                credits.put(purchaseAccountId(facility), IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                        ? Double.MAX_VALUE : ownerBalance(facility));
            return new MarketPurchaseQueue(stock, credits);
        }

        private String purchaseAccountId(IndustrialFacility facility) {
            return MarketPurchaseQueue.purchaseAccountId(facility);
        }

        private Empire technologyOwner(IndustrialFacility facility) {
            if (!IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) {
                return empires.get(facility.ownerEntityId());
            }
            Corporation corporation = corporations.get(facility.ownerEntityId());
            return corporation == null ? null : empires.get(corporation.empireId());
        }

        private double[] buyFuel(IndustrialFacility facility, String material, double requestedKg) {
            CommercialHub hub = marketHub(facility);
            if (hub == null || requestedKg <= 0.0) return new double[]{0.0, 0.0};
            MarketOrder order = hub.activeOrders().get(material);
            if (order == null || order.supplyKg() <= 0.0) return new double[]{0.0, 0.0};
            var quote = com.spaceconquest.engine.market.MarketTariffPolicy.quote(state, hub,
                    facility.ownerEntityId(), order.pricePerKg(),
                    IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()));
            double price = Math.max(0.0, quote.totalPricePerKg());
            var queue = purchases();
            queue.reconcileStock(hub.id(), material, order.supplyKg());
            queue.reconcileBuyerCredits(purchaseAccountId(facility),
                    IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                            ? Double.MAX_VALUE : Math.max(0.0, ownerBalance(facility)));
            String requestId = facility.id() + ":fuel:" + material + ":" + hub.stockHistory().currentTurn();
            queue.submit(requestId, purchaseAccountId(facility), hub.id(), material,
                    requestedKg, price, price, quote.hubPricePerKg(), quote.governmentId());
            var receipt = queue.settlePending().getFirst();
            double kg = receipt.purchasedKg();
            if (kg <= 0.0) return new double[]{0.0, 0.0};
            double cost = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()) ? 0.0 : receipt.paymentCredits();
            var updatedOrder = new MarketOrder(material, Math.max(0.0, order.supplyKg() - kg),
                    order.demandKg(), order.pricePerKg(), order.shortcomingScore(),
                    order.withSupply(Math.max(0.0, order.supplyKg() - kg)).oreInventory());
            hubs.put(hub.id(), hub.withMaterialInventory(hub.stockHistory().currentTurn(),
                    Math.max(0.0, hub.currentStoredWeightKg() - kg), material, updatedOrder));
            queue.reconcileStock(hub.id(), material, Math.max(0.0, order.supplyKg() - kg));
            if (cost > 0.0) {
                debitOwner(facility, cost);
                queue.reconcileBuyerCredits(purchaseAccountId(facility), ownerBalance(facility));
                MarketAccount previous = accounts.get(hub.id());
                accounts.put(hub.id(), (previous == null ? new MarketAccount(hub.id(), 0.0) : previous)
                        .receive(receipt.hubProceedsCredits()));
                creditTariff(receipt.tariffRecipientId(), receipt.tariffCredits());
            }
            return new double[]{kg / requestedKg, cost};
        }

        private double ownerBalance(IndustrialFacility facility) {
            if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) return cash.balance(facility);
            if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) {
                Corporation owner = corporations.get(facility.ownerEntityId());
                return owner == null ? 0.0 : owner.liquidCapitalReserves();
            }
            Empire owner = empires.get(facility.ownerEntityId());
            return owner == null ? 0.0 : owner.treasuryCredits();
        }

        private CommercialHub marketHub(IndustrialFacility facility) {
            String hubId = state.facilityMarketHubIds().get(facility.id());
            CommercialHub hub = hubId == null || hubId.isBlank() ? null : hubs.get(hubId);
            return hub != null && facility.planetId().equals(hub.entityId()) ? hub : null;
        }

        private void debitOwner(IndustrialFacility facility, double cost) {
            if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) {
                cash.change(facility, -cost);
                return;
            }
            if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) {
                Corporation owner = corporations.get(facility.ownerEntityId());
                corporations.put(owner.id(), new Corporation(owner.id(), owner.name(), owner.empireId(),
                        owner.headquartersEntityId(), owner.marketOrientation(),
                        Math.max(0.0, owner.liquidCapitalReserves() - cost), owner.ownedFacilityIds(),
                        owner.ownedShipIds(), owner.claimedVeinIds()));
            } else {
                Empire owner = empires.get(facility.ownerEntityId());
                empires.put(owner.id(), new Empire(owner.id(), owner.name(), owner.raceId(),
                        owner.societyStructure(), Math.max(0.0, owner.treasuryCredits() - cost),
                        owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                        owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds()));
            }
        }

        private void creditTariff(String governmentId, double amount) {
            Empire government = empires.get(governmentId);
            if (government == null || amount <= 0.0) return;
            empires.put(governmentId, new Empire(government.id(), government.name(),
                    government.raceId(), government.societyStructure(),
                    government.treasuryCredits() + amount, government.corporateTaxRate(),
                    government.controlledSystemIds(), government.ministries(),
                    government.systemGovernorAssignments(), government.unlockedTechIds(),
                    government.activeShipDesignIds()));
        }
    }
}

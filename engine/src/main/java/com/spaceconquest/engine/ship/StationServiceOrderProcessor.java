package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.macrostructure.StationServiceRates;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Schedules persistent fuel and supply transfers against installed station-module capacity. */
public final class StationServiceOrderProcessor {
    private static final double HOURS_PER_DAY = 24;
    private static final double EPSILON = 1e-7;
    private record ServiceBerth(OrbitalStation station, StationModule module, StationServiceRates rates) {}

    private StationServiceOrderProcessor() {}

    public static boolean hasServiceBerth(GameState state, String shipId, StationServiceOrder.ServiceType type) {
        var berth = berthForShip(state, shipId, type);
        if (berth == null) return false;
        return switch (type) {
            case MARKET_REFUEL, STATION_FUEL -> berth.rates().fuelTransferKgPerHour() > 0;
            case SUPPLY_RESTOCK -> berth.rates().cargoTransferKgPerHour() > 0;
        };
    }

    public static boolean canQueue(GameState state, String shipId, StationServiceOrder.ServiceType type) {
        return state != null && hasServiceBerth(state, shipId, type) && state.stationServiceOrders().stream()
                .noneMatch(order -> order.shipId().equals(shipId));
    }

    public static boolean canQueueSupplyRestock(GameState state, String shipId, String sourceId,
                                                Map<String, Double> materialsKg) {
        if (state == null || shipId == null || sourceId != null && sourceId.isBlank()
                || !validRequest(StationServiceOrder.ServiceType.SUPPLY_RESTOCK, 0, materialsKg)) return false;
        var existing = state.stationServiceOrders().stream().filter(order -> order.shipId().equals(shipId))
                .findFirst().orElse(null);
        var berth = berthForShip(state, shipId, StationServiceOrder.ServiceType.SUPPLY_RESTOCK);
        if (berth == null) return false;
        String resolvedSource = resolveSourceId(sourceId, existing, berth);
        if (existing != null && (existing.serviceType() != StationServiceOrder.ServiceType.SUPPLY_RESTOCK
                || !resolvedSource.equals(existing.sourceId())
                || !existing.stationId().equals(berth.station().id())
                || existing.phase() == StationServiceOrder.Phase.UNDOCKING)) return false;
        var ship = ship(state, shipId);
        var design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        if (ship == null || design == null || ship.supplyState().order() != null
                || ShipRefitPlan.reserved(state, shipId)) return false;
        var committed = new HashMap<>(ship.supplyState().materialsKg());
        if (existing != null) existing.remainingMaterialsKg().forEach((id, amount) -> committed.merge(id, amount, Double::sum));
        materialsKg.forEach((id, amount) -> committed.merge(id, amount, Double::sum));
        return ShipSupplyCatalog.fits(design, committed);
    }

    public static boolean isDockedAtStation(GameState state, String shipId) {
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        return fleet != null && state.orbitalStations().stream().anyMatch(station ->
                station.systemId().equals(fleet.currentSystemId())
                        && fleet.location().stationaryAt(FleetLocation.Site.docked(station.id())));
    }

    public static boolean isActiveOrder(GameState state, String shipId, StationServiceOrder.ServiceType type) {
        return state != null && state.stationServiceOrders().stream()
                .anyMatch(order -> order.shipId().equals(shipId) && order.serviceType() == type);
    }

    public static StationServiceRates effectiveServiceRates(GameState state, OrbitalStation station,
                                                            StationModule module) {
        StationServiceRates base = ShipyardTechnology.stationServiceRates(module);
        if (state == null || station == null || module == null || base.equals(StationServiceRates.none())) return base;
        int requiredWorkers = ShipyardWorkCapacity.requiredWorkers(state, station.ownerEntityId(), module);
        double staffingFraction = requiredWorkers <= 0 ? 1.0
                : Math.clamp((double) module.paidWorkers() / requiredWorkers, 0.0, 1.0);
        if (staffingFraction <= EPSILON) return StationServiceRates.none();
        double powerFraction = StationPowerAvailability.operatingFraction(state, station);
        return scaleRates(base, staffingFraction * powerFraction);
    }

    private static StationServiceRates scaleRates(StationServiceRates base, double operatingFraction) {
        if (operatingFraction <= EPSILON) return StationServiceRates.none();
        return new StationServiceRates(base.fuelTransferKgPerHour() * operatingFraction,
                base.cargoTransferKgPerHour() * operatingFraction,
                base.dockingHoursPerShipSlot() / operatingFraction);
    }

    public static GameState queueMarketRefuel(GameState state, String shipId, double quantityKg) {
        return queueMarketRefuel(state, shipId, quantityKg, null);
    }

    public static GameState queueMarketRefuel(GameState state, String shipId, double quantityKg,
                                               String reactorFuelId) {
        return queue(state, shipId, null, StationServiceOrder.ServiceType.MARKET_REFUEL, reactorFuelId,
                quantityKg, Map.of());
    }

    public static GameState queueMarketRefuel(GameState state, String shipId, String sourceId,
                                               double quantityKg, String reactorFuelId) {
        return queue(state, shipId, sourceId, StationServiceOrder.ServiceType.MARKET_REFUEL, reactorFuelId,
                quantityKg, Map.of());
    }

    public static GameState queueStationFuel(GameState state, String shipId, double quantityKg) {
        return queueStationFuel(state, shipId, quantityKg, null);
    }

    public static GameState queueStationFuel(GameState state, String shipId, double quantityKg,
                                               String reactorFuelId) {
        return queue(state, shipId, null, StationServiceOrder.ServiceType.STATION_FUEL, reactorFuelId,
                quantityKg, Map.of());
    }

    public static GameState queueSupplyRestock(GameState state, String shipId, String materialId, double quantityKg) {
        return queueSupplyRestock(state, shipId, null, materialId, quantityKg);
    }

    public static GameState queueSupplyRestock(GameState state, String shipId, String sourceId,
                                                String materialId, double quantityKg) {
        if (materialId == null || materialId.isBlank()) return state;
        return queueSupplyRestock(state, shipId, sourceId, Map.of(materialId, quantityKg));
    }

    public static GameState queueSupplyRestock(GameState state, String shipId, String sourceId,
                                                Map<String, Double> materialsKg) {
        if (!canQueueSupplyRestock(state, shipId, sourceId, materialsKg)) return state;
        var orders = new ArrayList<>(state.stationServiceOrders());
        for (int index = 0; index < orders.size(); index++) {
            StationServiceOrder order = orders.get(index);
            if (!order.shipId().equals(shipId)) continue;
            orders.set(index, order.addRequestedMaterials(materialsKg));
            return state.withStationServiceOrders(orders);
        }
        var berth = berthForShip(state, shipId, StationServiceOrder.ServiceType.SUPPLY_RESTOCK);
        if (berth == null) return state;
        return queue(state, shipId, resolveSourceId(sourceId, null, berth), StationServiceOrder.ServiceType.SUPPLY_RESTOCK,
                null, 0, materialsKg);
    }

    private static String resolveSourceId(String sourceId, StationServiceOrder existing, ServiceBerth berth) {
        if (sourceId != null) return sourceId;
        return existing == null ? berth.station().id() : existing.sourceId();
    }

    private static GameState queue(GameState state, String shipId, String sourceId,
                                  StationServiceOrder.ServiceType type,
                                  String reactorFuelId,
                                  double fuelKg, Map<String, Double> materialsKg) {
        if (state == null || shipId == null || type == null || sourceId != null && sourceId.isBlank()
                || !validRequest(type, fuelKg, materialsKg)
                || !canQueue(state, shipId, type)) return state;
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        if (fleet == null || fleet.ships().stream().noneMatch(ship -> ship.id().equals(shipId))) return state;
        var ship = fleet.ships().stream().filter(item -> item.id().equals(shipId)).findFirst().orElseThrow();
        var berth = berthForShip(state, shipId, type);
        if (berth == null) return state;
        String resolvedSource = sourceId == null ? berth.station().id() : sourceId;
        var order = new StationServiceOrder("station-service-" + UUID.randomUUID(), ship.ownerEntityId(),
                berth.station().id(), resolvedSource, shipId, type, reactorFuelId, fuelKg, 0, materialsKg, Map.of(), 0, 0, 0,
                StationServiceOrder.Phase.QUEUED, false, "", state.turn());
        var orders = new ArrayList<>(state.stationServiceOrders());
        orders.add(order);
        return state.withStationServiceOrders(orders);
    }

    private static boolean validRequest(StationServiceOrder.ServiceType type, double fuelKg,
                                        Map<String, Double> materialsKg) {
        if (!Double.isFinite(fuelKg) || fuelKg < 0 || materialsKg == null) return false;
        boolean fuelRequired = type != StationServiceOrder.ServiceType.SUPPLY_RESTOCK;
        if (fuelRequired && fuelKg <= 0 || !fuelRequired && fuelKg != 0) return false;
        return materialsKg.entrySet().stream().allMatch(entry -> entry.getKey() != null
                && !entry.getKey().isBlank() && entry.getValue() != null
                && Double.isFinite(entry.getValue()) && entry.getValue() > 0);
    }

    public static GameState processDay(GameState state, MarketPurchaseQueue marketPurchases) {
        if (state == null || state.stationServiceOrders().isEmpty()) return state;
        var orders = new ArrayList<StationServiceOrder>();
        var berthHoursRemaining = new HashMap<String, Double>();
        var sorted = state.stationServiceOrders().stream().sorted(Comparator.comparingLong(StationServiceOrder::createdTurn)
                .thenComparing(StationServiceOrder::id)).toList();
        int offset = Math.floorMod(state.turn(), sorted.size());
        var rotating = new ArrayList<StationServiceOrder>(sorted.size());
        rotating.addAll(sorted.subList(offset, sorted.size()));
        rotating.addAll(sorted.subList(0, offset));
        GameState current = state;
        for (var original : rotating) {
            var result = advance(current, original, berthHoursRemaining, marketPurchases);
            current = result.state();
            if (result.order() != null) orders.add(result.order());
        }
        return current.withStationServiceOrders(orders);
    }

    private record AdvanceResult(GameState state, StationServiceOrder order) {}

    private static AdvanceResult progress(GameState state, StationServiceOrder order,
            Map<String, Double> berthHoursRemaining, String key, double availableHours,
            double propellant, Map<String, Double> materials, double dockingHours,
            double transferHours, double undockingHours, StationServiceOrder.Phase phase) {
        berthHoursRemaining.put(key, Math.max(0, availableHours));
        var progressed = order.resumed().withProgress(propellant, materials, dockingHours,
                transferHours, undockingHours, phase);
        return new AdvanceResult(state, progressed);
    }

    private static boolean hasRemaining(StationServiceOrder order, double propellant,
                                        Map<String, Double> materials) {
        if (order.serviceType() != StationServiceOrder.ServiceType.SUPPLY_RESTOCK)
            return propellant + EPSILON < order.requestedPropellantKg();
        return order.requestedMaterialsKg().entrySet().stream().anyMatch(entry ->
                materials.getOrDefault(entry.getKey(), 0.0) + EPSILON < entry.getValue());
    }

    private static double remainingAmount(StationServiceOrder order, double propellant,
                                          Map<String, Double> materials) {
        if (order.serviceType() != StationServiceOrder.ServiceType.SUPPLY_RESTOCK)
            return Math.max(0, order.requestedPropellantKg() - propellant);
        return order.requestedMaterialsKg().entrySet().stream().mapToDouble(entry -> Math.max(0,
                entry.getValue() - materials.getOrDefault(entry.getKey(), 0.0))).sum();
    }

    private static AdvanceResult advance(GameState state, StationServiceOrder original,
            Map<String, Double> berthHoursRemaining,
            MarketPurchaseQueue marketPurchases) {
        var berth = berthForOrder(state, original, berthHoursRemaining);
        if (berth == null)
            return new AdvanceResult(state, pause(original, "Waiting for the ship and service berth to be available"));
        var order = (original.paused() ? original.resumed() : original).assignedTo(berth.module().id());
        if (!validAtBerth(state, order, berth))
            return new AdvanceResult(state, pause(order, "Waiting for the ship and service berth to be available"));
        String key = original.stationId() + ":" + berth.module().id();
        double availableHours = berthHoursRemaining.computeIfAbsent(key, ignored -> HOURS_PER_DAY);
        int shipSlots = StationDockingCapacity.shipFitSlots(state, ship(state, order.shipId()));
        double handlingHours = berth.rates().dockingHoursPerShipSlot() * shipSlots;
        double dockingHours = order.dockingHoursCompleted();
        double undockingHours = order.undockingHoursCompleted();
        double propellant = order.transferredPropellantKg();
        Map<String, Double> materials = new HashMap<>(order.transferredMaterialsKg());
        double workedHours = order.transferHoursCompleted();
        double movedToday = 0;
        GameState current = state;

        if (order.phase() == StationServiceOrder.Phase.QUEUED || order.phase() == StationServiceOrder.Phase.DOCKING) {
            double work = Math.min(availableHours, Math.max(0, handlingHours - dockingHours));
            dockingHours += work;
            availableHours -= work;
            if (dockingHours + EPSILON < handlingHours)
                return progress(current, order, berthHoursRemaining, key, availableHours, propellant, materials,
                        dockingHours, workedHours, undockingHours, StationServiceOrder.Phase.DOCKING);
        }

        boolean remaining = hasRemaining(order, propellant, materials);
        if (remaining && availableHours > EPSILON) {
            double rate = order.serviceType() == StationServiceOrder.ServiceType.SUPPLY_RESTOCK
                    ? berth.rates().cargoTransferKgPerHour() : berth.rates().fuelTransferKgPerHour();
            double requested = Math.min(remainingAmount(order, propellant, materials), availableHours * rate);
            double before = ship(current, order.shipId()).currentFuelKg();
            if (requested > EPSILON && order.serviceType() != StationServiceOrder.ServiceType.SUPPLY_RESTOCK) {
                current = order.serviceType() == StationServiceOrder.ServiceType.MARKET_REFUEL
                        ? ShipFueling.refuelUpTo(current, order.shipId(), order.sourceId(), requested,
                                order.reactorFuelId(), marketPurchases)
                        : MiningStationFueling.refuel(current, order.stationId(), order.shipId(), requested,
                                order.reactorFuelId());
            }
            double transferred;
            if (order.serviceType() == StationServiceOrder.ServiceType.SUPPLY_RESTOCK) {
                var result = restock(current, order, materials, requested);
                current = result.state(); materials = result.materials(); transferred = result.transferredKg();
            } else {
                transferred = Math.max(0, ship(current, order.shipId()).currentFuelKg() - before);
                propellant += transferred;
            }
            movedToday = transferred;
            double serviceHours = rate <= 0 ? 0 : transferred / rate;
            workedHours += serviceHours;
            availableHours = Math.max(0, availableHours - serviceHours);
        }
        if (hasRemaining(order, propellant, materials)) {
            StationServiceOrder progressed = order.resumed().withProgress(propellant, materials, dockingHours,
                    workedHours, undockingHours, StationServiceOrder.Phase.TRANSFERRING);
            berthHoursRemaining.put(key, availableHours);
            return new AdvanceResult(current, movedToday > EPSILON ? progressed
                    : pause(progressed, "Waiting for available stock, funds or transfer capacity"));
        }

        double undockWork = Math.min(availableHours, Math.max(0, handlingHours - undockingHours));
        undockingHours += undockWork;
        availableHours -= undockWork;
        berthHoursRemaining.put(key, availableHours);
        if (undockingHours + EPSILON >= handlingHours) return new AdvanceResult(current, null);
        return progress(current, order, berthHoursRemaining, key, availableHours, propellant, materials,
                dockingHours, workedHours, undockingHours, StationServiceOrder.Phase.UNDOCKING);
    }

    private record RestockResult(GameState state, Map<String, Double> materials, double transferredKg) {}

    private static RestockResult restock(GameState state, StationServiceOrder order,
            Map<String, Double> transferred, double budget) {
        GameState current = state;
        double moved = 0;
        var unavailable = new java.util.HashSet<String>();
        while (budget > EPSILON) {
            Map<String, Double> remaining = order.requestedMaterialsKg().entrySet().stream()
                    .filter(entry -> !unavailable.contains(entry.getKey()))
                    .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
                            entry -> Math.max(0, entry.getValue() - transferred.getOrDefault(entry.getKey(), 0.0))));
            double totalRemaining = remaining.values().stream().mapToDouble(Double::doubleValue).sum();
            if (totalRemaining <= EPSILON) break;
            double roundBudget = budget;
            double roundMoved = 0;
            for (var entry : remaining.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
                double amount = Math.min(entry.getValue(), roundBudget * entry.getValue() / totalRemaining);
                if (amount <= EPSILON) continue;
                double before = supplyStock(current, order.shipId(), entry.getKey());
                current = ShipSupplyStorage.buy(current, order.shipId(), order.sourceId(), entry.getKey(), amount);
                double actual = Math.max(0, supplyStock(current, order.shipId(), entry.getKey()) - before);
                if (actual > EPSILON) {
                    transferred.merge(entry.getKey(), actual, Double::sum);
                    budget -= actual; moved += actual; roundMoved += actual;
                }
                if (actual + EPSILON < amount) unavailable.add(entry.getKey());
            }
            if (roundMoved <= EPSILON) break;
        }
        return new RestockResult(current, Map.copyOf(transferred), moved);
    }

    private static boolean validAtBerth(GameState state, StationServiceOrder order, ServiceBerth berth) {
        var fleet = ShipMiningProcessor.fleet(state, order.shipId());
        var ship = ship(state, order.shipId());
        if (berth == null || fleet == null || ship == null || !order.stationId().equals(berth.station().id())
                || !fleet.ownerEntityId().equals(order.ownerEntityId()) || !ship.ownerEntityId().equals(order.ownerEntityId())
                || !berth.station().ownerEntityId().equals(order.ownerEntityId())
                || !fleet.location().stationaryAt(FleetLocation.Site.docked(order.stationId()))) return false;
        boolean fuelRequired = order.serviceType() != StationServiceOrder.ServiceType.SUPPLY_RESTOCK;
        boolean cargoRequired = !order.requestedMaterialsKg().isEmpty();
        return (!fuelRequired || berth.rates().fuelTransferKgPerHour() > 0)
                && (!cargoRequired || berth.rates().cargoTransferKgPerHour() > 0);
    }

    private static ServiceBerth berthForShip(GameState state, String shipId,
            StationServiceOrder.ServiceType serviceType) {
        List<ServiceBerth> berths = eligibleBerths(state, shipId, serviceType);
        return berths.isEmpty() ? null : berths.getFirst();
    }

    private static ServiceBerth berthForOrder(GameState state, StationServiceOrder order,
            Map<String, Double> berthHoursRemaining) {
        List<ServiceBerth> berths = eligibleBerths(state, order.shipId(), order.serviceType()).stream()
                .filter(berth -> order.stationId().equals(berth.station().id())).toList();
        if (!order.berthModuleId().isBlank()) {
            ServiceBerth assigned = berths.stream().filter(berth ->
                    order.berthModuleId().equals(berth.module().id())).findFirst().orElse(null);
            if (assigned != null) return assigned;
            boolean moduleStillInstalled = state.orbitalStations().stream()
                    .filter(station -> order.stationId().equals(station.id()))
                    .flatMap(station -> station.modules().stream())
                    .anyMatch(module -> order.berthModuleId().equals(module.id()));
            if (moduleStillInstalled) return null;
        }
        return berths.stream().max(Comparator
                .comparingDouble((ServiceBerth berth) -> berthHoursRemaining.getOrDefault(
                        berth.station().id() + ":" + berth.module().id(), HOURS_PER_DAY))
                .thenComparing(berth -> berth.module().id(), Comparator.reverseOrder())).orElse(null);
    }

    private static List<ServiceBerth> eligibleBerths(GameState state, String shipId,
            StationServiceOrder.ServiceType serviceType) {
        if (state == null || shipId == null || serviceType == null) return List.of();
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        var ship = ship(state, shipId);
        if (fleet == null || ship == null) return List.of();
        var station = state.orbitalStations().stream().filter(item -> item.systemId().equals(fleet.currentSystemId())
                && fleet.location().stationaryAt(FleetLocation.Site.docked(item.id()))).findFirst().orElse(null);
        if (!StationDockingCapacity.hasDockingService(station)) return List.of();
        int shipSlots = StationDockingCapacity.shipFitSlots(state, ship);
        var hangars = station.modules().stream().filter(StationModule::isOnline)
                .filter(module -> isHangar(module) && module.shipBerthCapacitySlots() >= shipSlots)
                .filter(module -> supports(effectiveServiceRates(state, station, module), serviceType))
                .sorted(Comparator.comparingInt(StationModule::shipBerthCapacitySlots)
                        .thenComparing(StationModule::id)).toList();
        List<StationModule> modules = hangars;
        if (modules.isEmpty() && serviceType == StationServiceOrder.ServiceType.SUPPLY_RESTOCK)
            modules = station.modules().stream().filter(item -> item.isOnline()
                    && StationModule.TYPE_DOCKING_PORT.equalsIgnoreCase(item.type()))
                    .filter(item -> supports(effectiveServiceRates(state, station, item), serviceType))
                    .sorted(Comparator.comparing(StationModule::id))
                    .toList();
        return modules.stream().map(module -> new ServiceBerth(station, module,
                effectiveServiceRates(state, station, module))).toList();
    }

    private static boolean isHangar(StationModule module) {
        return StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(module.type())
                || StationModule.TYPE_MILITARY_HANGAR.equalsIgnoreCase(module.type());
    }

    private static boolean supports(StationServiceRates rates, StationServiceOrder.ServiceType serviceType) {
        return serviceType == StationServiceOrder.ServiceType.SUPPLY_RESTOCK
                ? rates.cargoTransferKgPerHour() > 0 : rates.fuelTransferKgPerHour() > 0;
    }

    private static ShipInstance ship(GameState state, String shipId) {
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        return fleet == null ? null : fleet.ships().stream().filter(item -> item.id().equals(shipId)).findFirst().orElse(null);
    }

    private static double supplyStock(GameState state, String shipId, String materialId) {
        ShipInstance ship = ship(state, shipId);
        return ship == null ? 0 : ship.supplyState().materialsKg().getOrDefault(materialId, 0.0);
    }

    private static StationServiceOrder pause(StationServiceOrder order, String reason) {
        return order.paused() && reason.equals(order.pauseReason()) ? order : order.paused(reason);
    }
}

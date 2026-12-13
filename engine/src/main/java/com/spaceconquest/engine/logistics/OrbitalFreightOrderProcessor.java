package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.industry.MaterialGradePolicy;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreTransfers;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.OrbitalAtmospherePolicy;
import com.spaceconquest.engine.macrostructure.OrbitalHouseholdSupplyPolicy;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.LocalTravel;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipMiningProcessor;
import com.spaceconquest.engine.ship.ShipPayloadCapacity;
import com.spaceconquest.engine.ship.ShipPowerForecast;
import com.spaceconquest.engine.ship.StationDockingCapacity;
import com.spaceconquest.engine.market.MarketPurchaseQueue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Runs persistent shuttle orders for construction projects and orbital station provisions. */
public final class OrbitalFreightOrderProcessor {
    private static final Map<String, Race> RACES = loadRaces();
    private OrbitalFreightOrderProcessor() { }

    public static GameState beforeFleetMovement(GameState state, MarketPurchaseQueue purchases) {
        GameState current = state;
        for (var prior : ordered(state)) {
            var order = find(current, prior.shipId());
            if (order == null) continue;
            current = advance(current, order, purchases);
        }
        return current;
    }

    /** Applies port charging before the daily ship-power budget is consumed. */
    public static GameState chargeAtPortsBeforePowerTick(GameState state) {
        GameState current = state;
        for (var prior : ordered(state)) {
            var order = find(current, prior.shipId());
            if (order == null || order.phase() == OrbitalFreightOrder.Phase.MONITORING) continue;
            Fleet fleet = fleet(current, order.shipId());
            if (fleet == null || fleet.location().inTransit()) continue;
            FleetLocation.Site destination = chargingDestination(current, order);
            if (destination == null) continue;
            String portId = fleet.location().current().entityId();
            boolean prepareRoundTrip = order.mission() == OrbitalFreightOrder.Mission.STATION_RESUPPLY
                    && order.phase() == OrbitalFreightOrder.Phase.TO_SOURCE;
            current = OrbitalFreightBatteryCharging.prepare(current, fleet, portId, destination,
                    prepareRoundTrip).state();
        }
        return current;
    }

    private static FleetLocation.Site chargingDestination(GameState state, OrbitalFreightOrder order) {
        return switch (order.phase()) {
            case TO_SOURCE, RETURNING -> sourceSite(state, order);
            case LOADING, TO_DESTINATION -> destinationSite(order);
            case MONITORING -> null;
        };
    }

    public static GameState afterFleetMovement(GameState state) {
        GameState current = state;
        for (var prior : ordered(state)) {
            var order = find(current, prior.shipId());
            if (order == null) continue;
            Fleet fleet = fleet(current, order.shipId());
            if (fleet == null) continue;
            if (order.phase() == OrbitalFreightOrder.Phase.TO_SOURCE && atSource(current, order, fleet))
                current = replace(current, order.withPhase(OrbitalFreightOrder.Phase.LOADING,
                        "At the source; preparing the next shipment."));
            else if (order.phase() == OrbitalFreightOrder.Phase.TO_DESTINATION && atDestination(current, order, fleet))
                current = unload(current, order, fleet);
            else if (order.phase() == OrbitalFreightOrder.Phase.RETURNING && atSource(current, order, fleet))
                current = finishReturn(current, order);
        }
        return current;
    }

    private static GameState advance(GameState state, OrbitalFreightOrder order,
                                     MarketPurchaseQueue purchases) {
        Fleet fleet = fleet(state, order.shipId());
        OrbitalStation destination = station(state, order.destinationStationId());
        if (fleet == null || destination == null || !destination.systemId().equals(fleet.currentSystemId()))
            return replace(state, order.withPhase(order.phase(), "Waiting for the ship or destination station."));
        if (!StationDockingCapacity.hasDockingService(destination))
            return replace(state, order.withPhase(order.phase(),
                    "Waiting for destination docking service to be restored."));
        if (order.mission() == OrbitalFreightOrder.Mission.CONSTRUCTION && project(state, order) == null)
            return remove(state, order.shipId());
        return switch (order.phase()) {
            case MONITORING -> monitor(state, order, fleet, destination);
            case TO_SOURCE -> atSource(state, order, fleet) ? replace(state, order.withPhase(
                    OrbitalFreightOrder.Phase.LOADING, "At the source; preparing the next shipment."))
                    : departWithPortCharging(state, order, fleet, sourceSite(state, order), purchases);
            case LOADING -> loadAndDispatch(state, order, fleet, destination, purchases);
            case TO_DESTINATION -> atDestination(state, order, fleet) ? unload(state, order, fleet)
                    : fleet.location().inTransit() ? state : departWithPortCharging(state, order, fleet,
                            destinationSite(order), purchases);
            case RETURNING -> atSource(state, order, fleet) ? finishReturn(state, order)
                    : fleet.location().inTransit() ? state : departWithPortCharging(state, order, fleet,
                            sourceSite(state, order), purchases);
        };
    }

    private static GameState departWithPortCharging(GameState state, OrbitalFreightOrder order, Fleet fleet,
            FleetLocation.Site source, MarketPurchaseQueue purchases) {
        String portId = fleet.location().current().entityId();
        boolean topUpForLaterLeg = order.phase() == OrbitalFreightOrder.Phase.TO_SOURCE
                && order.mission() == OrbitalFreightOrder.Mission.STATION_RESUPPLY;
        var charging = OrbitalFreightBatteryCharging.prepare(state, fleet, portId, source, topUpForLaterLeg);
        if (charging.state() != state) {
            Fleet chargedFleet = fleet(charging.state(), order.shipId());
            if (chargedFleet != null && departurePowerReady(charging.state(), chargedFleet, source))
                return depart(charging.state(), order, chargedFleet, source, purchases);
            return replace(charging.state(), order.withPhase(order.phase(),
                    "Charging from port grid power before departure."));
        }
        if (charging.waitingForCharge()) return replace(state, order.withPhase(order.phase(),
                "Waiting for port grid power to charge the shuttle before departure."));
        return depart(state, order, fleet, source, purchases);
    }

    private static boolean departurePowerReady(GameState state, Fleet fleet, FleetLocation.Site destination) {
        LocalTravel.Plan plan = LocalTravel.plan(state, fleet, destination);
        return plan != null && ShipPowerForecast.ready(ShipPowerForecast.departure(state, fleet, destination, plan, null));
    }

    private static GameState monitor(GameState state, OrbitalFreightOrder order, Fleet fleet,
                                     OrbitalStation station) {
        if (order.mission() == OrbitalFreightOrder.Mission.CONSTRUCTION) {
            if (constructionNeeds(state, order).isEmpty()) return remove(state, order.shipId());
            return replace(state, order.withPhase(OrbitalFreightOrder.Phase.LOADING,
                    "Construction materials are still required."));
        }
        var needs = stationNeeds(state, station, order.targetDays());
        double eta = travelDays(state, fleet, destinationSite(order));
        var freightPolicy = OrbitalFreightPolicy.load();
        boolean urgent = !needs.isEmpty() && freightPolicy.shouldLaunch(
                minimumSupplyDays(state, station), order.triggerDays(), eta);
        return urgent ? replace(state, order.withPhase(OrbitalFreightOrder.Phase.LOADING,
                "Station stores reached the resupply trigger."))
                : replace(state, order.withPhase(OrbitalFreightOrder.Phase.MONITORING,
                needs.isEmpty() ? "No current provision demand." : "Station stores remain above the resupply trigger."));
    }

    private static GameState loadAndDispatch(GameState state, OrbitalFreightOrder order, Fleet fleet,
                                             OrbitalStation destination, MarketPurchaseQueue purchases) {
        if (!atSource(state, order, fleet))
            return fleet.location().inTransit() ? state : depart(state, order, fleet,
                    sourceSite(state, order), purchases);
        var ship = ship(fleet, order.shipId());
        var design = design(state, ship);
        var source = hub(state, order.sourceHubId());
        if (ship == null || design == null || source == null)
            return replace(state, order.withPhase(OrbitalFreightOrder.Phase.LOADING,
                    "Waiting for a local cargo market or freight ship."));
        if (!order.cargoManifestKg().isEmpty())
            return launchLoadedManifest(state, order, fleet, ship, source, purchases);
        FreightPreparation preparation = preparePassengerProvisions(state, order, fleet, source);
        if (!preparation.ready()) return replace(preparation.state(), order.withPhase(order.phase(), preparation.message()));
        state = preparation.state();
        fleet = fleet(state, order.shipId());
        ship = ship(fleet, order.shipId());
        design = design(state, ship);
        source = hub(state, order.sourceHubId());
        if (fleet == null || ship == null || design == null || source == null)
            return replace(state, order.withPhase(order.phase(),
                    "Waiting for the local freight ship or market after restocking."));
        Map<String, Double> targetNeeds = order.mission() == OrbitalFreightOrder.Mission.CONSTRUCTION
                ? constructionNeeds(state, order) : stationNeeds(state, destination, order.targetDays());
        if (targetNeeds.isEmpty()) {
            if (order.mission() == OrbitalFreightOrder.Mission.CONSTRUCTION) return remove(state, order.shipId());
            return replace(state, order.withPhase(OrbitalFreightOrder.Phase.MONITORING,
                    "No station stores require replenishment."));
        }
        double holdKg = ShipPayloadCapacity.remainingKg(design, ship);
        double targetLimit = order.mission() == OrbitalFreightOrder.Mission.STATION_RESUPPLY
                ? Math.min(holdKg, destination.remainingCargoCapacityKg()) : holdKg;
        var manifestRequest = pack(targetNeeds, targetLimit);
        if (manifestRequest.isEmpty())
            return replace(state, order.withPhase(OrbitalFreightOrder.Phase.LOADING,
                    "Waiting for freight capacity at the destination station."));
        GameState fueled = prepareRoundTripFuel(state, order, ship, design,
                total(manifestRequest), purchases);
        if (fueled != state) return replace(fueled, order.withPhase(order.phase(),
                "Refueling for the outbound and return legs before loading freight."));
        if (!hasRoundTripFuel(state, order, ship, design, total(manifestRequest)))
            return replace(state, order.withPhase(order.phase(),
                    "Waiting for enough onboard fuel for the full delivery and return trip."));
        var purchase = ConstructionMaterials.buyUpToAtHub(state, source.id(), order.ownerId(),
                manifestRequest, targetLimit, purchases);
        if (purchase.totalKg() <= 1e-6)
            return replace(state, order.withPhase(OrbitalFreightOrder.Phase.LOADING,
                    "Waiting for source stock or owner funds."));
        var cargo = new HashMap<>(ship.storedCargoKg());
        purchase.acquiredSourcesKg().forEach((material, amount) -> cargo.merge(material, amount, Double::sum));
        OreInventory incomingOre = OreTransfers.fromHub(source, purchase.acquiredSourcesKg());
        ShipInstance loaded = ship.withCargo(cargo).withOreInventory(ship.oreInventory().plus(incomingOre).aligned(cargo));
        Fleet loadedFleet = withShip(fleet, loaded);
        GameState purchased = replaceFleet(purchase.state(), loadedFleet);
        double acquiredKg = purchase.acquiredSourcesKg().values().stream().mapToDouble(Double::doubleValue).sum();
        var launch = order.sourceSurfaceLaunch() ? null
                : LaunchService.choose(purchased, source.entityId(), order.ownerId(), acquiredKg,
                        false, false, 0.0);
        if (!order.sourceSurfaceLaunch() && launch == null) {
            var waiting = order.withManifest(purchase.acquiredSourcesKg(),
                    "Purchased freight is aboard; waiting for an available launch service.");
            return replace(purchased, waiting);
        }
        if (order.sourceSurfaceLaunch()) return departWithPortCharging(purchased,
                order.loaded(purchase.acquiredSourcesKg()), loadedFleet, destinationSite(order), purchases);
        GameState lifted = LaunchService.settle(purchased, order.ownerId(), launch, purchases);
        if (lifted.launchActivities().size() == purchased.launchActivities().size())
            return replace(replaceFleet(purchase.state(), loadedFleet), order.withManifest(
                    purchase.acquiredSourcesKg(), "Freight is loaded; waiting for launch settlement."));
        return dispatch(lifted, order.loaded(purchase.acquiredSourcesKg()), purchases);
    }

    private static GameState launchLoadedManifest(GameState state, OrbitalFreightOrder order,
            Fleet fleet, ShipInstance ship, CommercialHub source, MarketPurchaseQueue purchases) {
        double loadedKg = order.cargoManifestKg().entrySet().stream()
                .mapToDouble(entry -> Math.min(entry.getValue(), ship.storedCargoKg()
                        .getOrDefault(entry.getKey(), 0.0))).sum();
        if (loadedKg <= 1e-6) return replace(state, order.withManifest(Map.of(),
                "Loaded manifest is no longer aboard; replanning the shipment."));
        var launch = order.sourceSurfaceLaunch() ? null
                : LaunchService.choose(state, source.entityId(), order.ownerId(), loadedKg,
                        false, false, 0.0);
        if (!order.sourceSurfaceLaunch() && launch == null) return state;
        if (order.sourceSurfaceLaunch()) return departWithPortCharging(state,
                order.loaded(actualManifest(order, ship)), fleet, destinationSite(order), purchases);
        GameState lifted = LaunchService.settle(state, order.ownerId(), launch, purchases);
        if (lifted.launchActivities().size() == state.launchActivities().size()) return state;
        return dispatch(lifted, order.loaded(actualManifest(order, ship)), purchases);
    }

    private static Map<String, Double> actualManifest(OrbitalFreightOrder order, ShipInstance ship) {
        var actual = new HashMap<String, Double>();
        order.cargoManifestKg().forEach((material, amount) -> {
            double loaded = Math.min(amount, ship.storedCargoKg().getOrDefault(material, 0.0));
            if (loaded > 1e-6) actual.put(material, loaded);
        });
        return Map.copyOf(actual);
    }

    private static FreightPreparation preparePassengerProvisions(GameState state, OrbitalFreightOrder order,
            Fleet fleet, CommercialHub source) {
        GameState current = state;
        if (fleet.ships().stream().anyMatch(ship -> ship.passengerCount() > 0)) {
            double days = travelDays(state, fleet, destinationSite(order));
            if (!Double.isFinite(days)) days = 1;
            var result = PassengerPortResupply.prepare(state, fleet, source, Math.max(1, days * 2 + 2));
            if (!result.ready()) return new FreightPreparation(state, false, result.explanation());
            current = result.state();
        }
        Fleet updated = fleet(current, order.shipId());
        GameState powered = com.spaceconquest.engine.ship.ShipPowerResupply.prepareLocal(
                current, updated, destinationSite(order));
        Fleet powerReadyFleet = fleet(powered, order.shipId());
        var charging = OrbitalFreightBatteryCharging.prepare(powered, powerReadyFleet,
                source.entityId(), destinationSite(order));
        if (charging.waitingForCharge()) return new FreightPreparation(powered, false,
                "Waiting for local grid power to charge the shuttle before loading freight.");
        return new FreightPreparation(charging.state(), true, "");
    }

    private static GameState prepareRoundTripFuel(GameState state, OrbitalFreightOrder order,
            ShipInstance ship, ShipDesign design, double freightKg,
            MarketPurchaseQueue purchases) {
        double required = roundTripPropellantKg(state, order, ship, design, freightKg);
        double missing = required - ship.currentFuelKg();
        if (missing <= 1e-6) return state;
        double room = design.fuelCapacityKg() - ship.currentFuelKg();
        if (room <= 1e-6) return state;
        return com.spaceconquest.engine.ship.ShipFueling.refuelUpTo(state, ship.id(),
                order.sourceHubId(), Math.min(room, missing * 1.03), purchases);
    }

    private static boolean hasRoundTripFuel(GameState state, OrbitalFreightOrder order,
            ShipInstance ship, ShipDesign design, double freightKg) {
        return roundTripPropellantKg(state, order, ship, design, freightKg) <= ship.currentFuelKg() + 1e-6;
    }

    static double roundTripPropellantKg(GameState state, OrbitalFreightOrder order,
            ShipInstance ship, ShipDesign design, double freightKg) {
        if (com.spaceconquest.engine.ship.PropulsionCatalog.mainDrive(design.equippedModuleIds()) == null) return 0;
        var cargo = new HashMap<>(ship.storedCargoKg());
        cargo.merge("__planned_freight_mass__", freightKg, Double::sum);
        var loaded = ship.withCargo(cargo);
        var origin = sourceSite(state, order);
        var destination = destinationSite(order);
        double outbound = LocalTravel.requiredPropellantKg(state, design, loaded, origin, destination);
        double returning = LocalTravel.requiredPropellantKg(state, design, ship, destination, origin);
        double total = outbound + returning;
        return Double.isFinite(total) ? total * 1.10 : Double.POSITIVE_INFINITY;
    }

    private static GameState unload(GameState state, OrbitalFreightOrder order, Fleet fleet) {
        if (order.mission() == OrbitalFreightOrder.Mission.CONSTRUCTION)
            return unloadConstruction(state, order, fleet);
        return unloadStation(state, order, fleet);
    }

    private static GameState unloadConstruction(GameState state, OrbitalFreightOrder order, Fleet fleet) {
        var project = project(state, order);
        var ship = ship(fleet, order.shipId());
        if (project == null || ship == null) return replace(state, order.withPhase(
                OrbitalFreightOrder.Phase.RETURNING, "Project ended; returning with any remaining cargo."));
        var allocation = allocate(project, order.cargoManifestKg(), ship.storedCargoKg());
        if (constructionNeeds(state, order).isEmpty())
            return replace(state, order.withPhase(OrbitalFreightOrder.Phase.RETURNING,
                    "Project is complete; returning with surplus cargo."));
        GameState delivered = applyDelivery(state, order, project, fleet, ship, allocation.delivered());
        if (allocation.remainingManifest().isEmpty())
            return replace(delivered, order.withPhase(OrbitalFreightOrder.Phase.RETURNING,
                    "Project materials delivered; returning to source."));
        return replace(delivered, order.withManifest(allocation.remainingManifest(),
                "Waiting at the yard; the project needs more storage or another bill line."));
    }

    private static GameState unloadStation(GameState state, OrbitalFreightOrder order, Fleet fleet) {
        OrbitalStation station = station(state, order.destinationStationId());
        ShipInstance ship = ship(fleet, order.shipId());
        if (station == null || ship == null) return state;
        double room = station.remainingCargoCapacityKg();
        var moved = new HashMap<String, Double>();
        var shipCargo = new HashMap<>(ship.storedCargoKg());
        var stationCargo = new HashMap<>(station.storedCargoKg());
        for (var entry : order.cargoManifestKg().entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            if (room <= 1e-6) break;
            double amount = Math.min(room, Math.min(entry.getValue(), shipCargo.getOrDefault(entry.getKey(), 0.0)));
            if (amount <= 1e-6) continue;
            moved.put(entry.getKey(), amount);
            stationCargo.merge(entry.getKey(), amount, Double::sum);
            reduce(shipCargo, entry.getKey(), amount);
            room -= amount;
        }
        if (moved.isEmpty()) return replace(state, order.withPhase(order.phase(),
                "Station cargo storage is full; waiting for room."));
        var updatedStation = station.withCargo(stationCargo);
        var updatedShip = adjustOre(ship, shipCargo, moved);
        GameState delivered = replaceStation(replaceFleet(state, withShip(fleet, updatedShip)), updatedStation);
        var remaining = subtract(order.cargoManifestKg(), moved);
        if (remaining.isEmpty()) return replace(delivered, order.withPhase(
                OrbitalFreightOrder.Phase.RETURNING, "Station provisions delivered; returning to source."));
        return replace(delivered, order.withManifest(remaining, "Waiting for station storage capacity."));
    }

    private static GameState finishReturn(GameState state, OrbitalFreightOrder order) {
        if (order.mission() == OrbitalFreightOrder.Mission.CONSTRUCTION && constructionNeeds(state, order).isEmpty())
            return remove(state, order.shipId());
        if (order.mission() == OrbitalFreightOrder.Mission.STATION_RESUPPLY)
            return replace(state, order.returned());
        return replace(state, order.returned());
    }

    private static GameState dispatch(GameState state, OrbitalFreightOrder order,
                                      MarketPurchaseQueue purchases) {
        return depart(state, order, fleet(state, order.shipId()), destinationSite(order), purchases);
    }

    private static GameState depart(GameState state, OrbitalFreightOrder order, Fleet fleet,
                                    FleetLocation.Site destination, MarketPurchaseQueue purchases) {
        if (fleet == null || fleet.location().inTransit() || destination == null) return state;
        if (destination.kind() == FleetLocation.Kind.DOCKED) {
            OrbitalStation station = station(state, destination.entityId());
            if (station == null || !StationDockingCapacity.hasBerth(state, station, fleet))
                return replace(state, order.withPhase(order.phase(),
                        "Waiting for destination docking service or an available berth."));
        }
        LocalTravel.Plan plan = LocalTravel.plan(state, fleet, destination);
        if (plan == null || !ShipPowerForecast.ready(ShipPowerForecast.departure(state, fleet, destination, plan, null)))
            return replace(state, order.withPhase(order.phase(), "Waiting for a valid powered travel plan."));
        if (order.sourceSurfaceLaunch() && fleet.location().stationaryAt(sourceSite(state, order))) {
            var launch = LocalTravel.surfaceLaunchPlan(state, fleet);
            if (launch == null) return replace(state, order.withPhase(order.phase(),
                    "Waiting for an available launch service for the shuttle and its manifest."));
            GameState launched = LaunchService.settle(state, order.ownerId(), launch, purchases);
            if (launched.launchActivities().size() == state.launchActivities().size())
                return replace(state, order.withPhase(order.phase(), "Waiting for launch service funding or capacity."));
            state = launched;
            fleet = fleet(state, order.shipId());
        }
        Fleet departing = LocalTravel.depart(fleet, destination, plan);
        return replaceFleet(replace(state, order), departing);
    }

    private static Map<String, Double> constructionNeeds(GameState state, OrbitalFreightOrder order) {
        var project = project(state, order);
        if (project == null) return Map.of();
        var requirements = remainingBill(project);
        var staged = new HashMap<>(project.stagedMaterialsKg());
        var missing = new HashMap<String, Double>();
        for (var need : sortedNeeds(requirements)) {
            double left = need.getValue();
            for (String candidate : MaterialGradePolicy.qualifyingMaterialIds(need.getKey(), MaterialGradePolicy.catalog())) {
                double used = Math.min(left, staged.getOrDefault(candidate, 0.0));
                if (used > 0) staged.put(candidate, staged.get(candidate) - used);
                left -= used;
                if (left <= 1e-6) break;
            }
            if (left > 1e-6) missing.put(need.getKey(), left);
        }
        return Map.copyOf(missing);
    }

    private static Map<String, Double> remainingBill(ConstructionDeploymentProject project) {
        var remaining = new HashMap<String, Double>();
        project.requiredMaterialsKg().forEach((id, amount) -> {
            double left = amount - project.consumedMaterialsKg().getOrDefault(id, 0.0);
            if (left > 1e-6) remaining.put(id, left);
        });
        return remaining;
    }

    static Map<String, Double> stationNeeds(GameState state, OrbitalStation station, double stockDays) {
        var needs = new HashMap<String, Double>();
        var household = OrbitalHouseholdSupplyPolicy.resupplyStatus(station, RACES, state.householdAccounts());
        household.forEach(reserve -> {
            if (reserve.netDailyLossKg() <= 1e-9) return;
            double target = reserve.netDailyLossKg() * stockDays;
            double missing = Math.max(0, target - reserve.stockKg());
            if (missing > 1e-6) needs.merge(reserve.materialId(), missing, Double::sum);
        });
        com.spaceconquest.engine.macrostructure.OrbitalStationMaintenance.dailyMaterialRequirements(station)
                .forEach((material, dailyKg) -> {
                    double target = dailyKg * stockDays;
                    double stock = station.storedCargoKg().getOrDefault(material, 0.0);
                    double missing = Math.max(0, target - stock);
                    if (missing > 1e-6) needs.merge(material, missing, Double::sum);
                });
        var gases = OrbitalAtmospherePolicy.resupplyStatus(station, RACES);
        gases.forEach(reserve -> {
            if (reserve.dailyUseKg() <= 1e-9) return;
            double usable = reserve.cabinKg() + reserve.cargoKg() - reserve.minimumCabinKg();
            double target = reserve.dailyUseKg() * stockDays;
            double missing = Math.max(0, target - usable);
            if (missing > 1e-6) needs.merge(reserve.materialId(), missing, Double::sum);
        });
        return Map.copyOf(needs);
    }

    static double minimumSupplyDays(GameState state, OrbitalStation station) {
        double householdDays = OrbitalHouseholdSupplyPolicy.resupplyStatus(station, RACES,
                        state.householdAccounts()).stream().filter(reserve -> reserve.netDailyLossKg() > 1e-9)
                .mapToDouble(OrbitalHouseholdSupplyPolicy.ProvisionReserve::daysRemaining)
                .min().orElse(Double.POSITIVE_INFINITY);
        double atmosphereDays = OrbitalAtmospherePolicy.resupplyStatus(station, RACES).stream()
                .filter(reserve -> reserve.dailyUseKg() > 1e-9)
                .mapToDouble(OrbitalAtmospherePolicy.GasReserve::daysUntilMinimum)
                .min().orElse(Double.POSITIVE_INFINITY);
        double maintenanceDays = com.spaceconquest.engine.macrostructure.OrbitalStationMaintenance
                .dailyMaterialRequirements(station).entrySet().stream()
                .filter(entry -> entry.getValue() > 1e-9)
                .mapToDouble(entry -> station.storedCargoKg().getOrDefault(entry.getKey(), 0.0) / entry.getValue())
                .min().orElse(Double.POSITIVE_INFINITY);
        return Math.min(Math.min(householdDays, atmosphereDays), maintenanceDays);
    }

    private static DeliveryAllocation allocate(ConstructionDeploymentProject project,
            Map<String, Double> manifest, Map<String, Double> shipCargo) {
        var staged = new HashMap<>(project.stagedMaterialsKg());
        var cargo = new HashMap<String, Double>();
        manifest.forEach((material, amount) -> cargo.put(material,
                Math.min(amount, shipCargo.getOrDefault(material, 0.0))));
        var delivered = new HashMap<String, Double>();
        for (var need : sortedNeeds(remainingBill(project))) {
            double left = need.getValue();
            var candidates = MaterialGradePolicy.qualifyingMaterialIds(need.getKey(), MaterialGradePolicy.catalog());
            for (String candidate : candidates) {
                double stagedUse = Math.min(left, staged.getOrDefault(candidate, 0.0));
                if (stagedUse > 0) staged.put(candidate, staged.get(candidate) - stagedUse);
                left -= stagedUse;
                double shipUse = Math.min(left, cargo.getOrDefault(candidate, 0.0));
                if (shipUse > 0) {
                    delivered.merge(candidate, shipUse, Double::sum);
                    cargo.put(candidate, cargo.get(candidate) - shipUse);
                }
                left -= shipUse;
                if (left <= 1e-6) break;
            }
        }
        return new DeliveryAllocation(Map.copyOf(delivered), subtract(manifest, delivered));
    }

    private static GameState applyDelivery(GameState state, OrbitalFreightOrder order,
            ConstructionDeploymentProject project, Fleet fleet, ShipInstance ship,
            Map<String, Double> delivered) {
        if (delivered.isEmpty()) return state;
        var staged = new HashMap<>(project.stagedMaterialsKg());
        delivered.forEach((material, amount) -> staged.merge(material, amount, Double::sum));
        var movedOre = OreInventory.empty();
        for (var entry : delivered.entrySet()) {
            double before = ship.storedCargoKg().getOrDefault(entry.getKey(), 0.0);
            movedOre = movedOre.plus(ship.oreInventory().take(entry.getKey(), entry.getValue(), before));
        }
        var cargo = new HashMap<>(ship.storedCargoKg());
        delivered.forEach((material, amount) -> reduce(cargo, material, amount));
        ShipInstance updatedShip = adjustOre(ship, cargo, delivered);
        ConstructionDeploymentProject updatedProject = project.withDeliveryState(false, staged,
                project.recyclableMaterialsKg(), project.recoveredOreInventory().plus(movedOre));
        GameState updated = state.toBuilder().constructionProjects(state.constructionProjects().stream()
                .map(item -> item.projectId().equals(project.projectId()) ? updatedProject : item).toList()).build();
        return replaceFleet(updated, withShip(fleet, updatedShip));
    }

    private static ShipInstance adjustOre(ShipInstance ship, Map<String, Double> cargo,
                                         Map<String, Double> moved) {
        var ore = ship.oreInventory();
        for (var entry : moved.entrySet()) {
            double before = ship.storedCargoKg().getOrDefault(entry.getKey(), 0.0);
            if (ore.massKg(entry.getKey()) > 1e-9)
                ore = ore.remove(entry.getKey(), entry.getValue(), before);
        }
        return ship.withCargo(cargo).withOreInventory(ore);
    }

    private static Map<String, Double> pack(Map<String, Double> needs, double capacity) {
        var remaining = new HashMap<>(needs);
        var packed = new HashMap<String, Double>();
        double room = Math.max(0, capacity);
        while (room > 1e-6 && !remaining.isEmpty()) {
            double total = total(remaining);
            if (total <= 1e-6) break;
            double currentRoom = room;
            var tranche = new HashMap<String, Double>();
            remaining.forEach((material, amount) -> {
                double share = Math.min(amount, currentRoom * amount / total);
                if (share > 1e-6) tranche.put(material, share);
            });
            if (tranche.isEmpty()) break;
            double moved = total(tranche);
            tranche.forEach((material, amount) -> {
                packed.merge(material, amount, Double::sum);
                double left = remaining.get(material) - amount;
                if (left <= 1e-6) remaining.remove(material); else remaining.put(material, left);
            });
            room -= moved;
        }
        return Map.copyOf(packed);
    }

    private static boolean atSource(GameState state, OrbitalFreightOrder order, Fleet fleet) {
        return !fleet.location().inTransit() && fleet.location().stationaryAt(sourceSite(state, order));
    }

    private static boolean atDestination(GameState state, OrbitalFreightOrder order, Fleet fleet) {
        OrbitalStation station = station(state, order.destinationStationId());
        return StationDockingCapacity.hasDockingService(station)
                && StationDockingCapacity.fleetHasStationBerths(state, fleet, station.id());
    }

    private static FleetLocation.Site sourceSite(GameState state, OrbitalFreightOrder order) {
        CommercialHub hub = hub(state, order.sourceHubId());
        if (hub == null) return null;
        return order.sourceSurfaceLaunch() ? FleetLocation.Site.surface(hub.entityId())
                : FleetLocation.Site.orbit(hub.entityId());
    }

    private static FleetLocation.Site destinationSite(OrbitalFreightOrder order) {
        return FleetLocation.Site.docked(order.destinationStationId());
    }

    private static double travelDays(GameState state, Fleet fleet, FleetLocation.Site destination) {
        var plan = LocalTravel.plan(state, fleet, destination);
        return plan == null ? Double.POSITIVE_INFINITY : plan.days();
    }

    private static List<Map.Entry<String, Double>> sortedNeeds(Map<String, Double> needs) {
        return needs.entrySet().stream().sorted(Comparator
                .<Map.Entry<String, Double>>comparingInt(entry -> MaterialGradePolicy.minimumGrade(
                        entry.getKey(), MaterialGradePolicy.catalog())).reversed()
                .thenComparing(Map.Entry::getKey)).toList();
    }

    private static double total(Map<String, Double> values) {
        return values.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private static Map<String, Double> merge(Map<String, Double> first, Map<String, Double> second) {
        var result = new HashMap<>(first);
        second.forEach((material, amount) -> result.merge(material, amount, Double::sum));
        return Map.copyOf(result);
    }

    private static Map<String, Double> subtract(Map<String, Double> from, Map<String, Double> by) {
        var result = new HashMap<>(from);
        by.forEach((material, amount) -> {
            double left = result.getOrDefault(material, 0.0) - amount;
            if (left <= 1e-6) result.remove(material); else result.put(material, left);
        });
        return Map.copyOf(result);
    }

    private static void reduce(Map<String, Double> values, String id, double amount) {
        double left = values.getOrDefault(id, 0.0) - amount;
        if (left <= 1e-6) values.remove(id); else values.put(id, left);
    }

    private static List<OrbitalFreightOrder> ordered(GameState state) {
        return state.orbitalFreightOrders().stream().sorted(Comparator.comparing(OrbitalFreightOrder::shipId)).toList();
    }

    private static OrbitalFreightOrder find(GameState state, String shipId) {
        return state.orbitalFreightOrders().stream().filter(item -> item.shipId().equals(shipId)).findFirst().orElse(null);
    }

    private static GameState replace(GameState state, OrbitalFreightOrder order) {
        return state.withOrbitalFreightOrders(state.orbitalFreightOrders().stream()
                .map(item -> item.shipId().equals(order.shipId()) ? order : item).toList());
    }

    private static GameState remove(GameState state, String shipId) {
        return state.withOrbitalFreightOrders(state.orbitalFreightOrders().stream()
                .filter(item -> !item.shipId().equals(shipId)).toList());
    }

    private static GameState replaceFleet(GameState state, Fleet fleet) {
        if (state.fleets().stream().anyMatch(item -> item.id().equals(fleet.id())))
            return state.withFleets(state.fleets().stream().map(item -> item.id().equals(fleet.id())
                    ? fleet : item).toList());
        return com.spaceconquest.engine.ship.FleetReturnTravel.replace(state, fleet);
    }

    private static Fleet withShip(Fleet fleet, ShipInstance ship) {
        return fleet.withShips(fleet.ships().stream().map(item -> item.id().equals(ship.id()) ? ship : item).toList());
    }

    private static Fleet fleet(GameState state, String shipId) { return ShipMiningProcessor.fleet(state, shipId); }
    private static ShipInstance ship(Fleet fleet, String shipId) {
        return fleet == null ? null : fleet.ships().stream().filter(item -> item.id().equals(shipId)).findFirst().orElse(null);
    }
    private static ShipDesign design(GameState state, ShipInstance ship) {
        return ship == null ? null : state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
    }
    private static OrbitalStation station(GameState state, String id) {
        return state.orbitalStations().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }
    private static CommercialHub hub(GameState state, String id) {
        return state.commercialHubs().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }
    private static ConstructionDeploymentProject project(GameState state, OrbitalFreightOrder order) {
        return state.constructionProjects().stream().filter(item -> item.projectId().equals(order.projectId())
                && item.targetStationId().equals(order.destinationStationId()) && !item.isCompleted()).findFirst().orElse(null);
    }
    private static Map<String, Race> loadRaces() {
        try {
            return DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(Race::id, race -> race));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static GameState replaceStation(GameState state, OrbitalStation station) {
        return state.toBuilder().orbitalStations(state.orbitalStations().stream()
                .map(item -> item.id().equals(station.id()) ? station : item).toList()).build();
    }

    private record FreightPreparation(GameState state, boolean ready, String message) { }
    private record DeliveryAllocation(Map<String, Double> delivered, Map<String, Double> remainingManifest) { }
}

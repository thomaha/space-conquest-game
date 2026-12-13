package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.EconomicOwnership;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import java.util.*;

/** Finite deposit extraction after the ordinary daily electrical budget has paid mining work. */
public final class ShipMiningProcessor {
    private static final double SERVICE_DETOUR_FRACTION = .10;
    private static final double SERVICE_DETOUR_FLOOR_METERS = 1_000;
    private record MiningService(FleetLocation.Site site, AsteroidMiningBase base,
                                 com.spaceconquest.engine.macrostructure.OrbitalStation station,
                                 CommercialHub hub, double distanceMeters) {}
    private record CandidateScan(GeologicalDeposit selected, ShipMiningDecision selectedDecision,
                                 ShipMiningDecision skippedDecision) {}
    private ShipMiningProcessor() {}
    public static boolean committed(GameState state, String shipId) {
        var order = state.shipMiningState().orders().get(shipId);
        return order != null && !"Cancelled".equals(order.status());
    }
    public static Fleet fleet(GameState state, String shipId) {
        var fleet = ShipRetirementPlan.fleet(state, shipId);
        if (fleet != null || state == null) return fleet;
        return state.independentShips().stream().filter(item -> shipId.equals(item.id()))
                .map(IndependentShip::asFleetProxy).findFirst().orElse(null);
    }
    public static GeologicalDeposit deposit(GameState state, String id) {
        return id == null ? null : state.geologicalDeposits().stream().filter(item -> id.equals(item.id())).findFirst().orElse(null);
    }
    public static String problem(GameState state, String owner, String shipId, String depositId) {
        var order = state == null ? null : state.shipMiningState().orders().get(shipId);
        return problem(state, owner, shipId, depositId, order == null ? null : order.preferredMaterialId());
    }

    public static String problem(GameState state, String owner, String shipId, String depositId, String preferredMaterialId) {
        var fleet = fleet(state, shipId); var home = EconomicOwnership.empireFor(state, owner);
        var corporation = state == null ? null : state.corporations().stream()
                .filter(value -> owner != null && owner.equals(value.id())).findFirst().orElse(null);
        boolean independentNation = corporation != null && corporation.isIndependentNation();
        var order = state.shipMiningState().orders().get(shipId);
        String selectedId = order != null && depositId.equals(order.depositId()) ? order.selectedDepositId() : null;
        boolean beltSearch = AsteroidBeltFrontier.belt(state, depositId) != null;
        var deposit = deposit(state, beltSearch ? selectedId : depositId);
        var belt = AsteroidBeltFrontier.belt(state, beltSearch ? depositId : deposit == null ? depositId : deposit.planetId());
        if (fleet == null || home == null && !independentNation || !owner.equals(fleet.ownerEntityId())
                || home != null && !owner.equals(home.id()) && !EconomicOwnership.corporationsAllowed(home)) return "Owner unavailable";
        var ship = fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElseThrow();
        var design = FleetSupplySimulation.design(state, ship);
        if (design == null || design.assembly() == null || !owner.equals(ship.ownerEntityId()) || !owner.equals(design.ownerEntityId())
                || ship.currentHullHealth() <= 0 || design.powerProfile() == null) return "Captured mining ship unavailable";
        String body = belt != null ? belt.id() : deposit == null ? null : deposit.planetId();
        if (body == null || deposit == null && !AsteroidBeltFrontier.hasResource(state, belt, preferredMaterialId)
                || deposit != null && (!deposit.isExploitable()
                || !Double.isFinite(deposit.concentrationModifier()) || deposit.concentrationModifier() <= 0)) return "Deposit undiscovered or depleted";
        if (deposit != null && preferredMaterialId != null && !preferredMaterialId.equals(deposit.materialId()))
            return "Target does not match requested resource";
        String system = ConstructionMaterials.systemForBody(state, body);
        var controlledSystems = home != null ? home.controlledSystemIds() : corporation.controlledSystemIds();
        if (system == null || !controlledSystems.contains(system)
                || deposit != null && deposit.ownerEntityId() != null && !deposit.ownerEntityId().isBlank() && !owner.equals(deposit.ownerEntityId())) return "Deposit access unavailable";
        boolean atBelt = belt != null && fleet.location().stationaryAt(FleetLocation.Site.deepSpace(belt.id()));
        boolean atBeltDeposit = belt != null && fleet.location().current().kind() == FleetLocation.Kind.DEEP_SPACE
                && belt.id().equals(beltId(state, fleet.location().current().entityId()));
        boolean atDeposit = deposit != null && atDeposit(state, fleet, deposit);
        boolean atBody = fleet.location().stationaryAt(FleetLocation.Site.deepSpace(body))
                || fleet.location().stationaryAt(FleetLocation.Site.orbit(body))
                || deposit != null && fleet.location().stationaryAt(FleetLocation.Site.surface(body));
        if (!system.equals(fleet.currentSystemId()) || fleet.hasInterstellarOrder() || fleet.location().underway()
                || !(atBelt || atBeltDeposit || atDeposit || atBody)) return "Travel to the deposit first";
        if (ShipRefitPlan.reserved(state, shipId) || fleet.guardOrder() != null || fleet.escortOrder() != null || fleet.interceptOrder() != null
                || !"PASSIVE".equalsIgnoreCase(fleet.fleetStance()) || ship.passengerCount() > 0 || !ship.supplyState().orders().isEmpty()
                || state.shipyardLedger().deployments().containsKey(shipId)
                || state.tradeRoutes().stream().anyMatch(route -> route.carrierCommitted() && route.assignedFreighterIds().contains(shipId))) return "Release other ship commitments first";
        if (!ShipMiningModuleCatalog.researched(design.equippedModuleIds(),
                state.developmentKnowledge().knownIds(state, owner).stream().toList())) return "Mining research unavailable";
        if (hardware(state, design, ship, body).isEmpty()) return "No healthy mining equipment supports this body";
        if (room(design, ship) <= 0) return "Cargo hold full";
        return null;
    }

    private static boolean atDeposit(GameState state, Fleet fleet, GeologicalDeposit deposit) {
        var site = depositSite(state, deposit);
        return site != null && fleet.location().stationaryAt(site);
    }

    private static FleetLocation.Site depositSite(GameState state, GeologicalDeposit deposit) {
        String beltId = beltId(state, deposit.planetId());
        if (beltId == null) return null;
        var belt = AsteroidBeltFrontier.belt(state, beltId);
        var position = deposit.beltPosition() == null ? AsteroidBeltPosition.forDeposit(belt, deposit.id()) : deposit.beltPosition();
        return position == null
                ? FleetLocation.Site.deepSpace(beltId) : FleetLocation.Site.deepSpace(deposit.id());
    }
    private static List<ShipModule> hardware(GameState state, ShipDesign design, ShipInstance ship, String body) {
        var result = new ArrayList<ShipModule>();
        for (int mount = 0; mount < design.assembly().installations().size(); mount++) {
            var module = design.assembly().installations().get(mount).hardware();
            if (module.operationalStats().containsKey("miningRateKgPerTurn") && ship.moduleDamage().condition(mount) > 0 && supports(state, body, module))
                result.add(new ShipModule(module.id(), module.name(), module.slotSize(), module.slotCost(), module.dryMassKg(),
                        module.powerDrawKw() * ship.moduleDamage().condition(mount), 0, 0, module.complexityLevel(), module.materialCostsKg(),
                        Map.of("miningRateKgPerTurn", module.operationalStats().get("miningRateKgPerTurn") * ship.moduleDamage().condition(mount))));
        }
        return result;
    }
    public static boolean supports(GameState state, String body, ShipModule module) {
        double gravity = Double.NaN, diameter = Double.NaN; boolean airless = false;
        for (var system : state.solarSystems()) {
            if (system.asteroidBelts().stream().anyMatch(belt -> body.equals(belt.id()))) return true;
            for (var planet : system.planets()) {
                if (body.equals(planet.id())) { gravity = planet.gravity(); diameter = planet.diameter(); airless = airless(planet.atmosphere()); }
                for (var moon : planet.moons()) if (body.equals(moon.id())) { gravity = moon.gravity(); diameter = moon.diameter(); airless = airless(moon.atmosphere()); }
            }
        }
        return airless && Double.isFinite(gravity) && gravity >= 0 && Double.isFinite(diameter) && diameter > 0
                && gravity <= module.operationalStats().getOrDefault("maximumGravityMps2", 0.0)
                && diameter <= module.operationalStats().getOrDefault("maximumDiameterKm", 0.0);
    }
    private static boolean airless(String value) { return value != null && ("none".equalsIgnoreCase(value) || "vacuum".equalsIgnoreCase(value)); }
    private static double room(ShipDesign design, ShipInstance ship) {
        return ShipPayloadCapacity.remainingKg(design, ship);
    }

    static GameState deliverFullMinersToServicePoints(GameState state) {
        GameState current = state;
        for (var order : state.shipMiningState().orders().values().stream()
                .sorted(Comparator.comparing(ShipMiningOrder::shipId)).toList()) {
            if (!committed(current, order.shipId())) continue;
            var fleet = fleet(current, order.shipId());
            var ship = fleet == null ? null : fleet.ships().stream().filter(item -> order.shipId().equals(item.id())).findFirst().orElse(null);
            var design = ship == null ? null : FleetSupplySimulation.design(current, ship);
            if (ship == null || design == null || room(design, ship) > 1e-6 || fleet == null) continue;
            var service = nearestService(current, order.ownerId(), fleet.currentSystemId(),
                    fleet.location().current(), ship, true);
            if (fleet.location().inTransit()) continue;
            if (service == null) {
                current = withOrder(current, order, order.selectedDepositId(), current.turn(),
                        order.extractedKg(), serviceBlocker(current, order.ownerId(), fleet.currentSystemId(),
                                fleet.location().current(), ship, true));
                continue;
            }
            if (fleet.location().stationaryAt(service.site())) {
                if (service.base() != null && service.base().remainingCapacityKg() > 1e-6)
                    current = unloadOre(current, fleet, ship, service.base());
                else if (service.hub() != null)
                    current = com.spaceconquest.engine.economy.MiningMarketSettlement.sell(current,
                            order.ownerId(), ship.id(), service.hub().id());
                else if (service.station() != null && service.station().remainingCargoCapacityKg() > 1e-6)
                    current = unloadOre(current, fleet, ship, service.station());
            } else current = travel(current, order, fleet, service.site(),
                    "Returning to mining service point: " + serviceName(service));
        }
        return current;
    }

    private static String beltId(GameState state, String targetId) {
        if (AsteroidBeltFrontier.belt(state, targetId) != null) return targetId;
        var deposit = deposit(state, targetId);
        return deposit == null || AsteroidBeltFrontier.belt(state, deposit.planetId()) == null ? null : deposit.planetId();
    }

    private static GameState unloadOre(GameState state, Fleet fleet, ShipInstance ship, AsteroidMiningBase base) {
        var deposits = state.geologicalDeposits().stream().filter(item -> AsteroidBeltFrontier.belt(state, item.planetId()) != null)
                .map(GeologicalDeposit::id).collect(java.util.stream.Collectors.toSet());
        var moved = new ArrayList<OreLot>();
        double space = base.remainingCapacityKg();
        for (var lot : ship.oreInventory().lots()) {
            if (space <= 1e-6) break;
            if (!deposits.contains(lot.originId())) continue;
            double amount = Math.min(space, lot.massKg());
            if (amount > 1e-9) { moved.add(lot.scale(amount / lot.massKg())); space -= amount; }
        }
        if (moved.isEmpty()) return state;
        var transferred = new OreInventory(moved);
        var remainingOre = remaining(ship.oreInventory(), transferred);
        var cargo = new HashMap<>(ship.storedCargoKg());
        for (var lot : moved) cargo.compute(lot.materialId(), (id, value) -> value == null || value <= lot.massKg() + 1e-6
                ? null : value - lot.massKg());
        var updatedShip = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg(), cargo, ship.passengerCount(), ship.passengerRaceId(),
                ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage()).withOreInventory(remainingOre.aligned(cargo));
        var bases = state.asteroidMiningBases().stream().map(item -> item.id().equals(base.id()) ? item.add(transferred) : item).toList();
        return FleetReturnTravel.replace(state.toBuilder().asteroidMiningBases(bases).build(), fleet.withShips(fleet.ships()
                .stream().map(item -> ship.id().equals(item.id()) ? updatedShip : item).toList()));
    }

    private static GameState unloadOre(GameState state, Fleet fleet, ShipInstance ship,
            com.spaceconquest.engine.macrostructure.OrbitalStation station) {
        var deposits = state.geologicalDeposits().stream().filter(item -> AsteroidBeltFrontier.belt(state, item.planetId()) != null)
                .map(GeologicalDeposit::id).collect(java.util.stream.Collectors.toSet());
        var moved = new ArrayList<OreLot>();
        double space = station.remainingCargoCapacityKg();
        for (var lot : ship.oreInventory().lots()) {
            if (space <= 1e-6) break;
            if (!deposits.contains(lot.originId())) continue;
            double amount = Math.min(space, lot.massKg());
            if (amount > 1e-9) { moved.add(lot.scale(amount / lot.massKg())); space -= amount; }
        }
        if (moved.isEmpty()) return state;
        var transferred = new OreInventory(moved);
        var remainingOre = remaining(ship.oreInventory(), transferred);
        var cargo = new HashMap<>(ship.storedCargoKg());
        for (var lot : moved) cargo.compute(lot.materialId(), (id, value) -> value == null || value <= lot.massKg() + 1e-6
                ? null : value - lot.massKg());
        var updatedShip = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg(), cargo, ship.passengerCount(), ship.passengerRaceId(),
                ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage()).withOreInventory(remainingOre.aligned(cargo));
        var stations = state.orbitalStations().stream().map(item -> item.id().equals(station.id())
                ? item.addOre(transferred) : item).toList();
        return FleetReturnTravel.replace(state.toBuilder().orbitalStations(stations).build(), fleet.withShips(fleet.ships()
                .stream().map(item -> ship.id().equals(item.id()) ? updatedShip : item).toList()));
    }

    private static OreInventory remaining(OreInventory source, OreInventory moved) {
        var remaining = new ArrayList<>(source.lots());
        for (var removed : moved.lots()) {
            for (int index = 0; index < remaining.size(); index++) {
                var lot = remaining.get(index);
                if (!lot.materialId().equals(removed.materialId()) || !lot.originId().equals(removed.originId())) continue;
                double mass = lot.massKg() - removed.massKg();
                if (mass <= 1e-9) remaining.remove(index);
                else remaining.set(index, new OreLot(lot.materialId(), lot.originId(), mass, lot.assay()));
                break;
            }
        }
        return new OreInventory(remaining);
    }
    public static double powerKw(GameState state, Fleet fleet, ShipInstance ship) {
        var order = state.shipMiningState().orders().get(ship.id());
        if (order == null || !committed(state, ship.id()) || order.lastWorkedTurn() >= state.turn()
                || problem(state, order.ownerId(), ship.id(), order.depositId()) != null) return 0;
        var target = targetDeposit(state, order);
        if (target != null && depositSite(state, target) != null && !atDeposit(state, fleet, target)) return 0;
        String body = target == null ? order.depositId() : target.planetId();
        return hardware(state, FleetSupplySimulation.design(state, ship), ship, body)
                .stream().mapToDouble(ShipModule::powerDrawKw).sum();
    }
    public static GameState powerAndAdvance(GameState state) {
        return powerAndAdvance(state, null);
    }

    public static GameState powerAndAdvance(GameState state, MarketPurchaseQueue sharedPurchases) {
        state = assignCorporateOrders(state);
        state = deliverFullMinersToServicePoints(state);
        state = refuelMinersAtServicePoints(state, sharedPurchases);
        var powered = state.withFleets(ShipPowerProcessor.advanceDay(state));
        GameState current = selectSearchTargets(powered);
        for (var order : current.shipMiningState().orders().values().stream().sorted(Comparator.comparing(ShipMiningOrder::shipId)).toList()) {
            if (!committed(current, order.shipId()) || order.lastWorkedTurn() >= current.turn()) continue;
            current = advanceOrder(current, order);
        }
        return current;
    }

    private static GameState refuelMinersAtServicePoints(GameState state, MarketPurchaseQueue sharedPurchases) {
        GameState current = state;
        for (var order : state.shipMiningState().orders().values().stream()
                .sorted(Comparator.comparing(ShipMiningOrder::shipId)).toList()) {
            if (!committed(current, order.shipId())) continue;
            var fleet = fleet(current, order.shipId());
            if (fleet == null || fleet.location().inTransit()) continue;
            var ship = fleet.ships().stream().filter(item -> order.shipId().equals(item.id())).findFirst().orElse(null);
            var service = nearestService(current, order.ownerId(), fleet.currentSystemId(),
                    fleet.location().current(), ship, false);
            if (service == null || !fleet.location().stationaryAt(service.site())) continue;
            if (service.base() != null)
                current = AsteroidMiningBaseFueling.refuel(current, service.base().id(), order.shipId(), Double.MAX_VALUE);
            else if (service.station() != null)
                current = MiningStationFueling.refuel(current, service.station().id(), order.shipId(), Double.MAX_VALUE);
            else if (service.hub() != null) {
                double maximum = ShipFuelPurchasePolicy.normalPriceForFullTank(current, ship, service.hub())
                        ? Double.MAX_VALUE : plannedMiningRefillKg(current, order, fleet, ship, service.site());
                current = ShipFueling.refuelUpTo(current, order.shipId(), service.hub().entityId(), maximum,
                        sharedPurchases);
            }
        }
        return current;
    }

    private static MiningService nearestService(GameState state, String ownerId, String systemId,
                                                FleetLocation.Site origin) {
        return nearestService(state, ownerId, systemId, origin, null, false);
    }

    private static MiningService nearestService(GameState state, String ownerId, String systemId,
                                                FleetLocation.Site origin, ShipInstance ship,
                                                boolean unloading) {
        var candidates = new ArrayList<MiningService>();
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (var base : state.asteroidMiningBases()) {
            if (!ownerId.equals(base.ownerEntityId()) || !systemId.equals(base.systemId())) continue;
            var site = FleetLocation.Site.deepSpace(base.beltId());
            double distance = serviceDistance(state, systemId, origin, site);
            nearestDistance = Math.min(nearestDistance, distance);
            if (ship != null && (unloading ? base.remainingCapacityKg() <= 1e-6
                    : !baseHasFuel(state, base, ship))) continue;
            if (canReachService(state, ship, origin, site))
                candidates.add(new MiningService(site, base, null, null, distance));
        }
        for (var station : state.orbitalStations()) {
            if (!ownerId.equals(station.ownerEntityId()) || !systemId.equals(station.systemId()) || !miningStation(station)) continue;
            var site = FleetLocation.Site.docked(station.id());
            double distance = serviceDistance(state, systemId, origin, site);
            nearestDistance = Math.min(nearestDistance, distance);
            if (ship != null && (unloading ? station.remainingCargoCapacityKg() <= 1e-6
                    : !MiningStationFueling.hasCompatibleFuel(state, station, ship))) continue;
            if (canReachService(state, ship, origin, site))
                candidates.add(new MiningService(site, null, station, null, distance));
        }
        for (var hub : state.commercialHubs()) {
            if (isStationEntity(state, hub.entityId()) && orbitalStation(state, hub.entityId()) == null) continue;
            if (!systemId.equals(serviceSystem(state, hub.entityId()))) continue;
            var site = serviceSite(state, hub.entityId());
            if (site == null) continue;
            double distance = serviceDistance(state, systemId, origin, site);
            nearestDistance = Math.min(nearestDistance, distance);
            if (ship != null && (unloading ? !canSellOre(state, hub, ship)
                    : !canBuyFuel(state, hub, ship))) continue;
            if (canReachService(state, ship, origin, site))
                candidates.add(new MiningService(site, null, orbitalStation(state, hub.entityId()), hub, distance));
        }
        double detourLimit = nearestDistance + Math.max(SERVICE_DETOUR_FLOOR_METERS,
                nearestDistance * SERVICE_DETOUR_FRACTION);
        return candidates.stream().filter(item -> Double.isFinite(item.distanceMeters()))
                .filter(item -> item.distanceMeters() <= detourLimit)
                .min(Comparator.comparingDouble(MiningService::distanceMeters)
                        .thenComparingInt(item -> servicePriority(item, unloading))
                        .thenComparing(ShipMiningProcessor::serviceId))
                .orElse(null);
    }

    private static MiningService closestServiceLocation(GameState state, String ownerId, String systemId,
                                                         FleetLocation.Site origin) {
        var candidates = new ArrayList<MiningService>();
        for (var base : state.asteroidMiningBases()) {
            if (!ownerId.equals(base.ownerEntityId()) || !systemId.equals(base.systemId())) continue;
            var site = FleetLocation.Site.deepSpace(base.beltId());
            candidates.add(new MiningService(site, base, null, null, serviceDistance(state, systemId, origin, site)));
        }
        for (var station : state.orbitalStations()) {
            if (ownerId.equals(station.ownerEntityId()) && systemId.equals(station.systemId()) && miningStation(station)) {
                var site = FleetLocation.Site.docked(station.id());
                candidates.add(new MiningService(site, null, station, null,
                        serviceDistance(state, systemId, origin, site)));
            }
        }
        for (var hub : state.commercialHubs()) {
            if (isStationEntity(state, hub.entityId()) && orbitalStation(state, hub.entityId()) == null) continue;
            if (!systemId.equals(serviceSystem(state, hub.entityId()))) continue;
            var site = serviceSite(state, hub.entityId());
            if (site != null) candidates.add(new MiningService(site, null, orbitalStation(state, hub.entityId()), hub,
                    serviceDistance(state, systemId, origin, site)));
        }
        return candidates.stream().filter(item -> Double.isFinite(item.distanceMeters()))
                .min(Comparator.comparingDouble(MiningService::distanceMeters)
                        .thenComparingInt(item -> servicePriority(item, true))
                        .thenComparing(ShipMiningProcessor::serviceId))
                .orElse(null);
    }

    private static String serviceBlocker(GameState state, String ownerId, String systemId,
                                         FleetLocation.Site origin, ShipInstance ship,
                                         boolean unloading) {
        var nearest = closestServiceLocation(state, ownerId, systemId, origin);
        if (nearest == null) return unloading
                ? "Waiting: no owned mining storage or commercial hub is available in this system"
                : "Waiting: no refueling service is available in this system";
        if (!canReachService(state, ship, origin, nearest.site()))
            return "Waiting: protected fuel reserve cannot reach the nearest service point";
        if (!unloading) return fuelBlocker(state, nearest, ship);
        if (nearest.base() != null) return "Waiting: nearest owned base storage is full";
        if (nearest.station() != null) return "Waiting: nearest owned mining station storage is full";
        return hubSaleBlocker(state, nearest.hub(), ship);
    }

    private static String fuelBlocker(GameState state, MiningService service, ShipInstance ship) {
        if (service.base() != null) return baseHasFuel(state, service.base(), ship)
                ? "Waiting: base fuel stock is below the safe round-trip requirement"
                : "Waiting: nearest owned base has no compatible fuel stock";
        if (service.station() != null) return MiningStationFueling.hasCompatibleFuel(state, service.station(), ship)
                ? "Waiting: station fuel stock is below the safe round-trip requirement"
                : "Waiting: nearest mining station has no compatible stored fuel";
        var account = state.marketAccounts().stream().filter(item -> service.hub().id().equals(item.hubId()))
                .findFirst().orElse(null);
        if (account == null || account.unsettledSalesCredits() <= 0)
            return "Waiting: nearest commercial hub has no funds for fuel";
        return canBuyFuel(state, service.hub(), ship)
                ? "Waiting: available hub fuel is below the safe round-trip requirement"
                : "Waiting: nearest commercial hub lacks compatible fuel stock";
    }

    private static String hubSaleBlocker(GameState state, CommercialHub hub, ShipInstance ship) {
        if (com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub) <= 1e-6)
            return "Waiting: nearest commercial hub storage is full";
        var account = state.marketAccounts().stream().filter(item -> hub.id().equals(item.hubId()))
                .findFirst().orElse(null);
        if (account == null || account.unsettledSalesCredits() <= 0)
            return "Waiting: nearest commercial hub buyer funds are exhausted";
        return canSellOre(state, hub, ship)
                ? "Waiting: nearest commercial hub is outside the safe service range"
                : "Waiting: nearest commercial hub has no payable offer for this ore";
    }

    private static String serviceName(MiningService service) {
        if (service.base() != null) return "base " + service.base().name();
        if (service.station() != null) return "station " + service.station().name();
        return "commercial hub " + service.hub().id();
    }

    private static String serviceId(MiningService service) {
        return service.base() != null ? service.base().id()
                : service.station() != null ? service.station().id() : service.hub().id();
    }

    private static int servicePriority(MiningService service, boolean unloading) {
        if (service.base() != null) return 0;
        if (unloading) return service.hub() != null ? 1 : 2;
        return service.station() != null ? 1 : 2;
    }

    private static boolean miningStation(com.spaceconquest.engine.macrostructure.OrbitalStation station) {
        return StationDockingCapacity.hasDockingService(station)
                && station.modules().stream().anyMatch(module -> module.isOnline()
                && com.spaceconquest.engine.macrostructure.StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(module.type()))
                && station.cargoCapacityKg() > 0;
    }

    private static com.spaceconquest.engine.macrostructure.OrbitalStation orbitalStation(GameState state, String entityId) {
        return state.orbitalStations().stream().filter(item -> entityId.equals(item.id()) && miningStation(item))
                .findFirst().orElse(null);
    }

    private static boolean isStationEntity(GameState state, String entityId) {
        return state.orbitalStations().stream().anyMatch(item -> entityId.equals(item.id()));
    }

    private static boolean canReachService(GameState state, ShipInstance ship,
                                           FleetLocation.Site origin, FleetLocation.Site service) {
        if (ship == null || origin.equals(service)) return true;
        var fleet = fleet(state, ship.id());
        if (fleet == null || fleet.location().inTransit() || !origin.equals(fleet.location().current())) return true;
        return LocalTravel.plan(state, fleet, service) != null;
    }

    private static boolean canSellOre(GameState state, CommercialHub hub, ShipInstance ship) {
        if (ship.oreInventory().lots().isEmpty()) return false;
        var hubs = new HashMap<String, CommercialHub>();
        hubs.put(hub.id(), hub);
        var accounts = new HashMap<String, com.spaceconquest.engine.economy.MarketAccount>();
        state.marketAccounts().stream().filter(item -> hub.id().equals(item.hubId()))
                .forEach(item -> accounts.put(item.hubId(), item));
        var sale = com.spaceconquest.engine.economy.LocalMaterialSales.sell(
                state, state.turn(), hub.entityId(), ship.oreInventory(), hubs, accounts);
        double beforeKg = ship.oreInventory().lots().stream().mapToDouble(OreLot::massKg).sum();
        double afterKg = sale.remaining().lots().stream().mapToDouble(OreLot::massKg).sum();
        return sale.credits() > 0 && afterKg < beforeKg - 1e-6;
    }

    private static boolean canBuyFuel(GameState state, CommercialHub hub, ShipInstance ship) {
        var design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        var account = state.marketAccounts().stream().filter(item -> hub.id().equals(item.hubId()))
                .findFirst().orElse(null);
        if (drive == null || account == null || account.unsettledSalesCredits() <= 0) return false;
        var stock = new HashMap<String, Double>();
        hub.activeOrders().forEach((id, order) -> stock.put(id, order.supplyKg()));
        return hasPropellant(state, stock, ship, design, drive);
    }

    private static boolean baseHasFuel(GameState state, AsteroidMiningBase base, ShipInstance ship) {
        var design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        return drive != null && hasPropellant(state, base.fuelInventoryKg(), ship, design, drive);
    }

    private static boolean hasPropellant(GameState state, Map<String, Double> stock, ShipInstance ship,
                                         ShipDesign design, PropulsionCatalog.Drive drive) {
        boolean propellantAvailable = drive.propellantMaterials(1).entrySet().stream()
                .allMatch(entry -> stock.getOrDefault(entry.getKey(), 0.0) > 1e-6);
        if (!propellantAvailable) return false;
        var reactorFuels = PropulsionCatalog.reactorFuels(drive.moduleId(), design);
        return reactorFuels.isEmpty() || reactorFuels.stream().anyMatch(fuel ->
                stock.getOrDefault(fuel.materialId(), 0.0)
                        + ShipCargoAvailability.ownerCargoKg(state, ship, fuel.materialId()) > 1e-6);
    }

    private static double plannedMiningRefillKg(GameState state, ShipMiningOrder order,
                                                Fleet fleet, ShipInstance ship,
                                                FleetLocation.Site serviceSite) {
        var design = FleetSupplySimulation.design(state, ship);
        if (design == null) return 0;
        var target = targetDeposit(state, order);
        var targetSite = target == null ? FleetLocation.Site.deepSpace(order.depositId()) : depositSite(state, target);
        if (targetSite == null) return 0;
        var predictedCargo = target == null ? null : withAdditionalOre(fleet, ship.id(), target, 1);
        var returnService = target == null
                ? nearestService(state, order.ownerId(), fleet.currentSystemId(), targetSite)
                : nearestService(state, order.ownerId(), fleet.currentSystemId(), targetSite, predictedCargo, true);
        if (returnService == null) return 0;
        double outward = LocalTravel.requiredPropellantKg(state, design, ship, serviceSite, targetSite);
        var loaded = shipWithForecastLoad(ship, design, outward);
        double returning = LocalTravel.requiredPropellantKg(state, design, loaded, targetSite, returnService.site());
        double reserve = fleet.fuelPolicy().reserveKg(state, fleet, ship);
        double planned = outward + returning;
        return Math.clamp(Math.max(0, planned * 1.05 + reserve - ship.currentFuelKg()),
                0, Math.max(0, design.fuelCapacityKg() - ship.currentFuelKg()));
    }

    private static ShipInstance shipWithForecastLoad(ShipInstance ship, ShipDesign design,
                                                     double outwardPropellantKg) {
        var cargo = new HashMap<>(ship.storedCargoKg());
        double added = Math.max(0, ShipPayloadCapacity.remainingKg(design, ship));
        if (added > 1e-6) cargo.merge("mining_forecast_payload", added, Double::sum);
        return new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), Math.max(0, ship.currentFuelKg() - outwardPropellantKg),
                cargo, ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(),
                ship.powerState(), ship.supplyState(), ship.moduleDamage());
    }

    private static double serviceDistance(GameState state, String systemId, FleetLocation.Site origin,
                                          FleetLocation.Site destination) {
        if (origin.equals(destination)) return 0;
        var leg = LocalSiteGeometry.resolve(state, systemId, origin, destination);
        if (leg != null) return leg.distanceMeters();
        return FleetLocation.travelDays(origin, destination) * 1.0e12;
    }

    private static String serviceSystem(GameState state, String entityId) {
        String bodySystem = ConstructionMaterials.systemForBody(state, entityId);
        if (bodySystem != null) return bodySystem;
        for (var system : state.solarSystems()) {
            if (system.asteroidBelts().stream().anyMatch(item -> entityId.equals(item.id()))) return system.id();
            if (system.id().equals(entityId)) return system.id();
        }
        return state.orbitalStations().stream().filter(item -> entityId.equals(item.id()))
                .map(com.spaceconquest.engine.macrostructure.OrbitalStation::systemId).findFirst().orElse(null);
    }

    private static FleetLocation.Site serviceSite(GameState state, String entityId) {
        if (AsteroidBeltFrontier.belt(state, entityId) != null) return FleetLocation.Site.deepSpace(entityId);
        if (state.orbitalStations().stream().anyMatch(item -> entityId.equals(item.id())))
            return FleetLocation.Site.docked(entityId);
        return serviceSystem(state, entityId) == null ? null : FleetLocation.Site.orbit(entityId);
    }

    private static GameState selectSearchTargets(GameState state) {
        GameState current = state;
        for (var order : state.shipMiningState().orders().values().stream().sorted(Comparator.comparing(ShipMiningOrder::shipId)).toList()) {
            if (!committed(current, order.shipId()) || AsteroidBeltFrontier.belt(current, order.depositId()) == null) continue;
            var existing = deposit(current, order.selectedDepositId());
            if (existing != null && existing.isExploitable()) {
                if (order.preferredMaterialId() != null) continue;
                var existingFleet = fleet(current, order.shipId());
                var existingShip = existingFleet == null ? null : existingFleet.ships().stream()
                        .filter(item -> order.shipId().equals(item.id())).findFirst().orElse(null);
                var existingDesign = existingShip == null ? null : FleetSupplySimulation.design(current, existingShip);
                if (existingFleet == null || existingShip == null || existingDesign == null
                        || existingDesign.assembly() == null || room(existingDesign, existingShip) <= 1e-6
                        || existingFleet.location().inTransit()) continue;
                var decision = assessCandidate(current, order, existingFleet, existingShip, existingDesign, existing);
                if (decision.profitable()) {
                    current = withDecisions(current, order, decision, order.skippedDecision());
                    continue;
                }
                current = withOrder(current, order, null, state.turn(), order.extractedKg(),
                        "Searching: find has no profitable receiver");
                current = withDecisions(current, current.shipMiningState().orders().get(order.shipId()),
                        null, decision);
            }
            if (order.selectedDepositId() != null && (existing == null || !existing.isExploitable())) current = withOrder(current, order, null, state.turn(),
                    order.extractedKg(), "Previous deposit depleted");
            var activeOrder = current.shipMiningState().orders().get(order.shipId());
            if (problem(current, activeOrder.ownerId(), activeOrder.shipId(), activeOrder.depositId()) != null) continue;
            var fleet = fleet(current, order.shipId());
            String activeShipId = activeOrder.shipId();
            var ship = fleet == null ? null : fleet.ships().stream().filter(item -> activeShipId.equals(item.id())).findFirst().orElse(null);
            var design = ship == null ? null : FleetSupplySimulation.design(current, ship);
            if (fleet == null || ship == null || design == null
                    || !fullyPoweredSearch(current, ship, design, activeOrder.depositId())) continue;
            var scan = scanAvailableBeltLot(current, activeOrder, fleet, ship, design);
            var lot = scan.selected();
            if (scan.skippedDecision() != null)
                current = withDecisions(current, activeOrder, activeOrder.selectedDecision(), scan.skippedDecision());
            activeOrder = current.shipMiningState().orders().get(order.shipId());
            boolean searchWork = lot == null;
            if (searchWork) lot = AsteroidBeltFrontier.nextLot(current, activeOrder.depositId(), activeOrder.ownerId(), activeOrder.preferredMaterialId());
            if (lot == null) continue;
            if (deposit(current, lot.id()) == null) current = current.toBuilder()
                    .geologicalDeposits(withAdded(current.geologicalDeposits(), lot)).build();
            long workedTurn = searchWork ? state.turn() : activeOrder.lastWorkedTurn();
            var decision = activeOrder.preferredMaterialId() == null
                    ? assessCandidate(current, activeOrder, fleet, ship, design, lot) : null;
            if (decision != null && !decision.profitable()) {
                current = withOrder(current, activeOrder, null, workedTurn, activeOrder.extractedKg(),
                        "Searching: find has no profitable receiver");
                current = withDecisions(current, current.shipMiningState().orders().get(order.shipId()), null, decision);
                continue;
            }
            current = withOrder(current, activeOrder, lot.id(), workedTurn, activeOrder.extractedKg(),
                    searchWork ? "Searching: target located" : "Target located");
            if (decision != null) current = withDecisions(current,
                    current.shipMiningState().orders().get(order.shipId()), decision, scan.skippedDecision());
        }
        return current;
    }

    private static GameState advanceOrder(GameState state, ShipMiningOrder order) {
        var fleet = fleet(state, order.shipId());
        var ship = fleet == null ? null : fleet.ships().stream().filter(item -> order.shipId().equals(item.id())).findFirst().orElse(null);
        var design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        var target = targetDeposit(state, order);
        String problem = problem(state, order.ownerId(), order.shipId(), order.depositId());
        if (ship == null || design == null) return withOrder(state, order, order.selectedDepositId(), state.turn(), order.extractedKg(), "Mining ship unavailable");
        if (target == null && AsteroidBeltFrontier.belt(state, order.depositId()) != null) {
            if ("Travel to the deposit first".equals(problem))
                return travel(state, order, fleet, FleetLocation.Site.deepSpace(order.depositId()),
                        "Travelling to preferred mining belt");
            if (problem != null) return withOrder(state, order, null, state.turn(), order.extractedKg(), problem);
            String status = fleet != null && ship != null && design != null
                    && !fullyPoweredSearch(state, ship, design, order.depositId())
                    ? "Waiting for electrical power" : "No belt resources";
            return withOrder(state, order, null, state.turn(), order.extractedKg(), status);
        }
        if (target == null) return withOrder(state, order, order.selectedDepositId(), state.turn(), order.extractedKg(), "Deposit depleted");
        if (!target.isExploitable() && AsteroidBeltFrontier.belt(state, order.depositId()) != null)
            return withOrder(state, order, null, state.turn(), order.extractedKg(), "Deposit depleted");
        if (room(design, ship) <= 1e-6) return withOrder(state, order, order.selectedDepositId(), state.turn(), order.extractedKg(), problem == null ? "Cargo hold full" : problem);
        if (problem != null && !"Travel to the deposit first".equals(problem))
            return withOrder(state, order, order.selectedDepositId(), state.turn(), order.extractedKg(), problem);
        var targetSite = depositSite(state, target);
        double returnProbeKg = Math.min(1.0, Math.min(room(design, ship), target.remainingVolumeKg()));
        if (targetSite != null && !fleet.location().inTransit()
                && !canReturnAfterExtraction(state, fleet, ship, target, targetSite, returnProbeKg))
            return seekFuelOrWait(state, order, fleet, ship);
        if (targetSite != null && !fleet.location().stationaryAt(targetSite))
            return travel(state, order, fleet, targetSite, "Travelling to asteroid deposit");
        if (problem != null) return withOrder(state, order, order.selectedDepositId(), state.turn(), order.extractedKg(), problem);
        double desired = mineLot(state, fleet, ship, design, target);
        double extracted = safeMiningQuantity(state, fleet, ship, target, targetSite, desired);
        if (extracted <= 1e-6) return seekFuelOrWait(state, order, fleet, ship);
        if (extracted > 0) state = depleteLot(state, fleet, ship, target, extracted);
        String nextTarget = order.selectedDepositId();
        if (AsteroidBeltFrontier.belt(state, order.depositId()) != null
                && target.remainingVolumeKg() - extracted <= 1e-6) nextTarget = null;
        String status = extracted > 0 ? plannedServiceStatus(state, order, fleet, ship.id(), targetSite)
                : "Waiting for electrical power";
        return withOrder(state, order, nextTarget, state.turn(), order.extractedKg() + extracted,
                status);
    }

    private static String plannedServiceStatus(GameState state, ShipMiningOrder order, Fleet previousFleet,
                                               String shipId, FleetLocation.Site targetSite) {
        var updatedFleet = fleet(state, shipId);
        var ship = updatedFleet == null ? null : updatedFleet.ships().stream()
                .filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        if (ship == null) return "Extracting";
        var service = nearestService(state, order.ownerId(), previousFleet.currentSystemId(),
                targetSite, ship, true);
        if (service != null) return "Extracting | planned service: " + serviceName(service);
        return "Extracting | " + serviceBlocker(state, order.ownerId(), previousFleet.currentSystemId(),
                targetSite, ship, true);
    }

    private static double safeMiningQuantity(GameState state, Fleet fleet, ShipInstance ship,
                                             GeologicalDeposit target, FleetLocation.Site targetSite,
                                             double desiredKg) {
        if (desiredKg <= 1e-6 || targetSite == null) return 0;
        if (canReturnAfterExtraction(state, fleet, ship, target, targetSite, desiredKg)) return desiredKg;
        double low = 0, high = desiredKg;
        for (int attempt = 0; attempt < 16 && high - low > 1e-4; attempt++) {
            double middle = (low + high) / 2;
            if (canReturnAfterExtraction(state, fleet, ship, target, targetSite, middle)) low = middle;
            else high = middle;
        }
        return low;
    }

    private static boolean canReturnAfterExtraction(GameState state, Fleet fleet, ShipInstance ship,
                                                   GeologicalDeposit target, FleetLocation.Site targetSite,
                                                   double extractionKg) {
        Fleet atTarget = fleet;
        if (!fleet.location().stationaryAt(targetSite)) {
            var outbound = LocalTravel.plan(state, fleet, targetSite);
            if (outbound == null) return false;
            atTarget = LocalTravel.arrivalPreview(state, fleet, targetSite, outbound);
        }
        ShipInstance loaded = withAdditionalOre(atTarget, ship.id(), target, extractionKg);
        if (loaded == null) return false;
        var service = nearestService(state, loaded.ownerEntityId(), atTarget.currentSystemId(),
                targetSite, loaded, true);
        if (service == null || service.site().equals(targetSite)) return service != null;
        return LocalTravel.plan(state, atTarget.withShips(atTarget.ships().stream()
                .map(item -> item.id().equals(loaded.id()) ? loaded : item).toList()), service.site()) != null;
    }

    private static ShipInstance withAdditionalOre(Fleet fleet, String shipId, GeologicalDeposit target,
                                                  double extractionKg) {
        var ship = fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        if (ship == null || extractionKg < 0) return null;
        if (extractionKg <= 1e-9) return ship;
        var cargo = new HashMap<>(ship.storedCargoKg());
        cargo.merge(target.materialId(), extractionKg, Double::sum);
        return new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg(), cargo, ship.passengerCount(),
                ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage())
                .withOreInventory(ship.oreInventory().plus(new OreInventory(List.of(new OreLot(
                        target.materialId(), target.id(), extractionKg, target.effectiveAssay())))));
    }

    private static GameState seekFuelOrWait(GameState state, ShipMiningOrder order, Fleet fleet,
                                            ShipInstance ship) {
        var service = nearestService(state, order.ownerId(), fleet.currentSystemId(),
                fleet.location().current(), ship, false);
        if (service != null && !fleet.location().stationaryAt(service.site()))
            return travel(state, order, fleet, service.site(), "Seeking fuel before mining");
        return withOrder(state, order, order.selectedDepositId(), state.turn(), order.extractedKg(),
                service == null
                        ? serviceBlocker(state, order.ownerId(), fleet.currentSystemId(),
                                fleet.location().current(), ship, false)
                        : fuelBlocker(state, service, ship));
    }

    private static GameState travel(GameState state, ShipMiningOrder order, Fleet fleet,
                                    FleetLocation.Site destination, String status) {
        if (fleet.location().inTransit())
            return withOrder(state, order, order.selectedDepositId(), state.turn(), order.extractedKg(), status);
        var plan = LocalTravel.plan(state, fleet, destination);
        if (isPhysicalAsteroidSite(state, destination) && (plan == null || plan.physical() == null))
            return withOrder(state, order, order.selectedDepositId(), state.turn(), order.extractedKg(),
                    "Waiting for travel fuel or propulsion");
        if (plan == null) return withOrder(state, order, order.selectedDepositId(), state.turn(), order.extractedKg(),
                "Waiting for travel fuel or propulsion");
        return withOrder(FleetReturnTravel.replace(state, LocalTravel.depart(fleet, destination, plan)), order,
                order.selectedDepositId(), state.turn(), order.extractedKg(), status);
    }

    private static GameState withOrder(GameState state, ShipMiningOrder order, String selectedDepositId,
                                       long workedTurn, double extractedKg, String status) {
        return state.toBuilder().shipMiningState(state.shipMiningState().with(order.shipId(), new ShipMiningOrder(
                order.ownerId(), order.shipId(), order.depositId(), order.preferredMaterialId(), workedTurn,
                extractedKg, status, selectedDepositId, order.selectedDecision(), order.skippedDecision()))).build();
    }

    private static GameState withDecisions(GameState state, ShipMiningOrder order,
                                           ShipMiningDecision selected, ShipMiningDecision skipped) {
        return state.toBuilder().shipMiningState(state.shipMiningState().with(order.shipId(),
                order.withEconomicDecisions(selected, skipped))).build();
    }

    private static GeologicalDeposit targetDeposit(GameState state, ShipMiningOrder order) {
        boolean beltSearch = AsteroidBeltFrontier.belt(state, order.depositId()) != null;
        return deposit(state, beltSearch ? order.selectedDepositId() : order.depositId());
    }

    private static boolean isPhysicalAsteroidSite(GameState state, FleetLocation.Site site) {
        return site != null && site.kind() == FleetLocation.Kind.DEEP_SPACE
                && deposit(state, site.entityId()) != null;
    }

    static GeologicalDeposit availableBeltLot(GameState state, ShipMiningOrder order, Fleet fleet,
                                              ShipInstance ship, ShipDesign design) {
        return scanAvailableBeltLot(state, order, fleet, ship, design).selected();
    }

    private static CandidateScan scanAvailableBeltLot(GameState state, ShipMiningOrder order, Fleet fleet,
                                                       ShipInstance ship, ShipDesign design) {
        String beltId = order.depositId();
        String systemId = state.solarSystems().stream().filter(system -> system.asteroidBelts().stream()
                .anyMatch(belt -> beltId.equals(belt.id()))).map(SolarSystem::id).findFirst().orElse(null);
        var service = systemId == null ? null : nearestService(state, order.ownerId(), systemId,
                FleetLocation.Site.deepSpace(beltId));
        var candidates = state.geologicalDeposits().stream().filter(item -> beltId.equals(item.planetId())
                        && item.isExploitable() && order.ownerId().equals(item.ownerEntityId())
                        && (order.preferredMaterialId() == null || order.preferredMaterialId().equals(item.materialId())))
                .sorted(Comparator.comparingDouble((GeologicalDeposit item) -> service == null ? 0
                                : serviceDistance(state, systemId, service.site(), depositSite(state, item)))
                        .thenComparing(GeologicalDeposit::id)).toList();
        ShipMiningDecision skipped = null;
        for (var candidate : candidates) {
            if (order.preferredMaterialId() != null)
                return new CandidateScan(candidate, null, skipped);
            var decision = assessCandidate(state, order, fleet, ship, design, candidate);
            if (decision.profitable()) return new CandidateScan(candidate, decision, skipped);
            skipped = decision;
        }
        return new CandidateScan(null, null, skipped);
    }

    static ShipMiningDecision assessCandidate(GameState state, ShipMiningOrder order, Fleet fleet,
                                                      ShipInstance ship, ShipDesign design,
                                                      GeologicalDeposit lot) {
        String material = lot.materialId();
        if (state == null || fleet == null || ship == null || design == null || design.assembly() == null)
            return rejected(lot, "Mining equipment unavailable");
        double quantity = Math.min(lot.remainingVolumeKg(), room(design, ship));
        if (quantity <= 1e-6) return rejected(lot, "No cargo capacity for this find");
        var forecast = projectedOre(lot, quantity);
        var loaded = withAdditionalOre(fleet, ship.id(), lot, quantity);
        if (loaded == null) return rejected(lot, "Could not project a loaded ship");
        var service = nearestService(state, order.ownerId(), fleet.currentSystemId(),
                depositSite(state, lot), loaded, true);
        if (service == null) return rejected(lot, "No reachable service point can receive the ore");
        if (service.base() != null && service.base().remainingCapacityKg() < quantity) {
            quantity = service.base().remainingCapacityKg();
            if (quantity <= 1e-6) return rejected(lot, "Nearest mining base has no storage capacity");
            forecast = projectedOre(lot, quantity);
            loaded = withAdditionalOre(fleet, ship.id(), lot, quantity);
            if (loaded == null) return rejected(lot, "Could not project a loaded ship");
        }
        if (service.station() != null && service.station().remainingCargoCapacityKg() < quantity) {
            quantity = service.station().remainingCargoCapacityKg();
            if (quantity <= 1e-6) return rejected(lot, "Nearest orbital station has no storage capacity");
            forecast = projectedOre(lot, quantity);
            loaded = withAdditionalOre(fleet, ship.id(), lot, quantity);
            if (loaded == null) return rejected(lot, "Could not project a loaded ship");
        }
        double deliveryCost = minerDeliveryCost(state, design, ship, loaded, fleet.location().current(),
                depositSite(state, lot), service.site(), service);
        if (!Double.isFinite(deliveryCost)) return rejected(lot, "Delivery fuel cost could not be estimated");
        if (service.base() != null) {
            var quote = com.spaceconquest.engine.logistics.AsteroidMiningFreightPlanner
                    .bestBuyerEconomics(state, service.base(), forecast);
            if (quote == null) return new ShipMiningDecision(lot.id(), material, service.base().name(),
                    0, deliveryCost, 0, -deliveryCost, false, "No funded profitable buyer route");
            double net = quote.netCredits() - deliveryCost;
            double freight = quote.freightCostCredits();
            return new ShipMiningDecision(lot.id(), material, quote.buyerId(), quote.saleCredits(),
                    deliveryCost, freight, net, net > 1e-6,
                    net > 1e-6 ? "Positive projected return" : "Projected route costs exceed sale value");
        }
        if (service.station() != null) {
            var quote = com.spaceconquest.engine.logistics.AsteroidMiningFreightPlanner
                    .bestBuyerEconomics(state, service.station(), forecast);
            if (quote != null) {
                double net = quote.netCredits() - deliveryCost;
                return new ShipMiningDecision(lot.id(), material, quote.buyerId(), quote.saleCredits(),
                        deliveryCost, quote.freightCostCredits(), net, net > 1e-6,
                        net > 1e-6 ? "Positive projected station freight return"
                                : "Station freight and miner delivery costs exceed sale value");
            }
        }
        if (service.hub() == null) return new ShipMiningDecision(lot.id(), material,
                service.station() == null ? "" : service.station().name(), 0, deliveryCost, 0, -deliveryCost,
                false, "Station stores ore but has no funded commercial market or freight route");
        var hubs = new HashMap<String, CommercialHub>();
        hubs.put(service.hub().id(), service.hub());
        var accounts = new HashMap<String, com.spaceconquest.engine.economy.MarketAccount>();
        state.marketAccounts().stream().filter(item -> service.hub().id().equals(item.hubId()))
                .forEach(item -> accounts.put(item.hubId(), item));
        var sale = com.spaceconquest.engine.economy.LocalMaterialSales.sell(
                state, state.turn(), service.hub().entityId(), forecast, hubs, accounts);
        double net = sale.credits() - deliveryCost;
        return new ShipMiningDecision(lot.id(), material, service.hub().id(), sale.credits(),
                deliveryCost, 0, net, net > 1e-6,
                net > 1e-6 ? "Positive projected return" : "Sale value does not cover miner delivery fuel");
    }

    private static ShipMiningDecision rejected(GeologicalDeposit lot, String reason) {
        return new ShipMiningDecision(lot.id(), lot.materialId(), "", 0, 0, 0, 0, false, reason);
    }

    private static OreInventory projectedOre(GeologicalDeposit lot, double quantity) {
        return new OreInventory(List.of(new OreLot(lot.materialId(), lot.id(), quantity, lot.effectiveAssay())));
    }

    private static double minerDeliveryCost(GameState state, ShipDesign design, ShipInstance ship,
                                            ShipInstance loaded,
                                            FleetLocation.Site origin, FleetLocation.Site target,
                                            FleetLocation.Site serviceSite, MiningService service) {
        if (origin == null || target == null || serviceSite == null) return Double.POSITIVE_INFINITY;
        double outbound = LocalTravel.requiredPropellantKg(state, design, ship, origin, target);
        double returning = LocalTravel.requiredPropellantKg(state, design, loaded, target, serviceSite);
        if (!Double.isFinite(outbound) || !Double.isFinite(returning)) return Double.POSITIVE_INFINITY;
        var drive = PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null) return 0;
        CommercialHub priceHub = service.hub() != null ? service.hub() : service.base() == null ? null
                : state.commercialHubs().stream().filter(hub -> service.base().beltId().equals(hub.entityId()))
                .findFirst().orElse(null);
        double unitCost = 0;
        for (var fuel : drive.propellantMaterials(1).entrySet()) {
            double unitPrice = priceHub == null ? com.spaceconquest.engine.market.MarketProcessor
                    .basePricePerKg(fuel.getKey()) : priceHub.activeOrders().containsKey(fuel.getKey())
                    ? com.spaceconquest.engine.market.MarketTariffPolicy.quote(state, priceHub,
                    ship.ownerEntityId(), priceHub.activeOrders().get(fuel.getKey()).pricePerKg()).totalPricePerKg()
                    : com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(fuel.getKey());
            unitCost += fuel.getValue() * Math.max(0, unitPrice);
        }
        return (outbound + returning) * unitCost;
    }

    private static GameState assignCorporateOrders(GameState state) {
        GameState current = state;
        for (var fleet : state.fleets()) {
            var corporation = state.corporations().stream().filter(item -> item.id().equals(fleet.ownerEntityId())).findFirst().orElse(null);
            if (corporation == null || !"EXTRACTION".equalsIgnoreCase(corporation.marketOrientation())
                    || fleet.location().current().kind() != FleetLocation.Kind.DEEP_SPACE) continue;
            String locationId = fleet.location().current().entityId();
            String currentBeltId = beltId(state, locationId);
            if (currentBeltId == null) continue;
            String beltId = preferredCorporateBelt(state, corporation.id(), fleet, currentBeltId);
            var belt = AsteroidBeltFrontier.belt(state, beltId);
            for (var ship : fleet.ships()) {
                var design = FleetSupplySimulation.design(current, ship);
                if (!corporation.id().equals(ship.ownerEntityId()) || design == null
                        || !ShipCapabilities.mining(design) || committed(current, ship.id())) continue;
                String issue = problem(current, corporation.id(), ship.id(), belt.id());
                if (issue != null && !"Travel to the deposit first".equals(issue)) continue;
                var order = new ShipMiningOrder(corporation.id(), ship.id(), belt.id(), null, -1, 0, "Corporate order: search belt");
                current = current.toBuilder().shipMiningState(current.shipMiningState().with(ship.id(), order)).build();
            }
        }
        return current;
    }

    static String preferredCorporateBelt(GameState state, String ownerId, Fleet fleet, String currentBeltId) {
        return state.orbitalStations().stream().filter(station -> ownerId.equals(station.ownerEntityId())
                        && fleet.currentSystemId().equals(station.systemId()) && miningStation(station))
                .map(com.spaceconquest.engine.macrostructure.OrbitalStation::planetOrbitId)
                .filter(id -> id != null && AsteroidBeltFrontier.belt(state, id) != null)
                .min(Comparator.comparingDouble(id -> serviceDistance(state, fleet.currentSystemId(),
                        fleet.location().current(), FleetLocation.Site.deepSpace(id))))
                .orElse(currentBeltId);
    }

    private static boolean fullyPoweredSearch(GameState state, ShipInstance ship, ShipDesign design, String beltId) {
        if (design == null || design.assembly() == null) return false;
        double kw = hardware(state, design, ship, beltId).stream().mapToDouble(ShipModule::powerDrawKw).sum();
        double funded = Math.clamp(1 - ShipPowerProcessor.reserves(ship).unmetDriveKwh() / (kw * 24), 0, 1);
        return funded >= 1 - 1e-9;
    }

    private static double mineLot(GameState state, Fleet fleet, ShipInstance ship, ShipDesign design, GeologicalDeposit deposit) {
        var modules = hardware(state, design, ship, deposit.planetId()); double kw = modules.stream().mapToDouble(ShipModule::powerDrawKw).sum();
        double funded = Math.clamp(1 - ShipPowerProcessor.reserves(ship).unmetDriveKwh() / (kw * 24), 0, 1);
        return Math.min(room(design, ship), Math.min(deposit.remainingVolumeKg(), modules.stream()
                .mapToDouble(module -> module.operationalStats().get("miningRateKgPerTurn")).sum() * deposit.concentrationModifier() * funded));
    }

    private static GameState depleteLot(GameState state, Fleet fleet, ShipInstance ship, GeologicalDeposit deposit, double extracted) {
        var cargo = new HashMap<>(ship.storedCargoKg()); cargo.merge(deposit.materialId(), extracted, Double::sum);
        var loaded = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(), cargo,
                ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().plus(
                        new OreInventory(List.of(new OreLot(deposit.materialId(), deposit.id(), extracted, deposit.effectiveAssay())))));
        var updatedFleet = fleet.withShips(fleet.ships().stream().map(item -> ship.id().equals(item.id()) ? loaded : item).toList());
        var deposits = state.geologicalDeposits().stream().map(item -> deposit.id().equals(item.id())
                ? item.withRemainingVolumeKg(item.remainingVolumeKg() - extracted) : item).toList();
        return FleetReturnTravel.replace(state.toBuilder().geologicalDeposits(deposits).build(), updatedFleet);
    }

    private static List<GeologicalDeposit> withAdded(List<GeologicalDeposit> deposits, GeologicalDeposit addition) {
        var result = new ArrayList<>(deposits); result.add(addition); return result;
    }
}

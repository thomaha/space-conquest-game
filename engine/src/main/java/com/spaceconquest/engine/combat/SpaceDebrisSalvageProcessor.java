package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.technology.ResearchProject;
import com.spaceconquest.engine.technology.ResearchInsightBank;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Shared salvage calculations for ship orders and automatic station yards. */
public final class SpaceDebrisSalvageProcessor {
    private static final String CAPACITY = "debrisSalvageCapacityKgPerDay";
    private static final String RECOVERY = "debrisMaterialRecoveryFraction";
    private static final String HINT = "debrisTechnologyProgressPointsPerApplication";
    private SpaceDebrisSalvageProcessor() {}

    public static boolean canSalvage(GameState state, String shipId, String fieldId) {
        return operation(state, shipId, fieldId) != null;
    }

    public static boolean hasSalvageCapability(GameState state, String shipId, String fieldId) {
        if (state == null || shipId == null || fieldId == null) return false;
        Fleet fleet = state.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(ship -> ship.id().equals(shipId))).findFirst().orElse(null);
        IndependentShip independent = fleet == null ? state.independentShips().stream()
                .filter(item -> item.id().equals(shipId)).findFirst().orElse(null) : null;
        if (fleet == null && independent == null) return false;
        Fleet context = fleet == null ? independent.asFleetProxy() : fleet;
        if (context.location().inTransit() || context.hasInterstellarOrder()) return false;
        ShipInstance ship = fleet == null ? independent.ship() : fleet.ships().stream()
                .filter(item -> item.id().equals(shipId)).findFirst().orElse(null);
        ShipDesign design = ship == null ? null : state.shipDesigns().stream()
                .filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
        if (design == null || nearbyField(state, fieldId, context) == null) return false;
        Capability capability = capability(design);
        return capability.capacity() > 0 && capability.recovery() > 0 && capability.hints() > 0;
    }

    public static GameState salvage(GameState state, String shipId, String fieldId) {
        Operation operation = operation(state, shipId, fieldId);
        if (operation == null) return state;
        GameState loaded = loadCargo(state, shipId, operation);
        GameState accounted = accountRecoveredFreight(loaded, operation.field(), operation.ship().ownerEntityId(),
                operation.workedFraction() * capability(operation.design()).recovery(),
                operation.workedFraction() >= 1.0 - 1e-9);
        GameState hinted = addForeignResearchHints(accounted, operation);
        return updateWreck(hinted, fieldId, operation);
    }

    /** Applies the salvage capability already defined by orbital ship-assembly yard applications. */
    public static GameState salvageOrbitalStations(GameState state) {
        GameState current = state;
        for (String stationId : state.orbitalStations().stream().map(OrbitalStation::id).toList()) {
            OrbitalStation station = current.orbitalStations().stream()
                    .filter(item -> item.id().equals(stationId)).findFirst().orElse(null);
            if (station == null || !station.isOperational()) continue;
            YardCapability capability = stationCapability(station);
            double remainingCapacity = capability.capacity();
            for (String fieldId : matchingWreckIds(current, station)) {
                if (remainingCapacity <= 1e-9) break;
                StationOperation operation = stationOperation(current, station, fieldId,
                        capability, remainingCapacity);
                if (operation == null) continue;
                station = operation.station().withCargoAndOre(merge(operation.station().storedCargoKg(),
                        operation.materials()), operation.oreInventory());
                current = replaceStation(current, station);
                current = accountRecoveredFreight(current, operation.field(), station.ownerEntityId(),
                        operation.workedFraction() * capability.recovery(),
                        operation.workedFraction() >= 1.0 - 1e-9);
                current = addForeignResearchHints(current, station.ownerEntityId(), operation.field(),
                        operation.workedFraction(), operation.hintPoints());
                current = updateWreck(current, fieldId, operation.workedFraction());
                remainingCapacity -= operation.field().debrisMassKg() * operation.workedFraction();
            }
        }
        return current;
    }

    private static List<String> matchingWreckIds(GameState state, OrbitalStation station) {
        String orbit = station.planetOrbitId();
        boolean systemSpace = orbit == null || orbit.isBlank() || orbit.equals(station.systemId());
        String kind = systemSpace ? "DEEP_SPACE" : "ORBIT";
        String site = systemSpace ? "system_space" : orbit;
        return state.fleetEngagements().stream().filter(battle -> battle.systemId().equals(station.systemId()))
                .flatMap(battle -> battle.debrisFields().stream())
                .filter(field -> field.systemId().equals(station.systemId())
                        && kind.equals(field.siteKind()) && site.equals(field.siteEntityId()))
                .map(SpaceDebrisField::id).distinct().toList();
    }

    private static YardCapability stationCapability(OrbitalStation station) {
        double capacity = 0, recovery = 0, hints = 0;
        for (StationModule module : station.modules()) {
            if (!module.isOnline() || module.requiredWorkers() <= 0 || module.paidWorkers() <= 0) continue;
            ShipyardTechnology.Yard yard = ShipyardTechnology.yard(module.type());
            if (yard == null) continue;
            double staffed = Math.clamp((double) module.paidWorkers() / module.requiredWorkers(), 0, 1);
            capacity += yard.debrisSalvageCapacityKgPerDay() * staffed;
            recovery = Math.max(recovery, yard.debrisMaterialRecoveryFraction());
            hints += yard.debrisTechnologyProgressPointsPerApplication() * staffed;
        }
        return new YardCapability(capacity, recovery, hints);
    }

    private static StationOperation stationOperation(GameState state, OrbitalStation station, String fieldId,
            YardCapability capability, double remainingCapacity) {
        SpaceDebrisField field = state.fleetEngagements().stream().flatMap(battle -> battle.debrisFields().stream())
                .filter(item -> item.id().equals(fieldId)).findFirst().orElse(null);
        if (field == null) return null;
        if (capability.capacity() <= 0 || capability.recovery() <= 0 || capability.hints() <= 0) return null;
        double worked = Math.min(1, remainingCapacity / Math.max(1, field.debrisMassKg()));
        double potential = materialMass(field) * worked * capability.recovery();
        double freeCargo = station.remainingCargoCapacityKg();
        if (potential > freeCargo && potential > 0) worked *= freeCargo / potential;
        if (worked <= 1e-9) return null;
        return new StationOperation(station, field, worked,
                recoverable(field, worked * capability.recovery()),
                scale(field.recoverableOreInventory(), worked * capability.recovery()), capability.hints());
    }

    private static GameState replaceStation(GameState state, OrbitalStation updated) {
        return state.withOrbitalStations(state.orbitalStations().stream()
                .map(item -> item.id().equals(updated.id()) ? updated : item).toList());
    }

    private static GameState accountRecoveredFreight(GameState state, SpaceDebrisField field,
            String salvagerOwnerId, double recoveredFraction, boolean wreckCleared) {
        if (field == null || !field.id().startsWith("wreck:") || field.id().startsWith("wreck:station:")
                || !field.ownerEntityId().equals(salvagerOwnerId)
                || !Double.isFinite(recoveredFraction) || recoveredFraction <= 0) return state;
        String wreckedShipId = field.id().substring("wreck:".length());
        List<TradeRoute> routes = new ArrayList<>(state.tradeRoutes());
        boolean changed = false;
        for (int i = 0; i < routes.size(); i++) {
            TradeRoute route = routes.get(i);
            if ((!TradeRoute.LOST.equals(route.phase()) && !TradeRoute.RECOVERING.equals(route.phase()))
                    || !route.ownerEntityId().equals(field.ownerEntityId())
                    || !route.assignedFreighterIds().contains(wreckedShipId)) continue;
            routes.set(i, route.withWreckRecovery(Math.clamp(recoveredFraction, 0, 1),
                    1.0 - field.destructionSeverity(), wreckCleared));
            changed = true;
        }
        return changed ? state.withTradeRoutes(routes) : state;
    }

    private static Map<String, Double> merge(Map<String, Double> first, Map<String, Double> second) {
        var result = new HashMap<>(first);
        second.forEach((id, kg) -> result.merge(id, kg, Double::sum));
        return Map.copyOf(result);
    }

    private static Operation operation(GameState state, String shipId, String fieldId) {
        if (state == null || shipId == null || fieldId == null) return null;
        Fleet fleet = state.fleets().stream().filter(item -> item.ships().stream().anyMatch(ship -> ship.id().equals(shipId)))
                .findFirst().orElse(null);
        IndependentShip independent = fleet == null ? state.independentShips().stream()
                .filter(item -> item.id().equals(shipId)).findFirst().orElse(null) : null;
        if (fleet == null && independent == null) return null;
        Fleet context = fleet == null ? independent.asFleetProxy() : fleet;
        if (context.location().inTransit() || context.hasInterstellarOrder()) return null;
        ShipInstance ship = fleet == null ? independent.ship() : fleet.ships().stream()
                .filter(item -> item.id().equals(shipId)).findFirst().orElse(null);
        ShipDesign design = ship == null ? null : state.shipDesigns().stream()
                .filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
        if (ship == null || design == null) return null;
        SpaceDebrisField field = nearbyField(state, fieldId, context);
        if (field == null) return null;
        Capability capability = capability(design);
        if (capability.capacity() <= 0 || capability.recovery() <= 0 || capability.hints() <= 0) return null;
        double workedFraction = Math.min(1.0, capability.capacity() / Math.max(1.0, field.debrisMassKg()));
        double potentialRecoveredKg = materialMass(field) * workedFraction * capability.recovery();
        double freeCargoKg = com.spaceconquest.engine.ship.ShipPayloadCapacity.remainingKg(design, ship);
        if (potentialRecoveredKg > freeCargoKg && potentialRecoveredKg > 0)
            workedFraction *= freeCargoKg / potentialRecoveredKg;
        if (workedFraction <= 1e-9) return null;
        return new Operation(fleet, independent, ship, design, field, workedFraction,
                recoverable(field, workedFraction * capability.recovery()),
                scale(field.recoverableOreInventory(), workedFraction * capability.recovery()), capability.hints());
    }

    private static SpaceDebrisField nearbyField(GameState state, String fieldId, Fleet context) {
        return state.fleetEngagements().stream().flatMap(battle -> battle.debrisFields().stream())
                .filter(field -> field.id().equals(fieldId) && field.systemId().equals(context.currentSystemId())
                        && field.siteKind().equals(context.location().current().kind().name())
                        && field.siteEntityId().equals(context.location().current().entityId()))
                .findFirst().orElse(null);
    }

    private static Capability capability(ShipDesign design) {
        double capacity = 0, recovery = 0, hints = 0;
        for (String moduleId : design.equippedModuleIds()) {
            ShipModule module = ShipComponentCatalog.module(moduleId);
            if (module == null) continue;
            capacity += module.operationalStats().getOrDefault(CAPACITY, 0.0);
            recovery = Math.max(recovery, module.operationalStats().getOrDefault(RECOVERY, 0.0));
            hints += module.operationalStats().getOrDefault(HINT, 0.0);
        }
        return new Capability(capacity, recovery, hints);
    }

    private static double materialMass(SpaceDebrisField field) {
        return field.recoverableMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private static Map<String, Double> recoverable(SpaceDebrisField field, double fraction) {
        var materials = new HashMap<String, Double>();
        field.recoverableMaterialsKg().forEach((id, kg) -> materials.put(id, kg * fraction));
        return Map.copyOf(materials);
    }

    private static com.spaceconquest.engine.industry.OreInventory scale(
            com.spaceconquest.engine.industry.OreInventory inventory, double fraction) {
        return new com.spaceconquest.engine.industry.OreInventory(inventory.lots().stream()
                .filter(lot -> lot.massKg() * fraction > 1e-9)
                .map(lot -> lot.scale(fraction)).toList());
    }

    private static GameState loadCargo(GameState state, String shipId, Operation operation) {
        var cargo = new HashMap<>(operation.ship().storedCargoKg());
        operation.materials().forEach((id, kg) -> cargo.merge(id, kg, Double::sum));
        ShipInstance cargoRecovered = operation.ship().withCargo(Map.copyOf(cargo));
        ShipInstance recovered = operation.oreInventory().lots().isEmpty() ? cargoRecovered
                : cargoRecovered.withOreInventory(cargoRecovered.oreInventory().plus(operation.oreInventory()));
        if (operation.fleet() != null) {
            Fleet updated = operation.fleet().withShips(operation.fleet().ships().stream()
                    .map(item -> item.id().equals(shipId) ? recovered : item).toList());
            return state.withFleets(state.fleets().stream()
                    .map(item -> item.id().equals(updated.id()) ? updated : item).toList());
        }
        IndependentShip updated = operation.independent().withShip(recovered);
        return state.withIndependentShips(state.independentShips().stream()
                .map(item -> item.id().equals(shipId) ? updated : item).toList());
    }

    private static GameState addForeignResearchHints(GameState state, Operation operation) {
        return addForeignResearchHints(state, operation.ship().ownerEntityId(), operation.field(),
                operation.workedFraction(), operation.hintPoints());
    }

    private static GameState addForeignResearchHints(GameState state, String salvagerOwnerId,
            SpaceDebrisField field, double workedFraction, double hintPoints) {
        String salvagerEmpire = empireForOwner(state, salvagerOwnerId);
        if (empireForOwner(state, field.ownerEntityId()).equals(salvagerEmpire)) return state;
        var projects = new ArrayList<>(state.researchProjects());
        var empire = state.empires().stream().filter(item -> item.id().equals(salvagerEmpire)).findFirst().orElse(null);
        GameState updated = state;
        for (String target : field.foreignApplicationIds()) {
            int projectIndex = matchingApplicationProject(projects, salvagerEmpire, target);
            if (projectIndex >= 0) {
                ResearchProject project = projects.get(projectIndex);
                if (!project.isComplete()) {
                    double insight = hintPoints * workedFraction * (1.0 - field.destructionSeverity());
                    double progress = Math.min(project.requiredPoints() - 1e-6, project.accumulatedPoints() + insight);
                    projects.set(projectIndex, new ResearchProject(project.id(), project.empireId(),
                            project.targetTechOrAppId(), project.isApplication(), progress, project.requiredPoints(),
                            project.assignedScientists(), project.speedModifier(), project.decision(), project.generation(),
                            project.effortPercent(), project.ownerType()));
                }
            } else if (empire != null && !empire.unlockedTechIds().contains(target)) {
                double insight = hintPoints * workedFraction * (1.0 - field.destructionSeverity());
                updated = ResearchInsightBank.deposit(updated, salvagerEmpire, target, insight);
            }
        }
        return updated.withResearchProjects(projects);
    }

    private static int matchingApplicationProject(List<ResearchProject> projects, String empireId, String applicationId) {
        int completedIndex = -1;
        for (int index = 0; index < projects.size(); index++) {
            ResearchProject project = projects.get(index);
            if (!project.empireId().equals(empireId) || !project.targetTechOrAppId().equals(applicationId)
                    || !project.isApplication()) continue;
            if (!project.isComplete()) return index;
            if (completedIndex < 0) completedIndex = index;
        }
        return completedIndex;
    }

    private static String empireForOwner(GameState state, String ownerId) {
        if (ownerId == null) return "";
        return state.corporations().stream().filter(corporation -> corporation.id().equals(ownerId))
                .map(Corporation::empireId).findFirst().orElse(ownerId);
    }

    private static GameState updateWreck(GameState state, String fieldId, Operation operation) {
        return updateWreck(state, fieldId, operation.workedFraction());
    }

    private static GameState updateWreck(GameState state, String fieldId, double workedFraction) {
        var battles = new ArrayList<>(state.fleetEngagements());
        for (int index = 0; index < battles.size(); index++) {
            FleetEngagementRecord battle = battles.get(index);
            if (battle.debrisFields().stream().noneMatch(item -> item.id().equals(fieldId))) continue;
            var remaining = new ArrayList<SpaceDebrisField>();
            for (SpaceDebrisField field : battle.debrisFields()) {
                if (!field.id().equals(fieldId)) remaining.add(field);
                else if (workedFraction < 1.0 - 1e-9) {
                    double fraction = 1.0 - workedFraction;
                    remaining.add(new SpaceDebrisField(field.id(), field.ownerEntityId(), field.sourceDesignId(),
                            field.systemId(), field.siteKind(), field.siteEntityId(), field.debrisMassKg() * fraction,
                            recoverable(field, fraction), field.foreignApplicationIds(), field.destructionSeverity(),
                            field.hazardMassKg() * fraction, field.origin(), scale(field.recoverableOreInventory(), fraction)));
                }
            }
            battles.set(index, battle.withDebrisFields(remaining));
        }
        return state.toBuilder().fleetEngagements(battles).build();
    }

    private record Capability(double capacity, double recovery, double hints) {}
    private record YardCapability(double capacity, double recovery, double hints) {}
    private record StationOperation(OrbitalStation station, SpaceDebrisField field, double workedFraction,
                                    Map<String, Double> materials,
                                    com.spaceconquest.engine.industry.OreInventory oreInventory, double hintPoints) {}
    private record Operation(Fleet fleet, IndependentShip independent, ShipInstance ship, ShipDesign design,
                             SpaceDebrisField field, double workedFraction,
                             Map<String, Double> materials,
                             com.spaceconquest.engine.industry.OreInventory oreInventory, double hintPoints) {}
}


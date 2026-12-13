package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.MaterialGradePolicy;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipCargoAvailability;
import com.spaceconquest.engine.ship.ShipCapabilities;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.StationDockingCapacity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Transfers an owner's cargo from a docked freighter into an active orbital construction project. */
public record UnloadShipToConstructionProjectCommand(String ownerId, String shipId, String projectId,
        String materialId, double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        Transfer transfer = transfer(state);
        if (transfer == null || !Double.isFinite(quantityKg) || quantityKg <= 0.0
                || ShipCargoAvailability.ownerCargoKg(state, transfer.ship()).getOrDefault(materialId, 0.0)
                + 1e-6 < quantityKg || !qualifiesForRemainingBill(transfer.project(), materialId)) return false;
        double remaining = remainingForCargo(transfer.project(), materialId);
        return quantityKg <= remaining + 1e-6;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        Transfer transfer = transfer(state);
        var staged = new HashMap<>(transfer.project().stagedMaterialsKg());
        staged.merge(materialId, quantityKg, Double::sum);
        var project = transfer.project().withDeliveryState(false, staged,
                transfer.project().recyclableMaterialsKg(), transfer.project().recoveredOreInventory());
        var projects = state.constructionProjects().stream().map(item ->
                item.projectId().equals(projectId) ? project : item).toList();
        var shipCargo = new HashMap<>(transfer.ship().storedCargoKg());
        double left = shipCargo.get(materialId) - quantityKg;
        if (left <= 1e-6) shipCargo.remove(materialId); else shipCargo.put(materialId, left);
        double cargoBefore = transfer.ship().storedCargoKg().getOrDefault(materialId, 0.0);
        OreInventory movedOre = transfer.ship().oreInventory().massKg(materialId) <= 1e-9
                ? OreInventory.empty() : transfer.ship().oreInventory().take(materialId, quantityKg, cargoBefore);
        OreInventory remainingOre = transfer.ship().oreInventory().massKg(materialId) <= 1e-9
                ? transfer.ship().oreInventory() : transfer.ship().oreInventory().remove(materialId, quantityKg, cargoBefore);
        ShipInstance ship = transfer.ship().withCargo(shipCargo).withOreInventory(remainingOre);
        ConstructionDeploymentProject updatedProject = project.withDeliveryState(false, staged,
                project.recyclableMaterialsKg(), project.recoveredOreInventory().plus(movedOre));
        projects = state.constructionProjects().stream().map(item ->
                item.projectId().equals(projectId) ? updatedProject : item).toList();
        GameState updated = state.toBuilder().constructionProjects(projects).build();
        if (transfer.fleet() == null) return updated.withIndependentShips(updated.independentShips().stream()
                .map(item -> item.id().equals(shipId) ? item.withShip(ship) : item).toList());
        Fleet fleet = transfer.fleet().withShips(transfer.fleet().ships().stream()
                .map(item -> item.id().equals(shipId) ? ship : item).toList());
        return replaceFleet(updated, fleet);
    }

    private Transfer transfer(GameState state) {
        if (state == null || blank(ownerId) || blank(shipId) || blank(projectId) || blank(materialId)) return null;
        var project = state.constructionProjects().stream().filter(item -> projectId.equals(item.projectId())
                && !item.isCompleted() && ownerId.equals(item.ownerEntityId())
                && item.targetStationId() != null).findFirst().orElse(null);
        if (project == null || !com.spaceconquest.engine.galaxy.CommandLinkCoverage
                .shipCanReceiveOrders(state, shipId)) return null;
        boolean siteExists = state.orbitalStations().stream().anyMatch(station ->
                project.targetStationId().equals(station.id()) && ownerId.equals(station.ownerEntityId())
                        && project.targetSystemId().equals(station.systemId())
                        && StationDockingCapacity.hasDockingService(station));
        if (!siteExists) return null;
        Fleet fleet = state.fleets().stream().filter(item -> ownerId.equals(item.ownerEntityId())
                && item.ships().stream().anyMatch(ship -> shipId.equals(ship.id()))).findFirst().orElse(null);
        IndependentShip independent = fleet == null ? state.independentShips().stream()
                .filter(item -> shipId.equals(item.id()) && ownerId.equals(item.ownerEntityId()))
                .findFirst().orElse(null) : null;
        ShipInstance ship = fleet == null ? independent == null ? null : independent.ship()
                : fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        Fleet context = fleet == null ? independent == null ? null : independent.asFleetProxy() : fleet;
        ShipDesign design = ship == null ? null : state.shipDesigns().stream()
                .filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
        if (ship == null || context == null || design == null || !ownerId.equals(ship.ownerEntityId())
                || !ShipCapabilities.cargo(design) || context.hasInterstellarOrder()
                || !context.location().stationaryAt(FleetLocation.Site.docked(project.targetStationId()))
                || !StationDockingCapacity.shipHasStationBerth(state, context, shipId,
                project.targetStationId())) return null;
        return new Transfer(project, fleet, ship, independent);
    }

    private boolean qualifiesForRemainingBill(ConstructionDeploymentProject project, String cargoId) {
        for (var requirement : remainingBill(project).entrySet())
            if (MaterialGradePolicy.qualifyingMaterialIds(requirement.getKey(), MaterialGradePolicy.catalog())
                    .contains(cargoId)) return true;
        return false;
    }

    private Map<String, Double> remainingBill(ConstructionDeploymentProject project) {
        var remaining = new HashMap<String, Double>();
        project.requiredMaterialsKg().forEach((id, amount) -> {
            double outstanding = Math.max(0.0, amount - project.consumedMaterialsKg().getOrDefault(id, 0.0));
            if (outstanding > 1e-6) remaining.put(id, outstanding);
        });
        return remaining;
    }

    private double remainingForCargo(ConstructionDeploymentProject project, String cargoId) {
        var needs = remainingBill(project);
        var left = new HashMap<>(project.stagedMaterialsKg());
        double transferable = 0.0;
        for (var need : needs.entrySet().stream().sorted(java.util.Comparator
                .<Map.Entry<String, Double>>comparingInt(entry -> MaterialGradePolicy.minimumGrade(
                        entry.getKey(), MaterialGradePolicy.catalog())).reversed()
                .thenComparing(Map.Entry::getKey)).toList()) {
            double remaining = need.getValue();
            for (String candidate : MaterialGradePolicy.qualifyingMaterialIds(need.getKey(),
                    MaterialGradePolicy.catalog())) {
                double use = Math.min(remaining, left.getOrDefault(candidate, 0.0));
                if (cargoId.equals(candidate)) transferable += Math.max(0.0, remaining - use);
                remaining -= use;
                left.computeIfPresent(candidate, (id, amount) -> amount - use <= 1e-6 ? null : amount - use);
                if (remaining <= 1e-6) break;
            }
        }
        return transferable;
    }

    private GameState replaceFleet(GameState state, Fleet updated) {
        List<Fleet> fleets = new ArrayList<>(state.fleets());
        fleets.replaceAll(item -> item.id().equals(updated.id()) ? updated : item);
        return state.withFleets(fleets);
    }

    private boolean blank(String value) { return value == null || value.isBlank(); }

    private record Transfer(ConstructionDeploymentProject project, Fleet fleet, ShipInstance ship,
                            IndependentShip independent) { }
}

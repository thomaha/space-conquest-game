package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.ship.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Loads completed-site constructor stock onto a physical freighter for transport. */
public record LoadConstructorBacklogCargoCommand(String ownerId, String projectId, String shipId,
        String materialId, StockKind stockKind, double quantityKg) implements GameCommand {
    public enum StockKind { USABLE, RECYCLABLE }

    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || projectId == null || shipId == null || materialId == null
                || materialId.isBlank() || stockKind == null || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var project = project(state);
        if (project == null || !project.isCompleted()) return false;
        var stock = stockKind == StockKind.USABLE ? project.stagedMaterialsKg() : project.recyclableMaterialsKg();
        var fleet = fleet(state, shipId);
        var independent = independent(state, shipId);
        var ship = fleet == null ? independent == null ? null : independent.ship()
                : fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        var design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        Fleet context = fleet == null ? independent == null ? null : independent.asFleetProxy() : fleet;
        return ownerId.equals(project.ownerEntityId()) && ownerId.equals(context == null ? null : context.ownerEntityId())
                && context != null && FleetPositioning.atSpaceConstructionSite(state, context,
                project.targetSystemId(), project.targetCelestialId())
                && ship != null && ownerId.equals(ship.ownerEntityId()) && design != null
                && ShipCapabilities.cargo(design)
                && !ShipRefitPlan.reserved(state, shipId)
                && !state.shipyardLedger().deployments().containsKey(shipId)
                && cargoMass(ship) + quantityKg <= design.maxCargoMassKg() + 1e-6
                && stock.getOrDefault(materialId, 0.0) + 1e-6 >= quantityKg;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var project = project(state);
        var fleet = fleet(state, shipId);
        var independent = independent(state, shipId);
        var ship = fleet == null ? independent.ship()
                : fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElseThrow();
        var usable = new HashMap<>(project.stagedMaterialsKg());
        var recyclable = new HashMap<>(project.recyclableMaterialsKg());
        var selected = stockKind == StockKind.USABLE ? usable : recyclable;
        double remainingStock = selected.get(materialId) - quantityKg;
        if (remainingStock <= 1e-6) selected.remove(materialId); else selected.put(materialId, remainingStock);
        double totalBulk = project.stagedMaterialsKg().getOrDefault(materialId, 0.0)
                + project.recyclableMaterialsKg().getOrDefault(materialId, 0.0);
        OreInventory ore = project.recoveredOreInventory();
        OreInventory loadedOre = ore.massKg(materialId) <= 1e-6 ? OreInventory.empty()
                : ore.take(materialId, quantityKg, totalBulk);
        OreInventory remainingOre = ore.massKg(materialId) <= 1e-6 ? ore
                : ore.remove(materialId, quantityKg, totalBulk);
        var updatedProject = project.withDeliveryState(true, usable, recyclable, remainingOre);
        var cargo = new HashMap<>(ship.storedCargoKg());
        cargo.merge(materialId, quantityKg, Double::sum);
        var updatedShip = ship.withCargo(cargo)
                .withOreInventory(ship.oreInventory().plus(loadedOre).aligned(cargo));
        List<ConstructionDeploymentProject> projects = state.constructionProjects().stream()
                .filter(item -> !item.projectId().equals(projectId) || hasStock(updatedProject))
                .map(item -> item.projectId().equals(projectId) ? updatedProject : item).toList();
        GameState updated = state.toBuilder().constructionProjects(projects).build();
        if (fleet == null) return updated.withIndependentShips(updated.independentShips().stream()
                .map(item -> item.id().equals(shipId) ? item.withShip(updatedShip) : item).toList());
        return FleetReturnTravel.replace(state.toBuilder().constructionProjects(projects).build(),
                fleet.withShips(fleet.ships().stream().map(item -> item.id().equals(shipId)
                        ? updatedShip : item).toList()));
    }

    private ConstructionDeploymentProject project(GameState state) {
        return state.constructionProjects().stream().filter(item -> projectId.equals(item.projectId()))
                .findFirst().orElse(null);
    }

    private double cargoMass(com.spaceconquest.engine.ship.ShipInstance ship) {
        return ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + ship.passengerCount() * 80.0;
    }

    private Fleet fleet(GameState state, String id) {
        return ShipMiningProcessor.fleet(state, id);
    }

    private IndependentShip independent(GameState state, String id) {
        return state.independentShips().stream().filter(item -> id.equals(item.id())).findFirst().orElse(null);
    }

    private boolean hasStock(ConstructionDeploymentProject project) {
        return !project.stagedMaterialsKg().isEmpty() || !project.recyclableMaterialsKg().isEmpty()
                || !project.recoveredOreInventory().lots().isEmpty();
    }
}

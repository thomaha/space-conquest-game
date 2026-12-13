package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterialCatalog;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.ship.FleetPositioning;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Command to deploy a construction vessel to assemble a macro-structure at target coordinates.
 */
public record DeployConstructionShipCommand(
        String constructionShipId,
        String targetSystemId,
        String targetCelestialId,
        String targetStructureType,
        double requiredTurns,
        ConstructionDeploymentProject.ConstructorDeliveryOrder constructorDeliveryOrder
) implements GameCommand {

    public DeployConstructionShipCommand(String constructionShipId, String targetSystemId,
            String targetCelestialId, String targetStructureType, double requiredTurns) {
        this(constructionShipId, targetSystemId, targetCelestialId, targetStructureType, requiredTurns,
                ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY);
    }

    public DeployConstructionShipCommand {
        if (constructorDeliveryOrder == null)
            constructorDeliveryOrder = ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY;
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || constructionShipId == null || targetSystemId == null
                || targetCelestialId == null || targetStructureType == null) return false;
        String owner = owner(state);
        boolean fleetPresent = state.fleets().stream().anyMatch(fleet ->
                FleetPositioning.atSpaceConstructionSite(state, fleet, targetSystemId,
                        targetCelestialId) && fleet.ships().stream()
                        .anyMatch(ship -> constructionShipId.equals(ship.id())));
        boolean independentPresent = state.independentShips().stream().anyMatch(ship ->
                constructionShipId.equals(ship.id()) && FleetPositioning.atSpaceConstructionSite(state,
                        ship.asFleetProxy(), targetSystemId, targetCelestialId));
        boolean present = (fleetPresent || independentPresent)
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, constructionShipId);
        boolean duplicateElevator = ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR
                .equals(targetStructureType) && (state.spaceElevators().stream()
                .anyMatch(elevator -> targetCelestialId.equals(elevator.planetId()))
                || state.constructionProjects().stream().anyMatch(project ->
                targetCelestialId.equals(project.targetCelestialId())
                        && ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR.equals(
                        project.targetStructureType())));
        boolean elevator = ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR.equals(targetStructureType);
        boolean supportedDeliveryOrder = ConstructionDeploymentProject.TYPE_ORBITAL_STATION.equals(targetStructureType)
                || constructorDeliveryOrder
                == ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY;
        var service = com.spaceconquest.engine.logistics.InfrastructureService.find(targetStructureType);
        var empire = com.spaceconquest.engine.economy.EconomicOwnership.empireFor(state, owner);
        boolean knownSite = knownSite(state);
        return owner != null && knownSite && present && !duplicateElevator
                && constructorDeliveryOrder != null
                && supportedDeliveryOrder
                && com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                .canConstruct(state, owner, targetSystemId)
                && (!elevator || service != null && com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(empire, service.applicationId()))
                && (ConstructionDeploymentProject.TYPE_ORBITAL_STATION
                .equals(targetStructureType) || ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR
                .equals(targetStructureType));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) {
            return state;
        }

        String projId = "proj_" + UUID.randomUUID().toString().substring(0, 8);
        boolean orbitalStation = ConstructionDeploymentProject.TYPE_ORBITAL_STATION.equals(targetStructureType);
        String ownerId = owner(state);
        boolean reusableYard = orbitalStation
                && com.spaceconquest.engine.ship.ShipyardTechnology.reusableConstructionModulePresentAtSite(
                state, ownerId, targetSystemId, targetCelestialId);
        Map<String, Double> bill = ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR
                .equals(targetStructureType) ? ConstructionMaterialCatalog.spaceElevator()
                : ConstructionMaterialCatalog.orbitalStation("steel", 20);
        if (orbitalStation && !reusableYard) {
            var oneShot = com.spaceconquest.engine.ship.ShipyardTechnology.yard(
                    com.spaceconquest.engine.ship.ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
            if (oneShot != null) {
                var withYard = new java.util.HashMap<>(bill);
                oneShot.materialsKg().forEach((material, kg) -> withYard.merge(material, kg, Double::sum));
                bill = Map.copyOf(withYard);
            }
        }
        ConstructionDeploymentProject project = new ConstructionDeploymentProject(
                projId,
                constructionShipId,
                targetSystemId,
                targetCelestialId,
                targetStructureType,
                0.0,
                ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR.equals(targetStructureType)
                        ? com.spaceconquest.engine.logistics.InfrastructureService.find(targetStructureType).capability().infrastructure().constructionWorkPerTier()
                        : requiredTurns > 0.0 ? requiredTurns : 3.0,
                ownerId, bill, Map.of(), null,
                com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                null, null, 20, "steel", 5.0,
                ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR.equals(targetStructureType)
                        ? com.spaceconquest.engine.logistics.InfrastructureService.find(targetStructureType).capability().capacityKgPerTier() : 0, false
        ).withDeliveryOrder(constructorDeliveryOrder)
                .withOrbitalYardMethod(!orbitalStation ? ConstructionDeploymentProject.OrbitalYardMethod.NONE
                        : reusableYard ? ConstructionDeploymentProject.OrbitalYardMethod.REUSABLE
                        : ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT);

        List<ConstructionDeploymentProject> updated = new ArrayList<>(state.constructionProjects());
        updated.add(project);

        return state.toBuilder()
                .constructionProjects(updated)
                .build();
    }

    private boolean knownSite(GameState state) {
        boolean systemExists = state.solarSystems().stream().anyMatch(system -> targetSystemId.equals(system.id()));
        if (!systemExists) return false;
        if (targetSystemId.equals(targetCelestialId)) return true;
        return targetSystemId.equals(com.spaceconquest.engine.industry.ConstructionMaterials
                .systemForBody(state, targetCelestialId));
    }

    private String owner(GameState state) {
        return state.fleets().stream().filter(fleet -> fleet.ships().stream()
                .anyMatch(ship -> constructionShipId.equals(ship.id())))
                .map(fleet -> fleet.ownerEntityId()).findFirst()
                .orElseGet(() -> state.independentShips().stream().filter(ship -> constructionShipId.equals(ship.id()))
                        .map(com.spaceconquest.engine.ship.IndependentShip::ownerEntityId).findFirst().orElse(null));
    }
}

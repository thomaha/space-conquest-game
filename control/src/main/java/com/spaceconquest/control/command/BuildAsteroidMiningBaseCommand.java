package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.EconomicOwnership;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog;
import com.spaceconquest.engine.technology.ApplicationProduction;

import java.util.*;

/** Establishes a researched belt construction project using the reusable constructor at the site. */
public record BuildAsteroidMiningBaseCommand(String ownerId, String shipId, String beltId, String name,
        ConstructionDeploymentProject.ConstructorDeliveryOrder constructorDeliveryOrder)
        implements GameCommand {
    public BuildAsteroidMiningBaseCommand(String ownerId, String shipId, String beltId, String name) {
        this(ownerId, shipId, beltId, name,
                ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY);
    }

    public BuildAsteroidMiningBaseCommand {
        constructorDeliveryOrder = constructorDeliveryOrder == null
                ? ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY
                : constructorDeliveryOrder;
    }
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || name == null || name.isBlank()
                || name.length() > 100 || AsteroidMiningBaseCatalog.capability() == null) return false;
        var capability = AsteroidMiningBaseCatalog.capability();
        var empire = EconomicOwnership.empireFor(state, ownerId);
        var belt = com.spaceconquest.engine.industry.AsteroidBeltFrontier.belt(state, beltId);
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        if (empire == null || !empire.controlledSystemIds().contains(ConstructionMaterials.systemForBody(state, beltId))
                || !ApplicationProduction.isAvailable(empire, AsteroidMiningBaseCatalog.APPLICATION_ID)
                || !ShipyardTechnology.orbitalConstructionYardPresentAtSite(state, ownerId,
                ConstructionMaterials.systemForBody(state, beltId), beltId)
                || belt == null || fleet == null || !ownerId.equals(fleet.ownerEntityId())
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)
                || !fleet.currentSystemId().equals(ConstructionMaterials.systemForBody(state, beltId))
                || !fleet.location().stationaryAt(FleetLocation.Site.deepSpace(beltId))
                || state.asteroidMiningBases().stream().anyMatch(base -> beltId.equals(base.beltId()))
                || state.constructionProjects().stream().anyMatch(project -> beltId.equals(project.targetCelestialId())
                && ConstructionDeploymentProject.TYPE_ASTEROID_MINING_BASE.equals(project.targetStructureType()))) return false;
        var ship = fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        var design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        return ship != null && design != null && ownerId.equals(ship.ownerEntityId())
                && com.spaceconquest.engine.ship.ShipCapabilities.cargo(design);
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        var capability = AsteroidMiningBaseCatalog.capability();
        var requiredMaterials = new HashMap<>(capability.constructionMaterialsKg());
        if (!ShipyardTechnology.reusableConstructionModulePresentAtSite(state, ownerId,
                fleet.currentSystemId(), beltId)) {
            var oneShot = ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
            if (oneShot != null) oneShot.materialsKg().forEach((material, kg) ->
                    requiredMaterials.merge(material, kg, Double::sum));
        }
        var project = new ConstructionDeploymentProject("asteroid-base-" + UUID.randomUUID(), shipId,
                fleet.currentSystemId(), beltId, ConstructionDeploymentProject.TYPE_ASTEROID_MINING_BASE,
                0, capability.constructionWork(), ownerId, Map.copyOf(requiredMaterials),
                Map.of(), name, "PRIVATE", null, null, 0, null, 0, 0, false)
                .withDeliveryOrder(constructorDeliveryOrder)
                .withOrbitalYardMethod(ShipyardTechnology.reusableConstructionModulePresentAtSite(state, ownerId,
                        fleet.currentSystemId(), beltId)
                        ? ConstructionDeploymentProject.OrbitalYardMethod.REUSABLE
                        : ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT);
        return state.toBuilder().constructionProjects(append(state.constructionProjects(), project)).build();
    }

    private static List<ConstructionDeploymentProject> append(List<ConstructionDeploymentProject> projects,
                                                                ConstructionDeploymentProject project) {
        var result = new ArrayList<>(projects);
        result.add(project);
        return result;
    }
}

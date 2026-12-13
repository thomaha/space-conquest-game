package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.AsteroidBeltFrontier;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog;
import com.spaceconquest.engine.technology.ApplicationProduction;
import java.util.Map;

/** Queues the asteroid mining station template as a generic orbital-station project. */
public record BuildAsteroidMiningBaseCommand(String ownerId, String shipId, String beltId, String name,
        ConstructionDeploymentProject.ConstructorDeliveryOrder constructorDeliveryOrder)
        implements GameCommand {
    private static final String BLUEPRINT_ID = "asteroid_mining_station";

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
        var empire = com.spaceconquest.engine.economy.EconomicOwnership.empireFor(state, ownerId);
        String systemId = ConstructionMaterials.systemForBody(state, beltId);
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        if (empire == null || systemId == null || !com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                .canConstruct(state, ownerId, systemId)
                || !ApplicationProduction.isAvailable(empire, AsteroidMiningBaseCatalog.APPLICATION_ID)
                || !ShipyardTechnology.orbitalConstructionYardPresentAtSite(state, ownerId, systemId, beltId)
                || AsteroidBeltFrontier.belt(state, beltId) == null || fleet == null
                || !ownerId.equals(fleet.ownerEntityId())
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)
                || !systemId.equals(fleet.currentSystemId())
                || !fleet.location().stationaryAt(FleetLocation.Site.deepSpace(beltId))) return false;
        var ship = fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        var design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        var command = stationCommand(state);
        return ship != null && design != null && ownerId.equals(ship.ownerEntityId())
                && ShipCapabilities.cargo(design) && command != null && command.validate(state);
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return stationCommand(state).apply(state);
    }

    /** Uses the same application-backed bill shown and queued by generic station construction. */
    public Map<String, Double> materialQuote(GameState state) {
        var command = stationCommand(state);
        return command == null ? Map.of() : command.materialQuote(state);
    }

    private BuildOrbitalStationCommand stationCommand(GameState state) {
        if (state == null || ownerId == null) return null;
        String systemId = ConstructionMaterials.systemForBody(state, beltId);
        var blueprint = ShipyardTechnology.stationBlueprint(BLUEPRINT_ID);
        if (systemId == null || blueprint == null) return null;
        String ownership = state.corporations().stream().anyMatch(item -> ownerId.equals(item.id()))
                ? OrbitalStation.OWNERSHIP_PRIVATE_CORPORATE : OrbitalStation.OWNERSHIP_PUBLIC_STATE;
        int slots = blueprint.occupiedSlots();
        var automatic = BuildOrbitalStationCommand.forAutomatedProduction(state, name, systemId, beltId,
                ownerId, ownership, slots, "steel", 0, 500.0, BLUEPRINT_ID);
        if (automatic == null) return null;
        return new BuildOrbitalStationCommand(name, systemId, beltId, ownerId, ownership, slots, "steel", 0,
                500.0, BLUEPRINT_ID, automatic.structuralMaterialId(), shipId, constructorDeliveryOrder);
    }
}

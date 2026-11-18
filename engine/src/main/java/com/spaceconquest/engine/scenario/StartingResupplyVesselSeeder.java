package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipBlueprintFactory;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipDesignSpecification;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipPowerState;

import java.util.ArrayList;
import java.util.List;

/** Creates scenario-defined resupply craft as real ship designs and docked ships. */
public final class StartingResupplyVesselSeeder {
    public GameState seed(GameState state, GameStartScenario scenario) {
        List<StartingResupplyAssets.Vessel> definitions = StartingResupplyAssets.load().vessels().get(scenario);
        if (definitions == null || definitions.isEmpty()) return state;
        var designs = new ArrayList<>(state.shipDesigns());
        var fleets = new ArrayList<>(state.fleets());
        for (Empire empire : state.empires()) {
            for (StartingResupplyAssets.Vessel definition : definitions) {
                var station = state.orbitalStations().stream()
                        .filter(item -> item.ownerEntityId().equals(empire.id()))
                        .findFirst().orElseThrow(() -> new IllegalStateException("Resupply craft requires its starting orbital"));
                SolarSystem system = state.solarSystems().stream()
                        .filter(item -> item.id().equals(station.systemId())).findFirst().orElseThrow();
                ShipDesign design = createDesign(state, empire, definition);
                if (design.maxCargoMassKg() + 1e-6 < definition.initialCargoKg().values().stream()
                        .mapToDouble(Double::doubleValue).sum())
                    throw new IllegalStateException("Starting resupply cargo exceeds vessel capacity: " + design.id());
                designs.add(design);
                String vesselId = "ship_" + empire.id() + "_" + definition.idSuffix();
                ShipInstance ship = new ShipInstance(vesselId, design.id(), empire.id(),
                        design.calculatedStructuralIntegrity(), 0,
                        design.fuelCapacityKg() * definition.initialFuelFraction(), definition.initialCargoKg(),
                        0, "", ShipInstance.MODE_CONSCIOUS,
                        new ShipPowerState(java.util.Map.of(), "rp1", "uranium", 0, true, 1, 1,
                                0, 0, 0, 0, 0, null, null));
                String fleetId = "fleet_" + empire.id() + "_" + definition.idSuffix();
                fleets.add(new Fleet(fleetId, definition.name(), empire.id(), system.id(), "", 0, 0, 0,
                        false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked(station.id()))));
            }
        }
        return state.withShipDesigns(designs).withFleets(fleets);
    }

    private ShipDesign createDesign(GameState state, Empire empire, StartingResupplyAssets.Vessel asset) {
        String id = asset.designId() + "_" + empire.id();
        var spec = new ShipDesignSpecification(id, asset.name(), empire.id(), "GENERAL_PURPOSE",
                asset.hullMaterialId(), asset.moduleIds(), asset.armorMaterialId(), asset.armorThicknessCm(),
                asset.hullCapacity(), List.of(), asset.missionProfile(), asset.returnProtectionMaterialId());
        var result = ShipBlueprintFactory.evaluate(state, spec);
        if (!result.valid()) throw new IllegalStateException("Invalid starting resupply vessel " + id + ": "
                + String.join("; ", result.errors()));
        return result.design();
    }
}

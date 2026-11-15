package com.spaceconquest.control;

import com.spaceconquest.control.command.DeliverShipCargoToStationCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliverShipCargoToStationCommandTest {
    @Test
    void cargoDeliveryPreservesOreAssayAndProvenance() {
        var assay = new OreAssay(Map.of("iron", 68.0, "oxygen", 32.0));
        var ore = new OreInventory(List.of(new OreLot("iron_ore", "deposit-7", 500,
                assay)));
        var ship = new ShipInstance("miner", "miner-design", "empire", 100, 0, 0,
                Map.of("iron_ore", 500.0), 0, "", "CONSCIOUS", null, null, null, ore);
        var dockedShip = new IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.docked("station")), "ALL");
        var storage = new StationModule("storage", "Cargo storage", StationModule.TYPE_STORAGE, 1,
                100, 0, 0, Map.of(), "", 0, true, 0, 0, 1000, 0, 0, 0, 0, null, null, null);
        var station = new OrbitalStation("station", "Mining station", "sol", "earth", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var state = GameState.builder().orbitalStations(List.of(station))
                .independentShips(List.of(dockedShip)).build();

        var command = new DeliverShipCargoToStationCommand(ship.id(), station.id());
        assertTrue(command.validate(state));
        var updated = command.apply(state);

        var storedOre = updated.orbitalStations().getFirst().storedOreInventory();
        assertEquals(500, storedOre.massKg("iron_ore"), 1e-6);
        assertEquals("deposit-7", storedOre.lots().getFirst().originId());
        assertTrue(assay.sameComposition(storedOre.lots().getFirst().assay()));
        assertEquals(0, updated.independentShips().getFirst().ship().oreInventory().massKg("iron_ore"), 1e-6);
    }

    @Test
    void automatedShipCannotAcceptCargoDeliveryOrderWithoutCommandLink() {
        var design = new ShipDesign("autonomous", "Autonomous freighter", "empire", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_uncrewed_control_module"), "steel", 0, 1000, 0, 0, 0,
                1, 0, 0, false, false);
        var ship = new ShipInstance("freighter", design.id(), "empire", 100, 0, 0, Map.of("steel", 20.0));
        var dockedShip = new IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.docked("station")), "ALL");
        var storage = new StationModule("storage", "Cargo storage", StationModule.TYPE_STORAGE, 1,
                100, 0, 0, Map.of(), "", 0, true, 0, 0, 1000, 0, 0, 0, 0, null, null, null);
        var station = new OrbitalStation("station", "Port", "sol", "earth", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var state = GameState.builder().shipDesigns(List.of(design)).orbitalStations(List.of(station))
                .independentShips(List.of(dockedShip)).build();

        assertFalse(new DeliverShipCargoToStationCommand(ship.id(), station.id()).validate(state));
    }
}

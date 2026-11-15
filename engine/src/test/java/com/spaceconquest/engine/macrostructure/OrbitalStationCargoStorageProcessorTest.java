package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalStationCargoStorageProcessorTest {
    @Test
    void assayedOreMovesIntoExternalStorageOnlyUpToItsRemainingCapacity() {
        var assay = new OreAssay(Map.of("iron", 72.0, "oxygen", 28.0));
        var ore = new OreInventory(List.of(new OreLot("iron_ore", "deposit-9", 500, assay)));
        var storage = new StationModule("storage", "Ore storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true, 0, 0, 300, 0, 0, 0, 0, null);
        var station = station(List.of(storage)).addOre(ore);
        var market = new CommercialHub("hub_station", station.id(), 0.05, 300, 100, 10,
                Map.of("iron_ore", new MarketOrder("iron_ore", 0, 0, 2, 0),
                        "steel", new MarketOrder("steel", 100, 0, 2, 0)));
        var state = GameState.builder().orbitalStations(List.of(station))
                .commercialHubs(List.of(market)).build();

        var updated = new OrbitalStationCargoStorageProcessor().storeCargo(state);

        var warehouse = updated.commercialHubs().getFirst();
        assertEquals(300, warehouse.currentStoredWeightKg(), 1e-6);
        assertEquals(200, warehouse.activeOrders().get("iron_ore").supplyKg(), 1e-6);
        var stored = warehouse.activeOrders().get("iron_ore").oreInventory().lots().getFirst();
        assertEquals("deposit-9", stored.originId());
        assertTrue(assay.sameComposition(stored.assay()));
        assertEquals(300, updated.orbitalStations().getFirst().storedCargoKg().get("iron_ore"), 1e-6);
        assertEquals(300, updated.orbitalStations().getFirst().storedOreInventory().massKg("iron_ore"), 1e-6);
    }

    @Test
    void oreRemainsInHangarWhenStationHasNoExternalStorage() {
        var ore = new OreInventory(List.of(new OreLot("iron_ore", "deposit-9", 500,
                new OreAssay(Map.of("iron", 72.0, "oxygen", 28.0)))));
        var station = station(List.of()).addOre(ore);
        var market = new CommercialHub("hub_station", station.id(), 0.05, 0, 0, 10, Map.of());
        var state = GameState.builder().orbitalStations(List.of(station))
                .commercialHubs(List.of(market)).build();

        var updated = new OrbitalStationCargoStorageProcessor().storeCargo(state);

        assertEquals(500, updated.orbitalStations().getFirst().storedOreInventory().massKg("iron_ore"), 1e-6);
        assertTrue(updated.commercialHubs().getFirst().activeOrders().isEmpty());
    }

    @Test
    void offlineExternalStorageDoesNotAcceptStationCargo() {
        var ore = new OreInventory(List.of(new OreLot("iron_ore", "deposit-9", 500,
                new OreAssay(Map.of("iron", 72.0, "oxygen", 28.0)))));
        var offlineStorage = new StationModule("storage", "Offline storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, false, 0, 0, 300, 0, 0, 0, 0, null);
        var station = station(List.of(offlineStorage)).addOre(ore);
        var market = new CommercialHub("hub_station", station.id(), 0.05, 300, 100, 10,
                Map.of("iron_ore", new MarketOrder("iron_ore", 0, 0, 2, 0)));
        var state = GameState.builder().orbitalStations(List.of(station))
                .commercialHubs(List.of(market)).build();

        var updated = new OrbitalStationCargoStorageProcessor().storeCargo(state);

        assertEquals(500, updated.orbitalStations().getFirst().storedCargoKg().get("iron_ore"), 1e-6);
        assertEquals(100, updated.commercialHubs().getFirst().currentStoredWeightKg(), 1e-6);
    }

    @Test
    void capturedBoiloffMovesFromFuelTanksThroughStationStorageIntoItsLocalHub() {
        var fuelTanks = new StationModule("fuel", "Fuel tanks", StationModule.TYPE_FUEL_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true, 0, 0, 0, 1_000);
        var wareStorage = new StationModule("storage", "External ware storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true, 0, 0, 1_000, 0);
        var station = new OrbitalStation("station", "Orbital refinery", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(fuelTanks, wareStorage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true,
                List.of(), null, 0.0, null, Map.of("methane_gas", 500.0));
        var hub = new CommercialHub("hub", station.id(), 0.05, 1_000, 0, 10, Map.of());
        var state = GameState.builder().orbitalStations(List.of(station)).commercialHubs(List.of(hub)).build();

        var cargoState = new OrbitalFuelGasTransferProcessor().transferToStationCargo(state);
        var storedState = new OrbitalStationCargoStorageProcessor().storeCargo(cargoState);

        assertEquals(0, storedState.orbitalStations().getFirst().storedFuelKg()
                .getOrDefault("methane_gas", 0.0), 1e-6);
        assertEquals(0, storedState.orbitalStations().getFirst().storedCargoKg()
                .getOrDefault("methane_gas", 0.0), 1e-6);
        assertEquals(500, storedState.commercialHubs().getFirst().activeOrders()
                .get("methane_gas").supplyKg(), 1e-6);
        assertEquals(500, storedState.commercialHubs().getFirst().currentStoredWeightKg(), 1e-6);
    }

    @Test
    void capturedGasStaysInFuelTanksUntilTheStationHasCargoCapacity() {
        var fuelTanks = new StationModule("fuel", "Fuel tanks", StationModule.TYPE_FUEL_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true, 0, 0, 0, 1_000);
        var station = new OrbitalStation("station", "Orbital outpost", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(fuelTanks), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true,
                List.of(), null, 0.0, null, Map.of("oxygen_gas", 300.0));
        var state = GameState.builder().orbitalStations(List.of(station)).build();

        var updated = new OrbitalFuelGasTransferProcessor().transferToStationCargo(state);

        assertEquals(300, updated.orbitalStations().getFirst().storedFuelKg().get("oxygen_gas"), 1e-6);
        assertTrue(updated.orbitalStations().getFirst().storedCargoKg().isEmpty());
    }

    @Test
    void receivedAssayedOreAndOrdinaryFreightMoveIntoExternalStorageByAvailableCapacity() {
        var ore = new OreInventory(List.of(new OreLot("titanium_ore", "mining-ship-4", 200,
                new OreAssay(Map.of("Ti", 60.0, "O", 40.0)))));
        var storage = new StationModule("storage", "External ware storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true, 0, 0, 300, 0, 0, 0, 0, null);
        var hangar = new StationModule("cargo-hangar", "Cargo hangar", StationModule.TYPE_CIVILIAN_HANGAR,
                1, 100, 0, 0, Map.of(), "technician", 0, true, 0, 0, 1000, 0, 0, 0, 0, null);
        var station = station(List.of(storage, hangar)).withCargoAndOre(
                Map.of("titanium_ore", 200.0, "zircon_concentrate", 200.0), ore);
        var market = new CommercialHub("hub_station", station.id(), 0.05, 300, 0, 10,
                Map.of("titanium_ore", new MarketOrder("titanium_ore", 0, 0, 2, 0),
                        "zircon_concentrate", new MarketOrder("zircon_concentrate", 0, 0, 3, 0)));
        var state = GameState.builder().orbitalStations(List.of(station)).commercialHubs(List.of(market)).build();

        var updated = new OrbitalStationCargoStorageProcessor().storeCargo(state);
        var warehouse = updated.commercialHubs().getFirst();
        var deliveredStation = updated.orbitalStations().getFirst();

        assertEquals(300, warehouse.currentStoredWeightKg(), 1e-6);
        assertEquals(200, warehouse.activeOrders().get("titanium_ore").supplyKg(), 1e-6);
        assertEquals(100, warehouse.activeOrders().get("zircon_concentrate").supplyKg(), 1e-6);
        assertEquals("mining-ship-4", warehouse.activeOrders().get("titanium_ore")
                .oreInventory().lots().getFirst().originId());
        assertTrue(warehouse.activeOrders().get("zircon_concentrate").oreInventory().lots().isEmpty());
        assertEquals(100, deliveredStation.storedCargoKg().get("zircon_concentrate"), 1e-6);
        assertTrue(deliveredStation.storedOreInventory().lots().isEmpty());
    }

    private OrbitalStation station(List<StationModule> modules) {
        return new OrbitalStation("station", "Mining base", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, modules, Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
    }
}

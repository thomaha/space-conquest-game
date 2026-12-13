package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;

import java.util.HashSet;

final class OrbitalMiningStationCargo {
    private OrbitalMiningStationCargo() {}

    static OrbitalStation station(GameState state, String id) {
        return state.orbitalStations().stream().filter(item -> id.equals(item.id())).findFirst().orElse(null);
    }

    static Fleet fleet(GameState state, String shipId) { return ShipMiningProcessor.fleet(state, shipId); }

    static ShipInstance ship(Fleet fleet, String shipId) {
        return fleet == null ? null : fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
    }

    static boolean supportsCargoTransfer(GameState state, OrbitalStation station, String materialId) {
        if (station == null || !station.isOperational() || materialId == null) return false;
        return supportsCommercialCargo(station) || supportsCrewProvisions(station, materialId);
    }

    private static boolean supportsCrewProvisions(OrbitalStation station, String materialId) {
        if (station.populations().isEmpty() || station.remainingCargoCapacityKg() <= 0
                || station.modules().stream().noneMatch(module -> module.isOnline()
                && StationModule.TYPE_STORAGE.equalsIgnoreCase(module.type()))
                || station.modules().stream().noneMatch(module -> module.isOnline()
                && StationModule.TYPE_HABITATION.equalsIgnoreCase(module.type()))) return false;
        var lifeSupport = station.modules().stream().filter(module -> module.isOnline()
                && StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type())
                && module.resourceRecovery() != null).findFirst().orElse(null);
        if (lifeSupport == null) return false;
        var recovery = lifeSupport.resourceRecovery();
        if (recovery.cabinAtmosphereFillKgPerResident().containsKey(materialId)
                || recovery.cabinAtmosphereLeakageKgPerThousandResidentsPerDay().containsKey(materialId)) return true;
        try {
            var races = DataModelLoader.loadRaces();
            var processor = new PopulationProcessor();
            return station.populations().stream().anyMatch(population -> races.stream()
                    .filter(race -> race.id().equals(population.raceId())).findFirst()
                    .map(race -> processor.calculateDailyMarketRequirements(population.totalCount(), race,
                            "none", true).containsKey(materialId)).orElse(false));
        } catch (java.io.IOException unavailable) {
            return false;
        }
    }

    static boolean supportsCommercialCargo(OrbitalStation station) {
        return station != null && station.isOperational()
                && station.modules().stream().anyMatch(module -> module.isOnline()
                && StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(module.type()))
                && station.cargoCapacityKg() > 0;
    }

    static boolean docked(GameState state, Fleet fleet, String shipId, OrbitalStation station) {
        return fleet != null && station != null && StationDockingCapacity.hasDockingService(station)
                && !fleet.hasInterstellarOrder()
                && station.systemId().equals(fleet.currentSystemId())
                && fleet.location().stationaryAt(FleetLocation.Site.docked(station.id()))
                && StationDockingCapacity.shipHasStationBerth(state, fleet, shipId, station.id());
    }

    static HashSet<String> depositIds(GameState state, String systemId) {
        var deposits = new HashSet<String>();
        state.geologicalDeposits().stream().filter(item -> systemId.equals(
                        ConstructionMaterials.systemForBody(state, item.planetId())))
                .forEach(item -> deposits.add(item.id()));
        return deposits;
    }

    static double eligibleOreKg(GameState state, ShipInstance ship, String systemId, String materialId) {
        if (ship == null) return 0;
        var deposits = depositIds(state, systemId);
        return ship.oreInventory().lots().stream().filter(lot -> materialId.equals(lot.materialId())
                && deposits.contains(lot.originId())).mapToDouble(OreLot::massKg).sum();
    }

    static OreInventory takeSystemOre(GameState state, ShipInstance ship, String systemId,
                                    String materialId, double quantityKg) {
        var deposits = depositIds(state, systemId);
        double eligible = eligibleOreKg(state, ship, systemId, materialId);
        double fraction = Math.min(1, quantityKg / eligible);
        return new OreInventory(ship.oreInventory().lots().stream()
                .filter(lot -> materialId.equals(lot.materialId()) && deposits.contains(lot.originId()))
                .map(lot -> lot.scale(fraction)).toList());
    }

    static double eligibleStationOreKg(GameState state, OrbitalStation station, String materialId) {
        var deposits = depositIds(state, station.systemId());
        return station.storedOreInventory().lots().stream().filter(lot -> materialId.equals(lot.materialId())
                && deposits.contains(lot.originId())).mapToDouble(OreLot::massKg).sum();
    }

    static OreInventory takeStationOre(GameState state, OrbitalStation station,
                                       String materialId, double quantityKg) {
        var deposits = depositIds(state, station.systemId());
        double eligible = eligibleStationOreKg(state, station, materialId);
        double fraction = Math.min(1, quantityKg / eligible);
        return new OreInventory(station.storedOreInventory().lots().stream()
                .filter(lot -> materialId.equals(lot.materialId()) && deposits.contains(lot.originId()))
                .map(lot -> lot.scale(fraction)).toList());
    }

    static GameState replaceShip(GameState state, Fleet fleet, ShipInstance updated) {
        return FleetReturnTravel.replace(state, fleet.withShips(fleet.ships().stream()
                .map(item -> updated.id().equals(item.id()) ? updated : item).toList()));
    }

    static GameState replaceStation(GameState state, OrbitalStation updated) {
        return state.toBuilder().orbitalStations(state.orbitalStations().stream()
                .map(item -> updated.id().equals(item.id()) ? updated : item).toList()).build();
    }

}

package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.industry.PowerGridState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Applies daily orbital station dispatch; minute combat intervals own battery balance during battles. */
public final class OrbitalStationPowerProcessor {
    public record Result(List<OrbitalStation> stations, List<PowerGridState> powerGrids) {
        public Result {
            stations = List.copyOf(stations);
            powerGrids = List.copyOf(powerGrids);
        }
    }

    public Result process(List<OrbitalStation> stations, List<PowerGridState> powerGrids,
                          List<SolarSystem> systems, MacroStructureProcessor processor,
                          Predicate<String> stationCombatActive) {
        var nextStations = new ArrayList<OrbitalStation>();
        var nextGrids = new ArrayList<>(powerGrids);
        for (OrbitalStation station : stations) {
            var priorGrid = powerGrids.stream().filter(grid -> station.id().equals(grid.entityId()))
                    .findFirst().orElse(null);
            double gridCapacityKwh = installedCapacityKwh(station);
            double storedKwh = priorGrid == null ? 0 : Math.min(gridCapacityKwh, priorGrid.currentStoredKwh());
            boolean combatActive = stationCombatActive.test(station.id());
            var result = processor.processOrbitalStation(station, 0.05, systems, storedKwh,
                    gridCapacityKwh, !combatActive, combatActive);
            if (result.updatedStation() == null) continue;
            OrbitalStation powered = OrbitalFuelDeterioration.advanceDay(result.updatedStation());
            nextStations.add(powered);
            updateBatteryGrid(station, powered, priorGrid, storedKwh, combatActive, nextGrids);
        }
        return new Result(nextStations, nextGrids);
    }

    private void updateBatteryGrid(OrbitalStation prior, OrbitalStation powered, PowerGridState priorGrid,
                                   double storedKwh, boolean combatActive, List<PowerGridState> grids) {
        double capacityKwh = installedCapacityKwh(powered);
        double dischargeRateKw = powered.modules().stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerStorageDischargeKw).sum();
        double chargeRateKw = powered.modules().stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerStorageChargeKw).sum();
        if (capacityKwh <= 0 && priorGrid == null) return;
        double nextStoredKwh = combatActive ? Math.min(capacityKwh, storedKwh)
                : dailyStoredCharge(storedKwh, capacityKwh, powered.currentPowerDemandKw(),
                powered.currentPowerGenerationKw(), chargeRateKw, dischargeRateKw);
        double availableBatteryKw = Math.min(dischargeRateKw, storedKwh / 24);
        boolean brownout = powered.currentPowerDemandKw()
                > powered.currentPowerGenerationKw() + availableBatteryKw + 1e-9;
        var grid = new PowerGridState(prior.id(), powered.currentPowerGenerationKw(),
                powered.currentPowerDemandKw(), powered.currentPowerGenerationKw()
                - powered.currentPowerDemandKw(), capacityKwh, nextStoredKwh,
                combatActive ? priorGrid != null && priorGrid.isDeficitBrownoutActive() : brownout,
                priorGrid == null ? 0 : priorGrid.lastCombatBatteryDrawKwh(),
                combatActive && priorGrid != null && priorGrid.combatIndustrySuspended());
        grids.removeIf(item -> prior.id().equals(item.entityId()));
        grids.add(grid);
    }

    private double dailyStoredCharge(double storedKwh, double capacityKwh, double demandKw,
                                     double generationKw, double chargeRateKw, double dischargeRateKw) {
        double deficitKw = Math.max(0, demandKw - generationKw);
        double dischargedKwh = Math.min(storedKwh, Math.min(dischargeRateKw, deficitKw) * 24);
        double afterDischargeKwh = storedKwh - dischargedKwh;
        double surplusKw = Math.max(0, generationKw - demandKw);
        double chargedKwh = Math.min(chargeRateKw, surplusKw) * 24
                * com.spaceconquest.engine.ship.ShipPowerProcessor.CHARGING_EFFICIENCY;
        return Math.clamp(afterDischargeKwh + chargedKwh, 0, capacityKwh);
    }

    private double installedCapacityKwh(OrbitalStation station) {
        return station.modules().stream()
                .mapToDouble(StationModule::powerStorageCapacityKwh).sum();
    }
}

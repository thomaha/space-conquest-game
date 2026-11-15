package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.GameState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Moves captured boiloff from propellant tanks into station cargo for normal local ware storage. */
public final class OrbitalFuelGasTransferProcessor {
    private static final double EPSILON_KG = 1e-6;

    public GameState transferToStationCargo(GameState state) {
        List<OrbitalStation> updatedStations = new ArrayList<>();
        for (OrbitalStation station : state.orbitalStations())
            updatedStations.add(transferStationGas(station));
        return state.toBuilder().orbitalStations(List.copyOf(updatedStations)).build();
    }

    private OrbitalStation transferStationGas(OrbitalStation station) {
        double remainingCargoKg = station.remainingCargoCapacityKg();
        if (remainingCargoKg <= EPSILON_KG) return station;
        OrbitalStation updated = station;
        var cargo = new HashMap<>(station.storedCargoKg());
        for (String gasId : OrbitalFuelDeterioration.vaporProductMaterialIds().stream().sorted().toList()) {
            if (remainingCargoKg <= EPSILON_KG) break;
            double available = updated.storedFuelKg().getOrDefault(gasId, 0.0);
            double transfer = Math.min(available, remainingCargoKg);
            if (transfer <= EPSILON_KG) continue;
            updated = updated.removeFuel(java.util.Map.of(gasId, transfer));
            cargo.merge(gasId, transfer, Double::sum);
            remainingCargoKg -= transfer;
        }
        return updated == station ? station : updated.withCargo(cargo);
    }
}

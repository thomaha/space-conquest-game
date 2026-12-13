package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.RespirationPolicy;
import com.spaceconquest.engine.economy.HouseholdAccount;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Captures respiration exhaust through staffed orbital life-support modules into station cargo. */
public final class OrbitalRespirationGasCaptureProcessor {
    private static final double EPSILON = 1e-8;
    private static final double CO2_KG_PER_OXYGEN_KG = 44.0 / 64.0;
    private static final String CARBON_DIOXIDE = "carbon_dioxide_gas";
    private static final String OXYGEN = "oxygen_gas";

    public GameState process(GameState state, List<Race> races) {
        Map<String, Race> raceById = new HashMap<>();
        races.forEach(race -> raceById.put(race.id(), race));
        Map<String, List<HouseholdAccount>> households = householdsByStation(state.householdAccounts());
        var stations = new ArrayList<OrbitalStation>();
        for (OrbitalStation station : state.orbitalStations())
            stations.add(captureAtStation(station, households.getOrDefault(station.id(), List.of()), raceById));
        return state.toBuilder().orbitalStations(List.copyOf(stations)).build();
    }

    private Map<String, List<HouseholdAccount>> householdsByStation(List<HouseholdAccount> accounts) {
        var grouped = new HashMap<String, List<HouseholdAccount>>();
        for (HouseholdAccount account : accounts)
            grouped.computeIfAbsent(account.bodyId(), ignored -> new ArrayList<>()).add(account);
        return grouped;
    }

    private OrbitalStation captureAtStation(OrbitalStation station, List<HouseholdAccount> households,
                                             Map<String, Race> races) {
        if (!station.isOperational() || households.isEmpty() || station.remainingCargoCapacityKg() <= EPSILON)
            return station;
        double dailyCapacity = station.modules().stream().filter(StationModule::isOnline)
                .filter(module -> StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type()))
                .filter(module -> module.resourceRecovery() != null)
                .mapToDouble(this::staffedCapacity).sum();
        if (dailyCapacity <= EPSILON) return station;
        double emitted = households.stream().mapToDouble(account -> emittedFor(account, races.get(account.raceId())))
                .sum();
        double recoveryFraction = station.modules().stream().filter(StationModule::isOnline)
                .filter(module -> StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type()))
                .map(StationModule::resourceRecovery).filter(java.util.Objects::nonNull)
                .mapToDouble(OrbitalResourceRecovery::respirationOxygenRecoveryFraction).max().orElse(0);
        double oxygenDemand = households.stream()
                .mapToDouble(account -> oxygenDemandAfterShortfall(account, races.get(account.raceId())))
                .sum();
        // Scrub only the CO2 the installed Sabatier recovery capability can process.
        // Remaining scrubbed exhaust is vented instead of consuming the station's
        // limited provision cargo capacity indefinitely.
        double recoverableCarbonDioxide = oxygenDemand * recoveryFraction * CO2_KG_PER_OXYGEN_KG;
        double captured = Math.min(Math.min(Math.min(emitted, dailyCapacity), recoverableCarbonDioxide),
                station.remainingCargoCapacityKg());
        if (captured <= EPSILON) return station;
        var cargo = new HashMap<>(station.storedCargoKg());
        cargo.merge(CARBON_DIOXIDE, captured, Double::sum);
        return station.withCargo(cargo);
    }

    private double staffedCapacity(StationModule module) {
        double capacity = module.resourceRecovery().respirationGasCaptureCapacityKgPerDay();
        if (module.requiredWorkers() <= 0) return capacity;
        return capacity * Math.clamp((double) module.paidWorkers() / module.requiredWorkers(), 0, 1);
    }

    private double emittedFor(HouseholdAccount account, Race race) {
        if (race == null || account.headcount() <= 0) return 0;
        RespirationPolicy.Profile profile = RespirationPolicy.load().forRace(race);
        double theoretical = profile.exhaustKg(account.headcount()).getOrDefault(CARBON_DIOXIDE, 0.0);
        double oxygenRequired = profile.requiredKg(account.headcount()).getOrDefault(OXYGEN, 0.0);
        if (theoretical <= EPSILON || oxygenRequired <= EPSILON) return 0;
        double oxygenShortfall = Math.min(oxygenRequired,
                account.unmetBasicKg().getOrDefault(OXYGEN, 0.0));
        return theoretical * (oxygenRequired - oxygenShortfall) / oxygenRequired;
    }

    private double oxygenDemandAfterShortfall(HouseholdAccount account, Race race) {
        if (race == null || account.headcount() <= 0) return 0;
        double required = RespirationPolicy.load().forRace(race).requiredKg(account.headcount())
                .getOrDefault(OXYGEN, 0.0);
        return Math.max(0, required - account.unmetBasicKg().getOrDefault(OXYGEN, 0.0));
    }
}

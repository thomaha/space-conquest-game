package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.RespirationPolicy;
import com.spaceconquest.engine.Population;

import java.util.HashMap;
import java.util.Map;
import java.util.List;

/** Computes passive data-defined station gas losses from installed life-support modules. */
public final class OrbitalAtmospherePolicy {
    public record ProfilePlan(long residents, Map<String, Double> targetGasKg,
                              Map<String, Double> refillTargetKg,
                              Map<String, Double> dailyLeakageKg,
                              Map<String, Double> dailyRespirationKg,
                              double minimumFraction, boolean lifeSupportOnline) {}
    public record GasReserve(String profileId, String materialId, double cabinKg, double cargoKg,
                             double dailyUseKg, double minimumCabinKg, double daysUntilMinimum,
                             double immediateShortfallKg, boolean lifeSupportOnline) {}

    private OrbitalAtmospherePolicy() {}

    public static Map<String, Double> dailyLeakageKg(OrbitalStation station, Race race, long residents) {
        if (station == null || race == null || residents <= 0) return Map.of();
        String profile = RespirationPolicy.load().profileIdForRace(race);
        var modules = station.modules().stream()
                .filter(module -> StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type()))
                .filter(module -> profile.equals(module.habitationAtmosphereProfileId()))
                .filter(module -> module.resourceRecovery() != null)
                .toList();
        long capacity = modules.stream().mapToLong(StationModule::habitationSupportCapacity).sum();
        if (capacity <= 0) return Map.of();
        double supportedResidents = Math.min(residents, capacity);
        var leakage = new HashMap<String, Double>();
        for (StationModule module : modules) {
            double moduleResidents = supportedResidents * module.habitationSupportCapacity() / capacity;
            module.resourceRecovery().cabinAtmosphereLeakageKgPerThousandResidentsPerDay()
                    .forEach((gas, rate) -> leakage.merge(gas, rate * moduleResidents / 1000.0, Double::sum));
        }
        return Map.copyOf(leakage);
    }

    public static Map<String, ProfilePlan> plans(OrbitalStation station, List<Population> populations,
                                                  Map<String, Race> races) {
        var residents = new HashMap<String, Long>();
        var respirationByProfile = new HashMap<String, Map<String, Double>>();
        RespirationPolicy respiration = RespirationPolicy.load();
        for (Population population : populations) {
            Race race = races.get(population.raceId());
            if (race == null) continue;
            String profile = respiration.profileIdForRace(race);
            residents.merge(profile, population.totalCount(), Long::sum);
            var gases = respirationByProfile.computeIfAbsent(profile, ignored -> new HashMap<>());
            respiration.forRace(race).requiredKg(population.totalCount())
                    .forEach((gas, amount) -> gases.merge(gas, amount, Double::sum));
        }
        var plans = new HashMap<String, ProfilePlan>();
        residents.forEach((profile, count) -> {
            long habitatCapacity = station.modules().stream().filter(module ->
                            StationModule.TYPE_HABITATION.equalsIgnoreCase(module.type())
                                    && profile.equals(module.habitationAtmosphereProfileId()))
                    .mapToLong(module -> module.habitationCapacityResidents() > 0
                            ? module.habitationCapacityResidents() : Math.max(0, module.slotSize()) * 100L).sum();
            var modules = station.modules().stream().filter(module ->
                    StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type())
                            && profile.equals(module.habitationAtmosphereProfileId())
                            && module.resourceRecovery() != null).toList();
            long capacity = Math.min(habitatCapacity,
                    modules.stream().mapToLong(StationModule::habitationSupportCapacity).sum());
            if (capacity <= 0 || count <= 0) return;
            double supported = Math.min(count, capacity);
            long onlineCapacity = modules.stream().filter(StationModule::isOnline)
                    .mapToLong(StationModule::habitationSupportCapacity).sum();
            double refillResidents = Math.min(count, onlineCapacity);
            var target = new HashMap<String, Double>();
            var refillTarget = new HashMap<String, Double>();
            var leakage = new HashMap<String, Double>();
            double minimum = 0;
            for (StationModule module : modules) {
                double residentsOnModule = supported * module.habitationSupportCapacity() / capacity;
                double refillOnModule = module.isOnline() && onlineCapacity > 0
                        ? refillResidents * module.habitationSupportCapacity() / onlineCapacity : 0;
                var capability = module.resourceRecovery();
                capability.cabinAtmosphereFillKgPerResident().forEach((gas, amount) ->
                        target.merge(gas, amount * residentsOnModule, Double::sum));
                capability.cabinAtmosphereFillKgPerResident().forEach((gas, amount) -> {
                    if (refillOnModule > 0) refillTarget.merge(gas, amount * refillOnModule, Double::sum);
                });
                capability.cabinAtmosphereLeakageKgPerThousandResidentsPerDay().forEach((gas, rate) ->
                        leakage.merge(gas, rate * residentsOnModule / 1000.0, Double::sum));
                minimum = Math.max(minimum, capability.cabinAtmosphereMinimumFraction());
            }
            plans.put(profile, new ProfilePlan(count, Map.copyOf(target), Map.copyOf(refillTarget),
                    Map.copyOf(leakage), Map.copyOf(respirationByProfile.getOrDefault(profile, Map.of())),
                    minimum, station.isOperational() && onlineCapacity > 0));
        });
        return Map.copyOf(plans);
    }

    public static List<GasReserve> resupplyStatus(OrbitalStation station) {
        return resupplyStatus(station, raceIndex());
    }

    public static List<GasReserve> resupplyStatus(OrbitalStation station, Map<String, Race> races) {
        if (station == null || station.populations().isEmpty()) return List.of();
        var reserves = new java.util.ArrayList<GasReserve>();
        plans(station, station.populations(), races).forEach((profile, plan) ->
                plan.targetGasKg().keySet().stream().sorted().forEach(gas ->
                        addReserve(reserves, station, profile, gas, plan)));
        return List.copyOf(reserves);
    }

    private static void addReserve(List<GasReserve> reserves, OrbitalStation station, String profile,
                                  String gas, ProfilePlan plan) {
        double cabin = station.cabinAtmosphereByProfile().getOrDefault(profile,
                com.spaceconquest.engine.ship.CabinAtmosphereState.empty()).gasKg().getOrDefault(gas, 0.0);
        double cargo = station.storedCargoKg().getOrDefault(gas, 0.0);
        double dailyUse = plan.dailyLeakageKg().getOrDefault(gas, 0.0)
                + plan.dailyRespirationKg().getOrDefault(gas, 0.0);
        if (dailyUse <= 1e-9) return;
        double minimum = plan.targetGasKg().getOrDefault(gas, 0.0) * plan.minimumFraction();
        double usable = cabin + (plan.lifeSupportOnline() ? cargo : 0.0) - minimum;
        double days = Math.max(0, usable) / dailyUse;
        double accessibleCargo = plan.lifeSupportOnline() ? cargo : 0.0;
        double shortfall = Math.max(0, minimum - cabin - accessibleCargo);
        reserves.add(new GasReserve(profile, gas, cabin, cargo, dailyUse, minimum, days, shortfall,
                plan.lifeSupportOnline()));
    }

    private static Map<String, Race> raceIndex() {
        try {
            return DataModelLoader.loadRaces().stream().collect(
                    java.util.stream.Collectors.toUnmodifiableMap(Race::id, race -> race));
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }
}

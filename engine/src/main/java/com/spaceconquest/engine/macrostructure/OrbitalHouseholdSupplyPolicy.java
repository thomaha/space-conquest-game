package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.RespirationPolicy;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdProvisionPolicy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Calculates station household provision demand from population and current race data. */
public final class OrbitalHouseholdSupplyPolicy {
    public record ProvisionReserve(String materialId, double stockKg, double dailyUseKg,
                                   double recoveredDailyKg, double netDailyLossKg, double daysRemaining,
                                   double wastewaterQueuedKg, double queuedRecoveryKg,
                                   boolean recoveryMeetsDemand) {}

    private OrbitalHouseholdSupplyPolicy() {}

    public static List<ProvisionReserve> resupplyStatus(OrbitalStation station) {
        return resupplyStatus(station, RaceIndex.VALUE);
    }

    public static List<ProvisionReserve> resupplyStatus(OrbitalStation station, List<HouseholdAccount> accounts) {
        return resupplyStatus(station, RaceIndex.VALUE, accounts);
    }

    public static List<ProvisionReserve> resupplyStatus(OrbitalStation station, Map<String, Race> races) {
        return resupplyStatus(station, races, List.of());
    }

    public static List<ProvisionReserve> resupplyStatus(OrbitalStation station, Map<String, Race> races,
                                                        List<HouseholdAccount> accounts) {
        if (station == null || station.populations().isEmpty() || races == null || races.isEmpty()) return List.of();
        Map<String, Double> dailyUse = dailyHouseholdRequirements(station, races);
        var waterPolicy = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load();
        double queuedWastewaterKg = accounts == null ? 0 : accounts.stream()
                .filter(account -> station.id().equals(account.bodyId()))
                .mapToDouble(account -> account.water().wastewater()
                        .massKg(waterPolicy.wastewaterMaterialId())).sum();
        double dailyProvisionCargoFreedKg = dailyUse.entrySet().stream()
                .mapToDouble(entry -> Math.min(Math.max(0, station.storedCargoKg()
                        .getOrDefault(entry.getKey(), 0.0)), entry.getValue())).sum();
        double dailyCargoFreedKg = dailyProvisionCargoFreedKg
                + forecastAtmosphereCargoFreedKg(station, races);
        List<ProvisionReserve> result = new ArrayList<>();
        dailyUse.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            double stock = Math.max(0, station.storedCargoKg().getOrDefault(entry.getKey(), 0.0));
            double grossUse = entry.getValue();
            boolean water = waterPolicy.potableMaterialId().equals(entry.getKey());
            double recovered = water ? OrbitalHouseholdWaterRecoveryProcessor
                    .forecastPotableWaterRecoveryKgPerDay(station,
                            waterPolicy.wastewaterMaterialId(),
                            grossUse * waterPolicy.orbitalWastewaterFraction(), dailyCargoFreedKg) : 0;
            double queuedRecovery = water && queuedWastewaterKg > 0
                    ? Math.max(0, OrbitalHouseholdWaterRecoveryProcessor.forecastPotableWaterRecoveryKgPerDay(
                            station, waterPolicy.wastewaterMaterialId(),
                            grossUse * waterPolicy.orbitalWastewaterFraction() + queuedWastewaterKg,
                            dailyCargoFreedKg) - recovered) : 0;
            double netLoss = Math.max(0, grossUse - recovered);
            boolean recoveryMeetsDemand = water && stock >= grossUse && recovered + 1e-9 >= grossUse;
            double days = grossUse <= 1e-9 ? 0 : stock / grossUse;
            if (water && stock >= grossUse && netLoss > 1e-9)
                days = 1 + (stock - grossUse + queuedRecovery) / netLoss;
            result.add(new ProvisionReserve(entry.getKey(), stock, grossUse, recovered, netLoss, days,
                    water ? queuedWastewaterKg : 0, water ? queuedRecovery : 0, recoveryMeetsDemand));
        });
        return List.copyOf(result);
    }

    private static Map<String, Double> dailyHouseholdRequirements(OrbitalStation station, Map<String, Race> races) {
        var daily = new HashMap<String, Double>();
        station.populations().forEach(population -> {
            Race race = races.get(population.raceId());
            long residents = population.totalCount();
            if (race == null || residents <= 0) return;
            HouseholdProvisionPolicy.dailyRequirements(residents, race, true)
                    .forEach((material, amount) -> daily.merge(material, amount, Double::sum));
        });
        return daily.entrySet().stream().filter(entry -> entry.getValue() > 1e-9)
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private static double forecastAtmosphereCargoFreedKg(OrbitalStation station, Map<String, Race> races) {
        var cargo = new HashMap<>(station.storedCargoKg());
        double initialMass = cargo.values().stream().mapToDouble(Double::doubleValue).sum();
        var atmosphere = OrbitalAtmosphereDay.begin(station, races, cargo);
        var respiration = RespirationPolicy.load();
        var populationProcessor = new PopulationProcessor();
        station.populations().forEach(population -> {
            Race race = races.get(population.raceId());
            long residents = population.totalCount();
            if (race == null || residents <= 0) return;
            var respirationNeed = respiration.forRace(race).requiredKg(residents);
            var requirements = populationProcessor.calculateDailyMarketRequirements(residents, race, "none", true);
            var remaining = atmosphere.consume(respiration.profileIdForRace(race), requirements,
                    respirationNeed, cargo);
            respirationNeed.keySet().forEach(gas -> {
                double stock = cargo.getOrDefault(gas, 0.0);
                double consumed = Math.min(stock, remaining.getOrDefault(gas, 0.0));
                if (consumed > 0) cargo.put(gas, stock - consumed);
            });
        });
        double remainingMass = cargo.values().stream().mapToDouble(Double::doubleValue).sum();
        return Math.max(0, initialMass - remainingMass);
    }

    private static final class RaceIndex {
        private static final Map<String, Race> VALUE = load();

        private static Map<String, Race> load() {
            try {
                return DataModelLoader.loadRaces().stream()
                        .collect(Collectors.toUnmodifiableMap(Race::id, race -> race));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}

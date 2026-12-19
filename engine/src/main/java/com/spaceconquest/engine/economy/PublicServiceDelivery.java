package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;

/** Pure body-local service queries; spending indices and staffing targets remain separate. */
public final class PublicServiceDelivery {
    private PublicServiceDelivery() {}

    public static double materialCoverage(GameState state, String empireId, String bodyId, String sector) {
        return state.planetaryBalanceSheets().stream()
                .filter(s -> empireId.equals(s.empireId()) && bodyId.equals(s.planetId()))
                .map(s -> s.municipalMaterials().serviceCoverage().get(sector))
                .filter(java.util.Objects::nonNull).mapToDouble(MunicipalMaterials.ServiceCoverage::fraction)
                .findFirst().orElse(1);
    }

    public static double factor(GameState state, String empireId, String bodyId, String sector) {
        var policy = MunicipalMaterialPolicy.load().sectors().get(sector);
        if (policy == null) throw new IllegalArgumentException("Unknown public service sector: " + sector);
        double materialFactor = 1 - policy.serviceMaterialDependence()
                * (1 - materialCoverage(state, empireId, bodyId, sector));
        double serviceFactor = ServiceSectorPolicy.load().efficiencyMultiplier(
                state.businessLedger().serviceDeliveryRecord(bodyId).coverage());
        return materialFactor * serviceFactor;
    }

    /** A population-weighted summary, not permission to use inventory from another body. */
    public static double systemFactor(GameState state, SystemEconomy economy, String sector) {
        double weighted = 0, population = 0;
        for (var system : state.solarSystems()) {
            if (!system.id().equals(economy.systemId())) continue;
            for (var planet : system.planets()) {
                long people = planet.populations().stream().mapToLong(Population::totalCount).sum();
                weighted += people * factor(state, economy.empireId(), planet.id(), sector); population += people;
                for (var moon : planet.moons()) {
                    people = moon.populations().stream().mapToLong(Population::totalCount).sum();
                    weighted += people * factor(state, economy.empireId(), moon.id(), sector); population += people;
                }
            }
            for (var belt : system.asteroidBelts()) {
                long people = belt.populations().stream().mapToLong(Population::totalCount).sum();
                weighted += people * factor(state, economy.empireId(), belt.id(), sector); population += people;
            }
        }
        for (var station : state.orbitalStations()) {
            if (!station.systemId().equals(economy.systemId())) continue;
            long people = station.populations().stream().mapToLong(Population::totalCount).sum();
            weighted += people * factor(state, economy.empireId(), station.id(), sector);
            population += people;
        }
        return population <= 0 ? 1 : weighted / population;
    }

    public static SystemEconomy forBody(GameState state, SystemEconomy economy, String bodyId) {
        if (economy == null) return null;
        return economy.withServiceLevels(
                economy.educationLevel() * factor(state, economy.empireId(), bodyId, "education"),
                economy.lawAndOrderLevel() * factor(state, economy.empireId(), bodyId, "law"),
                economy.healthAndWelfareLevel() * factor(state, economy.empireId(), bodyId, "health"),
                economy.infrastructureLevel() * factor(state, economy.empireId(), bodyId, "infrastructure"),
                economy.planetaryMilitiaLevel() * factor(state, economy.empireId(), bodyId, "militia"));
    }

    public static SystemEconomy forSystem(GameState state, SystemEconomy economy) {
        return economy.withServiceLevels(
                economy.educationLevel() * systemFactor(state, economy, "education"),
                economy.lawAndOrderLevel() * systemFactor(state, economy, "law"),
                economy.healthAndWelfareLevel() * systemFactor(state, economy, "health"),
                economy.infrastructureLevel() * systemFactor(state, economy, "infrastructure"),
                economy.planetaryMilitiaLevel() * systemFactor(state, economy, "militia"));
    }
}

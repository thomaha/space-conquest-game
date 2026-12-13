package com.spaceconquest.control;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.economy.HouseholdAccount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpeningPopulationStabilityAuditTest {
    private static final int AUDIT_DAYS = Integer.getInteger("spaceconquest.populationStability.days", 1200);
    private static final int CHECKPOINT_DAYS = 30;
    private final SaveGameManager saves = new SaveGameManager(Path.of("saves/opening_population_stability_20261119"));

    @EnabledIfSystemProperty(named = "spaceconquest.populationStability.enabled", matches = "true")
    @Test
    @Timeout(value = 1800, unit = TimeUnit.SECONDS)
    void freshContemporaryPopulationAndSubsistenceTrend() throws Exception {
        var scenario = GameStartScenario.PRE_SPACE_FLIGHT;
        var engine = new SpaceConquestEngine(scenario);
        engine.applyGameState(new GalaxyGenerator().generateGameState(1, 0, scenario));
        var startTime = engine.getGameClock().getCampaignStartTime();
        long initialPopulation = population(engine.getGameState().solarSystems());
        long minimumPopulation = initialPopulation;
        printSample(engine.getGameState());
        saveAndVerify(engine, startTime);
        for (int day = 1; day <= AUDIT_DAYS; day++) {
            engine.stepTurn();
            minimumPopulation = Math.min(minimumPopulation, population(engine.getGameState().solarSystems()));
            if (day % CHECKPOINT_DAYS == 0 || day >= 215 && day <= 230) printSample(engine.getGameState());
            if (day % CHECKPOINT_DAYS == 0 || day == AUDIT_DAYS) {
                saveAndVerify(engine, startTime);
            }
        }
        long finalPopulation = population(engine.getGameState().solarSystems());
        assertTrue(minimumPopulation >= initialPopulation * 0.95,
                "opening population must not collapse from starvation before the production economy ramps up");
        assertTrue(finalPopulation > 0);
        System.out.printf("population-audit result initial=%d minimum=%d final=%d days=%d%n",
                initialPopulation, minimumPopulation, finalPopulation, AUDIT_DAYS);
    }

    private void saveAndVerify(SpaceConquestEngine engine, java.time.LocalDateTime startTime) throws Exception {
        var state = engine.getGameState();
        var path = saves.save("checkpoint_day_%05d".formatted(state.turn()), state, 1,
                engine.getGameClock().getGameTime().toString(), startTime.toString());
        assertEquals(state, saves.load(path.toFile()).toGameState(state.turn(), state.status()));
        for (Path older : saves.listSaves()) if (!older.equals(path)) java.nio.file.Files.deleteIfExists(older);
    }

    private void printSample(com.spaceconquest.engine.GameState state) {
        var accounts = state.householdAccounts();
        long accounted = accounts.stream().mapToLong(HouseholdAccount::headcount).sum();
        double food = weighted(accounts, HouseholdAccount::wellbeing, wellbeing -> wellbeing.subsistence().foodCoverage());
        double water = weighted(accounts, HouseholdAccount::wellbeing, wellbeing -> wellbeing.subsistence().waterCoverage());
        double other = weighted(accounts, HouseholdAccount::wellbeing, wellbeing -> wellbeing.subsistence().otherEssentialCoverage());
        double unemployment = weighted(accounts, HouseholdAccount::employment, employment -> employment.unemploymentPressure());
        long deaths = accounts.stream().mapToLong(account -> account.wellbeing().subsistence().deathsToday()).sum();
        var homeSystem = state.solarSystems().stream().filter(system -> state.empires().stream()
                .anyMatch(empire -> empire.id().equals("terran_confederation") && empire.controlledSystemIds().contains(system.id())))
                .findFirst().orElseThrow();
        var home = homeSystem.planets().stream().filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow();
        var hub = state.commercialHubs().stream().filter(item -> item.entityId().equals(home.id())).findFirst().orElse(null);
        var foodOrder = hub == null ? null : hub.activeOrders().get("food_matrix");
        var farms = state.industrialFacilities().stream().filter(item -> item.planetId().equals(home.id())
                && item.applicationId().equals("industrial_soil_cultivation")).map(item -> {
                    var account = state.industryAccounts().stream().filter(row -> row.facilityId().equals(item.id())).findFirst().orElse(null);
                    return item.id() + "[staff=" + item.allocatedWorkers() + "/" + (account == null ? 0 : account.paidWorkers())
                            + ", wages=" + (account == null ? 0 : account.wageCostsCredits())
                            + ", salesCredits=" + (account == null ? 0 : account.salesCredits())
                            + ", inputCosts=" + (account == null ? 0 : account.inputCostsCredits())
                            + ", soldFood=" + (account == null ? 0 : account.soldKg().getOrDefault("food_matrix", 0.0))
                            + ", stock=" + (account == null ? 0 : account.unsoldStockKg().getOrDefault("food_matrix", 0.0))
                            + ", produced=" + (account == null ? 0 : account.producedKg().getOrDefault("food_matrix", 0.0))
                            + ", planted=" + (account == null ? 0 : account.farmingState().cultivatedBatches())
                            + ", started=" + (account == null ? -1 : account.farmingState().startedTurn()) + "]";
                }).toList();
        var agricultureCorp = state.corporations().stream().filter(corporation -> corporation.id().endsWith("agriculture"))
                .map(corporation -> corporation.id() + "=" + corporation.liquidCapitalReserves()).toList();
        System.out.printf("population-audit day=%d population=%d householdHeadcount=%d food=%.3f water=%.3f essentials=%.3f unemployment=%.3f deaths=%d marketFood=%s farms=%s agricultureCorp=%s%n",
                state.turn(), population(state.solarSystems()), accounted, food, water, other, unemployment, deaths, foodOrder, farms,
                agricultureCorp);
    }

    private <T> double weighted(List<HouseholdAccount> accounts,
                                java.util.function.Function<HouseholdAccount, T> selector,
                                java.util.function.ToDoubleFunction<T> measure) {
        long total = accounts.stream().mapToLong(HouseholdAccount::headcount).sum();
        if (total == 0) return 1;
        return accounts.stream().mapToDouble(account -> account.headcount() * measure.applyAsDouble(selector.apply(account)))
                .sum() / total;
    }

    private long population(List<com.spaceconquest.engine.SolarSystem> systems) {
        return systems.stream().flatMap(system -> system.planets().stream())
                .flatMap(planet -> planet.populations().stream()).mapToLong(population -> population.totalCount()).sum()
                + systems.stream().flatMap(system -> system.planets().stream()).flatMap(planet -> planet.moons().stream())
                .flatMap(moon -> moon.populations().stream()).mapToLong(population -> population.totalCount()).sum();
    }
}

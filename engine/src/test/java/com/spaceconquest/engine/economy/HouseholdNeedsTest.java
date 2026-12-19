package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.scenario.StartingHouseholdEndowment;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class HouseholdNeedsTest {
    @TempDir Path directory;

    @Test void lessWealthyStrataKeepTheSamePossessionsLongerAndAcquireMissingGoodsMoreSlowly() {
        var p = HouseholdDemandPolicy.load();
        for (var entry : Map.of("farmer", 3.0, "technician", 2.0, "scientist", 1.0).entrySet()) {
            String profession = entry.getKey(); double use = entry.getValue();
            var owned = StartingHouseholdEndowment.load().possessions(profession, 1000);
            var reference = p.needs(profession, 1000); var worn = owned.retire(1, profession);
            assertEquals(1_826.25 * use, p.serviceLifeDays("consumer_goods", profession));
            assertEquals(reference.consumerKg() * 730, owned.assets().massKg("consumer_goods"), 1e-8);
            double dailyWear = reference.consumerKg() * 730 / (1_826.25 * use);
            assertEquals(Math.round(dailyWear), worn.retiredKg().get("consumer_goods"), 1e-8);
            assertEquals(Math.round(dailyWear), p.purchases(profession, 1000, worn).consumerKg(), 1e-8);
            assertEquals(Math.round(reference.consumerKg() * 730 / (365 * use)),
                    p.purchases(profession, 1000, HouseholdDurables.empty()).consumerKg(), 1e-8);
            assertSame(worn, worn.retire(1, "scientist"), "Changing stratum cannot replay retirement");
        }
    }

    @Test void finerAndExclusiveFoodArePaidComfortGroupsWithoutStarvation() throws Exception {
        var state = world("scientist", 1000, 172_000, 0, 0, false);
        state = state.withHouseholdAccounts(state.householdAccounts().stream()
                .map(account -> account.withSavingsCredits(20_000)).toList());
        var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        var a = result.householdAccounts().stream().filter(account -> account.professionId().equals("scientist"))
                .findFirst().orElseThrow();
        assertTrue(a.wellbeing().subsistence().coverage() >= 0.99);
        assertEquals(Set.of("food_matrix", "purified_water"), a.wellbeing().subsistence().requiredKg().keySet());
        double requiredSubsistence = a.wellbeing().subsistence().requiredKg().values().stream()
                .mapToDouble(Double::doubleValue).sum();
        double unmetSubsistence = a.wellbeing().subsistence().unmetKg().values().stream()
                .mapToDouble(Double::doubleValue).sum();
        assertTrue(unmetSubsistence / requiredSubsistence < 0.01);
        assertEquals(0, a.secondaryNeedsMetFraction()); assertEquals(0, a.luxuryNeedsMetFraction());
        assertTrue(a.welfareIncomeCredits() > 0,
                "An unemployed household may receive welfare for essential needs");
        var human = DataModelLoader.loadRaces().stream().filter(r -> r.id().equals("human")).findFirst().orElseThrow();
        var humanNutrients = new PopulationProcessor().calculateDailyNutrientRequirements(1000, human);
        assertEquals(90.0, HouseholdNeedsPolicy.load().foodKg(false, "scientist", 1000, humanNutrients), 1e-9);
        var foodPolicy = HouseholdNeedsPolicy.load();
        double basicKcal = foodPolicy.foodKg(false, "scientist", 1, humanNutrients)
                * foodPolicy.basicFood().kilocaloriesPerKg();
        double exclusiveKcal = foodPolicy.foodKg(true, "scientist", 1, humanNutrients)
                * foodPolicy.luxuryFood().kilocaloriesPerKg();
        double animalSourceKcal = foodPolicy.animalSourceKg("scientist", 1, humanNutrients)
                * foodPolicy.animalSourceFood().kilocaloriesPerKg();
        assertEquals(180, basicKcal, 1e-9);
        assertEquals(1_620, exclusiveKcal, 1e-9);
        assertEquals(3_600, basicKcal + exclusiveKcal + animalSourceKcal, 1e-9);
        var settled = a.withElectricitySettlement(0, 0);
        assertEquals(0, settled.wellbeing().annualShortfallDays(), 1e-9,
                "Missing quality foods must not create health mortality stress");
        assertEquals(0, a.wellbeing().subsistence().settleMortality(state.turn(), 1000).deathsToday());
        var synthetic = DataModelLoader.loadRaces().stream().filter(r -> r.id().equals("synthetic_machine")).findFirst().orElseThrow();
        var nutrients = new PopulationProcessor().calculateDailyNutrientRequirements(1000, synthetic);
        assertEquals(0, HouseholdNeedsPolicy.load().foodKg(false, "scientist", 1000, nutrients));
    }

    @Test void savingsCanSecureSubsistenceButDoNotFundThePreferredFoodPackage() throws Exception {
        var state = world("scientist", 1000, 172_000, 1000, 1000, false);
        var household = state.householdAccounts().getFirst().withSavingsCredits(1_000_000);
        state = state.withHouseholdAccounts(List.of(household));

        var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        var settled = result.householdAccounts().getFirst();

        assertEquals(1, settled.wellbeing().subsistence().coverage(),
                "Savings remain available for the minimum calories needed to survive");
        assertTrue(settled.wellbeing().foodPreferenceHappinessModifier() < 0,
                "Fine and exclusive food purchases must stay within the daily savings allowance");
        assertTrue(settled.savingsCredits() < household.savingsCredits(),
                "The household may spend savings on subsistence even when preferred food is unaffordable");
    }

    @Test void subsistenceShortagesReserveMoneyBeforeAnyComfortPurchases() throws Exception {
        for (boolean missingWater : List.of(false, true)) {
            var state = world("farmer", missingWater ? 1000 : 0, missingWater ? 0 : 1000, 1000, 1000, true);
            var result = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
            var a = result.householdAccounts().getFirst(); var orders = result.commercialHubs().getFirst().activeOrders();
            assertEquals(0, a.wellbeing().subsistence().coverage());
            assertEquals(1000, orders.get("fine_food").supplyKg());
            assertEquals(1000, orders.get("exclusive_food").supplyKg());
            assertTrue(a.durables().assets().lots().isEmpty());
            assertTrue(a.savingsCredits() > 0, "Unavailable subsistence stock cannot justify optional shopping");
        }
    }

    @Test void severeFoodAndWaterShortagesHaveSeparateGracePeriodsAndRecoveryStopsDeaths() {
        var required = Map.of("food_matrix", 100.0, "purified_water", 200.0);
        var food = HouseholdSubsistence.healthy();
        for (int day = 1; day <= 14; day++) {
            food = food.assess(day, required, Map.of("food_matrix", 100.0)).settleMortality(day, 1000);
            assertEquals(0, food.deathsToday());
        }
        food = food.assess(15, required, Map.of("food_matrix", 100.0)).settleMortality(15, 1000);
        assertEquals(5, food.deathsToday()); assertEquals(1, food.waterCoverage());
        var water = waterShortage(3);
        assertEquals(50, water.settleMortality(3, 1000).deathsToday());
        var recovered = water.assess(4, required, Map.of()).settleMortality(4, 1000);
        assertEquals(0, recovered.deathsToday()); assertEquals(0, recovered.waterShortageDays());
        var mild = HouseholdSubsistence.healthy();
        for (int day = 1; day <= 16; day++) mild = mild.assess(day, required, Map.of("food_matrix", 50.0)).settleMortality(day, 1000);
        assertEquals(0, mild.deathsToday()); assertEquals(0, mild.foodShortageDays());
    }

    @Test void mortalityChangesRealPopulationOncePreservesPropertyAndSurvivesReload() throws Exception {
        var state = world("farmer", 1000, 0, 0, 0, false).toBuilder().turn(3).build();
        var account = state.householdAccounts().getFirst().withSubsistenceOutcome(waterShortage(3));
        state = state.withHouseholdAccounts(List.of(account));
        var result = SubsistenceMortality.apply(state); var survivor = result.householdAccounts().getFirst();
        assertEquals(950, survivor.headcount());
        assertEquals(950, result.solarSystems().getFirst().planets().getFirst().populations().getFirst().totalCount());
        assertEquals(50, survivor.wellbeing().subsistence().deathsToday());
        assertEquals(account.durables(), survivor.durables()); assertEquals(account.savingsCredits(), survivor.savingsCredits());
        assertSame(result, SubsistenceMortality.apply(result));
        var manager = new SaveGameManager(directory); var file = directory.resolve("subsistence.scsave").toFile();
        manager.save(file, result, 1, GameClock.START_TIME.toString());
        var loaded = manager.load(file).toGameState(3, "RUNNING");
        assertEquals(result.householdAccounts(), loaded.householdAccounts());
        assertSame(loaded, SubsistenceMortality.apply(loaded));
        var next = survivor.withSubsistenceOutcome(survivor.wellbeing().subsistence().assess(4,
                Map.of("purified_water", 190.0), Map.of("purified_water", 190.0)));
        var after = SubsistenceMortality.apply(loaded.toBuilder().turn(4).householdAccounts(List.of(next)).build());
        assertEquals(903, after.householdAccounts().getFirst().headcount());
        assertEquals(.5, after.householdAccounts().getFirst().wellbeing().subsistence().fractionalDeaths(), 1e-9);
    }

    private HouseholdSubsistence waterShortage(int days) {
        var result = HouseholdSubsistence.healthy();
        for (int day = 1; day <= days; day++) result = result.assess(day,
                Map.of("food_matrix", 100.0, "purified_water", 200.0), Map.of("purified_water", 200.0));
        return result;
    }

    @Test void normalDailyTicksApplySustainedDehydrationToRealResidents() throws Exception {
        var engine = new SpaceConquestEngine(42);
        engine.applyGameState(world("farmer", 1000, 0, 0, 0, false));
        engine.stepTurn(); engine.stepTurn();
        assertEquals(1000, engine.getGameState().solarSystems().getFirst().planets().getFirst().populations().getFirst().totalCount());
        engine.stepTurn();
        var result = engine.getGameState();
        long deaths = result.householdAccounts().stream().mapToLong(a -> a.wellbeing().subsistence().deathsToday()).sum();
        assertTrue(deaths > 0 && deaths <= 50, "New profession groups retain per-cohort fractional death remainders");
        assertEquals(1000 - deaths, result.solarSystems().getFirst().planets().getFirst().populations().getFirst().totalCount());
        assertEquals(1000 - deaths, result.householdAccounts().stream().mapToLong(HouseholdAccount::headcount).sum());
    }

    @Test void professionChangesCarryExistingShortageExposureToTheNewGroup() {
        var original = world("farmer", 0, 0, 0, 0, false).householdAccounts().getFirst().withSubsistenceOutcome(waterShortage(3));
        var counts = Map.of(original.key(), 600L, "earth/human/scientist", 400L);
        var history = HouseholdSubsistence.history("earth/human/scientist", 400, counts, Map.of(original.key(), original));
        assertEquals(3, history.waterShortageDays());
        assertEquals(0, HouseholdSubsistence.history("mars/human/scientist", 400,
                Map.of("mars/human/scientist", 400L), Map.of(original.key(), original)).waterShortageDays());
    }

    private GameState world(String profession, double staples, double water, double fine, double exclusive, boolean emptyPossessions) {
        var people = List.of(new Population("human", Map.of(25, 999L, 30, 1L)));
        var planet = new Planet("earth", "Earth", "", 1, 9.81, 1, 0, 1, "TERRESTRIAL", "BREATHABLE", true, .7, List.of(), List.of(), people);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", List.of(planet), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1000, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var account = new HouseholdAccount("earth", "sol", "owner", "human", profession, 1000, 10000, 0, 0, 0, 0,
                Map.of(), 1, 1, 0, 0, HouseholdWellbeing.healthy(), HouseholdEmployment.none());
        if (!emptyPossessions) account = account.withDurables(StartingHouseholdEndowment.load().possessions(profession, 1000));
        var orders = Map.of("food_matrix", new MarketOrder("food_matrix", staples, 0, 4, 0),
                "purified_water", new MarketOrder("purified_water", water, 0, 1, 0),
                "fine_food", new MarketOrder("fine_food", fine, 0, 8, 0),
                "exclusive_food", new MarketOrder("exclusive_food", exclusive, 0, 24, 0),
                "consumer_goods", new MarketOrder("consumer_goods", 1000, 0, 12, 0),
                "luxury_goods", new MarketOrder("luxury_goods", 1000, 0, 24, 0));
        var hub = new CommercialHub("hub", "earth", 0, 100000, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders);
        return GameState.builder().turn(1).solarSystems(List.of(system)).empires(List.of(owner))
                .commercialHubs(List.of(hub)).householdAccounts(List.of(account)).build();
    }
}

package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.market.CrimeProcessor;
import com.spaceconquest.engine.technology.ResearchWorkforce;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PublicServiceDeliveryTest {
    @TempDir Path directory;

    @Test void localShortagesLimitOnlyTheirSectorWithoutCompoundingOrUsingAnotherBodysSupply() {
        var state = world(Map.of("education", coverage(0), "health", coverage(50)));
        var economy = state.systemEconomies().getFirst();
        var local = PublicServiceDelivery.forBody(state, economy, "earth");
        assertEquals(economy.educationLevel() * .6, local.educationLevel(), 1e-9);
        assertEquals(economy.healthAndWelfareLevel() * .75, local.healthAndWelfareLevel(), 1e-9);
        assertEquals(economy.lawAndOrderLevel(), local.lawAndOrderLevel());
        assertEquals(economy, PublicServiceDelivery.forBody(state, economy, "other"));
        assertEquals(local, PublicServiceDelivery.forBody(state, economy, "earth"));
        assertEquals(economy, state.systemEconomies().getFirst(), "Delivery queries must preserve budget indices and payroll targets");
        assertEquals(.8, PublicServiceDelivery.systemFactor(state, economy, "education"), 1e-9);
        assertEquals(1, PublicServiceDelivery.factor(state, "foreign", "earth", "education"));
    }

    @Test void paidLocalScientistsLoseTrainingOutputAndLawShortagesIncreaseActualCrimeLeakage() {
        var full = world(Map.of("education", coverage(100), "law", coverage(100)));
        var missing = world(Map.of("education", coverage(0), "law", coverage(0)));
        var owner = full.empires().getFirst();
        var scientists = ResearchWorkforce.available(missing, owner);
        assertEquals(2, scientists.size());
        assertEquals(.6, scientists.getFirst().training(), 1e-9);
        assertEquals(1, scientists.getLast().training(), 1e-9);
        assertEquals(ResearchWorkforce.capacity(full, owner), ResearchWorkforce.capacity(missing, owner));
        assertTrue(new CrimeProcessor().processCrime(missing).totalLeakedCredits()
                > new CrimeProcessor().processCrime(full).totalLeakedCredits());
        var unrelated = new Empire("unrelated", "Unrelated", "human", "Hive Mind", 0, 0,
                List.of("elsewhere"), List.of(), Map.of(), List.of(), List.of());
        assertEquals(new CrimeProcessor().processCrime(missing).totalLeakedCredits(),
                new CrimeProcessor().processCrime(missing.withEmpires(List.of(unrelated, owner))).totalLeakedCredits(), 1e-9,
                "Hub services must follow the controlling empire, not empire-list order");
    }

    @Test void systemHappinessAndNewMilitiaInvestmentUseCoverageWhileOldInvestmentOnlyDecays() {
        var full = world(Map.of("militia", coverage(100), "health", coverage(100)));
        var missing = world(Map.of("militia", coverage(0), "health", coverage(0)));
        var processor = new SystemEconomyProcessor();
        var delivered = processor.processSystemEconomies(full);
        var limited = processor.processSystemEconomies(missing);
        assertTrue(limited.happinessModifiersBySystem().get("sol") < delivered.happinessModifiersBySystem().get("sol"));
        var before = full.systemEconomies().getFirst();
        double daily = before.totalBudgetCredits() * before.planetaryMilitiasAllocation();
        assertEquals(daily * .25, delivered.updatedEconomies().getFirst().accumulatedMilitiaInvestment()
                - limited.updatedEconomies().getFirst().accumulatedMilitiaInvestment(), 1e-9);
        assertEquals(delivered.updatedEconomies().getFirst().employedScientists(), limited.updatedEconomies().getFirst().employedScientists());
        assertEquals(full.empires(), limited.updatedEmpires());
    }

    @Test void currentFormatSavePreservesCoverageAndEffectiveLocalServices() throws Exception {
        var state = world(Map.of("education", coverage(25), "health", coverage(0)));
        var manager = new SaveGameManager(directory); var file = directory.resolve("services.scsave").toFile();
        manager.save(file, state, 1, "2027-01-01T08:00:00");
        var loaded = manager.load(file).toGameState(1, "RUNNING");
        assertEquals(state.planetaryBalanceSheets(), loaded.planetaryBalanceSheets());
        assertEquals(PublicServiceDelivery.forBody(state, state.systemEconomies().getFirst(), "earth"),
                PublicServiceDelivery.forBody(loaded, loaded.systemEconomies().getFirst(), "earth"));
    }

    private MunicipalMaterials.ServiceCoverage coverage(double purchased) {
        return new MunicipalMaterials.ServiceCoverage(100, purchased);
    }

    private GameState world(Map<String, MunicipalMaterials.ServiceCoverage> coverage) {
        var people = List.of(new Population("human", Map.of(25, 100_000L)));
        var earth = new Planet("earth", "Earth", "", 1, 9.81, 1, 0, 1, "TERRESTRIAL", "BREATHABLE", true,
                .7, List.of(), List.of(), people);
        var other = new Planet("other", "Other", "", 1, 9.81, 2, 0, 1, "TERRESTRIAL", "BREATHABLE", true,
                .7, List.of(), List.of(), people);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", List.of(earth, other), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 100_000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var materials = new MunicipalMaterials(1, Map.of(), null, Map.of(), Map.of(), Map.of(), 0, 0, coverage);
        var sheet = PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner").withMunicipalMaterials(materials, 0, 0);
        var accounts = new ArrayList<HouseholdAccount>();
        for (String body : List.of("earth", "other")) accounts.add(new HouseholdAccount(body, "sol", "owner", "human",
                "scientist", 10, 100, 1_000, 0, 0, 1_000, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), new HouseholdEmployment(10, 10, 0, 0)));
        var hub = new CommercialHub("market", "earth", .1, 10_000, 1_000, 10,
                Map.of("food_matrix", new MarketOrder("food_matrix", 1_000, 0, 4, 0)));
        return GameState.builder().turn(1).solarSystems(List.of(system)).empires(List.of(owner))
                .systemEconomies(List.of(SystemEconomy.createDefault("sol", "owner", 200_000)))
                .householdAccounts(accounts).planetaryBalanceSheets(List.of(sheet)).commercialHubs(List.of(hub)).build();
    }
}

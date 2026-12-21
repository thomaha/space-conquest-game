package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.market.CrimeProcessor;
import com.spaceconquest.engine.technology.ResearchWorkforce;
import com.spaceconquest.engine.technology.ResearchProject;
import com.spaceconquest.engine.technology.ResearchProcessor;
import com.spaceconquest.engine.technology.ResearchTickProcessor;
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

    @Test void percentageResearchUsesCurrentPaidScientistsAndEducationEachTick() throws Exception {
        var project = new ResearchProject("research", "owner", "electricity", false, 0, 1_000_000, 0, 1)
                .withEffort(50, 0);
        var full = world(Map.of("education", coverage(100))).withResearchProjects(List.of(project));
        var limited = world(Map.of("education", coverage(0))).withResearchProjects(List.of(project));
        var processor = new ResearchProcessor(new java.util.Random(1));
        var ticks = new ResearchTickProcessor();
        var races = DataModelLoader.loadRaces();
        var funded = ticks.process(full, races, processor).projects().getFirst();
        var reduced = ticks.process(limited, races, processor).projects().getFirst();
        assertEquals(50, funded.effortPercent());
        assertEquals(50, reduced.effortPercent());
        assertTrue(reduced.accumulatedPoints() > 0, "The project must be eligible and funded");
        assertTrue(funded.accumulatedPoints() > reduced.accumulatedPoints());
        assertEquals(ResearchWorkforce.capacity(full, full.empires().getFirst()),
                ResearchWorkforce.capacity(limited, limited.empires().getFirst()));

        var unpaid = full.withHouseholdAccounts(List.of()).withResearchProjects(List.of(funded));
        var stalled = ticks.process(unpaid, races, processor).projects().getFirst();
        assertEquals(funded.accumulatedPoints(), stalled.accumulatedPoints());
        assertEquals(50, stalled.effortPercent());
        var restored = full.withResearchProjects(List.of(stalled));
        var resumed = ticks.process(restored, races, processor).projects().getFirst();
        assertEquals(2 * funded.accumulatedPoints(), resumed.accumulatedPoints(), 1e-9);
    }

    @Test void scientistProficiencyImprovesForecastAndTickOutputAtTheSameHeadcount() throws Exception {
        var project = new ResearchProject("research", "owner", "electricity", false, 0, 1_000_000, 0, 1)
                .withEffort(50, 0);
        var state = world(Map.of("education", coverage(100))).withResearchProjects(List.of(project));
        var races = DataModelLoader.loadRaces();
        var catalog = DataModelLoader.loadTechnologies();
        var processor = new ResearchProcessor();
        double[] points = new double[2];
        for (int index = 0; index < points.length; index++) {
            var skills = new HouseholdSkills(.5, index == 0 ? .25 : .75);
            var staffed = state.withHouseholdAccounts(state.householdAccounts().stream()
                    .map(account -> account.withSkills(skills)).toList());
            var owner = staffed.empires().getFirst();
            var funding = com.spaceconquest.engine.technology.ResearchFunding.quote(staffed, owner, races, catalog, processor);
            var estimate = com.spaceconquest.engine.technology.ResearchFeedback.estimate(owner, project, catalog, funding);
            assertEquals(10, estimate.fundedScientists());
            points[index] = estimate.pointsPerDay();
            assertEquals(points[index], new ResearchTickProcessor().process(staffed, races, processor)
                    .projects().getFirst().accumulatedPoints(), 1e-9);
        }
        assertTrue(points[1] > points[0]);
    }

    @Test void fundedScientistVacanciesFillAtMonthlyReviews() throws Exception {
        var state = world(Map.of()).withTurn(2);
        var expandedEducation = educationBudget(1.0);
        state = state.withSystemEconomies(List.of(expandedEducation));
        var owner = state.empires().getFirst();
        var processor = new HouseholdEconomyProcessor();
        var races = DataModelLoader.loadRaces();
        assertEquals(20, ResearchWorkforce.capacity(state, owner));

        var ordinaryDay = state.withHouseholdAccounts(processor.process(state, races).householdAccounts());
        assertEquals(20, ResearchWorkforce.capacity(ordinaryDay, owner));

        var february = ordinaryDay.withTurn(31);
        var first = february.withHouseholdAccounts(processor.process(february, races).householdAccounts());
        long firstPayroll = ResearchWorkforce.capacity(first, owner);
        assertTrue(firstPayroll > 20);
        assertTrue(firstPayroll < expandedEducation.employedScientists());
        var nextDay = first.withTurn(32);
        var held = nextDay.withHouseholdAccounts(processor.process(nextDay, races).householdAccounts());
        assertEquals(firstPayroll, ResearchWorkforce.capacity(held, owner));

        var march = held.withTurn(59);
        var second = march.withHouseholdAccounts(processor.process(march, races).householdAccounts());
        long beforeCut = ResearchWorkforce.capacity(second, owner);
        assertTrue(beforeCut > firstPayroll);
        assertTrue(beforeCut < expandedEducation.employedScientists());

        var cut = second.withTurn(60).withSystemEconomies(List.of(educationBudget(0.0)));
        var afterCut = cut.withHouseholdAccounts(processor.process(cut, races).householdAccounts());
        assertEquals(0, afterCut.householdAccounts().stream()
                .filter(a -> a.professionId().equals("teacher") || a.professionId().equals("scientist"))
                .mapToLong(a -> a.employment().publicWorkers()).sum());
        assertEquals(second.householdAccounts().getFirst().skills(), afterCut.householdAccounts().getFirst().skills());

        var restored = afterCut.withTurn(61).withSystemEconomies(List.of(expandedEducation));
        var beforeReview = restored.withHouseholdAccounts(processor.process(restored, races).householdAccounts());
        assertEquals(0, ResearchWorkforce.capacity(beforeReview, owner));
        var april = beforeReview.withTurn(90);
        var reopened = april.withHouseholdAccounts(processor.process(april, races).householdAccounts());
        long afterReview = ResearchWorkforce.capacity(reopened, owner);
        assertTrue(afterReview > 0);
        assertTrue(afterReview < beforeCut);
    }

    private SystemEconomy educationBudget(double allocation) {
        return new SystemEconomy("sol", "owner", allocation, 0, 0, 0, 0, 1_000_000 * allocation, 0,
                1, 0, 0, 0, 0, 0, Math.round(1_000 * allocation), 0, 0, 0, 0, 0, 0, 0);
    }

    @Test void workersCanQualifyForFundedPositionsBeforeTheMonthlyHiringReview() throws Exception {
        var state = world(Map.of()).withTurn(2).withSystemEconomies(List.of(educationBudget(1.0)));
        var workers = state.householdAccounts().stream().map(account -> new HouseholdAccount(
                account.bodyId(), account.systemId(), account.empireId(), account.raceId(), "industrial_worker",
                100_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none())).toList();
        state = state.withHouseholdAccounts(workers);
        var processor = new HouseholdEconomyProcessor();
        var races = DataModelLoader.loadRaces();
        var trained = processor.process(state, races).householdAccounts().stream()
                .filter(account -> "scientist".equals(account.professionId())).toList();
        assertTrue(trained.stream().mapToLong(HouseholdAccount::headcount).sum() > 0);
        assertEquals(0, trained.stream().mapToLong(account -> account.employment().publicWorkers()).sum());

        var withTeacher = new ArrayList<>(workers);
        long withoutLocalTeaching = trained.stream().filter(account -> "earth".equals(account.bodyId()))
                .mapToLong(HouseholdAccount::headcount).sum();
        // Use enough staffed teachers for the education signal to clear the daily integer hiring step.
        withTeacher.add(teacher("earth", 10_000, 10_000, 1, 1));
        var taught = processor.process(state.withHouseholdAccounts(withTeacher), races).householdAccounts();
        long withLocalTeaching = taught.stream().filter(account -> "earth".equals(account.bodyId())
                && "scientist".equals(account.professionId())).mapToLong(HouseholdAccount::headcount).sum();
        assertTrue(withLocalTeaching > withoutLocalTeaching);
    }

    @Test void dailyLearningUsesBudgetCoverageInsteadOfMaterialDeliveries() {
        var initial = world(Map.of("education", coverage(0)));
        var accounts = new ArrayList<>(initial.householdAccounts().stream()
                .map(account -> account.withSkills(new HouseholdSkills(.4, .5))).toList());
        accounts.add(teacher("earth", 1, .4, .5));
        accounts.add(teacher("other", 1, .4, .5));
        var state = initial.withHouseholdAccounts(accounts).withSystemEconomies(List.of(educationBudget(1.0)));
        var learned = WorkforceSkillPolicy.settleDailyLearning(state);
        assertTrue(learned.getFirst().skills().education() > .4);
        assertEquals(learned.getFirst().skills().education(), learned.get(1).skills().education());
        assertTrue(learned.getFirst().skills().proficiency() > .5);
        assertEquals(learned.getFirst().skills().proficiency(), learned.get(1).skills().proficiency());
        assertEquals(.4, state.householdAccounts().getFirst().skills().education());

        var halfBudget = WorkforceSkillPolicy.settleDailyLearning(state.withSystemEconomies(List.of(educationBudget(0.5))));
        assertEquals((learned.getFirst().skills().education() - .4) / 2,
                halfBudget.getFirst().skills().education() - .4, 1e-9);
        var excessBudget = WorkforceSkillPolicy.settleDailyLearning(state.withSystemEconomies(List.of(educationBudget(1.0))));
        assertEquals(learned.getFirst().skills().education(), excessBudget.getFirst().skills().education(), 1e-9);

        var withoutSchools = WorkforceSkillPolicy.settleDailyLearning(state.withSystemEconomies(List.of()));
        assertEquals(.4, withoutSchools.getFirst().skills().education());
        assertTrue(withoutSchools.getFirst().skills().proficiency() > .5);
        assertTrue(withoutSchools.getFirst().skills().proficiency() < learned.getFirst().skills().proficiency());
    }

    @Test void localPaidTeacherCountEducationAndProficiencyAllAffectLearning() {
        var initial = world(Map.of("education", coverage(100)));
        var learner = initial.householdAccounts().getFirst().withSkills(new HouseholdSkills(.4, .5));
        double noLocalTeacher = learnedEducation(initial, learner, teacher("other", 1, 1, 1));
        double unpaidTeacher = learnedEducation(initial, learner, teacher("earth", 0, 1, 1));
        double baseline = learnedEducation(initial, learner, teacher("earth", 1, .25, .25));
        assertEquals(.4, noLocalTeacher);
        assertEquals(.4, unpaidTeacher);
        assertTrue(baseline > .4);
        assertTrue(learnedEducation(initial, learner, teacher("earth", 1, .75, .25)) > baseline);
        assertTrue(learnedEducation(initial, learner, teacher("earth", 1, .25, .75)) > baseline);
    }

    private double learnedEducation(GameState state, HouseholdAccount learner, HouseholdAccount teacher) {
        return WorkforceSkillPolicy.settleDailyLearning(state.withHouseholdAccounts(List.of(learner, teacher)))
                .getFirst().skills().education();
    }

    private HouseholdAccount teacher(String body, long paid, double education, double proficiency) {
        return teacher(body, 10, paid, education, proficiency);
    }

    private HouseholdAccount teacher(String body, long headcount, long paid,
                                     double education, double proficiency) {
        return new HouseholdAccount(body, "sol", "owner", "human", "teacher", headcount, 0, 10 * paid, 0, 0, 0,
                Map.of(), 1, 1, 0, 0, HouseholdWellbeing.healthy(), new HouseholdEmployment(headcount, paid, 0, 0))
                .withSkills(new HouseholdSkills(education, proficiency));
    }

    @Test void systemHappinessAndNewMilitiaInvestmentUseCoverageWhileOldInvestmentOnlyDecays() {
        var full = world(Map.of("militia", coverage(100), "health", coverage(100)));
        var missing = world(Map.of("militia", coverage(0), "health", coverage(0)));
        var processor = new SystemEconomyProcessor();
        var delivered = processor.processSystemEconomies(full);
        var limited = processor.processSystemEconomies(missing);
        assertTrue(limited.happinessModifiersBySystem().get("sol") < delivered.happinessModifiersBySystem().get("sol"));
        var before = full.systemEconomies().getFirst();
        double daily = before.sectorBudget(full, "militia");
        double coverageDifference = PublicServiceDelivery.systemFactor(full, before, "militia")
                - PublicServiceDelivery.systemFactor(missing, before, "militia");
        assertEquals(daily * coverageDifference, delivered.updatedEconomies().getFirst().accumulatedMilitiaInvestment()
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

package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.demographics.CitizenCohort;
import com.spaceconquest.engine.industry.IndustrialFacility;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HouseholdJobMobilityTest {
    @Test
    void populationCohortsKeepEmploymentAgeBandsWithoutFragmentingEveryExactAge() {
        var population = new Population("human", Map.of(0, 100L, 17, 100L,
                18, 200L, 64, 200L, 65, 50L, 90, 50L));

        var cohorts = new HouseholdJobMobility().populationCohorts("earth", "sol",
                List.of(population), Map.of());
        Map<Integer, Long> countsByEmploymentAge = new java.util.TreeMap<>();
        cohorts.forEach(cohort -> countsByEmploymentAge.merge(cohort.ageBracket(), cohort.headcount(), Long::sum));

        assertEquals(Map.of(0, 200L, 18, 400L, 65, 100L), countsByEmploymentAge);
        assertEquals(cohorts.size(), cohorts.stream()
                .map(cohort -> cohort.professionId() + "/" + cohort.ageBracket())
                .distinct().count(), "Each profession should have at most one cohort per employment age band");
    }

    @Test
    void smallCohortsRetrainGraduallyAndRespectFundedVacancies() {
        HouseholdJobMobility mobility = new HouseholdJobMobility();
        List<Population> population = List.of(new Population("human", Map.of(30, 100L)));
        HouseholdAccount worker = account("industrial_worker", 100);
        HouseholdAccount engineer = account("engineer", 0);
        long retrained = 0;
        for (long turn = 0; turn < 1_000 && retrained < 10; turn++) {
            var cohorts = mobility.distributeWithTransitions("earth", "sol", population,
                    Map.of(worker.key(), worker, engineer.key(), engineer),
                    Map.of("engineer", 10L), List.of(), null, 0, turn).cohorts();
            assertEquals(100L, cohorts.stream().mapToLong(CitizenCohort::headcount).sum());
            retrained = cohortCount(cohorts, "engineer", 18);
            worker = account("industrial_worker", cohortCount(cohorts, "industrial_worker", 18));
            engineer = account("engineer", retrained);
        }
        assertEquals(10, retrained, "Gradual training should eventually fill the funded vacancies");
    }

    @Test
    void idleInstalledCapacityDoesNotKeepUnemployedWorkersFromRetrainingIntoActiveJobs() {
        var mobility = new HouseholdJobMobility();
        var workers = account("industrial_worker", 100_000);
        var population = List.of(new Population("human", Map.of(30, 100_000L)));
        var idleFactory = new IndustrialFacility("idle-factory", "earth", "machinery_manufacturing",
                "emp", IndustrialFacility.PUBLIC_STATE, 1, 100_000, "industrial_worker", false, 0);
        var activeJobs = Map.of(idleFactory.id(), 0);

        var distribution = mobility.distributeWithTransitions("earth", "sol", population,
                Map.of(workers.key(), workers), Map.of("engineer", 10_000L), List.of(idleFactory),
                activeJobs, null, 1, 1);

        assertTrue(cohortCount(distribution.cohorts(), "engineer", 18) > 0,
                "Idle installed capacity must not count as jobs when workers are being assigned to current vacancies");
        assertEquals(100_000L, distribution.cohorts().stream().mapToLong(CitizenCohort::headcount).sum());
    }

    @Test
    void artisanActivitiesCreateASeparateProfessionCohortWithoutChangingPopulationTotal() {
        var mobility = new HouseholdJobMobility();
        var population = List.of(new Population("human", Map.of(30, 1_000L)));
        var work = new HouseholdEmployment(1_000, 0, 0, 0, 100, 0.0,
                Map.of("farming", 60L, "fishing", 40L));
        var industrial = new HouseholdAccount("earth", "sol", "emp", "human", "industrial_worker",
                1_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), work);

        var cohorts = mobility.distribute("earth", "sol", population,
                Map.of(industrial.key(), industrial), Map.of(), List.of());

        assertEquals(1_000L, cohorts.stream().mapToLong(CitizenCohort::headcount).sum());
        assertTrue(cohorts.stream().anyMatch(cohort -> "artisan".equals(cohort.professionId())
                && cohort.headcount() > 0));
    }

    @Test
    void formalHiringCanRecruitUnassignedWorkersFromTheArtisanProfession() {
        var mobility = new HouseholdJobMobility();
        var employment = new HouseholdEmployment(100, 0, 0, 0, 10, 0.0,
                Map.of("farming", 10L));
        var artisan = new HouseholdAccount("earth", "sol", "emp", "human", "artisan",
                100, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment);

        var cohorts = mobility.distribute("earth", "sol",
                List.of(new Population("human", Map.of(30, 100L))),
                Map.of(artisan.key(), artisan), Map.of("industrial_worker", 100L), List.of());

        assertEquals(100L, cohorts.stream().mapToLong(CitizenCohort::headcount).sum());
        assertTrue(cohorts.stream().anyMatch(cohort -> "industrial_worker".equals(cohort.professionId())
                && cohort.headcount() > 0));
    }

    @Test
    void formalHiringCanRecruitArtisansEvenWhenAllAreInActiveArtisanActivities() {
        var mobility = new HouseholdJobMobility();
        var employment = new HouseholdEmployment(100, 0, 0, 0, 100, 0.0,
                Map.of("farming", 100L));
        var artisan = new HouseholdAccount("earth", "sol", "emp", "human", "artisan",
                100, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment);

        var cohorts = mobility.distribute("earth", "sol",
                List.of(new Population("human", Map.of(30, 100L))),
                Map.of(artisan.key(), artisan), Map.of("industrial_worker", 100L), List.of());

        assertEquals(100L, cohorts.stream().mapToLong(CitizenCohort::headcount).sum());
        assertTrue(cohortCount(cohorts, "industrial_worker", 18) > 0);
        assertTrue(cohortCount(cohorts, "artisan", 18) < 100);
    }

    @Test
    void workersInFundedFormalJobsAreNotReclassifiedAsArtisans() {
        var mobility = new HouseholdJobMobility();
        var employment = new HouseholdEmployment(100, 0, 0, 0, 10, 0.0,
                Map.of("consumer_goods", 10L));
        var industrial = new HouseholdAccount("earth", "sol", "emp", "human", "industrial_worker",
                100, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment);

        var cohorts = mobility.distribute("earth", "sol",
                List.of(new Population("human", Map.of(30, 100L))),
                Map.of(industrial.key(), industrial), Map.of("industrial_worker", 100L), List.of());

        assertEquals(100L, cohorts.stream().mapToLong(CitizenCohort::headcount).sum());
        assertEquals(0L, cohorts.stream().filter(cohort -> "artisan".equals(cohort.professionId()))
                .mapToLong(CitizenCohort::headcount).sum());
    }

    @Test
    void artisansRemainArtisansWhenThereIsNoFundedFormalVacancy() {
        var mobility = new HouseholdJobMobility();
        var employment = new HouseholdEmployment(100, 0, 0, 0, 50, 0.0,
                Map.of("farming", 50L));
        var artisan = new HouseholdAccount("earth", "sol", "emp", "human", "artisan",
                100, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment);

        var cohorts = mobility.distribute("earth", "sol",
                List.of(new Population("human", Map.of(30, 100L))),
                Map.of(artisan.key(), artisan), Map.of(), List.of());

        assertEquals(100L, cohortCount(cohorts, "artisan", 18));
        assertEquals(0L, cohorts.stream().filter(cohort -> "industrial_worker".equals(cohort.professionId()))
                .mapToLong(CitizenCohort::headcount).sum());
    }

    @Test
    void artisansDoNotLeaveForAnEqualPayingFormalJob() {
        var mobility = new HouseholdJobMobility();
        var employment = new HouseholdEmployment(100, 0, 0, 0, 50, 0.0,
                Map.of("farming", 50L));
        var artisan = new HouseholdAccount("earth", "sol", "emp", "human", "artisan",
                100, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment);

        var cohorts = mobility.distribute("earth", "sol",
                List.of(new Population("human", Map.of(30, 100L))),
                Map.of(artisan.key(), artisan), Map.of("service_worker", 100L), List.of());

        assertEquals(100L, cohortCount(cohorts, "artisan", 18));
        assertEquals(0L, cohortCount(cohorts, "service_worker", 18));
    }

    @Test
    void dependentsMoveProportionallyWithArtisanEntrants() {
        var mobility = new HouseholdJobMobility();
        var employment = new HouseholdEmployment(1_000, 0, 0, 0, 100, 0.0,
                Map.of("farming", 100L));
        var industrial = new HouseholdAccount("earth", "sol", "emp", "human", "industrial_worker",
                1_500, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment, HouseholdDurables.empty(), HouseholdWater.empty(),
                new HouseholdSkills(0.4, 0.6));

        var distribution = mobility.distributeWithTransitions("earth", "sol",
                List.of(new Population("human", Map.of(10, 500L, 30, 500L, 70, 500L))),
                Map.of(industrial.key(), industrial), Map.of(), List.of(), null, 0, 1);
        var cohorts = distribution.cohorts();

        assertEquals(1_500L, cohorts.stream().mapToLong(CitizenCohort::headcount).sum());
        assertEquals(25L, cohortCount(cohorts, "artisan", 18));
        assertEquals(25L, cohortCount(cohorts, "artisan", 0));
        assertEquals(25L, cohortCount(cohorts, "artisan", 65));
        assertEquals(475L, cohortCount(cohorts, "industrial_worker", 18));
        assertEquals(475L, cohortCount(cohorts, "industrial_worker", 0));
        assertEquals(475L, cohortCount(cohorts, "industrial_worker", 65));
        assertEquals(75L, distribution.sourceProfessionsByTarget().get("human/artisan/artisan")
                .get("industrial_worker|comfortable"));
        assertTrue(cohorts.stream().filter(cohort -> "artisan".equals(cohort.professionId()))
                .allMatch(cohort -> "artisan".equals(cohort.incomeStratumId())));
        assertEquals(1_425L, distribution.sourceProfessionsByTarget().get("human/industrial_worker/comfortable")
                .get("industrial_worker|comfortable"));
        assertEquals(new HouseholdSkills(0.4, 0.6), cohorts.stream()
                .filter(cohort -> "artisan".equals(cohort.professionId()) && cohort.ageBracket() != 18)
                .findFirst().orElseThrow().skills());
    }

    @Test
    void dependentsMoveProportionallyWhenArtisansTakeFormalJobs() {
        var mobility = new HouseholdJobMobility();
        var employment = new HouseholdEmployment(1_000, 0, 0, 0, 100, 0.0,
                Map.of("farming", 100L));
        var artisan = new HouseholdAccount("earth", "sol", "emp", "human", "artisan",
                1_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment);

        var cohorts = mobility.distribute("earth", "sol",
                List.of(new Population("human", Map.of(10, 500L, 30, 500L))),
                Map.of(artisan.key(), artisan), Map.of("industrial_worker", 100L), List.of());
        long hiredAdults = cohortCount(cohorts, "industrial_worker", 18);
        long hiredDependents = cohortCount(cohorts, "industrial_worker", 0);

        assertTrue(hiredAdults > 0);
        assertEquals(hiredAdults, hiredDependents);
        assertEquals(1_000L, cohorts.stream().mapToLong(CitizenCohort::headcount).sum());
    }

    @Test
    void smallDependentCohortsAreNotPermanentlyStrandedByWholePersonRounding() {
        var mobility = new HouseholdJobMobility();
        var employment = new HouseholdEmployment(501, 0, 0, 0, 500, 0.0,
                Map.of("farming", 500L));
        var industrial = new HouseholdAccount("earth", "sol", "emp", "human", "industrial_worker",
                501, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment);
        var population = List.of(new Population("human", Map.of(10, 1L, 30, 500L)));
        boolean dependentMoved = false;

        for (long turn = 0; turn < 1_000 && !dependentMoved; turn++) {
            var cohorts = mobility.distributeWithTransitions("earth", "sol", population,
                    Map.of(industrial.key(), industrial), Map.of(), List.of(), null, 0, turn).cohorts();
            dependentMoved = cohortCount(cohorts, "artisan", 0) > 0;
            assertEquals(501L, cohorts.stream().mapToLong(CitizenCohort::headcount).sum());
        }

        assertTrue(dependentMoved, "Turn-seeded rounding should eventually move the dependent");
    }

    @Test
    void smallArtisanTransitionsDoNotCompoundSourceAndDestinationRounding() {
        var mobility = new HouseholdJobMobility();
        var employment = new HouseholdEmployment(10, 0, 0, 0, 10, 0.0,
                Map.of("farming", 10L));
        var industrial = new HouseholdAccount("earth", "sol", "emp", "human", "industrial_worker",
                10, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment);
        var population = List.of(new Population("human", Map.of(30, 10L)));
        long transitions = 0;

        for (long turn = 0; turn < 200; turn++) {
            var cohorts = mobility.distributeWithTransitions("earth", "sol", population,
                    Map.of(industrial.key(), industrial), Map.of(), List.of(), null, 0, turn).cohorts();
            transitions += cohortCount(cohorts, "artisan", 18);
        }

        assertTrue(transitions >= 70 && transitions <= 130,
                "The 5% daily rate should average close to one-half worker across 200 identical trials");
    }

    private long cohortCount(List<CitizenCohort> cohorts, String profession, int ageBracket) {
        return cohorts.stream().filter(cohort -> profession.equals(cohort.professionId())
                        && cohort.ageBracket() == ageBracket)
                .mapToLong(CitizenCohort::headcount).sum();
    }

    private HouseholdAccount account(String profession, long headcount) {
        return new HouseholdAccount("earth", "sol", "emp", "human", profession,
                headcount, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none());
    }

    @Test
    void retrainingKeepsEducationAndUsesTheDestinationProficiencyRange() {
        double scientistGain = entrantProficiency("scientist", .8) - entrantProficiency("scientist", .2);
        double minerGain = entrantProficiency("miner", .8) - entrantProficiency("miner", .2);
        assertTrue(minerGain > 0);
        assertTrue(scientistGain > minerGain);
    }

    @Test
    void betterEducationHasALargerProportionalEffectOnScientistTraining() {
        long scientistsWithoutSchools = retrainedWorkers("scientist", 0);
        long scientistsWithSchools = retrainedWorkers("scientist", 1);
        long minersWithoutSchools = retrainedWorkers("miner", 0);
        long minersWithSchools = retrainedWorkers("miner", 1);
        assertTrue(scientistsWithoutSchools > 0);
        assertTrue(minersWithoutSchools > scientistsWithoutSchools);
        assertTrue(minersWithSchools > minersWithoutSchools);
        assertTrue(scientistsWithSchools * minersWithoutSchools > minersWithSchools * scientistsWithoutSchools);
        assertTrue(minersWithSchools <= 100, "Training must respect the source workforce limit");
    }

    private long retrainedWorkers(String target, double educationService) {
        var source = account("industrial_worker", 10_000);
        return new HouseholdJobMobility().distribute("earth", "sol",
                        List.of(new Population("human", Map.of(30, source.headcount()))), Map.of(source.key(), source),
                        Map.of(target, 1_000L), List.of(), null, educationService, 0).stream()
                .filter(cohort -> target.equals(cohort.professionId())).mapToLong(cohort -> cohort.headcount()).sum();
    }

    private double entrantProficiency(String target, double education) {
        var source = new HouseholdAccount("earth", "sol", "emp", "human", "industrial_worker",
                10_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none(), HouseholdDurables.empty(),
                HouseholdWater.empty(), new HouseholdSkills(education, .9));
        var cohorts = new HouseholdJobMobility().distribute("earth", "sol",
                List.of(new Population("human", Map.of(30, source.headcount()))), Map.of(source.key(), source),
                Map.of(target, 10L), List.of());
        var entrant = cohorts.stream().filter(cohort -> target.equals(cohort.professionId())).findFirst().orElseThrow();
        assertEquals(education, entrant.skills().education());
        assertEquals(source.skills(), cohorts.stream().filter(cohort -> source.professionId().equals(cohort.professionId()))
                .findFirst().orElseThrow().skills());
        return entrant.skills().proficiency();
    }

    @Test
    void scientistQualificationsUseTheLowerRateWithoutADailyMinimum() {
        var mobility = new HouseholdJobMobility();
        var source = account("industrial_worker", 100);
        var people = List.of(new Population("human", Map.of(30, source.headcount())));
        var previous = Map.of(source.key(), source);
        var jobs = Map.of("scientist", 100L);
        long completions = 0;
        for (long day = 1; day <= 100; day++) {
            completions += mobility.distribute("earth", "sol", people, previous, jobs, List.of(), null, 1, day)
                    .stream().filter(cohort -> "scientist".equals(cohort.professionId()))
                    .mapToLong(cohort -> cohort.headcount()).sum();
        }
        assertTrue(completions > 0 && completions < 30, "A pool of 100 should average 0.1 qualifications per day");
        assertEquals(10, retrainedWorkers("scientist", 1), "A pool of 10,000 qualifies 0.1% at full coverage");
    }
}

package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Population;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HouseholdJobMobilityTest {
    @Test
    void unemployedWorkersRetrainGraduallyAndProfessionPersists() {
        HouseholdJobMobility mobility = new HouseholdJobMobility();
        List<Population> population = List.of(new Population("human", Map.of(30, 100L)));
        HouseholdAccount old = account("industrial_worker", 100);
        var first = mobility.distribute("earth", "sol", population, Map.of(old.key(), old),
                Map.of("engineer", 10L), List.of());
        assertEquals(100L, first.stream().mapToLong(c -> c.headcount()).sum());
        assertEquals(1L, first.stream().filter(c -> "engineer".equals(c.professionId()))
                .mapToLong(c -> c.headcount()).sum());

        HouseholdAccount worker = account("industrial_worker", 99);
        HouseholdAccount engineer = account("engineer", 1);
        var second = mobility.distribute("earth", "sol", population,
                Map.of(worker.key(), worker, engineer.key(), engineer),
                Map.of("engineer", 10L), List.of());
        assertEquals(2L, second.stream().filter(c -> "engineer".equals(c.professionId()))
                .mapToLong(c -> c.headcount()).sum());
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

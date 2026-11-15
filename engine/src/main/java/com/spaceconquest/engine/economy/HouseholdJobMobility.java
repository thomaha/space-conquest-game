package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.Profession;
import com.spaceconquest.engine.demographics.CitizenCohort;
import com.spaceconquest.engine.demographics.ColonyFocus;
import com.spaceconquest.engine.industry.IndustrialFacility;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SplittableRandom;

/** Carries profession shares forward and retrains a small share of unemployed workers for vacancies. */
public final class HouseholdJobMobility {
    public List<CitizenCohort> distribute(String bodyId, String systemId,
                                         List<Population> populations,
                                         Map<String, HouseholdAccount> previous,
                                         Map<String, Long> publicJobs,
                                         List<IndustrialFacility> facilities) {
        return distribute(bodyId, systemId, populations, previous, publicJobs, facilities, null, 0, 0);
    }

    List<CitizenCohort> distribute(String bodyId, String systemId, List<Population> populations,
                                   Map<String, HouseholdAccount> previous, Map<String, Long> publicJobs,
                                   List<IndustrialFacility> facilities, SystemEconomy economy, double educationService, long turn) {
        Map<String, HouseholdSkills> initial = new HashMap<>();
        var cohorts = populationCohorts(bodyId, systemId, populations, previous).stream()
                .map(cohort -> cohort.skills() == null ? cohort.withSkills(initial.computeIfAbsent(
                        cohort.professionId(), profession -> WorkforceSkillPolicy.initial(economy, profession))) : cohort)
                .toList();
        return retrain(bodyId, cohorts, publicJobs, facilities, educationService, turn);
    }

    /** Current demographic shares without forecasting or applying job retraining. */
    public List<CitizenCohort> populationCohorts(String bodyId, String systemId, List<Population> populations,
                                               Map<String, HouseholdAccount> previous) {
        List<CitizenCohort> cohorts = new ArrayList<>();
        for (Population population : populations) {
            List<HouseholdAccount> prior = previous.values().stream()
                    .filter(account -> bodyId.equals(account.bodyId())
                            && population.raceId().equals(account.raceId())
                            && account.headcount() > 0)
                    .sorted(Comparator.comparing(HouseholdAccount::professionId)).toList();
            long oldTotal = prior.stream().mapToLong(HouseholdAccount::headcount).sum();
            if (oldTotal <= 0 || oldTotal < population.totalCount() * 0.5
                    || oldTotal > population.totalCount() * 2.0) {
                for (var cohort : population.toDemographics(bodyId, systemId, ColonyFocus.BALANCED).cohorts()) {
                    var account = previous.get(bodyId + "/" + cohort.raceId() + "/" + cohort.professionId());
                    cohorts.add(account == null || account.headcount() == 0 ? cohort : cohort.withSkills(account.skills()));
                }
                continue;
            }
            for (var age : population.ageGroups().entrySet()) {
                long unassigned = age.getValue();
                for (int index = 0; index < prior.size(); index++) {
                    HouseholdAccount account = prior.get(index);
                    long count = index == prior.size() - 1 ? unassigned
                            : Math.min(unassigned, Math.round((double) age.getValue()
                            * account.headcount() / oldTotal));
                    if (count > 0) cohorts.add(new CitizenCohort(population.raceId(),
                            account.professionId(), age.getKey(), count).withSkills(account.skills()));
                    unassigned -= count;
                }
            }
        }
        return List.copyOf(cohorts);
    }

    private List<CitizenCohort> retrain(String bodyId, List<CitizenCohort> cohorts,
                                       Map<String, Long> publicJobs,
                                       List<IndustrialFacility> facilities, double educationService, long turn) {
        Map<String, Long> jobs = new HashMap<>(publicJobs);
        for (IndustrialFacility facility : facilities) {
            if (bodyId.equals(facility.planetId()) && facility.tier() > 0) {
                jobs.merge(facility.workerProfessionId(),
                        (long) Math.max(0, facility.allocatedWorkers()), Long::sum);
            }
        }
        Map<String, Long> workers = new HashMap<>();
        for (CitizenCohort cohort : cohorts) {
            if (cohort.ageBracket() >= 18 && cohort.ageBracket() < 65)
                workers.merge(cohort.professionId(), cohort.headcount(), Long::sum);
        }
        Map<String, Long> trainingBudget = new HashMap<>();
        workers.forEach((profession, count) -> {
            long surplus = Math.max(0, count - jobs.getOrDefault(profession, 0L));
            trainingBudget.put(profession, trainingSlots(surplus, WorkforceSkillPolicy.RETRAINING_SOURCE_LIMIT));
        });
        List<CitizenCohort> updated = new ArrayList<>(cohorts);
        List<String> targets = jobs.keySet().stream()
                .sorted(Comparator.comparingDouble(Profession::getBaseWageForProfession).reversed().thenComparing(Comparator.naturalOrder()))
                .toList();
        for (String target : targets) {
            long vacancy = Math.max(0, jobs.get(target) - workers.getOrDefault(target, 0L));
            if (vacancy == 0) continue;
            long available = workers.entrySet().stream()
                    .filter(entry -> trainingBudget.getOrDefault(entry.getKey(), 0L) > 0)
                    .mapToLong(entry -> Math.max(0, entry.getValue() - jobs.getOrDefault(entry.getKey(), 0L))).sum();
            double rate = WorkforceSkillPolicy.retrainingRate(target, educationService);
            vacancy = Math.min(vacancy, destinationTrainingSlots(bodyId, target, turn, available, rate));
            for (int index = 0; index < updated.size() && vacancy > 0; index++) {
                CitizenCohort source = updated.get(index);
                if (source.ageBracket() < 18 || source.ageBracket() >= 65
                        || source.professionId().equals(target)) continue;
                long training = trainingBudget.getOrDefault(source.professionId(), 0L);
                if (training == 0) continue;
                long moved = Math.min(vacancy, Math.min(source.headcount(), training));
                updated.set(index, source.withHeadcount(source.headcount() - moved));
                updated.add(new CitizenCohort(source.raceId(), target,
                        source.ageBracket(), moved)
                        .withSkills(WorkforceSkillPolicy.entering(source.skills().education(), target)));
                workers.merge(source.professionId(), -moved, Long::sum);
                workers.merge(target, moved, Long::sum);
                trainingBudget.merge(source.professionId(), -moved, Long::sum);
                vacancy -= moved;
            }
        }
        return updated.stream().filter(cohort -> cohort.headcount() > 0).toList();
    }

    private long trainingSlots(long available, double rate) {
        return available == 0 || rate == 0 ? 0 : Math.max(1, (long) Math.floor(available * rate));
    }

    private long destinationTrainingSlots(String bodyId, String profession, long turn, long available, double rate) {
        if (!WorkforceSkillPolicy.fractionalRetraining(profession)) return trainingSlots(available, rate);
        double expected = available * rate;
        long whole = (long) Math.floor(expected);
        double fractional = expected - whole;
        if (fractional == 0) return whole;
        // Deterministic for a given game day and body so save/reload preserves the result.
        var random = new SplittableRandom(Objects.hash(bodyId, profession, turn));
        return whole + (random.nextDouble() < fractional ? 1 : 0);
    }
}

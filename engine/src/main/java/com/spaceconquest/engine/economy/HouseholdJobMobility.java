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

/** Moves working-age cohorts between funded professions and observed artisanal work, with dependents. */
public final class HouseholdJobMobility {
    private static final String ARTISAN_PROFESSION = "artisan";

    public record Distribution(List<CitizenCohort> cohorts,
                               Map<String, Long> artisanEntrantsByProfession,
                               Map<String, Long> artisanExitsByProfession) {
        public Distribution {
            cohorts = List.copyOf(cohorts);
            artisanEntrantsByProfession = Map.copyOf(artisanEntrantsByProfession);
            artisanExitsByProfession = Map.copyOf(artisanExitsByProfession);
        }
    }

    private record Retraining(List<CitizenCohort> cohorts, Map<String, Long> artisanEntrantsByProfession,
                              Map<String, Long> artisanExitsByProfession) {}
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
        return distributeWithTransitions(bodyId, systemId, populations, previous, publicJobs,
                facilities, economy, educationService, turn).cohorts();
    }

    public Distribution distributeWithTransitions(String bodyId, String systemId,
            List<Population> populations, Map<String, HouseholdAccount> previous,
            Map<String, Long> publicJobs, List<IndustrialFacility> facilities,
            SystemEconomy economy, double educationService, long turn) {
        return distributeWithTransitions(bodyId, systemId, populations, previous, publicJobs,
                facilities, null, economy, educationService, turn);
    }

    /** Uses current funded payroll demand so idle installed capacity does not reserve workers. */
    public Distribution distributeWithTransitions(String bodyId, String systemId,
            List<Population> populations, Map<String, HouseholdAccount> previous,
            Map<String, Long> publicJobs, List<IndustrialFacility> facilities,
            Map<String, Integer> activeIndustryJobs, SystemEconomy economy,
            double educationService, long turn) {
        Map<String, HouseholdSkills> initial = new HashMap<>();
        var cohorts = populationCohorts(bodyId, systemId, populations, previous).stream()
                .map(cohort -> cohort.skills() == null ? cohort.withSkills(initial.computeIfAbsent(
                        cohort.professionId(), profession -> WorkforceSkillPolicy.initial(economy, profession))) : cohort)
                .toList();
        Map<String, Long> jobs = new HashMap<>(publicJobs);
        long artisanTarget = artisanProfessionTarget(bodyId, previous);
        if (artisanTarget > 0) jobs.merge(ARTISAN_PROFESSION, artisanTarget, Long::sum);
        Retraining result = retrain(bodyId, cohorts, jobs, facilities, activeIndustryJobs,
                educationService, turn);
        return new Distribution(result.cohorts(), result.artisanEntrantsByProfession(),
                result.artisanExitsByProfession());
    }

    private long artisanProfessionTarget(String bodyId, Map<String, HouseholdAccount> previous) {
        long target = 0;
        for (HouseholdAccount account : previous.values()) {
            if (!bodyId.equals(account.bodyId())) continue;
            target += account.employment().artisanActivityWorkers().values().stream()
                    .mapToLong(Long::longValue).sum();
        }
        return target;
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
                Population workforcePopulation = new Population(population.raceId(),
                        workforceAgeGroups(population.ageGroups()));
                for (var cohort : workforcePopulation.toDemographics(bodyId, systemId, ColonyFocus.BALANCED).cohorts()) {
                    var account = previous.get(bodyId + "/" + cohort.raceId() + "/" + cohort.professionId());
                    cohorts.add(account == null || account.headcount() == 0 ? cohort : cohort.withSkills(account.skills()));
                }
                continue;
            }
            for (var age : workforceAgeGroups(population.ageGroups()).entrySet()) {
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

    private Map<Integer, Long> workforceAgeGroups(Map<Integer, Long> exactAgeGroups) {
        Map<Integer, Long> workforceGroups = new java.util.TreeMap<>();
        exactAgeGroups.forEach((age, count) -> {
            int employmentAge = age < 18 ? 0 : age < 65 ? 18 : 65;
            workforceGroups.merge(employmentAge, count, Long::sum);
        });
        return workforceGroups;
    }

    private Retraining retrain(String bodyId, List<CitizenCohort> cohorts,
                                       Map<String, Long> publicJobs,
                                       List<IndustrialFacility> facilities,
                                       Map<String, Integer> activeIndustryJobs,
                                       double educationService, long turn) {
        Map<String, Long> jobs = new HashMap<>(publicJobs);
        for (IndustrialFacility facility : facilities) {
            if (bodyId.equals(facility.planetId()) && facility.tier() > 0) {
                int positions = activeIndustryJobs == null ? facility.allocatedWorkers()
                        : activeIndustryJobs.getOrDefault(facility.id(), 0);
                jobs.merge(facility.workerProfessionId(), (long) Math.max(0, positions), Long::sum);
            }
        }
        Map<String, Long> workers = new HashMap<>();
        for (CitizenCohort cohort : cohorts) {
            if (cohort.ageBracket() >= 18 && cohort.ageBracket() < 65)
                workers.merge(cohort.professionId(), cohort.headcount(), Long::sum);
        }
        Map<String, Long> trainingBudget = new HashMap<>();
        Map<String, Long> artisanEntryBudget = new HashMap<>();
        ArtisanLabourPolicy artisanPolicy = ArtisanLabourPolicy.load();
        double artisanEntryRate = artisanPolicy.dailyDeindustrializationFraction();
        boolean artisanHasBetterPaidVacancy = jobs.entrySet().stream().anyMatch(entry ->
                entry.getValue() > workers.getOrDefault(entry.getKey(), 0L)
                        && !ARTISAN_PROFESSION.equals(entry.getKey())
                        && artisanPolicy.isBetterPaidArtisanOpportunity(
                        Profession.getBaseWageForProfession(entry.getKey())));
        workers.forEach((profession, count) -> {
            long surplus = ARTISAN_PROFESSION.equals(profession)
                    ? count : Math.max(0, count - jobs.getOrDefault(profession, 0L));
            double sourceRate = ARTISAN_PROFESSION.equals(profession)
                    ? Math.min(WorkforceSkillPolicy.RETRAINING_SOURCE_LIMIT,
                    artisanPolicy.dailyIndustrializationFraction())
                    : WorkforceSkillPolicy.RETRAINING_SOURCE_LIMIT;
            long availableForBetterPaidWork = ARTISAN_PROFESSION.equals(profession) && !artisanHasBetterPaidVacancy
                    ? 0 : surplus;
            trainingBudget.put(profession, sourceTrainingCap(availableForBetterPaidWork, sourceRate));
            artisanEntryBudget.put(profession, sourceTrainingCap(surplus, artisanEntryRate));
        });
        List<CitizenCohort> updated = new ArrayList<>(cohorts);
        Map<String, Long> artisanEntrants = new HashMap<>();
        Map<String, Long> artisanExits = new HashMap<>();
        List<String> targets = jobs.keySet().stream()
                .sorted(Comparator.comparingDouble(Profession::getBaseWageForProfession).reversed().thenComparing(Comparator.naturalOrder()))
                .toList();
        for (String target : targets) {
            long vacancy = Math.max(0, jobs.get(target) - workers.getOrDefault(target, 0L));
            if (vacancy == 0) continue;
            Map<String, Long> activeTrainingBudget = ARTISAN_PROFESSION.equals(target)
                    ? artisanEntryBudget : trainingBudget;
            long available = workers.entrySet().stream()
                    .filter(entry -> !entry.getKey().equals(target)
                            && activeTrainingBudget.getOrDefault(entry.getKey(), 0L) > 0
                            && (!ARTISAN_PROFESSION.equals(entry.getKey())
                            || ARTISAN_PROFESSION.equals(target)
                            || artisanPolicy.isBetterPaidArtisanOpportunity(
                            Profession.getBaseWageForProfession(target))))
                    .mapToLong(entry -> ARTISAN_PROFESSION.equals(entry.getKey()) ? entry.getValue()
                            : Math.max(0, entry.getValue() - jobs.getOrDefault(entry.getKey(), 0L))).sum();
            double rate = ARTISAN_PROFESSION.equals(target)
                    ? artisanPolicy.dailyDeindustrializationFraction()
                    : WorkforceSkillPolicy.retrainingRate(target, educationService);
            vacancy = Math.min(vacancy, destinationTrainingSlots(bodyId, target, turn, available, rate));
            for (int index = 0; index < updated.size() && vacancy > 0; index++) {
                CitizenCohort source = updated.get(index);
                if (source.ageBracket() < 18 || source.ageBracket() >= 65
                        || source.professionId().equals(target)) continue;
                long training = activeTrainingBudget.getOrDefault(source.professionId(), 0L);
                if (training == 0) continue;
                if (ARTISAN_PROFESSION.equals(source.professionId())
                        && !artisanPolicy.isBetterPaidArtisanOpportunity(
                        Profession.getBaseWageForProfession(target))) continue;
                long moved = Math.min(vacancy, Math.min(source.headcount(), training));
                double movedFraction = (double) moved / source.headcount();
                updated.set(index, source.withHeadcount(source.headcount() - moved));
                updated.add(new CitizenCohort(source.raceId(), target,
                        source.ageBracket(), moved)
                        .withSkills(WorkforceSkillPolicy.entering(source.skills().education(), target)));
                moveDependents(bodyId, updated, source.raceId(), source.professionId(), target,
                        movedFraction, turn);
                if (ARTISAN_PROFESSION.equals(target))
                    artisanEntrants.merge(source.raceId() + "/" + source.professionId(), moved, Long::sum);
                if (ARTISAN_PROFESSION.equals(source.professionId())
                        && !ARTISAN_PROFESSION.equals(target))
                    artisanExits.merge(source.raceId() + "/" + target, moved, Long::sum);
                workers.merge(source.professionId(), -moved, Long::sum);
                workers.merge(target, moved, Long::sum);
                trainingBudget.merge(source.professionId(), -moved, Long::sum);
                artisanEntryBudget.merge(source.professionId(), -moved, Long::sum);
                vacancy -= moved;
            }
        }
        return new Retraining(updated.stream().filter(cohort -> cohort.headcount() > 0).toList(),
                Map.copyOf(artisanEntrants), Map.copyOf(artisanExits));
    }

    private void moveDependents(String bodyId, List<CitizenCohort> cohorts, String raceId,
                                String sourceProfession, String targetProfession, double fraction, long turn) {
        if (fraction >= 1.0) {
            int originalSize = cohorts.size();
            for (int index = 0; index < originalSize; index++) {
                CitizenCohort dependent = cohorts.get(index);
                if (isDependent(dependent, raceId, sourceProfession)) {
                    cohorts.set(index, dependent.withHeadcount(0));
                    cohorts.add(new CitizenCohort(raceId, targetProfession, dependent.ageBracket(),
                            dependent.headcount()).withSkills(dependent.skills()));
                }
            }
            return;
        }
        int originalSize = cohorts.size();
        for (int index = 0; index < originalSize; index++) {
            CitizenCohort dependent = cohorts.get(index);
            if (!isDependent(dependent, raceId, sourceProfession)) continue;
            double expected = dependent.headcount() * fraction;
            long moved = (long) Math.floor(expected);
            double remainder = expected - moved;
            if (remainder > 0 && new SplittableRandom(Objects.hash(bodyId, raceId, sourceProfession,
                    targetProfession, dependent.ageBracket(), turn)).nextDouble() < remainder) moved++;
            moved = Math.min(dependent.headcount(), moved);
            if (moved == 0) continue;
            cohorts.set(index, dependent.withHeadcount(dependent.headcount() - moved));
            cohorts.add(new CitizenCohort(raceId, targetProfession, dependent.ageBracket(), moved)
                    .withSkills(dependent.skills()));
        }
    }

    private boolean isDependent(CitizenCohort cohort, String raceId, String profession) {
        return cohort.raceId().equals(raceId) && cohort.professionId().equals(profession)
                && (cohort.ageBracket() < 18 || cohort.ageBracket() >= 65);
    }

    private long trainingSlots(String bodyId, String profession, long turn, long available,
                               double rate, String purpose) {
        if (available == 0 || rate == 0) return 0;
        double expected = available * rate;
        long whole = (long) Math.floor(expected);
        double fractional = expected - whole;
        if (fractional == 0) return whole;
        var random = new SplittableRandom(Objects.hash(bodyId, profession, turn, purpose));
        return whole + (random.nextDouble() < fractional ? 1 : 0);
    }

    private long sourceTrainingCap(long available, double rate) {
        if (available == 0 || rate == 0) return 0;
        return Math.max(1, (long) Math.ceil(available * rate));
    }

    private long destinationTrainingSlots(String bodyId, String profession, long turn, long available, double rate) {
        if (!WorkforceSkillPolicy.fractionalRetraining(profession))
            return trainingSlots(bodyId, profession, turn, available, rate, "destination");
        double expected = available * rate;
        long whole = (long) Math.floor(expected);
        double fractional = expected - whole;
        if (fractional == 0) return whole;
        // Deterministic for a given game day and body so save/reload preserves the result.
        var random = new SplittableRandom(Objects.hash(bodyId, profession, turn));
        return whole + (random.nextDouble() < fractional ? 1 : 0);
    }
}

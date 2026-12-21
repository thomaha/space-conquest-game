package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.demographics.CitizenCohort;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.HashMap;
import java.util.Properties;

public final class WorkforceSkillPolicy {
    private static final Properties SETTINGS = load();
    private static final double EDUCATION_GAIN = rate("dailyEducationGain");
    private static final double EXPERIENCE_GAIN = rate("dailyExperienceGain");
    private static final double CONTINUING_GAIN = rate("dailyContinuingEducationGain");
    private static final double TEACHERS_PER_RESIDENT = rate("teacher.requiredPerResident");
    private static final double SCIENTISTS_PER_RESIDENT = rate("scientist.requiredPerResident");
    private static final double TEACHER_EDUCATION_WEIGHT = rate("teacher.educationWeight");
    private static final double MINIMUM_TEACHER_EFFECTIVENESS = rate("teacher.minimumEffectiveness");
    static final double RETRAINING_SOURCE_LIMIT = rate("dailyRetrainingSourceLimit");

    private record Jurisdiction(String empireId, String systemId) {}
    private record LocalService(Jurisdiction jurisdiction, String bodyId) {}

    public record EducationFunding(double allocatedCredits, double requiredCredits) {
        public double coverage() {
            return requiredCredits > 0 ? Math.clamp(allocatedCredits / requiredCredits, 0, 1) : 0;
        }
    }

    public record TeachingService(long paidTeachers, long requiredTeachers, double coverage) {}

    /** Calculates the teaching contribution to learning for one body and its governing empire. */
    public static TeachingService teachingService(List<HouseholdAccount> accounts) {
        var capacity = new TeachingCapacity();
        accounts.forEach(capacity::count);
        return capacity.service(1);
    }

    private static final class TeachingCapacity {
        private long residents;
        private long paidTeachers;
        private double effectivePublicTeachers;
        private double effectivePrivateTeachers;

        private void count(HouseholdAccount account) {
            residents += account.headcount();
            if (!"teacher".equals(account.professionId()) || account.wageIncomeCredits() <= 0) return;
            long publicPaid = Math.min(account.headcount(), account.employment().publicWorkers());
            long privatePaid = Math.min(account.headcount() - publicPaid, account.employment().serviceWorkers());
            long paid = publicPaid + privatePaid;
            paidTeachers += paid;
            var skills = account.skills();
            double quality = skills == null ? rate("initialEducation")
                    : TEACHER_EDUCATION_WEIGHT * skills.education() + (1 - TEACHER_EDUCATION_WEIGHT) * skills.proficiency();
            double effectiveness = MINIMUM_TEACHER_EFFECTIVENESS
                    + (1 - MINIMUM_TEACHER_EFFECTIVENESS) * quality;
            effectivePublicTeachers += publicPaid * effectiveness;
            effectivePrivateTeachers += privatePaid * effectiveness;
        }

        private TeachingService service(double publicFundingCoverage) {
            long required = residents == 0 ? 0 : Math.max(1, (long) Math.ceil(residents * TEACHERS_PER_RESIDENT));
            double publicCoverage = required == 0 ? 0
                    : effectivePublicTeachers / required * Math.clamp(publicFundingCoverage, 0, 1);
            double privateCoverage = required == 0 ? 0 : effectivePrivateTeachers / required;
            double coverage = Math.clamp(publicCoverage + privateCoverage, 0, 1);
            return new TeachingService(paidTeachers, required, coverage);
        }
    }

    private WorkforceSkillPolicy() {}

    public static double teacherTargetPerResident() { return TEACHERS_PER_RESIDENT; }

    public static double scientistTargetPerResident() { return SCIENTISTS_PER_RESIDENT; }


    static HouseholdSkills initial(SystemEconomy economy, String profession) {
        double education = economy == null ? Double.parseDouble(SETTINGS.getProperty("initialEducation"))
                : Math.clamp(economy.educationLevel()
                        / Double.parseDouble(SETTINGS.getProperty("educationIndexForFullAttainment")), 0, 1);
        return entering(education, profession);
    }

    static HouseholdSkills entering(double education, String profession) {
        String[] range = SETTINGS.getProperty(profession, SETTINGS.getProperty("default")).split(",");
        double lower = Double.parseDouble(range[0]);
        double upper = Double.parseDouble(range[1]);
        return new HouseholdSkills(education, lower + education * (upper - lower));
    }

    public static double outputMultiplier(String profession, HouseholdSkills skills) {
        if (skills == null) return 1;
        double influence = parseRate(profession + ".outputInfluence", "0");
        return 1 + influence * (2 * skills.proficiency() - 1);
    }

    static double retrainingRate(String profession, double educationService) {
        String[] range = SETTINGS.getProperty(profession + ".retraining", SETTINGS.getProperty("default.retraining")).split(",");
        double lower = Double.parseDouble(range[0]);
        double upper = Double.parseDouble(range[1]);
        if (!(lower >= 0 && upper >= lower && upper <= 1))
            throw new IllegalArgumentException("Invalid retraining range for " + profession);
        return lower + educationService * (upper - lower);
    }

    static boolean fractionalRetraining(String profession) {
        return Boolean.parseBoolean(SETTINGS.getProperty(profession + ".retrainingFractional", "false"));
    }

    static long publicHiringLimit(String profession, long fundedPositions, long previouslyPaid, boolean monthlyReview) {
        String key = profession + ".monthlyPublicHiring";
        if (!SETTINGS.containsKey(key)) return fundedPositions;
        long vacancies = fundedPositions - previouslyPaid;
        if (vacancies <= 0) return fundedPositions;
        if (!monthlyReview) return previouslyPaid;
        double rate = rate(key);
        long openings = rate == 0 ? 0 : Math.max(1, (long) Math.floor(vacancies * rate));
        return previouslyPaid + Math.min(vacancies, openings);
    }

    static HouseholdSkills average(List<CitizenCohort> cohorts, long headcount) {
        double education = 0;
        double proficiency = 0;
        for (var cohort : cohorts) {
            education += cohort.headcount() * cohort.skills().education();
            proficiency += cohort.headcount() * cohort.skills().proficiency();
        }
        return new HouseholdSkills(Math.clamp(education / headcount, 0, 1),
                Math.clamp(proficiency / headcount, 0, 1));
    }

    @FunctionalInterface
    interface EducationServices {
        double coverage(String empireId, String systemId, String bodyId);
    }

    static EducationServices educationServices(GameState state) {
        var fundingBySystem = new HashMap<Jurisdiction, Double>();
        for (var economy : state.systemEconomies())
            fundingBySystem.put(new Jurisdiction(economy.empireId(), economy.systemId()),
                    educationFundingCoverage(state, economy));
        var teachersByBody = new HashMap<LocalService, TeachingCapacity>();
        for (var account : state.householdAccounts()) {
            var jurisdiction = new Jurisdiction(account.empireId(), account.systemId());
            var key = new LocalService(jurisdiction, account.bodyId());
            teachersByBody.computeIfAbsent(key, ignored -> new TeachingCapacity()).count(account);
        }
        var educationByBody = new HashMap<LocalService, Double>();
        teachersByBody.forEach((key, staff) -> educationByBody.put(key,
                staff.service(fundingBySystem.getOrDefault(key.jurisdiction(), 0.0)).coverage()));
        return (empireId, systemId, bodyId) -> educationByBody.getOrDefault(
                new LocalService(new Jurisdiction(empireId, systemId), bodyId), 0.0);
    }

    /** Runs once per day after household payroll and municipal service delivery settle. */
    public static List<HouseholdAccount> settleDailyLearning(GameState state) {
        var services = educationServices(state);
        return state.householdAccounts().stream().map(account -> {
            if (account.headcount() == 0 || account.skills() == null) return account;
            double education = services.coverage(account.empireId(), account.systemId(), account.bodyId());
            return learn(account, education);
        }).toList();
    }

    static double educationFundingCoverage(GameState state, SystemEconomy economy) {
        return economy == null ? 0 : educationFunding(state, economy).coverage();
    }

    public static EducationFunding educationFunding(GameState state, SystemEconomy economy) {
        long residents = SystemEconomyPopulation.count(state, economy.systemId());
        double allocated = Math.max(0, economy.sectorBudget(state, "education"));
        double required = PublicSectorBudgetRequirements.forSystem(state, economy.systemId(), economy.empireId(),
                residents, economy.householdServiceRequirementShare()).education();
        return new EducationFunding(allocated, required);
    }

    private static HouseholdAccount learn(HouseholdAccount account, double education) {
        var skills = account.skills();
        var employment = account.employment();
        double workingAge = Math.clamp((double) employment.workingAge() / account.headcount(), 0, 1);
        double paid = Math.clamp(((double) employment.publicWorkers() + employment.industryWorkers()
                + employment.serviceWorkers() + employment.artisanWorkers()) / account.headcount(), 0, workingAge);
        double sensitivity = parseRate(account.professionId() + ".continuingEducation",
                SETTINGS.getProperty("default.continuingEducation"));
        double proficiencyRate = paid * EXPERIENCE_GAIN + workingAge * education * CONTINUING_GAIN * sensitivity;
        if (education == 0 && proficiencyRate == 0) return account;
        return account.withSkills(new HouseholdSkills(grow(skills.education(), education * EDUCATION_GAIN),
                grow(skills.proficiency(), proficiencyRate)));
    }

    private static double grow(double level, double rate) {
        return Math.min(1, level + (1 - level) * rate);
    }

    private static double rate(String key) {
        return parseRate(key, null);
    }

    private static double parseRate(String key, String fallback) {
        double value = Double.parseDouble(SETTINGS.getProperty(key, fallback));
        if (!Double.isFinite(value) || value < 0 || value > 1)
            throw new IllegalArgumentException("Invalid workforce skill rate: " + key);
        return value;
    }

    private static Properties load() {
        var settings = new Properties();
        try (var stream = WorkforceSkillPolicy.class.getResourceAsStream("/workforce_skills.properties")) {
            if (stream == null) throw new IOException("Missing workforce_skills.properties");
            settings.load(stream);
            return settings;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}

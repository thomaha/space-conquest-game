package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Profession;

/** Funded public education positions and paid staff from the last settled household payroll. */
public record EducationStaffing(Positions funded, Positions paid, boolean payrollRecorded) {
    public record Positions(long teachers, long scientists) {}

    /** Upper bound from the current budget and last paid headcount. Qualified labor can limit actual hires. */
    public Positions nextReviewOpenings() {
        return new Positions(openings("teacher", funded.teachers(), paid.teachers()),
                openings("scientist", funded.scientists(), paid.scientists()));
    }

    private static long openings(String profession, long funded, long paid) {
        return Math.max(0, WorkforceSkillPolicy.publicHiringLimit(profession, funded, paid, true) - paid);
    }

    public static Positions fundedPositions(SystemEconomy economy) {
        // SystemEconomyProcessor has already applied the education allocation and
        // administrative efficiency when it calculates these public job targets.
        return new Positions(Math.max(0, economy.employedTeachers()),
                Math.max(0, economy.employedScientists()));
    }

    public static Positions fundedPositions(SystemEconomy economy, long population) {
        long teachers = Math.round(population * WorkforceSkillPolicy.teacherTargetPerResident() * economy.educationAllocation());
        long scientists = Math.round(population * WorkforceSkillPolicy.scientistTargetPerResident() * economy.educationAllocation());
        return new Positions(teachers, scientists);
    }

    private static Positions fundedPositions(SystemEconomy economy, double budget) {
        long teachers = Math.max(0, economy.employedTeachers());
        long scientists = Math.max(0, economy.employedScientists());
        double wageBill = teachers * Profession.getBaseWageForProfession("teacher")
                + scientists * Profession.getBaseWageForProfession("scientist");
        double credits = Math.max(0, budget);
        double share = wageBill <= 0 ? 0 : Math.clamp(credits / wageBill, 0, 1);
        return new Positions((long) Math.floor(teachers * share), (long) Math.floor(scientists * share));
    }

    public static EducationStaffing fromSnapshot(GameState state, SystemEconomy economy) {
        if (state == null) return new EducationStaffing(fundedPositions(economy), new Positions(0, 0), false);
        long teachers = 0;
        long scientists = 0;
        boolean recorded = false;
        if (state != null) for (var account : state.householdAccounts()) {
            if (!economy.empireId().equals(account.empireId()) || !economy.systemId().equals(account.systemId())) continue;
            recorded |= account.employment().workingAge() > 0 || account.skills() != null;
            if (account.wageIncomeCredits() <= 0) continue;
            switch (account.professionId()) {
                case "teacher" -> teachers += account.employment().publicWorkers();
                case "scientist" -> scientists += account.employment().publicWorkers();
                default -> { }
            }
        }
        long residents = SystemEconomyPopulation.count(state, economy.systemId());
        return new EducationStaffing(fundedPositions(economy,
                economy.sectorBudget(state, "education")), new Positions(teachers, scientists), recorded);
    }
}

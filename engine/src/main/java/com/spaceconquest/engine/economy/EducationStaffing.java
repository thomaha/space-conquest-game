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
        return fundedPositions(economy, economy.totalBudgetCredits());
    }

    public static Positions fundedPositions(SystemEconomy economy, long population) {
        return fundedPositions(economy, economy.budgetAtPopulation(population));
    }

    private static Positions fundedPositions(SystemEconomy economy, double budget) {
        long teachers = Math.max(0, economy.employedTeachers());
        long scientists = Math.max(0, economy.employedScientists());
        double wageBill = teachers * Profession.getBaseWageForProfession("teacher")
                + scientists * Profession.getBaseWageForProfession("scientist");
        double credits = Math.max(0, budget) * economy.educationAllocation();
        double share = wageBill <= 0 ? 0 : Math.clamp(credits / wageBill, 0, 1);
        return new Positions((long) Math.floor(teachers * share), (long) Math.floor(scientists * share));
    }

    public static EducationStaffing fromSnapshot(GameState state, SystemEconomy economy) {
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
        return new EducationStaffing(fundedPositions(economy,
                SystemEconomyPopulation.count(state, economy.systemId())), new Positions(teachers, scientists), recorded);
    }
}

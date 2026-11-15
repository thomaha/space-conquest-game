package com.spaceconquest.engine.economy;

/** Average attained education and proficiency in the current profession, on a zero to one scale. */
public record HouseholdSkills(double education, double proficiency) {
    public HouseholdSkills {
        if (!valid(education) || !valid(proficiency))
            throw new IllegalArgumentException("Education and proficiency must be between zero and one");
    }

    private static boolean valid(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }
}

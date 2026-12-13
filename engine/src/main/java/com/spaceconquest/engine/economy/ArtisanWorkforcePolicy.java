package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Data-defined interval for artisan seasonal-opportunity checks. */
public record ArtisanWorkforcePolicy(int activityAssignmentPeriodDays) {
    public ArtisanWorkforcePolicy {
        if (activityAssignmentPeriodDays < 1 || activityAssignmentPeriodDays > 365)
            throw new IllegalArgumentException("Invalid artisan activity assignment period");
    }

    public static ArtisanWorkforcePolicy load() {
        try (var input = ArtisanWorkforcePolicy.class.getResourceAsStream("/artisan_workforce_policy.json")) {
            if (input == null) throw new IOException("Missing artisan workforce policy");
            return new ObjectMapper().readValue(input, ArtisanWorkforcePolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public long periodStart(long turn) {
        if (turn < 0) throw new IllegalArgumentException("Turn cannot be negative");
        return turn - Math.floorMod(turn, activityAssignmentPeriodDays);
    }

    /** Tests whether a recurring day-of-year window overlaps the current review period. */
    public boolean recurringSeasonOccursInCurrentPeriod(long turn, int seasonStartDay, int seasonDays) {
        if (turn < 0 || seasonStartDay < 0 || seasonStartDay >= 365 || seasonDays < 1 || seasonDays > 365)
            throw new IllegalArgumentException("Invalid artisan seasonal opportunity");
        long periodStart = periodStart(turn);
        long periodEnd = periodStart + activityAssignmentPeriodDays;
        long yearStart = Math.floorDiv(periodStart, 365) * 365;
        for (int yearOffset = -1; yearOffset <= 1; yearOffset++) {
            long seasonStart = yearStart + (long) yearOffset * 365 + seasonStartDay;
            long seasonEnd = seasonStart + seasonDays;
            if (seasonStart < periodEnd && seasonEnd > periodStart) return true;
        }
        return false;
    }
}

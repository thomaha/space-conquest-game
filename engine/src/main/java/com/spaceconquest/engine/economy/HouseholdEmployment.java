package com.spaceconquest.engine.economy;

import java.util.Map;
import java.util.TreeMap;

/** Last day's formal jobs, artisan work use and persistent unemployment pressure for a household group. */
public record HouseholdEmployment(
        long workingAge,
        long publicWorkers,
        long industryWorkers,
        long serviceWorkers,
        long artisanWorkers,
        double unemploymentPressure,
        Map<String, Long> artisanActivityWorkers,
        double artisanEffectiveWorkerDays
) {
    private static final LabourForceParticipationPolicy PARTICIPATION_POLICY =
            LabourForceParticipationPolicy.load();

    public HouseholdEmployment {
        var checkedActivities = new TreeMap<String, Long>();
        if (artisanActivityWorkers != null) artisanActivityWorkers.forEach((activity, workers) -> {
            if (activity == null || activity.isBlank() || workers == null || workers < 0)
                throw new IllegalArgumentException("Invalid artisan activity employment");
            if (workers > 0) checkedActivities.put(activity, workers);
        });
        artisanActivityWorkers = Map.copyOf(checkedActivities);
        long activityWorkers = artisanActivityWorkers.values().stream().mapToLong(Long::longValue).sum();
        if (workingAge < 0 || publicWorkers < 0 || industryWorkers < 0 || serviceWorkers < 0
                || artisanWorkers < 0
                || activityWorkers > artisanWorkers
                || publicWorkers + industryWorkers + serviceWorkers + artisanWorkers > workingAge
                || !Double.isFinite(artisanEffectiveWorkerDays) || artisanEffectiveWorkerDays < 0
                || artisanEffectiveWorkerDays > artisanWorkers + 1e-9
                || !Double.isFinite(unemploymentPressure)
                || unemploymentPressure < 0.0 || unemploymentPressure > 1.0) {
            throw new IllegalArgumentException("Invalid household employment");
        }
    }

    public HouseholdEmployment(long workingAge, long publicWorkers, long industryWorkers,
            long serviceWorkers, long artisanWorkers, double unemploymentPressure,
            Map<String, Long> artisanActivityWorkers) {
        this(workingAge, publicWorkers, industryWorkers, serviceWorkers, artisanWorkers,
                unemploymentPressure, artisanActivityWorkers, artisanWorkers);
    }

    public HouseholdEmployment(long workingAge, long publicWorkers, long industryWorkers,
            long serviceWorkers, long artisanWorkers, double unemploymentPressure) {
        this(workingAge, publicWorkers, industryWorkers, serviceWorkers, artisanWorkers,
                unemploymentPressure, Map.of(), artisanWorkers);
    }

    public HouseholdEmployment(long workingAge, long publicWorkers, long industryWorkers,
                               double unemploymentPressure) {
        this(workingAge, publicWorkers, industryWorkers, 0, 0, unemploymentPressure);
    }

    public HouseholdEmployment(long workingAge, long publicWorkers, long industryWorkers,
                               long serviceWorkers, double unemploymentPressure) {
        this(workingAge, publicWorkers, industryWorkers, serviceWorkers, 0, unemploymentPressure);
    }

    public static HouseholdEmployment none() {
        return new HouseholdEmployment(0, 0, 0, 0.0);
    }

    public HouseholdEmployment settle(long working, long publicHired, long industryHired) {
        return settle(working, publicHired, industryHired, 0);
    }

    public HouseholdEmployment settle(long working, long publicHired, long industryHired,
                                      long serviceHired) {
        return settle(working, publicHired, industryHired, serviceHired, 0);
    }

    public HouseholdEmployment settle(long working, long publicHired, long industryHired,
                                      long serviceHired, long artisanHired) {
        return settle(working, publicHired, industryHired, serviceHired, artisanHired, Map.of());
    }

    public HouseholdEmployment settle(long working, long publicHired, long industryHired,
            long serviceHired, long artisanHired, Map<String, Long> activityWorkers) {
        return settle(working, publicHired, industryHired, serviceHired, artisanHired,
                activityWorkers, artisanHired);
    }

    public HouseholdEmployment settle(long working, long publicHired, long industryHired,
            long serviceHired, long artisanHired, Map<String, Long> activityWorkers,
            double artisanEffectiveWorkerDays) {
        long available = Math.max(0L, working);
        long publicCount = Math.clamp(publicHired, 0L, available);
        long industryCount = Math.clamp(industryHired, 0L, available - publicCount);
        long serviceCount = Math.clamp(serviceHired, 0L, available - publicCount - industryCount);
        long artisanCount = Math.clamp(artisanHired, 0L,
                available - publicCount - industryCount - serviceCount);
        long employed = publicCount + industryCount + serviceCount + artisanCount;
        long activeLaborForce = PARTICIPATION_POLICY.activeLaborForce(available, employed);
        double unemployedShare = activeLaborForce == 0L ? 0.0
                : (double) (activeLaborForce - employed) / activeLaborForce;
        double pressure = unemploymentPressure * 0.95 + unemployedShare * 0.05;
        return new HouseholdEmployment(available, publicCount, industryCount, serviceCount, artisanCount,
                pressure, activityWorkers, Math.min(artisanCount, Math.max(0, artisanEffectiveWorkerDays)));
    }

    public HouseholdEmployment withArtisanActivityWorkers(Map<String, Long> activityWorkers) {
        return new HouseholdEmployment(workingAge, publicWorkers, industryWorkers, serviceWorkers,
                artisanWorkers, unemploymentPressure, activityWorkers, artisanEffectiveWorkerDays);
    }

    public HouseholdEmployment scaledToPopulation(double ratio) {
        if (!Double.isFinite(ratio) || ratio < 0 || ratio > 1)
            throw new IllegalArgumentException("Invalid household employment population ratio");
        var scaledActivities = new TreeMap<String, Long>();
        artisanActivityWorkers.forEach((activity, workers) ->
                scaledActivities.put(activity, (long) Math.floor(workers * ratio)));
        long scaledArtisanWorkers = (long) Math.floor(artisanWorkers * ratio);
        return new HouseholdEmployment((long) (workingAge * ratio), (long) (publicWorkers * ratio),
                (long) (industryWorkers * ratio), (long) (serviceWorkers * ratio),
                scaledArtisanWorkers, unemploymentPressure, scaledActivities,
                Math.min(scaledArtisanWorkers, artisanEffectiveWorkerDays * ratio));
    }

    public double artisanWorkdayUtilization() {
        return artisanWorkers == 0 ? 0 : artisanEffectiveWorkerDays / artisanWorkers;
    }

    public long employedWorkers() {
        return publicWorkers + industryWorkers + serviceWorkers + artisanWorkers;
    }

    public long activeLaborForceWorkers() {
        return PARTICIPATION_POLICY.activeLaborForce(workingAge, employedWorkers());
    }

    public long unemployedWorkers() {
        return Math.max(0, activeLaborForceWorkers() - employedWorkers());
    }

    public long outsideLaborForceWorkers() {
        return Math.max(0, workingAge - activeLaborForceWorkers());
    }

    public long unpaidDomesticWorkers() {
        return PARTICIPATION_POLICY.unpaidDomesticWorkers(workingAge, outsideLaborForceWorkers());
    }

    public long otherOutsideLaborForceWorkers() {
        return Math.max(0, outsideLaborForceWorkers() - unpaidDomesticWorkers());
    }
}

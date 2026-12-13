package com.spaceconquest.engine.economy;

/** Values artisan output while separating household-retained goods from sold surplus. */
public final class ArtisanOutputSettlement {
    public record Result(double workerDays, double grossOutputKg, double retainedOutputKg,
                         double soldOutputKg, double salesCredits, double operatingCostCredits,
                         double netEarningsCredits, double taxableEarningsCredits) {
        public ArtisanHouseholdIncome householdIncome() {
            return new ArtisanHouseholdIncome(netEarningsCredits, taxableEarningsCredits);
        }
    }

    private ArtisanOutputSettlement() {}

    public static Result settle(ArtisanWorkdayAllocation allocation, String activityId,
                                long availableResidents, double outputKgPerWorkerDay,
                                double householdRetentionKg, double salePricePerKg,
                                double operatingCostPerWorkerDay) {
        if (allocation == null || activityId == null || activityId.isBlank()
                || !validNonnegative(outputKgPerWorkerDay) || !validNonnegative(householdRetentionKg)
                || !validNonnegative(salePricePerKg) || !validNonnegative(operatingCostPerWorkerDay))
            throw new IllegalArgumentException("Invalid artisan production settlement inputs");
        double workerDays = allocation.workersByActivity(availableResidents).getOrDefault(activityId, 0L);
        double output = workerDays * outputKgPerWorkerDay;
        double retained = Math.min(output, householdRetentionKg);
        double sold = output - retained;
        double sales = sold * salePricePerKg;
        double costs = workerDays * operatingCostPerWorkerDay;
        double soldCostShare = output <= 0 ? 0 : costs * sold / output;
        double taxableEarnings = Math.max(0, sales - soldCostShare);
        return new Result(workerDays, output, retained, sold, sales, costs, sales - costs, taxableEarnings);
    }

    /** Settles a producer's actual daily quantities and receipts without assuming all output sold. */
    public static Result settleRealized(String activityId, double workerDays, double producingWorkerDays,
                                        double producedKg, double retainedKg, double soldKg,
                                        double salesCredits, double operatingCostCredits) {
        if (activityId == null || activityId.isBlank() || !validNonnegative(workerDays)
                || !validNonnegative(producingWorkerDays) || workerDays > producingWorkerDays
                || !validNonnegative(producedKg) || !validNonnegative(retainedKg)
                || retainedKg > producedKg || !validNonnegative(soldKg) || !validNonnegative(salesCredits)
                || !validNonnegative(operatingCostCredits))
            throw new IllegalArgumentException("Invalid realized artisan production settlement");
        double allocation = producingWorkerDays <= 0 ? 0 : workerDays / producingWorkerDays;
        double gross = producedKg * allocation;
        double retained = retainedKg * allocation;
        double sold = soldKg * allocation;
        double sales = salesCredits * allocation;
        double costs = operatingCostCredits * allocation;
        double soldCostShare = producedKg <= 0 ? 0
                : operatingCostCredits * Math.min(1, soldKg / producedKg) * allocation;
        return new Result(workerDays, gross, retained, sold, sales, costs, sales - costs,
                Math.max(0, sales - soldCostShare));
    }

    private static boolean validNonnegative(double value) {
        return Double.isFinite(value) && value >= 0;
    }
}

package com.spaceconquest.engine.economy;

import java.util.List;
import java.util.Locale;

/** Renders the category-level evidence behind service staffing and receipts. */
final class ServiceCategoryAudit {
    private ServiceCategoryAudit() {}

    static String header() {
        return "\n### Service employment by tier\n\n"
                + "| Day | Tier | Baseline units | Requested units | Delivered units | Coverage | Paid workers | Payroll credits | Household receipts | Public receipts | Factory receipts |\n"
                + "| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n";
    }

    static String render(int day, List<HouseholdAccount> accounts, ServiceDeliveryRecord service) {
        var report = new StringBuilder();
        var policy = ServiceCategoryPolicy.load();
        for (var entry : policy.categories().entrySet()) {
            String tier = entry.getKey();
            var category = entry.getValue();
            var result = service.categoryResults().get(tier);
            var receipts = service.categoryReceipts().getOrDefault(tier,
                    new ServiceCategoryReceipt(0, 0, 0));
            long workers = accounts.stream().filter(account -> category.workerProfessionId()
                            .equals(account.professionId()))
                    .mapToLong(account -> account.employment().serviceWorkers()).sum();
            double required = result == null ? 0 : result.requiredUnits();
            double requested = result == null ? 0 : result.requestedUnits();
            double delivered = result == null ? 0 : result.deliveredUnits();
            double coverage = required <= 0 ? 1 : delivered / required;
            report.append(String.format(Locale.ROOT,
                    "| %d | %s | %.0f | %.0f | %.0f | %.4f | %d | %.2f | %.2f | %.2f | %.2f |%n",
                    day, tier, required, requested, delivered, coverage, workers,
                    workers * category.dailyCashWageCredits(), receipts.householdCredits(),
                    receipts.publicCredits(), receipts.factoryCredits()));
        }
        return report.toString();
    }
}

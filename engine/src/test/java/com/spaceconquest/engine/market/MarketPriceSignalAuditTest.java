package com.spaceconquest.engine.market;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.industry.GridSupplyPricing;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

class MarketPriceSignalAuditTest {
    private record MaintenanceCost(String detail, double creditsPerDay) {}
    private static final List<String> APPLICATIONS = List.of("machinery_manufacturing",
            "industrial_rubber_compounding", "sbr_polymerization", "zinc_oxide_production",
            "thermal_carbon_black", "styrene_synthesis", "biofuel_production", "steel_casting_rolling");

    @Test
    void recordsProducerQuotesAroundTheHighTaxPriceBreak() throws Exception {
        long seed = 43L;
        var generated = new GalaxyGenerator(seed).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var home = generated.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty())
                .max(java.util.Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(population -> population.totalCount()).sum())).orElseThrow();
        var economies = generated.systemEconomies().stream()
                .map(economy -> economy.withPersonalTaxRates(0.30, 0.40, 0.50)).toList();
        var engine = new SpaceConquestEngine(seed);
        engine.applyGameState(generated.withSystemEconomies(economies));
        var report = new StringBuilder("# Supplier price signal audit\n\n")
                .append("Seed 43; high-tax audit rates 30% / 40% / 50%; body `")
                .append(home.id()).append("`. Quote values are current producible capacity signals.\n\n");
        for (int day = 1; day <= 140; day++) {
            engine.stepTurn();
            if (day == 1 || day == 100 || day == 120 || day == 125 || day == 130 || day == 140)
                appendSnapshot(report, day, engine.getGameState(), home.id());
        }
        Path output = Path.of("target/market-price-signal-audit-30-40-50.md");
        Files.writeString(output, report);
        System.out.println("Supplier price signal audit: " + output.toAbsolutePath());
    }

    private static void appendSnapshot(StringBuilder report, int day,
                                       com.spaceconquest.engine.GameState state, String bodyId) {
        var hub = state.commercialHubs().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                .findFirst().orElseThrow();
        var forecast = GridSupplyPricing.forecast(state);
        double tariff = forecast.tariffs().getOrDefault(bodyId, 0.0);
        var indexes = FacilitySupplyPricing.quoteIndexes(state);
        report.append("## Day ").append(day).append("\n\n")
                .append("Grid tariff: ").append(String.format(Locale.ROOT, "%.6f credits/kWh", tariff))
                .append("; posted tariff: ").append(String.format(Locale.ROOT, "%.6f credits/kWh",
                        state.powerGrids().stream().filter(grid -> bodyId.equals(grid.entityId()))
                                .mapToDouble(com.spaceconquest.engine.industry.PowerGridState::electricityTariffCreditsPerKwh)
                                .findFirst().orElse(0)))
                .append("\n\n");
        var facilitiesById = state.industrialFacilities().stream().collect(java.util.stream.Collectors.toMap(
                com.spaceconquest.engine.industry.IndustrialFacility::id, facility -> facility, (first, ignored) -> first));
        double inputSpend = state.industryAccounts().stream().filter(account -> {
                    var facility = facilitiesById.get(account.facilityId());
                    return facility != null && bodyId.equals(facility.planetId());
                }).mapToDouble(com.spaceconquest.engine.industry.IndustryAccount::inputCostsCredits).sum();
        report.append("Private factory freight rate: ")
                .append(String.format(Locale.ROOT, "%.6g", com.spaceconquest.engine.economy.FactoryFreightPolicy
                        .ratesByBody(state).getOrDefault(bodyId, 0.0)))
                .append("; last-day input spend: ").append(String.format(Locale.ROOT, "%.6g credits", inputSpend))
                .append("\n\n");
        state.powerGrids().stream().filter(grid -> bodyId.equals(grid.entityId())).findFirst().ifPresent(grid ->
                report.append("Grid balance: generation ").append(String.format(Locale.ROOT, "%.0f", grid.totalGenerationKw()))
                        .append(" kW, demand ").append(String.format(Locale.ROOT, "%.0f", grid.totalDemandKw()))
                        .append(" kW, brownout ").append(grid.isDeficitBrownoutActive()).append("\n\n"));
        report.append("| Power plant | input stock kg | generation kWh/day | input cost/day | payroll/day | sales/day | workers |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (var facility : state.industrialFacilities().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId()))
                .filter(candidate -> com.spaceconquest.engine.industry.PowerPlantCatalog.forFacility(candidate) != null)
                .toList()) {
            var account = state.industryAccounts().stream().filter(candidate -> candidate.facilityId().equals(facility.id()))
                    .findFirst().orElse(null);
            if (account == null) continue;
            report.append("| ").append(facility.applicationId()).append(" | ")
                    .append(String.format(Locale.ROOT, "%.0f", account.inputStockKg().values().stream()
                            .mapToDouble(Double::doubleValue).sum()))
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", account.generatedKwh()))
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", account.inputCostsCredits()))
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", account.wageCostsCredits()))
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", account.salesCredits()))
                    .append(" | ").append(account.paidWorkers()).append(" |\n");
        }
        report.append("\n");
        report.append("| Quoted facility | staffed workers | payroll/day | services/day | maintenance/day | material maintenance/day |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: |\n");
        for (var facility : state.industrialFacilities().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId()))
                .filter(candidate -> APPLICATIONS.contains(candidate.applicationId())).toList()) {
            var plan = com.spaceconquest.engine.industry.IndustryRecipeCatalog.planForFacility(state, facility);
            var staffed = com.spaceconquest.engine.industry.FactoryStaffing.forAvailableWork(state, facility,
                    forecast.priceSignalEnergyKwh().getOrDefault(facility.id(), 0.0), null, plan);
            double payroll = staffed.allocatedWorkers()
                    * com.spaceconquest.engine.Profession.getBaseWageForProfession(staffed.workerProfessionId());
            double services = com.spaceconquest.engine.economy.FactoryServicePurchasePolicy.baselineCostCredits(
                    com.spaceconquest.engine.economy.ServiceCategoryPolicy.load(), facility.applicationId(),
                    staffed.allocatedWorkers());
            double maintenance = FacilitySupplyPricing.declaredMaintenance(staffed);
            double materialMaintenance = com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                    .dailyMaterialCostCredits(state, staffed, hub);
            report.append("| ").append(facility.applicationId()).append(" | ").append(staffed.allocatedWorkers())
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", payroll))
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", services))
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", maintenance))
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", materialMaintenance)).append(" |\n");
            if (day >= 100) appendMaintenanceBreakdown(report, state, hub, staffed);
        }
        report.append("\n");
        report.append("| Application | Material | Market price | Offer price | Offer kg/day | Operating credits/day | Capital credits/day | Tax rate |\n")
                .append("| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (var facility : state.industrialFacilities().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId()))
                .filter(candidate -> APPLICATIONS.contains(candidate.applicationId())).toList()) {
            var offers = FacilitySupplyPricing.priceSignalOffers(state, hub, tariff,
                    forecast.priceSignalEnergyKwh(), List.of(facility), indexes);
            for (var offer : offers) {
                var order = hub.activeOrders().get(offer.materialId());
                report.append(String.format(Locale.ROOT,
                        "| %s | %s | %.6f | %.6f | %.0f | %.0f | %.0f | %.3f |%n",
                        facility.applicationId(), offer.materialId(),
                        order == null ? MarketProcessor.basePricePerKg(offer.materialId()) : order.pricePerKg(),
                        offer.retailPricePerKg(), offer.quantityKg(), offer.operatingCosts(),
                        offer.capitalReserve(), offer.profitTaxRate()));
            }
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog
                    .planForFacility(state, facility).recipe();
            if (recipe != null) for (var input : recipe.inputsKg().keySet()) {
                var order = hub.activeOrders().get(input);
                report.append(String.format(Locale.ROOT, "| %s input | %s | %.6f |  |  |  |  |  |%n",
                        facility.applicationId(), input,
                        order == null ? MarketProcessor.basePricePerKg(input) : order.pricePerKg()));
            }
        }
        report.append('\n');
    }

    private static void appendMaintenanceBreakdown(StringBuilder report,
            com.spaceconquest.engine.GameState state, com.spaceconquest.engine.CommercialHub hub,
            com.spaceconquest.engine.industry.IndustrialFacility facility) {
        var costs = new java.util.ArrayList<MaintenanceCost>();
        com.spaceconquest.engine.industry.FacilityMaintenancePolicy.dailyMaterialRequirements(state, facility)
                .forEach((materialId, kg) -> {
                    var qualifying = com.spaceconquest.engine.industry.MaterialGradePolicy
                            .qualifyingMaterialIds(materialId,
                                    com.spaceconquest.engine.industry.MaterialGradePolicy.catalog());
                    String priced = qualifying.stream().filter(id -> {
                                var order = hub.activeOrders().get(id);
                                return order != null && order.supplyKg() > 0;
                            }).findFirst().orElseGet(() -> qualifying.stream()
                                    .filter(hub.activeOrders()::containsKey).findFirst().orElse(materialId));
                    var order = hub.activeOrders().get(priced);
                    double listed = order == null ? MarketProcessor.basePricePerKg(priced) : order.pricePerKg();
                    double price = MarketTariffPolicy.quote(state, hub, facility.ownerEntityId(), listed,
                            com.spaceconquest.engine.industry.IndustrialFacility.HIVE_GRID
                                    .equals(facility.ownershipType())).totalPricePerKg();
                    costs.add(new MaintenanceCost(String.format(Locale.ROOT,
                            "%s→%s: %.0f kg × %.4g = %.4g cr/day", materialId, priced, kg, price, kg * price),
                            kg * price));
                });
        costs.sort(java.util.Comparator.comparingDouble(MaintenanceCost::creditsPerDay).reversed());
        if (!costs.isEmpty()) report.append("  - ").append(facility.applicationId()).append(" maintenance: ")
                .append(costs.stream().limit(4).map(MaintenanceCost::detail)
                        .collect(java.util.stream.Collectors.joining("; "))).append('\n');
    }
}

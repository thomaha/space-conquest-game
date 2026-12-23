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
import java.util.Map;

class MarketPriceSignalAuditTest {
    private record MaintenanceCost(String detail, double creditsPerDay) {}
    private record ProducerCashDay(int day, double cash, double netOperatingFlow, double unexplainedCashChange,
                                  double sales, double inputs, double wages, double power, double tariff,
                                  double maintenance, double carbonBlackKg, double heavyFractionStockKg,
                                  int paidWorkers, int tier, double effectiveLines,
                                  double declaredServiceMaintenance) {}
    private static final List<String> APPLICATIONS = List.of("machinery_manufacturing",
            "machine_tool_manufacturing", "electronics", "copper_refining", "aluminum_refining",
            "bayer_alumina_refining", "cryolite_synthesis",
            "carbon_anode_manufacturing", "caustic_soda_production", "hydrogen_fluoride_production",
            "fluorosilicic_acid_recovery", "aluminum_ore_mining",
            "polypropylene_polymerization",
            "limestone_quarrying", "coke_production", "pyro_iron_smelting", "alloy_steel",
            "industrial_rubber_compounding", "sbr_polymerization", "zinc_oxide_production",
            "thermal_carbon_black", "styrene_synthesis", "biofuel_production", "steel_casting_rolling",
            "zinc_ore_extraction", "zinc_ore_roasting", "zinc_refining",
            "petrochemical_naphtha_preparation", "petrochemical_steam_cracking",
            "silver_base_metal_co_recovery", "zinc_gallium_co_recovery", "silver_parkes_recovery",
            "cemented_carbide_zinc_recycling", "galvanized_steel_recovery",
            "cement_clinker_production", "cement_grinding",
            "magnesium_refining", "magnesium_chloride_electrolysis", "magnesium_scrap_remelting",
            "aluminum_magnesium_alloying", "titanium_refining", "consumer_goods_mfg",
            "magnesium_dolomite_calcination", "ferrosilicon_75_blending",
            "photovoltaic_zinc_chloride_electrolysis", "luxury_goods_mfg",
            "rare_earth_refining", "neodymium_separation", "praseodymium_electrolysis",
            "dysprosium_calcium_reduction", "magnet_boron_reduction", "ndfeb_magnet_manufacturing",
            "uranium_ore_mining", "uranium_refining", "uranium_fuel_preparation",
            "industrial_surface_water_treatment");

    @Test
    void recordsProducerQuotesAroundTheHighTaxPriceBreak() throws Exception {
        runProducerQuoteAudit(true, "target/market-price-signal-audit-30-40-50.md");
    }

    @Test
    void recordsProducerQuotesAtScenarioTaxRates() throws Exception {
        runProducerQuoteAudit(false, "target/market-price-signal-audit-scenario-tax.md");
    }

    private static void runProducerQuoteAudit(boolean highTax, String outputName) throws Exception {
        long seed = 43L;
        var generated = new GalaxyGenerator(seed).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var races = com.spaceconquest.engine.DataModelLoader.loadRaces();
        var home = generated.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty())
                .max(java.util.Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(population -> population.totalCount()).sum())).orElseThrow();
        var economies = highTax ? generated.systemEconomies().stream()
                .map(economy -> economy.withPersonalTaxRates(0.30, 0.40, 0.50)).toList()
                : generated.systemEconomies();
        var engine = new SpaceConquestEngine(seed);
        engine.applyGameState(generated.withSystemEconomies(economies));
        int auditDays = Integer.getInteger("marketPriceSignalAudit.days", 180);
        var report = new StringBuilder("# Supplier price signal audit\n\n")
                .append(highTax ? "Seed 43; high-tax audit rates 30% / 40% / 50%; body `"
                        : "Seed 43; scenario tax rates; body `")
                .append(home.id()).append("`. Price rows pair posted prices with quotes from the same captured market state.\n\n")
                .append("Closing-snapshot quotes are forward diagnostics, not the quote used earlier in that tick. "
                        + "Settled inputs and sales are reported separately from the same daily account record.\n\n")
                .append("Audit duration: ").append(auditDays).append(" days.\n\n");
        var producerCashDays = new java.util.ArrayList<ProducerCashDay>();
        double previousProducerCash = facilityOperatingCash(engine.getGameState(), home.id(),
                "thermal_carbon_black");
        for (int day = 1; day <= auditDays; day++) {
            engine.stepTurn();
            var dayState = engine.getGameState();
            var cashDay = producerCashDay(dayState, home.id(), day, previousProducerCash);
            if (cashDay != null) {
                producerCashDays.add(cashDay);
                previousProducerCash = cashDay.cash();
            }
            if (day == 1 || day == 20 || day == 40 || day == 100 || day == 120 || day == 125 || day == 130 || day == 140
                    || day == 160 || day == auditDays)
                appendSnapshot(report, day, dayState, home.id(), races);
        }
        appendProducerCashTrace(report, producerCashDays);
        Path output = Path.of(outputName);
        Files.writeString(output, report);
        System.out.println("Supplier price signal audit: " + output.toAbsolutePath());
    }

    private static ProducerCashDay producerCashDay(com.spaceconquest.engine.GameState state, String bodyId,
            int day, double previousCash) {
        var facilities = state.industrialFacilities().stream().filter(facility -> bodyId.equals(facility.planetId())
                && "thermal_carbon_black".equals(facility.applicationId())).toList();
        if (facilities.isEmpty()) return null;
        var accountById = state.industryAccounts().stream().collect(java.util.stream.Collectors.toMap(
                com.spaceconquest.engine.industry.IndustryAccount::facilityId, account -> account, (a, b) -> a));
        double cash = 0, sales = 0, inputs = 0, wages = 0, power = 0, tariff = 0, maintenance = 0;
        double carbonBlack = 0, heavyFraction = 0, effectiveLines = 0, declaredServiceMaintenance = 0;
        int tier = 0;
        int paid = 0;
        for (var facility : facilities) {
            var account = accountById.get(facility.id());
            if (account == null) continue;
            tier += facility.tier();
            effectiveLines += facility.productionEquipment() == null ? 0
                    : facility.productionEquipment().effectiveLines();
            declaredServiceMaintenance += com.spaceconquest.engine.market.FacilitySupplyPricing
                    .declaredMaintenance(facility);
            cash += account.operatingCashCredits();
            sales += account.salesCredits();
            inputs += account.inputCostsCredits();
            wages += account.wageCostsCredits();
            power += account.powerCostsCredits();
            tariff += account.tariffCredits();
            maintenance += account.maintenanceCostsCredits();
            carbonBlack += account.producedKg().getOrDefault("carbon_black", 0.0);
            heavyFraction += account.inputStockKg().getOrDefault("cracker_heavy_fraction", 0.0);
            paid += account.paidWorkers();
        }
        double netOperatingFlow = sales - inputs - wages - power - tariff - maintenance;
        return new ProducerCashDay(day, cash, netOperatingFlow, cash - previousCash - netOperatingFlow,
                sales, inputs, wages, power, tariff, maintenance, carbonBlack, heavyFraction, paid, tier,
                effectiveLines, declaredServiceMaintenance);
    }

    private static double facilityOperatingCash(com.spaceconquest.engine.GameState state,
            String bodyId, String applicationId) {
        var facilityIds = state.industrialFacilities().stream().filter(facility -> bodyId.equals(facility.planetId())
                && applicationId.equals(facility.applicationId()))
                .map(com.spaceconquest.engine.industry.IndustrialFacility::id)
                .collect(java.util.stream.Collectors.toSet());
        return state.industryAccounts().stream().filter(account -> facilityIds.contains(account.facilityId()))
                .mapToDouble(com.spaceconquest.engine.industry.IndustryAccount::operatingCashCredits).sum();
    }

    private static void appendProducerCashTrace(StringBuilder report, List<ProducerCashDay> days) {
        report.append("## Carbon-black daily cash trace\n\n")
                .append("Rows show same-day facility cash, production flow and cash change unexplained by those flows.\n\n")
                .append("| Day | cash | net operating flow | other cash change | sales | input | wages | power | tariff | maintenance paid | carbon black produced kg | heavy fraction stock kg | paid workers | facility tier | effective lines | declared service maintenance |\n")
                .append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (var row : days) report.append(String.format(Locale.ROOT,
                "| %d | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %d | %d | %.0f | %.0f |%n",
                row.day(), row.cash(), row.netOperatingFlow(), row.unexplainedCashChange(), row.sales(),
                row.inputs(), row.wages(), row.power(), row.tariff(), row.maintenance(), row.carbonBlackKg(),
                row.heavyFractionStockKg(), row.paidWorkers(), row.tier(), row.effectiveLines(),
                row.declaredServiceMaintenance()));
        report.append('\n');
    }

    private static void appendSnapshot(StringBuilder report, int day,
                                       com.spaceconquest.engine.GameState state, String bodyId,
                                       List<com.spaceconquest.engine.Race> races) {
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
        appendOpeningDemandDiagnostic(report, state, bodyId, hub);
        appendMachineToolDemandBreakdown(report, state, bodyId, hub, races, day == 180);
        if (day == 180) appendCorporateCash(report, state);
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
                        .append(" kW, next forecast demand ")
                        .append(String.format(Locale.ROOT, "%.0f", forecast.demandKwByBody().getOrDefault(bodyId, 0.0)))
                        .append(" kW, brownout ").append(grid.isDeficitBrownoutActive()).append("\n\n"));
        appendPowerSignalLoadDiagnostic(report, state, forecast, bodyId);
        if (day >= 140) appendPowerRecoveryDiagnostic(report, state, forecast, bodyId);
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
        appendPowerFuelDiagnostic(report, state, bodyId, hub);
        appendPowerFuelProducerDiagnostic(report, state, bodyId);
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
        report.append("| Application | Material | Posted price at snapshot | Recomputed offer at snapshot | Offer kg/day | Operating credits/day | Capital credits/day | Tax rate |\n")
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
        appendActualFlows(report, state, bodyId);
        if (day == 1 || day == 20 || day == 40 || day == 60 || day == 100 || day == 180)
            appendPublicWorkingCapitalDiagnostic(report, state, bodyId, day);
        if (day == 180) appendLimestoneDemandAttribution(report, state, bodyId, hub);
        if (day == 140 || day == 160 || day == 180)
            appendSameSnapshotOperatingDecisions(report, state, bodyId);
    }

    private static void appendPowerSignalLoadDiagnostic(StringBuilder report,
            com.spaceconquest.engine.GameState state, GridSupplyPricing.Forecast forecast, String bodyId) {
        var grid = state.powerGrids().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                .findFirst().orElse(null);
        if (grid == null) return;
        double typedExtraDemand = 0;
        double legacyExtraDemand = 0;
        int typedExtraFacilities = 0;
        int legacyExtraFacilities = 0;
        double carbonBlackPotential = 0;
        double carbonBlackFunded = 0;
        double carbonBlackSignaled = 0;
        double carbonBlackStock = 0;
        double carbonBlackOrderDemand = 0;
        double carbonBlackTarget = 0;
        double carbonBlackReplenishmentBatches = 0;
        double carbonBlackRatedBatches = 0;
        for (var facility : state.industrialFacilities()) {
            if (!bodyId.equals(facility.planetId())) continue;
            var definition = com.spaceconquest.engine.industry.ProductionWork.definition(state, facility);
            double funded = forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0);
            if (definition == null) {
                double efficiency = com.spaceconquest.engine.economy.ServiceSectorPolicy.load()
                        .efficiencyMultiplier(state.businessLedger().serviceCoverageRatio(
                                facility.planetId(), facility.applicationId()));
                double potential = com.spaceconquest.engine.industry.PowerProcessor.requestedIndustryKw(
                        facility, facility.allocatedWorkers()) * 24 * efficiency;
                if (potential > funded) legacyExtraFacilities++;
                legacyExtraDemand += Math.max(0, potential - funded);
                continue;
            }
            var demandBacked = com.spaceconquest.engine.industry.FactoryStaffing.forAvailableWork(state, facility,
                    Double.POSITIVE_INFINITY);
            double potential = com.spaceconquest.engine.industry.ProductionWork.quote(state, demandBacked,
                    demandBacked.allocatedWorkers()).energyKwh();
            if (potential > funded) typedExtraFacilities++;
            typedExtraDemand += Math.max(0, potential - funded);
            if (!"thermal_carbon_black".equals(facility.applicationId())) continue;
            carbonBlackPotential += potential;
            carbonBlackFunded += funded;
            carbonBlackSignaled += forecast.priceSignalEnergyKwh().getOrDefault(facility.id(), 0.0);
            var hub = state.commercialHubs().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                    .findFirst().orElse(null);
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog
                    .planForFacility(state, facility).recipe();
            var order = hub == null ? null : hub.activeOrders().get("carbon_black");
            carbonBlackStock += order == null ? 0 : order.supplyKg();
            carbonBlackOrderDemand += order == null ? 0 : order.demandKg();
            carbonBlackTarget += com.spaceconquest.engine.industry.FactoryStaffing
                    .replenishmentTargetKg(hub, recipe, "carbon_black");
            carbonBlackReplenishmentBatches += com.spaceconquest.engine.industry.FactoryStaffing
                    .replenishmentBatches(state, facility, recipe, hub);
            carbonBlackRatedBatches += com.spaceconquest.engine.industry.ProductionWork
                    .nominalBatches(state, facility, recipe);
        }
        double forecastHeadroom = Math.max(0, grid.totalGenerationKw()
                - forecast.demandKwByBody().getOrDefault(bodyId, 0.0)) * 24;
        report.append("Power-signal diagnostic: forecast headroom ")
                .append(String.format(Locale.ROOT, "%.0f", forecastHeadroom))
                .append(" kWh/day; typed demand-backed unfunded production ")
                .append(String.format(Locale.ROOT, "%.0f (%d facilities)", typedExtraDemand,
                        typedExtraFacilities))
                .append(" kWh/day; legacy installed-capacity unfunded load ")
                .append(String.format(Locale.ROOT, "%.0f (%d facilities)", legacyExtraDemand,
                        legacyExtraFacilities))
                .append(" kWh/day; carbon-black potential/funded/signaled ")
                .append(String.format(Locale.ROOT, "%.0f / %.0f / %.0f", carbonBlackPotential,
                        carbonBlackFunded, carbonBlackSignaled)).append(" kWh/day; carbon-black stock/order/target ")
                .append(String.format(Locale.ROOT, "%.0f / %.0f / %.0f", carbonBlackStock,
                        carbonBlackOrderDemand, carbonBlackTarget))
                .append(" kg, replenishment/rated batches ")
                .append(String.format(Locale.ROOT, "%.3f / %.3f", carbonBlackReplenishmentBatches,
                        carbonBlackRatedBatches)).append("/day\n\n");
    }

    private static void appendPublicWorkingCapitalDiagnostic(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId, int day) {
        var local = state.planetaryBalanceSheets().stream()
                .filter(sheet -> bodyId.equals(sheet.planetId())).findFirst().orElse(null);
        var preview = com.spaceconquest.engine.economy.PublicOperatingCapital.prepare(state);
        String systemId = com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, bodyId);
        var systemEconomy = state.systemEconomies().stream()
                .filter(economy -> systemId.equals(economy.systemId())).findFirst().orElse(null);
        report.append("\nPublic working capital on day ").append(day).append(": local available ")
                .append(String.format(Locale.ROOT, "%.0f credits", local == null ? 0
                        : Math.max(0, local.uncollectedLocalCredits() - local.outstandingDebtCredits())))
                .append("; empire treasury ")
                .append(String.format(Locale.ROOT, "%.0f credits", state.empires().stream()
                        .filter(empire -> systemId != null && empire.controlledSystemIds().contains(systemId))
                        .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).sum()))
                .append("\n\n| Application | ownership | automatic funding | facility cash before | cash after prepare | decision |\n")
                .append("| --- | --- | --- | ---: | ---: | --- |\n");
        if (local != null) report.append(String.format(Locale.ROOT,
                "Fiscal balance: revenue %.0f; expenditure %.0f; net %.0f; tax revenue %.0f; public wages %.0f; welfare %.0f; infrastructure %.0f; local cash %.0f; debt %.0f credits.%n%n",
                local.totalRevenueCredits(), local.totalExpenditureCredits(), local.netBalanceCredits(),
                local.incomeTaxRevenue() + local.corporateProfitTaxRevenue(), local.workforceSalaries(),
                local.publicWelfareExpenditures(), local.infrastructureUpkeepCosts(),
                local.uncollectedLocalCredits(), local.outstandingDebtCredits()));
        if (local != null) report.append(String.format(Locale.ROOT,
                "Public non-payroll funding %.0f; industry subsidies %.0f; funding left for services and transport %.0f credits/day.%n%n",
                local.publicSectorFundingCredits(), local.publicIndustrySubsidiesCredits(),
                Math.max(0, local.publicSectorFundingCredits() - local.publicIndustrySubsidiesCredits())));
        if (systemEconomy != null) report.append(String.format(Locale.ROOT,
                "System policy: tax %.2f%% / %.2f%% / %.2f%%; budget %.0f credits/resident; infrastructure %.2f; public services %.2f.%n%n",
                systemEconomy.taxRate() * 100, systemEconomy.middleTaxRate() * 100,
                systemEconomy.highTaxRate() * 100, systemEconomy.budgetCreditsPerResident(),
                systemEconomy.infrastructureAllocation(), systemEconomy.publicServicesAllocation()));
        for (var facility : state.industrialFacilities().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId()))
                .filter(candidate -> List.of("thermal_carbon_black", "industrial_rubber_compounding",
                        "machinery_manufacturing", "petrochemical_steam_cracking")
                        .contains(candidate.applicationId())).toList()) {
            var before = state.industryAccounts().stream()
                    .filter(account -> facility.id().equals(account.facilityId())).findFirst().orElse(null);
            var after = preview.industryAccounts().stream()
                    .filter(account -> facility.id().equals(account.facilityId())).findFirst().orElse(null);
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            var policy = com.spaceconquest.engine.industry.OperatingReservePolicy
                    .forFacilityApplication(facility.applicationId());
            var account = before;
            double net = account == null ? 0 : account.salesCredits() - account.inputCostsCredits()
                    - account.wageCostsCredits() - account.tariffCredits() - account.powerCostsCredits()
                    - account.maintenanceCostsCredits();
            var readiness = com.spaceconquest.engine.industry.FacilityOperatingReadiness.inspect(
                    state, facility.ownerEntityId(), facility.id(), policy);
            report.append(String.format(Locale.ROOT, "| %s | %s | %s | %.0f | %.0f | %s |%n",
                    facility.applicationId(), facility.ownershipType(),
                    policy.automaticFunding(),
                    before == null ? 0 : before.operatingCashCredits(),
                    after == null ? 0 : after.operatingCashCredits(),
                    decision == null ? "none" : decision.reason()));
            report.append(String.format(Locale.ROOT,
                    "  - %s: daily net %.0f; inputs %.0f; wages %.0f; power %.0f; maintenance %.0f; sales %.0f; reserve target %.0f; status %s.%n",
                    facility.applicationId(), net, account == null ? 0 : account.inputCostsCredits(),
                    account == null ? 0 : account.wageCostsCredits(), account == null ? 0 : account.powerCostsCredits(),
                    account == null ? 0 : account.maintenanceCostsCredits(), account == null ? 0 : account.salesCredits(),
                    readiness.targetCashCredits(), readiness.status()));
        }
        report.append('\n');
    }

    private static void appendLimestoneDemandAttribution(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId,
            com.spaceconquest.engine.CommercialHub hub) {
        var contributions = new java.util.ArrayList<String>();
        double facilityInputDemand = 0;
        double maintenanceDemand = 0;
        for (var facility : state.industrialFacilities().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId())).toList()) {
            double maintenance = com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                    .dailyMaterialRequirements(state, facility).getOrDefault("limestone", 0.0);
            maintenanceDemand += maintenance;
            var plan = com.spaceconquest.engine.industry.IndustryRecipeCatalog.planForFacility(state, facility);
            var recipe = plan.recipe();
            if (recipe == null || !com.spaceconquest.engine.industry.IndustryRecipeCatalog.isUnlocked(state, facility)
                    || facility.tier() < recipe.minTier()
                    || !com.spaceconquest.engine.industry.FacilityManufacturingCapacity.canOperate(state, facility))
                continue;
            double inputPerBatch = recipe.inputsKg().getOrDefault("limestone", 0.0);
            if (inputPerBatch <= 0) continue;
            int demandWorkers = MarketDemandProcessor.inputDemandWorkers(state, facility);
            double batches = com.spaceconquest.engine.industry.ProductionWork.definition(facility.applicationId()) != null
                    ? com.spaceconquest.engine.industry.ProductionWork.quote(state, facility,
                            demandWorkers, plan).batchesPerDay()
                    : com.spaceconquest.engine.industry.ProductionWork.legacyBatchesPerDay(
                            state, facility, recipe, demandWorkers);
            batches = Math.min(batches,
                    com.spaceconquest.engine.industry.FactoryOutputStorage.maximumBatches(state, facility, recipe));
            double demandBackedBatches = Math.min(batches,
                    com.spaceconquest.engine.industry.FactoryStaffing.replenishmentBatches(state, facility, recipe, hub));
            double dailyInput = demandBackedBatches * inputPerBatch;
            facilityInputDemand += dailyInput;
            if (dailyInput > 1_000_000) contributions.add(String.format(Locale.ROOT,
                    "%s: %.0f kg/day (%d paid/%d allocated, %.1f/%.1f batches, %.0f kg/batch)",
                    facility.applicationId(), dailyInput,
                    state.industryAccounts().stream().filter(account -> account.facilityId().equals(facility.id()))
                            .mapToInt(com.spaceconquest.engine.industry.IndustryAccount::paidWorkers).findFirst().orElse(0),
                    facility.allocatedWorkers(), demandBackedBatches, batches, inputPerBatch));
        }
        contributions.sort(java.util.Comparator.comparingDouble(MarketPriceSignalAuditTest::limestoneDemandValue)
                .reversed());
        var order = hub.activeOrders().get("limestone");
        report.append("Limestone order demand attribution: posted ")
                .append(String.format(Locale.ROOT, "%.0f kg/day; recipe input demand %.0f kg/day; maintenance %.0f kg/day; remaining residents/stockpile/other %.0f kg/day. Market stock %.0f kg; quarry unsold stock %.0f kg.\n\n",
                        order == null ? 0 : order.demandKg(), facilityInputDemand, maintenanceDemand,
                        (order == null ? 0 : order.demandKg()) - facilityInputDemand - maintenanceDemand,
                        order == null ? 0 : order.supplyKg(), state.industryAccounts().stream()
                                .filter(account -> account.facilityId().contains(":limestone_quarrying"))
                                .mapToDouble(account -> account.unsoldStockKg().getOrDefault("limestone", 0.0)).sum()));
        report.append("Top modeled limestone input consumers (current operating plan):\n\n");
        contributions.stream().limit(20).forEach(value -> report.append("- ").append(value).append('\n'));
        report.append('\n');
    }

    private static double limestoneDemandValue(String value) {
        int start = value.indexOf(": ") + 2;
        int end = value.indexOf(" kg/day", start);
        return start < 2 || end < start ? 0 : Double.parseDouble(value.substring(start, end));
    }

    private static void appendPowerRecoveryDiagnostic(StringBuilder report,
            com.spaceconquest.engine.GameState state, GridSupplyPricing.Forecast forecast, String bodyId) {
        double additionalDemandKwh = state.industrialFacilities().stream()
                .filter(facility -> bodyId.equals(facility.planetId())
                        && com.spaceconquest.engine.industry.ProductionWork.definition(state, facility) != null)
                .mapToDouble(facility -> {
                    var demandBacked = com.spaceconquest.engine.industry.FactoryStaffing.forAvailableWork(
                            state, facility, Double.POSITIVE_INFINITY);
                    double quote = com.spaceconquest.engine.industry.ProductionWork.quote(state, demandBacked,
                            demandBacked.allocatedWorkers()).energyKwh();
                    return Math.max(0, quote - forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0));
                }).sum();
        double gridSurplusKwh = state.powerGrids().stream().filter(grid -> bodyId.equals(grid.entityId()))
                .mapToDouble(grid -> Math.max(0, grid.netBalanceKw()) * 24).findFirst().orElse(0);
        report.append("Grid recovery allocation: current surplus ")
                .append(String.format(Locale.ROOT, "%.0f", gridSurplusKwh))
                .append(" kWh/day; summed demand-backed additional energy ")
                .append(String.format(Locale.ROOT, "%.0f", additionalDemandKwh))
                .append(" kWh/day; facility share fraction ")
                .append(String.format(Locale.ROOT, "%.8f", additionalDemandKwh <= 0 ? 1
                        : Math.min(1, gridSurplusKwh / additionalDemandKwh))).append("\n\n");
        report.append("| Power-limited line | previous requested workers | demand-backed workers without power cap | forecast energy kWh | price-signal energy kWh | full demand-backed quote energy kWh | output-supported batches by material |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | --- |\n");
        for (String application : List.of("petrochemical_steam_cracking", "industrial_rubber_compounding",
                "thermal_carbon_black", "machinery_manufacturing")) {
            var facility = state.industrialFacilities().stream().filter(candidate -> bodyId.equals(candidate.planetId())
                    && application.equals(candidate.applicationId())).findFirst().orElse(null);
            if (facility == null) continue;
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            var demandBacked = com.spaceconquest.engine.industry.FactoryStaffing.forAvailableWork(state, facility,
                    Double.POSITIVE_INFINITY);
            var quote = com.spaceconquest.engine.industry.ProductionWork.quote(state, demandBacked,
                    demandBacked.allocatedWorkers());
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.planForFacility(state, facility).recipe();
            var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
            var outputLimits = new java.util.TreeMap<String, Double>();
            var byproducts = recipe == null || recipe.factory() == null
                    ? java.util.Set.<String>of()
                    : java.util.Set.copyOf(recipe.factory().byproductMaterialIds());
            if (recipe != null && hub != null) for (var output : recipe.outputsKg().entrySet()) {
                if (byproducts.contains(output.getKey())) continue;
                double batches = com.spaceconquest.engine.industry.FactoryStaffing.replenishmentKg(state, facility,
                        recipe, hub, output.getKey(), null) / output.getValue();
                outputLimits.put(output.getKey(), batches);
            }
            report.append(String.format(Locale.ROOT,
                    "| %s | %d | %d | %.0f | %.0f | %.0f | %s |%n", application,
                    decision == null ? 0 : decision.requestedWorkers(), demandBacked.allocatedWorkers(),
                    forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0),
                    forecast.priceSignalEnergyKwh().getOrDefault(facility.id(), 0.0), quote.energyKwh(), outputLimits));
        }
        report.append("\n");
    }

    private static void appendSameSnapshotOperatingDecisions(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId) {
        var forecast = GridSupplyPricing.forecast(state);
        var recalculated = com.spaceconquest.engine.economy.BusinessOperatingPlan.prepare(state, forecast);
        var hub = state.commercialHubs().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                .findFirst().orElseThrow();
        var indexes = FacilitySupplyPricing.quoteIndexes(state);
        report.append("| Facility | stored expected / required cr | fresh expected / required cr | executable offer kg @ cr/kg | price-signal offer kg @ cr/kg | execution gates / inputs |\n")
                .append("| --- | ---: | ---: | --- | --- | --- |\n");
        for (var facility : state.industrialFacilities().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId()))
                .filter(candidate -> List.of("coke_production", "limestone_quarrying", "pyro_iron_smelting")
                        .contains(candidate.applicationId()) || List.of("machinery_manufacturing",
                                "industrial_rubber_compounding", "cement_clinker_production",
                                "cement_grinding").contains(candidate.applicationId()))
                .toList()) {
            var stored = state.businessLedger().operatingDecisions().get(facility.id());
            var current = recalculated.businessLedger().operatingDecisions().get(facility.id());
            String material = switch (facility.applicationId()) {
                case "coke_production" -> "metallurgical_coke";
                case "limestone_quarrying" -> "limestone";
                case "cement_clinker_production" -> "cement_clinker";
                case "cement_grinding" -> "cement";
                case "machinery_manufacturing" -> "machinery";
                case "industrial_rubber_compounding" -> "industrial_rubber";
                default -> "pig_iron";
            };
            var executableOffers = FacilitySupplyPricing.offers(state, hub,
                    forecast.tariffs().getOrDefault(bodyId, 0.0), forecast.priceSignalEnergyKwh(),
                    facility.id(), null, indexes);
            var signalOffers = FacilitySupplyPricing.priceSignalOffers(state, hub,
                    forecast.tariffs().getOrDefault(bodyId, 0.0), forecast.priceSignalEnergyKwh(),
                    List.of(facility), indexes);
            report.append("| ").append(facility.applicationId()).append(" | ")
                    .append(formatDecision(stored)).append(" | ").append(formatDecision(current)).append(" | ")
                    .append(formatOffer(executableOffers, material)).append(" | ")
                    .append(formatOffer(signalOffers, material)).append(" | ")
                    .append(formatExecutionGates(state, facility)).append(" |\n");
        }
        report.append("\n");
    }

    private static String formatDecision(com.spaceconquest.engine.economy.BusinessOperatingPlan.Decision decision) {
        if (decision == null) return "none";
        return String.format(Locale.ROOT, "%s; %.0f / %.0f", decision.reason(),
                decision.expectedReceipts(), decision.requiredReceipts());
    }

    private static String formatOffer(List<SupplyOffer> offers, String materialId) {
        return offers.stream().filter(offer -> materialId.equals(offer.materialId())).findFirst()
                .map(offer -> String.format(Locale.ROOT, "%.0f @ %.6f", offer.quantityKg(), offer.retailPricePerKg()))
                .orElse("none");
    }

    private static String formatExecutionGates(com.spaceconquest.engine.GameState state,
            com.spaceconquest.engine.industry.IndustrialFacility facility) {
        var account = state.industryAccounts().stream()
                .filter(candidate -> facility.id().equals(candidate.facilityId())).findFirst().orElse(null);
        int paid = account == null ? 0 : account.paidWorkers();
        var plan = com.spaceconquest.engine.industry.IndustryRecipeCatalog.planForFacility(state, facility);
        var quote = com.spaceconquest.engine.industry.ProductionWork.quote(state, facility, paid, plan);
        var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
        var orders = new java.util.TreeMap<String, String>();
        if (hub != null && plan.recipe() != null) for (String input : plan.recipe().requiredInputsKg().keySet()) {
            var order = hub.activeOrders().get(input);
            orders.put(input, String.format(Locale.ROOT, "stock %.0f/needed %.0f; order %.0f", 
                    account == null ? 0 : account.inputStockKg().getOrDefault(input, 0.0),
                    plan.recipe().requiredInputsKg().get(input), order == null ? 0 : order.supplyKg()));
        }
        var decision = state.businessLedger().operatingDecisions().get(facility.id());
        var reserve = com.spaceconquest.engine.industry.IndustryOperatingReserveAudit.inspect(state, facility);
        return "op=" + (decision != null && decision.operate()) + ", paid=" + paid
                + ", quote=" + String.format(Locale.ROOT, "%.1f batches", quote.batchesPerDay())
                + ", blocker=" + quote.blocker()
                + ", supported=" + com.spaceconquest.engine.industry.ProductionWork.supports(
                        facility, facility.applicationId())
                + ", unlocked=" + com.spaceconquest.engine.industry.IndustryRecipeCatalog.isUnlocked(state, facility)
                + ", canOperate=" + com.spaceconquest.engine.industry.FacilityManufacturingCapacity.canOperate(state, facility)
                + ", cash/reserve/floor/free=" + String.format(Locale.ROOT, "%.0f/%.0f/%.0f/%.0f",
                        reserve.balance(), reserve.protectedCash(), reserve.minimumCash(), reserve.availableForInputs())
                + ", inputs=" + orders;
    }

    private static void appendPowerFuelDiagnostic(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId,
            com.spaceconquest.engine.CommercialHub hub) {
        report.append("| Power plant | fuel | fuel market supply kg/day | fuel demand kg/day | fuel price | plant cash | paid workers | generation kWh/day |\n")
                .append("| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (var facility : state.industrialFacilities().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId()))
                .filter(candidate -> com.spaceconquest.engine.industry.PowerPlantCatalog.forFacility(candidate) != null)
                .toList()) {
            var plant = com.spaceconquest.engine.industry.PowerPlantCatalog.forFacility(facility);
            var order = plant.fuelMaterialId() == null ? null : hub.activeOrders().get(plant.fuelMaterialId());
            var account = state.industryAccounts().stream()
                    .filter(candidate -> candidate.facilityId().equals(facility.id())).findFirst().orElse(null);
            report.append(String.format(Locale.ROOT, "| %s | %s | %.0f | %.0f | %.4f | %.0f | %d | %.0f |%n",
                    facility.applicationId(), plant.fuelMaterialId() == null ? "none" : plant.fuelMaterialId(),
                    order == null ? 0 : order.supplyKg(), order == null ? 0 : order.demandKg(),
                    order == null ? 0 : order.pricePerKg(), FacilitySupplyPricing.cash(state, facility),
                    account == null ? 0 : account.paidWorkers(), account == null ? 0 : account.generatedKwh()));
        }
        report.append('\n');
    }

    private static void appendPowerFuelProducerDiagnostic(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId) {
        var fuelIds = state.industrialFacilities().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId()))
                .map(com.spaceconquest.engine.industry.PowerPlantCatalog::forFacility)
                .filter(java.util.Objects::nonNull)
                .map(com.spaceconquest.engine.industry.PowerPlantCatalog.Plant::fuelMaterialId)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        report.append("| Fuel producer | output material | produced kg/day | sold kg/day | paid workers | planned workers | owner | owner cash | facility cash | operate | decision | constraints | facility stock kg |\n")
                .append("| --- | --- | ---: | ---: | ---: | ---: | --- | ---: | ---: | --- | --- | --- | ---: |\n");
        for (var facility : state.industrialFacilities().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId())).toList()) {
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.planForFacility(state, facility).recipe();
            if (recipe == null) continue;
            for (String materialId : fuelIds) {
                if (!recipe.outputsKg().containsKey(materialId)) continue;
                var account = state.industryAccounts().stream()
                        .filter(candidate -> candidate.facilityId().equals(facility.id())).findFirst().orElse(null);
                var decision = state.businessLedger().operatingDecisions().get(facility.id());
                report.append(String.format(Locale.ROOT, "| %s | %s | %.0f | %.0f | %d | %d | %s | %.0f | %.0f | %s | %s | %s | %.0f |%n",
                        facility.applicationId(), materialId,
                        account == null ? 0 : account.producedKg().getOrDefault(materialId, 0.0),
                        account == null ? 0 : account.soldKg().getOrDefault(materialId, 0.0),
                        account == null ? 0 : account.paidWorkers(),
                        decision == null ? 0 : decision.requestedWorkers(),
                        facility.ownerEntityId(), com.spaceconquest.engine.market.FacilitySupplyPricing.cash(state, facility),
                        account == null ? 0 : account.operatingCashCredits(),
                        decision != null && decision.operate(),
                        decision == null ? "no decision" : decision.reason(),
                        decision == null ? "[]" : decision.constraints().toString(),
                        account == null ? 0 : account.unsoldStockKg().getOrDefault(materialId, 0.0)));
            }
        }
        report.append('\n');
    }

    private static void appendCorporateCash(StringBuilder report, com.spaceconquest.engine.GameState state) {
        report.append("| Corporation | cash credits | owned facilities |\n")
                .append("| --- | ---: | ---: |\n");
        for (var corporation : state.corporations()) {
            long facilities = state.industrialFacilities().stream()
                    .filter(facility -> corporation.id().equals(facility.ownerEntityId())).count();
            report.append(String.format(Locale.ROOT, "| %s | %.0f | %d |%n",
                    corporation.id(), corporation.liquidCapitalReserves(), facilities));
        }
        report.append('\n');
    }

    private static void appendOpeningDemandDiagnostic(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId,
            com.spaceconquest.engine.CommercialHub hub) {
        var definition = com.spaceconquest.engine.scenario.OpeningIndustryDefinition.load().stream()
                .filter(candidate -> candidate.scenario() == GameStartScenario.PRE_SPACE_FLIGHT)
                .findFirst().orElse(null);
        if (definition == null) return;
        var installed = state.industrialFacilities().stream()
                .filter(facility -> facility.id().startsWith("opening:") && bodyId.equals(facility.planetId()))
                .map(com.spaceconquest.engine.industry.IndustrialFacility::applicationId)
                .collect(java.util.stream.Collectors.toSet());
        long residents = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> bodyId.equals(planet.id())).flatMap(planet -> planet.populations().stream())
                .mapToLong(com.spaceconquest.engine.Population::totalCount).sum();
        var missingRoots = new java.util.TreeSet<>(definition.roots().keySet());
        missingRoots.removeAll(installed);
        double steelFloor = definition.residentAnnualOutputKgPerResident().getOrDefault("steel", 0.0)
                * residents / 365.0;
        var steelOrder = hub.activeOrders().get("steel");
        var households = state.householdAccounts().stream()
                .filter(account -> bodyId.equals(account.bodyId()) && account.headcount() > 0).toList();
        double householdCount = households.stream().mapToLong(com.spaceconquest.engine.economy.HouseholdAccount::headcount)
                .sum();
        double foodCoverage = householdCount == 0 ? 1 : households.stream().mapToDouble(account ->
                account.headcount() * account.wellbeing().subsistence().foodCoverage()).sum() / householdCount;
        double waterCoverage = householdCount == 0 ? 1 : households.stream().mapToDouble(account ->
                account.headcount() * account.wellbeing().subsistence().waterCoverage()).sum() / householdCount;
        long deaths = households.stream().mapToLong(account -> account.wellbeing().subsistence().deathsToday()).sum();
        int foodShortageDays = households.stream().mapToInt(account ->
                account.wellbeing().subsistence().foodShortageDays()).max().orElse(0);
        int waterShortageDays = households.stream().mapToInt(account ->
                account.wellbeing().subsistence().waterShortageDays()).max().orElse(0);
        report.append("Opening-demand roots: ").append(installed.size()).append(" installed of ")
                .append(definition.roots().size()).append("; missing roots: ").append(missingRoots)
                .append("; residents: ").append(residents)
                .append("; steel floor: ").append(String.format(Locale.ROOT, "%.0f kg/day", steelFloor))
                .append("; steel order: ").append(steelOrder == null ? "none"
                        : String.format(Locale.ROOT, "%.0f kg/day", steelOrder.demandKg()))
                .append("; household subsistence: food ").append(String.format(Locale.ROOT, "%.3f", foodCoverage))
                .append(", water ").append(String.format(Locale.ROOT, "%.3f", waterCoverage))
                .append(", deaths today ").append(deaths).append(", max shortage days food/water ")
                .append(foodShortageDays).append('/').append(waterShortageDays)
                .append("\n\n");
        report.append("| Household stratum | residents | food coverage | water coverage | deaths today | max food/water shortage days | savings credits |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (String stratum : List.of("basic", "comfortable", "affluent", "artisan")) {
            var group = households.stream().filter(account -> stratum.equals(account.incomeStratum())).toList();
            long count = group.stream().mapToLong(com.spaceconquest.engine.economy.HouseholdAccount::headcount).sum();
            double food = count == 0 ? 1 : group.stream().mapToDouble(account -> account.headcount()
                    * account.wellbeing().subsistence().foodCoverage()).sum() / count;
            double water = count == 0 ? 1 : group.stream().mapToDouble(account -> account.headcount()
                    * account.wellbeing().subsistence().waterCoverage()).sum() / count;
            long groupDeaths = group.stream().mapToLong(account ->
                    account.wellbeing().subsistence().deathsToday()).sum();
            int groupFoodDays = group.stream().mapToInt(account ->
                    account.wellbeing().subsistence().foodShortageDays()).max().orElse(0);
            int groupWaterDays = group.stream().mapToInt(account ->
                    account.wellbeing().subsistence().waterShortageDays()).max().orElse(0);
            double savings = group.stream().mapToDouble(com.spaceconquest.engine.economy.HouseholdAccount::savingsCredits).sum();
            report.append(String.format(Locale.ROOT, "| %s | %d | %.3f | %.3f | %d | %d/%d | %.0f |%n",
                    stratum, count, food, water, groupDeaths, groupFoodDays, groupWaterDays, savings));
        }
        appendHouseholdCashAndPantryDiagnostic(report, state, households, hub);
        appendServiceDeliveryDiagnostic(report, state, bodyId);
        report.append("\n| Survival commodity | market stock kg | order demand kg/day | price credits/kg |\n")
                .append("| --- | ---: | ---: | ---: |\n");
        for (String material : List.of("food_matrix", "fine_food", "exclusive_food", "animal_source_food", "purified_water")) {
            var order = hub.activeOrders().get(material);
            if (order == null) continue;
            report.append(String.format(Locale.ROOT, "| %s | %.0f | %.0f | %.6f |%n", material,
                    order.supplyKg(), order.demandKg(), order.pricePerKg()));
        }
        report.append('\n');
    }

    private static void appendServiceDeliveryDiagnostic(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId) {
        var service = state.businessLedger().serviceDeliveryRecord(bodyId);
        var serviceCategories = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load();
        var requiredByCategory = new java.util.HashMap<String, Double>();
        service.categoryResults().forEach((category, result) ->
                requiredByCategory.put(category, result.requiredUnits()));
        double requiredValue = serviceCategories.requirementCredits(requiredByCategory);
        double directReceipts = service.directServiceReceiptsCredits();
        report.append("Service settlement: required ")
                .append(String.format(Locale.ROOT, "%.0f", service.requiredServiceUnits()))
                .append(" units, delivered ").append(String.format(Locale.ROOT, "%.0f", service.deliveredServiceUnits()))
                .append(", paid workers ").append(service.paidWorkers())
                .append(", receipts household/public/factory ")
                .append(String.format(Locale.ROOT, "%.0f/%.0f/%.0f credits", service.householdReceiptsCredits(),
                        service.publicReceiptsCredits(), service.factoryReceiptsCredits()))
                .append(String.format(Locale.ROOT,
                        "; private/public transport receipts %.0f/%.0f credits",
                        service.privateTransportReceiptsCredits(), service.publicTransportReceiptsCredits()))
                .append(", payroll ").append(String.format(Locale.ROOT, "%.0f credits", service.payrollCredits()))
                .append(", inputs ").append(String.format(Locale.ROOT, "%.0f credits", service.consumerGoodsInputCredits()))
                .append("; category deliveries and receipts:\n\n")
                .append(String.format(Locale.ROOT,
                        "Direct service value required %.0f credits/day; direct receipts excluding transport %.0f; payroll plus inputs %.0f; receipts gap %.0f credits/day.\n\n",
                        requiredValue, directReceipts, service.payrollCredits() + service.consumerGoodsInputCredits(),
                        Math.max(0, requiredValue - directReceipts)))
                .append("| Category | required units | delivered units | coverage | household credits | public credits | factory credits |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (String category : List.of("basic", "skilled", "professional")) {
            var result = service.categoryResults().get(category);
            var receipt = service.categoryReceipts().get(category);
            if (result == null) continue;
            report.append(String.format(Locale.ROOT, "| %s | %.0f | %.0f | %.3f | %.0f | %.0f | %.0f |%n",
                    category, result.requiredUnits(), result.deliveredUnits(), result.coverageRatio(),
                    receipt == null ? 0 : receipt.householdCredits(),
                    receipt == null ? 0 : receipt.publicCredits(),
                    receipt == null ? 0 : receipt.factoryCredits()));
        }
        report.append('\n');
    }

    private static void appendMachineToolDemandBreakdown(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId,
            com.spaceconquest.engine.CommercialHub hub, List<com.spaceconquest.engine.Race> races,
            boolean includeDirectUseRefresh) {
        String material = "metalworking_tools_l1";
        var order = hub.activeOrders().get(material);
        double maintenance = 0;
        long maintainedFacilities = 0;
        for (var facility : state.industrialFacilities()) {
            if (!bodyId.equals(facility.planetId())) continue;
            var requirements = com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                    .dailyMaterialRequirements(state, facility);
            double amount = requirements.getOrDefault("metalworking_tools_l0", 0.0)
                    + requirements.getOrDefault("metalworking_tools_l1", 0.0);
            if (amount <= 0) continue;
            maintenance += amount;
            maintainedFacilities++;
        }
        var facilityById = state.industrialFacilities().stream().collect(java.util.stream.Collectors.toMap(
                com.spaceconquest.engine.industry.IndustrialFacility::id, facility -> facility, (a, b) -> a));
        double expansionDaily = 0;
        long expansionProjects = 0;
        for (var project : state.expansionProjects()) {
            var facility = facilityById.get(project.facilityId());
            if (facility == null || !bodyId.equals(facility.planetId())) continue;
            double remaining = Math.max(0, project.requiredMaterialsKg().getOrDefault(material, 0.0)
                    - project.consumedMaterialsKg().getOrDefault(material, 0.0));
            if (remaining <= 0) continue;
            expansionDaily += remaining / 30.0;
            expansionProjects++;
        }
        double constructionDaily = 0;
        long constructionProjects = 0;
        for (var project : state.constructionProjects()) {
            if (!bodyId.equals(project.targetCelestialId())) continue;
            double remaining = Math.max(0, project.requiredMaterialsKg().getOrDefault(material, 0.0)
                    - project.consumedMaterialsKg().getOrDefault(material, 0.0));
            if (remaining <= 0) continue;
            constructionDaily += remaining / 30.0;
            constructionProjects++;
        }
        double shipConstructionDaily = 0;
        long shipOrders = 0;
        for (var project : state.shipConstructionOrders()) {
            if (!bodyId.equals(project.yardBodyId())) continue;
            double remaining = Math.max(0, project.requiredMaterialsKg().getOrDefault(material, 0.0)
                    - project.consumedMaterialsKg().getOrDefault(material, 0.0));
            if (remaining <= 0) continue;
            shipConstructionDaily += remaining / 30.0;
            shipOrders++;
        }
        double currentStock = order == null ? 0 : order.supplyKg();
        double totalDemand = order == null ? 0 : order.demandKg();
        double explained = maintenance + expansionDaily + constructionDaily + shipConstructionDaily;
        var producer = state.industrialFacilities().stream()
                .filter(facility -> bodyId.equals(facility.planetId()))
                .filter(facility -> "machine_tool_manufacturing".equals(facility.applicationId()))
                .findFirst().orElse(null);
        if (producer != null) {
            var account = state.industryAccounts().stream()
                    .filter(candidate -> producer.id().equals(candidate.facilityId())).findFirst().orElse(null);
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog
                    .planForFacility(state, producer).recipe();
            double outputPerBatch = recipe == null ? 0
                    : recipe.outputsKg().getOrDefault(material, 0.0);
            double installed = recipe == null ? 0
                    : com.spaceconquest.engine.industry.ProductionWork.nominalBatches(state, producer, recipe)
                    * outputPerBatch;
            double staffedQuote = recipe == null ? 0
                    : com.spaceconquest.engine.industry.ProductionWork.quote(state, producer,
                            producer.allocatedWorkers()).batchesPerDay() * outputPerBatch;
            int paidWorkers = account == null ? 0 : account.paidWorkers();
            double paidQuote = recipe == null ? 0
                    : com.spaceconquest.engine.industry.ProductionWork.quote(state, producer, paidWorkers)
                            .batchesPerDay() * outputPerBatch;
            double serviceCoverage = state.businessLedger().serviceCoverageRatio(
                    bodyId, producer.applicationId());
            double serviceEfficiency = com.spaceconquest.engine.industry.ProductionWork
                    .serviceEfficiencyMultiplier(state, producer, producer.applicationId());
            report.append("Machine-tool producer capacity: installed ")
                    .append(String.format(Locale.ROOT, "%.0f kg/day", installed))
                    .append("; allocated-staff quote ").append(String.format(Locale.ROOT, "%.0f kg/day", staffedQuote))
                    .append("; paid-staff quote ").append(String.format(Locale.ROOT, "%.0f kg/day", paidQuote))
                    .append(" at ").append(paidWorkers).append('/').append(producer.allocatedWorkers())
                    .append(" paid/allocated workers; service coverage ")
                    .append(String.format(Locale.ROOT, "%.3f", serviceCoverage))
                    .append(" and efficiency multiplier ")
                    .append(String.format(Locale.ROOT, "%.3f", serviceEfficiency)).append("\n");
        }
        report.append("Machine-tool demand breakdown: market order ")
                .append(String.format(Locale.ROOT, "%.0f kg/day (stock %.0f)", totalDemand, currentStock))
                .append("; routine maintenance ").append(String.format(Locale.ROOT, "%.0f kg/day across %d facilities", maintenance, maintainedFacilities))
                .append("; expansion materials ").append(String.format(Locale.ROOT, "%.0f kg/day across %d projects", expansionDaily, expansionProjects))
                .append("; orbital/site construction materials ")
                .append(String.format(Locale.ROOT, "%.0f kg/day across %d projects", constructionDaily, constructionProjects))
                .append("; ship construction materials ")
                .append(String.format(Locale.ROOT, "%.0f kg/day across %d orders", shipConstructionDaily, shipOrders))
                .append("; other modeled use and stock refill ")
                .append(String.format(Locale.ROOT, "%.0f kg/day", Math.max(0, totalDemand - explained)))
                .append("\n\n");
        if (includeDirectUseRefresh) appendDirectUseDiagnostic(report, state, bodyId, hub, races, material);
    }

    private static void appendDirectUseDiagnostic(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId,
            com.spaceconquest.engine.CommercialHub hub, List<com.spaceconquest.engine.Race> races,
            String material) {
        var useHub = new MarketDemandProcessor().refreshOpeningUse(state, races).stream()
                .filter(candidate -> bodyId.equals(candidate.entityId())).findFirst().orElseThrow();
        var refreshedHub = new MarketDemandProcessor().refresh(state, races).stream()
                .filter(candidate -> bodyId.equals(candidate.entityId())).findFirst().orElseThrow();
        var useOrder = useHub.activeOrders().get(material);
        var refreshedOrder = refreshedHub.activeOrders().get(material);
        double directUse = useOrder == null ? 0 : useOrder.demandKg();
        var stockTarget = hub.stockTargets().get(material);
        double refillKgPerDay = stockTarget == null
                ? Math.max(0, Math.max(MarketStockpilePolicy.baseTargetKg(material),
                        directUse * MarketStockpilePolicy.refillHorizonDays())
                        - (hub.activeOrders().get(material) == null ? 0
                        : hub.activeOrders().get(material).supplyKg())) / MarketStockpilePolicy.refillHorizonDays()
                : com.spaceconquest.engine.logistics.HubReplenishment
                        .requestedKg(state, hub, material, null) / MarketStockpilePolicy.refillHorizonDays();
        report.append("Machine-tool direct-use check: no-refill order ")
                .append(String.format(Locale.ROOT, "%.0f kg/day", directUse))
                .append("; current hub target ").append(stockTarget)
                .append("; refill implied by current stock ")
                .append(String.format(Locale.ROOT, "%.0f kg/day", refillKgPerDay))
                .append("; direct-use plus refill ")
                .append(String.format(Locale.ROOT, "%.0f kg/day", directUse + refillKgPerDay))
                .append("; fresh full refresh ")
                .append(String.format(Locale.ROOT, "%.0f kg/day", refreshedOrder == null ? 0 : refreshedOrder.demandKg()))
                .append("; posted order ")
                .append(String.format(Locale.ROOT, "%.0f kg/day", hub.activeOrders().get(material) == null
                        ? 0 : hub.activeOrders().get(material).demandKg()))
                .append("\n\n");
    }

    private static void appendHouseholdCashAndPantryDiagnostic(StringBuilder report,
            com.spaceconquest.engine.GameState state,
            List<com.spaceconquest.engine.economy.HouseholdAccount> households,
            com.spaceconquest.engine.CommercialHub hub) {
        var categories = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load();
        var economies = new java.util.HashMap<String, com.spaceconquest.engine.economy.SystemEconomy>();
        state.systemEconomies().forEach(economy -> economies.put(economy.systemId(), economy));
        report.append("\n| Stratum | formal/artisan workers | wage + welfare cr/day | self-employment cr/day | market spend cr/day | general service spend cr/day | transport spend cr/day | water required/purchased kg/day | pantry stock kg | artisan activity workers |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |\n");
        for (String stratum : List.of("basic", "comfortable", "affluent", "artisan")) {
            var group = households.stream().filter(account -> stratum.equals(account.incomeStratum())).toList();
            long formal = group.stream().mapToLong(account -> account.employment().publicWorkers()
                    + account.employment().industryWorkers() + account.employment().serviceWorkers()).sum();
            long artisan = group.stream().mapToLong(account -> account.employment().artisanWorkers()).sum();
            double wages = group.stream().mapToDouble(account -> account.wageIncomeCredits()
                    + account.welfareIncomeCredits()).sum();
            double selfEmployment = group.stream().mapToDouble(
                    com.spaceconquest.engine.economy.HouseholdAccount::selfEmploymentIncomeCredits).sum();
            double marketSpend = group.stream().mapToDouble(
                    com.spaceconquest.engine.economy.HouseholdAccount::marketSpendingCredits).sum();
            double generalServiceSpend = group.stream().mapToDouble(account -> {
                var economy = economies.get(account.systemId());
                double privateSocial = com.spaceconquest.engine.economy.PrivateSocialServiceDemand
                        .forPopulation(economy, account.headcount()).paidCredits(account, economy, categories);
                return Math.max(0, account.serviceSpendingCredits()
                        - account.transportSpendingCredits() - privateSocial);
            }).sum();
            double transportSpend = group.stream().mapToDouble(
                    com.spaceconquest.engine.economy.HouseholdAccount::transportSpendingCredits).sum();
            double waterRequired = group.stream().mapToDouble(account -> account.water().requiredKg()).sum();
            double waterPurchased = group.stream().mapToDouble(account -> account.water().purchasedKg()).sum();
            Map<String, Double> pantry = new java.util.TreeMap<>();
            group.forEach(account -> account.foodPantry().stockKg().forEach((material, amount) ->
                    pantry.merge(material, amount, Double::sum)));
            Map<String, Long> activities = new java.util.TreeMap<>();
            group.forEach(account -> account.employment().artisanActivityWorkers()
                    .forEach((activity, workers) -> activities.merge(activity, workers, Long::sum)));
            report.append(String.format(Locale.ROOT,
                    "| %s | %d/%d | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f/%.0f | %s | %s |%n",
                    stratum, formal, artisan, wages, selfEmployment, marketSpend, generalServiceSpend,
                    transportSpend, waterRequired, waterPurchased, pantry, activities));
        }
        appendProfessionEmployment(report, households);
        var marketAccount = hub == null ? null : state.marketAccounts().stream()
                .filter(account -> account.hubId().equals(hub.id())).findFirst().orElse(null);
        if (marketAccount != null)
            report.append(String.format(Locale.ROOT,
                    "\nMarket account: cash %.0f credits; demand-backed debt %.0f credits; target capital %.0f credits\n",
                    marketAccount.unsettledSalesCredits(), marketAccount.demandBackedCreditDebtCredits(),
                    marketAccount.targetOperatingCapitalCredits()));
    }

    private static void appendProfessionEmployment(StringBuilder report,
            List<com.spaceconquest.engine.economy.HouseholdAccount> households) {
        report.append("\n| Profession | working-age | public workers | industry workers | service workers | artisan workers | wage + welfare cr/day |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        Map<String, List<com.spaceconquest.engine.economy.HouseholdAccount>> byProfession = households.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        com.spaceconquest.engine.economy.HouseholdAccount::professionId,
                        java.util.TreeMap::new, java.util.stream.Collectors.toList()));
        byProfession.forEach((profession, group) -> {
            long workingAge = group.stream().mapToLong(account -> account.employment().workingAge()).sum();
            long publicWorkers = group.stream().mapToLong(account -> account.employment().publicWorkers()).sum();
            long industryWorkers = group.stream().mapToLong(account -> account.employment().industryWorkers()).sum();
            long serviceWorkers = group.stream().mapToLong(account -> account.employment().serviceWorkers()).sum();
            long artisan = group.stream().mapToLong(account -> account.employment().artisanWorkers()).sum();
            double pay = group.stream().mapToDouble(account -> account.wageIncomeCredits()
                    + account.welfareIncomeCredits()).sum();
            report.append(String.format(Locale.ROOT, "| %s | %d | %d | %d | %d | %d | %.0f |%n",
                    profession, workingAge, publicWorkers, industryWorkers, serviceWorkers, artisan, pay));
        });
    }

    private static void appendActualFlows(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId) {
        appendWaterFacilityRouting(report, state, bodyId);
        report.append("## Settled daily producer flows\n\n")
                .append("Input costs, sales credits and sold quantities below come from the same day’s settled facility account.\n\n")
                .append("| Facility id | application | effective lines | allocated workers | requested workers | paid workers | produced kg/day | sold kg/day | unsold kg | input stock kg | input credits | sales credits | facility cash | operating decision | constraints |\n")
                .append("| --- | --- | ---: | ---: | ---: | ---: | --- | --- | --- | --- | ---: | ---: | ---: | --- | --- |\n");
        var facilities = state.industrialFacilities().stream()
                .filter(facility -> bodyId.equals(facility.planetId()))
                .filter(facility -> List.of("limestone_quarrying", "coke_production", "pyro_iron_smelting",
                        "cement_clinker_production", "cement_grinding",
                        "machine_tool_manufacturing", "machinery_manufacturing", "electronics",
                        "copper_refining", "aluminum_refining", "polypropylene_polymerization",
                        "industrial_rubber_compounding", "sbr_polymerization", "thermal_carbon_black",
                        "alloy_steel", "steel_casting_rolling", "zinc_ore_roasting", "zinc_refining", "zinc_oxide_production",
                        "food_processing", "fine_food_preparation", "exclusive_food_preparation",
                        "livestock_food_production", "industrial_surface_water_treatment",
                        "petrochemical_steam_cracking", "thermal_carbon_black", "silver_base_metal_co_recovery",
                        "petrochemical_naphtha_preparation",
                        "zinc_gallium_co_recovery", "silver_parkes_recovery", "cemented_carbide_zinc_recycling",
                        "galvanized_steel_recovery", "photovoltaic_zinc_chloride_electrolysis",
                        "luxury_goods_mfg", "rare_earth_refining", "neodymium_separation",
                        "praseodymium_electrolysis", "dysprosium_calcium_reduction",
                        "magnet_boron_reduction", "ndfeb_magnet_manufacturing", "carbon_anode_manufacturing",
                        "bayer_alumina_refining", "cryolite_synthesis",
                        "caustic_soda_production", "hydrogen_fluoride_production",
                        "fluorosilicic_acid_recovery", "aluminum_ore_mining", "magnesium_refining",
                        "magnesium_chloride_electrolysis", "magnesium_scrap_remelting",
                        "aluminum_magnesium_alloying", "titanium_refining", "consumer_goods_mfg",
                        "magnesium_dolomite_calcination", "ferrosilicon_75_blending")
                        .contains(facility.applicationId())).toList();
        for (var facility : facilities) {
            var account = state.industryAccounts().stream()
                    .filter(candidate -> candidate.facilityId().equals(facility.id())).findFirst().orElse(null);
            if (account == null) continue;
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            int requestedWorkers = decision == null ? 0 : decision.requestedWorkers();
            String operatingDecision = decision == null ? "none" : String.format(Locale.ROOT,
                    "%s (expected %.0f / required %.0f cr)", decision.reason(), decision.expectedReceipts(),
                    decision.requiredReceipts());
            String constraints = decision == null ? "none" : decision.constraints().toString();
            report.append("| ").append(facility.id()).append(" | ").append(facility.applicationId())
                    .append(" | ").append(String.format(Locale.ROOT, "%.2f", facility.productionEquipment().effectiveLines()))
                    .append(" | ").append(facility.allocatedWorkers())
                    .append(" | ").append(requestedWorkers)
                    .append(" | ").append(account.paidWorkers())
                    .append(" | ").append(account.producedKg()).append(" | ").append(account.soldKg())
                    .append(" | ").append(account.unsoldStockKg()).append(" | ").append(account.inputStockKg())
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", account.inputCostsCredits()))
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", account.salesCredits()))
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f",
                            FacilitySupplyPricing.cash(state, facility))).append(" | ").append(operatingDecision)
                    .append(" | ").append(constraints).append(" |\n");
        }
        var hub = state.commercialHubs().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                .findFirst().orElseThrow();
        report.append("\n| Material order | supply kg | demand kg | price credits/kg |\n")
                .append("| --- | ---: | ---: | ---: |\n");
        for (String material : List.of("iron_ore", "metallurgical_coal", "metallurgical_coke", "pig_iron",
                "steel_scrap", "limestone", "crude_steel", "steel", "machinery", "metalworking_tools_l1",
                "carbon_anodes", "alumina", "cryolite", "petroleum_coke", "anode_pitch", "carbon",
                "caustic_soda", "hydrogen_fluoride", "fluorite", "aluminum_ore", "fluorosilicic_acid",
                "cement_clinker", "cement", "cement_clay", "quartz_rock",
                "electronics", "refined_copper", "refined_aluminum", "polypropylene", "industrial_rubber",
                "synthetic_rubber", "styrene", "butadiene", "carbon_black", "zinc_oxide",
                "zinc_ore", "zinc_calcine", "refined_zinc", "zinc_oxide",
                "oxygen_gas", "sulfuric_acid", "petrochemical_naphtha", "cracker_heavy_fraction",
                "ethylene", "propylene", "butadiene", "carbon_black", "luxury_goods",
                "refined_rare_earths", "refined_neodymium", "refined_praseodymium", "refined_dysprosium",
                "magnet_grade_boron", "ndfeb_magnets", "refined_magnesium", "magnesium_scrap",
                "aluminum_magnesium_alloy", "aluminum_magnesium_scrap", "anhydrous_magnesium_chloride",
                "consumer_goods", "calcined_dolomite", "dolomite", "ferrosilicon_75", "thermal_coal",
                "fluorite")) {
            var order = hub.activeOrders().get(material);
            if (order == null) continue;
            report.append(String.format(Locale.ROOT, "| %s | %.0f | %.0f | %.4f |%n", material,
                    order.supplyKg(), order.demandKg(), order.pricePerKg()));
        }
        report.append('\n');
    }

    private static void appendWaterFacilityRouting(StringBuilder report,
            com.spaceconquest.engine.GameState state, String bodyId) {
        report.append("| Water facility id | ownership | owner id | mapped hub | facility hub | allocation | paid | local water stock kg | cash cr |\n")
                .append("| --- | --- | --- | --- | --- | ---: | ---: | ---: | ---: |\n");
        for (var facility : state.industrialFacilities().stream()
                .filter(value -> bodyId.equals(value.planetId()))
                .filter(value -> "industrial_surface_water_treatment".equals(value.applicationId())).toList()) {
            var account = state.industryAccounts().stream()
                    .filter(value -> value.facilityId().equals(facility.id())).findFirst().orElse(null);
            var facilityHub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
            report.append("| ").append(facility.id()).append(" | ").append(facility.ownershipType())
                    .append(" | ").append(facility.ownerEntityId())
                    .append(" | ").append(state.facilityMarketHubIds().get(facility.id()))
                    .append(" | ").append(facilityHub == null ? "none" : facilityHub.id())
                    .append(" | ").append(facility.allocatedWorkers())
                    .append(" | ").append(account == null ? 0 : account.paidWorkers())
                    .append(" | ").append(account == null ? 0
                            : String.format(Locale.ROOT, "%.0f", account.unsoldStockKg().getOrDefault("purified_water", 0.0)))
                    .append(" | ").append(String.format(Locale.ROOT, "%.0f", FacilitySupplyPricing.cash(state, facility)))
                    .append(" |\n");
        }
        report.append("\n| Hub id | water stock kg | supply kg/day | demand kg/day | price cr/kg |\n")
                .append("| --- | ---: | ---: | ---: | ---: |\n");
        for (var hub : state.commercialHubs().stream().filter(value -> bodyId.equals(value.entityId())).toList()) {
            var order = hub.activeOrders().get("purified_water");
            report.append("| ").append(hub.id()).append(" | ")
                    .append(String.format(Locale.ROOT, "%.0f", order == null ? 0 : order.supplyKg()))
                    .append(" | ").append(order == null ? 0 : String.format(Locale.ROOT, "%.0f", order.supplyKg()))
                    .append(" | ").append(order == null ? 0 : String.format(Locale.ROOT, "%.0f", order.demandKg()))
                    .append(" | ").append(order == null ? 0 : String.format(Locale.ROOT, "%.6f", order.pricePerKg()))
                    .append(" |\n");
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

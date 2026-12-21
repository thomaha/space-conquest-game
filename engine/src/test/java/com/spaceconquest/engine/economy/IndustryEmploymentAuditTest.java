package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.Test;

/** Records application payroll and operating blockers across a fixed-seed opening. */
class IndustryEmploymentAuditTest {
    private record Application(long positions, long paid, long facilities, double outputKg,
                               double expectedReceipts, double requiredReceipts,
                               double operatingCash, double ownerLiquidity, double dailyCosts,
                               double serviceRequired, double servicePaid, double serviceUnpaid,
                               double cashDays,
                               Map<String, Integer> decisions) {}
    private record ProfessionWorkforce(long positions, long paid, long workingAge,
                                       long activeLaborForce, long unemployed, long publicWorkers,
                                       long industryWorkers, long serviceWorkers, long artisanWorkers,
                                       long outsideLaborForce, long unpaidDomesticWorkers) {}
    private record DailyCash(double sales, double inputs, double wages, double power, double maintenance,
                             double tariffs) {}
    private record CashPools(double householdSavings, double corporateCash, double marketCash,
                             double marketDebt, double marketTarget, double publicFacilityCash,
                             double privateFacilityCash, double municipalCash, double municipalDebt,
                             double empireTreasury) {}
    private record GridBalance(double generationKw, double demandKw, double storedKwh,
                               double capacityKwh, double tariffCreditsPerKwh, boolean brownout) {}
    private record TransportFlow(long residents, double effectivePublicShare, double biofuelShare,
                                 double fossilFuelPrice, double biofuelPrice, double electricityTariff,
                                 double personnelFuelCostPerResident, double goodsFuelCostPerResident,
                                 double publicCostPerResident, double publicCostTotal) {}
    private record FiscalPosition(double personalTax, double corporateTax, double dockingFees,
                                  double systemAssetProceeds, double totalRevenue,
                                  double expenses, double net, double publicWages, double welfare,
                                  double infrastructureUpkeep, double publicFunding, double industrySubsidies,
                                  double systemBudget, double infrastructureBudget, double publicTransportCost) {}
    private record PublicBudget(double education, double law, double health, double welfare,
                                double services, double infrastructure, double militia) {}
    private record PublicSpending(Map<String, Double> payrollBySector, double directServiceAndSupport,
                                  double publicTransport,
                                  Map<String, MunicipalMaterials.ServiceCoverage> replacementCoverage,
                                  double industrySubsidies, double unclassifiedFunding) {}
    private record Ownership(long publicFacilities, long privateFacilities, long hiveFacilities,
                             long publicPaidWorkers, long privatePaidWorkers, long hivePaidWorkers,
                             double publicOutputKg, double privateOutputKg, double hiveOutputKg) {}
    private record HouseholdService(long residents, double wages, double welfare, double artisanIncome,
                                    double savings, double goodsPaid, double generalRequired,
                                    double generalPaid, double privateRequired, double privatePaid,
                                    double transportPaid) {
        private HouseholdService plus(HouseholdService other) {
            return new HouseholdService(residents + other.residents, wages + other.wages,
                    welfare + other.welfare, artisanIncome + other.artisanIncome,
                    savings + other.savings, goodsPaid + other.goodsPaid,
                    generalRequired + other.generalRequired, generalPaid + other.generalPaid,
                    privateRequired + other.privateRequired, privatePaid + other.privatePaid,
                    transportPaid + other.transportPaid);
        }
    }

    private static final Set<String> MARKET_TRACE_APPLICATIONS = Set.of(
            "industrial_soil_cultivation", "managed_pasture_forage", "food_processing",
            "exclusive_food_preparation", "fine_food_preparation", "machinery_manufacturing",
            "machine_tool_manufacturing", "industrial_rubber_compounding", "sbr_polymerization",
            "thermal_carbon_black", "zinc_oxide_production", "polypropylene_polymerization",
            "petrochemical_naphtha_preparation", "petrochemical_steam_cracking", "styrene_synthesis",
            "sawmilling", "wood_chip_preparation", "biofuel_production", "natural_gas_extraction");

    @Test void reportsIndustrialEmploymentAtStabilityCheckpoints() throws Exception {
        Configurator.setLevel(SpaceConquestEngine.class.getName(), Level.WARN);
        long seed = Long.getLong("industryEmploymentAudit.seed", 43L);
        int days = Integer.getInteger("industryEmploymentAudit.days", 200);
        double basicTax = Double.parseDouble(System.getProperty("industryEmploymentAudit.basicTax", "0.20"));
        double middleTax = Double.parseDouble(System.getProperty("industryEmploymentAudit.middleTax", "0.30"));
        double highTax = Double.parseDouble(System.getProperty("industryEmploymentAudit.highTax", "0.40"));
        var generated = new GalaxyGenerator(seed).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var home = generated.solarSystems().getFirst().planets().stream().filter(p -> !p.populations().isEmpty())
                .max(Comparator.comparingLong(p -> p.populations().stream().mapToLong(pop -> pop.totalCount()).sum()))
                .orElseThrow();
        var rates = generated.systemEconomies().stream()
                .map(economy -> economy.withPersonalTaxRates(basicTax, middleTax, highTax)).toList();
        var engine = new SpaceConquestEngine(seed);
        engine.applyGameState(generated.withSystemEconomies(rates));
        var checkpoints = new HashSet<>(List.of(1, 40, 100, 110, 120, 121, 122, 123, 124, 125,
                126, 127, 128, 129, 130, 140, 150,
                160, 170, 180, 190, 200, days));
        checkpoints.addAll(java.util.stream.IntStream.rangeClosed(191, 199).boxed().toList());
        var snapshots = new TreeMap<Integer, Map<String, Application>>();
        var workforceSnapshots = new TreeMap<Integer, Map<String, ProfessionWorkforce>>();
        var marketSnapshots = new TreeMap<Integer, String>();
        var marketCashSnapshots = new TreeMap<Integer, String>();
        var geologicalSnapshots = new TreeMap<Integer, String>();
        var blockerSnapshots = new TreeMap<Integer, String>();
        var cashSnapshots = new TreeMap<Integer, CashPools>();
        var gridSnapshots = new TreeMap<Integer, GridBalance>();
        var transportSnapshots = new TreeMap<Integer, TransportFlow>();
        var fiscalSnapshots = new TreeMap<Integer, FiscalPosition>();
        var publicBudgetSnapshots = new TreeMap<Integer, PublicBudget>();
        var publicSpendingSnapshots = new TreeMap<Integer, PublicSpending>();
        var ownershipSnapshots = new TreeMap<Integer, Ownership>();
        var subsidySnapshots = new TreeMap<Integer, String>();
        var householdServiceSnapshots = new TreeMap<Integer, Map<String, HouseholdService>>();
        for (int day = 1; day <= days; day++) {
            engine.stepTurn();
            if (checkpoints.contains(day)) {
                var state = engine.getGameState();
                snapshots.put(day, snapshot(state, home.id()));
                workforceSnapshots.put(day, professionSnapshot(state, home.id()));
                marketSnapshots.put(day, marketInventorySnapshot(state, home.id()));
                marketCashSnapshots.put(day, marketCashSnapshot(state, home.id()));
                geologicalSnapshots.put(day, hydrocarbonDepositSnapshot(state, home.id()));
                blockerSnapshots.put(day, productionBlockerSnapshot(state, home.id()));
                cashSnapshots.put(day, cashPoolSnapshot(state, home.id()));
                gridSnapshots.put(day, gridBalanceSnapshot(state, home.id()));
                transportSnapshots.put(day, transportFlowSnapshot(state, home.id()));
                fiscalSnapshots.put(day, fiscalPositionSnapshot(state, home.id()));
                publicBudgetSnapshots.put(day, publicBudgetSnapshot(state, home.id()));
                publicSpendingSnapshots.put(day, publicSpendingSnapshot(state, home.id()));
                ownershipSnapshots.put(day, ownershipSnapshot(state, home.id()));
                subsidySnapshots.put(day, subsidySnapshot(state, home.id()));
                householdServiceSnapshots.put(day, householdServiceSnapshot(state, home.id()));
            }
        }
        var report = new StringBuilder("# Industrial employment checkpoints\n\n")
                .append("Seed ").append(seed).append("; ").append(days)
                .append(" days; progressive taxes ").append(basicTax * 100).append("% / ")
                .append(middleTax * 100).append("% / ").append(highTax * 100).append("%; body `")
                .append(home.id()).append("`. Paid workers are facility payroll, not positions.\n\n");
        snapshots.forEach((day, applications) -> appendCheckpoint(report, day, applications));
        appendEmploymentDelta(report, snapshots.firstEntry().getValue(), snapshots.lastEntry().getValue());
        appendProfessionWorkforce(report, workforceSnapshots);
        appendGeologicalCheckpoints(report, geologicalSnapshots);
        appendProductionBlockerCheckpoints(report, blockerSnapshots);
        appendCashAndGridCheckpoints(report, cashSnapshots, gridSnapshots, fiscalSnapshots);
        appendPublicBudgetCheckpoints(report, publicBudgetSnapshots);
        appendPublicSpendingCheckpoints(report, publicSpendingSnapshots);
        appendOwnershipCheckpoints(report, ownershipSnapshots);
        appendSubsidyCheckpoints(report, subsidySnapshots);
        appendTransportCheckpoints(report, transportSnapshots);
        appendMarketInventoryCheckpoints(report, marketSnapshots);
        appendMarketCashCheckpoints(report, marketCashSnapshots);
        appendHouseholdServiceCheckpoints(report, householdServiceSnapshots);
        appendClosingMarketTrace(report, engine.getGameState(), home.id());
        Path output = Path.of(System.getProperty("industryEmploymentAudit.output",
                "target/industry-employment-audit.md"));
        Files.createDirectories(output.getParent());
        Files.writeString(output, report);
        System.out.println("Industrial employment audit: " + output.toAbsolutePath());
    }

    private static String hydrocarbonDepositSnapshot(GameState state, String bodyId) {
        var deposits = state.geologicalDeposits().stream()
                .filter(deposit -> bodyId.equals(deposit.planetId()))
                .filter(deposit -> deposit.materialId().equals("hydrocarbons"))
                .toList();
        double initial = deposits.stream().mapToDouble(GeologicalDeposit::initialVolumeKg).sum();
        double remaining = deposits.stream().mapToDouble(GeologicalDeposit::remainingVolumeKg).sum();
        return String.format(Locale.ROOT, "%d deposits; %.0f kg remaining of %.0f kg",
                deposits.size(), remaining, initial);
    }

    private static void appendGeologicalCheckpoints(StringBuilder report, Map<Integer, String> snapshots) {
        report.append("## Hydrocarbon deposit checkpoints\n\n| Day | Reserve |\n| ---: | --- |\n");
        snapshots.forEach((day, reserve) -> report.append("| ").append(day).append(" | ")
                .append(reserve).append(" |\n"));
        report.append('\n');
    }

    private static String productionBlockerSnapshot(GameState state, String bodyId) {
        var forecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
        var accounts = state.industryAccounts().stream()
                .collect(java.util.stream.Collectors.toMap(IndustryAccount::facilityId, account -> account));
        var rows = new StringBuilder();
        for (var facility : state.industrialFacilities()) {
            if (!bodyId.equals(facility.planetId())) continue;
            var account = accounts.get(facility.id());
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            var constraints = ProductionConstraints.inspect(state, facility, forecast);
            if ((account != null && account.paidWorkers() == facility.allocatedWorkers())
                    && (decision == null || decision.operate()) && constraints.isEmpty()) continue;
            double facilityCash = account == null ? 0 : account.operatingCashCredits();
            double ownerCash = IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    ? EconomicOwnership.cash(state, facility.ownerEntityId()) : 0;
            rows.append("| ").append(facility.applicationId()).append(" | ").append(facility.id())
                    .append(" | ").append(facility.ownershipType()).append(" | ")
                    .append(account == null ? 0 : account.paidWorkers()).append(" / ")
                    .append(facility.allocatedWorkers()).append(" | ")
                    .append(Math.round(facilityCash)).append(" | ").append(Math.round(ownerCash)).append(" | ")
                    .append(decision == null ? "no decision" : decision.reason()).append(" | ")
                    .append(constraints.stream().map(IndustryEmploymentAuditTest::formatConstraint)
                            .collect(java.util.stream.Collectors.joining("; "))).append(" |\n");
        }
        return rows.toString();
    }

    private static CashPools cashPoolSnapshot(GameState state, String bodyId) {
        double householdSavings = state.householdAccounts().stream().filter(a -> bodyId.equals(a.bodyId()))
                .mapToDouble(com.spaceconquest.engine.economy.HouseholdAccount::savingsCredits).sum();
        Set<String> localFacilityIds = state.industrialFacilities().stream()
                .filter(f -> bodyId.equals(f.planetId())).map(IndustrialFacility::id)
                .collect(java.util.stream.Collectors.toSet());
        Set<String> localCorporationIds = state.corporations().stream()
                .filter(c -> c.ownedFacilityIds().stream().anyMatch(localFacilityIds::contains))
                .map(com.spaceconquest.engine.Corporation::id)
                .collect(java.util.stream.Collectors.toSet());
        double corporateCash = state.corporations().stream()
                .filter(c -> localCorporationIds.contains(c.id()))
                .mapToDouble(com.spaceconquest.engine.Corporation::liquidCapitalReserves).sum();
        double marketCash = 0, marketDebt = 0, marketTarget = 0;
        var hub = state.commercialHubs().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                .findFirst().orElse(null);
        if (hub != null) for (var account : state.marketAccounts()) if (hub.id().equals(account.hubId())) {
            marketCash += account.unsettledSalesCredits();
            marketDebt += account.demandBackedCreditDebtCredits();
            marketTarget += account.targetOperatingCapitalCredits();
        }
        double publicFacilityCash = 0, privateFacilityCash = 0;
        for (var account : state.industryAccounts()) {
            var facility = state.industrialFacilities().stream()
                    .filter(candidate -> candidate.id().equals(account.facilityId())).findFirst().orElse(null);
            if (facility == null || !bodyId.equals(facility.planetId())) continue;
            if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType()))
                privateFacilityCash += account.operatingCashCredits();
            else publicFacilityCash += account.operatingCashCredits();
        }
        var municipal = state.planetaryBalanceSheets().stream()
                .filter(sheet -> bodyId.equals(sheet.planetId())).findFirst().orElse(null);
        double municipalCash = municipal == null ? 0 : municipal.uncollectedLocalCredits();
        double municipalDebt = municipal == null ? 0 : municipal.outstandingDebtCredits();
        String systemId = state.solarSystems().stream().filter(system -> system.planets().stream()
                        .anyMatch(planet -> bodyId.equals(planet.id()) || planet.moons().stream()
                                .anyMatch(moon -> bodyId.equals(moon.id()))))
                .map(com.spaceconquest.engine.SolarSystem::id).findFirst().orElse("");
        String empireId = state.systemEconomies().stream().filter(e -> systemId.equals(e.systemId()))
                .map(SystemEconomy::empireId).findFirst().orElse("");
        double treasury = state.empires().stream().filter(empire -> empireId.equals(empire.id()))
                .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).sum();
        return new CashPools(householdSavings, corporateCash, marketCash, marketDebt, marketTarget,
                publicFacilityCash, privateFacilityCash, municipalCash, municipalDebt, treasury);
    }

    private static Map<String, HouseholdService> householdServiceSnapshot(GameState state, String bodyId) {
        var byStratum = new TreeMap<String, HouseholdService>();
        var categories = ServiceCategoryPolicy.load();
        var economies = state.systemEconomies().stream().collect(java.util.stream.Collectors.toMap(
                com.spaceconquest.engine.economy.SystemEconomy::systemId, economy -> economy));
        for (var account : state.householdAccounts()) {
            if (!bodyId.equals(account.bodyId())) continue;
            var economy = economies.get(account.systemId());
            double generalRequired = categories.residentRequirementCredits(account.headcount(),
                    account.incomeStratum()) * (economy == null
                    ? ServiceSectorPolicy.load().householdServiceRequirementShare()
                    : economy.householdServiceRequirementShare());
            var privateDemand = PrivateSocialServiceDemand.forPopulation(economy, account.headcount());
            double privateRequired = account.headcount() * privateDemand.totalCreditsPerResident();
            double privatePaid = privateDemand.paidCredits(account, economy, categories);
            double nonTransportPaid = Math.max(0,
                    account.serviceSpendingCredits() - account.transportSpendingCredits());
            double generalPaid = Math.max(0, nonTransportPaid - privatePaid);
            var value = new HouseholdService(account.headcount(), account.wageIncomeCredits(),
                    account.welfareIncomeCredits(), account.selfEmploymentIncomeCredits(),
                    account.savingsCredits(), account.marketSpendingCredits(), generalRequired,
                    generalPaid, privateRequired, privatePaid, account.transportSpendingCredits());
            byStratum.merge(account.incomeStratum(), value, HouseholdService::plus);
        }
        return Map.copyOf(byStratum);
    }

    private static void appendHouseholdServiceCheckpoints(StringBuilder report,
            Map<Integer, Map<String, HouseholdService>> snapshots) {
        report.append("## Household service spending by income stratum\n\n")
                .append("Income and spending are per resident per day; required and paid service columns are separate.\n\n")
                .append("| Day | Stratum | Residents | Wage cr/res | Welfare cr/res | Artisan income cr/res | Goods paid cr/res | General service required cr/res | General service paid cr/res | Private social required cr/res | Private social paid cr/res | Transport paid cr/res | Savings cr/res |\n")
                .append("| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        snapshots.forEach((day, strata) -> new TreeMap<>(strata).forEach((stratum, values) -> {
            long residents = values.residents();
            report.append("| ").append(day).append(" | ").append(stratum).append(" | ")
                    .append(residents).append(" | ").append(perResident(values.wages(), residents))
                    .append(" | ").append(perResident(values.welfare(), residents))
                    .append(" | ").append(perResident(values.artisanIncome(), residents))
                    .append(" | ").append(perResident(values.goodsPaid(), residents))
                    .append(" | ").append(perResident(values.generalRequired(), residents))
                    .append(" | ").append(perResident(values.generalPaid(), residents))
                    .append(" | ").append(perResident(values.privateRequired(), residents))
                    .append(" | ").append(perResident(values.privatePaid(), residents))
                    .append(" | ").append(perResident(values.transportPaid(), residents))
                    .append(" | ").append(perResident(values.savings(), residents)).append(" |\n");
        }));
        report.append('\n');
    }

    private static String perResident(double total, long residents) {
        return String.format(Locale.ROOT, "%.3f", residents <= 0 ? 0 : total / residents);
    }

    private static GridBalance gridBalanceSnapshot(GameState state, String bodyId) {
        var grid = state.powerGrids().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                .findFirst().orElse(null);
        return grid == null ? new GridBalance(0, 0, 0, 0, 0, false)
                : new GridBalance(grid.totalGenerationKw(), grid.totalDemandKw(), grid.currentStoredKwh(),
                        grid.batteryCapacityKwh(), grid.electricityTariffCreditsPerKwh(), grid.isDeficitBrownoutActive());
    }

    private static TransportFlow transportFlowSnapshot(GameState state, String bodyId) {
        long residents = PlanetaryTransportPolicy.bodyPopulation(state, bodyId);
        var system = state.solarSystems().stream().filter(candidate -> candidate.planets().stream()
                        .anyMatch(planet -> bodyId.equals(planet.id()) || planet.moons().stream()
                                .anyMatch(moon -> bodyId.equals(moon.id()))))
                .findFirst().orElse(null);
        var economy = system == null ? null : state.systemEconomies().stream()
                .filter(candidate -> system.id().equals(candidate.systemId())).findFirst().orElse(null);
        double publicShare = system == null ? PlanetaryTransportPolicy.publicTransportShare()
                : PlanetaryTransportPolicy.effectivePublicTransportShare(state, bodyId);
        double biofuelShare = system == null ? PlanetaryTransportPolicy.referenceBiofuelShare()
                : PlanetaryTransportPolicy.biofuelShare(state, bodyId);
        double tariff = state.powerGrids().stream().filter(grid -> bodyId.equals(grid.entityId()))
                .mapToDouble(com.spaceconquest.engine.industry.PowerGridState::electricityTariffCreditsPerKwh)
                .findFirst().orElse(0.0);
        double fossilPrice = transportFuelPrice(state, bodyId, PlanetaryTransportPolicy.resourceId("fossilFuel"));
        double biofuelPrice = transportFuelPrice(state, bodyId, PlanetaryTransportPolicy.resourceId("biofuel"));
        double personnelFuel = PlanetaryTransportPolicy.dailyFuelCostPerResident(
                PlanetaryTransportPolicy.PERSONNEL, bodyId, state.commercialHubs(), biofuelShare);
        double goodsFuel = PlanetaryTransportPolicy.dailyFuelCostPerResident(
                PlanetaryTransportPolicy.GOODS, bodyId, state.commercialHubs(), biofuelShare);
        double publicCostPerResident = economy == null ? 0
                : PlanetaryTransportPolicy.publicTransportCostPerResidentDay(bodyId, state.commercialHubs(),
                        publicShare, biofuelShare);
        return new TransportFlow(residents, publicShare, biofuelShare, fossilPrice, biofuelPrice, tariff,
                personnelFuel, goodsFuel, publicCostPerResident, residents * publicCostPerResident);
    }

    private static double transportFuelPrice(GameState state, String bodyId, String materialId) {
        var hub = state.commercialHubs().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                .findFirst().orElse(null);
        var order = hub == null ? null : hub.activeOrders().get(materialId);
        if (order == null || order.supplyKg() <= 0 || !Double.isFinite(order.pricePerKg()))
            return com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(materialId);
        return com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(hub, order.pricePerKg());
    }

    private static void appendTransportCheckpoints(StringBuilder report, Map<Integer, TransportFlow> snapshots) {
        report.append("## Public transport price and cost inputs\n\n")
                .append("Fuel prices use the same local buyer-price lookup as transport settlement. The public cost uses the local body's residents and the effective policy share.\n\n")
                .append("| Day | Residents | Effective public share | Biofuel share | Hydrocarbon price cr/kg | Biofuel price cr/kg | Grid tariff cr/kWh | Personnel fuel cr/resident/day | Goods fuel cr/resident/day | Public transport cr/resident/day | Public transport total cr/day |\n")
                .append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        snapshots.forEach((day, flow) -> report.append(String.format(Locale.ROOT,
                "| %d | %d | %.4f | %.4f | %.6f | %.6f | %.8f | %.8f | %.8f | %.8f | %.0f |%n",
                day, flow.residents(), flow.effectivePublicShare(), flow.biofuelShare(),
                flow.fossilFuelPrice(), flow.biofuelPrice(), flow.electricityTariff(),
                flow.personnelFuelCostPerResident(), flow.goodsFuelCostPerResident(),
                flow.publicCostPerResident(), flow.publicCostTotal())));
        report.append('\n');
    }

    private static FiscalPosition fiscalPositionSnapshot(GameState state, String bodyId) {
        var sheet = state.planetaryBalanceSheets().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId())).findFirst().orElse(null);
        var system = state.solarSystems().stream().filter(candidate -> candidate.planets().stream()
                        .anyMatch(planet -> bodyId.equals(planet.id()) || planet.moons().stream()
                                .anyMatch(moon -> bodyId.equals(moon.id()))))
                .findFirst().orElse(null);
        var economy = system == null ? null : state.systemEconomies().stream()
                .filter(candidate -> system.id().equals(candidate.systemId())).findFirst().orElse(null);
        double systemBudget = economy == null ? 0 : economy.budget(state);
        double infraBudget = economy == null ? 0 : economy.sectorBudget(state, "infrastructure");
        double transportCost = 0;
        if (system != null && economy != null) {
            long surfaceResidents = PlanetaryTransportPolicy.planetarySurfacePopulation(state, system.id());
            transportCost = surfaceResidents * PlanetaryTransportPolicy.publicTransportCostPerResidentDay(
                    bodyId, state.commercialHubs(), economy.publicTransportShare(), economy.transportBiofuelShare())
                    * economy.infrastructureAllocation();
        }
        double personalTax = sheet == null ? 0 : sheet.incomeTaxRevenue();
        double corporateTax = sheet == null ? 0 : sheet.corporateProfitTaxRevenue();
        double dockingFees = sheet == null ? 0 : sheet.dockingFeeRevenue();
        double totalRevenue = sheet == null ? 0 : sheet.totalRevenueCredits();
        return new FiscalPosition(personalTax, corporateTax, dockingFees,
                Math.max(0, totalRevenue - personalTax - corporateTax - dockingFees),
                totalRevenue, sheet == null ? 0 : sheet.totalExpenditureCredits(),
                sheet == null ? 0 : sheet.netBalanceCredits(), sheet == null ? 0 : sheet.workforceSalaries(),
                sheet == null ? 0 : sheet.publicWelfareExpenditures(),
                sheet == null ? 0 : sheet.infrastructureUpkeepCosts(),
                sheet == null ? 0 : sheet.publicSectorFundingCredits(),
                sheet == null ? 0 : sheet.publicIndustrySubsidiesCredits(), systemBudget, infraBudget, transportCost);
    }

    private static PublicBudget publicBudgetSnapshot(GameState state, String bodyId) {
        var system = state.solarSystems().stream().filter(candidate -> candidate.planets().stream()
                        .anyMatch(planet -> bodyId.equals(planet.id()) || planet.moons().stream()
                                .anyMatch(moon -> bodyId.equals(moon.id()))))
                .findFirst().orElse(null);
        var economy = system == null ? null : state.systemEconomies().stream()
                .filter(candidate -> system.id().equals(candidate.systemId())).findFirst().orElse(null);
        if (system == null || economy == null) return new PublicBudget(0, 0, 0, 0, 0, 0, 0);
        var need = PublicSectorBudgetRequirements.forSystem(state, system.id(), economy.empireId(),
                SystemEconomyPopulation.count(state, system.id()), economy.householdServiceRequirementShare(),
                economy.publicTransportShare(), economy.transportBiofuelShare());
        return new PublicBudget(
                need.education() * economy.educationAllocation(),
                need.lawAndOrder() * economy.lawAndOrderAllocation(),
                need.healthServices() * economy.healthAndWelfareAllocation(),
                need.welfare() * economy.welfareAllocation(),
                need.publicServices() * economy.publicServicesAllocation(),
                need.infrastructure() * economy.infrastructureAllocation(),
                need.planetaryMilitias() * economy.planetaryMilitiasAllocation());
    }

    private static void appendPublicBudgetCheckpoints(StringBuilder report,
            Map<Integer, PublicBudget> snapshots) {
        report.append("## Funded public budget by sector\n\n")
                .append("Amounts are population and policy-based daily budget requirements after each sector allocation.\n\n")
                .append("| Day | Education cr/day | Law and order cr/day | Health cr/day | Welfare cr/day | Public services cr/day | Infrastructure cr/day | Militia cr/day | Total cr/day |\n")
                .append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        snapshots.forEach((day, budget) -> report.append(String.format(Locale.ROOT,
                "| %d | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f |%n",
                day, budget.education(), budget.law(), budget.health(), budget.welfare(), budget.services(),
                budget.infrastructure(), budget.militia(), budget.education() + budget.law() + budget.health()
                        + budget.welfare() + budget.services() + budget.infrastructure() + budget.militia())));
        report.append('\n');
    }

    private static PublicSpending publicSpendingSnapshot(GameState state, String bodyId) {
        var sheet = state.planetaryBalanceSheets().stream()
                .filter(candidate -> bodyId.equals(candidate.planetId())).findFirst().orElse(null);
        var payroll = new TreeMap<String, Double>();
        var servicePolicy = PublicSectorServicePolicy.load();
        for (var account : state.householdAccounts()) {
            if (!bodyId.equals(account.bodyId()) || account.employment().publicWorkers() <= 0) continue;
            String sector = servicePolicy.sectorForProfession(account.professionId());
            if (sector == null) continue;
            double wages = account.employment().publicWorkers()
                    * com.spaceconquest.engine.Profession.getBaseWageForProfession(account.professionId());
            payroll.merge(sector, wages, Double::sum);
        }
        var delivery = state.businessLedger().serviceDeliveryRecord(bodyId);
        Map<String, MunicipalMaterials.ServiceCoverage> replacements = sheet == null ? Map.of()
                : sheet.municipalMaterials().serviceCoverage().entrySet().stream().collect(
                        java.util.stream.Collectors.toMap(Map.Entry::getKey,
                                Map.Entry::getValue, (left, right) -> left, TreeMap::new));
        double replacementTotal = replacements.values().stream()
                .mapToDouble(MunicipalMaterials.ServiceCoverage::purchasedCredits).sum();
        double funding = sheet == null ? 0.0 : sheet.publicSectorFundingCredits();
        double subsidy = sheet == null ? 0.0 : sheet.publicIndustrySubsidiesCredits();
        double transport = delivery.publicTransportReceiptsCredits();
        double direct = Math.max(0.0, delivery.publicReceiptsCredits() - transport);
        double unclassified = funding - direct - transport - replacementTotal - subsidy;
        return new PublicSpending(Map.copyOf(payroll), direct, transport, Map.copyOf(replacements),
                subsidy, unclassified);
    }

    private static Ownership ownershipSnapshot(GameState state, String bodyId) {
        var accounts = state.industryAccounts().stream().collect(
                java.util.stream.Collectors.toMap(IndustryAccount::facilityId, account -> account));
        long publicFacilities = 0, privateFacilities = 0, hiveFacilities = 0;
        long publicWorkers = 0, privateWorkers = 0, hiveWorkers = 0;
        double publicOutput = 0, privateOutput = 0, hiveOutput = 0;
        for (var facility : state.industrialFacilities()) {
            if (!bodyId.equals(facility.planetId())) continue;
            var account = accounts.get(facility.id());
            long paid = account == null ? 0 : account.paidWorkers();
            double output = account == null ? 0 : account.producedKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
            if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) {
                publicFacilities++; publicWorkers += paid; publicOutput += output;
            } else if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) {
                privateFacilities++; privateWorkers += paid; privateOutput += output;
            } else if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) {
                hiveFacilities++; hiveWorkers += paid; hiveOutput += output;
            }
        }
        return new Ownership(publicFacilities, privateFacilities, hiveFacilities,
                publicWorkers, privateWorkers, hiveWorkers, publicOutput, privateOutput, hiveOutput);
    }

    private static String subsidySnapshot(GameState state, String bodyId) {
        var facilities = state.industrialFacilities().stream().filter(facility -> bodyId.equals(facility.planetId()))
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::id, facility -> facility));
        return state.industryAccounts().stream()
                .filter(account -> account.subsidyCredits() > 0 && facilities.containsKey(account.facilityId()))
                .sorted(Comparator.comparing(IndustryAccount::facilityId))
                .map(account -> subsidyRow(facilities.get(account.facilityId()), account))
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    private static String subsidyRow(IndustrialFacility facility, IndustryAccount account) {
        double nextPayroll = Math.max(0, facility.allocatedWorkers())
                * com.spaceconquest.engine.Profession.getBaseWageForProfession(facility.workerProfessionId());
        double cashBeforeSubsidy = account.operatingCashCredits() - account.subsidyCredits();
        double payrollShortfall = Math.max(0, nextPayroll - cashBeforeSubsidy);
        var policy = com.spaceconquest.engine.industry.OperatingReservePolicy
                .forFacilityApplication(facility.applicationId());
        double fundingShare = policy == null ? 0 : policy.infrastructureFundingShare();
        return String.format(Locale.ROOT, "| %s | %s | %.0f | %.0f | %.0f | %.0f | %.2f | %s |",
                facility.applicationId(), facility.id(), account.subsidyCredits(), account.realizedResultCredits(),
                payrollShortfall, cashBeforeSubsidy, fundingShare,
                account.publicSubsidyEnabled() ? "enabled" : "disabled");
    }

    private static void appendOwnershipCheckpoints(StringBuilder report, Map<Integer, Ownership> snapshots) {
        report.append("## Public and corporate industrial ownership\n\n")
                .append("Ownership is counted from local industrial facilities. Paid workers and daily output show the "
                        + "economic share alongside facility count.\n\n")
                .append("| Day | Public facilities | Corporate facilities | Hive facilities | Public paid workers | Corporate paid workers | Hive paid workers | Public output kg/day | Corporate output kg/day | Hive output kg/day |\n")
                .append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        snapshots.forEach((day, value) -> report.append(String.format(Locale.ROOT,
                "| %d | %d | %d | %d | %d | %d | %d | %.0f | %.0f | %.0f |%n", day,
                value.publicFacilities(), value.privateFacilities(), value.hiveFacilities(),
                value.publicPaidWorkers(), value.privatePaidWorkers(), value.hivePaidWorkers(),
                value.publicOutputKg(), value.privateOutputKg(), value.hiveOutputKg())));
        report.append('\n');
    }

    private static void appendSubsidyCheckpoints(StringBuilder report, Map<Integer, String> snapshots) {
        report.append("## Public industry subsidy recipients\n\n")
                .append("The settlement request covers a realized loss, next-payroll cash shortfall or the "
                        + "application's configured operating reserve target.\n\n")
                .append("| Day | Application | Facility | Subsidy cr/day | Realized result cr/day | Next payroll shortfall before subsidy | Cash before subsidy | Configured infrastructure funding share | Subsidy enabled |\n")
                .append("| ---: | --- | --- | ---: | ---: | ---: | ---: | ---: | --- |\n");
        snapshots.forEach((day, rows) -> rows.lines().forEach(row -> report.append("| ")
                .append(day).append(' ').append(row).append('\n')));
        report.append('\n');
    }

    private static void appendPublicSpendingCheckpoints(StringBuilder report,
            Map<Integer, PublicSpending> snapshots) {
        report.append("## Settled public spending by destination\n\n")
                .append("Payroll is estimated from paid public headcount by profession. Other amounts come from "
                        + "recorded service receipts, transport receipts and municipal material coverage.\n\n")
                .append("| Day | Payroll by sector cr/day | Service and support receipts cr/day | Transport receipts cr/day | Asset replacement paid/needed by sector cr/day | Industry subsidies cr/day | Unclassified public funding cr/day |\n")
                .append("| ---: | --- | ---: | ---: | --- | ---: | ---: |\n");
        snapshots.forEach((day, spending) -> report.append(String.format(Locale.ROOT,
                "| %d | %s | %.0f | %.0f | %s | %.0f | %.0f |%n", day,
                formatCredits(spending.payrollBySector()), spending.directServiceAndSupport(),
                spending.publicTransport(), formatCoverage(spending.replacementCoverage()),
                spending.industrySubsidies(), spending.unclassifiedFunding())));
        report.append('\n');
    }

    private static String formatCredits(Map<String, Double> values) {
        return values.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + String.format(Locale.ROOT, "%.0f", entry.getValue()))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static String formatCoverage(Map<String, MunicipalMaterials.ServiceCoverage> coverage) {
        return coverage.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + String.format(Locale.ROOT, "%.0f/%.0f",
                        entry.getValue().purchasedCredits(), entry.getValue().requiredCredits()))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static void appendCashAndGridCheckpoints(StringBuilder report,
            Map<Integer, CashPools> cashSnapshots, Map<Integer, GridBalance> gridSnapshots,
            Map<Integer, FiscalPosition> fiscalSnapshots) {
        report.append("## Cash pools and power grid checkpoints\n\n")
                .append("Cash pools are separate balances. Facility cash and owner cash are shown separately; ")
                .append("the market target is a reserve target, not additional cash. Grid power is in kW and storage in kWh.\n\n")
                .append("| Day | Household savings cr | Corporate cash cr | Market cash cr | Market debt cr | Market target cr | Public facility cash cr | Private facility cash cr | Municipal local cash cr | Municipal debt cr | Empire treasury cr | Generation kW | Load kW | Grid tariff cr/kWh | Battery kWh / capacity | Brownout |\n")
                .append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |\n");
        cashSnapshots.forEach((day, cash) -> {
            var grid = gridSnapshots.get(day);
            report.append(String.format(Locale.ROOT,
                    "| %d | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.8f | %.0f / %.0f | %s |%n",
                    day, cash.householdSavings(), cash.corporateCash(), cash.marketCash(), cash.marketDebt(),
                    cash.marketTarget(), cash.publicFacilityCash(), cash.privateFacilityCash(), cash.municipalCash(),
                    cash.municipalDebt(), cash.empireTreasury(), grid.generationKw(), grid.demandKw(),
                    grid.tariffCreditsPerKwh(), grid.storedKwh(), grid.capacityKwh(), grid.brownout()));
        });
        report.append("\n| Day | Personal tax cr/day | Corporate profit tax cr/day | Docking fees cr/day | Public/market asset proceeds cr/day | Total revenue cr/day | Public expenses cr/day | Net balance cr/day | Public wages cr/day | Welfare cr/day | Grid upkeep cr/day | Public funding cr/day | Public industry subsidies cr/day | System budget cr/day | Infrastructure budget cr/day | Public transport cost cr/day |\n")
                .append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        fiscalSnapshots.forEach((day, fiscal) -> report.append(String.format(Locale.ROOT,
                "| %d | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f |%n",
                day, fiscal.personalTax(), fiscal.corporateTax(), fiscal.dockingFees(), fiscal.systemAssetProceeds(),
                fiscal.totalRevenue(), fiscal.expenses(), fiscal.net(), fiscal.publicWages(), fiscal.welfare(),
                fiscal.infrastructureUpkeep(),
                fiscal.publicFunding(), fiscal.industrySubsidies(), fiscal.systemBudget(), fiscal.infrastructureBudget(),
                fiscal.publicTransportCost())));
        report.append('\n');
    }

    private static String formatConstraint(ProductionConstraints.Constraint constraint) {
        return constraint.kind() + " " + constraint.resource() + " "
                + Math.round(constraint.available()) + "/" + Math.round(constraint.required());
    }

    private static void appendProductionBlockerCheckpoints(StringBuilder report, Map<Integer, String> snapshots) {
        report.append("## Facility production constraints\n\n")
                .append("Rows include facilities with reduced payroll, a stopped operating decision or a measured constraint. ")
                .append("Constraint values are available/required and rounded to whole units.\n\n")
                .append("| Day | Application | Facility | Ownership | Paid / allocated workers | Facility cash cr | Owner cash cr | Decision | Measured constraints |\n")
                .append("| ---: | --- | --- | --- | ---: | ---: | ---: | --- | --- |\n");
        snapshots.forEach((day, rows) -> {
            if (rows.isBlank()) return;
            for (String row : rows.lines().toList())
                report.append("| ").append(day).append(" ").append(row).append('\n');
        });
        report.append('\n');
    }

    private static Map<String, Application> snapshot(GameState state, String bodyId) {
        var facilities = new HashMap<String, IndustrialFacility>();
        var totals = new TreeMap<String, long[]>();
        var funding = new HashMap<String, double[]>();
        var decisions = new HashMap<String, Map<String, Integer>>();
        for (var facility : state.industrialFacilities()) {
            if (!bodyId.equals(facility.planetId())) continue;
            facilities.put(facility.id(), facility);
            var values = totals.computeIfAbsent(facility.applicationId(), ignored -> new long[3]);
            values[0] += facility.allocatedWorkers();
            values[2]++;
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            if (decision != null) {
                decisions.computeIfAbsent(facility.applicationId(), ignored -> new TreeMap<>())
                        .merge(decision.reason(), 1, Integer::sum);
                var amounts = funding.computeIfAbsent(facility.applicationId(), ignored -> new double[9]);
                amounts[0] += decision.expectedReceipts();
                amounts[1] += decision.requiredReceipts();
            }
        }
        var servicePayments = currentFactoryServicePayments(state);
        var freightRatesByBody = FactoryFreightPolicy.ratesByBody(state, inputCostsByBody(state, facilities));
        var servicePolicy = com.spaceconquest.engine.economy.ServiceSectorPolicy.load();
        var categoryPolicy = ServiceCategoryPolicy.load();
        var ownerCashByApplication = new HashMap<String, Set<String>>();
        var outputByApplication = new HashMap<String, Double>();
        for (IndustryAccount account : state.industryAccounts()) {
            var facility = facilities.get(account.facilityId());
            if (facility == null) continue;
            var values = totals.get(facility.applicationId());
            values[1] += account.paidWorkers();
            var amounts = funding.computeIfAbsent(facility.applicationId(), ignored -> new double[9]);
            amounts[2] += account.operatingCashCredits();
            var service = requiredBusinessServices(state, facility, account, freightRatesByBody,
                    servicePolicy, categoryPolicy);
            double paidService = servicePayments.getOrDefault(facility.id(), 0.0);
            double unpaidService = unpaidBusinessServices(state, facility);
            double directCosts = account.inputCostsCredits() + account.wageCostsCredits()
                    + account.powerCostsCredits() + account.maintenanceCostsCredits() + account.tariffCredits();
            amounts[3] += directCosts + service.required();
            amounts[5] += service.required();
            amounts[6] += paidService;
            amounts[7] += unpaidService;
            outputByApplication.merge(facility.applicationId(), account.producedKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum(), Double::sum);
            if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    && ownerCashByApplication.computeIfAbsent(facility.applicationId(), ignored -> new HashSet<>())
                    .add(facility.ownerEntityId())) {
                amounts[4] += EconomicOwnership.cash(state, facility.ownerEntityId());
            }
        }
        var result = new TreeMap<String, Application>();
        totals.forEach((application, values) -> {
            double[] amounts = funding.getOrDefault(application, new double[9]);
            result.put(application, new Application(values[0], values[1], values[2],
                    outputByApplication.getOrDefault(application, 0.0), amounts[0], amounts[1], amounts[2],
                    amounts[4], amounts[3], amounts[5], amounts[6], amounts[7],
                    amounts[3] <= 0 ? 0 : amounts[2] / amounts[3],
                    Map.copyOf(decisions.getOrDefault(application, Map.of()))));
        });
        return Map.copyOf(result);
    }

    private static Map<String, Double> currentFactoryServicePayments(GameState state) {
        var payments = new HashMap<String, Double>();
        for (var batch : state.financialDebtLedger().journal()) {
            if (batch.turn() != state.turn() || !"FACTORY_SERVICE_PAYMENT".equals(batch.eventType())) continue;
            double paid = batch.postings().stream().filter(posting -> "SERVICE_WORKERS".equals(posting.accountType())
                    && "DIRECT_PAYMENT".equals(posting.accountClass()))
                    .mapToDouble(com.spaceconquest.engine.economy.FinancialPosting::debitCredits).sum();
            if (paid > 0) payments.merge(batch.referenceId(), paid, Double::sum);
        }
        return Map.copyOf(payments);
    }

    private static Map<String, Double> inputCostsByBody(GameState state,
            Map<String, IndustrialFacility> facilities) {
        var totals = new HashMap<String, Double>();
        for (IndustryAccount account : state.industryAccounts()) {
            var facility = facilities.get(account.facilityId());
            if (facility != null) totals.merge(facility.planetId(), account.inputCostsCredits(), Double::sum);
        }
        return Map.copyOf(totals);
    }

    private static ServiceInvoice requiredBusinessServices(GameState state, IndustrialFacility facility,
            IndustryAccount account, Map<String, Double> freightRatesByBody,
            com.spaceconquest.engine.economy.ServiceSectorPolicy servicePolicy,
            ServiceCategoryPolicy categoryPolicy) {
        var demand = categoryPolicy.factoryDemand(account.paidWorkers(), facility.applicationId());
        double requiredUnits = demand.values().stream().mapToDouble(Double::doubleValue).sum();
        double serviceCost = categoryPolicy.requirementCredits(demand);
        double optionalUnits = com.spaceconquest.engine.economy.FactoryServicePurchasePolicy.optionalUnits(
                servicePolicy, categoryPolicy, facility.applicationId(),
                state.businessLedger().operatingDecisions().get(facility.id()), account.paidWorkers());
        if (requiredUnits > 0) serviceCost += optionalUnits * serviceCost / requiredUnits;
        double freight = Math.max(0, account.inputCostsCredits())
                * freightRatesByBody.getOrDefault(facility.planetId(), 0.0);
        return new ServiceInvoice(serviceCost + freight);
    }

    private static double unpaidBusinessServices(GameState state, IndustrialFacility facility) {
        var unpaid = state.businessLedger().unpaidExpenses();
        return unpaid.getOrDefault(BusinessServices.factoryServiceBill(facility.ownerEntityId(), facility.id()), 0.0)
                + unpaid.getOrDefault(BusinessServices.factoryTransportBill(facility.ownerEntityId(), facility.id()), 0.0);
    }

    private record ServiceInvoice(double required) {}

    private static Map<String, ProfessionWorkforce> professionSnapshot(GameState state, String bodyId) {
        var totals = new TreeMap<String, long[]>();
        for (var facility : state.industrialFacilities()) {
            if (!bodyId.equals(facility.planetId())) continue;
            totals.computeIfAbsent(facility.workerProfessionId(), ignored -> new long[11])[0]
                    += facility.allocatedWorkers();
        }
        var facilities = new HashMap<String, IndustrialFacility>();
        state.industrialFacilities().stream().filter(facility -> bodyId.equals(facility.planetId()))
                .forEach(facility -> facilities.put(facility.id(), facility));
        for (var account : state.industryAccounts()) {
            var facility = facilities.get(account.facilityId());
            if (facility == null) continue;
            totals.computeIfAbsent(facility.workerProfessionId(), ignored -> new long[11])[1]
                    += account.paidWorkers();
        }
        for (var household : state.householdAccounts()) {
            if (!bodyId.equals(household.bodyId())) continue;
            var employment = household.employment();
            long[] values = totals.computeIfAbsent(household.professionId(), ignored -> new long[11]);
            values[2] += employment.workingAge();
            values[3] += employment.activeLaborForceWorkers();
            values[4] += employment.unemployedWorkers();
            values[5] += employment.publicWorkers();
            values[6] += employment.industryWorkers();
            values[7] += employment.serviceWorkers();
            values[8] += employment.artisanWorkers();
            values[9] += employment.outsideLaborForceWorkers();
            values[10] += employment.unpaidDomesticWorkers();
        }
        var result = new TreeMap<String, ProfessionWorkforce>();
        totals.forEach((profession, values) -> result.put(profession, new ProfessionWorkforce(
                values[0], values[1], values[2], values[3], values[4], values[5], values[6], values[7],
                values[8], values[9], values[10])));
        return Map.copyOf(result);
    }

    private static void appendProfessionWorkforce(StringBuilder report,
            Map<Integer, Map<String, ProfessionWorkforce>> snapshots) {
        report.append("## Profession labor availability checkpoints\n\n")
                .append("Unemployed is the active job-seeking count within each profession. Facility positions and payroll are shown separately.\n\n")
                .append("| Day | Profession | Facility positions | Facility payroll | Working age | Active labor force | Unemployed | Public jobs | Industry jobs | Service jobs | Artisan workers | Outside labor force | Unpaid domestic |\n")
                .append("| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        snapshots.forEach((day, professions) -> professions.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, ProfessionWorkforce> entry) ->
                        entry.getValue().positions() - entry.getValue().paid()).reversed())
                .forEach(entry -> {
                    var value = entry.getValue();
                    report.append(String.format(Locale.ROOT,
                            "| %d | %s | %d | %d | %d | %d | %d | %d | %d | %d | %d | %d | %d |%n",
                            day, entry.getKey(), value.positions(), value.paid(), value.workingAge(),
                            value.activeLaborForce(), value.unemployed(), value.publicWorkers(),
                            value.industryWorkers(), value.serviceWorkers(), value.artisanWorkers(),
                            value.outsideLaborForce(), value.unpaidDomesticWorkers()));
                }));
        report.append('\n');
    }

    private static void appendCheckpoint(StringBuilder report, int day, Map<String, Application> applications) {
        report.append("## Day ").append(day).append("\n\n| Application | Facilities | Positions | Paid workers | Output kg today | Expected receipts cr/day | Required receipts cr/day | Facility cash | Private owner liquidity | Full daily costs | Service/freight required | Service/freight paid | Service/freight unpaid | Facility cash days | Operating decisions |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |\n");
        applications.entrySet().stream().sorted(Comparator.comparingLong(
                        (Map.Entry<String, Application> entry) -> entry.getValue().paid()).reversed())
                .forEach(entry -> {
                    var value = entry.getValue();
                    report.append(String.format(Locale.ROOT, "| %s | %d | %d | %d | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.0f | %.1f | %s |%n",
                            entry.getKey(), value.facilities(), value.positions(), value.paid(), value.outputKg(),
                            value.expectedReceipts(), value.requiredReceipts(), value.operatingCash(),
                            value.ownerLiquidity(), value.dailyCosts(), value.serviceRequired(), value.servicePaid(),
                            value.serviceUnpaid(), value.cashDays(), value.decisions()));
                });
        report.append('\n');
    }

    private static void appendEmploymentDelta(StringBuilder report, Map<String, Application> opening,
                                               Map<String, Application> closing) {
        report.append("## Day-1 to closing payroll change\n\n| Application | Day 1 paid | Closing paid | Change | Closing decisions |\n")
                .append("| --- | ---: | ---: | ---: | --- |\n");
        closing.entrySet().stream().sorted(Comparator.comparingLong(entry ->
                        entry.getValue().paid() - opening.getOrDefault(entry.getKey(),
                                emptyApplication()).paid()))
                .forEach(entry -> {
                    var start = opening.getOrDefault(entry.getKey(), emptyApplication());
                    var end = entry.getValue();
                    long change = end.paid() - start.paid();
                    if (Math.abs(change) < 100_000) return;
                    report.append(String.format(Locale.ROOT, "| %s | %d | %d | %+d | %s |%n",
                            entry.getKey(), start.paid(), end.paid(), change, end.decisions()));
                });
    }

    private static void appendClosingMarketTrace(StringBuilder report, GameState state, String bodyId) {
        var hub = state.commercialHubs().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                .findFirst().orElse(null);
        if (hub == null) return;
        var facilities = state.industrialFacilities().stream().filter(f -> bodyId.equals(f.planetId()))
                .filter(f -> MARKET_TRACE_APPLICATIONS.contains(f.applicationId())).toList();
        var applicationSummaries = snapshot(state, bodyId);
        var accounts = new HashMap<String, List<IndustryAccount>>();
        for (var account : state.industryAccounts())
            accounts.computeIfAbsent(account.facilityId(), ignored -> new ArrayList<>()).add(account);
        report.append("## Closing market and cash trace\n\n")
                .append("Recipe quantities are per batch. Market days are current local supply divided by current daily demand. ")
                .append("Producer stocks and flows aggregate facilities using the application. The cash/day row includes ")
                .append("direct factory costs and required service/freight invoices; unpaid invoices are shown separately.\n\n")
                .append("| Application | Flow | Material | Recipe kg/batch | Producer stock kg | Sold kg/day | Market supply kg | Demand kg/day | Price cr/kg | Stock days |\n")
                .append("| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (var applicationId : facilities.stream().map(IndustrialFacility::applicationId).distinct().sorted().toList()) {
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(applicationId);
            if (recipe == null) continue;
            var appAccounts = facilities.stream().filter(f -> f.applicationId().equals(applicationId))
                    .flatMap(f -> accounts.getOrDefault(f.id(), List.of()).stream()).toList();
            appendRecipeFlows(report, hub, applicationId, "input", recipe.inputsKg(), appAccounts, false);
            appendRecipeFlows(report, hub, applicationId, "output", recipe.outputsKg(), appAccounts, true);
            var cash = dailyCash(appAccounts);
            var application = applicationSummaries.getOrDefault(applicationId, emptyApplication());
            report.append(String.format(Locale.ROOT,
                    "| %s | cash/day | sales %.0f; inputs %.0f; wages %.0f; power %.0f; maintenance %.0f; tariffs %.0f; service/freight required %.0f, paid %.0f, unpaid %.0f; total required cost %.0f; margin %.0f | — | — | — | — | — | — | — |%n",
                    applicationId, cash.sales(), cash.inputs(), cash.wages(), cash.power(),
                    cash.maintenance(), cash.tariffs(), application.serviceRequired(), application.servicePaid(),
                    application.serviceUnpaid(), application.dailyCosts(), cash.sales() - application.dailyCosts()));
        }
    }

    private static void appendRecipeFlows(StringBuilder report, CommercialHub hub, String applicationId,
                                         String flow, Map<String, Double> recipeFlow,
                                         List<IndustryAccount> accounts, boolean output) {
        recipeFlow.forEach((materialId, batchKg) -> {
            var order = hub.activeOrders().get(materialId);
            double producerStock = 0, sold = 0;
            for (var account : accounts) {
                producerStock += (output ? account.unsoldStockKg() : account.inputStockKg())
                        .getOrDefault(materialId, 0.0);
                if (output) sold += account.soldKg().getOrDefault(materialId, 0.0);
            }
            double supply = order == null ? 0 : order.supplyKg();
            double demand = order == null ? 0 : order.demandKg();
            double price = order == null ? 0 : order.pricePerKg();
            report.append(String.format(Locale.ROOT,
                    "| %s | %s | %s | %.0f | %.0f | %.0f | %.0f | %.0f | %.4f | %.1f |%n",
                    applicationId, flow, materialId, batchKg, producerStock, sold, supply, demand, price,
                    demand <= 0 ? 0 : supply / demand));
        });
    }

    private static Application emptyApplication() {
        return new Application(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Map.of());
    }

    private static DailyCash dailyCash(List<IndustryAccount> accounts) {
        return accounts.stream().map(account -> new DailyCash(account.salesCredits(), account.inputCostsCredits(),
                        account.wageCostsCredits(), account.powerCostsCredits(), account.maintenanceCostsCredits(),
                        account.tariffCredits()))
                .reduce(new DailyCash(0, 0, 0, 0, 0, 0), (left, right) -> new DailyCash(
                        left.sales() + right.sales(), left.inputs() + right.inputs(), left.wages() + right.wages(),
                        left.power() + right.power(), left.maintenance() + right.maintenance(),
                        left.tariffs() + right.tariffs()));
    }

    private static String marketInventorySnapshot(GameState state, String bodyId) {
        var hub = state.commercialHubs().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                .findFirst().orElse(null);
        if (hub == null) return "";
        var facilities = state.industrialFacilities().stream().filter(f -> bodyId.equals(f.planetId()))
                .filter(f -> MARKET_TRACE_APPLICATIONS.contains(f.applicationId())).toList();
        var accounts = new HashMap<String, List<IndustryAccount>>();
        for (var account : state.industryAccounts())
            accounts.computeIfAbsent(account.facilityId(), ignored -> new ArrayList<>()).add(account);
        var rows = new StringBuilder();
        for (var applicationId : facilities.stream().map(IndustrialFacility::applicationId).distinct().sorted().toList()) {
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(applicationId);
            if (recipe == null) continue;
            var appAccounts = facilities.stream().filter(f -> f.applicationId().equals(applicationId))
                    .flatMap(f -> accounts.getOrDefault(f.id(), List.of()).stream()).toList();
            recipe.outputsKg().keySet().stream().sorted().forEach(materialId ->
                    appendInventorySnapshotRow(rows, hub, applicationId, materialId, appAccounts));
        }
        return rows.toString();
    }

    private static String marketCashSnapshot(GameState state, String bodyId) {
        var hub = state.commercialHubs().stream().filter(candidate -> bodyId.equals(candidate.entityId()))
                .findFirst().orElse(null);
        if (hub == null) return "No local market";
        var account = state.marketAccounts().stream().filter(candidate -> hub.id().equals(candidate.hubId()))
                .findFirst().orElse(null);
        if (account == null) return "No market account";
        return String.format(Locale.ROOT, "cash %.0f; demand-backed debt %.0f; target capital %.0f",
                account.unsettledSalesCredits(), account.demandBackedCreditDebtCredits(),
                account.targetOperatingCapitalCredits());
    }

    private static void appendInventorySnapshotRow(StringBuilder rows, CommercialHub hub, String applicationId,
                                                   String materialId, List<IndustryAccount> accounts) {
        double producerStock = 0, sold = 0;
        for (var account : accounts) {
            producerStock += account.unsoldStockKg().getOrDefault(materialId, 0.0);
            sold += account.soldKg().getOrDefault(materialId, 0.0);
        }
        var order = hub.activeOrders().get(materialId);
        double supply = order == null ? 0 : order.supplyKg();
        double demand = order == null ? 0 : order.demandKg();
        rows.append(String.format(Locale.ROOT, "| %s | %s | %.0f | %.0f | %.0f | %.0f | %.4f | %.1f |%n",
                applicationId, materialId, producerStock, sold, supply, demand,
                order == null ? 0 : order.pricePerKg(), demand <= 0 ? 0 : supply / demand));
    }

    private static void appendMarketInventoryCheckpoints(StringBuilder report, Map<Integer, String> snapshots) {
        report.append("## Producer and market output inventory over time\n\n")
                .append("| Day | Application | Output | Producer stock kg | Sold kg/day | Market supply kg | Demand kg/day | Price cr/kg | Market days |\n")
                .append("| ---: | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        snapshots.forEach((day, rows) -> rows.lines().forEach(row -> report.append("| ").append(day)
                .append(" | ").append(row.substring(2)).append('\n')));
        report.append('\n');
    }

    private static void appendMarketCashCheckpoints(StringBuilder report, Map<Integer, String> snapshots) {
        report.append("## Market buyer liquidity checkpoints\n\n| Day | Market account |\n| ---: | --- |\n");
        snapshots.forEach((day, cash) -> report.append("| ").append(day).append(" | ")
                .append(cash).append(" |\n"));
        report.append('\n');
    }
}

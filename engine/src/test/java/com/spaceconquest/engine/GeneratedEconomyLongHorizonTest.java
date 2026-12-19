package com.spaceconquest.engine;

import com.spaceconquest.engine.industry.IndustryAccount;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneratedEconomyLongHorizonTest {
    @Test
    void openingServiceBaselineBridgesTheFirstUnfundedSettlement() {
        SpaceConquestEngine engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L);
        GameState opening = engine.getGameState();
        String home = opening.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id();

        assertEquals(0.75, opening.businessLedger().serviceCoverageRatio(home), 1e-9);
        assertTrue(opening.industrialFacilities().stream()
                .filter(facility -> home.equals(facility.planetId()))
                .allMatch(facility -> Math.abs(opening.businessLedger()
                        .serviceCoverageRatio(home, facility.applicationId()) - 0.75) < 1e-9));
        engine.stepTurn();
        engine.stepTurn();
        assertTrue(engine.getGameState().businessLedger().serviceDeliveryRecord(home).paidWorkers() > 0);
    }

    @Test
    void fourMonthBalanceAuditTracksLiveSupplyAndNonnegativeInventory() {
        SpaceConquestEngine engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L);
        GameState opening = engine.getGameState();
        String home = opening.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id();
        CommercialHub openingHub = opening.commercialHubs().stream()
                .filter(hub -> home.equals(hub.entityId())).findFirst().orElseThrow();
        double openingWater = openingHub.activeOrders().get("purified_water").supplyKg();
        double treatedWater = 0.0;
        double minimumBasicCoverage = 1.0;
        double minimumConsumerGoodsCoverage = 1.0;
        double minimumGeneralServiceCoverage = 1.0;
        int minimumServiceDay = 0;
        String minimumServiceHousehold = "";
        boolean shortageReported = false;
        for (int day = 1; day <= 120; day++) {
            engine.stepTurn();
            GameState state = engine.getGameState();
            if (day == 1 || day == 20 || day == 40 || day == 60 || day == 80 || day == 100 || day == 120) {
                printIndustryCheckpoint(day, state, home);
            }
            if (day == 120) printCopperConstructionCheckpoint(state, home);
            for (CommercialHub hub : state.commercialHubs()) {
                double inventory = hub.activeOrders().values().stream()
                        .mapToDouble(MarketOrder::supplyKg).sum();
                assertEquals(inventory, hub.currentStoredWeightKg(),
                        Math.max(0.01, inventory * 0.000001), "day " + day + " hub " + hub.id());
                assertTrue(inventory >= -0.001);
                if (com.spaceconquest.engine.market.MarketStoragePolicy.capacityLimited(state, hub.entityId())) {
                    assertTrue(inventory <= hub.storageCapacityKg() + 0.001,
                            "day " + day + " hub " + hub.id() + " inventory " + inventory
                                    + " exceeds capacity " + hub.storageCapacityKg());
                }
                for (MarketOrder order : hub.activeOrders().values()) {
                    assertTrue(Double.isFinite(order.supplyKg()) && order.supplyKg() >= -0.001);
                }
            }
            for (var deposit : state.geologicalDeposits()) {
                assertTrue(deposit.remainingVolumeKg() >= -0.001);
                assertTrue(deposit.remainingVolumeKg() <= deposit.initialVolumeKg() + 0.001);
            }
            Map<String, IndustrialFacilityRef> facilities = state.industrialFacilities().stream()
                    .collect(java.util.stream.Collectors.toMap(
                            facility -> facility.id(), facility -> new IndustrialFacilityRef(
                                    facility.planetId(), facility.applicationId())));
            for (IndustryAccount account : state.industryAccounts()) {
                IndustrialFacilityRef facility = facilities.get(account.facilityId());
                if (facility == null || !home.equals(facility.bodyId())) continue;
                if ("industrial_surface_water_treatment".equals(facility.applicationId())) {
                    treatedWater += account.producedKg().getOrDefault("purified_water", 0.0);
                }
            }
            for (var household : state.householdAccounts()) {
                if (!home.equals(household.bodyId()) || household.headcount() <= 0) continue;
                boolean unmetBasic = household.unmetBasicKg().values().stream().anyMatch(value -> value > 0.001);
                if (unmetBasic) minimumBasicCoverage = 0.0;
                minimumConsumerGoodsCoverage = Math.min(minimumConsumerGoodsCoverage,
                        household.wellbeing().consumerGoodsSatisfaction());
                if (day >= 5 && household.wellbeing().generalServiceSatisfaction()
                        < minimumGeneralServiceCoverage) {
                    minimumGeneralServiceCoverage = household.wellbeing().generalServiceSatisfaction();
                    minimumServiceDay = day;
                    minimumServiceHousehold = household.key();
                }
                if (!shortageReported && unmetBasic) {
                    var hub = state.commercialHubs().stream()
                            .filter(candidate -> home.equals(candidate.entityId())).findFirst().orElseThrow();
                    var foodOrder = hub.activeOrders().get("food_matrix");
                    var economy = state.systemEconomies().stream()
                            .filter(candidate -> candidate.systemId().equals(household.systemId()))
                            .findFirst().orElseThrow();
                    System.out.printf("First need shortfall day %d household %s basic %s secondary %.3f "
                                    + "headcount %d stratum %s savings %.0f wage %.0f welfare %.0f tax %.0f "
                                    + "market %.0f services %.0f transport %.0f electricity %.0f "
                                    + "water %.0f/%.0f food stock/price %.0f/%.2f welfare claim %.0f/%.0f "
                                    + "income monthly %.2f welfare allocation %.3f%n",
                            day, household.key(), household.unmetBasicKg(),
                            household.secondaryNeedsMetFraction(), household.headcount(), household.incomeStratum(),
                            household.savingsCredits(), household.wageIncomeCredits(), household.welfareIncomeCredits(),
                            household.incomeTaxPaidCredits(), household.marketSpendingCredits(),
                            household.serviceSpendingCredits(), household.transportSpendingCredits(),
                            household.electricitySpendingCredits(), household.water().purchasedKg(),
                            household.water().requiredKg(), foodOrder.supplyKg(), foodOrder.pricePerKg(),
                            household.welfareIncomeCredits(), household.welfareClaimCredits(),
                            household.incomeStatus().projectedMonthlyPreWelfareIncomeCredits(day,
                                    Math.max(0, household.wageIncomeCredits()) / Math.max(1, household.headcount())),
                            economy.welfareAllocation());
                    shortageReported = true;
                }
            }
        }
        assertTrue(treatedWater > openingWater,
                "The homeworld must purify more water than its opening reserve");
        assertEquals(1.0, minimumBasicCoverage, 0.001,
                "Basic needs should remain funded and supplied through the four-month audit");
        var service = engine.getGameState().businessLedger().serviceDeliveryRecord(home);
        System.out.printf("Four-month homeworld audit: basic floor %.2f, consumer-goods floor %.2f, "
                        + "general-service floor after day 5 %.2f on day %d (%s), final services %.2f, "
                        + "workers %d, delivered %.0f/%.0f, treated water %.0f kg%n",
                minimumBasicCoverage, minimumConsumerGoodsCoverage, minimumGeneralServiceCoverage,
                minimumServiceDay, minimumServiceHousehold, service.coverageRatio(), service.paidWorkers(),
                service.deliveredServiceUnits(), service.requiredServiceUnits(), treatedWater);
        printEmploymentSummary(engine.getGameState());
    }

    private void printCopperConstructionCheckpoint(GameState state, String home) {
        var applications = java.util.Set.of("copper_ore_mining", "copper_flotation", "copper_smelting",
                "copper_refining", "machinery_manufacturing", "machine_tool_manufacturing");
        var ownerById = state.empires().stream().collect(java.util.stream.Collectors.toMap(
                Empire::id, Empire::id, (left, right) -> left));
        state.corporations().forEach(corporation -> ownerById.put(corporation.id(),
                corporation.empireId() == null ? corporation.id() : corporation.empireId()));
        for (var facility : state.industrialFacilities()) {
            if (!home.equals(facility.planetId()) || !applications.contains(facility.applicationId())) continue;
            var installation = com.spaceconquest.engine.industry.DevelopedFactory.installation(facility);
            var parent = ownerById.get(facility.ownerEntityId());
            String levels = applications.stream().map(application -> application + "="
                    + state.developmentKnowledge().level(state, facility.ownerEntityId(), application))
                    .toList().toString();
            System.out.printf("  d120 copper facility %s owner=%s parent=%s tier=%d underExpansion=%s installation=%s "
                            + "tech=%s projects=%s%n", facility.applicationId(), facility.ownerEntityId(), parent,
                    facility.tier(), facility.isUndergoingExpansion(), installation == null ? "none"
                            : installation.sophistication() + "/" + installation.size() + "/machines="
                            + installation.machinery().size(), levels,
                    state.expansionProjects().stream().filter(project -> project.facilityId().equals(facility.id()))
                            .map(project -> project.targetTier() + " progress=" + project.getProgressPercentage()
                                    + " required=" + project.requiredMaterialsKg() + " consumed="
                                    + project.consumedMaterialsKg()).toList());
        }
    }

    private void printEmploymentSummary(GameState state) {
        var workingAgeAccounts = state.householdAccounts().stream()
                .filter(account -> account.headcount() > 0).toList();
        long workingAge = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().workingAge()).sum();
        long activeLaborForce = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().activeLaborForceWorkers()).sum();
        long publicWorkers = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().publicWorkers()).sum();
        long industryWorkers = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().industryWorkers()).sum();
        long serviceWorkers = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().serviceWorkers()).sum();
        long artisanWorkers = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().artisanWorkers()).sum();
        long employedWorkers = publicWorkers + industryWorkers + serviceWorkers + artisanWorkers;
        long unemployedWorkers = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().unemployedWorkers()).sum();
        long outsideLaborForce = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().outsideLaborForceWorkers()).sum();
        long unpaidDomestic = workingAgeAccounts.stream()
                .mapToLong(account -> account.employment().unpaidDomesticWorkers()).sum();
        System.out.printf("Day-120 employment: working-age %d, active labor force %d, employed %d "
                        + "(public %d, industry %d, services %d, artisan %d), unemployed %d (%.1f%% of labor force), "
                        + "outside labor force %d (unpaid domestic %d, other inactive %d)%n",
                workingAge, activeLaborForce, employedWorkers, publicWorkers, industryWorkers, serviceWorkers,
                artisanWorkers, unemployedWorkers, activeLaborForce == 0 ? 0.0
                        : 100.0 * unemployedWorkers / activeLaborForce,
                outsideLaborForce, unpaidDomestic, Math.max(0, outsideLaborForce - unpaidDomestic));
    }

    private void printIndustryCheckpoint(int day, GameState state, String home) {
        var facilities = state.industrialFacilities().stream().filter(item -> home.equals(item.planetId())).toList();
        var accounts = state.industryAccounts().stream().collect(java.util.stream.Collectors.toMap(
                IndustryAccount::facilityId, item -> item, (left, right) -> left));
        long allocated = facilities.stream().mapToLong(item -> item.allocatedWorkers()).sum();
        long paid = facilities.stream().mapToLong(item -> accounts.getOrDefault(item.id(),
                IndustryAccount.empty(item.id())).paidWorkers()).sum();
        long producing = facilities.stream().filter(item -> accounts.getOrDefault(item.id(),
                IndustryAccount.empty(item.id())).producedKg().values().stream().mapToDouble(Double::doubleValue)
                .sum() > 0).count();
        var reasons = new java.util.TreeMap<String, Integer>();
        for (var facility : facilities) {
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            if (decision != null) reasons.merge(decision.reason(), 1, Integer::sum);
        }
        double operatingCash = accounts.values().stream().mapToDouble(IndustryAccount::operatingCashCredits).sum();
        double companyCash = state.corporations().stream().mapToDouble(com.spaceconquest.engine.Corporation::liquidCapitalReserves).sum();
        double marketCash = state.marketAccounts().stream().mapToDouble(com.spaceconquest.engine.economy.MarketAccount::unsettledSalesCredits).sum();
        System.out.printf("Industry checkpoint day %d: allocated/paid workers %d/%d, facilities producing %d/%d, "
                        + "cash facility/corporate/market %.0f/%.0f/%.0f, decisions %s%n",
                day, allocated, paid, producing, facilities.size(), operatingCash, companyCash, marketCash, reasons);
        if (day == 1 || day % 20 == 0) {
            printPublicAndOwnerCash(day, state, home);
            printPowerCheckpoint(day, state, home);
        }
        printHouseholdDemandCheckpoint(day, state, home);
        printServiceCheckpoint(day, state, home);
        printLargestIndustryBlockers(day, state, facilities, accounts);
        if (day >= 60) printCriticalInputSuppliers(day, state, facilities, accounts);
    }

    private void printPublicAndOwnerCash(int day, GameState state, String home) {
        var local = state.planetaryBalanceSheets().stream()
                .filter(sheet -> home.equals(sheet.planetId())).findFirst().orElse(null);
        var hub = state.commercialHubs().stream().filter(candidate -> home.equals(candidate.entityId()))
                .findFirst().orElse(null);
        var market = hub == null ? null : state.marketAccounts().stream()
                .filter(candidate -> hub.id().equals(candidate.hubId())).findFirst().orElse(null);
        var economy = state.systemEconomies().stream()
                .filter(candidate -> candidate.systemId().equals(
                        com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, home)))
                .findFirst().orElse(null);
        String corporationCash = state.corporations().stream().map(corporation -> corporation.id() + "="
                + Math.round(corporation.liquidCapitalReserves())).toList().toString();
        long empireCash = state.empires().stream().mapToLong(empire -> Math.round(empire.treasuryCredits())).sum();
        var publicNeed = economy == null ? null : com.spaceconquest.engine.economy.PublicSectorBudgetRequirements
                .forSystem(state, economy.systemId(), economy.empireId(),
                        com.spaceconquest.engine.economy.SystemEconomyPopulation.count(state, economy.systemId()),
                        economy.householdServiceRequirementShare());
        System.out.printf("Day-%d local finance: municipal cash/tax/debt %d/%d/%d, "
                        + "market cash/target %d/%d, empire treasury %d, corporations %s, "
                        + "budget/need %d/%d, revenue/expense/net %d/%d/%d, salaries/welfare/infrastructure/public %d/%d/%d/%d, "
                        + "tax rates low/middle/high %.3f/%.3f/%.3f%n",
                day, Math.round(local == null ? 0 : local.uncollectedLocalCredits()),
                Math.round(local == null ? 0 : local.incomeTaxRevenue() + local.corporateProfitTaxRevenue()),
                Math.round(local == null ? 0 : local.outstandingDebtCredits()),
                Math.round(market == null ? 0 : market.unsettledSalesCredits()),
                Math.round(market == null ? 0 : market.targetOperatingCapitalCredits()), empireCash, corporationCash,
                Math.round(economy == null ? 0 : economy.budget(state)),
                Math.round(publicNeed == null ? 0 : publicNeed.fundedTotal(economy)),
                Math.round(local == null ? 0 : local.totalRevenueCredits()),
                Math.round(local == null ? 0 : local.totalExpenditureCredits()),
                Math.round(local == null ? 0 : local.netBalanceCredits()),
                Math.round(local == null ? 0 : local.workforceSalaries()),
                Math.round(local == null ? 0 : local.publicWelfareExpenditures()),
                Math.round(local == null ? 0 : local.infrastructureUpkeepCosts()),
                Math.round(local == null ? 0 : local.publicSectorFundingCredits()),
                economy == null ? 0 : economy.taxRate(), economy == null ? 0 : economy.middleTaxRate(),
                economy == null ? 0 : economy.highTaxRate());
    }

    private void printPowerCheckpoint(int day, GameState state, String home) {
        state.powerGrids().stream().filter(grid -> home.equals(grid.entityId())).findFirst().ifPresent(grid ->
                System.out.printf("  d%d home grid: generation/demand/net %.0f/%.0f/%.0f kW, battery %.0f/%.0f kWh, brownout=%s%n",
                        day, grid.totalGenerationKw(), grid.totalDemandKw(), grid.netBalanceKw(),
                        grid.currentStoredKwh(), grid.batteryCapacityKwh(), grid.isDeficitBrownoutActive()));
        var accounts = state.industryAccounts().stream().collect(java.util.stream.Collectors.toMap(
                IndustryAccount::facilityId, account -> account, (first, second) -> first));
        state.industrialFacilities().stream().filter(facility -> home.equals(facility.planetId())
                        && com.spaceconquest.engine.industry.PowerPlantCatalog.forFacility(facility) != null)
                .forEach(facility -> {
                    var account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
                    var decision = state.businessLedger().operatingDecisions().get(facility.id());
                    System.out.printf("  d%d power plant %s owner=%s ownership=%s workers=%d/%d cash=%.0f output=%.0f kWh decision=%s%n",
                            day, facility.applicationId(), facility.ownerEntityId(), facility.ownershipType(), account.paidWorkers(),
                            facility.allocatedWorkers(),
                            com.spaceconquest.engine.market.FacilitySupplyPricing.cash(state, facility),
                            account.generatedKwh(), decision == null ? "none" : decision.reason());
                });
    }

    private void printCriticalInputSuppliers(int day, GameState state,
                                             java.util.List<com.spaceconquest.engine.industry.IndustrialFacility> facilities,
                                             Map<String, IndustryAccount> accounts) {
        var trackedApplications = java.util.Set.of("machinery_manufacturing", "machine_tool_manufacturing",
                "industrial_rubber_compounding", "sbr_polymerization", "copper_refining", "copper_smelting",
                "copper_flotation", "copper_ore_mining", "copper_scrap_refining");
        var selected = new java.util.LinkedHashMap<String, IndustryBlocker>();
        for (var facility : facilities) {
            if (!trackedApplications.contains(facility.applicationId())) continue;
            var account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            selected.put(facility.id(), new IndustryBlocker(facility, account,
                    state.businessLedger().operatingDecisions().get(facility.id())));
        }
        System.out.printf("  d%d tracked machinery-input chain (%d facilities):%n", day, selected.size());
        selected.values().forEach(item -> printIndustryBlocker(day, state, item));
    }

    private void printHouseholdDemandCheckpoint(int day, GameState state, String home) {
        var households = state.householdAccounts().stream().filter(item -> home.equals(item.bodyId())
                && item.headcount() > 0).toList();
        var strata = new java.util.TreeMap<String, long[]>();
        for (var household : households) {
            long[] row = strata.computeIfAbsent(household.incomeStratum(), ignored -> new long[7]);
            row[0] += household.headcount();
            row[1] += household.employment().industryWorkers();
            row[2] += Math.round(household.wageIncomeCredits());
            row[3] += Math.round(household.marketSpendingCredits());
            row[4] += Math.round(household.serviceSpendingCredits());
            row[5] += Math.round(household.savingsCredits());
            row[6] += Math.round(household.welfareIncomeCredits());
        }
        var hub = state.commercialHubs().stream().filter(item -> home.equals(item.entityId())).findFirst().orElse(null);
        var foodMaterials = java.util.List.of("food_matrix", "fine_food", "exclusive_food", "animal_source_food",
                "consumer_goods");
        String orders = foodMaterials.stream().map(material -> {
            var order = hub == null ? null : hub.activeOrders().get(material);
            return material + "=" + Math.round(order == null ? 0 : order.supplyKg()) + "/"
                    + Math.round(order == null ? 0 : order.demandKg()) + "@"
                    + String.format(java.util.Locale.ROOT, "%.2f", order == null ? 0 : order.pricePerKg());
        }).toList().toString();
        System.out.printf("Household checkpoint d%d by income stratum [population,industry jobs,wages,goods," 
                        + "services,savings,welfare]=%s food/goods orders=%s%n",
                day, strata.entrySet().stream().map(entry -> entry.getKey() + ":"
                        + java.util.Arrays.toString(entry.getValue())).toList(), orders);
        if (day == 1 || day == 60 || day == 120) printHouseholdProfessions(day, households);
    }

    private void printServiceCheckpoint(int day, GameState state, String home) {
        var record = state.businessLedger().serviceDeliveryRecord(home);
        var policy = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load();
        double householdDirect = state.householdAccounts().stream().filter(account -> home.equals(account.bodyId()))
                .mapToDouble(account -> Math.max(0, account.serviceSpendingCredits()
                        - account.transportSpendingCredits())).sum();
        System.out.printf("  d%d service cash households/public/factories %.0f/%.0f/%.0f actual household %.0f "
                        + "public/factory support %,d/%,d workers payroll %.0f%n",
                day, record.householdReceiptsCredits(), record.publicReceiptsCredits(),
                record.factoryReceiptsCredits(), householdDirect,
                Math.round(record.publicReceiptsCredits()), Math.round(record.factoryReceiptsCredits()),
                record.payrollCredits());
        for (var entry : policy.categories().entrySet()) {
            String category = entry.getKey();
            String profession = entry.getValue().workerProfessionId();
            long workers = state.householdAccounts().stream().filter(account -> home.equals(account.bodyId())
                            && profession.equals(account.professionId()))
                    .mapToLong(account -> account.employment().serviceWorkers()).sum();
            double stratumHouseholdNeed = state.householdAccounts().stream()
                    .filter(account -> home.equals(account.bodyId()))
                    .mapToDouble(account -> policy.categories().get(category).residentUnits(
                            account.headcount(), account.incomeStratum())).sum();
            var result = record.categoryResults().get(category);
            var receipt = record.categoryReceipts().get(category);
            System.out.printf("    %s workers %,d need %.0f delivered %.0f householdNeed %.0f receipts H/P/F %.0f/%.0f/%.0f%n",
                    category, workers, result == null ? 0 : result.requiredUnits(),
                    result == null ? 0 : result.deliveredUnits(), stratumHouseholdNeed,
                    receipt == null ? 0 : receipt.householdCredits(),
                    receipt == null ? 0 : receipt.publicCredits(),
                    receipt == null ? 0 : receipt.factoryCredits());
        }
    }

    private void printHouseholdProfessions(int day, java.util.List<com.spaceconquest.engine.economy.HouseholdAccount> households) {
        var professions = new java.util.TreeMap<String, long[]>();
        for (var household : households) {
            String key = household.professionId() + "/" + household.incomeStratum();
            long[] row = professions.computeIfAbsent(key, ignored -> new long[6]);
            row[0] += household.headcount();
            row[1] += household.employment().employedWorkers();
            row[2] += Math.round(household.wageIncomeCredits());
            row[3] += Math.round(household.selfEmploymentIncomeCredits());
            row[4] += Math.round(household.incomeStatus().observedThirtyDayIncomeRunRateCredits()
                    * household.headcount());
            row[5] += Math.round(household.savingsCredits());
        }
        System.out.printf("Household professions d%d [profession/stratum:population,employed,wages,self-income,"
                        + "monthly per capita income,savings]=%s%n", day, professions.entrySet().stream()
                .filter(entry -> entry.getValue()[0] >= 10_000_000)
                .map(entry -> entry.getKey() + ":" + java.util.Arrays.toString(entry.getValue())
                        + " avgMonthly=" + (entry.getValue()[0] == 0 ? 0
                        : entry.getValue()[4] / entry.getValue()[0])
                        + " avgSavings=" + (entry.getValue()[0] == 0 ? 0
                        : entry.getValue()[5] / entry.getValue()[0])).toList());
    }

    private void printLargestIndustryBlockers(int day, GameState state,
                                               java.util.List<com.spaceconquest.engine.industry.IndustrialFacility> facilities,
                                               Map<String, IndustryAccount> accounts) {
        facilities.stream().filter(item -> item.allocatedWorkers() > 0)
                .map(item -> new IndustryBlocker(item, accounts.getOrDefault(item.id(),
                        IndustryAccount.empty(item.id())), state.businessLedger().operatingDecisions().get(item.id())))
                .filter(item -> item.account().paidWorkers() < item.facility().allocatedWorkers()
                        || item.account().producedKg().values().stream().mapToDouble(Double::doubleValue).sum() <= 0)
                .sorted(java.util.Comparator.comparingLong((IndustryBlocker item) ->
                        item.facility().allocatedWorkers() - item.account().paidWorkers()).reversed()
                        .thenComparing(item -> item.facility().applicationId()))
                .limit(day == 120 ? 25 : 8).forEach(item -> printIndustryBlocker(day, state, item));
    }

    private void printIndustryBlocker(int day, GameState state, IndustryBlocker item) {
        var facility = item.facility();
        var account = item.account();
        var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog
                .planForFacility(state, facility, account.inputStockKg()).recipe();
        String inputs = recipe == null ? "n/a" : recipe.inputsKg().keySet().stream().sorted().map(material -> {
            var order = hub == null ? null : hub.activeOrders().get(material);
            return material + "=" + Math.round(order == null ? 0 : order.supplyKg()) + "/"
                    + Math.round(order == null ? 0 : order.demandKg()) + "@"
                    + String.format(java.util.Locale.ROOT, "%.2f", order == null ? 0 : order.pricePerKg())
                    + " held=" + Math.round(account.inputStockKg().getOrDefault(material, 0.0));
        }).toList().toString();
        String outputs = recipe == null ? "n/a" : recipe.outputsKg().keySet().stream().sorted().map(material -> {
            var order = hub == null ? null : hub.activeOrders().get(material);
            return material + "=" + Math.round(order == null ? 0 : order.supplyKg()) + "/"
                    + Math.round(order == null ? 0 : order.demandKg()) + "@"
                    + String.format(java.util.Locale.ROOT, "%.2f", order == null ? 0 : order.pricePerKg());
        }).toList().toString();
        double expected = item.decision() == null ? 0 : item.decision().expectedReceipts();
        double required = item.decision() == null ? 0 : item.decision().requiredReceipts();
        double ownerCash = com.spaceconquest.engine.market.FacilitySupplyPricing.cash(state, facility);
        double marketCash = hub == null ? 0 : state.marketAccounts().stream()
                .filter(marketAccount -> hub.id().equals(marketAccount.hubId()))
                .mapToDouble(com.spaceconquest.engine.economy.MarketAccount::unsettledSalesCredits)
                .findFirst().orElse(0);
        System.out.printf("  d%d %s owner=%s ownership=%s owner cash=%.0f market cash=%.0f jobs=%d/%d output=%s sold=%s "
                        + "account cash=%.0f daily result=%.0f decision=%s receipts=%.0f/%.0f "
                        + "constraints=%s inputs=%s outputs=%s%n",
                day, facility.applicationId(), facility.ownerEntityId(), facility.ownershipType(), ownerCash, marketCash,
                account.paidWorkers(), facility.allocatedWorkers(), roundedMap(account.producedKg()),
                roundedMap(account.soldKg()), account.operatingCashCredits(),
                account.realizedResultCredits(), item.decision() == null ? "missing" : item.decision().reason(),
                expected, required,
                item.decision() == null ? "[]" : item.decision().constraints(), inputs, outputs);
    }

    private String roundedMap(Map<String, Double> values) {
        return values.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + Math.round(entry.getValue())).toList().toString();
    }

    private record IndustryBlocker(com.spaceconquest.engine.industry.IndustrialFacility facility,
                                   IndustryAccount account,
                                   com.spaceconquest.engine.economy.BusinessOperatingPlan.Decision decision) {}

    private record IndustrialFacilityRef(String bodyId, String applicationId) {}
}

package com.spaceconquest.engine;

import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.BusinessOperatingPlan;
import com.spaceconquest.engine.economy.ProductionConstraints;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.ProcessInput;
import com.spaceconquest.engine.industry.ProductionWork;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmploymentSectorCheckpointAuditTest {
    private static final Set<Integer> CHECKPOINTS = Set.of(1, 20, 40, 60);

    @Test
    void diagnosesFactoryOrdersAndContractPacingAtDayTwenty() {
        SpaceConquestEngine engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L);
        String home = engine.getGameState().solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id();
        printSupplierCashTrace(0, engine.getGameState(), home);
        for (int day = 1; day <= 20; day++) {
            engine.stepTurn();
            printSupplierCashTrace(day, engine.getGameState(), home);
            if (CHECKPOINTS.contains(day)) printSteelScrapFlowAudit(day, engine.getGameState(), home);
            if (day == 4) printSupplierPriceSignal(day, engine.getGameState(), home, "sbr_polymerization");
        }
        GameState state = engine.getGameState();
        printArtisanActivities(20, state, home);
        var facilities = state.industrialFacilities().stream().filter(facility -> home.equals(facility.planetId())
                && Set.of("industrial_soil_cultivation", "managed_pasture_forage", "livestock_food_production",
                "food_processing", "fine_food_preparation", "exclusive_food_preparation", "consumer_goods_mfg", "consumer_goods_refurbishment",
                "consumer_goods_scrap_sorting").contains(facility.applicationId())).toList();
        for (var facility : facilities) {
            var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
            var account = state.industryAccounts().stream().filter(value -> facility.id().equals(value.facilityId()))
                    .findFirst().orElse(IndustryAccount.empty(facility.id()));
            var recipe = IndustryRecipeCatalog.planForFacility(state, facility, account.inputStockKg()).recipe();
            var contracts = state.businessLedger().contracts().stream().filter(contract -> contract.openAt(state.turn())
                    && facility.id().equals(contract.facilityId())).map(contract -> contract.materialId() + ":"
                    + Math.round(contract.remainingKg()) + "kg/" + (contract.deadlineTurn() - state.turn() + 1) + "d").toList();
            var inputs = recipe == null ? Map.<String, Double>of() : recipe.requiredInputsKg();
            var inputState = new java.util.TreeMap<String, String>();
            inputs.forEach((material, kg) -> {
                com.spaceconquest.engine.MarketOrder order = hub == null ? null : hub.activeOrders().get(material);
                inputState.put(material, "market=" + Math.round(order == null ? 0 : order.supplyKg())
                        + ",buffer=" + Math.round(account.inputStockKg().getOrDefault(material, 0.0))
                        + ",batch=" + Math.round(kg));
            });
            var outputState = new java.util.TreeMap<String, String>();
            if (recipe != null) recipe.primaryOutputMaterials().forEach(material -> {
                com.spaceconquest.engine.MarketOrder order = hub == null ? null : hub.activeOrders().get(material);
                outputState.put(material, "stock=" + Math.round(order == null ? 0 : order.supplyKg())
                        + ",demand=" + Math.round(order == null ? 0 : order.demandKg())
                        + ",contractNeed=" + Math.round(com.spaceconquest.engine.industry.FactoryStaffing
                        .replenishmentKg(state, facility, recipe, hub, material, null)));
            });
            double facilityCash = account.operatingCashCredits();
            double empireCash = state.empires().stream().filter(value -> facility.ownerEntityId().equals(value.id()))
                    .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).sum();
            double corporateCash = state.corporations().stream().filter(value -> facility.ownerEntityId().equals(value.id()))
                    .mapToDouble(com.spaceconquest.engine.Corporation::liquidCapitalReserves).sum();
            double municipalCash = state.planetaryBalanceSheets().stream().filter(value -> home.equals(value.planetId()))
                    .mapToDouble(com.spaceconquest.engine.economy.PlanetaryBalanceSheet::uncollectedLocalCredits).sum();
            System.out.println("Factory input audit day 20 " + facility.applicationId() + " owner="
                    + facility.ownerEntityId() + "/" + facility.ownershipType() + " cash(facility/empire/corp/municipal)="
                    + Math.round(facilityCash) + "/" + Math.round(empireCash) + "/" + Math.round(corporateCash)
                    + "/" + Math.round(municipalCash) + " hub="
                    + (hub == null ? "none" : hub.id()) + " workers=" + account.paidWorkers() + "/"
                    + facility.allocatedWorkers() + " inputs=" + inputState + " outputs=" + outputState
                    + " contracts=" + contracts + " decision=" + state.businessLedger().operatingDecisions().get(facility.id()));
        }
        var byBody = state.commercialHubs().stream().filter(hub -> home.equals(hub.entityId()))
                .map(hub -> hub.id() + " orders=" + hub.activeOrders().size() + " cash=" + state.marketAccounts().stream()
                        .filter(account -> hub.id().equals(account.hubId())).mapToDouble(a -> a.unsettledSalesCredits()).sum())
                .toList();
        System.out.println("Local market topology day 20: " + byBody);
        printFacilityAudit(20, state, home);
        printPowerAudit(20, state, home);
        printFactoryOrderDiagnostics(20, state, home);
        printMaterialVsSalesUnitCosts(state, home);
        printRecoveryQuoteDiagnostics(state, home);
        printFundedSupplierPriceProbe(state, home);
        printPublicFundingProbe(state, home, "limestone_quarrying");
        printPublicFundingProbe(state, home, "sbr_polymerization");
        printPublicFundingProbe(state, home, "spodumene_acid_leaching");
        printPublicFundingProbe(state, home, "nickel_sulfate_refining");
        printPublicFundingProbe(state, home, "polypropylene_polymerization");
        var forecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
        for (var facility : facilities.stream().filter(value -> Set.of("fine_food_preparation",
                "exclusive_food_preparation", "livestock_food_production").contains(value.applicationId())).toList()) {
            var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
            var account = state.industryAccounts().stream().filter(value -> facility.id().equals(value.facilityId()))
                    .findFirst().orElse(IndustryAccount.empty(facility.id()));
            var municipal = state.planetaryBalanceSheets().stream().filter(value -> home.equals(value.planetId()))
                    .findFirst().orElse(null);
            var offers = hub == null ? java.util.List.<com.spaceconquest.engine.market.SupplyOffer>of()
                    : com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, hub,
                    forecast.tariffs().getOrDefault(hub.entityId(), .02), forecast.productionEnergyKwh(), facility.id());
            String outputMaterial = switch (facility.applicationId()) {
                case "fine_food_preparation" -> "fine_food";
                case "exclusive_food_preparation" -> "exclusive_food";
                default -> "animal_source_food";
            };
            var order = hub == null ? null : hub.activeOrders().get(outputMaterial);
            var readiness = com.spaceconquest.engine.industry.FacilityOperatingReadiness.inspect(
                    state, facility.ownerEntityId(), facility.id());
            System.out.println("Food line financial day 20 " + facility.applicationId()
                    + " cash=" + Math.round(account.operatingCashCredits())
                    + " flows=sales:" + Math.round(account.salesCredits()) + ",inputs:"
                    + Math.round(account.inputCostsCredits()) + ",wages:" + Math.round(account.wageCostsCredits())
                    + ",power:" + Math.round(account.powerCostsCredits())
                    + " marketPrice=" + Math.round(order == null ? 0 : order.pricePerKg() * 100) / 100.0
                    + " marketStock/demand=" + Math.round(order == null ? 0 : order.supplyKg()) + "/"
                    + Math.round(order == null ? 0 : order.demandKg())
                    + " produced/sold=" + account.producedKg().getOrDefault(outputMaterial, 0.0) + "/"
                    + account.soldKg().getOrDefault(outputMaterial, 0.0)
                    + " decision=" + state.businessLedger().operatingDecisions().get(facility.id())
                    + " readiness=" + readiness + " municipalCash/debt="
                    + Math.round(municipal == null ? 0 : municipal.uncollectedLocalCredits()) + "/"
                    + Math.round(municipal == null ? 0 : municipal.outstandingDebtCredits())
                    + " offers=" + offers);
        }
    }

    private void printSteelScrapFlowAudit(int day, GameState state, String home) {
        var households = state.householdAccounts().stream().filter(account -> home.equals(account.bodyId())).toList();
        double retiredGoodsKg = households.stream().mapToDouble(account -> account.durables().retiredKg()
                .entrySet().stream().filter(entry -> entry.getKey().contains("goods")
                        || entry.getKey().contains("vehicle")).mapToDouble(Map.Entry::getValue).sum()).sum();
        double householdScrapBufferKg = households.stream().mapToDouble(account ->
                account.durables().collected().massKg("steel_scrap")).sum();
        double publicRecoveredScrapKg = state.planetaryBalanceSheets().stream()
                .filter(sheet -> home.equals(sheet.planetId()))
                .mapToDouble(sheet -> sheet.municipalMaterials().recoveredKg().getOrDefault("steel_scrap", 0.0)).sum();
        var accounts = state.industryAccounts().stream().collect(java.util.stream.Collectors.toMap(
                IndustryAccount::facilityId, account -> account, (left, right) -> left));
        var scrapProducers = new java.util.TreeMap<String, Double>();
        double bofCrudeKg = 0, eafCrudeKg = 0;
        double installedSteelReplacementKg = 0, coveredSteelScrapRecoveryKg = 0;
        for (var facility : state.industrialFacilities()) {
            if (!home.equals(facility.planetId())) continue;
            var account = accounts.get(facility.id());
            if (account == null) continue;
            var maintenance = com.spaceconquest.engine.industry.FacilityMaintenancePolicy
                    .dailyMaterialRequirements(state, facility);
            double steelReplacementKg = maintenance.getOrDefault("steel", 0.0);
            installedSteelReplacementKg += steelReplacementKg;
            var installation = com.spaceconquest.engine.industry.DevelopedFactory.installation(facility);
            if (installation != null) coveredSteelScrapRecoveryKg += steelReplacementKg
                    * installation.constructionRecoveryOutputsKgPerInputKg().getOrDefault("steel", Map.of())
                    .getOrDefault("steel_scrap", 0.0) * account.maintenanceCoverageFraction();
            double scrapKg = account.producedKg().getOrDefault("steel_scrap", 0.0);
            if (scrapKg > 0) scrapProducers.merge(facility.applicationId(), scrapKg, Double::sum);
            double crudeKg = account.producedKg().getOrDefault("crude_steel", 0.0);
            if (facility.applicationId().equals("alloy_steel")) bofCrudeKg += crudeKg;
            if (facility.applicationId().equals("electric_arc_steelmaking")) eafCrudeKg += crudeKg;
        }
        var scrapMarket = state.commercialHubs().stream().filter(hub -> home.equals(hub.entityId()))
                .map(hub -> hub.id() + ":" + Math.round(hub.activeOrders().getOrDefault("steel_scrap",
                        new com.spaceconquest.engine.MarketOrder("steel_scrap", 0, 0, 0, 0)).supplyKg())
                        + "/" + Math.round(hub.activeOrders().getOrDefault("steel_scrap",
                        new com.spaceconquest.engine.MarketOrder("steel_scrap", 0, 0, 0, 0)).demandKg()))
                .toList();
        System.out.println("Steel scrap flow day " + day + " retiredGoodsKg=" + Math.round(retiredGoodsKg)
                + " householdScrapBufferKg=" + Math.round(householdScrapBufferKg)
                + " publicRecoveredScrapKg=" + Math.round(publicRecoveredScrapKg)
                + " scrapProducedByLine=" + scrapProducers + " industrialSteelReplacement/recoverableKg="
                + Math.round(installedSteelReplacementKg) + "/" + Math.round(coveredSteelScrapRecoveryKg)
                + " crudeSteel(Bof/Eaf)="
                + Math.round(bofCrudeKg) + "/" + Math.round(eafCrudeKg) + " market(supply/demand)=" + scrapMarket);
    }

    private void printSupplierCashTrace(int day, GameState state, String home) {
        var selected = Set.of("sbr_polymerization", "spodumene_acid_leaching", "nickel_sulfate_refining",
                "polypropylene_polymerization", "petrochemical_steam_cracking", "pyro_iron_smelting",
                "pig_iron_refining", "alloy_steel", "electric_arc_steelmaking", "steel_casting_rolling",
                "limestone_quarrying", "machinery_manufacturing", "aluminum_refining",
                "solar_panel_manufacturing");
        for (var facility : state.industrialFacilities().stream().filter(value -> home.equals(value.planetId())
                && selected.contains(value.applicationId())).toList()) {
            var account = state.industryAccounts().stream().filter(value -> facility.id().equals(value.facilityId()))
                    .findFirst().orElse(IndustryAccount.empty(facility.id()));
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            var hubId = state.facilityMarketHubIds().get(facility.id());
            var hub = state.commercialHubs().stream().filter(value -> value.id().equals(hubId)).findFirst().orElse(null);
            var recipe = IndustryRecipeCatalog.planForFacility(state, facility, account.inputStockKg()).recipe();
            var quoteMaterials = new java.util.TreeSet<String>();
            if (recipe != null) {
                quoteMaterials.addAll(recipe.inputsKg().keySet());
                quoteMaterials.addAll(recipe.outputsKg().keySet());
            }
            String spot = quoteMaterials.stream().map(id -> {
                var order = hub == null ? null : hub.activeOrders().get(id);
                return id + "=" + (order == null ? "none" : String.format(java.util.Locale.ROOT,
                        "%.2f:%.0f/%.0f", order.pricePerKg(), order.supplyKg(), order.demandKg()));
            }).toList().toString();
            System.out.printf("Supplier cash trace day %d %s owner=%s/%s cash=%.0f sales=%.0f sold=%s inputs=%.0f inputStock=%s produced=%s wages=%.0f power=%.0f maintenance=%.0f result=%.0f workers=%d/%d spot=%s decision=%s%n",
                    day, facility.applicationId(), facility.ownershipType(), facility.ownerEntityId(),
                    account.operatingCashCredits(), account.salesCredits(), account.soldKg(),
                    account.inputCostsCredits(), account.inputStockKg(), account.producedKg(),
                    account.wageCostsCredits(), account.powerCostsCredits(), account.maintenanceCostsCredits(),
                    account.realizedResultCredits(), account.paidWorkers(), facility.allocatedWorkers(),
                    spot, decision == null ? "none" : decision.reason() + " [expected="
                            + Math.round(decision.expectedReceipts()) + ", required="
                            + Math.round(decision.requiredReceipts()) + "]");
            if (facility.applicationId().equals("polypropylene_polymerization")) {
                var forecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
                var output = hub == null ? null : hub.activeOrders().get("polypropylene");
                var quote = ProductionWork.quote(state, facility, facility.allocatedWorkers());
                var feasible = com.spaceconquest.engine.industry.FactoryStaffing.forAvailableWork(state, facility,
                        forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0));
                double replenishmentBatches = hub == null || recipe == null ? 0
                        : com.spaceconquest.engine.industry.FactoryStaffing.replenishmentBatches(
                        state, facility, recipe, hub);
                var propylene = hub == null ? null : hub.activeOrders().get("propylene");
                var grid = state.powerGrids().stream().filter(value -> home.equals(value.entityId())
                        || value.entityId().equals(facility.planetId())).findFirst().orElse(null);
                System.out.printf("PP capacity trace day %d: marketOutput=%.0f/%.0f target=%.0f inputBuffer=%.0f marketInput=%.0f "
                                + "batches requested=%.2f feasibleWorkers=%d/%d energy=%.0f/%.0f replenishmentBatches=%.2f "
                                + "grid=%s constraints=%s%n",
                        day, output == null ? 0 : output.supplyKg(), output == null ? 0 : output.demandKg(),
                        hub == null || output == null ? 0
                                : com.spaceconquest.engine.industry.FactoryStaffing.replenishmentTargetKg(hub, recipe, "polypropylene"),
                        account.inputStockKg().getOrDefault("propylene", 0.0),
                        propylene == null ? 0 : propylene.supplyKg(), quote.batchesPerDay(),
                        feasible.allocatedWorkers(), facility.allocatedWorkers(),
                        forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0), quote.energyKwh(),
                        replenishmentBatches,
                        grid == null ? "none" : Math.round(grid.totalGenerationKw()) + "/"
                                + Math.round(grid.totalDemandKw()) + "/" + Math.round(grid.netBalanceKw())
                                + "/brownout=" + grid.isDeficitBrownoutActive(),
                        com.spaceconquest.engine.economy.ProductionConstraints.inspect(state, facility, forecast));
                var refinery = com.spaceconquest.engine.industry.RefineryProcess.plan(
                        state, facility, account.refineryState());
                System.out.printf("PP residue trace day %d: stored=%.0f/%.0f kg lots=%d maxBatches=%.6f blocker=%s receipt=%s%n",
                        day, account.refineryState().storedKg(), recipe.refineryProcess().storageCapacityKg(facility),
                        account.refineryState().tailings().size(), refinery == null ? 0 : refinery.maximumBatches(),
                        refinery == null ? "no refinery plan" : refinery.blocker(),
                        account.refineryState().latestReceipt());
            }
        }
    }

    @Test
    void comparesEarlyEconomyAcrossSeedsAtDayTwenty() {
        for (long seed : new long[]{20261213L, 20261214L, 20261215L}) {
            SpaceConquestEngine engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT, 10, seed);
            String home = engine.getGameState().solarSystems().getFirst().planets().stream()
                    .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id();
            for (int day = 1; day <= 20; day++) engine.stepTurn();
            GameState state = engine.getGameState();
            Employment employment = snapshot(state, home);
            System.out.printf("Seed %d day 20 employed %d/%d: primary %d, secondary %d, services %d, public %d, unassigned %d%n",
                    seed, employment.employed(), employment.workingAge(), employment.primary(), employment.secondary(),
                    employment.services(), employment.publicJobs(), employment.noAssignedJob());
            print(20, employment);
            printGlobalSectorReference(employment);
            printArtisanActivities(20, state, home);
            printService(20, state, home);
            printFacilityAudit(20, state, home);
            printFactoryOrderDiagnostics(20, state, home);
            printPowerAudit(20, state, home);
            printFiscal(20, state, home);
            printCash("seed " + seed + " day 20", state, home);
        }
    }

    @Test
    void reportsSectorEmploymentAtDaysOneTwentyFortyAndSixty() {
        SpaceConquestEngine engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L);
        String home = engine.getGameState().solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id();
        Map<Integer, Employment> snapshots = new HashMap<>();
        printCash("opening", engine.getGameState(), home);
        for (int day = 1; day <= 60; day++) {
            engine.stepTurn();
            if (CHECKPOINTS.contains(day)) {
                GameState state = engine.getGameState();
                Employment employment = snapshot(state, home);
                snapshots.put(day, employment);
                print(day, employment);
                printGlobalSectorReference(employment);
                printArtisanActivities(day, state, home);
                printService(day, state, home);
                printHouseholdIncome(day, state, home);
                printProfessionIncome(day, state, home);
                printFoodAudit(day, state, home);
                if (day == 1) {
                    double coverage = state.businessLedger().serviceDeliveryRecord(home).coverageRatio();
                    assertTrue(coverage >= 0.7 && coverage <= 0.8,
                            "Day-one service-unit delivery should match the 75% opening target");
                }
                printFacilityAudit(day, state, home);
                printCommercialCashAndDemand(day, state, home);
                printFactoryOrderDiagnostics(day, state, home);
                printPowerAudit(day, state, home);
                printFiscal(day, state, home);
                printCash("day " + day, state, home);
            }
        }
        assertEquals(CHECKPOINTS, snapshots.keySet());
        snapshots.values().forEach(EmploymentSectorCheckpointAuditTest::assertReconciles);
        assertTrue(snapshots.get(1).services() > 0, "Opening service capital must hire staff on day 1");
    }

    private Employment snapshot(GameState state, String home) {
        var households = state.householdAccounts().stream()
                .filter(account -> home.equals(account.bodyId()) && account.headcount() > 0).toList();
        long residents = households.stream().mapToLong(HouseholdAccount::headcount).sum();
        long workingAge = households.stream().mapToLong(account -> account.employment().workingAge()).sum();
        long publicJobs = households.stream().mapToLong(account -> account.employment().publicWorkers()).sum();
        long serviceJobs = households.stream().mapToLong(account -> account.employment().serviceWorkers()).sum();
        long facilityJobs = households.stream().mapToLong(account -> account.employment().industryWorkers()).sum();
        long artisanJobs = households.stream().mapToLong(account -> account.employment().artisanWorkers()).sum();
        long unemployed = households.stream().mapToLong(account -> account.employment().unemployedWorkers()).sum();
        long outsideLaborForce = households.stream().mapToLong(account -> account.employment().outsideLaborForceWorkers()).sum();
        long unpaidDomestic = households.stream().mapToLong(account -> account.employment().unpaidDomesticWorkers()).sum();
        long otherOutsideLaborForce = households.stream().mapToLong(account -> account.employment()
                .otherOutsideLaborForceWorkers()).sum();
        long artisanPrimary = artisanPrimary(households);
        long formalPrimary = formalPrimary(state, home);
        long primary = formalPrimary + artisanPrimary;
        long secondary = facilityJobs - formalPrimary + artisanJobs - artisanPrimary;
        long employed = primary + secondary + publicJobs + serviceJobs;
        long noAssignedJob = workingAge - employed;
        return new Employment(residents, workingAge, primary, secondary, serviceJobs, publicJobs,
                artisanJobs, artisanPrimary, facilityJobs, formalPrimary, employed, noAssignedJob,
                unemployed, outsideLaborForce, unpaidDomestic, otherOutsideLaborForce);
    }

    private long artisanPrimary(java.util.List<HouseholdAccount> households) {
        return households.stream().mapToLong(account -> account.employment().artisanActivityWorkers().entrySet().stream()
                .filter(entry -> isPrimaryArtisanActivity(entry.getKey()))
                .mapToLong(Map.Entry::getValue).sum()).sum();
    }

    private boolean isPrimaryArtisanActivity(String activity) {
        return Set.of("farming", "fishing", "hunting", "forestry", "mining").contains(activity);
    }

    private long formalPrimary(GameState state, String home) {
        Map<String, IndustrialFacility> facilities = state.industrialFacilities().stream()
                .filter(facility -> home.equals(facility.planetId()))
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::id, facility -> facility));
        return state.industryAccounts().stream().mapToLong(account -> {
            IndustrialFacility facility = facilities.get(account.facilityId());
            return facility != null && isPrimaryFacility(facility) ? account.paidWorkers() : 0;
        }).sum();
    }

    private boolean isPrimaryFacility(IndustrialFacility facility) {
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        if (recipe == null) return false;
        var work = ProductionWork.definition(facility.applicationId());
        if (work == null || work.populationInitiated()) return false;
        if (recipe.farming() != null || recipe.extractsDeposit()) return true;
        boolean wildHarvest = recipe.inputSources().stream().anyMatch(input ->
                input.source() == ProcessInput.Source.WILD_RESOURCE_STOCK);
        boolean livestock = recipe.outputsKg().containsKey("animal_source_food");
        return wildHarvest || livestock;
    }

    private void printService(int day, GameState state, String home) {
        var service = state.businessLedger().serviceDeliveryRecord(home);
        var categoryCoverage = new java.util.TreeMap<String, String>();
        service.categoryResults().forEach((category, result) -> categoryCoverage.put(category,
                String.format(java.util.Locale.ROOT, "%.0f/%.0f (%.0f%%)", result.deliveredUnits(),
                        result.requiredUnits(), result.coverageRatio() * 100)));
        var categoryWorkers = new java.util.TreeMap<String, Long>();
        var serviceCategories = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load();
        state.householdAccounts().stream().filter(account -> home.equals(account.bodyId()))
                .forEach(account -> {
                    String category = serviceCategories.categoryForProfession(account.professionId());
                    if (category != null) categoryWorkers.merge(category,
                            (long) account.employment().serviceWorkers(), Long::sum);
                });
        double receipts = service.householdReceiptsCredits() + service.publicReceiptsCredits()
                + service.factoryReceiptsCredits();
        double serviceCosts = service.payrollCredits() + service.consumerGoodsInputCredits();
        double transportReceipts = service.privateTransportReceiptsCredits()
                + service.publicTransportReceiptsCredits();
        double transportCosts = service.transportFuelInputCredits();
        double serviceReceipts = Math.max(0, receipts - service.privateTransportReceiptsCredits());
        double serviceNet = serviceReceipts - serviceCosts;
        double transportNet = transportReceipts - transportCosts;
        double categorizedHousehold = service.categoryReceipts().values().stream()
                .mapToDouble(com.spaceconquest.engine.economy.ServiceCategoryReceipt::householdCredits).sum();
        double categorizedPublic = service.categoryReceipts().values().stream()
                .mapToDouble(com.spaceconquest.engine.economy.ServiceCategoryReceipt::publicCredits).sum();
        double categorizedFactory = service.categoryReceipts().values().stream()
                .mapToDouble(com.spaceconquest.engine.economy.ServiceCategoryReceipt::factoryCredits).sum();
        double deliveredValue = service.categoryResults().entrySet().stream().mapToDouble(entry -> {
            var category = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load()
                    .categories().get(entry.getKey());
            return category == null ? 0 : entry.getValue().deliveredUnits() * category.dailyUnitCostCredits();
        }).sum();
        System.out.printf("Service day %d: workers %d, required %.0f, baseline %.0f, delivered %.0f, "
                        + "category workers %s, category coverage %s, direct receipts household/public/factory %.0f/%.0f/%.0f, "
                        + "costs payroll/consumer-goods/transport-energy "
                        + "%.0f/%.0f/%.0f, service receipts/net %.0f/%.0f, "
                        + "transport receipts/cost/net %.0f/%.0f/%.0f, combined net %.0f, "
                        + "cumulative transport receipts private/public %.0f/%.0f, categorized receipts H/P/F %.0f/%.0f/%.0f, "
                        + "delivered service value %.0f, "
                        + "settled turn %d, service-unit coverage %.0f%%, satisfaction coverage %.0f%%%n",
                day, service.paidWorkers(), service.requiredServiceUnits(), service.baselineServiceUnits(),
                service.deliveredServiceUnits(), categoryWorkers, categoryCoverage, service.householdReceiptsCredits(),
                service.publicReceiptsCredits(), service.factoryReceiptsCredits(), service.payrollCredits(),
                service.consumerGoodsInputCredits(), transportCosts, serviceReceipts, serviceNet,
                transportReceipts, transportCosts, transportNet, serviceNet + transportNet,
                service.privateTransportReceiptsCredits(), service.publicTransportReceiptsCredits(),
                categorizedHousehold, categorizedPublic, categorizedFactory, deliveredValue,
                service.lastSettledTurn(), 100 * service.coverageRatio(),
                100 * state.businessLedger().serviceCoverageRatio(home));
        printHouseholdServiceAffordability(state, home, serviceCategories);
    }

    private void printHouseholdServiceAffordability(GameState state, String home,
            com.spaceconquest.engine.economy.ServiceCategoryPolicy categories) {
        String systemId = state.solarSystems().stream()
                .filter(system -> system.planets().stream().anyMatch(planet -> home.equals(planet.id())))
                .map(com.spaceconquest.engine.SolarSystem::id).findFirst().orElse("");
        var economy = state.systemEconomies().stream().filter(value -> systemId.equals(value.systemId()))
                .findFirst().orElse(null);
        double householdShare = economy == null
                ? com.spaceconquest.engine.economy.ServiceSectorPolicy.load().householdServiceRequirementShare()
                : economy.householdServiceRequirementShare();
        var byStratum = new java.util.TreeMap<String, double[]>();
        state.householdAccounts().stream().filter(account -> home.equals(account.bodyId()))
                .forEach(account -> {
                    double[] amounts = byStratum.computeIfAbsent(account.incomeStratum(), ignored -> new double[3]);
                    amounts[0] += account.headcount();
                    amounts[1] += categories.residentRequirementCredits(account.headcount(), account.incomeStratum())
                            * householdShare;
                    amounts[2] += Math.max(0, account.serviceSpendingCredits()
                            - account.transportSpendingCredits());
                });
        var summary = new java.util.TreeMap<String, String>();
        byStratum.forEach((stratum, amounts) -> summary.put(stratum, String.format(java.util.Locale.ROOT,
                "people=%.2fB, expected=%.2fB, paid=%.2fB, coverage=%.0f%%", amounts[0] / 1e9,
                amounts[1] / 1e9, amounts[2] / 1e9,
                amounts[1] <= 0 ? 100 : 100 * amounts[2] / amounts[1])));
        System.out.println("Household service affordability: " + summary);
    }


    private void printHouseholdIncome(int day, GameState state, String home) {
        Map<String, double[]> byStratum = new java.util.TreeMap<>();
        for (HouseholdAccount account : state.householdAccounts()) {
            if (!home.equals(account.bodyId())) continue;
            double[] totals = byStratum.computeIfAbsent(account.incomeStratum(), ignored -> new double[3]);
            totals[0] += account.headcount();
            totals[1] += account.incomeStatus().observedThirtyDayIncomeRunRateCredits() * account.headcount();
            totals[2] += account.savingsCredits();
        }
        var summaries = new java.util.TreeMap<String, String>();
        byStratum.forEach((stratum, totals) -> summaries.put(stratum, String.format(
                "people=%.3fB, avg-30d-income=%.1f credits/resident/month, savings=%.2fT",
                totals[0] / 1e9, totals[0] == 0 ? 0 : totals[1] / totals[0], totals[2] / 1e12)));
        System.out.println("Household income day " + day + " (30-day run rate; classification thresholds in credits/resident/month): "
                + summaries);
    }

    private void printProfessionIncome(int day, GameState state, String home) {
        Map<String, double[]> byProfession = new java.util.TreeMap<>();
        for (HouseholdAccount account : state.householdAccounts()) {
            if (!home.equals(account.bodyId())) continue;
            double[] totals = byProfession.computeIfAbsent(account.professionId(), ignored -> new double[9]);
            totals[0] += account.headcount();
            totals[1] += account.employment().workingAge();
            totals[2] += account.employment().publicWorkers() + account.employment().industryWorkers()
                    + account.employment().serviceWorkers() + account.employment().artisanWorkers();
            totals[3] += account.wageIncomeCredits();
            totals[4] += account.welfareIncomeCredits();
            totals[5] += account.incomeTaxPaidCredits();
            totals[6] += account.marketSpendingCredits();
            totals[7] += account.serviceSpendingCredits();
            totals[8] += account.savingsCredits();
        }
        var summaries = byProfession.entrySet().stream()
                .sorted((left, right) -> Double.compare(right.getValue()[2], left.getValue()[2]))
                .map(entry -> {
                    double[] values = entry.getValue();
                    return entry.getKey() + String.format(
                            " people=%.2fB, workers=%.2fB/%.2fB working-age, wage=%.2fB/day, "
                                    + "welfare=%.2fB, tax=%.2fB, goods=%.2fB, services=%.2fB, savings=%.2fT",
                            values[0] / 1e9, values[2] / 1e9, values[1] / 1e9, values[3] / 1e9,
                            values[4] / 1e9, values[5] / 1e9, values[6] / 1e9, values[7] / 1e9,
                            values[8] / 1e12);
                }).toList();
        System.out.println("Household profession income/spending day " + day + " (daily flows, grouped by profession): "
                + summaries);
    }

    private void printArtisanActivities(int day, GameState state, String home) {
        Map<String, Long> activityWorkers = new java.util.TreeMap<>();
        state.householdAccounts().stream().filter(account -> home.equals(account.bodyId()))
                .forEach(account -> account.employment().artisanActivityWorkers().forEach(
                        (activity, workers) -> activityWorkers.merge(activity, workers, Long::sum)));
        long artisanWorkers = state.householdAccounts().stream().filter(account -> home.equals(account.bodyId()))
                .mapToLong(account -> account.employment().artisanWorkers()).sum();
        var farming = com.spaceconquest.engine.economy.ArtisanFarmingPolicy.load();
        double suitableLand = farming.suitableLandHectares(state, home);
        double marginalLand = farming.marginalLandHectares(state, home);
        double industrialLand = farming.industrialLandHectares(state, home);
        double artisanLand = farming.artisanLandCapacity(state, home);
        Map<String, Double> industrialLandByApplication = new java.util.TreeMap<>();
        state.industrialFacilities().stream().filter(facility -> home.equals(facility.planetId()))
                .forEach(facility -> {
                    var recipe = IndustryRecipeCatalog.find(facility.applicationId());
                    if (recipe != null && recipe.farming() != null)
                        industrialLandByApplication.merge(facility.applicationId(),
                                recipe.farming().reservedHectares(state, facility), Double::sum);
                });
        System.out.println("Artisan self-employment day " + day + ": workers=" + artisanWorkers
                + ", activity assignments=" + activityWorkers
                + ", disjoint land hectares industrial-suitable/industrial-reserved/artisan-marginal/artisan-available="
                + Math.round(suitableLand) + "/" + Math.round(industrialLand) + "/" + Math.round(marginalLand)
                + "/" + Math.round(artisanLand)
                + ", industrial land by application=" + industrialLandByApplication.entrySet().stream()
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
                        entry -> Math.round(entry.getValue()), (left, right) -> left, java.util.TreeMap::new))
                + "; unpaid family work is not separately assigned; domestic non-paid workers are estimated for classification");
    }

    private void printFoodAudit(int day, GameState state, String home) {
        var hub = state.commercialHubs().stream().filter(value -> home.equals(value.entityId())).findFirst().orElse(null);
        if (hub == null) return;
        printHouseholdFoodNeeds(day, state, home);
        var materials = hub.activeOrders().keySet().stream().filter(this::isFoodMaterial).sorted().toList();
        for (String material : materials) printFoodMaterial(day, state, home, hub, material);
        double unmet = state.householdAccounts().stream().filter(account -> home.equals(account.bodyId()))
                .mapToDouble(account -> account.unmetBasicKg().entrySet().stream()
                        .filter(entry -> isFoodMaterial(entry.getKey())).mapToDouble(Map.Entry::getValue).sum()).sum();
        double pantry = state.householdAccounts().stream().filter(account -> home.equals(account.bodyId()))
                .mapToDouble(account -> account.foodPantry().stockKg().entrySet().stream()
                        .filter(entry -> isFoodMaterial(entry.getKey())).mapToDouble(Map.Entry::getValue).sum()).sum();
        System.out.printf("Food household day %d: unmet %.0f kg, stored pantry %.0f kg%n", day, unmet, pantry);
    }


    private void printHouseholdFoodNeeds(int day, GameState state, String home) {
        var policy = com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load();
        var physiology = Map.of(policy.qualityFoodEligibilityMaterial(), 1.0);
        var populationByStratum = new java.util.TreeMap<String, Long>();
        var needKgByMaterial = new java.util.TreeMap<String, Double>();
        long people = 0;
        double calories = 0;
        for (var account : state.householdAccounts()) {
            if (!home.equals(account.bodyId())) continue;
            long count = account.headcount();
            people += count;
            String stratum = account.incomeStratum();
            populationByStratum.merge(stratum, count, Long::sum);
            var preference = policy.preferenceForStratum(stratum);
            calories += preference.dailyEnergyKcal() * count;
            double staple = Math.max(0, policy.subsistenceFood().requiredKg(count)
                    - policy.expectedStapleDemandOffsetForStratum(stratum, count, physiology));
            needKgByMaterial.merge(policy.subsistenceFood().materialId(), staple, Double::sum);
            needKgByMaterial.merge(policy.basicFood().materialId(),
                    policy.foodKgForStratum(false, stratum, count, physiology), Double::sum);
            needKgByMaterial.merge(policy.luxuryFood().materialId(),
                    policy.foodKgForStratum(true, stratum, count, physiology)
                            + policy.extraExclusiveFoodKgForStratum(stratum, count, physiology), Double::sum);
            needKgByMaterial.merge(policy.animalSourceFood().materialId(),
                    policy.animalSourceKgForStratum(stratum, count, physiology), Double::sum);
        }
        System.out.printf("Household food target day %d: residents %d, strata %s, energy %.0f kcal/day, "
                        + "modeled net food requirements %s kg/day%n",
                day, people, populationByStratum, calories, needKgByMaterial);
    }

    private void printFoodMaterial(int day, GameState state, String home,
                                   com.spaceconquest.engine.CommercialHub hub, String material) {
        var order = hub.activeOrders().get(material);
        double produced = 0;
        double sold = 0;
        for (var account : state.industryAccounts()) {
            boolean local = state.industrialFacilities().stream().anyMatch(facility -> home.equals(facility.planetId())
                    && facility.id().equals(account.facilityId()));
            if (!local) continue;
            produced += account.producedKg().getOrDefault(material, 0.0);
            sold += account.soldKg().getOrDefault(material, 0.0);
        }
        System.out.printf("Food market day %d %s: stock %.0f kg, demand %.0f kg, price %.2f, "
                        + "facility output %.0f kg, sold %.0f kg%n",
                day, material, order.supplyKg(), order.demandKg(), order.pricePerKg(), produced, sold);
    }

    private boolean isFoodMaterial(String material) {
        String id = material.toLowerCase(java.util.Locale.ROOT);
        return id.contains("food") || id.contains("feed") || id.contains("grain") || id.contains("crop")
                || id.contains("forage") || id.contains("meat") || id.contains("milk") || id.contains("egg")
                || id.contains("fish") || id.contains("animal_source");
    }

    private void printFacilityAudit(int day, GameState state, String home) {
        var facilities = state.industrialFacilities().stream()
                .filter(facility -> home.equals(facility.planetId())).toList();
        Map<String, IndustryAccount> accounts = state.industryAccounts().stream()
                .collect(java.util.stream.Collectors.toMap(IndustryAccount::facilityId, account -> account));
        Map<String, Long> reasons = new java.util.TreeMap<>();
        Map<String, Long> constraints = new java.util.TreeMap<>();
        List<String> facilityBlockers = new java.util.ArrayList<>();
        List<String> activeMaterialShortfallFacilities = new java.util.ArrayList<>();
        List<String> inactiveMaterialGapFacilities = new java.util.ArrayList<>();
        Map<String, long[]> staffingByApplication = new java.util.TreeMap<>();
        Map<String, Long> zeroWorkerFacilitiesByApplication = new java.util.TreeMap<>();
        long primaryWorkers = 0, secondaryWorkers = 0, primaryProducing = 0, secondaryProducing = 0;
        long primaryFacilities = 0, secondaryFacilities = 0;
        long primaryAssignedWorkers = 0, secondaryAssignedWorkers = 0;
        long primaryIdleCapacity = 0, secondaryIdleCapacity = 0;
        double primaryCash = 0, secondaryCash = 0, primarySales = 0, secondarySales = 0;
        double primaryInputCost = 0, secondaryInputCost = 0;
        long allFacilityWorkers = 0;
        for (IndustrialFacility facility : facilities) {
            boolean primary = isPrimaryFacility(facility);
            if (primary) primaryFacilities++; else secondaryFacilities++;
            IndustryAccount account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            allFacilityWorkers += account.paidWorkers();
            long assigned = facility.allocatedWorkers();
            long idleCapacity = Math.max(0, assigned - account.paidWorkers());
            long[] applicationStaffing = staffingByApplication.computeIfAbsent(
                    facility.applicationId(), ignored -> new long[2]);
            applicationStaffing[0] += assigned;
            applicationStaffing[1] += account.paidWorkers();
            if (account.paidWorkers() == 0)
                zeroWorkerFacilitiesByApplication.merge(facility.applicationId(), 1L, Long::sum);
            if (primary) {
                primaryAssignedWorkers += assigned;
                primaryIdleCapacity += idleCapacity;
                primaryWorkers += account.paidWorkers();
                primaryCash += account.operatingCashCredits();
                primarySales += account.salesCredits();
                primaryInputCost += account.inputCostsCredits();
                if (!account.producedKg().isEmpty()) primaryProducing++;
            } else {
                secondaryAssignedWorkers += assigned;
                secondaryIdleCapacity += idleCapacity;
                secondaryWorkers += account.paidWorkers();
                secondaryCash += account.operatingCashCredits();
                secondarySales += account.salesCredits();
                secondaryInputCost += account.inputCostsCredits();
                if (!account.producedKg().isEmpty()) secondaryProducing++;
            }
            BusinessOperatingPlan.Decision decision = state.businessLedger().operatingDecisions()
                    .get(facility.id());
            if (decision == null) continue;
            if (!decision.operate()) reasons.merge((primary ? "primary:" : "secondary:")
                    + decision.reason(), 1L, Long::sum);
            var limiting = new java.util.ArrayList<String>();
            for (ProductionConstraints.Constraint constraint : decision.constraints()) {
                if (constraint.required() > constraint.available() + 0.001) {
                    constraints.merge((primary ? "primary:" : "secondary:") + constraint.kind(),
                            1L, Long::sum);
                    limiting.add(constraint.kind() + "=" + Math.round(constraint.available())
                            + "/" + Math.round(constraint.required()));
                    if (constraint.kind().equals("Material")) {
                        var gap = facility.applicationId() + " workers="
                                + account.paidWorkers() + "/" + assigned + " input=" + constraint.resource()
                                + " available=" + Math.round(constraint.available())
                                + " required=" + Math.round(constraint.required())
                                + " decision=" + decision.reason();
                        if (account.paidWorkers() > 0 && decision.operate())
                            activeMaterialShortfallFacilities.add(gap);
                        else inactiveMaterialGapFacilities.add(gap);
                    }
                }
            }
            if (assigned >= 1_000_000 && (!decision.operate() || !limiting.isEmpty()))
                facilityBlockers.add(facility.applicationId() + " workers=" + account.paidWorkers() + "/"
                        + assigned + " reason=" + decision.reason() + " receipts="
                        + Math.round(decision.expectedReceipts()) + "/" + Math.round(decision.requiredReceipts())
                        + " limits=" + limiting);
        }
        long householdIndustryWorkers = state.householdAccounts().stream()
                .filter(account -> home.equals(account.bodyId()))
                .mapToLong(account -> account.employment().industryWorkers()).sum();
        System.out.printf("Facilities day %d: primary %d plants, %d producing, installed capacity/paid/idle capacity %d/%d/%d, "
                        + "cash %.0f, sales %.0f, inputs %.0f; secondary %d plants, %d producing, "
                        + "installed capacity/paid/idle capacity %d/%d/%d, cash %.0f, sales %.0f, inputs %.0f; "
                        + "household industry jobs %d vs facility payroll %d%n",
                day, primaryFacilities, primaryProducing, primaryAssignedWorkers, primaryWorkers,
                primaryIdleCapacity, primaryCash, primarySales, primaryInputCost,
                secondaryFacilities, secondaryProducing, secondaryAssignedWorkers, secondaryWorkers,
                secondaryIdleCapacity, secondaryCash, secondarySales, secondaryInputCost,
                householdIndustryWorkers, allFacilityWorkers);
        System.out.println("Facilities with zero paid workers day " + day + " (application counts): "
                + zeroWorkerFacilitiesByApplication);
        System.out.println("Facility labor capacity vs paid workers by application day " + day + ": " + staffingByApplication.entrySet().stream()
                .filter(entry -> entry.getValue()[0] > entry.getValue()[1])
                .map(entry -> entry.getKey() + " capacity=" + entry.getValue()[0] + ",paid=" + entry.getValue()[1]
                        + ",idle=" + (entry.getValue()[0] - entry.getValue()[1])).toList());
        System.out.println("Facility idle reasons day " + day + ": " + reasons);
        System.out.println("Facility measured shortfalls day " + day + ": " + constraints);
        System.out.println("Active material constraints day " + day + ": " + activeMaterialShortfallFacilities);
        System.out.println("Material gaps on idle or unfunded lines day " + day + ": " + inactiveMaterialGapFacilities);
        System.out.println("Facility blockers day " + day + " (capacity >=1M workers): " + facilityBlockers);
    }

    private void printCash(String label, GameState state, String home) {
        double household = state.householdAccounts().stream().filter(account -> home.equals(account.bodyId()))
                .mapToDouble(HouseholdAccount::savingsCredits).sum();
        double market = state.marketAccounts().stream().filter(account -> state.commercialHubs().stream()
                        .anyMatch(hub -> home.equals(hub.entityId()) && hub.id().equals(account.hubId())))
                .mapToDouble(account -> account.unsettledSalesCredits()).sum();
        double corporation = state.corporations().stream().filter(entity -> home.equals(entity.headquartersEntityId()))
                .mapToDouble(entity -> entity.liquidCapitalReserves()).sum();
        double empire = state.empires().stream().filter(entity -> entity.controlledSystemIds().stream()
                        .anyMatch(systemId -> state.solarSystems().stream().anyMatch(system -> system.id().equals(systemId)
                                && system.planets().stream().anyMatch(planet -> home.equals(planet.id())))))
                .mapToDouble(entity -> entity.treasuryCredits()).sum();
        double localTreasury = state.planetaryBalanceSheets().stream().filter(sheet -> home.equals(sheet.planetId()))
                .mapToDouble(sheet -> sheet.uncollectedLocalCredits()).sum();
        double facility = state.industryAccounts().stream().filter(account -> state.industrialFacilities().stream()
                        .anyMatch(item -> home.equals(item.planetId()) && item.id().equals(account.facilityId())))
                .mapToDouble(IndustryAccount::operatingCashCredits).sum();
        double ownerReserve = state.businessLedger().accounts().values().stream()
                .mapToDouble(account -> account.replacementReserveCredits()).sum();
        System.out.printf("Cash %s: households %.0f, market %.0f, firms %.0f, facility accounts %.0f, "
                        + "owner reserves %.0f, local public %.0f, empire %.0f, "
                        + "service clearing %.0f%n",
                label, household, market, corporation, facility, ownerReserve,
                localTreasury, empire, state.businessLedger().serviceClearingCredits());
    }

    private void printCommercialCashAndDemand(int day, GameState state, String home) {
        var hub = state.commercialHubs().stream().filter(value -> home.equals(value.entityId())).findFirst().orElse(null);
        if (hub == null) return;
        var tracked = Set.of("consumer_goods", "luxury_goods", "basic_food", "fine_food", "exclusive_food",
                "food_matrix", "animal_source_food", "steel", "refined_iron", "refined_aluminum",
                "photovoltaic_panel_stock", "machinery", "machine_tools",
                "machine_tool", "metalworking_tools_l1", "forage", "field_crop_seed_stock",
                "industrial_roundwood", "sawn_timber", "wood_chips", "cellulose_pulp");
        var soldByMaterial = new java.util.HashMap<String, Double>();
        state.industryAccounts().forEach(account -> account.soldKg().forEach((id, kg) ->
                soldByMaterial.merge(id, kg, Double::sum)));
        var orders = hub.activeOrders().values().stream().filter(order -> tracked.contains(order.resourceId()))
                .map(order -> order.resourceId() + "=" + String.format("stock %.0f/demand %.0f/sold %.0f",
                        order.supplyKg(), order.demandKg(), soldByMaterial.getOrDefault(order.resourceId(), 0.0)))
                .toList();
        System.out.println("Tracked local order positions day " + day + ": " + orders);
        var corporations = state.corporations().stream()
                .filter(company -> home.equals(company.headquartersEntityId())).toList();
        var firmCash = corporations.stream().map(company -> {
            long workers = state.industryAccounts().stream().filter(account -> state.industrialFacilities().stream()
                    .anyMatch(facility -> company.id().equals(facility.ownerEntityId())
                            && facility.id().equals(account.facilityId())))
                    .mapToLong(IndustryAccount::paidWorkers).sum();
            long plantCount = state.industrialFacilities().stream()
                    .filter(facility -> company.id().equals(facility.ownerEntityId())
                            && home.equals(facility.planetId())).count();
            return company.id() + " cash=" + String.format("%.2fB", company.liquidCapitalReserves() / 1e9)
                    + " facilities=" + plantCount + " paidWorkers=" + workers;
        }).toList();
        System.out.println("Local corporation cash and jobs day " + day + ": " + firmCash);
    }

    private void printFactoryOrderDiagnostics(int day, GameState state, String home) {
        var forecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
        var applications = Set.of("consumer_goods_mfg", "industrial_soil_cultivation", "managed_pasture_forage",
                "livestock_food_production", "food_processing", "fine_food_preparation", "exclusive_food_preparation",
                "machine_tool_manufacturing",
                "managed_forestry", "sawmilling", "cellulose_pulp_preparation", "wood_chip_preparation",
                "mining_outpost", "thermal_coal_mining", "metallurgical_coal_mining", "coke_production",
                "pyro_iron_smelting", "pig_iron_refining", "steel_casting_rolling", "alloy_steel",
                "electric_arc_steelmaking", "coal_direct_reduced_iron", "limestone_quarrying",
                "machinery_manufacturing", "consumer_goods_refurbishment", "consumer_goods_scrap_sorting",
                "aluminum_scrap_refining", "industrial_rubber_compounding", "sbr_polymerization",
                "lithium_refining", "spodumene_acid_leaching", "nickel_refining",
                "nickel_sulfate_refining", "nickel_hpal_leaching", "nickel_limonite_mining",
                "silver_parkes_recovery", "silver_refining", "copper_refining",
                "polypropylene_polymerization");
        var hubs = state.commercialHubs().stream().filter(hub -> home.equals(hub.entityId()))
                .collect(java.util.stream.Collectors.toMap(com.spaceconquest.engine.CommercialHub::id, hub -> hub));
        var accounts = state.industryAccounts().stream()
                .collect(java.util.stream.Collectors.toMap(IndustryAccount::facilityId, account -> account));
        var rows = state.industrialFacilities().stream().filter(facility -> home.equals(facility.planetId())
                        && applications.contains(facility.applicationId()))
                .map(facility -> {
                    var hub = hubs.get(state.facilityMarketHubIds().get(facility.id()));
                    var account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
                    var decision = state.businessLedger().operatingDecisions().get(facility.id());
                    var recipe = IndustryRecipeCatalog.planForFacility(state, facility, account.inputStockKg()).recipe();
                    String output = recipe == null ? "none" : recipe.primaryOutputMaterials().stream()
                            .map(id -> {
                                var order = hub == null ? null : hub.activeOrders().get(id);
                                double target = order == null ? 0 : com.spaceconquest.engine.industry.FactoryStaffing
                                        .replenishmentTargetKg(hub, recipe, id);
                                double replenishment = order == null ? 0 : com.spaceconquest.engine.industry.FactoryStaffing
                                        .replenishmentKg(state, facility, recipe, hub, id, null);
                                return id + "[stock=" + (order == null ? 0 : Math.round(order.supplyKg()))
                                        + ",demand=" + (order == null ? 0 : Math.round(order.demandKg()))
                                        + ",target=" + Math.round(target) + ",need=" + Math.round(replenishment) + "]";
                            }).toList().toString();
                    String inputs = recipe == null ? "none" : trackedRecipeInputs(recipe).stream()
                            .map(id -> {
                                var order = hub == null ? null : hub.activeOrders().get(id);
                                return id + "=" + Math.round(account.inputStockKg().getOrDefault(id, 0.0))
                                        + "/" + Math.round(order == null ? 0 : order.supplyKg());
                            }).toList().toString();
                    String constraints = ProductionConstraints.inspect(state, facility, forecast).stream()
                            .map(item -> item.kind() + ":" + item.resource() + "="
                                    + Math.round(item.available()) + "/" + Math.round(item.required()))
                            .toList().toString();
                    var operatingReadiness = com.spaceconquest.engine.industry.FacilityOperatingReadiness.inspect(
                            state, facility.ownerEntityId(), facility.id());
                    if (Set.of("fine_food_preparation", "exclusive_food_preparation",
                            "livestock_food_production").contains(facility.applicationId())) {
                        var plan = IndustryRecipeCatalog.planForFacility(state, facility, account.inputStockKg());
                        var quote = ProductionWork.quote(state, facility, facility.allocatedWorkers(), plan);
                        var feasible = com.spaceconquest.engine.industry.FactoryStaffing.forAvailableWork(state, facility,
                                forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0), null, plan);
                        var readiness = com.spaceconquest.engine.industry.FacilityOperatingReadiness.inspect(
                                state, facility.ownerEntityId(), facility.id());
                        var municipal = state.planetaryBalanceSheets().stream()
                                .filter(sheet -> home.equals(sheet.planetId())).findFirst().orElse(null);
                        var offers = hub == null ? java.util.List.<com.spaceconquest.engine.market.SupplyOffer>of()
                                : com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, hub,
                                forecast.tariffs().getOrDefault(hub.entityId(), .02),
                                forecast.productionEnergyKwh(), facility.id());
                        System.out.println("Production gate day " + day + " " + facility.applicationId()
                                + " quote=" + quote + " staffed=" + feasible.allocatedWorkers() + "/"
                                + facility.allocatedWorkers() + " powerKwh="
                                + Math.round(forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0))
                                + " constraints=" + ProductionConstraints.inspect(state, facility, forecast)
                                + " readiness=" + readiness + " municipalCash/debt="
                                + Math.round(municipal == null ? 0 : municipal.uncollectedLocalCredits()) + "/"
                                + Math.round(municipal == null ? 0 : municipal.outstandingDebtCredits())
                                + " accountFlows=sales:" + Math.round(account.salesCredits()) + ",inputs:"
                                + Math.round(account.inputCostsCredits()) + ",wages:"
                                + Math.round(account.wageCostsCredits()) + ",power:"
                                + Math.round(account.powerCostsCredits()) + " offers=" + offers);
                    }
                    return facility.applicationId() + " workers=" + account.paidWorkers() + "/" + facility.allocatedWorkers()
                            + " owner=" + facility.ownershipType() + "/" + facility.ownerEntityId()
                            + " cash=" + Math.round(account.operatingCashCredits()) + "/"
                            + Math.round(com.spaceconquest.engine.market.FacilitySupplyPricing.cash(state, facility))
                            + " flows=sales:" + Math.round(account.salesCredits()) + ",inputs:"
                            + Math.round(account.inputCostsCredits()) + ",wages:"
                            + Math.round(account.wageCostsCredits()) + ",power:"
                            + Math.round(account.powerCostsCredits()) + ",maintenance:"
                            + Math.round(account.maintenanceCostsCredits())
                            + " inputs=" + inputs + " constraints=" + constraints + " readiness=" + operatingReadiness
                            + " output=" + output
                            + " decision=" + (decision == null ? "none" : decision.reason() + " "
                            + Math.round(decision.expectedReceipts()) + "/" + Math.round(decision.requiredReceipts()));
                }).toList();
        System.out.println("Factory order diagnostics day " + day + ": " + rows);
    }

    private void printPublicFundingProbe(GameState state, String home, String applicationId) {
        var facility = state.industrialFacilities().stream().filter(item -> home.equals(item.planetId())
                && applicationId.equals(item.applicationId())).findFirst().orElse(null);
        if (facility == null) return;
        var beforeAccount = state.industryAccounts().stream().filter(item -> item.facilityId().equals(facility.id()))
                .findFirst().orElse(IndustryAccount.empty(facility.id()));
        var refilled = com.spaceconquest.engine.economy.PublicOperatingCapital.prepare(state);
        var afterAccount = refilled.industryAccounts().stream().filter(item -> item.facilityId().equals(facility.id()))
                .findFirst().orElse(IndustryAccount.empty(facility.id()));
        var beforeLocal = state.planetaryBalanceSheets().stream().filter(item -> home.equals(item.planetId()))
                .findFirst().orElse(null);
        var afterLocal = refilled.planetaryBalanceSheets().stream().filter(item -> home.equals(item.planetId()))
                .findFirst().orElse(null);
        var fundedFacilities = refilled.industryAccounts().stream()
                .map(account -> Map.entry(account.facilityId(), account.operatingCashCredits()
                        - state.industryAccounts().stream().filter(before -> before.facilityId().equals(account.facilityId()))
                        .mapToDouble(IndustryAccount::operatingCashCredits).findFirst().orElse(0)))
                .filter(entry -> entry.getValue() > 0)
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()).toList();
        System.out.println("Public funding probe " + applicationId + " facilityCash="
                + Math.round(beforeAccount.operatingCashCredits()) + "->"
                + Math.round(afterAccount.operatingCashCredits()) + " localCash="
                + Math.round(beforeLocal == null ? 0 : beforeLocal.uncollectedLocalCredits()) + "->"
                + Math.round(afterLocal == null ? 0 : afterLocal.uncollectedLocalCredits())
                + " fundedFacilityCount=" + fundedFacilities.size() + " largestTransfers="
                + fundedFacilities.stream().limit(8).toList() + " limestoneTransfer="
                + fundedFacilities.stream().filter(entry -> entry.getKey().contains(applicationId)).toList());
    }

    private void printMaterialVsSalesUnitCosts(GameState state, String home) {
        var accounts = state.industryAccounts().stream().collect(java.util.stream.Collectors.toMap(
                IndustryAccount::facilityId, account -> account));
        var forecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
        var serviceCategories = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load();
        var rows = new java.util.ArrayList<String>();
        var auditedApplications = Set.of("fine_food_preparation", "exclusive_food_preparation",
                "consumer_goods_mfg", "livestock_food_production", "consumer_goods_refurbishment",
                "consumer_goods_scrap_sorting", "industrial_soil_cultivation", "managed_pasture_forage",
                "managed_forestry", "polypropylene_polymerization", "machinery_manufacturing",
                "industrial_rubber_compounding", "aluminum_scrap_refining", "electric_arc_steelmaking",
                "nickel_refining", "lithium_refining", "cobalt_mhp_separation",
                "molybdenum_refining", "molybdic_oxide_purification", "solar_panel_manufacturing",
                "silver_parkes_recovery", "titanium_chloride_distillation", "alloy_steel",
                "coal_direct_reduced_iron", "steel_casting_rolling", "pyro_iron_smelting",
                "pig_iron_refining", "limestone_quarrying", "aluminum_refining",
                "machine_tool_manufacturing", "neodymium_separation", "light_rare_earth_electrolysis",
                "cerium_electrolysis", "rare_earth_refining", "tungsten_alkaline_digestion",
                "apt_crystallization");
        for (var facility : state.industrialFacilities().stream()
                .filter(item -> home.equals(item.planetId())).toList()) {
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            boolean materialLimited = decision != null && decision.constraints().stream().anyMatch(constraint ->
                    "Material".equals(constraint.kind())
                            && constraint.required() > constraint.available() + .001);
            if (!materialLimited && !auditedApplications.contains(facility.applicationId())) continue;
            var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
            var account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            var plan = IndustryRecipeCatalog.planForFacility(state, facility, account.inputStockKg());
            var recipe = plan.recipe();
            if (hub == null || recipe == null) continue;
            var costs = projectedUnitCosts(state, facility, hub, recipe, plan, serviceCategories,
                    forecast.tariffs().getOrDefault(home, .02));
            if (costs.outputKgPerBatch() <= 0 || costs.batchesPerDay() <= 0) continue;
            double serviceFactor = com.spaceconquest.engine.economy.ServiceSectorPolicy.load()
                    .efficiencyMultiplier(state.businessLedger().serviceCoverageRatio(
                            facility.planetId(), facility.applicationId()));
            String materialBill = recipe.inputsKg().entrySet().stream().map(input -> {
                var order = hub.activeOrders().get(input.getKey());
                double listed = order == null ? com.spaceconquest.engine.market.MarketProcessor
                        .basePricePerKg(input.getKey()) : order.pricePerKg();
                double quoted = com.spaceconquest.engine.market.MarketTariffPolicy.quote(state, hub,
                        facility.ownerEntityId(), listed,
                        IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())).totalPricePerKg();
                return input.getKey() + "=" + input.getValue() + "kg@"
                        + String.format(java.util.Locale.ROOT, "%.2f", quoted);
            }).toList().toString();
            String route = recipe.inputOptions().stream()
                    .filter(option -> option.materialsKg().equals(recipe.inputsKg()))
                    .map(com.spaceconquest.engine.industry.MaterialBillOption::id)
                    .findFirst().orElse("base");
            rows.add(facility.applicationId() + " input=" + moneyPerKg(costs.inputPerKg())
                    + ", labor=" + moneyPerKg(costs.laborPerKg())
                    + ", service=" + moneyPerKg(costs.servicePerKg())
                    + ", power=" + moneyPerKg(costs.powerPerKg())
                    + ", maintenance=" + moneyPerKg(costs.maintenancePerKg())
                    + ", capitalRecovery=" + moneyPerKg(costs.capitalPerKg())
                    + ", fullCost=" + moneyPerKg(costs.totalCostPerKg())
                    + ", wholesaleSale=" + moneyPerKg(costs.wholesaleSalePerKg())
                    + ", serviceFactor=" + String.format(java.util.Locale.ROOT, "%.3f", serviceFactor)
                    + ", route=" + route + ", materialBill=" + materialBill
                    + ", effectiveBatches/day=" + String.format(java.util.Locale.ROOT, "%.2f", costs.batchesPerDay()));
        }
        rows.sort(String::compareTo);
        System.out.println("Full production cost vs wholesale sale per kg day " + state.turn() + ": " + rows);
    }

    private record UnitCosts(double inputPerKg, double laborPerKg, double servicePerKg, double powerPerKg,
                             double maintenancePerKg, double capitalPerKg, double totalCostPerKg,
                             double wholesaleSalePerKg, double outputKgPerBatch, double batchesPerDay) {}

    private void printRecoveryQuoteDiagnostics(GameState state, String home) {
        var forecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
        for (String applicationId : List.of("consumer_goods_refurbishment", "consumer_goods_scrap_sorting")) {
            var facility = state.industrialFacilities().stream().filter(item -> home.equals(item.planetId())
                    && applicationId.equals(item.applicationId())).findFirst().orElse(null);
            if (facility == null) continue;
            var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
            if (hub == null) continue;
            double energy = forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0);
            var staffed = com.spaceconquest.engine.industry.FactoryStaffing.forAvailableWork(state, facility, energy);
            var account = state.industryAccounts().stream().filter(item -> facility.id().equals(item.facilityId()))
                    .findFirst().orElse(IndustryAccount.empty(facility.id()));
            var plan = IndustryRecipeCatalog.planForFacility(state, staffed, account.inputStockKg());
            var recipe = plan.recipe();
            var quotes = com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, hub,
                    forecast.tariffs().getOrDefault(home, .02), forecast.productionEnergyKwh(), facility.id());
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            var inputs = recipe == null ? Map.<String, String>of() : recipe.requiredInputsKg().entrySet().stream()
                    .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, entry -> {
                        var stock = com.spaceconquest.engine.industry.MaterialGradePolicy.marketStock(state, facility, hub)
                                .get(entry.getKey());
                        return Math.round(stock == null ? 0 : stock.availableKg()) + "/"
                                + Math.round(entry.getValue());
                    }));
            double buyerCredit = com.spaceconquest.engine.market.MarketCreditPolicy.availableDemandBasketCredit(hub,
                    state.marketAccounts().stream().filter(item -> hub.id().equals(item.hubId())).findFirst().orElse(null));
            System.out.println("Recovery quote day 20 " + applicationId + " assigned/attainableWorkers="
                    + facility.allocatedWorkers() + "/" + staffed.allocatedWorkers() + " quote="
                    + (recipe == null ? "none" : ProductionWork.quote(state, staffed, staffed.allocatedWorkers(), plan))
                    + " inputs=" + inputs + " buyerCredit=" + Math.round(buyerCredit) + " offers=" + quotes
                    + " decision=" + decision);
        }
    }

    private UnitCosts projectedUnitCosts(GameState state, IndustrialFacility facility,
                                         com.spaceconquest.engine.CommercialHub hub,
                                         IndustryRecipeCatalog.Recipe recipe,
                                         IndustryRecipeCatalog.FacilityPlan plan,
                                         com.spaceconquest.engine.economy.ServiceCategoryPolicy services,
                                         double electricityPrice) {
        double inputPerBatch = recipe.inputsKg().entrySet().stream().mapToDouble(input -> {
            var order = hub.activeOrders().get(input.getKey());
            double listed = order == null
                    ? com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(input.getKey())
                    : order.pricePerKg();
            return input.getValue() * com.spaceconquest.engine.market.MarketTariffPolicy.quote(state,
                    hub, facility.ownerEntityId(), listed,
                    IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())).totalPricePerKg();
        }).sum();
        double outputPerBatch = 0;
        double revenuePerBatch = 0;
        for (String material : recipe.primaryOutputMaterials()) {
            var order = hub.activeOrders().get(material);
            if (order == null || order.demandKg() <= 0) continue;
            double quantity = recipe.outputsKg().getOrDefault(material, 0.0);
            outputPerBatch += quantity;
            revenuePerBatch += quantity * order.pricePerKg()
                    * com.spaceconquest.engine.industry.IndustryMarketProcessor.WHOLESALE_SHARE;
        }
        boolean typed = ProductionWork.definition(facility.applicationId()) != null;
        double batches = typed ? ProductionWork.quote(state, facility, facility.allocatedWorkers(), plan).batchesPerDay()
                : ProductionWork.legacyBatchesPerDay(state, facility, recipe, facility.allocatedWorkers());
        if (outputPerBatch <= 0 || batches <= 0) return new UnitCosts(0, 0, 0, 0, 0, 0, 0, 0, outputPerBatch, batches);
        double outputPerDay = outputPerBatch * batches;
        double inputPerKg = inputPerBatch / outputPerBatch;
        double laborPerKg = facility.allocatedWorkers()
                * com.spaceconquest.engine.Profession.getBaseWageForProfession(facility.workerProfessionId()) / outputPerDay;
        double servicePerKg = com.spaceconquest.engine.economy.FactoryServicePurchasePolicy.baselineCostCredits(
                services, facility.applicationId(), facility.allocatedWorkers()) / outputPerDay;
        var work = ProductionWork.definition(facility.applicationId());
        double powerPerKg = work == null ? 0 : work.energyKwhPerBatch() * electricityPrice / outputPerBatch;
        double maintenancePerDay = com.spaceconquest.engine.market.FacilitySupplyPricing.declaredMaintenance(facility)
                + com.spaceconquest.engine.industry.FacilityMaintenancePolicy.dailyMaterialCostCredits(state, facility, hub);
        double maintenancePerKg = maintenancePerDay / outputPerDay;
        double capitalPerDay = com.spaceconquest.engine.market.FacilitySupplyPricing.capital(state, hub, facility)
                / com.spaceconquest.engine.market.SupplyPricingPolicy.current().capitalRecoveryDays();
        double capitalPerKg = capitalPerDay / outputPerDay;
        double total = inputPerKg + laborPerKg + servicePerKg + powerPerKg + maintenancePerKg + capitalPerKg;
        return new UnitCosts(inputPerKg, laborPerKg, servicePerKg, powerPerKg, maintenancePerKg,
                capitalPerKg, total, revenuePerBatch / outputPerBatch, outputPerBatch, batches);
    }

    private String moneyPerKg(double value) {
        return String.format(java.util.Locale.ROOT, "%.2fcr/kg", value);
    }

    private void printFundedSupplierPriceProbe(GameState state, String home) {
        var fundedAccounts = state.industryAccounts().stream().map(account -> {
            boolean selected = state.industrialFacilities().stream().anyMatch(facility ->
                    facility.id().equals(account.facilityId()) && home.equals(facility.planetId())
                            && Set.of("sbr_polymerization", "nickel_sulfate_refining")
                            .contains(facility.applicationId()));
            return selected ? account.withOperatingCash(1.0e15) : account;
        }).toList();
        var fundedState = state.toBuilder().industryAccounts(fundedAccounts).build();
        var forecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
        for (var facility : state.industrialFacilities().stream().filter(item -> home.equals(item.planetId())
                && Set.of("sbr_polymerization", "nickel_sulfate_refining").contains(item.applicationId())).toList()) {
            var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
            var plan = IndustryRecipeCatalog.planForFacility(state, facility);
            if (hub == null || plan.recipe() == null) continue;
            var output = plan.recipe().primaryOutputMaterials().stream().findFirst().orElse(null);
            if (output == null) continue;
            var energy = new java.util.HashMap<>(forecast.productionEnergyKwh());
            energy.put(facility.id(), 1.0e15);
            var quotes = com.spaceconquest.engine.market.FacilitySupplyPricing.offers(fundedState, hub,
                    forecast.tariffs().getOrDefault(home, .02), energy, facility.id(), output);
            var order = hub.activeOrders().get(output);
            System.out.println("Funded supplier quote probe day " + state.turn() + " " + facility.applicationId()
                    + " material=" + output + " currentMarket=" + (order == null ? 0 : order.pricePerKg())
                    + " fundedOffers=" + quotes.stream().map(quote -> String.format(java.util.Locale.ROOT,
                    "%.2fcr/kg costs=%.0f", quote.retailPricePerKg(), quote.operatingCosts())).toList());
        }
    }

    private void printSupplierPriceSignal(int day, GameState state, String home, String applicationId) {
        var facility = state.industrialFacilities().stream().filter(item -> home.equals(item.planetId())
                && applicationId.equals(item.applicationId())).findFirst().orElse(null);
        if (facility == null) return;
        var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
        if (hub == null) return;
        String output = IndustryRecipeCatalog.find(applicationId).primaryOutputMaterials().stream()
                .findFirst().orElse(null);
        if (output == null) return;
        var order = hub.activeOrders().get(output);
        var repricedHub = com.spaceconquest.engine.market.SupplyMarketPricing.refresh(state).stream()
                .filter(candidate -> candidate.id().equals(hub.id())).findFirst().orElse(hub);
        var repricedOrder = repricedHub.activeOrders().get(output);
        System.out.println("Supplier price signal day " + day + " " + applicationId + " material=" + output
                + " market=" + (order == null ? 0 : order.pricePerKg()) + " cash="
                + Math.round(com.spaceconquest.engine.market.FacilitySupplyPricing.cash(state, facility))
                + " repriced=" + (repricedOrder == null ? 0 : repricedOrder.pricePerKg()));
    }

    private Set<String> trackedRecipeInputs(IndustryRecipeCatalog.Recipe recipe) {
        var inputs = new java.util.TreeSet<>(recipe.inputsKg().keySet());
        recipe.inputOptions().forEach(option -> inputs.addAll(option.materialsKg().keySet()));
        return inputs;
    }

    private void printFiscal(int day, GameState state, String home) {
        var sheet = state.planetaryBalanceSheets().stream()
                .filter(value -> home.equals(value.planetId())).findFirst().orElse(null);
        if (sheet == null) return;
        double assetProceeds = Math.max(0, sheet.totalRevenueCredits() - sheet.incomeTaxRevenue()
                - sheet.corporateProfitTaxRevenue() - sheet.dockingFeeRevenue());
        System.out.printf("Municipal fiscal day %d: personal tax %.0f, corporate profit tax %.0f, "
                        + "docking %.0f, public-asset proceeds %.0f, total revenue %.0f, expenses %.0f, "
                        + "net surplus %.0f, treasury reserve %.0f%n",
                day, sheet.incomeTaxRevenue(), sheet.corporateProfitTaxRevenue(), sheet.dockingFeeRevenue(),
                assetProceeds, sheet.totalRevenueCredits(), sheet.totalExpenditureCredits(),
                sheet.netBalanceCredits(), sheet.uncollectedLocalCredits());
    }

    private void printPowerAudit(int day, GameState state, String home) {
        var grid = state.powerGrids().stream().filter(value -> home.equals(value.entityId()))
                .findFirst().orElse(null);
        if (grid == null) return;
        long generators = state.industrialFacilities().stream()
                .filter(facility -> home.equals(facility.planetId()))
                .filter(facility -> com.spaceconquest.engine.industry.PowerPlantCatalog
                        .forFacility(facility) != null).count();
        long paidGenerators = state.industryAccounts().stream()
                .filter(account -> state.industrialFacilities().stream().anyMatch(facility ->
                        facility.id().equals(account.facilityId()) && home.equals(facility.planetId())
                                && com.spaceconquest.engine.industry.PowerPlantCatalog
                                .forFacility(facility) != null))
                .mapToLong(com.spaceconquest.engine.industry.IndustryAccount::paidWorkers).sum();
        System.out.printf("Power day %d: generation %.0f kW, demand %.0f kW, net %.0f kW, "
                        + "stored %.0f/%.0f kWh, brownout %s, tariff %.4f credits/kWh, "
                        + "generators %d, paid generator workers %d%n",
                day, grid.totalGenerationKw(), grid.totalDemandKw(), grid.netBalanceKw(),
                grid.currentStoredKwh(), grid.batteryCapacityKwh(), grid.isDeficitBrownoutActive(),
                grid.electricityTariffCreditsPerKwh(), generators, paidGenerators);
    }

    private static void assertReconciles(Employment value) {
        assertEquals(value.workingAge(), value.employed() + value.noAssignedJob());
        assertEquals(value.noAssignedJob(), value.unemployed() + value.outsideLaborForce());
        assertEquals(value.outsideLaborForce(), value.unpaidDomestic() + value.otherOutsideLaborForce());
        assertEquals(value.facilityJobs(), value.formalPrimary() + value.secondaryFacilityJobs());
        assertTrue(value.artisanPrimary() <= value.artisanJobs());
    }

    private static void print(int day, Employment value) {
        System.out.printf("Employment day %d (workers): primary %d [formal %d, artisan %d], "
                        + "secondary %d, services %d, public %d, artisans total %d, "
                        + "employed %d, no assigned job %d, est. unemployed %d, outside labor force %d "
                        + "(unpaid domestic %d, other inactive %d) of working-age %d%n",
                day, value.primary(), value.formalPrimary(), value.artisanPrimary(), value.secondary(),
                value.services(), value.publicJobs(), value.artisanJobs(), value.employed(),
                value.noAssignedJob(), value.unemployed(), value.outsideLaborForce(), value.unpaidDomestic(),
                value.otherOutsideLaborForce(), value.workingAge());
    }

    private static void printGlobalSectorReference(Employment value) {
        long artisanSecondary = Math.max(0, value.artisanJobs() - value.artisanPrimary());
        long formalSecondary = Math.max(0, value.secondary() - artisanSecondary);
        long tertiary = value.services() + value.publicJobs();
        double populationScale = value.residents() / 8_300_000_000.0;
        System.out.printf("Global sector reference scaled to %.2fB residents: primary %d/%d/%d vs %d/%d/%d "
                        + "total/formal/artisan; secondary %d/%d/%d vs %d/%d/%d; tertiary %d vs %d total "
                        + "(formal/informal service split is not modeled)%n",
                value.residents() / 1e9,
                value.primary() / 1_000_000, value.formalPrimary() / 1_000_000,
                value.artisanPrimary() / 1_000_000, Math.round(950 * populationScale),
                Math.round(110 * populationScale), Math.round(840 * populationScale),
                value.secondary() / 1_000_000, formalSecondary / 1_000_000,
                artisanSecondary / 1_000_000, Math.round(831 * populationScale),
                Math.round(350 * populationScale), Math.round(481 * populationScale),
                tertiary / 1_000_000, Math.round(1_820 * populationScale));
    }

    private record Employment(long residents, long workingAge, long primary, long secondary, long services,
                              long publicJobs, long artisanJobs, long artisanPrimary,
                              long facilityJobs, long formalPrimary, long employed, long noAssignedJob,
                              long unemployed, long outsideLaborForce, long unpaidDomestic,
                              long otherOutsideLaborForce) {
        long secondaryFacilityJobs() { return facilityJobs - formalPrimary; }
    }
}

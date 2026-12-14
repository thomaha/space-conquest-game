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
        for (int day = 1; day <= 20; day++) engine.stepTurn();
        GameState state = engine.getGameState();
        printArtisanActivities(20, state, home);
        var facilities = state.industrialFacilities().stream().filter(facility -> home.equals(facility.planetId())
                && Set.of("industrial_soil_cultivation", "managed_pasture_forage", "livestock_food_production",
                "food_processing", "fine_food_preparation", "consumer_goods_mfg").contains(facility.applicationId())).toList();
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
        var forecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
        for (var facility : facilities.stream().filter(value -> Set.of("fine_food_preparation",
                "livestock_food_production").contains(value.applicationId())).toList()) {
            var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
            var account = state.industryAccounts().stream().filter(value -> facility.id().equals(value.facilityId()))
                    .findFirst().orElse(IndustryAccount.empty(facility.id()));
            var municipal = state.planetaryBalanceSheets().stream().filter(value -> home.equals(value.planetId()))
                    .findFirst().orElse(null);
            var offers = hub == null ? java.util.List.<com.spaceconquest.engine.market.SupplyOffer>of()
                    : com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, hub,
                    forecast.tariffs().getOrDefault(hub.entityId(), .02), forecast.productionEnergyKwh(), facility.id());
            var order = hub == null ? null : hub.activeOrders().get(
                    facility.applicationId().equals("fine_food_preparation") ? "fine_food" : "animal_source_food");
            var readiness = com.spaceconquest.engine.industry.FacilityOperatingReadiness.inspect(
                    state, facility.ownerEntityId(), facility.id());
            System.out.println("Food line financial day 20 " + facility.applicationId()
                    + " cash=" + Math.round(account.operatingCashCredits())
                    + " flows=sales:" + Math.round(account.salesCredits()) + ",inputs:"
                    + Math.round(account.inputCostsCredits()) + ",wages:" + Math.round(account.wageCostsCredits())
                    + ",power:" + Math.round(account.powerCostsCredits())
                    + " marketPrice=" + Math.round(order == null ? 0 : order.pricePerKg() * 100) / 100.0
                    + " decision=" + state.businessLedger().operatingDecisions().get(facility.id())
                    + " readiness=" + readiness + " municipalCash/debt="
                    + Math.round(municipal == null ? 0 : municipal.uncollectedLocalCredits()) + "/"
                    + Math.round(municipal == null ? 0 : municipal.outstandingDebtCredits())
                    + " offers=" + offers);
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
                    double coverage = state.businessLedger().serviceCoverageRatio(home);
                    assertTrue(coverage >= 0.7 && coverage <= 0.8,
                            "Day-one service satisfaction should match the 75% opening target");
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
        var service = state.businessLedger().serviceSectorAccount(home);
        System.out.printf("Service day %d: workers %d, required %.0f, baseline %.0f, delivered %.0f, "
                        + "cash %.0f (transport reserved %.0f), receipts household/public/factory %.0f/%.0f/%.0f, payroll %.0f, "
                        + "settled turn %d, service-unit coverage %.0f%%, satisfaction coverage %.0f%%%n",
                day, service.paidWorkers(), service.requiredServiceUnits(), service.baselineServiceUnits(),
                service.deliveredServiceUnits(), service.cashCredits(), service.transportReserveCredits(), service.householdReceiptsCredits(),
                service.publicReceiptsCredits(), service.factoryReceiptsCredits(), service.payrollCredits(),
                service.lastSettledTurn(), 100 * service.coverageRatio(),
                100 * state.businessLedger().serviceCoverageRatio(home));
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
        var service = state.businessLedger().serviceSectorAccount(home);
        System.out.printf("Cash %s: households %.0f, market %.0f, firms %.0f, facility accounts %.0f, "
                        + "owner reserves %.0f, service account %.0f, local public %.0f, empire %.0f, "
                        + "service clearing %.0f%n",
                label, household, market, corporation, facility, ownerReserve, service.cashCredits(),
                localTreasury, empire, state.businessLedger().serviceClearingCredits());
    }

    private void printCommercialCashAndDemand(int day, GameState state, String home) {
        var hub = state.commercialHubs().stream().filter(value -> home.equals(value.entityId())).findFirst().orElse(null);
        if (hub == null) return;
        var tracked = Set.of("consumer_goods", "luxury_goods", "basic_food", "fine_food", "exclusive_food",
                "food_matrix", "animal_source_food", "steel", "refined_iron", "machinery", "machine_tools",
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
                "livestock_food_production", "food_processing", "fine_food_preparation", "machine_tool_manufacturing",
                "managed_forestry", "sawmilling", "cellulose_pulp_preparation", "wood_chip_preparation");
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
                            .map(id -> id + "=" + Math.round(account.inputStockKg().getOrDefault(id, 0.0)))
                            .toList().toString();
                    if (Set.of("fine_food_preparation", "livestock_food_production").contains(facility.applicationId())) {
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
                            + " cash=" + Math.round(account.operatingCashCredits()) + " inputs=" + inputs + " output=" + output
                            + " decision=" + (decision == null ? "none" : decision.reason() + " "
                            + Math.round(decision.expectedReceipts()) + "/" + Math.round(decision.requiredReceipts()));
                }).toList();
        System.out.println("Factory order diagnostics day " + day + ": " + rows);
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

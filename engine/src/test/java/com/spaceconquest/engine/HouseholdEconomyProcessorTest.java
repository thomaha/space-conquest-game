package com.spaceconquest.engine;

import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.HouseholdWellbeing;
import com.spaceconquest.engine.economy.HouseholdEconomyProcessor;
import com.spaceconquest.engine.economy.ServiceDeliveryRecord;
import com.spaceconquest.engine.economy.ServiceSectorPolicy;
import com.spaceconquest.engine.economy.PublicSectorBudgetRequirements;
import com.spaceconquest.engine.economy.PlanetaryBalanceSheet;
import com.spaceconquest.engine.economy.PlanetaryMunicipalProcessor;
import com.spaceconquest.engine.economy.PlanetaryTransportPolicy;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.demographics.ColonyFocus;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.ShipyardWorkCapacity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HouseholdEconomyProcessorTest {
    private final HouseholdEconomyProcessor processor = new HouseholdEconomyProcessor();

    @Test
    void householdFishersHarvestSeasonalStockAndReturnItInTheTurnResult() {
        var fish = new com.spaceconquest.engine.ecology.WildResourceStock("wild:earth:fish", "earth",
                "wild_fish_biomass", 100, 200, 0.01, 0.1, 31.5, 0, 0, 365);
        GameState initial = withPreviousArtisanActivity(state(25), "fishing", 100)
                .toBuilder().wildResourceStocks(List.of(fish)).build();

        var result = processor.process(initial, List.of(human()));

        assertTrue(result.wildResourceStocks().getFirst().biomassKg() < fish.biomassKg());
        assertTrue(result.householdAccounts().stream().anyMatch(account ->
                account.employment().artisanWorkers() > 0));
        result.householdAccounts().forEach(account -> assertEquals(account.employment().artisanWorkers(),
                account.employment().artisanActivityWorkers().values().stream()
                        .mapToLong(Long::longValue).sum(),
                "Reported artisan employment must match workers assigned to activities for "
                        + account.professionId()));
        assertTrue(result.householdAccounts().stream().anyMatch(account ->
                        !account.professionId().equals("farmer") && account.employment().artisanWorkers() > 0),
                "Independent fishing should be available to non-farmer artisan cohorts too");
    }

    @Test
    void fishingSeasonClosingBetweenActivityReviewsDoesNotCountIdleFishersAsWorking() {
        var fish = new com.spaceconquest.engine.ecology.WildResourceStock("wild:earth:seasonal-fish", "earth",
                "wild_fish_biomass", 100, 200, 0.01, 0.1, 10, 0, 0, 15);
        GameState initial = withPreviousArtisanActivity(state(25), "fishing", 100)
                .toBuilder().turn(20).wildResourceStocks(List.of(fish)).build();

        var result = processor.process(initial, List.of(human()));

        assertEquals(0, result.householdAccounts().stream().mapToLong(account ->
                account.employment().artisanActivityWorkers().getOrDefault("fishing", 0L)).sum());
        assertEquals(0, result.householdAccounts().stream().mapToDouble(account ->
                account.employment().artisanEffectiveWorkerDays()).sum(), 1e-9);
    }

    @Test
    void unemployedNonFarmerCohortCanTakeUpViableArtisanFarming() {
        GameState initialState = state(25);
        var oldSystem = initialState.solarSystems().getFirst();
        var oldPlanet = oldSystem.planets().getFirst();
        var farmablePlanet = new Planet(oldPlanet.id(), oldPlanet.name(), oldPlanet.description(),
                oldPlanet.mass(), oldPlanet.gravity(), oldPlanet.distance(), oldPlanet.inclination(),
                12_742, "terrestrial", "nitrogen_oxygen", true, oldPlanet.waterLevel(),
                oldPlanet.resources(), oldPlanet.moons(), oldPlanet.populations());
        var farmableSystem = new SolarSystem(oldSystem.id(), oldSystem.name(), oldSystem.description(),
                oldSystem.x(), oldSystem.y(), oldSystem.z(), oldSystem.sunMass(), oldSystem.sunDiameter(),
                oldSystem.sunColor(), List.of(farmablePlanet), oldSystem.asteroidBelts());
        GameState base = initialState.toBuilder().solarSystems(List.of(farmableSystem))
                .industrialFacilities(List.of()).build();
        var farmingPolicy = com.spaceconquest.engine.economy.ArtisanFarmingPolicy.load();
        double availableArtisanLand = farmingPolicy.artisanLandCapacity(base, "earth");
        assertTrue(availableArtisanLand > 0);
        var existingLandClaim = new HouseholdAccount("earth", "sol", "empire", "human", "artisan",
                1_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none())
                .withArtisanInventory(new com.spaceconquest.engine.economy.HouseholdArtisanInventory(Map.of(), 1));
        GameState claimedLand = base.toBuilder().householdAccounts(List.of(existingLandClaim)).build();
        assertEquals(availableArtisanLand - 1, farmingPolicy.artisanLandCapacity(claimedLand, "earth"), 1e-6,
                "Existing Artisan plots are deducted from the unclaimed land pool");
        var unemployed = new HouseholdAccount("earth", "sol", "empire", "human", "industrial_worker",
                1_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none());
        GameState initial = base.toBuilder().householdAccounts(List.of(unemployed)).build();

        var result = processor.process(initial, List.of(human()));

        assertTrue(result.householdAccounts().stream().filter(account ->
                        "industrial_worker".equals(account.professionId()))
                .anyMatch(account -> account.employment().artisanActivityWorkers()
                        .getOrDefault("farming", 0L) > 0), result.householdAccounts().stream()
                .map(account -> account.professionId() + "=" + account.employment().workingAge()
                        + "/" + account.employment().artisanActivityWorkers()).toList().toString());
        GameState readyForNextDay = initial.toBuilder().turn(initial.turn() + 1)
                .householdAccounts(result.householdAccounts()).build();
        var nextDay = processor.process(readyForNextDay, List.of(human()));

        assertTrue(nextDay.householdAccounts().stream().filter(account ->
                        "artisan".equals(account.professionId()))
                .mapToLong(account -> account.employment().workingAge()).sum() > 0,
                "Displaced workers who took up farming should enter the Artisan profession on the following day");
        assertTrue(nextDay.householdAccounts().stream().filter(account ->
                        "artisan".equals(account.professionId()))
                .anyMatch(account -> account.employment().artisanActivityWorkers()
                        .getOrDefault("farming", 0L) > 0),
                "The farming work subgroup should move with its transitioning workers");

        long firstDayArtisans = result.householdAccounts().stream()
                .mapToLong(account -> account.employment().artisanWorkers()).sum();
        GameState continuing = readyForNextDay.toBuilder()
                .householdAccounts(nextDay.householdAccounts()).turn(2).build();
        for (int day = 2; day < 15; day++) {
            var daily = processor.process(continuing, List.of(human()));
            continuing = continuing.toBuilder().turn(day + 1)
                    .householdAccounts(daily.householdAccounts()).build();
        }
        long laterArtisans = continuing.householdAccounts().stream()
                .mapToLong(account -> account.employment().artisanWorkers()).sum();
        assertTrue(laterArtisans > firstDayArtisans,
                "Eligible unemployed workers should continue entering artisan farming over time");
    }

    @Test
    void matureScenarioStartSeedsFoodFromThePreviousArtisanHarvest() {
        GameState initialState = state(25);
        var oldSystem = initialState.solarSystems().getFirst();
        var oldPlanet = oldSystem.planets().getFirst();
        var farmablePlanet = new Planet(oldPlanet.id(), oldPlanet.name(), oldPlanet.description(),
                oldPlanet.mass(), oldPlanet.gravity(), oldPlanet.distance(), oldPlanet.inclination(),
                12_742, "terrestrial", "nitrogen_oxygen", true, oldPlanet.waterLevel(),
                oldPlanet.resources(), oldPlanet.moons(), oldPlanet.populations());
        var farmableSystem = new SolarSystem(oldSystem.id(), oldSystem.name(), oldSystem.description(),
                oldSystem.x(), oldSystem.y(), oldSystem.z(), oldSystem.sunMass(), oldSystem.sunDiameter(),
                oldSystem.sunColor(), List.of(farmablePlanet), oldSystem.asteroidBelts());
        var startingHousehold = new HouseholdAccount("earth", "sol", "empire", "human", "industrial_worker",
                1_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none());
        GameState initial = initialState.toBuilder().turn(1).solarSystems(List.of(farmableSystem))
                .industrialFacilities(List.of()).householdAccounts(List.of(startingHousehold)).build();

        var result = processor.process(initial, List.of(human()));

        assertTrue(result.householdAccounts().stream().anyMatch(account ->
                        account.employment().artisanActivityWorkers().getOrDefault("farming", 0L) > 0
                                && account.foodPantry().stockKg().getOrDefault("food_matrix", 0.0) > 0),
                "A mature scenario start should include edible stores from the previous artisan harvest");
    }

    @Test
    void householdTurnResultCarriesTheSharedGeologicalDepositState() {
        var deposit = new com.spaceconquest.engine.industry.GeologicalDeposit("deposit:earth:tin",
                "earth", "tin_ore", 12_000, 9_000, 1.0, true, "", null);
        GameState base = withPreviousArtisanActivity(state(25), "mining", 100);
        var hub = base.commercialHubs().getFirst();
        var withDemand = hub.withMaterialInventory(base.turn(), hub.currentStoredWeightKg(), "tin_ore",
                new MarketOrder("tin_ore", 0, 10_000, 1, 0));
        GameState initial = base.toBuilder().commercialHubs(List.of(withDemand))
                .geologicalDeposits(List.of(deposit)).build();

        var result = processor.process(initial, List.of(human()));

        assertEquals(deposit.id(), result.geologicalDeposits().getFirst().id());
        assertTrue(result.geologicalDeposits().getFirst().remainingVolumeKg() < deposit.remainingVolumeKg());
    }

    @Test
    void householdArtisansMineOnlySharedUnclaimedDeposits() {
        var local = new com.spaceconquest.engine.industry.GeologicalDeposit("deposit:earth:tin",
                "earth", "tin_ore", 1_000_000, 1_000_000, 1.0, true, "", null);
        var claimed = new com.spaceconquest.engine.industry.GeologicalDeposit("deposit:earth:gold",
                "earth", "gold_ore", 1_000_000, 1_000_000, 1.0, true, "other-empire", null);
        GameState base = withPreviousArtisanActivity(state(25), "mining", 100);
        var hub = base.commercialHubs().getFirst();
        var withDemand = hub.withMaterialInventory(base.turn(), hub.currentStoredWeightKg(), "tin_ore",
                new MarketOrder("tin_ore", 0, 10_000, 1, 0));
        GameState initial = base.toBuilder().commercialHubs(List.of(withDemand))
                .geologicalDeposits(List.of(local, claimed)).build();

        var result = processor.process(initial, List.of(human()));

        double localRemaining = result.geologicalDeposits().stream()
                .filter(deposit -> deposit.id().equals(local.id())).findFirst().orElseThrow().remainingVolumeKg();
        double claimedRemaining = result.geologicalDeposits().stream()
                .filter(deposit -> deposit.id().equals(claimed.id())).findFirst().orElseThrow().remainingVolumeKg();
        assertTrue(localRemaining < local.remainingVolumeKg());
        assertEquals(claimed.remainingVolumeKg(), claimedRemaining);
    }

    @Test
    void householdDemandTriggersArtisanProspectingAndMinesMinorOccurrenceOnly() {
        var assay = new com.spaceconquest.engine.industry.OreAssay(Map.of("Au", 1.0, "silicon", 99.0));
        var minor = new com.spaceconquest.engine.industry.GeologicalDeposit("artisan-minor:earth:gold:0",
                "earth", "gold_ore", 500, 500, 1, false, "", assay, null, true);
        var industrial = new com.spaceconquest.engine.industry.GeologicalDeposit("hidden:earth:gold",
                "earth", "gold_ore", 5_000_000, 5_000_000, 1, false, "", assay);
        GameState base = state(25);
        var hub = base.commercialHubs().getFirst();
        var withDemand = hub.withMaterialInventory(base.turn(), hub.currentStoredWeightKg(), "gold_ore",
                new MarketOrder("gold_ore", 0, 1_000, 10, 0));
        var artisanEmployment = new HouseholdEmployment(1_000, 0, 0, 0, 100, 0.0,
                Map.of("mining", 100L));
        var establishedArtisans = new HouseholdAccount("earth", "sol", "empire", "human", "artisan",
                1_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), artisanEmployment);
        GameState initial = base.toBuilder().commercialHubs(List.of(withDemand))
                .geologicalDeposits(List.of(minor, industrial))
                .householdAccounts(List.of(establishedArtisans)).build();

        var result = processor.process(initial, List.of(human()));
        var minorAfter = result.geologicalDeposits().stream()
                .filter(deposit -> deposit.id().equals(minor.id())).findFirst().orElseThrow();
        var industrialAfter = result.geologicalDeposits().stream()
                .filter(deposit -> deposit.id().equals(industrial.id())).findFirst().orElseThrow();
        var goldOrder = result.commercialHubs().getFirst().activeOrders().get("gold_ore");

        assertTrue(minorAfter.isDiscovered());
        assertTrue(minorAfter.remainingVolumeKg() < minor.remainingVolumeKg());
        assertFalse(industrialAfter.isDiscovered());
        assertEquals(industrial.remainingVolumeKg(), industrialAfter.remainingVolumeKg());
        assertTrue(goldOrder.supplyKg() > 0);
        assertTrue(assay.sameComposition(goldOrder.oreInventory().assay("gold_ore", goldOrder.supplyKg())));
    }

    @Test
    void foodProcessingRespectsTheHouseholdReserveForCottageProduction() {
        GameState base = state(25).toBuilder().turn(2).industrialFacilities(List.of()).build();
        var employment = new HouseholdEmployment(1_000, 0, 0, 0, 100, 0.0,
                Map.of("consumer_goods", 100L));
        var artisan = new HouseholdAccount("earth", "sol", "empire", "human", "artisan",
                1_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment).withArtisanInventory(
                new com.spaceconquest.engine.economy.HouseholdArtisanInventory(
                        Map.of("harvested_crops", 0.005)));

        var result = processor.process(base.toBuilder().householdAccounts(List.of(artisan)).build(), List.of(human()));

        var settled = result.householdAccounts().stream()
                .filter(account -> "artisan".equals(account.professionId())).findFirst().orElseThrow();
        assertEquals(1, settled.employment().artisanWorkers());
        assertTrue(settled.employment().artisanEffectiveWorkerDays() > 0.4);
        assertTrue(settled.employment().artisanEffectiveWorkerDays() < 0.5);
        assertEquals(settled.employment().artisanEffectiveWorkerDays()
                / settled.employment().artisanWorkers(), settled.employment().artisanWorkdayUtilization(), 1e-9);
    }

    @Test
    void artisanPantryFoodIsConsumedEvenWhenWaterIsShort() {
        GameState initial = state(25).toBuilder().industrialFacilities(List.of()).build();
        CommercialHub hub = initial.commercialHubs().getFirst();
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("purified_water", orders.get("purified_water").withSupply(0));
        initial = initial.withCommercialHubs(List.of(hub.withInventory(0,
                hub.currentStoredWeightKg() - hub.activeOrders().get("purified_water").supplyKg(), orders)));
        var employment = new HouseholdEmployment(1_000, 0, 0, 0, 1_000, 0.0, Map.of());
        var artisan = new HouseholdAccount("earth", "sol", "empire", "human", "artisan",
                1_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment).withFoodPantry(
                new com.spaceconquest.engine.economy.HouseholdFoodPantry(Map.of("animal_source_food", 1_000.0)));

        var result = processor.process(initial.withHouseholdAccounts(List.of(artisan)), List.of(human()));

        HouseholdAccount settled = result.householdAccounts().stream()
                .filter(account -> "artisan".equals(account.professionId())).findFirst().orElseThrow();
        assertEquals(0.0, settled.water().fulfillment(), 1e-9);
        assertTrue(settled.foodPantry().stockKg().getOrDefault("animal_source_food", 0.0) < 1_000.0,
                "Artisans should eat food they retained even if their separate water need is unmet");
        assertTrue(settled.wellbeing().subsistence().foodCoverage() > 0,
                "Food from the pantry should count toward caloric subsistence coverage");
    }

    @Test
    void oneResidentStillFormsAHousehold() {
        Population population = new Population("human", Map.of(25, 1L));
        assertEquals(1L, population.toDemographics("earth", "sol", ColonyFocus.BALANCED).totalHeadcount());
    }

    @Test
    void wagesTaxesPurchasesAndLocalBooksReconcile() {
        GameState state = state(25);
        var result = processor.process(state, List.of(human()));
        double wages = result.householdAccounts().stream().mapToDouble(HouseholdAccount::wageIncomeCredits).sum();
        double taxes = result.householdAccounts().stream().mapToDouble(HouseholdAccount::incomeTaxPaidCredits).sum();
        double spending = result.householdAccounts().stream().mapToDouble(HouseholdAccount::marketSpendingCredits).sum();
        double savings = result.householdAccounts().stream().mapToDouble(HouseholdAccount::savingsCredits).sum();
        double welfare = result.householdAccounts().stream().mapToDouble(HouseholdAccount::welfareIncomeCredits).sum();

        assertTrue(wages > 0.0);
        assertEquals(wages * state.systemEconomies().getFirst().taxRate(), taxes, 0.001);
        double serviceSpending = result.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::serviceSpendingCredits).sum();
        assertEquals(wages + welfare - taxes - spending - serviceSpending, savings, 0.001);
        assertEquals(serviceSpending, result.businessLedger().serviceDeliveryRecord("earth")
                .householdReceiptsCredits(), 0.001);
        var servicePaymentPostings = result.financialDebtLedger().journal().stream()
                .filter(batch -> batch.turn() == state.turn()
                        && batch.eventType().equals("HOUSEHOLD_SERVICE_PAYMENT"))
                .flatMap(batch -> batch.postings().stream()).toList();
        assertEquals(serviceSpending, servicePaymentPostings.stream()
                .filter(posting -> posting.accountType().equals("HOUSEHOLD")
                        && posting.accountClass().equals("CASH"))
                .mapToDouble(posting -> posting.creditCredits()).sum(), 0.001);
        assertEquals(serviceSpending, servicePaymentPostings.stream()
                .filter(posting -> posting.accountType().equals("SERVICE_WORKERS")
                        && posting.accountId().equals("earth")
                        && posting.accountClass().equals("DIRECT_PAYMENT"))
                .mapToDouble(posting -> posting.debitCredits()).sum(), 0.001);
        var serviceAccount = result.businessLedger().serviceDeliveryRecord("earth");
        assertTrue(serviceAccount.categoryResults().containsKey("basic"));
        assertTrue(serviceAccount.categoryResults().containsKey("skilled"));
        assertTrue(serviceAccount.categoryResults().containsKey("professional"));
        assertEquals(serviceAccount.requiredServiceUnits(), serviceAccount.categoryResults().values().stream()
                .mapToDouble(com.spaceconquest.engine.economy.ServiceCategoryResult::requiredUnits).sum(), 0.001);
        assertEquals(taxes, result.incomeTaxByBody().get("earth"), 0.001);
        assertEquals(spending, result.marketAccounts().getFirst().unsettledSalesCredits(), 0.001);
        double stockSoldAtBuyerPrices = state.commercialHubs().getFirst().activeOrders()
                .entrySet().stream().mapToDouble(entry -> (entry.getValue().supplyKg()
                        - result.commercialHubs().getFirst().activeOrders()
                        .get(entry.getKey()).supplyKg()) * com.spaceconquest.engine.market.MarketHubPricing
                        .buyerPrice(state.commercialHubs().getFirst(), entry.getValue().pricePerKg())).sum();
        assertEquals(spending, stockSoldAtBuyerPrices, 0.001);
        assertEquals(state.corporations().getFirst().liquidCapitalReserves()
                        - result.corporations().getFirst().liquidCapitalReserves(),
                result.wagesByFacility().values().stream().mapToDouble(Double::doubleValue).sum(), 0.001);
        assertTrue(result.commercialHubs().getFirst().activeOrders().get("food_matrix").supplyKg() < 100.0);
        assertTrue(result.commercialHubs().getFirst().activeOrders().get("food_matrix").supplyKg() >= 0.0);
        assertTrue(result.corporations().getFirst().liquidCapitalReserves() < 1_000.0);
        assertTrue(result.householdAccounts().stream().allMatch(account -> account.unmetBasicKg().keySet()
                .stream().allMatch(material -> List.of("food_matrix", "purified_water").contains(material))),
                () -> result.householdAccounts().stream().filter(account -> !account.unmetBasicKg().isEmpty())
                        .map(account -> account.professionId() + ":" + account.unmetBasicKg()).toList().toString());

        var municipal = new PlanetaryMunicipalProcessor().processMunicipalFinances(state, result);
        PlanetaryBalanceSheet sheet = municipal.balanceSheets().getFirst();
        assertEquals(taxes, sheet.incomeTaxRevenue(), 0.001);
        assertEquals(result.publicWagesByBody().get("earth"), sheet.workforceSalaries(), 0.001);
        assertEquals(wages, sheet.grossPlanetaryProduct(), 0.001);

        var financialLedger = com.spaceconquest.engine.economy.FinancialDebtLedger.empty()
                .recordHouseholdTaxSettlement(result.householdAccounts(), result.incomeTaxByBody(), state.turn())
                .recordPayrollAndWelfare(result.householdAccounts(), result.grossWagesByBody(),
                        result.publicWagesByBody(), result.serviceWagesByBody(), result.welfareByBody(),
                        result.wagesByFacility(), result.payrollSourcesByFacility(), state.turn());
        assertEquals(List.of("HOUSEHOLD_TAX_SETTLEMENT", "PAYROLL_AND_WELFARE"),
                financialLedger.journal().stream().map(batch -> batch.eventType()).toList());
        assertTrue(financialLedger.journal().stream().allMatch(batch -> Math.abs(
                batch.postings().stream().mapToDouble(posting -> posting.debitCredits()).sum()
                        - batch.postings().stream().mapToDouble(posting -> posting.creditCredits()).sum())
                < 0.001));
    }

    @Test
    void householdWellbeingReadsTheBodyLocalServiceCoverage() {
        GameState initial = state(25);
        var serviceAccount = ServiceDeliveryRecord.empty("earth")
                .settle(25, 0, 0, 0, 1, 1, 3, initial.turn() + 1);
        GameState withServiceRecord = initial.toBuilder().businessLedger(
                initial.businessLedger().withServiceDeliveryRecord("earth", serviceAccount)).build();

        var result = processor.process(withServiceRecord, List.of(human()));

        assertTrue(result.householdAccounts().stream().allMatch(account ->
                Math.abs(account.wellbeing().generalServiceSatisfaction() - 0.25) < 1e-9));
    }

    @Test
    void unobservedServiceCoverageUsesScenarioPolicyUntilFirstSettlement() {
        var result = processor.process(state(25), List.of(human()));
        double expected = ServiceSectorPolicy.load().unobservedServiceCoverage();

        assertTrue(result.householdAccounts().stream().allMatch(account ->
                Math.abs(account.wellbeing().generalServiceSatisfaction() - expected) < 1e-9));
        double settledCoverage = result.businessLedger().serviceCoverageRatio("earth");
        assertTrue(settledCoverage > 0 && settledCoverage <= expected,
                "First settlement may deliver below the opening target when workers or local inputs are short");
    }

    @Test
    void serviceReceiptBreakdownResetsOnAQuietDayWithoutRetainingCash() {
        GameState base = state(10);
        GameState initial = base.toBuilder().turn(2).businessLedger(
                base.businessLedger().withServiceDeliveryRecord("earth",
                        ServiceDeliveryRecord.empty("earth").receivePayments(20, 10, 5, 1))).build();

        var result = processor.process(initial, List.of(human()));
        ServiceDeliveryRecord service = result.businessLedger().serviceDeliveryRecord("earth");

        assertEquals(0, service.householdReceiptsCredits(), 1e-9);
        assertEquals(0, service.publicReceiptsCredits(), 1e-9);
        assertEquals(0, service.factoryReceiptsCredits(), 1e-9);
    }

    @Test
    void serviceWorkerPayrollIsRecordedWithoutAProviderCashBalance() {
        GameState base = state(25).toBuilder().turn(2).build();
        ServiceDeliveryRecord opening = ServiceDeliveryRecord.empty("earth")
                .settle(0, 0, 0, 0, 0, 0, 0, 1)
                .receivePayments(10_000, 0, 0,
                        Map.of("basic", new com.spaceconquest.engine.economy.ServiceCategoryReceipt(
                                10_000, 0, 0)), 1);
        GameState initial = base.toBuilder().businessLedger(
                base.businessLedger().withServiceDeliveryRecord("earth", opening)).build();

        var result = processor.process(initial, List.of(human()));
        ServiceDeliveryRecord service = result.businessLedger().serviceDeliveryRecord("earth");
        long workers = result.householdAccounts().stream().mapToLong(account ->
                account.employment().serviceWorkers()).sum();
        var serviceCategories = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load();
        double payroll = result.householdAccounts().stream()
                .filter(account -> account.employment().serviceWorkers() > 0)
                .mapToDouble(account -> account.employment().serviceWorkers()
                        * serviceCategories.categories().get(serviceCategories
                        .categoryForProfession(account.professionId())).dailyCashWageCredits()).sum();

        assertTrue(workers > 0);
        assertEquals(workers, service.paidWorkers());
        assertEquals(payroll, service.payrollCredits(), 1e-9);
    }

    @Test
    void servicePaidPositionsAreCappedByActualOpeningReceipts() {
        GameState base = state(25).toBuilder().turn(2).build();
        double openingCash = 1_000.0;
        ServiceDeliveryRecord opening = ServiceDeliveryRecord.empty("earth")
                .settle(0, 0, 0, 0, 0, 0, 0, 1)
                .receivePayments(0, 0, openingCash,
                        Map.of("basic", new com.spaceconquest.engine.economy.ServiceCategoryReceipt(
                                0, 0, openingCash)), 1);
        GameState initial = base.toBuilder().businessLedger(base.businessLedger()
                .withServiceDeliveryRecord("earth", opening)).build();

        var result = processor.process(initial, List.of(human()));
        ServiceDeliveryRecord service = result.businessLedger().serviceDeliveryRecord("earth");
        long paidServiceWorkers = result.householdAccounts().stream()
                .mapToLong(account -> account.employment().serviceWorkers()).sum();
        assertTrue(paidServiceWorkers > 0);
        assertEquals(paidServiceWorkers, service.paidWorkers());
        assertTrue(service.payrollCredits() + service.consumerGoodsInputCredits() <= openingCash + 1e-8);
    }

    @Test
    void serviceOutputBuysConsumerGoodsLocallyAndRecordsPartialCoverage() {
        GameState base = state(25).toBuilder().turn(2).build();
        var hub = base.commercialHubs().getFirst();
        var goods = hub.activeOrders().get("consumer_goods");
        var stockedHub = hub.withMaterialInventory(base.turn(),
                hub.currentStoredWeightKg() + 10_000, "consumer_goods",
                new MarketOrder("consumer_goods", 10_000, goods.demandKg(), goods.pricePerKg(), 0));
        ServiceDeliveryRecord opening = ServiceDeliveryRecord.empty("earth")
                .settle(0, 0, 0, 0, 0, 0, 0, 1)
                .receivePayments(10_000, 0, 0,
                        Map.of("basic", new com.spaceconquest.engine.economy.ServiceCategoryReceipt(
                                10_000, 0, 0)), 1);
        GameState initial = base.toBuilder().commercialHubs(List.of(stockedHub))
                .businessLedger(base.businessLedger().withServiceDeliveryRecord("earth", opening)).build();

        var result = processor.process(initial, List.of(human()));
        ServiceDeliveryRecord service = result.businessLedger().serviceDeliveryRecord("earth");

        assertTrue(service.paidWorkers() > 0);
        assertTrue(service.consumerGoodsInputCredits() > 0);
        assertTrue(service.deliveredServiceUnits() > 0);
        assertTrue(service.coverage() > 0 && service.coverage() <= 1);
        assertTrue(result.commercialHubs().getFirst().activeOrders().get("consumer_goods").supplyKg()
                < 10_000);
    }

    @Test
    void unpaidIdleFactoryDoesNotKeepLastTurnsServiceRequirement() {
        GameState base = state(25);
        Corporation original = base.corporations().getFirst();
        Corporation insolvent = new Corporation(original.id(), original.name(), original.empireId(),
                original.headquartersEntityId(), original.marketOrientation(), 0.0,
                original.ownedFacilityIds(), original.ownedShipIds(), original.claimedVeinIds());
        GameState initial = base.toBuilder().turn(2).corporations(List.of(insolvent))
                .industryAccounts(List.of(IndustryAccount.empty("farm").withPaidWorkers(20))).build();

        var result = processor.process(initial, List.of(human()));
        var support = com.spaceconquest.engine.economy.PublicSectorServicePolicy.load();
        double publicSupportUnits = result.householdAccounts().stream().mapToDouble(account -> {
            String sector = support.sectorForProfession(account.professionId());
            return sector == null ? 0 : support.dailyUnits(sector, account.employment().publicWorkers());
        }).sum();
        double expected = ServiceSectorPolicy.load().dailyRequiredServiceUnits(1_000) + publicSupportUnits;

        assertEquals(0, result.paidWorkersByFacility().getOrDefault("farm", -1));
        assertEquals(expected, result.businessLedger().serviceDeliveryRecord("earth")
                .requiredServiceUnits(), 1e-8);
    }

    @Test
    void fundedServiceStaffingDoesNotGrowWhenOpeningWorkforceAlreadyExceedsDemand() {
        GameState base = state(25);
        var serviceFunds = ServiceDeliveryRecord.empty("earth")
                .receivePayments(0, 0, 100_000, base.turn());
        GameState initial = base.toBuilder().businessLedger(base.businessLedger()
                .withServiceDeliveryRecord("earth", serviceFunds)).build();
        long startingServiceWorkers = new Population("human", Map.of(25, 1_000L))
                .toDemographics("earth", "sol", ColonyFocus.BALANCED).cohorts().stream()
                .filter(cohort -> "service_worker".equals(cohort.professionId()))
                .mapToLong(com.spaceconquest.engine.demographics.CitizenCohort::headcount).sum();

        var firstDay = processor.process(initial, List.of(human()));
        long firstDayServiceWorkers = serviceWorkers(firstDay.householdAccounts());

        assertTrue(firstDayServiceWorkers <= startingServiceWorkers,
                "The opening service workforce already exceeds modeled operational demand");
        assertTrue(firstDayServiceWorkers < 1_000,
                "Funded service vacancies should not move the whole population in one day");

        GameState nextDay = initial.toBuilder().turn(initial.turn() + 1)
                .householdAccounts(firstDay.householdAccounts())
                .businessLedger(firstDay.businessLedger()).build();
        var secondDay = processor.process(nextDay, List.of(human()));
        long secondDayServiceWorkers = serviceWorkers(secondDay.householdAccounts());

        assertTrue(secondDayServiceWorkers <= firstDayServiceWorkers,
                "Workers should not be retrained into an already overfilled service category");
        assertTrue(secondDayServiceWorkers < 1_000,
                "Repeated daily retraining must not exceed the available population");
    }

    private long serviceWorkers(List<HouseholdAccount> accounts) {
        return accounts.stream().filter(account -> "service_worker".equals(account.professionId()))
                .mapToLong(HouseholdAccount::headcount).sum();
    }

    @Test
    void publicServiceFundingIsCappedByBothRequirementAndAvailableMunicipalSpending() {
        GameState state = state(25);
        var economy = state.systemEconomies().getFirst().withHouseholdServiceRequirementShare(0.60);
        state = state.withSystemEconomies(List.of(economy));
        var households = processor.process(state, List.of(human()));
        var municipal = new PlanetaryMunicipalProcessor().processMunicipalFinances(state, households);
        double required = PublicSectorBudgetRequirements.residentPublicServiceRequirement(null, "earth",
                1_000, 0.60);
        double funded = municipal.publicServicePaymentsByBody().getOrDefault("earth", 0.0);

        var sheet = municipal.balanceSheets().getFirst();
        double available = Math.max(0.0, sheet.publicSectorFundingCredits()
                - sheet.publicIndustrySubsidiesCredits());
        double transportNeed = PlanetaryTransportPolicy.planetarySurfacePopulation(state, "sol")
                * PlanetaryTransportPolicy.fullTransportCostPerResidentDay("earth", state.commercialHubs(),
                state.systemEconomies().getFirst().transportBiofuelShare())
                * PlanetaryTransportPolicy.effectivePublicTransportShare(state, "earth");
        double fundedAfterTransport = Math.min(required,
                Math.max(0.0, available - Math.min(available, transportNeed)));
        double transportFunded = municipal.publicTransportPaymentsByBody().getOrDefault("earth", 0.0);
        assertEquals(fundedAfterTransport, funded, 1e-8);
        assertEquals(Math.min(available, transportNeed), transportFunded, 1e-8);
        assertTrue(funded + transportFunded <= available + 1e-8,
                "public transport and general services must share the funded municipal allocation");
        assertTrue(funded <= municipal.balanceSheets().getFirst().publicSectorFundingCredits());
    }

    @Test
    void orbitalResidentsFormHouseholdsAndBuyFromTheirStationHub() {
        GameState initial = state(25);
        StationModule habitation = new StationModule("hab", "Habitation",
                StationModule.TYPE_HABITATION, 6, 12_000, 30, 0, Map.of(),
                "technician", 3, true);
        OrbitalStation station = new OrbitalStation("station", "Orbital home", "sol", "earth",
                "empire", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40, List.of(habitation),
                Map.of(), 0, 30, 0, 0, 100, 100, "steel", 1, true,
                List.of(new Population("human", Map.of(25, 200L))));
        CommercialHub orbitalHub = new CommercialHub("station_market", station.id(), 0,
                50_000, 2_000, 10, Map.of("food_matrix", new MarketOrder("food_matrix",
                1_000, 0, 1, 0), "oxygen_gas", new MarketOrder("oxygen_gas", 1_000,
                0, 1, 0), "consumer_goods", new MarketOrder("consumer_goods", 1_000,
                0, 2, 0), "luxury_goods", new MarketOrder("luxury_goods", 1_000,
                0, 5, 0)));
        GameState populated = initial.toBuilder().orbitalStations(List.of(station))
                .commercialHubs(List.of(initial.commercialHubs().getFirst(), orbitalHub)).build();

        var result = processor.process(populated, List.of(human()));
        assertEquals(200, result.householdAccounts().stream()
                .filter(account -> "station".equals(account.bodyId()))
                .mapToLong(HouseholdAccount::headcount).sum());
        assertTrue(result.householdAccounts().stream().filter(account ->
                "station".equals(account.bodyId())).mapToDouble(HouseholdAccount::marketSpendingCredits)
                .sum() > 0.0);
        assertTrue(result.marketAccounts().stream().anyMatch(account ->
                "station_market".equals(account.hubId())
                        && account.unsettledSalesCredits() > 0.0));
    }

    @Test
    void orbitalResidentsConsumeDeliveredCargoWithoutAStationMarket() {
        GameState initial = state(25);
        Population residents = new Population("human", Map.of(25, 200L));
        Map<String, Double> dailyNeeds = new PopulationProcessor()
                .calculateDailyMarketRequirements(residents.totalCount(), human(), "none", true);
        Map<String, Double> provisions = new java.util.HashMap<>();
        dailyNeeds.forEach((material, kg) -> provisions.put(material, kg * 2));
        StationModule storage = new StationModule("provisions", "Provisions storage",
                StationModule.TYPE_STORAGE, 2, 1500, 0, 0, Map.of(), "", 0, true,
                0, 0, 3000, 0, 0, 0, 0, null, null, null);
        OrbitalStation station = new OrbitalStation("station", "Orbital home", "sol", "earth",
                "empire", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40, List.of(storage), provisions,
                0, 0, 0, 0, 100, 100, "steel", 1, true, List.of(residents));
        GameState populated = initial.toBuilder().orbitalStations(List.of(station)).build();

        var result = processor.process(populated, List.of(human()));
        OrbitalStation supplied = result.orbitalStations().getFirst();
        var account = result.householdAccounts().stream()
                .filter(item -> station.id().equals(item.bodyId())).findFirst().orElseThrow();

        assertTrue(account.unmetBasicKg().isEmpty());
        assertEquals(dailyNeeds.values().stream().mapToDouble(Double::doubleValue).sum(),
                supplied.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertFalse(result.commercialHubs().stream().anyMatch(hub -> station.id().equals(hub.entityId())));
    }

    @Test
    void orbitalHouseholdsDoNotPayPlanetaryTransportFares() {
        GameState initial = state(25);
        Population residents = new Population("human", Map.of(25, 600L));
        Map<String, Double> provisions = new PopulationProcessor()
                .calculateDailyMarketRequirements(residents.totalCount(), human(), "none", true);
        StationModule storage = new StationModule("provisions", "Provisions storage",
                StationModule.TYPE_STORAGE, 2, 1500, 0, 0, Map.of(), "", 0, true,
                0, 0, 3000, 0, 0, 0, 0, null, null, null);
        OrbitalStation station = new OrbitalStation("station", "Orbital home", "sol", "earth",
                "empire", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40, List.of(storage), provisions,
                0, 0, 0, 0, 100, 100, "steel", 1, true, List.of(residents));
        GameState populated = initial.toBuilder().orbitalStations(List.of(station)).build();

        var result = processor.process(populated, List.of(human()));
        var account = result.householdAccounts().stream()
                .filter(item -> station.id().equals(item.bodyId())).findFirst().orElseThrow();

        assertEquals(0.0, account.transportSpendingCredits(), 1e-9);
    }

    @Test
    void orbitalLifeSupportMaintainsPersistentCabinFromDeliveredGas() {
        GameState initial = state(25);
        Population residents = new Population("human", Map.of(25, 600L));
        Map<String, Double> dailyNeeds = new PopulationProcessor()
                .calculateDailyMarketRequirements(residents.totalCount(), human(), "none", true);
        var lifeSupport = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_life_support").module().withPayroll(6, 0);
        var habitation = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_habitation_block").module();
        Map<String, Double> provisions = new java.util.HashMap<>();
        dailyNeeds.forEach((material, kg) -> provisions.put(material, kg * 2));
        provisions.put("nitrogen_gas", 10_000.0);
        provisions.put("oxygen_gas", 5_000.0);
        StationModule storage = new StationModule("provisions", "Provisions storage",
                StationModule.TYPE_STORAGE, 2, 1500, 0, 0, Map.of(), "", 0, true,
                0, 0, 30000, 0, 0, 0, 0, null, null, null);
        OrbitalStation station = new OrbitalStation("station", "Orbital home", "sol", "earth",
                "empire", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40, List.of(lifeSupport, storage, habitation), provisions,
                0, 0, 0, 0, 100, 100, "steel", 1, true, List.of(residents));
        GameState populated = initial.toBuilder().orbitalStations(List.of(station)).build();

        var result = processor.process(populated, List.of(human()));
        OrbitalStation supplied = result.orbitalStations().getFirst();
        Map<String, Double> remaining = supplied.storedCargoKg();
        Map<String, Double> cabin = supplied.cabinAtmosphereByProfile().get("oxygen").gasKg();
        assertEquals(9000.0, cabin.get("nitrogen_gas"), 1e-6);
        assertEquals(2400.0, cabin.get("oxygen_gas"), 1e-6);
        assertEquals(10_000 - 9000 - 15.8 * 600 / 1000.0,
                remaining.get("nitrogen_gas"), 1e-6);
        assertEquals(5_000 - 2400 - 4.2 * 600 / 1000.0 - dailyNeeds.get("oxygen_gas"),
                remaining.get("oxygen_gas"), 1e-6);
        double stationWaterPurchasedKg = result.householdAccounts().stream()
                .filter(account -> station.id().equals(account.bodyId()))
                .mapToDouble(account -> account.water().purchasedKg()).sum();
        double stationWastewaterKg = result.householdAccounts().stream()
                .filter(account -> station.id().equals(account.bodyId()))
                .mapToDouble(account -> account.water().wastewater().massKg("household_wastewater")).sum();
        assertEquals(com.spaceconquest.engine.economy.HouseholdWaterPolicy.load().requiredOrbitalKg(600, human()),
                stationWaterPurchasedKg, 1e-6);
        assertEquals(stationWaterPurchasedKg, stationWastewaterKg, 1e-6,
                "station life support captures the full consumed water stream");

        GameState readyForRecovery = populated.toBuilder().orbitalStations(result.orbitalStations())
                .householdAccounts(result.householdAccounts()).build();
        GameState reclaimed = new com.spaceconquest.engine.macrostructure.OrbitalHouseholdWaterRecoveryProcessor()
                .process(readyForRecovery);
        OrbitalStation reclaimedStation = reclaimed.orbitalStations().getFirst();
        assertEquals(1_528.8, reclaimedStation.storedCargoKg().get("purified_water")
                - remaining.get("purified_water"), 1e-6);
        assertEquals(31.2, reclaimedStation.storedCargoKg().get("household_wastewater_residue"), 1e-6);
        assertEquals(0, reclaimed.householdAccounts().stream()
                .filter(account -> station.id().equals(account.bodyId()))
                .mapToDouble(account -> account.water().wastewater().massKg("household_wastewater")).sum(), 1e-6);
    }

    @Test
    void orbitalCabinBelowMinimumPressureReportsAtmosphereShortage() {
        GameState initial = state(25);
        Population residents = new Population("human", Map.of(25, 200L));
        var lifeSupport = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_life_support").module().withPayroll(6, 0);
        var habitation = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_habitation_block").module();
        OrbitalStation station = new OrbitalStation("station", "Orbital home", "sol", "earth",
                "empire", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40, List.of(lifeSupport, habitation), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, true, List.of(residents));
        var plan = com.spaceconquest.engine.macrostructure.OrbitalAtmospherePolicy
                .plans(station, List.of(residents), Map.of("human", human())).get("oxygen");
        assertEquals(800.0, plan.targetGasKg().get("oxygen_gas"), 1e-6);

        var result = processor.process(initial.toBuilder().orbitalStations(List.of(station)).build(), List.of(human()));
        double unmetOxygen = result.householdAccounts().stream().filter(item -> station.id().equals(item.bodyId()))
                .mapToDouble(item -> item.unmetBasicKg().getOrDefault("oxygen_gas", 0.0)).sum();

        assertTrue(unmetOxygen > 168.0);
        assertTrue(result.orbitalStations().getFirst().cabinAtmosphereByProfile().get("oxygen")
                .gasKg().isEmpty());
    }

    @Test
    void orbitalShipyardModulesHireWorkersAndPersistPayrollHeadcount() {
        GameState initial = state(25);
        StationModule grid = new StationModule("yard_grid", "Shipyard grid",
                StationModule.TYPE_SHIPYARD_GRID, 10, 20_000, 100, 0, Map.of(),
                "industrial_worker", 20, true);
        OrbitalStation station = new OrbitalStation("yard_station", "Orbital yard", "sol", "earth",
                "empire", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 30, List.of(grid),
                Map.of(), 100, 100, 0, 0, 100, 100, "steel", 1, true,
                List.of(new Population("human", Map.of(25, 200L))));
        HouseholdAccount workers = new HouseholdAccount("yard_station", "sol", "empire", "human",
                "industrial_worker", 200, 1_000, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), new HouseholdEmployment(200, 0, 0, 0));
        GameState populated = initial.toBuilder().orbitalStations(List.of(station))
                .householdAccounts(List.of(workers)).build();

        HouseholdEconomyProcessor.TurnResult payroll = processor.process(populated, List.of(human()));
        StationModule paidGrid = payroll.orbitalStations().getFirst().modules().getFirst();
        assertTrue(paidGrid.paidWorkers() > 0);
        assertTrue(paidGrid.dailyWageCostsCredits() > 0.0);
        assertEquals(paidGrid.paidWorkers(), payroll.paidWorkersByFacility().get("yard_grid"));

        GameState settled = populated.toBuilder().orbitalStations(payroll.orbitalStations())
                .industryAccounts(payroll.industryAccounts()).empires(payroll.empires()).build();
        ShipyardWorkCapacity.Profile profile = ShipyardWorkCapacity.forYard(
                settled, "empire", "sol", "yard_station");
        assertEquals(Math.min(100.0, paidGrid.paidWorkers() * 5.0), profile.workPerDay(), 0.001);
    }

    @Test
    void declaredOrbitalJobsRequireFundedPayrollWithoutShipConstructionCapability() {
        var initial = state(25);
        var workshop = com.spaceconquest.engine.ship.BaseRepairCatalog.module().withPayroll(2, 0);
        var station = new OrbitalStation("workshop", "Workshop", "sol", "earth", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 30, List.of(workshop), Map.of(),
                100, 50, 0, 0, 100, 100, "steel", 1, true,
                List.of(new Population("human", Map.of(25, 200L))));
        var workers = new HouseholdAccount(station.id(), "sol", "empire", "human", "engineer",
                200, 1000, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), new HouseholdEmployment(200, 0, 0, 0));
        var staffed = initial.toBuilder().orbitalStations(List.of(station)).householdAccounts(List.of(workers)).build();
        var payroll = processor.process(staffed, List.of(human()));
        var paid = payroll.orbitalStations().getFirst().modules().getFirst();
        assertEquals(2, paid.paidWorkers());
        assertTrue(paid.dailyWageCostsCredits() > 0);
        assertEquals(paid.dailyWageCostsCredits(), payroll.wagesByFacility().get(workshop.id()));
        var owner = initial.empires().getFirst();
        var bankrupt = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 0,
                owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds());
        var unpaid = processor.process(staffed.withEmpires(List.of(bankrupt)), List.of(human()))
                .orbitalStations().getFirst().modules().getFirst();
        assertEquals(0, unpaid.paidWorkers());
        assertEquals(0, unpaid.dailyWageCostsCredits());
    }

    @Test
    void orbitalYardPayrollUsesResearchedStaffingReductions() {
        GameState initial = state(25);
        Empire original = initial.empires().getFirst();
        Empire researched = new Empire(original.id(), original.name(), original.raceId(),
                original.societyStructure(), original.treasuryCredits(), original.corporateTaxRate(),
                original.controlledSystemIds(), original.ministries(),
                original.systemGovernorAssignments(), List.of(
                ShipyardWorkCapacity.TECH_AUTOMATED_ASSEMBLY,
                ShipyardWorkCapacity.TECH_CYBERNETIC_WORKFORCE), original.activeShipDesignIds());
        StationModule grid = new StationModule("researched_grid", "Shipyard grid",
                StationModule.TYPE_SHIPYARD_GRID, 10, 20_000, 100, 0, Map.of(),
                "industrial_worker", 20, true);
        List<StationModule> modules = new java.util.ArrayList<>(List.of(grid));
        for (int index = 0; index < 4; index++) {
            modules.add(new StationModule("assembly_" + index, "Component assembly",
                    StationModule.TYPE_COMPONENT_ASSEMBLY, 1, 1_000, 1, 0, Map.of(),
                    "industrial_worker", 1, true));
        }
        OrbitalStation station = new OrbitalStation("researched_station", "Orbital yard", "sol", "earth",
                "empire", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 30, modules,
                Map.of(), 100, 100, 0, 0, 100, 100, "steel", 1, true,
                List.of(new Population("human", Map.of(25, 200L))));
        HouseholdAccount workers = new HouseholdAccount(station.id(), "sol", "empire", "human",
                "industrial_worker", 200, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), new HouseholdEmployment(200, 0, 0, 0));
        GameState populated = initial.toBuilder().empires(List.of(researched))
                .orbitalStations(List.of(station)).householdAccounts(List.of(workers)).build();

        var payroll = processor.process(populated, List.of(human()));
        StationModule paidGrid = payroll.orbitalStations().getFirst().modules().getFirst();
        assertEquals(12, paidGrid.paidWorkers());
        assertEquals(300.0, paidGrid.dailyWageCostsCredits(), 0.001);
        assertEquals(16, modules.stream().mapToInt(module -> payroll.paidWorkersByFacility()
                .getOrDefault(module.id(), 0)).sum());
        assertEquals(400.0, modules.stream().mapToDouble(module -> payroll.wagesByFacility()
                .getOrDefault(module.id(), 0.0)).sum(), 0.001);
        GameState settled = populated.toBuilder().orbitalStations(payroll.orbitalStations())
                .empires(payroll.empires()).build();
        ShipyardWorkCapacity.Profile profile = ShipyardWorkCapacity.forYard(
                settled, "empire", "sol", station.id());
        assertEquals(16, profile.staffingByProfession().get("industrial_worker").requiredWorkers());
        assertTrue(profile.isFullyStaffed());
        assertEquals(375.0, profile.workPerDay(), 0.001);
    }

    @Test
    void orbitalShipyardCapacityFallsWhenPayrollFundsOrLocalWorkersAreLimited() {
        GameState initial = state(25);
        StationModule grid = new StationModule("limited_grid", "Shipyard grid",
                StationModule.TYPE_SHIPYARD_GRID, 10, 20_000, 100, 0, Map.of(),
                "industrial_worker", 20, true);
        OrbitalStation station = new OrbitalStation("limited_station", "Orbital yard", "sol", "earth",
                "empire", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 30, List.of(grid),
                Map.of(), 100, 100, 0, 0, 100, 100, "steel", 1, true,
                List.of(new Population("human", Map.of(25, 200L))));
        HouseholdAccount workers = new HouseholdAccount("limited_station", "sol", "empire", "human",
                "industrial_worker", 200, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), new HouseholdEmployment(200, 0, 0, 0));
        Empire original = initial.empires().getFirst();
        Empire lowFunds = new Empire(original.id(), original.name(), original.raceId(),
                original.societyStructure(), 25, original.corporateTaxRate(),
                original.controlledSystemIds(), original.ministries(),
                original.systemGovernorAssignments(), original.unlockedTechIds(),
                original.activeShipDesignIds());
        GameState underfunded = initial.toBuilder().empires(List.of(lowFunds))
                .orbitalStations(List.of(station)).householdAccounts(List.of(workers)).build();

        var limitedPayroll = processor.process(underfunded, List.of(human()));
        StationModule limitedGrid = limitedPayroll.orbitalStations().getFirst().modules().getFirst();
        assertEquals(1, limitedGrid.paidWorkers());
        assertEquals(25.0, limitedGrid.dailyWageCostsCredits(), 0.001);
        GameState limitedState = underfunded.toBuilder()
                .orbitalStations(limitedPayroll.orbitalStations()).empires(limitedPayroll.empires()).build();
        ShipyardWorkCapacity.Profile limitedCapacity = ShipyardWorkCapacity.forYard(
                limitedState, "empire", "sol", station.id());
        assertEquals(5.0, limitedCapacity.workPerDay(), 0.001);
        assertFalse(limitedCapacity.isFullyStaffed());

        Empire restoredFunds = new Empire(original.id(), original.name(), original.raceId(),
                original.societyStructure(), 1_000, original.corporateTaxRate(),
                original.controlledSystemIds(), original.ministries(),
                original.systemGovernorAssignments(), original.unlockedTechIds(),
                original.activeShipDesignIds());
        GameState recoveredFunding = limitedState.toBuilder().empires(List.of(restoredFunds))
                .householdAccounts(limitedPayroll.householdAccounts()).build();
        var recoveredPayroll = processor.process(recoveredFunding, List.of(human()));
        StationModule recoveredGrid = recoveredPayroll.orbitalStations().getFirst().modules().getFirst();
        assertEquals(20, recoveredGrid.paidWorkers());
        assertEquals(500.0, recoveredGrid.dailyWageCostsCredits(), 0.001);
        GameState recoveredState = recoveredFunding.toBuilder()
                .orbitalStations(recoveredPayroll.orbitalStations())
                .empires(recoveredPayroll.empires()).build();
        assertEquals(100.0, ShipyardWorkCapacity.forYard(
                recoveredState, "empire", "sol", station.id()).workPerDay(), 0.001);

        OrbitalStation smallPopulationStation = new OrbitalStation(station.id(), station.name(),
                station.systemId(), station.planetOrbitId(), station.ownerEntityId(), station.ownershipType(),
                station.totalSlots(), station.modules(), station.storedCargoKg(),
                station.currentPowerGenerationKw(), station.currentPowerDemandKw(),
                station.currentShieldHealth(), station.maxShieldHealth(), station.currentHullHealth(),
                station.maxHullHealth(), station.armorMaterialId(), station.armorThicknessCm(),
                station.isOperational(), List.of(new Population("human", Map.of(25, 2L))));
        HouseholdAccount twoWorkers = new HouseholdAccount("limited_station", "sol", "empire", "human",
                "industrial_worker", 2, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), new HouseholdEmployment(2, 0, 0, 0));
        GameState shortLabor = initial.toBuilder().orbitalStations(List.of(smallPopulationStation))
                .householdAccounts(List.of(twoWorkers)).build();
        var laborPayroll = processor.process(shortLabor, List.of(human()));
        StationModule laborLimitedGrid = laborPayroll.orbitalStations().getFirst().modules().getFirst();
        assertEquals(2, laborLimitedGrid.paidWorkers());
        assertEquals(50.0, laborLimitedGrid.dailyWageCostsCredits(), 0.001);
        GameState laborLimitedState = shortLabor.toBuilder()
                .orbitalStations(laborPayroll.orbitalStations()).empires(laborPayroll.empires()).build();
        assertEquals(10.0, ShipyardWorkCapacity.forYard(
                laborLimitedState, "empire", "sol", station.id()).workPerDay(), 0.001);
    }

    @Test
    void eachPublicProfessionIsPaidWithinItsSectorAllocation() {
        GameState state = state(25);
        SystemEconomy economy = state.systemEconomies().getFirst();
        var accounts = processor.process(state, List.of(human())).householdAccounts();
        double budget = economy.totalBudgetCredits();

        assertTrue(publicWages(accounts, "teacher", "scientist")
                <= budget * economy.educationAllocation() + 0.001);
        assertTrue(publicWages(accounts, "police")
                <= budget * economy.lawAndOrderAllocation() + 0.001);
        assertTrue(publicWages(accounts, "medical_worker")
                <= budget * economy.healthAndWelfareAllocation() + 0.001);
        assertTrue(publicWages(accounts, "engineer", "technician")
                <= budget * economy.infrastructureAllocation() + 0.001);
        assertTrue(publicWages(accounts, "soldier")
                <= budget * economy.planetaryMilitiasAllocation() + 0.001);
    }

    @Test
    void dailyAccountsRecordFilledJobsAndUnemployment() {
        var accounts = processor.process(state(25), List.of(human())).householdAccounts();
        assertTrue(accounts.stream().anyMatch(account -> account.employment().workingAge() > 0));
        assertTrue(accounts.stream().anyMatch(account -> account.employment().unemployedWorkers() > 0));
        assertTrue(accounts.stream().allMatch(account -> account.employment().workingAge()
                == account.employment().publicWorkers() + account.employment().industryWorkers()
                        + account.employment().serviceWorkers() + account.employment().artisanWorkers()
                        + account.employment().unemployedWorkers()
                        + account.employment().outsideLaborForceWorkers()));
    }

    @Test
    void stateIndustryPaysItsWorkersFromFacilityBalance() {
        GameState initial = state(25);
        IndustrialFacility farm = new IndustrialFacility("farm", "earth", "farming", "empire",
                IndustrialFacility.PUBLIC_STATE, 1, 10, "farmer", false, 0.0);
        GameState state = initial.toBuilder().industrialFacilities(List.of(farm))
                .industryAccounts(List.of(IndustryAccount.empty("farm").withOperatingCash(100.0)))
                .build();

        var result = processor.process(state, List.of(human()));
        double wages = result.wagesByFacility().get("farm");
        assertTrue(wages > 0.0);
        assertEquals(100.0 - wages, result.industryAccounts().getFirst().operatingCashCredits(), 0.001);
        assertEquals(1_000.0, result.empires().getFirst().treasuryCredits(), 0.001);
        assertEquals(processor.process(initial, List.of(human())).publicWagesByBody().get("earth"),
                result.publicWagesByBody().get("earth"), 0.001);
    }

    private double publicWages(List<HouseholdAccount> accounts, String... professions) {
        return accounts.stream().filter(account -> List.of(professions).contains(account.professionId()))
                .mapToDouble(HouseholdAccount::wageIncomeCredits).sum();
    }

    @Test
    void savingsAndUnsoldStockCarryIntoNextDay() {
        GameState first = state(25);
        var dayOne = processor.process(first, List.of(human()));
        GameState second = first.toBuilder()
                .householdAccounts(dayOne.householdAccounts())
                .marketAccounts(dayOne.marketAccounts())
                .commercialHubs(dayOne.commercialHubs())
                .corporations(dayOne.corporations())
                .build();
        var dayTwo = processor.process(second, List.of(human()));

        assertTrue(dayTwo.marketAccounts().getFirst().unsettledSalesCredits()
                >= dayOne.marketAccounts().getFirst().unsettledSalesCredits());
        assertTrue(dayTwo.commercialHubs().getFirst().activeOrders().get("food_matrix").supplyKg()
                <= dayOne.commercialHubs().getFirst().activeOrders().get("food_matrix").supplyKg());
        assertTrue(dayTwo.commercialHubs().getFirst().activeOrders().values().stream()
                .allMatch(order -> order.supplyKg() >= 0.0));
        assertTrue(dayTwo.householdAccounts().stream().allMatch(account -> account.savingsCredits() >= 0.0));
    }

    @Test
    void childrenWithoutIncomeReceiveBasicWelfareWithoutPayingTax() {
        GameState state = state(10);
        var result = processor.process(state, List.of(human()));

        assertEquals(0.0, result.incomeTaxByBody().get("earth"), 0.001);
        assertTrue(result.householdAccounts().stream().allMatch(account -> account.wageIncomeCredits() == 0.0));
        // The configured 0.5% hub margin makes the 300-credit basic basket cost 301.5.
        assertEquals(301.5, result.welfareByBody().get("earth"), 0.001);
        assertEquals(301.5, result.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::marketSpendingCredits).sum(), 0.001);
        assertTrue(result.householdAccounts().stream().allMatch(account -> account.unmetBasicKg().keySet()
                .stream().allMatch("food_matrix"::equals)),
                () -> result.householdAccounts().stream().filter(account -> !account.unmetBasicKg().isEmpty())
                        .map(account -> account.professionId() + ":" + account.unmetBasicKg()).toList().toString());
        assertEquals(0.0, result.commercialHubs().getFirst().activeOrders().get("food_matrix").supplyKg(), 0.001);
    }

    @Test
    void existingSavingsPayForBasicsBeforeWelfareIsGranted() {
        GameState initial = state(10);
        HouseholdAccount group = processor.process(initial, List.of(human())).householdAccounts().getFirst();
        CommercialHub oldHub = initial.commercialHubs().getFirst();
        var stockedOrders = new java.util.HashMap<>(oldHub.activeOrders());
        stockedOrders.put("purified_water", new MarketOrder("purified_water", 172_000, 0, 1, 0));
        stockedOrders.put("food_matrix", new MarketOrder("food_matrix", 1_000, 0, 1, 0));
        CommercialHub stockedHub = new CommercialHub(oldHub.id(), oldHub.entityId(),
                oldHub.transactionTariffRate(), 200_000, 172_600, oldHub.logisticsRangeUnits(), stockedOrders);
        initial = initial.withCommercialHubs(List.of(stockedHub));
        HouseholdAccount saved = new HouseholdAccount("earth", "sol", "empire", "human", group.professionId(),
                group.headcount(), 200_000.0, 0.0, 0.0, 0.0, 0.0, Map.of(), 1.0, 1.0,
                0.0, 0.0, HouseholdWellbeing.healthy(), HouseholdEmployment.none());

        var result = processor.process(initial.withHouseholdAccounts(List.of(saved)), List.of(human()));
        HouseholdAccount supported = result.householdAccounts().stream()
                .filter(account -> group.key().equals(account.key())).findFirst().orElseThrow();
        assertEquals(0.0, supported.welfareIncomeCredits(), 0.001);
        assertTrue(supported.unmetBasicKg().isEmpty());
        assertTrue(supported.savingsCredits() < 200_000.0);
    }

    @Test
    void welfareBeyondHealthAllocationAccumulatesAsLocalDebt() {
        GameState initial = state(10);
        CommercialHub oldHub = initial.commercialHubs().getFirst();
        CommercialHub costlyHub = new CommercialHub(oldHub.id(), oldHub.entityId(),
                oldHub.transactionTariffRate(), oldHub.storageCapacityKg(),
                oldHub.currentStoredWeightKg(), oldHub.logisticsRangeUnits(),
                Map.of("food_matrix", new MarketOrder("food_matrix", 100.0, 100.0, 20.0, 0.0)));
        GameState state = initial.withCommercialHubs(List.of(costlyHub));
        var households = processor.process(state, List.of(human()));
        PlanetaryMunicipalProcessor municipal = new PlanetaryMunicipalProcessor();
        PlanetaryBalanceSheet first = municipal.processMunicipalFinances(state, households)
                .balanceSheets().getFirst();
        double publicServiceNeed = PublicSectorBudgetRequirements.nonPayrollDeliveryNeed(state, "earth", "sol",
                "empire", 1_000, state.systemEconomies().getFirst());

        // The expensive 2,000-credit basket includes the same configured hub margin.
        assertEquals(2_010.0, households.welfareByBody().get("earth"), 0.001);
        assertEquals(2_010.0, first.publicWelfareExpenditures(), 0.001);
        assertEquals(publicServiceNeed, first.publicSectorFundingCredits(), 0.001);
        assertTrue(first.outstandingDebtCredits() > 0.0);
        PlanetaryBalanceSheet second = municipal.processMunicipalFinances(
                state.toBuilder().planetaryBalanceSheets(List.of(first)).build(), households)
                .balanceSheets().getFirst();
        assertTrue(second.outstandingDebtCredits() > first.outstandingDebtCredits());
    }

    @Test
    void savingsSurviveWhenAGroupTemporarilyDisappears() {
        HouseholdAccount old = new HouseholdAccount("earth", "sol", "empire", "human", "retired",
                100, 75.0, 0.0, 0.0, 0.0, 0.0, Map.of(), 1.0, 1.0, 0.0, 0.0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none());
        GameState state = state(25).withHouseholdAccounts(List.of(old));

        var result = processor.process(state, List.of(human()));
        HouseholdAccount retained = result.householdAccounts().stream()
                .filter(account -> old.key().equals(account.key())).findFirst().orElseThrow();
        assertEquals(0, retained.headcount());
        assertEquals(75.0, retained.savingsCredits(), 0.001);
        double withoutEstate = processor.process(state(25), List.of(human())).householdAccounts().stream()
                .mapToDouble(HouseholdAccount::savingsCredits).sum();
        double withEstate = result.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::savingsCredits).sum();
        assertEquals(75.0, withEstate - withoutEstate, 0.001);
    }

    @Test
    void speciesBuyTheirOwnBasicNutrients() {
        Race rock = new Race("rock", "Rock", "", 1, 1, "Individualist", 9.81, 288,
                "Silicon", "None", 18, 50, "Rock", "Simple", 85);
        var result = processor.process(state(25, "rock"), List.of(rock));

        assertTrue(result.householdAccounts().stream()
                .anyMatch(account -> account.unmetBasicKg().containsKey("silicates")));
        assertEquals(100.0, result.commercialHubs().getFirst().activeOrders()
                .get("food_matrix").supplyKg(), 0.001);
    }

    @Test
    void breathablePlanetResidentsDoNotBuyAmbientOxygen() {
        var result = processor.process(state(25), List.of(human()));

        assertEquals(50.0, result.commercialHubs().getFirst().activeOrders()
                .get("oxygen_gas").supplyKg(), 0.001);
        assertTrue(result.householdAccounts().stream()
                .noneMatch(account -> account.unmetBasicKg().containsKey("oxygen_gas")));
    }

    @Test
    void airlessPlanetResidentsStillNeedPurchasedOxygen() {
        var result = processor.process(state(25, "human", "none"), List.of(human()));

        assertTrue(result.commercialHubs().getFirst().activeOrders()
                .get("oxygen_gas").supplyKg() < 840.0);
    }

    @Test
    void hostileAndTraceAtmospheresDoNotCountAsBreathable() {
        PopulationProcessor nutrients = new PopulationProcessor();
        assertTrue(nutrients.calculateDailyMarketRequirements(1_000, human(), "nitrogen_oxygen")
                .get("oxygen_gas") == null);
        assertEquals(840.0, nutrients.calculateDailyMarketRequirements(1_000, human(), "dense_co2")
                .get("oxygen_gas"), 0.001);
        assertEquals(840.0, nutrients.calculateDailyMarketRequirements(1_000, human(), "trace_oxygen")
                .get("oxygen_gas"), 0.001);
    }

    @Test
    void pensionsReachRetireesAndAreChargedLocally() {
        GameState state = state(80);
        var result = processor.process(state, List.of(human()));
        double welfare = result.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::welfareIncomeCredits).sum();
        double spending = result.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::marketSpendingCredits).sum();
        double savings = result.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::savingsCredits).sum();

        assertEquals(301.5, welfare, 0.001);
        assertEquals(0.0, result.incomeTaxByBody().get("earth"), 0.001);
        assertEquals(welfare, spending + savings, 0.001);
        PlanetaryBalanceSheet sheet = new PlanetaryMunicipalProcessor()
                .processMunicipalFinances(state, result).balanceSheets().getFirst();
        assertEquals(welfare, sheet.publicWelfareExpenditures(), 0.001);
    }

    @Test
    void industrialHouseholdsReserveCreditsForBasicElectricityBeforeOptionalGoods() {
        GameState initial = state(25);
        Empire original = initial.empires().getFirst();
        Empire industrial = new Empire(original.id(), original.name(), original.raceId(),
                original.societyStructure(), original.treasuryCredits(), original.corporateTaxRate(),
                original.controlledSystemIds(), original.ministries(), original.systemGovernorAssignments(),
                List.of("electricity", "industrial_production"), original.activeShipDesignIds());
        var result = processor.process(initial.toBuilder().empires(List.of(industrial)).build(), List.of(human()));

        double unmetElectricity = result.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::unmetBasicElectricityKwh).sum();
        assertEquals(com.spaceconquest.engine.industry.PowerBillingProcessor.householdDemandKwh(industrial, 1_000),
                unmetElectricity, 0.000001);
        assertTrue(result.householdAccounts().stream().allMatch(account ->
                account.savingsCredits() >= 0.0 && account.electricitySpendingCredits() == 0.0));
        assertEquals(0.0, processor.process(initial, List.of(human())).householdAccounts().stream()
                .mapToDouble(HouseholdAccount::unmetBasicElectricityKwh).sum(), 0.000001);
    }

    private GameState state(int age) {
        return state(age, "human");
    }

    private GameState withPreviousArtisanActivity(GameState state, String activity, long workers) {
        var employment = new HouseholdEmployment(1_000, 0, 0, 0, workers, 0.0,
                Map.of(activity, workers));
        var account = new HouseholdAccount("earth", "sol", "empire", "human", "industrial_worker",
                1_000, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment);
        return state.toBuilder().householdAccounts(List.of(account)).build();
    }

    private GameState state(int age, String raceId) {
        return state(age, raceId, "BREATHABLE");
    }

    private GameState state(int age, String raceId, String atmosphere) {
        Population population = new Population(raceId, Map.of(age, 1_000L));
        Planet planet = new Planet("earth", "Earth", "", 1, 9.81, 0, 0, 1,
                "TERRESTRIAL", atmosphere, true, 0.5, List.of(), List.of(), List.of(population));
        SolarSystem system = new SolarSystem("sol", "Sol", "", 0, 0, 0,
                1, 1, "Yellow", List.of(planet), List.of());
        Empire empire = new Empire("empire", "Empire", "human", "Individualist", 1_000.0,
                0.0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        Corporation corporation = new Corporation("corp", "Farm", "empire", "earth",
                "AGRICULTURE", 1_000.0, List.of("farm"), List.of(), List.of());
        IndustrialFacility farm = new IndustrialFacility("farm", "earth", "farming", "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "farmer", false, 0.0);
        CommercialHub hub = new CommercialHub("market", "earth", 0, 1_000, 400, 10,
                Map.of("purified_water", new MarketOrder("purified_water", 200, 0, 1, 0),
                        "food_matrix", new MarketOrder("food_matrix", 100, 0, 1, 0),
                        "oxygen_gas", new MarketOrder("oxygen_gas", 50, 0, 1, 0),
                        "consumer_goods", new MarketOrder("consumer_goods", 5, 0, 2, 0),
                        "luxury_goods", new MarketOrder("luxury_goods", 1, 0, 5, 0)));
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(empire))
                .corporations(List.of(corporation)).industrialFacilities(List.of(farm))
                .commercialHubs(List.of(hub))
                .systemEconomies(List.of(SystemEconomy.createDefault("sol", "empire", 1_000)))
                .build();
    }

    private Race human() {
        return new Race("human", "Human", "", 1, 1, "Individualist", 9.81, 288,
                "Carbon", "Oxygen", 18, 50, "Organic", "Simple", 85);
    }
}

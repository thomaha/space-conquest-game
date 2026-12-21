package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class BusinessSettlementTest {
    @TempDir Path directory;
    private GameState transaction(double cash) throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var firm = state.corporations().getFirst();
        String bodyId = state.solarSystems().getFirst().planets().getFirst().id();
        var serviceAccount = ServiceDeliveryRecord.empty(bodyId).settle(100, 20, 30, 15, 90,
                4, 30, 10, state.turn());
        return state.toBuilder().industrialFacilities(List.of(state.industrialFacilities().getFirst())).corporations(List.of(new Corporation(firm.id(), firm.name(),
                firm.empireId(), firm.headquartersEntityId(), firm.marketOrientation(), cash, firm.ownedFacilityIds(), firm.ownedShipIds(), firm.claimedVeinIds())))
                .industryAccounts(List.of(new IndustryAccount("producer", Map.of(), Map.of(), Map.of(), 100, 100, 1200, 0, 0, 0)))
                .businessLedger(state.businessLedger().withServiceDeliveryRecord(bodyId, serviceAccount)).build();
    }
    @Test void maintenanceIsPaidAndDeductedBeforeTaxWhileCapitalIsHeldAfterTaxExactlyOnce() throws Exception {
        var state = transaction(10000); var result = BusinessSettlement.closeDay(state); var end = result.state();
        var account = end.industryAccounts().getFirst(); var book = end.businessLedger().account("producer-owner");
        assertEquals(80, account.maintenanceCostsCredits()); assertEquals(920, account.realizedResultCredits());
        assertEquals(1.0, account.maintenanceCoverageFraction(), 1e-9);
        var taxAccount = end.corporateTaxAccounts().getFirst();
        assertEquals(taxAccount.taxableProfitCredits() * state.empires().getFirst().corporateTaxRate(),
                taxAccount.paidTaxCredits(), 1e-9);
        assertTrue(book.replacementReserveCredits() > 0);
        assertEquals(0, taxAccount.taxableProfitCredits(), 1e-9, "profit tax is assessed at year end");
        assertEquals(book.operatingResultToday(), taxAccount.yearToDateNetProfitCredits(), 1e-9);
        assertEquals(10000, end.corporations().getFirst().liquidCapitalReserves() + book.replacementReserveCredits()
                + end.businessLedger().serviceClearingCredits()
                + result.collectedByBody().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-8);
        assertEquals(end, BusinessSettlement.closeDay(end).state());
        var serviceAccount = end.businessLedger().serviceDeliveryRecord(end.solarSystems().getFirst().planets().getFirst().id());
        assertEquals(100, serviceAccount.householdReceiptsCredits(), 1e-9);
        assertEquals(20, serviceAccount.publicReceiptsCredits(), 1e-9);
        assertEquals(110 + book.externalServicesPaidToday(), serviceAccount.factoryReceiptsCredits(), 1e-9);
        assertTrue(end.financialDebtLedger().journal().stream()
                .noneMatch(batch -> batch.eventType().equals("CORPORATE_TAX_SETTLEMENT")),
                "no corporate profit tax is settled before year end");
        var reserveBatches = end.financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("REPLACEMENT_RESERVE_FUNDING")).toList();
        assertEquals(book.replacementReserveCredits(), reserveBatches.stream()
                .flatMap(batch -> batch.postings().stream())
                .filter(posting -> posting.accountType().equals("CORPORATION")
                        && posting.accountId().equals("producer-owner")
                        && posting.accountClass().equals("CASH"))
                .mapToDouble(posting -> posting.creditCredits()).sum(), 1e-9);
        var saves = new SaveGameManager(directory); var file = directory.resolve("business.scsave").toFile();
        saves.save(file, end, 1, GameClock.START_TIME.toString());
        assertEquals(end.businessLedger(), saves.load(file).toGameState(end.turn(), end.status()).businessLedger());
    }
    @Test void anUnfundedInvoiceRemainsDueAndDoesNotCreateCashOrAReserve() throws Exception {
        var state = transaction(10); var end = BusinessSettlement.closeDay(state).state();
        assertEquals(0, end.corporations().getFirst().liquidCapitalReserves());
        assertEquals(0, end.businessLedger().serviceClearingCredits());
        assertEquals(70, end.businessLedger().unpaidExpenses().get(BusinessServices.facilityBill("producer-owner", "producer")));
        assertEquals(0, end.businessLedger().account("producer-owner").replacementReserveCredits());
        assertEquals(10, end.industryAccounts().getFirst().maintenanceCostsCredits());
        assertEquals(0.125, end.industryAccounts().getFirst().maintenanceCoverageFraction(), 1e-9);
    }

    @Test void privateUtilityOperatingDeficitIsPaidByHouseholdsAndActiveIndustries() throws Exception {
        var state = BusinessTestWorld.create("household_sewage_containment");
        var accounts = new ArrayList<>(state.industryAccounts());
        accounts.replaceAll(account -> account.facilityId().equals("producer")
                ? account.withInputRestock(Map.of(), 1_000).withDailyPayroll(10, 1_000).withPowerCost(1_000)
                : account.facilityId().equals("processor") ? account.withPaidWorkers(10) : account);
        state = state.withIndustryAccounts(accounts);
        double householdSavingsBefore = state.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::savingsCredits).sum();
        double operatorSalesBefore = state.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("producer"))
                .mapToDouble(IndustryAccount::salesCredits).findFirst().orElseThrow();

        var settled = BusinessServices.settle(state).state();

        double householdSpend = settled.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::serviceSpendingCredits).sum();
        double householdSavingsAfter = settled.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::savingsCredits).sum();
        double operatorSalesAfter = settled.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("producer"))
                .mapToDouble(IndustryAccount::salesCredits).findFirst().orElseThrow();
        assertTrue(householdSpend > 0, "household subscriptions are charged directly as service spending");
        assertEquals(householdSpend, householdSavingsBefore - householdSavingsAfter, 1e-7);
        assertTrue(operatorSalesAfter > operatorSalesBefore, "subscription receipts support the private operator");
        assertTrue(settled.businessLedger().account("processor-owner").externalServicesPaidToday() > 0,
                "active private industry pays its share of the subscription");
        assertTrue(settled.financialDebtLedger().journal().stream()
                .anyMatch(batch -> batch.eventType().equals("PRIVATE_UTILITY_SUBSCRIPTION")));
    }

    @Test void publicUtilityDoesNotChargePrivateSubscriptions() throws Exception {
        var state = BusinessTestWorld.create("household_sewage_containment");
        var facilities = state.industrialFacilities().stream().map(facility -> new IndustrialFacility(
                facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                IndustrialFacility.PUBLIC_STATE, facility.tier(), facility.allocatedWorkers(),
                facility.workerProfessionId(), facility.isUndergoingExpansion(), facility.expansionProgress(),
                facility.productionEquipment())).toList();
        state = state.toBuilder().industrialFacilities(facilities).build();
        double householdSavingsBefore = state.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::savingsCredits).sum();

        var settled = BusinessServices.settle(state).state();

        assertEquals(householdSavingsBefore, settled.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::savingsCredits).sum(), 1e-7);
        assertTrue(settled.financialDebtLedger().journal().stream()
                .noneMatch(batch -> batch.eventType().equals("PRIVATE_UTILITY_SUBSCRIPTION")));
    }

    @Test void marketHubSurplusIsReturnedToItsOwnerAtEveryDailyClose() throws Exception {
        var initial = BusinessTestWorld.create("industrial_soil_cultivation");
        var owner = initial.empires().getFirst();
        var corporation = new Corporation("hub-owner", "Hub owner", owner.id(), "market-station", "LOGISTICS",
                0, List.of(), List.of(), List.of());
        var station = new OrbitalStation("market-station", "Market station", "sol", "", corporation.id(),
                "PUBLIC_STATE", 1, List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var hub = new CommercialHub("market-hub", station.id(), 0, 10_000, 0, 1, Map.of());
        GameState state = initial.toBuilder().industrialFacilities(List.of()).industryAccounts(List.of())
                .corporations(List.of(corporation)).orbitalStations(List.of(station)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount(hub.id(), 100, 0, 100)))
                .businessLedger(BusinessLedger.empty()).empires(List.of(new Empire(owner.id(), owner.name(),
                        owner.raceId(), owner.societyStructure(), 0, 0.2, List.of("sol"), List.of(), Map.of(),
                        List.of(), List.of()))).build();

        for (int day = 0; day < 3; day++) {
            if (day > 0) {
                var paid = state.marketAccounts().getFirst().receive(50);
                state = state.toBuilder().turn(day).marketAccounts(List.of(paid)).build();
            }
            var close = BusinessSettlement.closeDay(state);
            state = close.state();
            assertEquals(100, state.marketAccounts().getFirst().unsettledSalesCredits(), 1e-9);
            assertEquals(100, state.marketAccounts().getFirst().targetOperatingCapitalCredits(), 1e-9);
            assertEquals(day * 10.0, state.empires().getFirst().treasuryCredits(), 1e-9);
            assertEquals(day * 40.0, state.corporations().getFirst().liquidCapitalReserves(), 1e-9);
            assertEquals(day * 40.0, state.financialDebtLedger().journal().stream()
                    .filter(batch -> batch.eventType().equals("MARKET_HUB_SURPLUS_TRANSFER"))
                    .flatMap(batch -> batch.postings().stream())
                    .filter(posting -> posting.accountType().equals("CORPORATION")
                            && posting.accountId().equals("hub-owner")
                            && posting.accountClass().equals("CASH"))
                    .mapToDouble(posting -> posting.debitCredits()).sum(), 1e-9);
            assertEquals(day * 10.0, state.financialDebtLedger().journal().stream()
                    .filter(batch -> batch.eventType().equals("MARKET_HUB_PROFIT_TAX"))
                    .flatMap(batch -> batch.postings().stream())
                    .filter(posting -> posting.accountType().equals("EMPIRE")
                            && posting.accountId().equals(owner.id())
                            && posting.accountClass().equals("CORPORATE_TAX"))
                    .mapToDouble(posting -> posting.debitCredits()).sum(), 1e-9);
            assertTrue(close.collectedByBody().isEmpty(), "orbital tax goes directly to the system government");
        }
        var file = directory.resolve("market-capital.scsave").toFile();
        var saves = new SaveGameManager(directory);
        saves.save(file, state, 1, GameClock.START_TIME.toString());
        var loaded = saves.load(file).toGameState(state.turn(), state.status());
        assertEquals(state.marketAccounts(), loaded.marketAccounts(), "the reserve target survives save/load");
    }

    @Test void planetaryHubSurplusStaysWithItsSystem() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var owner = state.empires().getFirst();
        var sheet = PlanetaryBalanceSheet.createEmpty("site", "sol", owner.id());
        state = state.toBuilder()
                .systemEconomies(List.of(SystemEconomy.createDefault("sol", owner.id(), 1_000)))
                .planetaryBalanceSheets(List.of(sheet))
                .marketAccounts(List.of(new MarketAccount("hub", 150, 0, 100)))
                .build();

        var result = MarketHubProfitDistributionProcessor.settle(state);

        assertEquals(50 * owner.corporateTaxRate(), result.taxCollectedByBody().get("site"), 1e-9);
        assertEquals(50 * (1 - owner.corporateTaxRate()), result.systemProceedsByBody().get("site"), 1e-9);
        assertEquals(owner.treasuryCredits(), result.state().empires().getFirst().treasuryCredits(), 1e-9,
                "planetary hub surplus belongs to the system and must not be remitted to empire treasury");
    }

    @Test void operatingFactoriesPayLocalServiceProvidersFromActualStaffing() throws Exception {
        var state = transaction(10000).withIndustryAccounts(List.of(
                IndustryAccount.empty("producer").withPaidWorkers(20)));
        var categories = ServiceCategoryPolicy.load();
        double expected = categories.requirementCredits(categories.factoryDemand(20, "industrial_soil_cultivation"));
        var beforeCash = state.corporations().getFirst().liquidCapitalReserves();
        var service = BusinessServices.settle(state);
        var bodyId = state.solarSystems().getFirst().planets().getFirst().id();
        var provider = service.state().businessLedger().serviceDeliveryRecord(bodyId);
        assertEquals(110 + expected, provider.factoryReceiptsCredits(), 1e-9);
        assertEquals(0, service.state().businessLedger().serviceClearingCredits(), 1e-9,
                "active facility maintenance and factory service payments reach local providers");
        assertEquals(beforeCash - 80 - expected,
                service.state().corporations().getFirst().liquidCapitalReserves(), 1e-8);
        assertEquals(expected, service.state().businessLedger().account("producer-owner")
                .externalServicesPaidToday(), 1e-9);
        var factoryServicePostings = service.state().financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("FACTORY_SERVICE_PAYMENT"))
                .flatMap(batch -> batch.postings().stream()).toList();
        assertEquals(expected, factoryServicePostings.stream()
                .filter(posting -> posting.accountType().equals("CORPORATION")
                        && posting.accountId().equals("producer-owner")
                        && posting.accountClass().equals("CASH"))
                .mapToDouble(posting -> posting.creditCredits()).sum(), 1e-9);
        assertEquals(expected, factoryServicePostings.stream()
                .filter(posting -> posting.accountType().equals("SERVICE_WORKERS")
                        && posting.accountId().equals(bodyId)
                        && posting.accountClass().equals("DIRECT_PAYMENT"))
                .mapToDouble(posting -> posting.debitCredits()).sum(), 1e-9);
        var maintenancePostings = service.state().financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("FACILITY_MAINTENANCE_SERVICE_PAYMENT"))
                .flatMap(batch -> batch.postings().stream()).toList();
        assertEquals(80, maintenancePostings.stream()
                .filter(posting -> posting.accountType().equals("CORPORATION")
                        && posting.accountId().equals("producer-owner")
                        && posting.accountClass().equals("CASH"))
                .mapToDouble(posting -> posting.creditCredits()).sum(), 1e-9);
        assertEquals(80, maintenancePostings.stream()
                .filter(posting -> posting.accountType().equals("SERVICE_WORKERS")
                        && posting.accountId().equals(bodyId)
                        && posting.accountClass().equals("DIRECT_PAYMENT"))
                .mapToDouble(posting -> posting.debitCredits()).sum(), 1e-9);
    }

    @Test void maintenanceMaterialPurchasesAreNotCreditedAgainAsServiceReceipts() throws Exception {
        var state = transaction(10000);
        var industry = IndustryAccount.empty("producer").withMaintenanceCost(500);
        state = state.withIndustryAccounts(List.of(industry));
        String bodyId = state.solarSystems().getFirst().planets().getFirst().id();
        double openingOwnerCash = state.corporations().getFirst().liquidCapitalReserves();

        var result = BusinessServices.settle(state);

        assertEquals(openingOwnerCash - 80, result.state().corporations().getFirst().liquidCapitalReserves(), 1e-9,
                "the direct service payment must have a matching owner debit");
        assertEquals(580, result.state().industryAccounts().getFirst().maintenanceCostsCredits(), 1e-9,
                "material replacement costs stay recorded as factory expenses");
    }

    @Test void shipsAtAPlanetaryBodyPayOperatingCostsToLocalServiceWorkers() throws Exception {
        var initial = BusinessTestWorld.create("industrial_soil_cultivation");
        var design = new ShipDesign("cargo-design", "Cargo ship", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1_800, 2_000, 0, 0, 1_000, 0, 0, false, false);
        var ship = new ShipInstance("cargo-ship", design.id(), "owner", 1_000, 0, 0, Map.of());
        var fleet = new Fleet("cargo-fleet", "Cargo fleet", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.orbit("site")));
        var state = initial.toBuilder().industrialFacilities(List.of()).industryAccounts(List.of())
                .fleets(List.of(fleet)).shipDesigns(List.of(design)).businessLedger(BusinessLedger.empty()).build();

        var result = BusinessServices.settle(state);
        double payment = result.paidByOwner().get("owner");
        var delivery = result.state().businessLedger().serviceDeliveryRecord("site");
        assertTrue(payment > 0);
        assertEquals(payment, delivery.factoryReceiptsCredits(), 1e-9);
        assertEquals(0, result.state().businessLedger().serviceClearingCredits(), 1e-9);
        var postings = result.state().financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("SHIP_OPERATING_SERVICE_PAYMENT"))
                .flatMap(batch -> batch.postings().stream()).toList();
        assertEquals(payment, postings.stream().filter(posting -> posting.accountType().equals("EMPIRE")
                        && posting.accountId().equals("owner") && posting.accountClass().equals("CASH"))
                .mapToDouble(posting -> posting.creditCredits()).sum(), 1e-9);
        assertEquals(payment, postings.stream().filter(posting -> posting.accountType().equals("SERVICE_WORKERS")
                        && posting.accountId().equals("site") && posting.accountClass().equals("DIRECT_PAYMENT"))
                .mapToDouble(posting -> posting.debitCredits()).sum(), 1e-9);
    }

    @Test void factoriesCanPurchaseOptionalServiceFromForecastMargin() throws Exception {
        var state = transaction(10000).withIndustryAccounts(List.of(
                IndustryAccount.empty("producer").withPaidWorkers(20)));
        var categories = ServiceCategoryPolicy.load();
        var demand = categories.factoryDemand(20, "industrial_soil_cultivation");
        double baseCharge = categories.requirementCredits(demand);
        double optionalCharge = baseCharge;
        var decision = new BusinessOperatingPlan.Decision(20, true, "profitable",
                baseCharge + optionalCharge * 2, baseCharge);
        var ledger = state.businessLedger().withDecisions(Map.of("producer", decision));
        state = state.toBuilder().businessLedger(ledger).build();

        var result = BusinessServices.settle(state);
        String bodyId = state.solarSystems().getFirst().planets().getFirst().id();
        var provider = result.state().businessLedger().serviceDeliveryRecord(bodyId);

        assertEquals(110 + baseCharge + optionalCharge, provider.factoryReceiptsCredits(), 1e-9);
        assertEquals(baseCharge + optionalCharge,
                result.state().businessLedger().account("producer-owner").externalServicesPaidToday(), 1e-9);
    }

    @Test void unpaidFactoryServiceRequirementRemainsSeparateFromMaintenanceArrears() throws Exception {
        var state = transaction(80).withIndustryAccounts(List.of(
                IndustryAccount.empty("producer").withPaidWorkers(20)));
        var end = BusinessServices.settle(state).state();
        var categories = ServiceCategoryPolicy.load();
        double due = categories.requirementCredits(categories.factoryDemand(20, "industrial_soil_cultivation"));
        assertEquals(due, end.businessLedger().unpaidExpenses()
                .get(BusinessServices.factoryServiceBill("producer-owner", "producer")), 1e-9);
        assertEquals(110, end.businessLedger().serviceDeliveryRecord(
                end.solarSystems().getFirst().planets().getFirst().id()).factoryReceiptsCredits(), 1e-9);
        assertFalse(end.businessLedger().unpaidExpenses()
                .containsKey(BusinessServices.facilityBill("producer-owner", "producer")),
                "facility maintenance is paid even while its separate service bill is unpaid");
    }
    @Test void sellingAnAssetDoesNotTransferItsFormerOwnersUnpaidBills() throws Exception {
        var poor = BusinessSettlement.closeDay(transaction(0).withIndustryAccounts(List.of(IndustryAccount.empty("producer")))).state();
        var old = poor.corporations().getFirst();
        var funded = new Corporation(old.id(), old.name(), old.empireId(), old.headquartersEntityId(), old.marketOrientation(), 200,
                List.of(), List.of(), List.of());
        var settled = BusinessSettlement.closeDay(poor.toBuilder().turn(1).industrialFacilities(List.of()).industryAccounts(List.of())
                .corporations(List.of(funded)).build()).state();
        assertEquals(120, settled.corporations().getFirst().liquidCapitalReserves());
        assertEquals(80, settled.businessLedger().serviceClearingCredits());
        assertTrue(settled.businessLedger().unpaidExpenses().isEmpty());
        assertEquals(80, settled.businessLedger().account(old.id()).externalServicesPaidToday());
    }
    @Test void aLaterSaleCanFundTheReplacementAllowanceAccruedDuringALossMakingPeriod() throws Exception {
        var state = transaction(10000);
        var growing = BusinessSettlement.closeDay(state.withIndustryAccounts(List.of(IndustryAccount.empty("producer")))).state();
        var first = growing.businessLedger().account("producer-owner");
        assertEquals(0, first.replacementReserveCredits()); assertTrue(first.replacementFundingTargetCredits() > 0);
        var next = BusinessSettlement.closeDay(growing.toBuilder().turn(1).industryAccounts(state.industryAccounts()).build()).state();
        var funded = next.businessLedger().account("producer-owner");
        assertEquals(first.replacementFundingTargetCredits() * 2, funded.replacementReserveCredits(), 1e-8);
        assertEquals(funded.replacementFundingTargetCredits(), funded.replacementReserveCredits(), 1e-8);
    }
}

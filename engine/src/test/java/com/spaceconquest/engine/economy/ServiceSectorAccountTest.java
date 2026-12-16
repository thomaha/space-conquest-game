package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ServiceSectorAccountTest {
    @Test
    void settlementCarriesOnlyUnspentFundedCash() {
        var account = ServiceSectorAccount.empty("body")
                .settle(100, 20, 15, 90, 4, 30, 10, 1);

        assertEquals(15, account.cashCredits(), 1e-9);
        assertEquals(100, account.householdReceiptsCredits(), 1e-9);
        assertEquals(20, account.publicReceiptsCredits(), 1e-9);
        assertEquals(15, account.consumerGoodsInputCredits(), 1e-9);
        assertEquals(90, account.payrollCredits(), 1e-9);
        assertEquals(4, account.paidWorkers());
        assertEquals(30, account.deliveredServiceUnits(), 1e-9);
        assertEquals(10, account.unmetServiceUnits(), 1e-9);
        assertEquals(0.75, account.coverage(), 1e-9);

        var next = account.settle(0, 0, 5, 10, 1, 4, 6, 2);
        assertEquals(0, next.cashCredits(), 1e-9);
        assertEquals(0.4, next.coverage(), 1e-9);
        assertEquals(1.0, ServiceSectorAccount.empty("quiet-body").coverage(), 1e-9);
    }

    @Test
    void settlementCannotSpendUnfundedCreditsOrRepeatATurn() {
        var account = ServiceSectorAccount.empty("body").settle(10, 5, 5, 5,
                1, 2, 0, 1);

        assertThrows(IllegalArgumentException.class,
                () -> account.settle(0, 0, 0, 6, 1, 1, 0, 2));
        assertThrows(IllegalArgumentException.class,
                () -> account.settle(0, 0, 0, 0, 0, 0, 0, 1));
    }

    @Test
    void surplusDeliveryRetainsRatioForFacilityEfficiencyBonus() {
        var account = ServiceSectorAccount.empty("body")
                .settleAgainstRequirement(100, 0, 10, 90, 4, 4, 60, 40, 60, 1);

        assertEquals(60, account.requiredServiceUnits(), 1e-9);
        assertEquals(40, account.baselineServiceUnits(), 1e-9);
        assertEquals(60, account.deliveredServiceUnits(), 1e-9);
        assertEquals(0, account.unmetServiceUnits(), 1e-9);
        assertEquals(1.5, account.coverageRatio(), 1e-9);
        assertEquals(1.0, account.coverage(), 1e-9);
        assertEquals(0.15, ServiceSectorPolicy.load().efficiencyModifier(account.coverageRatio()), 1e-9);
    }

    @Test
    void categorizedSettlementPersistsSeparateServiceTierResults() {
        var account = ServiceSectorAccount.empty("body").settleAgainstCategories(
                100, 0, 0, 0, 0, 0, 100, 100, 50, 1,
                java.util.Map.of("basic", 80.0, "skilled", 10.0, "professional", 10.0),
                java.util.Map.of("basic", 45.0, "skilled", 0.0, "professional", 5.0));

        assertEquals(45.0 / 80.0, account.categoryCoverageRatio("basic"), 1e-9);
        assertEquals(0.0, account.categoryCoverageRatio("skilled"), 1e-9);
        assertEquals(0.5, account.categoryCoverageRatio("professional"), 1e-9);
        assertEquals(100, account.categoryResults().values().stream()
                .mapToDouble(ServiceCategoryResult::requiredUnits).sum(), 1e-9);
        assertEquals(50, account.categoryResults().values().stream()
                .mapToDouble(ServiceCategoryResult::deliveredUnits).sum(), 1e-9);
        assertEquals(0.4652777778, ServiceCategoryPolicy.load().householdCoverage("basic",
                account.categoryResults(), 0.0), 1e-9);
    }

    @Test
    void factoryReceiptsAreRecordedSeparatelyAndSupportOnlySettledCosts() {
        var account = ServiceSectorAccount.empty("body")
                .settle(100, 20, 50, 15, 90, 4, 30, 10, 1);

        assertEquals(100, account.householdReceiptsCredits(), 1e-9);
        assertEquals(20, account.publicReceiptsCredits(), 1e-9);
        assertEquals(50, account.factoryReceiptsCredits(), 1e-9);
        assertEquals(65, account.cashCredits(), 1e-9);
        assertThrows(IllegalArgumentException.class,
                () -> account.settle(0, 0, 0, 0, 126, 1, 1, 0, 2));
    }

    @Test
    void receiptsFromDifferentPayersAccumulateWithinTheTurnAndResetNextTurn() {
        var account = ServiceSectorAccount.empty("body")
                .receivePayments(100, 20, 0, 1)
                .receiveFactoryPayment(50, 1);

        assertEquals(100, account.householdReceiptsCredits(), 1e-9);
        assertEquals(20, account.publicReceiptsCredits(), 1e-9);
        assertEquals(50, account.factoryReceiptsCredits(), 1e-9);
        assertEquals(170, account.cashCredits(), 1e-9);

        var next = account.receivePayments(0, 30, 0, 2);
        assertEquals(0, next.householdReceiptsCredits(), 1e-9);
        assertEquals(30, next.publicReceiptsCredits(), 1e-9);
        assertEquals(0, next.factoryReceiptsCredits(), 1e-9);
        assertEquals(200, next.cashCredits(), 1e-9);
    }

    @Test
    void receiptWindowResetsEvenWhenNoPayerPays() {
        var account = ServiceSectorAccount.empty("body")
                .receivePayments(100, 20, 10, 1)
                .withPrivateTransportReceipt(7)
                .withPublicTransportReceipt(9)
                .beginReceiptTurn(2);

        assertEquals(130, account.cashCredits(), 1e-9);
        assertEquals(0, account.householdReceiptsCredits(), 1e-9);
        assertEquals(0, account.publicReceiptsCredits(), 1e-9);
        assertEquals(0, account.factoryReceiptsCredits(), 1e-9);
        assertEquals(0, account.privateTransportReceiptsCredits(), 1e-9);
        assertEquals(0, account.publicTransportReceiptsCredits(), 1e-9);

        var laterReceipt = account.receivePayments(5, 0, 0, 2);
        assertEquals(5, laterReceipt.householdReceiptsCredits(), 1e-9);
        assertEquals(135, laterReceipt.cashCredits(), 1e-9);
    }

    @Test
    void categorizedReceiptsRetainPayerAndServiceCategory() {
        var account = ServiceSectorAccount.empty("body").beginReceiptTurn(1)
                .receivePayments(80, 0, 0, java.util.Map.of(
                        "basic", new ServiceCategoryReceipt(60, 0, 0),
                        "skilled", new ServiceCategoryReceipt(0, 0, 0),
                        "professional", new ServiceCategoryReceipt(20, 0, 0)), 1)
                .receivePayments(0, 30, 0, java.util.Map.of(
                        "basic", new ServiceCategoryReceipt(0, 10, 0),
                        "skilled", new ServiceCategoryReceipt(0, 0, 0),
                        "professional", new ServiceCategoryReceipt(0, 20, 0)), 1);

        assertEquals(80, account.householdReceiptsCredits(), 1e-9);
        assertEquals(30, account.publicReceiptsCredits(), 1e-9);
        assertEquals(70, account.categoryReceipts().get("basic").householdCredits()
                + account.categoryReceipts().get("basic").publicCredits(), 1e-9);
        assertEquals(40, account.categoryReceipts().get("professional").householdCredits()
                + account.categoryReceipts().get("professional").publicCredits(), 1e-9);
    }

    @Test
    void servicePayrollIsPaidFromOpeningCash() {
        var account = ServiceSectorAccount.empty("body")
                .settle(100, 0, 0, 0, 0, 0, 0, 1)
                .settlePayroll(25, 1);

        assertEquals(75, account.cashCredits(), 1e-9);
        assertEquals(25, account.payrollCredits(), 1e-9);
        assertEquals(1, account.paidWorkers());
    }

    @Test
    void transportElectricityCoverageSurvivesLaterDailyServiceAndFuelSettlements() {
        var account = ServiceSectorAccount.empty("body")
                .receivePayments(100, 0, 0, 1)
                .withAdditionalTransportReserve(100)
                .beginTransportEnergySettlement()
                .withTransportElectricitySettlement(4, 200, 200)
                .settleAgainstRequirement(0, 0, 0, 0, 0, 0, 10, 10, 1)
                .withTransportFuelSettlement(5, 0.5,
                        java.util.Map.of("biofuel", 10.0, "hydrocarbons", 10.0),
                        java.util.Map.of("biofuel", 5.0, "hydrocarbons", 10.0));

        assertEquals(200, account.transportElectricityRequestedKwh(), 1e-9);
        assertEquals(200, account.transportElectricityDeliveredKwh(), 1e-9);
        assertEquals(20, account.transportFuelDemandKg().get("biofuel")
                + account.transportFuelDemandKg().get("hydrocarbons"), 1e-9);
        assertEquals(15, account.transportFuelPurchasedKg().get("biofuel")
                + account.transportFuelPurchasedKg().get("hydrocarbons"), 1e-9);
    }

    @Test
    void unusedTransportReceiptsReturnToServiceOperatingCashAfterDailyPurchases() {
        var account = ServiceSectorAccount.empty("body")
                .receivePayments(100, 0, 0, 1)
                .withAdditionalTransportReserve(80)
                .withTransportFuelSettlement(30, 1, java.util.Map.of("biofuel", 10.0),
                        java.util.Map.of("biofuel", 10.0));

        var released = account.releaseUnusedTransportReserve();

        assertEquals(0, released.transportReserveCredits(), 1e-9);
        assertEquals(70, released.cashCredits(), 1e-9);
        assertEquals(30, released.transportFuelInputCredits(), 1e-9);
        assertEquals(1, released.transportFuelCoverage(), 1e-9);
    }

    @Test
    void transportElectricitySettlementRejectsDeliveryAboveRequest() {
        assertThrows(IllegalArgumentException.class, () -> ServiceSectorAccount.empty("body")
                .withTransportElectricitySettlement(0, 10, 11));
    }

    @Test
    void largeTransportFuelSettlementAllowsOnlyFloatingPointReserveRounding() {
        double reserve = 11_459_439_044.627022;
        var account = ServiceSectorAccount.empty("body")
                .receivePayments(20_000_000_000.0, 0, 0, 1)
                .withAdditionalTransportReserve(reserve);

        var settled = account.withTransportFuelSettlement(reserve + 0.000002, 1,
                java.util.Map.of("biofuel", 1.0), java.util.Map.of("biofuel", 1.0));

        assertEquals(20_000_000_000.0 - (reserve + 0.000002), settled.cashCredits(), 1e-5);
        assertThrows(IllegalArgumentException.class, () -> account.withTransportFuelSettlement(reserve + 1.0, 1,
                java.util.Map.of("biofuel", 1.0), java.util.Map.of("biofuel", 1.0)));
    }
}

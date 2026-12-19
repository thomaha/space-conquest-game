package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.market.MarketPurchaseQueue;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MarketSettlementLedgerTest {
    @Test
    void factoryOutputReceiptsCreditPrivateOwnerAndPublicFacilityCash() {
        var privatePayment = new com.spaceconquest.engine.industry.IndustryMarketProcessor.SupplierPayment(
                "private-factory", "CORPORATION", "corporation", "CASH", "hub", 70, 30);
        var publicPayment = new com.spaceconquest.engine.industry.IndustryMarketProcessor.SupplierPayment(
                "public-factory", "PUBLIC_FACILITY", "public-factory", "OPERATING_CASH", "hub", 100, 0);

        FinancialDebtLedger ledger = FinancialDebtLedger.empty()
                .recordFactoryMaterialSale(privatePayment, 1)
                .recordFactoryMaterialSale(publicPayment, 1);
        FinancialPostingBatch privateBatch = ledger.journal().get(0);
        FinancialPostingBatch publicBatch = ledger.journal().get(1);

        assertEquals("FACTORY_MATERIAL_SALE", privateBatch.eventType());
        assertEquals(200, totalDebits(privateBatch), 1e-9);
        assertEquals(200, totalCredits(privateBatch), 1e-9);
        assertEquals(100, amount(privateBatch, "CORPORATION", "corporation", "CASH", false), 1e-9);
        assertEquals(30, amount(privateBatch, "MARKET_HUB", "hub", "SUPPLIER_CREDIT_LIABILITY", true), 1e-9);
        assertEquals(70, amount(privateBatch, "MARKET_HUB", "hub", "CASH", true), 1e-9);
        assertEquals(100, amount(publicBatch, "PUBLIC_FACILITY", "public-factory", "OPERATING_CASH", false), 1e-9);
    }

    @Test
    void batchedIndustrySettlementMatchesIndividualJournalEntries() {
        var sale = new com.spaceconquest.engine.industry.IndustryMarketProcessor.SupplierPayment(
                "factory", "CORPORATION", "owner", "CASH", "hub", 70, 30);
        var delivery = new com.spaceconquest.engine.industry.IndustryMarketProcessor.ContractPayment(
                "contract", "CORPORATION", "owner", "CASH", "hub", 42);
        var refund = new com.spaceconquest.engine.industry.IndustryMarketProcessor.EscrowRefund(
                "contract", "hub", 13, 8, 5);
        var individual = FinancialDebtLedger.empty().recordFactoryMaterialSale(sale, 7)
                .recordSupplyContractFulfillment(delivery, 7)
                .recordSupplyContractRefund("hub", "contract", 13, 8, 5, 7);
        var batched = FinancialDebtLedger.empty().recordIndustryMarketSettlement(
                List.of(sale), List.of(delivery), List.of(refund), 7);

        assertEquals(individual.journal(), batched.journal());
        assertEquals(individual.nextPostingSequence(), batched.nextPostingSequence());
    }

    @Test
    void batchedHouseholdSalesMatchIndividualJournalEntries() {
        var first = new LocalMaterialSales.HubPayment("first-hub", 70, 30);
        var second = new LocalMaterialSales.HubPayment("second-hub", 20, 0);
        var individual = FinancialDebtLedger.empty()
                .recordHouseholdMaterialSale("cohort", "reuse", first.hubId(),
                        first.cashPaid(), first.supplierCreditIssued(), 4)
                .recordHouseholdMaterialSale("cohort", "reuse", second.hubId(),
                        second.cashPaid(), second.supplierCreditIssued(), 4);
        var batched = FinancialDebtLedger.empty().recordHouseholdMaterialSales("cohort", "reuse",
                List.of(first, second), 4);

        assertEquals(individual.journal(), batched.journal());
        assertEquals(individual.nextPostingSequence(), batched.nextPostingSequence());
    }

    @Test
    void batchedCashTransfersMatchIndividualJournalEntries() {
        var transfers = List.of(
                new FinancialDebtLedger.CashTransfer("CORPORATION", "owner", "CASH",
                        "SERVICE_WORKERS", "body", "DIRECT_PAYMENT", 12, 4,
                        "FACTORY_SERVICE_PAYMENT", "factory-a"),
                new FinancialDebtLedger.CashTransfer("INDUSTRY_ACCOUNT", "factory-b", "OPERATING_CASH",
                        "MUNICIPAL_BALANCE_SHEET", "body", "CASH", 7, 4,
                        "PUBLIC_FACILITY_SYSTEM_SURPLUS", "factory-b:4"));
        var individual = FinancialDebtLedger.empty()
                .recordCashTransfer("CORPORATION", "owner", "CASH", "SERVICE_WORKERS", "body",
                        "DIRECT_PAYMENT", 12, 4, "FACTORY_SERVICE_PAYMENT", "factory-a")
                .recordCashTransfer("INDUSTRY_ACCOUNT", "factory-b", "OPERATING_CASH",
                        "MUNICIPAL_BALANCE_SHEET", "body", "CASH", 7, 4,
                        "PUBLIC_FACILITY_SYSTEM_SURPLUS", "factory-b:4");
        var batched = FinancialDebtLedger.empty().recordCashTransfers(transfers);

        assertEquals(individual.journal(), batched.journal());
        assertEquals(individual.nextPostingSequence(), batched.nextPostingSequence());
    }

    @Test
    void marketPaymentSplitsIntoHubProceedsAndGovernmentTariff() {
        var receipt = new MarketPurchaseQueue.Receipt(0, "purchase", "household/body/basic",
                "hub", "steel", 121, 1, 121, 110, "government", 11);
        var settlement = new MarketPurchaseQueue.Settlement(List.of(receipt), Map.of(), Map.of(),
                Map.of("hub", 30.0));
        var closingHubAccount = new MarketAccount("hub", 80, 0, 80);

        FinancialDebtLedger ledger = FinancialDebtLedger.empty().recordMarketSettlement(
                settlement, List.of(closingHubAccount), 1);
        FinancialPostingBatch batch = ledger.journal().getFirst();

        assertEquals("MARKET_SETTLEMENT", batch.eventType());
        assertEquals(1, batch.turn());
        assertEquals(242, totalDebits(batch), 1e-9);
        assertEquals(242, totalCredits(batch), 1e-9);
        assertEquals(121, amount(batch, "HOUSEHOLD", "household/body/basic", "CASH", true), 1e-9);
        assertEquals(110, amount(batch, "MARKET_HUB", "hub", "SALES_REVENUE", true), 1e-9);
        assertEquals(80, amount(batch, "MARKET_HUB", "hub", "CASH", false), 1e-9);
        assertEquals(30, amount(batch, "MARKET_HUB", "hub", "SUPPLIER_CREDIT_LIABILITY", false), 1e-9);
        assertEquals(11, amount(batch, "EMPIRE", "government", "CASH", false), 1e-9);
        assertEquals(11, amount(batch, "EMPIRE", "government", "MARKET_TARIFF_REVENUE", true), 1e-9);
    }

    private double totalDebits(FinancialPostingBatch batch) {
        return batch.postings().stream().mapToDouble(FinancialPosting::debitCredits).sum();
    }

    private double totalCredits(FinancialPostingBatch batch) {
        return batch.postings().stream().mapToDouble(FinancialPosting::creditCredits).sum();
    }

    private double amount(FinancialPostingBatch batch, String type, String id,
                          String account, boolean credit) {
        return batch.postings().stream().filter(posting -> posting.accountType().equals(type)
                        && posting.accountId().equals(id) && posting.accountClass().equals(account))
                .mapToDouble(posting -> credit ? posting.creditCredits() : posting.debitCredits()).sum();
    }
}

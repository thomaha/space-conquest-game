package com.spaceconquest.engine.economy;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Immutable tick-owned collection of creditor-aware debt contracts. */
public record FinancialDebtLedger(List<DebtInstrument> instruments, List<FinancialPostingBatch> journal,
                                  long nextPostingSequence) {
    public record CashTransfer(String payerType, String payerId, String payerAccountClass,
            String recipientType, String recipientId, String recipientAccountClass, double amount,
            long turn, String transactionType, String referenceId) {}
    public record HouseholdMaterialSale(String householdId, String saleType,
            List<LocalMaterialSales.HubPayment> payments) {
        public HouseholdMaterialSale {
            payments = payments == null ? List.of() : List.copyOf(payments);
        }
    }

    private static final int MAX_JOURNAL_BATCHES = 5_000;
    private static final int RETAINED_DETAIL_BATCHES = 4_000;

    public FinancialDebtLedger(List<DebtInstrument> instruments) {
        this(instruments, List.of(), 0);
    }

    public FinancialDebtLedger(List<DebtInstrument> instruments, List<FinancialPostingBatch> journal) {
        this(instruments, journal, journal == null ? 0 : journal.size());
    }

    public FinancialDebtLedger {
        instruments = instruments == null ? List.of() : List.copyOf(instruments);
        journal = journal == null ? List.of() : List.copyOf(journal);
        if (nextPostingSequence < journal.size())
            throw new IllegalArgumentException("Posting sequence cannot be below the saved journal size");
        HashSet<String> ids = new HashSet<>();
        for (DebtInstrument instrument : instruments) {
            if (instrument == null || !ids.add(instrument.id()))
                throw new IllegalArgumentException("Debt instrument ids must be unique and non-null");
        }
        HashSet<String> postingIds = new HashSet<>();
        for (FinancialPostingBatch batch : journal) {
            if (batch == null || !postingIds.add(batch.id()))
                throw new IllegalArgumentException("Financial posting batch ids must be unique and non-null");
        }
    }

    public static FinancialDebtLedger empty() {
        return new FinancialDebtLedger(List.of(), List.of(), 0);
    }

    public FinancialDebtLedger accrueThrough(long turn) {
        List<DebtInstrument> accrued = new java.util.ArrayList<>(instruments.size());
        FinancialDebtLedger updated = this;
        for (DebtInstrument instrument : instruments) {
            DebtInstrument next = instrument.accrueThrough(turn);
            accrued.add(next);
            double interestDelta = next.accruedInterestCredits() - instrument.accruedInterestCredits();
            if (interestDelta > 0.0) updated = updated.appendInterestAccrual(instrument, interestDelta, turn);
        }
        return updated.withInstruments(accrued);
    }

    public FinancialDebtLedger add(DebtInstrument instrument) {
        if (instrument == null) throw new IllegalArgumentException("Debt instrument is required");
        if (instruments.stream().anyMatch(item -> item.id().equals(instrument.id())))
            throw new IllegalArgumentException("Debt instrument id already exists: " + instrument.id());
        var updated = new java.util.ArrayList<>(instruments);
        updated.add(instrument);
        var nextLedger = new FinancialDebtLedger(updated, journal, nextPostingSequence);
        return nextLedger.appendLoanOrigination(instrument);
    }

    public FinancialDebtLedger addAdvance(String instrumentId, double amount, long turn) {
        List<DebtInstrument> updated = new java.util.ArrayList<>(instruments.size());
        DebtInstrument advanced = null;
        for (DebtInstrument instrument : instruments) {
            DebtInstrument next = instrument.id().equals(instrumentId)
                    ? instrument.increasePrincipal(amount, turn) : instrument;
            updated.add(next);
            if (instrument.id().equals(instrumentId)) advanced = next;
        }
        if (advanced == null) throw new IllegalArgumentException("Unknown debt instrument: " + instrumentId);
        FinancialDebtLedger nextLedger = new FinancialDebtLedger(updated, journal, nextPostingSequence);
        return nextLedger.append("LOAN_ADVANCE", instrumentId, turn,
                loanOriginationPostings(advanced.borrowerType(), advanced.borrowerId(),
                        advanced.creditorType(), advanced.creditorId(), amount));
    }

    public RepaymentResult repay(String instrumentId, double offeredCredits) {
        var updated = new java.util.ArrayList<DebtInstrument>(instruments.size());
        DebtInstrument.Repayment payment = null;
        for (DebtInstrument instrument : instruments) {
            if (!instrument.id().equals(instrumentId)) {
                updated.add(instrument);
                continue;
            }
            payment = instrument.repay(offeredCredits);
            updated.add(payment.remaining());
        }
        if (payment == null) throw new IllegalArgumentException("Unknown debt instrument: " + instrumentId);
        FinancialDebtLedger nextLedger = new FinancialDebtLedger(updated, journal, nextPostingSequence)
                .appendRepayment(instrumentId, payment, updatedInstrument(instrumentId, updated).interestAccruedThroughTurn());
        return new RepaymentResult(nextLedger, payment.interestPaidCredits(),
                payment.principalPaidCredits());
    }

    public FinancialDebtLedger settleInterest(String instrumentId, double amount, long turn) {
        if (!Double.isFinite(amount) || amount <= 0.0) return this;
        DebtInstrument debt = instruments.stream().filter(item -> instrumentId.equals(item.id())).findFirst().orElse(null);
        if (debt == null || amount > debt.accruedInterestCredits() + 1e-8) return this;
        DebtInstrument.Repayment payment = debt.repay(amount);
        var updated = instruments.stream().map(item -> item.id().equals(instrumentId) ? payment.remaining() : item).toList();
        FinancialDebtLedger next = withInstruments(updated);
        return next.appendInterestPayment(debt, payment.interestPaidCredits(), turn);
    }

    public FinancialDebtLedger recordInvestmentPayment(String ownerType, String ownerId, double amount, long turn,
                                                        String referenceId) {
        if (!Double.isFinite(amount) || amount <= 0.0) return this;
        return append("INVESTMENT_PAYMENT", referenceId, turn, List.of(
                FinancialPosting.debit(ownerType, ownerId, "CAPITALIZED_INVESTMENT", amount),
                FinancialPosting.credit(ownerType, ownerId, "CASH", amount)));
    }

    public FinancialDebtLedger recordExplorationReward(String empireId, double amount, long turn,
                                                        String anomalyId) {
        if (!positiveFinite(amount)) return this;
        return append("EXPLORATION_REWARD", anomalyId, turn, List.of(
                FinancialPosting.debit("EMPIRE", empireId, "CASH", amount),
                FinancialPosting.credit("EMPIRE", empireId, "EXPLORATION_REWARD_REVENUE", amount)));
    }

    /** Records bank-created deposit interest without imposing a deposit-backed loan limit. */
    public FinancialDebtLedger recordHouseholdDepositInterest(String bodyId, double amount, long turn) {
        if (blank(bodyId) || !positiveFinite(amount)) return this;
        return append("HOUSEHOLD_DEPOSIT_INTEREST", bodyId, turn, List.of(
                FinancialPosting.debit("BANKING_SYSTEM", "POOLED_BANK", "DEPOSIT_INTEREST_EXPENSE", amount),
                FinancialPosting.credit("BANKING_SYSTEM", "POOLED_BANK", "DEPOSIT_LIABILITY", amount),
                FinancialPosting.debit("HOUSEHOLD_COHORT", bodyId, "DEPOSIT_ASSET", amount),
                FinancialPosting.credit("HOUSEHOLD_COHORT", bodyId, "DEPOSIT_INTEREST_INCOME", amount)));
    }

    /** Records a cash dividend paid from corporate retained earnings to a household cohort. */
    public FinancialDebtLedger recordHouseholdDividendPayment(String corporationId, String householdKey,
            double amount, long turn) {
        if (blank(corporationId) || blank(householdKey) || !positiveFinite(amount)) return this;
        return append("HOUSEHOLD_DIVIDEND", corporationId + ":" + householdKey, turn, List.of(
                FinancialPosting.debit("CORPORATION", corporationId, "RETAINED_EARNINGS", amount),
                FinancialPosting.credit("CORPORATION", corporationId, "CASH", amount),
                FinancialPosting.debit("HOUSEHOLD_COHORT", householdKey, "CASH", amount),
                FinancialPosting.credit("HOUSEHOLD_COHORT", householdKey, "DIVIDEND_INCOME", amount)));
    }

    public FinancialDebtLedger recordReplacementReserveFunding(String ownerId, String sourceType,
            String sourceId, String sourceAccountClass, double amount, long turn) {
        if (!positiveFinite(amount)) return this;
        return append("REPLACEMENT_RESERVE_FUNDING", ownerId + ":" + sourceId, turn, List.of(
                FinancialPosting.debit("BUSINESS", ownerId, "REPLACEMENT_RESERVE", amount),
                FinancialPosting.credit(sourceType, sourceId, sourceAccountClass, amount)));
    }

    public FinancialDebtLedger recordHubServicePayment(String payerType, String payerId, String hubId,
                                                       double amount, long turn, String service) {
        return recordCashTransfer(payerType, payerId, "MARKET_HUB", hubId, amount, turn,
                "HUB_SERVICE_PAYMENT", service + ":" + payerId + ":" + hubId);
    }

    public FinancialDebtLedger recordTradeRouteDelivery(String ownerType, String ownerId, String hubId,
            String tariffGovernmentId, double saleCredits, double tariffCredits, long turn, String routeId) {
        if (!positiveFinite(saleCredits) || !nonnegativeFinite(tariffCredits)) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>(8);
        postings.add(FinancialPosting.debit(ownerType, ownerId, "CASH", saleCredits));
        postings.add(FinancialPosting.credit(ownerType, ownerId, "TRADE_SALE_REVENUE", saleCredits));
        postings.add(FinancialPosting.debit("MARKET_HUB", hubId, "GOODS_PURCHASE_EXPENSE", saleCredits));
        postings.add(FinancialPosting.credit("MARKET_HUB", hubId, "CASH", saleCredits));
        if (positiveFinite(tariffCredits) && !blank(tariffGovernmentId)) {
            postings.add(FinancialPosting.debit(ownerType, ownerId, "TRANSACTION_TARIFF_EXPENSE", tariffCredits));
            postings.add(FinancialPosting.credit(ownerType, ownerId, "CASH", tariffCredits));
            postings.add(FinancialPosting.debit("EMPIRE", tariffGovernmentId, "CASH", tariffCredits));
            postings.add(FinancialPosting.credit("EMPIRE", tariffGovernmentId,
                    "TRANSACTION_TARIFF_REVENUE", tariffCredits));
        }
        return append("TRADE_ROUTE_DELIVERY", routeId + ":" + hubId, turn, postings);
    }

    public FinancialDebtLedger recordMiningSale(String ownerType, String ownerId, String hubId,
            double saleCredits, double cashPaid, double supplierCreditIssued, long turn, String shipId) {
        if (!positiveFinite(saleCredits) || !nonnegativeFinite(cashPaid)
                || !nonnegativeFinite(supplierCreditIssued)
                || Math.abs(saleCredits - cashPaid - supplierCreditIssued)
                > Math.max(0.000001, saleCredits * 1e-10)) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>(5);
        postings.add(FinancialPosting.debit(ownerType, ownerId, "CASH", saleCredits));
        postings.add(FinancialPosting.credit(ownerType, ownerId, "MINING_SALE_REVENUE", saleCredits));
        postings.add(FinancialPosting.debit("MARKET_HUB", hubId, "GOODS_PURCHASE_EXPENSE", saleCredits));
        if (positiveFinite(cashPaid))
            postings.add(FinancialPosting.credit("MARKET_HUB", hubId, "CASH", cashPaid));
        if (positiveFinite(supplierCreditIssued))
            postings.add(FinancialPosting.credit("MARKET_HUB", hubId, "SUPPLIER_CREDIT_LIABILITY",
                    supplierCreditIssued));
        return append("SHIP_MINING_SALE", shipId + ":" + hubId, turn, postings);
    }

    public FinancialDebtLedger recordFactoryMaterialSale(
            com.spaceconquest.engine.industry.IndustryMarketProcessor.SupplierPayment payment, long turn) {
        if (payment == null || blank(payment.supplierId()) || blank(payment.hubId())
                || !nonnegativeFinite(payment.cashPaidCredits())
                || !nonnegativeFinite(payment.creditIssuedCredits())) return this;
        double total = payment.cashPaidCredits() + payment.creditIssuedCredits();
        if (!positiveFinite(total)) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>(5);
        postings.add(FinancialPosting.debit(payment.supplierType(), payment.supplierId(),
                payment.supplierCashAccount(), total));
        postings.add(FinancialPosting.credit(payment.supplierType(), payment.supplierId(),
                "FACTORY_SALE_REVENUE", total));
        postings.add(FinancialPosting.debit("MARKET_HUB", payment.hubId(), "GOODS_PURCHASE_EXPENSE", total));
        if (positiveFinite(payment.cashPaidCredits()))
            postings.add(FinancialPosting.credit("MARKET_HUB", payment.hubId(), "CASH",
                    payment.cashPaidCredits()));
        if (positiveFinite(payment.creditIssuedCredits()))
            postings.add(FinancialPosting.credit("MARKET_HUB", payment.hubId(), "SUPPLIER_CREDIT_LIABILITY",
                    payment.creditIssuedCredits()));
        return append("FACTORY_MATERIAL_SALE", payment.facilityId() + ":" + payment.hubId(), turn, postings);
    }

    /** Appends a day's factory sales, contract deliveries and refunds with one journal copy and validation pass. */
    public FinancialDebtLedger recordIndustryMarketSettlement(
            List<com.spaceconquest.engine.industry.IndustryMarketProcessor.SupplierPayment> sales,
            List<com.spaceconquest.engine.industry.IndustryMarketProcessor.ContractPayment> deliveries,
            List<com.spaceconquest.engine.industry.IndustryMarketProcessor.EscrowRefund> refunds, long turn) {
        if ((sales == null || sales.isEmpty()) && (deliveries == null || deliveries.isEmpty())
                && (refunds == null || refunds.isEmpty())) return this;
        var additions = new java.util.ArrayList<FinancialPostingBatch>();
        long sequence = nextPostingSequence;
        if (sales != null) for (var payment : sales) {
            var postings = factorySalePostings(payment);
            if (postings.isEmpty()) continue;
            additions.add(postingBatch(sequence++, turn, "FACTORY_MATERIAL_SALE",
                    payment.facilityId() + ":" + payment.hubId(), postings));
        }
        if (deliveries != null) for (var payment : deliveries) {
            var postings = contractDeliveryPostings(payment);
            if (postings.isEmpty()) continue;
            additions.add(postingBatch(sequence++, turn, "SUPPLY_CONTRACT_FULFILLMENT",
                    payment.contractId(), postings));
        }
        if (refunds != null) for (var refund : refunds) {
            var postings = contractRefundPostings(refund);
            if (postings.isEmpty()) continue;
            additions.add(postingBatch(sequence++, turn, "SUPPLY_CONTRACT_REFUND",
                    refund.contractId(), postings));
        }
        return additions.isEmpty() ? this : appendBatches(additions, sequence);
    }

    private List<FinancialPosting> factorySalePostings(
            com.spaceconquest.engine.industry.IndustryMarketProcessor.SupplierPayment payment) {
        if (payment == null || blank(payment.supplierId()) || blank(payment.hubId())
                || !nonnegativeFinite(payment.cashPaidCredits())
                || !nonnegativeFinite(payment.creditIssuedCredits())) return List.of();
        double total = payment.cashPaidCredits() + payment.creditIssuedCredits();
        if (!positiveFinite(total)) return List.of();
        var postings = new java.util.ArrayList<FinancialPosting>(5);
        postings.add(FinancialPosting.debit(payment.supplierType(), payment.supplierId(),
                payment.supplierCashAccount(), total));
        postings.add(FinancialPosting.credit(payment.supplierType(), payment.supplierId(),
                "FACTORY_SALE_REVENUE", total));
        postings.add(FinancialPosting.debit("MARKET_HUB", payment.hubId(), "GOODS_PURCHASE_EXPENSE", total));
        if (positiveFinite(payment.cashPaidCredits())) postings.add(FinancialPosting.credit(
                "MARKET_HUB", payment.hubId(), "CASH", payment.cashPaidCredits()));
        if (positiveFinite(payment.creditIssuedCredits())) postings.add(FinancialPosting.credit(
                "MARKET_HUB", payment.hubId(), "SUPPLIER_CREDIT_LIABILITY", payment.creditIssuedCredits()));
        return postings;
    }

    private List<FinancialPosting> contractDeliveryPostings(
            com.spaceconquest.engine.industry.IndustryMarketProcessor.ContractPayment payment) {
        if (payment == null || blank(payment.contractId()) || blank(payment.hubId())
                || blank(payment.supplierId()) || !positiveFinite(payment.amountCredits())) return List.of();
        return List.of(FinancialPosting.debit(payment.supplierType(), payment.supplierId(),
                        payment.supplierCashAccount(), payment.amountCredits()),
                FinancialPosting.credit(payment.supplierType(), payment.supplierId(),
                        "SUPPLY_CONTRACT_SALE_REVENUE", payment.amountCredits()),
                FinancialPosting.debit("MARKET_HUB", payment.hubId(), "GOODS_INVENTORY", payment.amountCredits()),
                FinancialPosting.credit("MARKET_HUB", payment.hubId(), "SUPPLY_ESCROW_ASSET", payment.amountCredits()));
    }

    private List<FinancialPosting> contractRefundPostings(
            com.spaceconquest.engine.industry.IndustryMarketProcessor.EscrowRefund refund) {
        if (refund == null || blank(refund.hubId()) || blank(refund.contractId())
                || !positiveFinite(refund.amountCredits()) || !nonnegativeFinite(refund.cashReturnedCredits())
                || !nonnegativeFinite(refund.debtRepaidCredits())
                || refund.cashReturnedCredits() + refund.debtRepaidCredits() <= 0.0
                || Math.abs(refund.amountCredits() - refund.cashReturnedCredits() - refund.debtRepaidCredits())
                > Math.max(1e-6, refund.amountCredits() * 1e-10)) return List.of();
        var postings = new java.util.ArrayList<FinancialPosting>(3);
        if (positiveFinite(refund.cashReturnedCredits())) postings.add(FinancialPosting.debit(
                "MARKET_HUB", refund.hubId(), "CASH", refund.cashReturnedCredits()));
        if (positiveFinite(refund.debtRepaidCredits())) postings.add(FinancialPosting.debit(
                "MARKET_HUB", refund.hubId(), "SUPPLIER_CREDIT_LIABILITY", refund.debtRepaidCredits()));
        postings.add(FinancialPosting.credit("MARKET_HUB", refund.hubId(), "SUPPLY_ESCROW_ASSET",
                refund.amountCredits()));
        return postings;
    }

    public FinancialDebtLedger recordSupplyContractFunding(String hubId, String contractId,
                                                            double amount, long turn) {
        if (blank(hubId) || blank(contractId) || !positiveFinite(amount)) return this;
        return append("SUPPLY_CONTRACT_ESCROW", contractId, turn, List.of(
                FinancialPosting.debit("MARKET_HUB", hubId, "SUPPLY_ESCROW_ASSET", amount),
                FinancialPosting.credit("MARKET_HUB", hubId, "CASH", amount)));
    }

    public FinancialDebtLedger recordSupplyContractFulfillment(
            com.spaceconquest.engine.industry.IndustryMarketProcessor.ContractPayment payment, long turn) {
        if (payment == null || blank(payment.contractId()) || blank(payment.hubId())
                || blank(payment.supplierId()) || !positiveFinite(payment.amountCredits())) return this;
        return append("SUPPLY_CONTRACT_FULFILLMENT", payment.contractId(), turn, List.of(
                FinancialPosting.debit(payment.supplierType(), payment.supplierId(),
                        payment.supplierCashAccount(), payment.amountCredits()),
                FinancialPosting.credit(payment.supplierType(), payment.supplierId(),
                        "SUPPLY_CONTRACT_SALE_REVENUE", payment.amountCredits()),
                FinancialPosting.debit("MARKET_HUB", payment.hubId(), "GOODS_INVENTORY", payment.amountCredits()),
                FinancialPosting.credit("MARKET_HUB", payment.hubId(), "SUPPLY_ESCROW_ASSET", payment.amountCredits())));
    }

    public FinancialDebtLedger recordSupplyContractRefund(String hubId, String contractId, double amount,
            double cashReturned, double debtRepaid, long turn) {
        if (blank(hubId) || blank(contractId) || !positiveFinite(amount)
                || !nonnegativeFinite(cashReturned) || !nonnegativeFinite(debtRepaid)
                || cashReturned + debtRepaid <= 0.0
                || Math.abs(amount - cashReturned - debtRepaid) > Math.max(1e-6, amount * 1e-10)) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>(3);
        if (positiveFinite(cashReturned)) postings.add(FinancialPosting.debit(
                "MARKET_HUB", hubId, "CASH", cashReturned));
        if (positiveFinite(debtRepaid)) postings.add(FinancialPosting.debit(
                "MARKET_HUB", hubId, "SUPPLIER_CREDIT_LIABILITY", debtRepaid));
        postings.add(FinancialPosting.credit("MARKET_HUB", hubId, "SUPPLY_ESCROW_ASSET", amount));
        return append("SUPPLY_CONTRACT_REFUND", contractId, turn, postings);
    }

    public FinancialDebtLedger recordHouseholdMaterialSale(String householdId, String saleType,
            String hubId, double cashPaid, double supplierCreditIssued, long turn) {
        double total = cashPaid + supplierCreditIssued;
        if (blank(householdId) || !positiveFinite(total) || !nonnegativeFinite(cashPaid)
                || !nonnegativeFinite(supplierCreditIssued)) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>(5);
        postings.add(FinancialPosting.debit("HOUSEHOLD", householdId, "CASH", total));
        postings.add(FinancialPosting.credit("HOUSEHOLD", householdId, "RECYCLING_SALE_INCOME", total));
        postings.add(FinancialPosting.debit("MARKET_HUB", hubId, "GOODS_PURCHASE_EXPENSE", total));
        if (positiveFinite(cashPaid)) postings.add(FinancialPosting.credit("MARKET_HUB", hubId, "CASH", cashPaid));
        if (positiveFinite(supplierCreditIssued)) postings.add(FinancialPosting.credit(
                "MARKET_HUB", hubId, "SUPPLIER_CREDIT_LIABILITY", supplierCreditIssued));
        return append("HOUSEHOLD_MATERIAL_SALE", saleType + ":" + householdId + ":" + hubId,
                turn, postings);
    }

    public FinancialDebtLedger recordHouseholdMaterialSales(String householdId, String saleType,
            List<LocalMaterialSales.HubPayment> payments, long turn) {
        if (blank(householdId) || payments == null || payments.isEmpty()) return this;
        return recordHouseholdMaterialSales(List.of(new HouseholdMaterialSale(householdId, saleType,
                payments)), turn);
    }

    public FinancialDebtLedger recordHouseholdMaterialSales(List<HouseholdMaterialSale> sales, long turn) {
        if (sales == null || sales.isEmpty()) return this;
        var additions = new java.util.ArrayList<FinancialPostingBatch>();
        long sequence = nextPostingSequence;
        for (var sale : sales) {
            if (sale == null || blank(sale.householdId()) || sale.payments().isEmpty()) continue;
            for (var payment : sale.payments()) {
                if (payment == null) continue;
                double total = payment.cashPaid() + payment.supplierCreditIssued();
                if (!positiveFinite(total) || !nonnegativeFinite(payment.cashPaid())
                        || !nonnegativeFinite(payment.supplierCreditIssued())) continue;
                var postings = new java.util.ArrayList<FinancialPosting>(5);
                postings.add(FinancialPosting.debit("HOUSEHOLD", sale.householdId(), "CASH", total));
                postings.add(FinancialPosting.credit("HOUSEHOLD", sale.householdId(), "RECYCLING_SALE_INCOME", total));
                postings.add(FinancialPosting.debit("MARKET_HUB", payment.hubId(), "GOODS_PURCHASE_EXPENSE", total));
                if (positiveFinite(payment.cashPaid())) postings.add(FinancialPosting.credit(
                        "MARKET_HUB", payment.hubId(), "CASH", payment.cashPaid()));
                if (positiveFinite(payment.supplierCreditIssued())) postings.add(FinancialPosting.credit(
                        "MARKET_HUB", payment.hubId(), "SUPPLIER_CREDIT_LIABILITY", payment.supplierCreditIssued()));
                additions.add(postingBatch(sequence++, turn, "HOUSEHOLD_MATERIAL_SALE",
                        sale.saleType() + ":" + sale.householdId() + ":" + payment.hubId(), postings));
            }
        }
        return additions.isEmpty() ? this : appendBatches(additions, sequence);
    }

    /** Records cash carried between profession accounts as household headcounts change locally. */
    public FinancialDebtLedger recordHouseholdSavingsReassignment(String bodyId,
            Map<String, HouseholdAccount> opening, Map<String, Double> allocated, long turn) {
        if (blank(bodyId) || allocated == null || allocated.isEmpty()) return this;
        var keys = new java.util.TreeSet<String>();
        if (opening != null) opening.values().stream().filter(account -> bodyId.equals(account.bodyId()))
                .map(HouseholdAccount::key).forEach(keys::add);
        allocated.keySet().stream().filter(key -> key.startsWith(bodyId + "/")).forEach(keys::add);
        Map<String, HouseholdAccount> openingByKey = opening == null ? Map.of() : opening;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        double inflow = 0.0;
        double outflow = 0.0;
        for (String key : keys) {
            double before = openingByKey.containsKey(key) ? openingByKey.get(key).savingsCredits() : 0.0;
            double after = allocated.getOrDefault(key, before);
            if (!nonnegativeFinite(before) || !nonnegativeFinite(after)) return this;
            double change = after - before;
            if (change > 1e-8) {
                postings.add(FinancialPosting.debit("HOUSEHOLD", key, "CASH", change));
                inflow += change;
            } else if (change < -1e-8) {
                postings.add(FinancialPosting.credit("HOUSEHOLD", key, "CASH", -change));
                outflow -= change;
            }
        }
        if (postings.isEmpty()) return this;
        if (!roundingBalanced(inflow, outflow))
            throw new IllegalStateException("Household savings reassignment must conserve local cash: inflow="
                    + inflow + ", outflow=" + outflow + ", difference=" + (inflow - outflow));
        double rounding = inflow - outflow;
        if (rounding > 0.0) postings.add(FinancialPosting.credit("SYSTEM", "HOUSEHOLD_SAVINGS_ROUNDING",
                "ROUNDING_EQUITY", rounding));
        else if (rounding < 0.0) postings.add(FinancialPosting.debit("SYSTEM", "HOUSEHOLD_SAVINGS_ROUNDING",
                "ROUNDING_EQUITY", -rounding));
        return append("HOUSEHOLD_SAVINGS_REASSIGNMENT", bodyId, turn, postings);
    }

    private boolean roundingBalanced(double left, double right) {
        return Double.isFinite(left) && Double.isFinite(right)
                && Math.abs(left - right) <= Math.max(0.001, Math.max(left, right) * 1e-10);
    }

    public FinancialDebtLedger recordPublicMaterialSale(String bodyId, String hubId,
            double cashPaid, double supplierCreditIssued, long turn) {
        double total = cashPaid + supplierCreditIssued;
        if (!positiveFinite(total) || !nonnegativeFinite(cashPaid)
                || !nonnegativeFinite(supplierCreditIssued)) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>(5);
        postings.add(FinancialPosting.debit("LOCAL_GOVERNMENT", bodyId, "CASH", total));
        postings.add(FinancialPosting.credit("LOCAL_GOVERNMENT", bodyId,
                "RECOVERED_BUILDING_MATERIAL_REVENUE", total));
        postings.add(FinancialPosting.debit("MARKET_HUB", hubId, "GOODS_PURCHASE_EXPENSE", total));
        if (positiveFinite(cashPaid)) postings.add(FinancialPosting.credit("MARKET_HUB", hubId, "CASH", cashPaid));
        if (positiveFinite(supplierCreditIssued)) postings.add(FinancialPosting.credit(
                "MARKET_HUB", hubId, "SUPPLIER_CREDIT_LIABILITY", supplierCreditIssued));
        return append("PUBLIC_MATERIAL_SALE", bodyId + ":" + hubId, turn, postings);
    }

    public FinancialDebtLedger recordShipSalvageSale(String ownerType, String ownerId, String hubId,
            String tariffGovernmentId, double saleCredits, double buyerPaymentCredits,
            double tariffCredits, long turn, String shipId) {
        if (!positiveFinite(saleCredits) || !nonnegativeFinite(buyerPaymentCredits)
                || !nonnegativeFinite(tariffCredits)
                || Math.abs(buyerPaymentCredits - saleCredits - tariffCredits)
                > Math.max(0.000001, buyerPaymentCredits * 1e-10)) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>(8);
        postings.add(FinancialPosting.debit(ownerType, ownerId, "CASH", saleCredits));
        postings.add(FinancialPosting.credit(ownerType, ownerId, "SHIP_SALVAGE_REVENUE", saleCredits));
        postings.add(FinancialPosting.debit("MARKET_HUB", hubId, "GOODS_PURCHASE_EXPENSE", saleCredits));
        postings.add(FinancialPosting.credit("MARKET_HUB", hubId, "CASH", buyerPaymentCredits));
        if (positiveFinite(tariffCredits)) {
            if (blank(tariffGovernmentId)) return this;
            postings.add(FinancialPosting.debit("MARKET_HUB", hubId, "TRANSACTION_TARIFF_EXPENSE", tariffCredits));
            postings.add(FinancialPosting.debit("EMPIRE", tariffGovernmentId, "CASH", tariffCredits));
            postings.add(FinancialPosting.credit("EMPIRE", tariffGovernmentId,
                    "TRANSACTION_TARIFF_REVENUE", tariffCredits));
        }
        return append("SHIP_SALVAGE_SALE", shipId + ":" + hubId, turn, postings);
    }

    public FinancialDebtLedger recordCashTransfer(String payerType, String payerId, String recipientType,
                                                  String recipientId, double amount, long turn,
                                                  String transactionType, String referenceId) {
        return recordCashTransfer(payerType, payerId, "CASH", recipientType, recipientId, "CASH",
                amount, turn, transactionType, referenceId);
    }

    public FinancialDebtLedger recordCashTransfer(String payerType, String payerId, String payerAccountClass,
            String recipientType, String recipientId, String recipientAccountClass, double amount, long turn,
            String transactionType, String referenceId) {
        if (!positiveFinite(amount)) return this;
        return append(transactionType, referenceId, turn, List.of(
                FinancialPosting.debit(recipientType, recipientId, recipientAccountClass, amount),
                FinancialPosting.credit(payerType, payerId, payerAccountClass, amount)));
    }

    /** Appends ordered cash transfers with one journal copy and validation pass. */
    public FinancialDebtLedger recordCashTransfers(List<CashTransfer> transfers) {
        if (transfers == null || transfers.isEmpty()) return this;
        var additions = new java.util.ArrayList<FinancialPostingBatch>(transfers.size());
        long sequence = nextPostingSequence;
        for (CashTransfer transfer : transfers) {
            if (transfer == null || !positiveFinite(transfer.amount())) continue;
            additions.add(postingBatch(sequence++, transfer.turn(), transfer.transactionType(),
                    transfer.referenceId(), List.of(
                            FinancialPosting.debit(transfer.recipientType(), transfer.recipientId(),
                                    transfer.recipientAccountClass(), transfer.amount()),
                            FinancialPosting.credit(transfer.payerType(), transfer.payerId(),
                                    transfer.payerAccountClass(), transfer.amount()))));
        }
        return additions.isEmpty() ? this : appendBatches(additions, sequence);
    }

    public FinancialDebtLedger recordLaunchPowerReservation(String providerType, String providerId,
            String cashAccountClass, double amount, long turn, String referenceId) {
        if (!positiveFinite(amount)) return this;
        return append("LAUNCH_POWER_RESERVATION", referenceId, turn, List.of(
                FinancialPosting.debit(providerType, providerId, "POWER_PREPAYMENT", amount),
                FinancialPosting.credit(providerType, providerId, cashAccountClass, amount)));
    }

    public FinancialDebtLedger recordPowerSettlement(com.spaceconquest.engine.GameState openingState,
            List<HouseholdAccount> closingHouseholds,
            List<com.spaceconquest.engine.industry.IndustrialFacility> facilities,
            Map<String, Double> facilityCosts, Map<String, Double> plantSales,
            List<com.spaceconquest.engine.logistics.LaunchServiceActivity> closingLaunches,
            Map<String, Double> transportPowerCosts, long turn) {
        Map<AccountKey, Double> debits = new TreeMap<>();
        Map<AccountKey, Double> credits = new TreeMap<>();
        double buyerTotal = addHouseholdPowerExpenses(debits, credits,
                openingState.householdAccounts(), closingHouseholds);
        Map<String, com.spaceconquest.engine.industry.IndustrialFacility> facilityIndex = facilities == null ? Map.of()
                : facilities.stream().collect(java.util.stream.Collectors.toMap(
                com.spaceconquest.engine.industry.IndustrialFacility::id, value -> value, (left, right) -> left));
        buyerTotal += addFacilityPowerExpenses(debits, credits, facilityCosts, facilityIndex);
        buyerTotal += addLaunchPowerExpenses(debits, credits, openingState.launchActivities(), closingLaunches,
                facilityIndex, openingState);
        buyerTotal += addTransportPowerExpenses(debits, credits, transportPowerCosts);
        double sellerTotal = addPowerPlantReceipts(debits, credits, plantSales, facilityIndex);
        if (!Double.isFinite(buyerTotal) || !Double.isFinite(sellerTotal)
                || debits.isEmpty() || credits.isEmpty()) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        debits.forEach((key, amount) -> postings.add(FinancialPosting.debit(
                key.type(), key.id(), key.accountClass(), amount)));
        credits.forEach((key, amount) -> postings.add(FinancialPosting.credit(
                key.type(), key.id(), key.accountClass(), amount)));
        return append("POWER_MARKET_SETTLEMENT", "daily_power_market", turn, postings);
    }

    private double addTransportPowerExpenses(Map<AccountKey, Double> debits,
            Map<AccountKey, Double> credits, Map<String, Double> costsByBody) {
        double total = 0.0;
        if (costsByBody == null) return total;
        for (var entry : costsByBody.entrySet()) {
            double amount = entry.getValue() == null ? 0.0 : entry.getValue();
            if (!positiveFinite(amount)) continue;
            addDebit(debits, "TRANSPORT_CUSTOMERS", entry.getKey(), "ELECTRICITY_EXPENSE", amount);
            addCredit(credits, "TRANSPORT_CUSTOMERS", entry.getKey(), "DIRECT_PAYMENT", amount);
            total += amount;
        }
        return total;
    }

    private double addLaunchPowerExpenses(Map<AccountKey, Double> debits, Map<AccountKey, Double> credits,
            List<com.spaceconquest.engine.logistics.LaunchServiceActivity> opening,
            List<com.spaceconquest.engine.logistics.LaunchServiceActivity> closing,
            Map<String, com.spaceconquest.engine.industry.IndustrialFacility> facilities,
            com.spaceconquest.engine.GameState state) {
        if (opening == null || opening.isEmpty()) return closing == null || closing.isEmpty() ? 0 : Double.NaN;
        if (closing == null || opening.size() != closing.size()) return Double.NaN;
        double total = 0.0;
        for (int index = 0; index < opening.size(); index++) {
            var reserved = opening.get(index);
            var settled = closing.get(index);
            if (!sameLaunchActivity(reserved, settled)) return Double.NaN;
            double prepaid = reserved.powerCostCredits();
            double charged = settled.powerCostCredits();
            if (!nonnegativeFinite(prepaid) || !nonnegativeFinite(charged) || charged > prepaid + 0.000001)
                return Double.NaN;
            if (prepaid == 0.0 && charged == 0.0) continue;
            var account = launchProviderAccount(reserved, facilities, state);
            if (account == null) return Double.NaN;
            double refund = Math.max(0, prepaid - charged);
            addDebit(debits, account.type(), account.id(), "POWER_EXPENSE", charged);
            addCredit(credits, account.type(), account.id(), "POWER_PREPAYMENT", charged);
            addDebit(debits, account.type(), account.id(), account.cashClass(), refund);
            addCredit(credits, account.type(), account.id(), "POWER_PREPAYMENT", refund);
            total += charged;
        }
        return total;
    }

    private boolean sameLaunchActivity(com.spaceconquest.engine.logistics.LaunchServiceActivity left,
            com.spaceconquest.engine.logistics.LaunchServiceActivity right) {
        return left != null && right != null && java.util.Objects.equals(left.providerId(), right.providerId())
                && java.util.Objects.equals(left.providerOwnerId(), right.providerOwnerId())
                && java.util.Objects.equals(left.bodyId(), right.bodyId())
                && taxTotalsMatch(left.powerKwh(), right.powerKwh());
    }

    private PowerAccount launchProviderAccount(
            com.spaceconquest.engine.logistics.LaunchServiceActivity activity,
            Map<String, com.spaceconquest.engine.industry.IndustrialFacility> facilities,
            com.spaceconquest.engine.GameState state) {
        var facility = facilities.get(activity.providerId());
        if (facility != null && com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE
                .equals(facility.ownershipType()))
            return new PowerAccount("INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH");
        String ownerId = activity.providerOwnerId();
        if (state.corporations().stream().anyMatch(owner -> owner.id().equals(ownerId)))
            return new PowerAccount("CORPORATION", ownerId, "CASH");
        if (state.empires().stream().anyMatch(owner -> owner.id().equals(ownerId)))
            return new PowerAccount("EMPIRE", ownerId, "CASH");
        return null;
    }

    private record PowerAccount(String type, String id, String cashClass) {}

    private double addHouseholdPowerExpenses(Map<AccountKey, Double> debits, Map<AccountKey, Double> credits,
            List<HouseholdAccount> opening, List<HouseholdAccount> closing) {
        Map<String, HouseholdAccount> openingByKey = opening == null ? Map.of() : opening.stream()
                .collect(java.util.stream.Collectors.toMap(HouseholdAccount::key, value -> value, (left, right) -> left));
        double total = 0.0;
        if (closing == null) return total;
        for (HouseholdAccount household : closing) {
            HouseholdAccount previous = openingByKey.get(household.key());
            if (previous == null) continue;
            double payment = household.electricitySpendingCredits() - previous.electricitySpendingCredits();
            if (!positiveFinite(payment)) continue;
            double cashSpent = previous.savingsCredits() - household.savingsCredits();
            if (!taxTotalsMatch(payment, cashSpent)) return Double.NaN;
            addDebit(debits, "HOUSEHOLD", household.key(), "ELECTRICITY_EXPENSE", payment);
            addCredit(credits, "HOUSEHOLD", household.key(), "CASH", payment);
            total += payment;
        }
        return total;
    }

    private double addFacilityPowerExpenses(Map<AccountKey, Double> debits, Map<AccountKey, Double> credits,
            Map<String, Double> costs, Map<String, com.spaceconquest.engine.industry.IndustrialFacility> facilities) {
        double total = 0.0;
        if (costs == null) return total;
        for (var entry : costs.entrySet()) {
            double amount = entry.getValue() == null ? 0.0 : entry.getValue();
            if (!positiveFinite(amount)) continue;
            var facility = facilities.get(entry.getKey());
            if (facility == null) return Double.NaN;
            if (com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) {
                addDebit(debits, "INDUSTRY_ACCOUNT", facility.id(), "POWER_EXPENSE", amount);
                addCredit(credits, "INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH", amount);
            } else if (com.spaceconquest.engine.industry.IndustrialFacility.PRIVATE_CORPORATE
                    .equals(facility.ownershipType())) {
                addDebit(debits, "CORPORATION", facility.ownerEntityId(), "POWER_EXPENSE", amount);
                addCredit(credits, "CORPORATION", facility.ownerEntityId(), "CASH", amount);
            } else return Double.NaN;
            total += amount;
        }
        return total;
    }

    private double addPowerPlantReceipts(Map<AccountKey, Double> debits, Map<AccountKey, Double> credits,
            Map<String, Double> sales, Map<String, com.spaceconquest.engine.industry.IndustrialFacility> facilities) {
        double total = 0.0;
        if (sales == null) return total;
        for (var entry : sales.entrySet()) {
            double amount = entry.getValue() == null ? 0.0 : entry.getValue();
            if (!positiveFinite(amount)) continue;
            var facility = facilities.get(entry.getKey());
            if (facility == null) return Double.NaN;
            if (com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) {
                addDebit(debits, "INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH", amount);
                addCredit(credits, "INDUSTRY_ACCOUNT", facility.id(), "POWER_SALES", amount);
            } else if (com.spaceconquest.engine.industry.IndustrialFacility.PRIVATE_CORPORATE
                    .equals(facility.ownershipType())) {
                addDebit(debits, "CORPORATION", facility.ownerEntityId(), "CASH", amount);
                addCredit(credits, "CORPORATION", facility.ownerEntityId(), "POWER_SALES", amount);
            } else return Double.NaN;
            total += amount;
        }
        return total;
    }

    public FinancialDebtLedger recordCorporateResearchPayments(Map<String, Double> spendingByCorporation, long turn) {
        if (spendingByCorporation == null || spendingByCorporation.isEmpty()) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        spendingByCorporation.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            double amount = entry.getValue() == null ? 0.0 : entry.getValue();
            if (!positiveFinite(amount)) return;
            postings.add(FinancialPosting.debit("CORPORATION", entry.getKey(), "RESEARCH_EXPENSE", amount));
            postings.add(FinancialPosting.credit("CORPORATION", entry.getKey(), "CASH", amount));
        });
        if (postings.isEmpty()) return this;
        return append("CORPORATE_RESEARCH_PAYROLL", "daily_corporate_research_payroll", turn, postings);
    }

    public FinancialDebtLedger recordBusinessClearingPayment(String payerType, String payerId, double amount, long turn) {
        return recordBusinessClearingPayment(payerType, payerId, "CASH", amount, turn);
    }

    public FinancialDebtLedger recordBusinessClearingPayment(String payerType, String payerId,
                                                             String payerAccountClass, double amount, long turn) {
        if (!Double.isFinite(amount) || amount <= 0.0) return this;
        return append("BUSINESS_CLEARING_PAYMENT", payerId, turn, List.of(
                FinancialPosting.debit("BUSINESS_LEDGER", "service_clearing", "CLEARING_CREDITS", amount),
                FinancialPosting.credit(payerType, payerId, payerAccountClass, amount)));
    }

    public FinancialDebtLedger recordCorporateTaxSettlement(List<CorporateTaxAccount> taxes,
                                                             Map<String, Double> receiptsByBody, long turn) {
        List<CorporateTaxAccount> assessedTaxes = taxes == null ? List.of() : taxes.stream()
                .filter(tax -> tax.assessedTaxCredits() > 0.0 || tax.paidTaxCredits() > 0.0)
                .sorted(java.util.Comparator.comparing(CorporateTaxAccount::corporationId)).toList();
        Map<String, Double> receipts = receiptsByBody == null ? Map.of() : receiptsByBody;
        double paidTotal = assessedTaxes.stream().mapToDouble(CorporateTaxAccount::paidTaxCredits).sum();
        double receiptTotal = receipts.values().stream().mapToDouble(Double::doubleValue).sum();
        if (assessedTaxes.isEmpty() || !taxTotalsMatch(paidTotal, receiptTotal)) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        addCorporateTaxAssessmentAndPaymentPostings(postings, assessedTaxes);
        addLocalTaxReceiptPostings(postings, receipts);
        return append("CORPORATE_TAX_SETTLEMENT", "daily_corporate_profit_tax", turn, postings);
    }

    public FinancialDebtLedger recordPublicFacilityTaxSettlement(Map<String, Double> assessedByFacility,
            Map<String, Double> paidByFacility, Map<String, Double> receiptsByBody, long turn) {
        Map<String, Double> assessed = assessedByFacility == null ? Map.of() : assessedByFacility;
        Map<String, Double> paid = paidByFacility == null ? Map.of() : paidByFacility;
        Map<String, Double> receipts = receiptsByBody == null ? Map.of() : receiptsByBody;
        double paidTotal = paid.values().stream().mapToDouble(Double::doubleValue).sum();
        double receiptTotal = receipts.values().stream().mapToDouble(Double::doubleValue).sum();
        if (assessed.isEmpty() && paid.isEmpty()) return this;
        if (!taxTotalsMatch(paidTotal, receiptTotal)) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        new TreeMap<>(assessed).forEach((facilityId, amount) -> {
            if (!positiveFinite(amount)) return;
            postings.add(FinancialPosting.debit("PUBLIC_FACILITY", facilityId, "PROFIT_TAX_EXPENSE", amount));
            postings.add(FinancialPosting.credit("PUBLIC_FACILITY", facilityId, "PROFIT_TAX_PAYABLE", amount));
        });
        new TreeMap<>(paid).forEach((facilityId, amount) -> {
            if (!positiveFinite(amount)) return;
            postings.add(FinancialPosting.debit("PUBLIC_FACILITY", facilityId, "PROFIT_TAX_PAYABLE", amount));
            postings.add(FinancialPosting.credit("INDUSTRY_ACCOUNT", facilityId, "OPERATING_CASH", amount));
        });
        addLocalTaxReceiptPostings(postings, receipts);
        return postings.isEmpty() ? this : append("PUBLIC_FACILITY_TAX_SETTLEMENT",
                "daily_public_facility_profit_tax", turn, postings);
    }

    public FinancialDebtLedger recordOrphanPublicFacilityTaxPayment(String facilityId, String ownerId,
            String bodyId, double amount, long turn) {
        if (!positiveFinite(amount) || blank(facilityId) || blank(ownerId) || blank(bodyId)) return this;
        return append("PUBLIC_FACILITY_TAX_RECOVERY", facilityId, turn, List.of(
                FinancialPosting.debit("PUBLIC_FACILITY", facilityId, "PROFIT_TAX_PAYABLE", amount),
                FinancialPosting.credit("EMPIRE", ownerId, "CASH", amount),
                FinancialPosting.debit("LOCAL_GOVERNMENT", bodyId, "CASH", amount),
                FinancialPosting.credit("LOCAL_GOVERNMENT", bodyId, "CORPORATE_TAX_REVENUE", amount)));
    }

    private void addCorporateTaxAssessmentAndPaymentPostings(List<FinancialPosting> postings,
                                                              List<CorporateTaxAccount> taxes) {
        for (CorporateTaxAccount tax : taxes) {
            double assessed = tax.assessedTaxCredits();
            double paid = tax.paidTaxCredits();
            if (positiveFinite(assessed)) {
                postings.add(FinancialPosting.debit("CORPORATION", tax.corporationId(),
                        "CORPORATE_TAX_EXPENSE", assessed));
                postings.add(FinancialPosting.credit("CORPORATION", tax.corporationId(),
                        "CORPORATE_TAX_PAYABLE", assessed));
            }
            if (positiveFinite(paid)) {
                postings.add(FinancialPosting.debit("CORPORATION", tax.corporationId(),
                        "CORPORATE_TAX_PAYABLE", paid));
                postings.add(FinancialPosting.credit("CORPORATION", tax.corporationId(), "CASH", paid));
            }
        }
    }

    public FinancialDebtLedger recordHouseholdTaxSettlement(List<HouseholdAccount> households,
                                                             Map<String, Double> receiptsByBody, long turn) {
        List<HouseholdAccount> taxedHouseholds = households == null ? List.of() : households.stream()
                .filter(household -> household.incomeTaxPaidCredits() > 0.0)
                .sorted(java.util.Comparator.comparing(HouseholdAccount::key)).toList();
        Map<String, Double> receipts = receiptsByBody == null ? Map.of() : receiptsByBody;
        double paidTotal = taxedHouseholds.stream().mapToDouble(HouseholdAccount::incomeTaxPaidCredits).sum();
        double receiptTotal = receipts.values().stream().mapToDouble(Double::doubleValue).sum();
        if (paidTotal <= 0.0 || !taxTotalsMatch(paidTotal, receiptTotal)) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        for (HouseholdAccount household : taxedHouseholds) {
            double amount = household.incomeTaxPaidCredits();
            postings.add(FinancialPosting.debit("HOUSEHOLD", household.key(), "INCOME_TAX_EXPENSE", amount));
            postings.add(FinancialPosting.credit("HOUSEHOLD", household.key(), "CASH", amount));
        }
        addLocalTaxReceiptPostings(postings, receipts);
        return append("HOUSEHOLD_TAX_SETTLEMENT", "daily_household_income_tax", turn, postings);
    }

    /** Records the day’s cleared market purchases as one account-aggregated journal batch. */
    public FinancialDebtLedger recordMarketSettlement(
            com.spaceconquest.engine.market.MarketPurchaseQueue.Settlement settlement,
            List<MarketAccount> closingMarketAccounts, long turn) {
        if (settlement == null || settlement.receipts().isEmpty()) return this;
        Map<AccountKey, Double> debits = new TreeMap<>();
        Map<AccountKey, Double> credits = new TreeMap<>();
        Map<String, Double> hubProceeds = new TreeMap<>();
        for (var receipt : settlement.receipts()) {
            if (receipt == null || !positiveFinite(receipt.paymentCredits())) continue;
            if (!validMarketReceipt(receipt))
                throw new IllegalStateException("Cleared market receipt has inconsistent financial amounts");
            var buyer = marketBuyer(receipt.buyerId());
            addDebit(debits, buyer.type(), buyer.id(), "GOODS_PURCHASE_EXPENSE", receipt.paymentCredits());
            addCredit(credits, buyer.type(), buyer.id(), "CASH", receipt.paymentCredits());
            if (positiveFinite(receipt.hubProceedsCredits()))
                hubProceeds.merge(receipt.hubId(), receipt.hubProceedsCredits(), Double::sum);
            if (positiveFinite(receipt.tariffCredits())) {
                addDebit(debits, "EMPIRE", receipt.tariffRecipientId(), "CASH", receipt.tariffCredits());
                addCredit(credits, "EMPIRE", receipt.tariffRecipientId(), "MARKET_TARIFF_REVENUE", receipt.tariffCredits());
            }
        }
        addHubReceiptPostings(debits, credits, hubProceeds,
                openingDebtIncludingTodaysAdvances(settlement.openingHubCreditDebtCredits(), turn),
                closingMarketAccounts);
        if (debits.isEmpty()) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        debits.forEach((key, amount) -> postings.add(FinancialPosting.debit(
                key.type(), key.id(), key.accountClass(), amount)));
        credits.forEach((key, amount) -> postings.add(FinancialPosting.credit(
                key.type(), key.id(), key.accountClass(), amount)));
        return append("MARKET_SETTLEMENT", "daily_market_purchases", turn, postings);
    }

    private Map<String, Double> openingDebtIncludingTodaysAdvances(Map<String, Double> openingDebt, long turn) {
        Map<String, Double> adjusted = new java.util.HashMap<>();
        if (openingDebt != null) adjusted.putAll(openingDebt);
        for (FinancialPostingBatch batch : journal) {
            if (batch.turn() != turn) continue;
            for (FinancialPosting posting : batch.postings()) {
                if ("MARKET_HUB".equals(posting.accountType())
                        && "SUPPLIER_CREDIT_LIABILITY".equals(posting.accountClass())
                        && posting.creditCredits() > 0.0)
                    adjusted.merge(posting.accountId(), posting.creditCredits(), Double::sum);
            }
        }
        return adjusted;
    }

    /** Records paid facility payroll, public salaries and welfare with their matching household receipts. */
    public FinancialDebtLedger recordPayrollAndWelfare(List<HouseholdAccount> households,
            Map<String, Double> grossWagesByBody, Map<String, Double> publicWagesByBody,
            Map<String, Double> welfareByBody, Map<String, Double> wagesByFacility,
            Map<String, HouseholdEconomyProcessor.PayrollSource> payrollSourcesByFacility, long turn) {
        return recordPayrollAndWelfare(households, grossWagesByBody, publicWagesByBody, Map.of(),
                welfareByBody, wagesByFacility, payrollSourcesByFacility, turn);
    }

    public FinancialDebtLedger recordPayrollAndWelfare(List<HouseholdAccount> households,
            Map<String, Double> grossWagesByBody, Map<String, Double> publicWagesByBody,
            Map<String, Double> serviceWagesByBody, Map<String, Double> welfareByBody,
            Map<String, Double> wagesByFacility,
            Map<String, HouseholdEconomyProcessor.PayrollSource> payrollSourcesByFacility, long turn) {
        Map<String, Double> householdWages = new TreeMap<>();
        Map<String, Double> householdWelfare = new TreeMap<>();
        if (households != null) for (HouseholdAccount household : households) {
            householdWages.merge(household.bodyId(), household.wageIncomeCredits(), Double::sum);
            householdWelfare.merge(household.bodyId(), household.welfareIncomeCredits(), Double::sum);
        }
        if (!bodyTotalsMatch(householdWages, grossWagesByBody)
                || !bodyTotalsMatch(householdWelfare, welfareByBody)
                || !industrialPayrollMatches(grossWagesByBody, publicWagesByBody, wagesByFacility,
                        payrollSourcesByFacility, serviceWagesByBody)) return this;
        Map<AccountKey, Double> debits = new TreeMap<>();
        Map<AccountKey, Double> credits = new TreeMap<>();
        if (wagesByFacility != null) wagesByFacility.forEach((facilityId, amount) -> {
            if (!positiveFinite(amount)) return;
            var source = payrollSourcesByFacility.get(facilityId);
            addDebit(debits, source.accountType(), source.accountId(), "WAGE_EXPENSE", amount);
            addCredit(credits, source.accountType(), source.accountId(), source.cashAccountClass(), amount);
        });
        if (serviceWagesByBody != null) serviceWagesByBody.forEach((bodyId, amount) -> {
            if (!positiveFinite(amount)) return;
            addDebit(debits, "SERVICE_CUSTOMERS", bodyId, "SERVICE_WAGE_EXPENSE", amount);
            addCredit(credits, "SERVICE_CUSTOMERS", bodyId, "DIRECT_PAYMENT", amount);
        });
        Map<String, Double> gross = grossWagesByBody == null ? Map.of() : grossWagesByBody;
        Map<String, Double> publicWages = publicWagesByBody == null ? Map.of() : publicWagesByBody;
        Map<String, Double> welfare = welfareByBody == null ? Map.of() : welfareByBody;
        for (String bodyId : sortedKeys(householdWages, publicWages, welfare)) {
            double publicPay = publicWages.getOrDefault(bodyId, 0.0);
            double totalPay = gross.getOrDefault(bodyId, 0.0);
            double benefits = welfare.getOrDefault(bodyId, 0.0);
            addDebit(debits, "LOCAL_GOVERNMENT", bodyId, "PUBLIC_PAYROLL_EXPENSE", publicPay);
            addCredit(credits, "LOCAL_GOVERNMENT", bodyId, "CASH", publicPay);
            addDebit(debits, "LOCAL_GOVERNMENT", bodyId, "WELFARE_EXPENSE", benefits);
            addCredit(credits, "LOCAL_GOVERNMENT", bodyId, "CASH", benefits);
            addDebit(debits, "HOUSEHOLD", bodyId, "CASH", totalPay + benefits);
            addCredit(credits, "HOUSEHOLD", bodyId, "WAGE_INCOME", totalPay);
            addCredit(credits, "HOUSEHOLD", bodyId, "WELFARE_INCOME", benefits);
        }
        if (debits.isEmpty()) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        debits.forEach((key, amount) -> postings.add(FinancialPosting.debit(
                key.type(), key.id(), key.accountClass(), amount)));
        credits.forEach((key, amount) -> postings.add(FinancialPosting.credit(
                key.type(), key.id(), key.accountClass(), amount)));
        return append("PAYROLL_AND_WELFARE", "daily_household_transfers", turn, postings);
    }

    /** Records output-share earnings paid from sold production to artisan households. */
    public FinancialDebtLedger recordArtisanPayments(
            List<HouseholdEconomyProcessor.ArtisanPayment> payments, long turn) {
        if (payments == null || payments.isEmpty()) return this;
        Map<AccountKey, Double> debits = new TreeMap<>();
        Map<AccountKey, Double> credits = new TreeMap<>();
        for (var payment : payments) {
            if (payment == null || payment.householdKey() == null || payment.householdKey().isBlank()
                    || payment.sourceAccountType() == null || payment.sourceAccountType().isBlank()
                    || payment.sourceAccountId() == null || payment.sourceAccountId().isBlank()
                    || payment.sourceCashAccount() == null || payment.sourceCashAccount().isBlank()
                    || payment.facilityId() == null || payment.facilityId().isBlank()
                    || !positiveFinite(payment.amountCredits())) continue;
            addDebit(debits, payment.sourceAccountType(), payment.sourceAccountId(),
                    "OUTPUT_COMPENSATION_EXPENSE", payment.amountCredits());
            addCredit(credits, payment.sourceAccountType(), payment.sourceAccountId(),
                    payment.sourceCashAccount(), payment.amountCredits());
            addDebit(debits, "HOUSEHOLD", payment.householdKey(), "CASH", payment.amountCredits());
            addCredit(credits, "HOUSEHOLD", payment.householdKey(),
                    "SELF_EMPLOYMENT_INCOME", payment.amountCredits());
        }
        if (debits.isEmpty()) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        debits.forEach((key, amount) -> postings.add(FinancialPosting.debit(
                key.type(), key.id(), key.accountClass(), amount)));
        credits.forEach((key, amount) -> postings.add(FinancialPosting.credit(
                key.type(), key.id(), key.accountClass(), amount)));
        return append("ARTISAN_OUTPUT_SETTLEMENT", "daily_artisan_output_compensation", turn, postings);
    }

    /** Records the remaining municipal cash flows and reconciles each body to its saved balances. */
    public FinancialDebtLedger recordMunicipalSettlement(List<PlanetaryBalanceSheet> openingSheets,
            List<PlanetaryBalanceSheet> closingSheets, List<com.spaceconquest.engine.CourierShip> couriers,
            List<com.spaceconquest.engine.industry.IndustrialFacility> facilities,
            List<com.spaceconquest.engine.industry.IndustryAccount> industryAccounts,
            List<com.spaceconquest.engine.Empire> empires, long turn) {
        if (closingSheets == null || closingSheets.isEmpty()) return this;
        Map<String, PlanetaryBalanceSheet> opening = new java.util.HashMap<>();
        if (openingSheets != null) openingSheets.forEach(sheet -> opening.put(sheet.planetId(), sheet));
        Map<String, com.spaceconquest.engine.Empire> owners = new java.util.HashMap<>();
        if (empires != null) empires.forEach(empire -> owners.put(empire.id(), empire));
        Map<String, com.spaceconquest.engine.industry.IndustrialFacility> facilitiesById = new java.util.HashMap<>();
        if (facilities != null) facilities.forEach(facility -> facilitiesById.put(facility.id(), facility));
        Map<String, com.spaceconquest.engine.CourierShip> couriersByBody = new java.util.HashMap<>();
        if (couriers != null) for (var courier : couriers) {
            if (courier.id().startsWith("courier_tax_")) {
                String body = courier.id().substring("courier_tax_".length());
                int suffix = body.lastIndexOf('_');
                if (suffix > 0) couriersByBody.put(body.substring(0, suffix), courier);
            }
        }
        Map<AccountKey, Double> debits = new TreeMap<>();
        Map<AccountKey, Double> credits = new TreeMap<>();
        for (PlanetaryBalanceSheet sheet : closingSheets.stream()
                .sorted(java.util.Comparator.comparing(PlanetaryBalanceSheet::planetId)).toList()) {
            recordMunicipalBodyFlows(sheet, opening.get(sheet.planetId()), owners,
                    couriersByBody.get(sheet.planetId()), debits, credits);
        }
        recordPublicIndustrySubsidies(facilitiesById, industryAccounts, debits, credits);
        if (debits.isEmpty()) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        debits.forEach((key, amount) -> postings.add(FinancialPosting.debit(
                key.type(), key.id(), key.accountClass(), amount)));
        credits.forEach((key, amount) -> postings.add(FinancialPosting.credit(
                key.type(), key.id(), key.accountClass(), amount)));
        return append("MUNICIPAL_SETTLEMENT", "daily_public_finances", turn, postings);
    }

    private void recordPublicIndustrySubsidies(
            Map<String, com.spaceconquest.engine.industry.IndustrialFacility> facilities,
            List<com.spaceconquest.engine.industry.IndustryAccount> industryAccounts,
            Map<AccountKey, Double> debits, Map<AccountKey, Double> credits) {
        if (industryAccounts == null) return;
        for (var account : industryAccounts.stream()
                .sorted(java.util.Comparator.comparing(
                        com.spaceconquest.engine.industry.IndustryAccount::facilityId)).toList()) {
            double subsidy = account.subsidyCredits();
            var facility = facilities.get(account.facilityId());
            if (!positiveFinite(subsidy) || facility == null
                    || !com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE
                    .equals(facility.ownershipType())) continue;
            addDebit(debits, "LOCAL_GOVERNMENT", facility.planetId(), "PUBLIC_INDUSTRY_SUBSIDY", subsidy);
            addCredit(credits, "LOCAL_GOVERNMENT", facility.planetId(), "CASH", subsidy);
            addDebit(debits, "INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH", subsidy);
            addCredit(credits, "INDUSTRY_ACCOUNT", facility.id(), "PUBLIC_SUBSIDY_REVENUE", subsidy);
        }
    }

    /** Moves municipal remittances from cash in transit into empire cash when couriers arrive. */
    public FinancialDebtLedger recordCourierSettlements(List<com.spaceconquest.engine.CourierShip> opening,
            List<com.spaceconquest.engine.CourierShip> remaining, long turn) {
        if (opening == null || opening.isEmpty()) return this;
        java.util.Set<String> remainingIds = remaining == null ? java.util.Set.of()
                : remaining.stream().map(com.spaceconquest.engine.CourierShip::id)
                .collect(java.util.stream.Collectors.toSet());
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        for (var courier : opening) {
            if (!courier.id().startsWith("courier_tax_") || remainingIds.contains(courier.id())
                    || !positiveFinite(courier.credits())) continue;
            if (courier.isIntercepted()) {
                postings.add(FinancialPosting.debit("EMPIRE", courier.ownerEmpireId(), "COURIER_LOSS_EXPENSE",
                        courier.credits()));
                postings.add(FinancialPosting.credit("EMPIRE", courier.ownerEmpireId(), "CASH_IN_TRANSIT",
                        courier.credits()));
            } else if (courier.travelTurnsRemaining() <= 1) {
                postings.add(FinancialPosting.debit("EMPIRE", courier.ownerEmpireId(), "CASH", courier.credits()));
                postings.add(FinancialPosting.credit("EMPIRE", courier.ownerEmpireId(), "CASH_IN_TRANSIT",
                        courier.credits()));
            }
        }
        return postings.isEmpty() ? this : append("COURIER_SETTLEMENT", "municipal_remittances", turn, postings);
    }

    /** Records legacy imperial shortfalls and repayments without inventing spendable cash. */
    public FinancialDebtLedger recordImperialDebtIncurrence(Map<String, Double> incurredDebt, long turn) {
        if (incurredDebt == null || incurredDebt.isEmpty()) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        incurredDebt.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            if (!positiveFinite(entry.getValue())) return;
            postings.add(FinancialPosting.debit("EMPIRE", entry.getKey(), "BUDGET_SHORTFALL", entry.getValue()));
            postings.add(FinancialPosting.credit("EMPIRE", entry.getKey(), "IMPERIAL_DEBT_LIABILITY",
                    entry.getValue()));
        });
        return postings.isEmpty() ? this : append("IMPERIAL_DEBT_INCURRED", "treasury_shortfall", turn, postings);
    }

    /** Records treasury cash paid against legacy imperial debt principal. */
    public FinancialDebtLedger recordImperialDebtRepayments(
            List<ImperialBalanceSheet> settledSheets, long turn) {
        if (settledSheets == null || settledSheets.isEmpty()) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        settledSheets.stream().sorted(java.util.Comparator.comparing(ImperialBalanceSheet::empireId))
                .forEach(sheet -> {
                    if (!positiveFinite(sheet.debtRepaidCredits())) return;
                    postings.add(FinancialPosting.debit("EMPIRE", sheet.empireId(), "IMPERIAL_DEBT_LIABILITY",
                            sheet.debtRepaidCredits()));
                    postings.add(FinancialPosting.credit("EMPIRE", sheet.empireId(), "CASH",
                            sheet.debtRepaidCredits()));
                });
        return postings.isEmpty() ? this : append("IMPERIAL_DEBT_REPAYMENT", "treasury_debt_service", turn,
                postings);
    }

    private void recordMunicipalBodyFlows(PlanetaryBalanceSheet sheet, PlanetaryBalanceSheet previous,
            Map<String, com.spaceconquest.engine.Empire> owners,
            com.spaceconquest.engine.CourierShip courier, Map<AccountKey, Double> debits,
            Map<AccountKey, Double> credits) {
        String bodyId = sheet.planetId();
        String empireId = sheet.empireId();
        addMunicipalRevenue(debits, credits, bodyId, "DOCKING_FEE_REVENUE", sheet.dockingFeeRevenue());
        addMunicipalExpense(debits, credits, bodyId, "INFRASTRUCTURE_EXPENSE", sheet.infrastructureUpkeepCosts());
        addMunicipalExpense(debits, credits, bodyId, "PUBLIC_SERVICES_EXPENSE",
                Math.max(0.0, sheet.publicSectorFundingCredits() - sheet.publicIndustrySubsidiesCredits()));
        addMunicipalExpense(debits, credits, bodyId, "PUBLIC_INDUSTRY_SUBSIDY_EXPENSE",
                sheet.publicIndustrySubsidiesCredits());
        double subsidy = sheet.centralSubsidyReceivedCredits();
        if (positiveFinite(subsidy)) {
            addMunicipalRevenue(debits, credits, bodyId, "EMPIRE_SUBSIDY_REVENUE", subsidy);
            addDebit(debits, "EMPIRE", empireId, "MUNICIPAL_SUBSIDY_EXPENSE", subsidy);
            addCredit(credits, "EMPIRE", empireId, "CASH", subsidy);
        }
        double transfer = Math.max(0.0, sheet.empireTransferCredits() + subsidy);
        if (positiveFinite(transfer)) recordMunicipalTransfer(sheet, owners.get(empireId), courier,
                transfer, debits, credits);
        double previousDebt = previous == null ? 0.0 : previous.outstandingDebtCredits();
        double debtChange = sheet.outstandingDebtCredits() - previousDebt;
        if (debtChange > 0.0) {
            addDebit(debits, "LOCAL_GOVERNMENT", bodyId, "CASH", debtChange);
            addCredit(credits, "LOCAL_GOVERNMENT", bodyId, "BUDGET_SHORTFALL", debtChange);
        } else if (debtChange < 0.0) {
            addDebit(debits, "LOCAL_GOVERNMENT", bodyId, "BUDGET_SHORTFALL", -debtChange);
            addCredit(credits, "LOCAL_GOVERNMENT", bodyId, "CASH", -debtChange);
        }
    }

    private void recordMunicipalTransfer(PlanetaryBalanceSheet sheet, com.spaceconquest.engine.Empire empire,
            com.spaceconquest.engine.CourierShip courier, double amount,
            Map<AccountKey, Double> debits, Map<AccountKey, Double> credits) {
        addDebit(debits, "LOCAL_GOVERNMENT", sheet.planetId(), "EMPIRE_TRANSFER_EXPENSE", amount);
        addCredit(credits, "LOCAL_GOVERNMENT", sheet.planetId(), "CASH", amount);
        if (empire != null && empire.unlockedTechIds() != null
                && empire.unlockedTechIds().contains(PlanetaryMunicipalProcessor.TECH_SUBSPACE_BANKING)) {
            addDebit(debits, "EMPIRE", empire.id(), "CASH", amount);
            addCredit(credits, "EMPIRE", empire.id(), "MUNICIPAL_TRANSFER_REVENUE", amount);
        } else if (courier != null && taxTotalsMatch(amount, courier.credits())) {
            addDebit(debits, "EMPIRE", courier.ownerEmpireId(), "CASH_IN_TRANSIT", amount);
            addCredit(credits, "EMPIRE", courier.ownerEmpireId(), "MUNICIPAL_TRANSFER_REVENUE", amount);
        } else {
            throw new IllegalStateException("Municipal remittance has no matching cash courier: " + sheet.planetId());
        }
    }

    private void addMunicipalRevenue(Map<AccountKey, Double> debits, Map<AccountKey, Double> credits,
                                     String bodyId, String revenueClass, double amount) {
        addDebit(debits, "LOCAL_GOVERNMENT", bodyId, "CASH", amount);
        addCredit(credits, "LOCAL_GOVERNMENT", bodyId, revenueClass, amount);
    }

    private void addMunicipalExpense(Map<AccountKey, Double> debits, Map<AccountKey, Double> credits,
                                     String bodyId, String expenseClass, double amount) {
        addDebit(debits, "LOCAL_GOVERNMENT", bodyId, expenseClass, amount);
        addCredit(credits, "LOCAL_GOVERNMENT", bodyId, "CASH", amount);
    }

    private boolean industrialPayrollMatches(Map<String, Double> grossWages,
            Map<String, Double> publicWages, Map<String, Double> facilityWages,
            Map<String, HouseholdEconomyProcessor.PayrollSource> payrollSources,
            Map<String, Double> serviceWages) {
        double industrial = 0.0;
        for (String body : sortedKeys(grossWages == null ? Map.of() : grossWages,
                publicWages == null ? Map.of() : publicWages,
                serviceWages == null ? Map.of() : serviceWages)) {
            double total = grossWages == null ? 0.0 : grossWages.getOrDefault(body, 0.0);
            double publicPay = publicWages == null ? 0.0 : publicWages.getOrDefault(body, 0.0);
            double servicePay = serviceWages == null ? 0.0 : serviceWages.getOrDefault(body, 0.0);
            if (!nonnegativeFinite(total) || !nonnegativeFinite(publicPay) || !nonnegativeFinite(servicePay)
                    || publicPay + servicePay > total + Math.max(0.000001, total * 1e-10)) return false;
            industrial += Math.max(0.0, total - publicPay - servicePay);
        }
        double paid = 0.0;
        if (facilityWages != null) for (var entry : facilityWages.entrySet()) {
            if (!nonnegativeFinite(entry.getValue()) || entry.getKey() == null || entry.getValue() > 0.0
                    && (payrollSources == null || payrollSources.get(entry.getKey()) == null)) return false;
            paid += entry.getValue();
        }
        return taxTotalsMatch(Math.max(0.0, industrial), paid);
    }

    private boolean bodyTotalsMatch(Map<String, Double> actual, Map<String, Double> reported) {
        Map<String, Double> expected = reported == null ? Map.of() : reported;
        for (String bodyId : sortedKeys(actual, expected)) {
            if (!taxTotalsMatch(actual.getOrDefault(bodyId, 0.0), expected.getOrDefault(bodyId, 0.0)))
                return false;
        }
        return true;
    }

    @SafeVarargs
    private final java.util.Set<String> sortedKeys(Map<String, Double>... maps) {
        java.util.Set<String> keys = new java.util.TreeSet<>();
        for (Map<String, Double> map : maps) if (map != null) keys.addAll(map.keySet());
        return keys;
    }

    private void addHubReceiptPostings(Map<AccountKey, Double> debits, Map<AccountKey, Double> credits,
                                       Map<String, Double> proceedsByHub, Map<String, Double> openingDebt,
                                       List<MarketAccount> closingAccounts) {
        Map<String, Double> closingDebt = new java.util.HashMap<>();
        if (closingAccounts != null) closingAccounts.forEach(account -> closingDebt.put(account.hubId(),
                account.demandBackedCreditDebtCredits()));
        proceedsByHub.forEach((hubId, proceeds) -> {
            double initial = openingDebt.getOrDefault(hubId, 0.0);
            double remaining = closingDebt.getOrDefault(hubId, initial);
            double debtRepaid = Math.clamp(initial - remaining, 0.0, proceeds);
            double cashReceived = proceeds - debtRepaid;
            addDebit(debits, "MARKET_HUB", hubId, "SUPPLIER_CREDIT_LIABILITY", debtRepaid);
            addDebit(debits, "MARKET_HUB", hubId, "CASH", cashReceived);
            addCredit(credits, "MARKET_HUB", hubId, "SALES_REVENUE", proceeds);
        });
    }

    private boolean validMarketReceipt(com.spaceconquest.engine.market.MarketPurchaseQueue.Receipt receipt) {
        double payment = receipt.paymentCredits();
        double split = receipt.hubProceedsCredits() + receipt.tariffCredits();
        return positiveFinite(receipt.purchasedKg()) && nonnegativeFinite(receipt.hubProceedsCredits())
                && nonnegativeFinite(receipt.tariffCredits())
                && !blank(receipt.buyerId()) && !blank(receipt.hubId())
                && (receipt.tariffCredits() == 0.0 || !blank(receipt.tariffRecipientId()))
                && Math.abs(payment - split) <= Math.max(0.000001, payment * 1e-10);
    }

    private BuyerAccount marketBuyer(String buyerId) {
        if (buyerId.startsWith("corporation:")) return new BuyerAccount("CORPORATION", buyerId.substring(12));
        if (buyerId.startsWith("empire:")) return new BuyerAccount("EMPIRE", buyerId.substring(7));
        if (buyerId.startsWith("facility:")) return new BuyerAccount("PUBLIC_FACILITY", buyerId.substring(9));
        if (buyerId.startsWith("hive:")) return new BuyerAccount("HIVE_FACILITY", buyerId.substring(5));
        if (buyerId.startsWith("municipal:")) return new BuyerAccount("MUNICIPALITY", buyerId.substring(10));
        return buyerId.contains("/") ? new BuyerAccount("HOUSEHOLD", buyerId)
                : new BuyerAccount("MARKET_BUYER", buyerId);
    }

    private void addDebit(Map<AccountKey, Double> entries, String type, String id,
                          String accountClass, double amount) {
        if (positiveFinite(amount)) entries.merge(new AccountKey(type, id, accountClass), amount, Double::sum);
    }

    private void addCredit(Map<AccountKey, Double> entries, String type, String id,
                           String accountClass, double amount) {
        if (positiveFinite(amount)) entries.merge(new AccountKey(type, id, accountClass), amount, Double::sum);
    }

    private boolean positiveFinite(double amount) {
        return Double.isFinite(amount) && amount > 0.0;
    }

    private boolean nonnegativeFinite(double amount) {
        return Double.isFinite(amount) && amount >= 0.0;
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private boolean taxTotalsMatch(double paid, double received) {
        return Double.isFinite(paid) && Double.isFinite(received)
                && Math.abs(paid - received) <= Math.max(0.000001, paid * 1e-10);
    }

    private void addLocalTaxReceiptPostings(List<FinancialPosting> postings, Map<String, Double> receipts) {
        new TreeMap<>(receipts).forEach((bodyId, amount) -> {
            if (amount <= 0.0) return;
            postings.add(FinancialPosting.debit("LOCAL_GOVERNMENT", bodyId, "CASH", amount));
            postings.add(FinancialPosting.credit("LOCAL_GOVERNMENT", bodyId, "CORPORATE_TAX_REVENUE", amount));
        });
    }

    public FinancialDebtLedger withInstruments(List<DebtInstrument> updated) {
        return new FinancialDebtLedger(updated, journal, nextPostingSequence);
    }

    private FinancialDebtLedger appendLoanOrigination(DebtInstrument debt) {
        return append("LOAN_ORIGINATION", debt.id(), debt.originatedTurn(),
                loanOriginationPostings(debt.borrowerType(), debt.borrowerId(), debt.creditorType(),
                        debt.creditorId(), debt.principalCredits()));
    }

    private List<FinancialPosting> loanOriginationPostings(String borrowerType, String borrowerId,
            String creditorType, String creditorId, double amount) {
        return List.of(
                FinancialPosting.debit(borrowerType, borrowerId, "CASH", amount),
                FinancialPosting.credit(creditorType, creditorId, "CASH", amount),
                FinancialPosting.debit(creditorType, creditorId, "LOAN_ASSET", amount),
                FinancialPosting.credit(borrowerType, borrowerId, "DEBT_LIABILITY", amount));
    }

    private FinancialDebtLedger appendInterestAccrual(DebtInstrument debt, double amount, long turn) {
        return append("INTEREST_ACCRUAL", debt.id(), turn, List.of(
                FinancialPosting.debit(debt.borrowerType(), debt.borrowerId(), "INTEREST_EXPENSE", amount),
                FinancialPosting.credit(debt.borrowerType(), debt.borrowerId(), "INTEREST_PAYABLE", amount),
                FinancialPosting.debit(debt.creditorType(), debt.creditorId(), "INTEREST_RECEIVABLE", amount),
                FinancialPosting.credit(debt.creditorType(), debt.creditorId(), "INTEREST_INCOME", amount)));
    }

    private FinancialDebtLedger appendInterestPayment(DebtInstrument debt, double amount, long turn) {
        return append("INTEREST_PAYMENT", debt.id(), turn, List.of(
                FinancialPosting.debit(debt.borrowerType(), debt.borrowerId(), "INTEREST_PAYABLE", amount),
                FinancialPosting.credit(debt.borrowerType(), debt.borrowerId(), "CASH", amount),
                FinancialPosting.debit(debt.creditorType(), debt.creditorId(), "CASH", amount),
                FinancialPosting.credit(debt.creditorType(), debt.creditorId(), "INTEREST_RECEIVABLE", amount)));
    }

    private FinancialDebtLedger appendRepayment(String instrumentId, DebtInstrument.Repayment payment, long turn) {
        DebtInstrument debt = instruments.stream().filter(item -> item.id().equals(instrumentId)).findFirst().orElse(null);
        if (debt == null) return this;
        List<FinancialPosting> postings = new java.util.ArrayList<>();
        addPaymentPostings(postings, debt, "INTEREST_PAYABLE", "INTEREST_RECEIVABLE",
                payment.interestPaidCredits());
        addPaymentPostings(postings, debt, "DEBT_LIABILITY", "LOAN_ASSET", payment.principalPaidCredits());
        if (postings.isEmpty()) return this;
        return append("DEBT_REPAYMENT", instrumentId, turn, postings);
    }

    private void addPaymentPostings(List<FinancialPosting> postings, DebtInstrument debt,
                                    String borrowerClass, String creditorClass, double amount) {
        if (amount <= 0.0) return;
        postings.add(FinancialPosting.debit(debt.borrowerType(), debt.borrowerId(), borrowerClass, amount));
        postings.add(FinancialPosting.credit(debt.borrowerType(), debt.borrowerId(), "CASH", amount));
        postings.add(FinancialPosting.debit(debt.creditorType(), debt.creditorId(), "CASH", amount));
        postings.add(FinancialPosting.credit(debt.creditorType(), debt.creditorId(), creditorClass, amount));
    }

    private FinancialDebtLedger append(String type, String referenceId, long turn, List<FinancialPosting> postings) {
        return appendBatches(List.of(postingBatch(nextPostingSequence, turn, type, referenceId, postings)),
                nextPostingSequence + 1);
    }

    private static FinancialPostingBatch postingBatch(long sequence, long turn, String type,
            String referenceId, List<FinancialPosting> postings) {
        return new FinancialPostingBatch("finance_posting_" + turn + "_" + sequence,
                turn, type, referenceId, postings);
    }

    private FinancialDebtLedger appendBatches(List<FinancialPostingBatch> additions, long nextSequence) {
        if (additions.isEmpty()) return this;
        var entries = new java.util.ArrayList<FinancialPostingBatch>(journal.size() + additions.size());
        entries.addAll(journal);
        entries.addAll(additions);
        List<FinancialPostingBatch> compacted = compactIfNeeded(entries);
        return new FinancialDebtLedger(instruments, compacted, nextSequence);
    }

    private List<FinancialPostingBatch> compactIfNeeded(List<FinancialPostingBatch> entries) {
        if (entries.size() <= MAX_JOURNAL_BATCHES) return entries;
        int oldEntryCount = entries.size() - RETAINED_DETAIL_BATCHES;
        List<FinancialPostingBatch> oldEntries = entries.subList(0, oldEntryCount);
        FinancialPostingBatch lastCompacted = oldEntries.getLast();
        List<FinancialPosting> summary = netAccountPostings(oldEntries);
        var retained = new java.util.ArrayList<FinancialPostingBatch>();
        if (!summary.isEmpty()) retained.add(new FinancialPostingBatch(
                "finance_rollup_" + lastCompacted.id(), lastCompacted.turn(), "HISTORICAL_ROLLUP",
                "through_turn_" + lastCompacted.turn(), summary));
        retained.addAll(entries.subList(oldEntryCount, entries.size()));
        return List.copyOf(retained);
    }

    private List<FinancialPosting> netAccountPostings(List<FinancialPostingBatch> batches) {
        Map<AccountKey, Double> netByAccount = new TreeMap<>();
        for (FinancialPostingBatch batch : batches) for (FinancialPosting posting : batch.postings()) {
            AccountKey key = new AccountKey(posting.accountType(), posting.accountId(), posting.accountClass());
            netByAccount.merge(key, posting.debitCredits() - posting.creditCredits(), Double::sum);
        }
        List<FinancialPosting> summary = new java.util.ArrayList<>();
        netByAccount.forEach((key, net) -> {
            if (net > 1e-8) summary.add(FinancialPosting.debit(key.type(), key.id(), key.accountClass(), net));
            else if (net < -1e-8) summary.add(FinancialPosting.credit(key.type(), key.id(), key.accountClass(), -net));
        });
        return List.copyOf(summary);
    }

    private record AccountKey(String type, String id, String accountClass) implements Comparable<AccountKey> {
        @Override
        public int compareTo(AccountKey other) {
            int typeOrder = type.compareTo(other.type);
            if (typeOrder != 0) return typeOrder;
            int idOrder = id.compareTo(other.id);
            return idOrder != 0 ? idOrder : accountClass.compareTo(other.accountClass);
        }
    }

    private record BuyerAccount(String type, String id) {}

    private DebtInstrument updatedInstrument(String instrumentId, List<DebtInstrument> updated) {
        return updated.stream().filter(item -> item.id().equals(instrumentId)).findFirst().orElseThrow();
    }

    public record RepaymentResult(FinancialDebtLedger ledger, double interestPaidCredits,
                                  double principalPaidCredits) {}
}

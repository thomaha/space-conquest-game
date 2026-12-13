package com.spaceconquest.engine.economy;

import java.util.Map;

/** Annual corporate profit, loss carryforward and unpaid profit-tax liability. */
public record CorporateTaxAccount(String corporationId, double lossCarryforwardCredits,
                                  double unpaidTaxCredits, double taxableProfitCredits,
                                  double assessedTaxCredits, double paidTaxCredits, double settledShipyardProfitCredits,
                                  double settledMiningProfitCredits, String taxCreditorEmpireId,
                                  Map<String, Double> unpaidTaxByBody, double yearToDateNetProfitCredits) {
    public CorporateTaxAccount(String corporationId, double lossCarryforwardCredits, double unpaidTaxCredits,
                                double taxableProfitCredits, double assessedTaxCredits, double paidTaxCredits,
                                double settledShipyardProfitCredits, double settledMiningProfitCredits,
                                String taxCreditorEmpireId) {
        this(corporationId, lossCarryforwardCredits, unpaidTaxCredits, taxableProfitCredits,
                assessedTaxCredits, paidTaxCredits, settledShipyardProfitCredits, settledMiningProfitCredits,
                taxCreditorEmpireId, Map.of(), 0.0);
    }
    public CorporateTaxAccount(String corporationId, double lossCarryforwardCredits, double unpaidTaxCredits,
                               double taxableProfitCredits, double assessedTaxCredits, double paidTaxCredits,
                               double settledShipyardProfitCredits, double settledMiningProfitCredits,
                               String taxCreditorEmpireId, Map<String, Double> unpaidTaxByBody) {
        this(corporationId, lossCarryforwardCredits, unpaidTaxCredits, taxableProfitCredits, assessedTaxCredits,
                paidTaxCredits, settledShipyardProfitCredits, settledMiningProfitCredits, taxCreditorEmpireId,
                unpaidTaxByBody, 0.0);
    }
    public CorporateTaxAccount(String corporationId, double lossCarryforwardCredits, double unpaidTaxCredits, double taxableProfitCredits,
                               double assessedTaxCredits, double paidTaxCredits) {
        this(corporationId, lossCarryforwardCredits, unpaidTaxCredits, taxableProfitCredits,
                assessedTaxCredits, paidTaxCredits, 0, 0, "");
    }
    public CorporateTaxAccount(String corporationId, double lossCarryforwardCredits, double unpaidTaxCredits,
                               double taxableProfitCredits, double assessedTaxCredits, double paidTaxCredits,
                               double settledShipyardProfitCredits) {
        this(corporationId, lossCarryforwardCredits, unpaidTaxCredits, taxableProfitCredits, assessedTaxCredits,
                paidTaxCredits, settledShipyardProfitCredits, 0, "");
    }
    public CorporateTaxAccount {
        taxCreditorEmpireId = taxCreditorEmpireId == null ? "" : taxCreditorEmpireId;
        unpaidTaxByBody = unpaidTaxByBody == null ? Map.of() : Map.copyOf(unpaidTaxByBody);
        if (corporationId == null || corporationId.isBlank()
                || lossCarryforwardCredits < 0.0 || unpaidTaxCredits < 0.0
                || taxableProfitCredits < 0.0 || assessedTaxCredits < 0.0 || paidTaxCredits < 0.0
                || !Double.isFinite(settledShipyardProfitCredits)
                || !Double.isFinite(settledMiningProfitCredits)
                || !Double.isFinite(yearToDateNetProfitCredits)
                || unpaidTaxByBody.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || entry.getValue() == null || !Double.isFinite(entry.getValue())
                || entry.getValue() < 0.0)) {
            throw new IllegalArgumentException("Invalid corporate tax account");
        }
    }
}

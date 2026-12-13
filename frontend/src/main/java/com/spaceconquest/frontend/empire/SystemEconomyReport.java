package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.SystemEconomy;

public record SystemEconomyReport(
        String systemId,
        String systemName,
        String empireId,
        String empireName,
        long systemPopulation,
        int colonizedBodiesCount,
        int municipalBalanceSheetCount,
        double grossSystemOutput,
        double colonialTaxes,
        double corporateProfitTax,
        double spaceElevatorFees,
        double miningRoyalties,
        double stateIndustryIncome,
        double totalRevenues,
        double publicSectorFunding,
        double governorAdministration,
        double stationMaintenance,
        double totalExpenditures,
        double netSystemBalance,
        double outstandingDebtCredits,
        double municipalReserveCredits,
        double taxRate,
        SystemEconomy economy,
        boolean fromBalanceSheets
) {}

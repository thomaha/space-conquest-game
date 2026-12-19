package com.spaceconquest.engine.industry;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Tick-local operating cash ledger for state-owned facilities. */
public final class IndustryOperatingLedger {
    private final Map<String, IndustryAccount> accounts = new LinkedHashMap<>();
    private final Map<String, Double> balances = new HashMap<>();

    public IndustryOperatingLedger(List<IndustryAccount> previous) {
        for (IndustryAccount account : previous) {
            accounts.put(account.facilityId(), account);
            balances.put(account.facilityId(), account.operatingCashCredits());
        }
    }

    public double balance(IndustrialFacility facility) {
        return Math.max(0.0, balances.getOrDefault(facility.id(), 0.0));
    }

    double currentBalanceCredits(String facilityId) {
        IndustryAccount account = accounts.get(facilityId);
        return balances.getOrDefault(facilityId, account == null ? 0.0 : account.operatingCashCredits());
    }

    IndustryAccount account(String facilityId) {
        IndustryAccount account = accounts.get(facilityId);
        if (account == null) return null;
        double balance = balances.getOrDefault(facilityId, account.operatingCashCredits());
        return balance == account.operatingCashCredits() ? account : account.withOperatingCash(balance);
    }

    public void change(IndustrialFacility facility, double delta) {
        String facilityId = facility.id();
        accounts.putIfAbsent(facilityId, IndustryAccount.empty(facilityId));
        balances.merge(facilityId, delta, Double::sum);
    }

    public IndustryAccount withDay(IndustryAccount day) {
        IndustryAccount current = accounts.getOrDefault(day.facilityId(), IndustryAccount.empty(day.facilityId()));
        double balance = balances.getOrDefault(day.facilityId(), current.operatingCashCredits());
        IndustryAccount updated = current.withDailyTransactions(day, balance);
        accounts.put(day.facilityId(), updated);
        return updated;
    }

    public List<IndustryAccount> snapshot() {
        return accounts.values().stream().map(account -> {
            double balance = balances.getOrDefault(account.facilityId(), account.operatingCashCredits());
            return balance == account.operatingCashCredits() ? account : account.withOperatingCash(balance);
        }).toList();
    }
}

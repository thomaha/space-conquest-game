package com.spaceconquest.control.command;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.MarketHubOwner;

import java.util.ArrayList;

/** Transfers owner funds to or from a local market account to set its working-capital balance. */
public record SetMarketHubCapitalCommand(String empireId, String hubId, double targetCredits)
        implements InvestmentOrderCommand {
    @Override
    public boolean validate(GameState state) {
        if (state == null || empireId == null || hubId == null
                || !Double.isFinite(targetCredits) || targetCredits < 0) return false;
        CommercialHub hub = state.commercialHubs().stream()
                .filter(value -> hubId.equals(value.id())).findFirst().orElse(null);
        if (hub == null) return false;
        var owner = MarketHubOwner.resolve(state, hub).orElse(null);
        if (owner == null || !empireId.equals(owner.empireId())) return false;
        double current = accountBalance(state, hubId);
        double required = Math.max(0, targetCredits - current);
        return ownerFunds(state, owner) + 1e-9 >= required;
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        CommercialHub hub = state.commercialHubs().stream()
                .filter(value -> hubId.equals(value.id())).findFirst().orElseThrow();
        var owner = MarketHubOwner.resolve(state, hub).orElseThrow();
        double current = accountBalance(state, hubId);
        double delta = targetCredits - current;
        var accounts = new ArrayList<>(state.marketAccounts());
        accounts.removeIf(account -> hubId.equals(account.hubId()));
        MarketAccount previous = state.marketAccounts().stream()
                .filter(account -> hubId.equals(account.hubId())).findFirst()
                .orElse(new MarketAccount(hubId, current));
        accounts.add(previous.withCashAndTarget(targetCredits, targetCredits));
        String ownerType = owner.corporation() ? "CORPORATION" : "EMPIRE";
        var ledger = delta > 0
                ? state.financialDebtLedger().recordCashTransfer(ownerType, owner.entityId(), "CASH",
                "MARKET_HUB", hubId, "CASH", delta, state.turn(), "MARKET_HUB_CAPITALIZATION",
                "hub_capital:" + hubId + ":" + state.turn())
                : state.financialDebtLedger().recordCashTransfer("MARKET_HUB", hubId, "CASH",
                ownerType, owner.entityId(), "CASH", -delta, state.turn(), "MARKET_HUB_CAPITAL_WITHDRAWAL",
                "hub_capital:" + hubId + ":" + state.turn());
        return state.toBuilder().empires(updateEmpires(state, owner, delta))
                .corporations(updateCorporations(state, owner, delta)).marketAccounts(accounts)
                .financialDebtLedger(ledger).build();
    }

    @Override
    public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        if (state == null || empireId == null || hubId == null || ownerId == null) return false;
        CommercialHub hub = state.commercialHubs().stream()
                .filter(value -> hubId != null && hubId.equals(value.id())).findFirst().orElse(null);
        var owner = MarketHubOwner.resolve(state, hub).orElse(null);
        if (owner == null || !ownerId.equals(owner.entityId()) || !empireId.equals(owner.empireId())) return false;
        return owner.corporation() ? "CORPORATION".equals(ownerType) : "EMPIRE".equals(ownerType);
    }

    private double accountBalance(GameState state, String targetHubId) {
        return state.marketAccounts().stream().filter(account -> targetHubId.equals(account.hubId()))
                .mapToDouble(MarketAccount::unsettledSalesCredits).findFirst().orElse(0);
    }

    private double ownerFunds(GameState state, MarketHubOwner.Owner owner) {
        if (owner.corporation()) return state.corporations().stream().filter(value -> owner.entityId().equals(value.id()))
                .mapToDouble(Corporation::liquidCapitalReserves).findFirst().orElse(0);
        return state.empires().stream().filter(value -> owner.entityId().equals(value.id()))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElse(0);
    }

    private java.util.List<Empire> updateEmpires(GameState state, MarketHubOwner.Owner owner, double delta) {
        return state.empires().stream().map(empire -> !owner.corporation() && owner.entityId().equals(empire.id())
                ? new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(),
                empire.treasuryCredits() - delta, empire.corporateTaxRate(), empire.controlledSystemIds(),
                empire.ministries(), empire.systemGovernorAssignments(), empire.unlockedTechIds(),
                empire.activeShipDesignIds(), empire.corporateInterestExpenseDeductibility()) : empire).toList();
    }

    private java.util.List<Corporation> updateCorporations(GameState state, MarketHubOwner.Owner owner, double delta) {
        return state.corporations().stream().map(corporation -> owner.corporation() && owner.entityId().equals(corporation.id())
                ? new Corporation(corporation.id(), corporation.name(), corporation.empireId(),
                corporation.headquartersEntityId(), corporation.marketOrientation(),
                corporation.liquidCapitalReserves() - delta, corporation.ownedFacilityIds(),
                corporation.ownedShipIds(), corporation.claimedVeinIds(), corporation.controlledSystemIds()) : corporation).toList();
    }
}

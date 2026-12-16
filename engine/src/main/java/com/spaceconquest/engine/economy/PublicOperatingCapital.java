package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.governance.EmpirePolicyCatalog;
import java.util.*;
import java.util.function.ToDoubleFunction;

/** Tick-owned working capital transfers from the local system or empire treasury under policy. */
public final class PublicOperatingCapital {
    private PublicOperatingCapital() {}

    private record FundingRequest(IndustrialFacility facility, IndustryAccount account,
                                  OperatingReservePolicy policy, double required,
                                  double localAmount, double empireAmount) {
        FundingRequest withLocalAmount(double amount) {
            return new FundingRequest(facility, account, policy, required, amount, empireAmount);
        }
        FundingRequest withEmpireAmount(double amount) {
            return new FundingRequest(facility, account, policy, required, localAmount, amount);
        }
        double remaining() { return Math.max(0, required - localAmount); }
        double total() { return localAmount + empireAmount; }
        int priority() { return PowerPlantCatalog.forFacility(facility) == null ? 1 : 0; }
    }
    private record LocalAllocation(GameState state, List<FundingRequest> requests) {}

    public static GameState prepare(GameState state) {
        var requests = reserveRequests(state);
        if (requests.isEmpty()) return state;
        for (int priority = 0; priority <= 1; priority++) {
            int currentPriority = priority;
            var group = requests.stream().filter(request -> request.priority() == currentPriority).toList();
            var localAllocation = allocateLocal(state, group);
            state = localAllocation.state();
            var fullyAllocated = allocateEmpire(state, localAllocation.requests());
            state = applyFunding(state, fullyAllocated);
        }
        return state;
    }

    private static List<FundingRequest> reserveRequests(GameState state) {
        return state.industrialFacilities().stream()
                .filter(f -> IndustrialFacility.PUBLIC_STATE.equals(f.ownershipType()))
                .filter(f -> automaticallyFund(state, f, OperatingReservePolicy.forFacilityApplication(f.applicationId())))
                .map(facility -> request(state, facility))
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing((FundingRequest request) -> request.facility().planetId())
                        .thenComparing(request -> request.facility().id()))
                .toList();
    }

    private static FundingRequest request(GameState state, IndustrialFacility facility) {
        var policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
        var quote = FacilityOperatingReadiness.inspect(state, facility.ownerEntityId(), facility.id());
        var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id()))
                .findFirst().orElse(IndustryAccount.empty(facility.id()));
        double observedDailyCost = account.inputCostsCredits() + account.wageCostsCredits()
                + account.tariffCredits() + account.powerCostsCredits() + account.maintenanceCostsCredits();
        double dailyCost = Math.max(observedDailyCost, quote.dailyCostCredits());
        double reserveCap = policy.maximumCashCredits() * OperatingReservePolicy.capacityUnits(facility);
        double target = Math.min(reserveCap, dailyCost * policy.targetDays());
        double refillThreshold = Math.min(target, dailyCost * policy.refillBelowDays());
        if (!Double.isFinite(target) || target <= 0 || account.operatingCashCredits() >= refillThreshold) return null;
        double required = Math.max(0, target - account.operatingCashCredits());
        return required <= 0 ? null : new FundingRequest(facility, account, policy, required, 0, 0);
    }

    private static LocalAllocation allocateLocal(GameState state, List<FundingRequest> requests) {
        var assigned = new ArrayList<FundingRequest>();
        for (var entry : group(requests, request -> request.facility().planetId()).entrySet()) {
            var local = state.planetaryBalanceSheets().stream()
                    .filter(sheet -> sheet.planetId().equals(entry.getKey())).findFirst().orElse(null);
            double available = local == null ? 0 : Math.max(0,
                    local.uncollectedLocalCredits() - local.outstandingDebtCredits());
            double scale = fundingScale(entry.getValue(), available, FundingRequest::required);
            double transfer = 0;
            for (var request : entry.getValue()) {
                double localAmount = request.required() * scale;
                transfer += localAmount;
                assigned.add(request.withLocalAmount(localAmount));
            }
            if (local != null && transfer > 0) {
                var updated = local.withUncollectedLocalCredits(local.uncollectedLocalCredits() - transfer);
                state = state.withPlanetaryBalanceSheets(replaceSheet(state.planetaryBalanceSheets(), updated));
            }
        }
        return new LocalAllocation(state, List.copyOf(assigned));
    }

    private static List<FundingRequest> allocateEmpire(GameState state, List<FundingRequest> requests) {
        var assigned = new ArrayList<FundingRequest>();
        for (var entry : group(requests, request -> request.facility().ownerEntityId()).entrySet()) {
            var owner = state.empires().stream().filter(empire -> empire.id().equals(entry.getKey()))
                    .findFirst().orElse(null);
            double reserve = entry.getValue().stream().mapToDouble(request -> request.policy().treasuryReserveCredits())
                    .max().orElse(0);
            double available = owner == null ? 0 : Math.max(0, owner.treasuryCredits() - reserve);
            double scale = fundingScale(entry.getValue(), available, FundingRequest::remaining);
            for (var request : entry.getValue())
                assigned.add(request.withEmpireAmount(request.remaining() * scale));
        }
        return assigned;
    }

    private static GameState applyFunding(GameState state, List<FundingRequest> requests) {
        if (requests.stream().noneMatch(request -> request.total() > 0)) return state;
        var accounts = new HashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(account -> accounts.put(account.facilityId(), account));
        var localLedger = state.financialDebtLedger();
        var empireTransfers = new TreeMap<String, Double>();
        for (var request : requests) {
            if (request.total() <= 0) continue;
            var facility = request.facility();
            accounts.put(facility.id(), request.account().withOperatingCash(
                    request.account().operatingCashCredits() + request.total()));
            if (request.localAmount() > 0)
                localLedger = localLedger.recordCashTransfer("MUNICIPAL_BALANCE_SHEET", facility.planetId(),
                        "LOCAL_RESERVES", "INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH",
                        request.localAmount(), state.turn(), "PUBLIC_FACILITY_WORKING_CAPITAL",
                        facility.id() + ":" + state.turn() + ":local");
            if (request.empireAmount() > 0) {
                empireTransfers.merge(facility.ownerEntityId(), request.empireAmount(), Double::sum);
                localLedger = localLedger.recordCashTransfer("EMPIRE", facility.ownerEntityId(), "CASH",
                        "INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH", request.empireAmount(),
                        state.turn(), "PUBLIC_FACILITY_WORKING_CAPITAL",
                        facility.id() + ":" + state.turn() + ":empire");
            }
        }
        state = state.withIndustryAccounts(state.industryAccounts().stream()
                .map(account -> accounts.get(account.facilityId())).toList());
        for (var transfer : empireTransfers.entrySet())
            state = BusinessCash.change(state, transfer.getKey(), -transfer.getValue());
        if (localLedger != state.financialDebtLedger())
            state = state.toBuilder().financialDebtLedger(localLedger).build();
        return state;
    }

    private static <K> Map<K, List<FundingRequest>> group(List<FundingRequest> requests,
                                                           java.util.function.Function<FundingRequest, K> key) {
        var grouped = new TreeMap<K, List<FundingRequest>>(Comparator.comparing(Object::toString));
        for (var request : requests) grouped.computeIfAbsent(key.apply(request), ignored -> new ArrayList<>()).add(request);
        return grouped;
    }

    private static double fundingScale(List<FundingRequest> requests, double available,
                                       ToDoubleFunction<FundingRequest> requestedAmount) {
        double total = requests.stream().mapToDouble(requestedAmount).sum();
        if (!Double.isFinite(total) || total <= 0 || available <= 0) return 0;
        return Math.min(1, available / total);
    }

    private static List<PlanetaryBalanceSheet> replaceSheet(List<PlanetaryBalanceSheet> sheets,
                                                              PlanetaryBalanceSheet replacement) {
        return sheets.stream().map(sheet -> sheet.planetId().equals(replacement.planetId())
                ? replacement : sheet).toList();
    }

    static boolean automaticallyFund(GameState state, IndustrialFacility facility, OperatingReservePolicy policy) {
        if (!IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) return false;
        return policy.automaticFunding() || !EmpirePolicyCatalog.selectedEffect(state,
                facility.ownerEntityId(), "state_industry_operation", "require_funded_profitability");
    }
}

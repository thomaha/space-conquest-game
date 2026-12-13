package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Household-scale mining opportunity and material-specific annual output calibration. */
public record ArtisanMiningPolicy(double workerShare, List<Route> routes) {
    public record Route(String materialId, double rawOreKgPerMinerYear,
                        int seasonStartDay, int seasonDays) {
        public Route {
            if (materialId == null || materialId.isBlank()
                    || !Double.isFinite(rawOreKgPerMinerYear) || rawOreKgPerMinerYear <= 0
                    || seasonStartDay < 0 || seasonStartDay >= 365 || seasonDays < 1 || seasonDays > 365)
                throw new IllegalArgumentException("Invalid artisan mining route");
        }
        public boolean seasonOpen(long turn) {
            return Math.floorMod(Math.floorMod(turn, 365) - seasonStartDay, 365) < seasonDays;
        }
        public double kgPerWorkerDay() { return rawOreKgPerMinerYear / seasonDays; }
    }

    public record Harvest(List<GeologicalDeposit> deposits, OreInventory ore, long workers) {
        public Harvest { deposits = List.copyOf(deposits); }
    }

    public ArtisanMiningPolicy {
        if (!Double.isFinite(workerShare) || workerShare <= 0 || workerShare > 1
                || routes == null || routes.isEmpty()
                || routes.stream().map(Route::materialId).distinct().count() != routes.size())
            throw new IllegalArgumentException("Invalid artisan mining policy");
        routes = List.copyOf(routes);
    }

    public static ArtisanMiningPolicy load() {
        try (var input = ArtisanMiningPolicy.class.getResourceAsStream("/artisan_mining_policy.json")) {
            if (input == null) throw new IOException("Missing artisan mining policy");
            return new ObjectMapper().readValue(input, ArtisanMiningPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public long viableWorkers(String bodyId, long availableWorkers, long turn,
            Map<String, GeologicalDeposit> deposits, Map<String, Double> marketShortfallKg,
            Map<String, Double> householdStockKg, ArtisanConsumerGoodsPolicy craftPolicy,
            long artisanWorkers) {
        return viableWorkers(bodyId, availableWorkers, route -> route.seasonOpen(turn), deposits,
                marketShortfallKg, householdStockKg, craftPolicy, artisanWorkers);
    }

    public boolean hasViableOpportunityInCurrentReviewPeriod(String bodyId, long availableWorkers, long turn,
            ArtisanWorkforcePolicy workforcePolicy, Map<String, GeologicalDeposit> deposits,
            Map<String, Double> marketShortfallKg, Map<String, Double> householdStockKg,
            ArtisanConsumerGoodsPolicy craftPolicy, long artisanWorkers) {
        if (availableWorkers < 0 || workforcePolicy == null)
            throw new IllegalArgumentException("Artisan workforce and review policies are required");
        if (availableWorkers == 0) return false;
        return routes.stream().filter(route -> workforcePolicy.recurringSeasonOccursInCurrentPeriod(turn,
                        route.seasonStartDay(), route.seasonDays()))
                .anyMatch(route -> actionableWorkerCapacity(bodyId, route, deposits, marketShortfallKg,
                        householdStockKg, craftPolicy, artisanWorkers) > 0);
    }

    private long viableWorkers(String bodyId, long availableWorkers,
            java.util.function.Predicate<Route> routeEligible,
            Map<String, GeologicalDeposit> deposits, Map<String, Double> marketShortfallKg,
            Map<String, Double> householdStockKg, ArtisanConsumerGoodsPolicy craftPolicy,
            long artisanWorkers) {
        if (availableWorkers <= 0) return 0;
        double capacity = routes.stream().filter(routeEligible)
                .mapToDouble(route -> actionableWorkerCapacity(bodyId, route, deposits, marketShortfallKg,
                        householdStockKg, craftPolicy, artisanWorkers)).sum();
        return Math.min(availableWorkers, (long) Math.ceil(capacity));
    }

    private double actionableWorkerCapacity(String bodyId, Route route,
            Map<String, GeologicalDeposit> deposits, Map<String, Double> marketShortfallKg,
            Map<String, Double> householdStockKg, ArtisanConsumerGoodsPolicy craftPolicy,
            long artisanWorkers) {
        double reserve = craftPolicy.householdInputReserveKg(route.materialId(), artisanWorkers);
        double craftGap = Math.max(0, reserve - householdStockKg.getOrDefault(route.materialId(), 0.0));
        double remainingDemand = Math.max(0, marketShortfallKg.getOrDefault(route.materialId(), 0.0)) + craftGap;
        long workers = 0;
        for (var deposit : accessibleDeposits(bodyId, route.materialId(), deposits)) {
            if (remainingDemand <= 0) break;
            double supportedOre = Math.min(deposit.remainingVolumeKg(), remainingDemand);
            workers += (long) Math.ceil(supportedOre / route.kgPerWorkerDay());
            remainingDemand -= supportedOre;
        }
        return workers;
    }

    /** Reveals local small occurrences when artisans have a buyer or a household craft reserve to fill. */
    public List<GeologicalDeposit> prospectMinorOccurrences(String bodyId, long artisanWorkers,
            Map<String, GeologicalDeposit> deposits, Map<String, Double> marketShortfallKg,
            Map<String, Double> householdStockKg, ArtisanConsumerGoodsPolicy craftPolicy) {
        if (artisanWorkers <= 0) return List.of();
        var found = new ArrayList<GeologicalDeposit>();
        var localDeposits = deposits.values().stream().filter(deposit -> deposit.planetId().equals(bodyId)).toList();
        for (Route route : routes) {
            double craftGap = Math.max(0, craftPolicy.householdInputReserveKg(route.materialId(), artisanWorkers)
                    - householdStockKg.getOrDefault(route.materialId(), 0.0));
            if (marketShortfallKg.getOrDefault(route.materialId(), 0.0) + craftGap <= 0) continue;
            boolean knownMinorReserve = localDeposits.stream().anyMatch(deposit ->
                    deposit.materialId().equals(route.materialId()) && deposit.artisanalOccurrence()
                            && deposit.isDiscovered() && deposit.remainingVolumeKg() > 0);
            if (knownMinorReserve) continue;
            localDeposits.stream().filter(deposit -> deposit.materialId().equals(route.materialId())
                            && deposit.artisanalOccurrence() && !deposit.isDiscovered()
                            && deposit.remainingVolumeKg() > 0
                            && (deposit.ownerEntityId() == null || deposit.ownerEntityId().isBlank()))
                    .min(Comparator.comparing(GeologicalDeposit::id))
                    .map(GeologicalDeposit::discoveredUnclaimed).ifPresent(found::add);
        }
        return List.copyOf(found);
    }

    public Harvest harvest(String bodyId, long turn, long workers,
                           Map<String, GeologicalDeposit> deposits,
                           Map<String, Double> householdInputsKg,
                           Map<String, Double> marketShortfallKg,
                           ArtisanConsumerGoodsPolicy craftPolicy) {
        return harvest(bodyId, turn, workers, workers, deposits, householdInputsKg,
                marketShortfallKg, craftPolicy);
    }

    public Harvest harvest(String bodyId, long turn, long workers, long artisanWorkers,
                           Map<String, GeologicalDeposit> deposits,
                           Map<String, Double> householdInputsKg,
                           Map<String, Double> marketShortfallKg,
                           ArtisanConsumerGoodsPolicy craftPolicy) {
        if (workers < 0 || artisanWorkers < 0 || craftPolicy == null)
            throw new IllegalArgumentException("Invalid artisan mining workforce");
        long remainingWorkers = Math.max(0, workers);
        if (remainingWorkers == 0) return new Harvest(List.of(), OreInventory.empty(), 0);
        List<Route> eligible = routes.stream().filter(route -> route.seasonOpen(turn))
                .filter(route -> actionableKg(bodyId, route, deposits, householdInputsKg,
                        marketShortfallKg, craftPolicy, artisanWorkers) > 0)
                .sorted(Comparator.<Route>comparingDouble(route -> reserveGap(route, artisanWorkers,
                                householdInputsKg, craftPolicy)).reversed()
                        .thenComparing(Route::materialId)).toList();
        var changed = new HashMap<String, GeologicalDeposit>();
        var lots = new ArrayList<OreLot>();
        long workersUsed = 0;
        for (Route route : eligible) {
            if (remainingWorkers == 0) break;
            double remainingDemand = actionableKg(bodyId, route, deposits, householdInputsKg,
                    marketShortfallKg, craftPolicy, artisanWorkers);
            for (var deposit : accessibleDeposits(bodyId, route.materialId(), deposits)) {
                if (remainingWorkers == 0 || remainingDemand <= 0) break;
                double supportedOre = Math.min(deposit.remainingVolumeKg(), remainingDemand);
                long assigned = Math.min(remainingWorkers,
                        (long) Math.ceil(supportedOre / route.kgPerWorkerDay()));
                double extracted = Math.min(supportedOre, assigned * route.kgPerWorkerDay());
                if (assigned <= 0 || extracted <= 0) continue;
                extractFromDeposit(deposit, extracted, changed, lots);
                remainingWorkers -= assigned;
                workersUsed += assigned;
                remainingDemand -= extracted;
            }
        }
        return new Harvest(new ArrayList<>(changed.values()), new OreInventory(lots),
                workersUsed);
    }

    private double reserveGap(Route route, long workers, Map<String, Double> stock,
                              ArtisanConsumerGoodsPolicy craftPolicy) {
        double target = craftPolicy.householdInputReserveKg(route.materialId(), workers);
        return Math.max(0, target - stock.getOrDefault(route.materialId(), 0.0));
    }

    private double actionableKg(String bodyId, Route route,
            Map<String, GeologicalDeposit> deposits, Map<String, Double> householdStockKg,
            Map<String, Double> marketShortfallKg, ArtisanConsumerGoodsPolicy craftPolicy,
            long artisanWorkers) {
        double reserveGap = reserveGap(route, artisanWorkers, householdStockKg, craftPolicy);
        double buyerShortfall = marketShortfallKg.getOrDefault(route.materialId(), 0.0);
        double localReserve = accessibleDeposits(bodyId, route.materialId(), deposits).stream()
                .mapToDouble(GeologicalDeposit::remainingVolumeKg).sum();
        return Math.min(localReserve, reserveGap + buyerShortfall);
    }

    private void extractFromDeposit(GeologicalDeposit deposit, double amountKg,
                         Map<String, GeologicalDeposit> changed, List<OreLot> lots) {
        double taken = Math.min(amountKg, deposit.remainingVolumeKg());
        if (taken <= 0) return;
        changed.put(deposit.id(), deposit.withRemainingVolumeKg(deposit.remainingVolumeKg() - taken));
        lots.add(new OreLot(deposit.materialId(), deposit.id(), taken, deposit.effectiveAssay()));
    }

    private List<GeologicalDeposit> accessibleDeposits(String bodyId, String materialId,
                               Map<String, GeologicalDeposit> deposits) {
        return deposits.values().stream().filter(deposit -> accessible(deposit, bodyId, materialId))
                .sorted(Comparator.comparing(GeologicalDeposit::id)).toList();
    }

    private boolean accessible(GeologicalDeposit deposit, String bodyId, String materialId) {
        return bodyId.equals(deposit.planetId()) && materialId.equals(deposit.materialId())
                && deposit.isDiscovered() && deposit.remainingVolumeKg() > 0
                && (deposit.ownerEntityId() == null || deposit.ownerEntityId().isBlank());
    }
}

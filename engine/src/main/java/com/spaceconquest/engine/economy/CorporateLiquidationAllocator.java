package com.spaceconquest.engine.economy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Creates deterministic in-kind allocations without requiring an asset auction. */
public final class CorporateLiquidationAllocator {
    private CorporateLiquidationAllocator() {}

    public record Claim(String creditorType, String creditorId, double amountCredits) {
        public Claim {
            if (creditorType == null || creditorType.isBlank() || creditorId == null || creditorId.isBlank()
                    || !validPositive(amountCredits)) throw new IllegalArgumentException("Invalid liquidation claim");
        }
    }

    public record Asset(String assetId, double realizableValueCredits, boolean divisible, double quantity) {
        public Asset(String assetId, double realizableValueCredits, boolean divisible) {
            this(assetId, realizableValueCredits, divisible, 1.0);
        }
        public Asset {
            if (assetId == null || assetId.isBlank() || !validNonNegative(realizableValueCredits)
                    || !validNonNegative(quantity))
                throw new IllegalArgumentException("Invalid liquidation asset");
        }
    }

    public record Allocation(String assetId, String creditorType, String creditorId,
                             double assetFraction, double assetQuantity, double assetValueCredits,
                             double claimCreditCredits) {
        public Allocation(String assetId, String creditorType, String creditorId,
                double assetFraction, double assetValueCredits, double claimCreditCredits) {
            this(assetId, creditorType, creditorId, assetFraction, assetFraction,
                    assetValueCredits, claimCreditCredits);
        }
        public Allocation {
            if (assetId == null || assetId.isBlank() || creditorType == null || creditorType.isBlank()
                    || creditorId == null || creditorId.isBlank() || !validNonNegative(assetFraction)
                    || assetFraction > 1.0 + 1e-9 || !validNonNegative(assetQuantity)
                    || !validNonNegative(assetValueCredits) || !validNonNegative(claimCreditCredits))
                throw new IllegalArgumentException("Invalid liquidation allocation");
        }
    }

    public record Plan(List<Allocation> allocations, Map<String, Double> remainingClaimsCredits,
                       List<String> undistributedAssetIds) {
        public Plan {
            allocations = List.copyOf(allocations);
            remainingClaimsCredits = Map.copyOf(remainingClaimsCredits);
            undistributedAssetIds = List.copyOf(undistributedAssetIds);
            validateAssetShares(allocations);
        }
    }

    private static void validateAssetShares(List<Allocation> allocations) {
        Map<String, Double> fractionByAsset = new HashMap<>();
        Map<String, Double> quantityPerFraction = new HashMap<>();
        for (Allocation allocation : allocations) {
            fractionByAsset.merge(allocation.assetId(), allocation.assetFraction(), Double::sum);
            if (allocation.assetFraction() <= 1e-9) continue;
            double ratio = allocation.assetQuantity() / allocation.assetFraction();
            Double prior = quantityPerFraction.putIfAbsent(allocation.assetId(), ratio);
            if (prior != null && Math.abs(prior - ratio) > Math.max(1e-6, prior * 1e-9))
                throw new IllegalArgumentException("Liquidation asset quantities do not match allocation fractions");
        }
        if (fractionByAsset.values().stream().anyMatch(fraction -> fraction > 1.0 + 1e-8))
            throw new IllegalArgumentException("Liquidation allocations exceed an asset's available fraction");
    }

    public static Plan allocate(List<Asset> assets, List<Claim> claims) {
        List<Claim> orderedClaims = claims == null ? List.of() : claims.stream()
                .sorted(Comparator.comparing(Claim::creditorType).thenComparing(Claim::creditorId)).toList();
        Map<Creditor, Double> original = aggregateClaims(orderedClaims);
        Map<Creditor, Double> remaining = new LinkedHashMap<>(original);
        List<Allocation> allocations = new ArrayList<>();
        List<String> undistributed = new ArrayList<>();
        List<Asset> orderedAssets = assets == null ? List.of() : assets.stream()
                .sorted(Comparator.comparing(Asset::divisible).reversed()
                        .thenComparingDouble(Asset::realizableValueCredits).thenComparing(Asset::assetId)).toList();
        for (Asset asset : orderedAssets) {
            if (asset.realizableValueCredits() <= 1e-9) allocateZeroValueAsset(asset, original, remaining,
                    allocations, undistributed);
            else if (asset.divisible()) distributeDivisible(asset, original, remaining, allocations, undistributed);
            else allocateWholeAsset(asset, original, remaining, allocations, undistributed);
        }
        return new Plan(allocations, remainingClaims(remaining), undistributed);
    }

    private static void allocateZeroValueAsset(Asset asset, Map<Creditor, Double> original,
            Map<Creditor, Double> remaining, List<Allocation> allocations, List<String> undistributed) {
        List<Creditor> eligible = remaining.keySet().stream()
                .filter(creditor -> remaining.getOrDefault(creditor, 0.0) > 1e-9).toList();
        if (eligible.isEmpty()) {
            undistributed.add(asset.assetId());
            return;
        }
        if (!asset.divisible()) {
            Creditor selected = eligible.stream().min(Comparator.comparingDouble((Creditor creditor) ->
                    recoveredShare(creditor, original, remaining))
                    .thenComparing(Creditor::type).thenComparing(Creditor::id)).orElseThrow();
            allocations.add(new Allocation(asset.assetId(), selected.type(), selected.id(), 1.0, 0.0, 0.0));
            return;
        }
        double totalWeight = eligible.stream().mapToDouble(creditor -> original.getOrDefault(creditor, 0.0)).sum();
        double allocatedFraction = 0.0;
        for (int index = 0; index < eligible.size(); index++) {
            Creditor creditor = eligible.get(index);
            double fraction = index == eligible.size() - 1 ? 1.0 - allocatedFraction
                    : totalWeight <= 1e-9 ? 1.0 / eligible.size()
                    : original.getOrDefault(creditor, 0.0) / totalWeight;
            allocatedFraction += fraction;
            allocations.add(new Allocation(asset.assetId(), creditor.type(), creditor.id(), fraction,
                    asset.quantity() * fraction, 0.0, 0.0));
        }
    }

    private static Map<Creditor, Double> aggregateClaims(List<Claim> claims) {
        Map<Creditor, Double> totals = new LinkedHashMap<>();
        for (Claim claim : claims) totals.merge(new Creditor(claim.creditorType(), claim.creditorId()),
                claim.amountCredits(), Double::sum);
        return totals;
    }

    private static void distributeDivisible(Asset asset, Map<Creditor, Double> original,
            Map<Creditor, Double> remaining, List<Allocation> allocations, List<String> undistributed) {
        double distributed = 0.0;
        double pool = asset.realizableValueCredits();
        while (pool > 1e-9) {
            List<Creditor> eligible = remaining.keySet().stream()
                    .filter(creditor -> remaining.getOrDefault(creditor, 0.0) > 1e-9).toList();
            double totalWeight = eligible.stream().mapToDouble(creditor -> original.getOrDefault(creditor, 0.0)).sum();
            if (totalWeight <= 1e-9) break;
            double availablePool = pool;
            List<Creditor> capped = eligible.stream().filter(creditor ->
                    availablePool * original.getOrDefault(creditor, 0.0) / totalWeight
                            >= remaining.getOrDefault(creditor, 0.0) - 1e-9).toList();
            if (capped.isEmpty()) {
                for (Creditor creditor : eligible) {
                    double share = pool * original.getOrDefault(creditor, 0.0) / totalWeight;
                    recordDivisibleAllocation(asset, creditor, share, remaining, allocations);
                    distributed += share;
                }
                pool = 0.0;
            } else {
                for (Creditor creditor : capped) {
                    double value = remaining.getOrDefault(creditor, 0.0);
                    recordDivisibleAllocation(asset, creditor, value, remaining, allocations);
                    distributed += value;
                    pool -= value;
                }
            }
        }
        if (asset.realizableValueCredits() - distributed > 1e-6) undistributed.add(asset.assetId());
    }

    private static void recordDivisibleAllocation(Asset asset, Creditor creditor, double value,
            Map<Creditor, Double> remaining, List<Allocation> allocations) {
        if (value <= 1e-9) return;
        double claim = remaining.getOrDefault(creditor, 0.0);
        double recovered = Math.min(value, claim);
        allocations.add(new Allocation(asset.assetId(), creditor.type(), creditor.id(),
                recovered / asset.realizableValueCredits(), asset.quantity() * recovered
                        / asset.realizableValueCredits(), recovered, recovered));
        remaining.put(creditor, Math.max(0.0, claim - recovered));
    }

    private static void allocateWholeAsset(Asset asset, Map<Creditor, Double> original,
            Map<Creditor, Double> remaining, List<Allocation> allocations, List<String> undistributed) {
        Creditor selected = remaining.keySet().stream().filter(creditor -> remaining.get(creditor) > 1e-9)
                .min(Comparator.comparingDouble((Creditor creditor) ->
                        recoveredShare(creditor, original, remaining))
                        .thenComparing(Creditor::type).thenComparing(Creditor::id)).orElse(null);
        if (selected == null) {
            undistributed.add(asset.assetId());
            return;
        }
        double claimCredit = Math.min(asset.realizableValueCredits(), remaining.get(selected));
        allocations.add(new Allocation(asset.assetId(), selected.type(), selected.id(), 1.0,
                asset.quantity(), asset.realizableValueCredits(), claimCredit));
        remaining.put(selected, remaining.get(selected) - claimCredit);
    }

    private static double recoveredShare(Creditor creditor, Map<Creditor, Double> original,
                                         Map<Creditor, Double> remaining) {
        double claim = original.getOrDefault(creditor, 0.0);
        return claim <= 1e-9 ? 1.0 : (claim - remaining.getOrDefault(creditor, claim)) / claim;
    }

    private static Map<String, Double> remainingClaims(Map<Creditor, Double> remaining) {
        Map<String, Double> result = new LinkedHashMap<>();
        remaining.forEach((creditor, amount) -> {
            if (amount > 1e-9) result.put(creditor.type() + ":" + creditor.id(), amount);
        });
        return result;
    }

    private static boolean validNonNegative(double value) {
        return Double.isFinite(value) && value >= 0.0;
    }

    private static boolean validPositive(double value) {
        return Double.isFinite(value) && value > 0.0;
    }

    private record Creditor(String type, String id) {}
}

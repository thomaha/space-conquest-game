package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.AtmosphericProfileCatalog;
import com.spaceconquest.engine.GameState;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.*;

/** A material quantity per process batch and the physical source that supplies it. */
public record ProcessInput(Source source, String materialId, double kgPerBatch, double minimumPartialPressureAtm) {
    private record DepositKey(String body, String material) {}
    private static final ReferenceQueue<List<GeologicalDeposit>> DEPOSIT_INDEX_QUEUE = new ReferenceQueue<>();
    private static final Map<IdentityListReference, DepositIndex> DEPOSIT_INDEXES = new HashMap<>();

    private static final class IdentityListReference extends WeakReference<List<GeologicalDeposit>> {
        private final int identityHash;

        private IdentityListReference(List<GeologicalDeposit> deposits,
                                      ReferenceQueue<List<GeologicalDeposit>> queue) {
            super(deposits, queue);
            identityHash = System.identityHashCode(deposits);
        }

        @Override public int hashCode() { return identityHash; }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof IdentityListReference reference)) return false;
            List<GeologicalDeposit> deposits = get();
            return deposits != null && deposits == reference.get();
        }
    }

    /** Immutable body-and-material lookup for one deposit snapshot. */
    public static final class DepositIndex {
        private final Map<DepositKey, List<GeologicalDeposit>> depositsBySource;

        public DepositIndex(Collection<GeologicalDeposit> deposits) {
            Map<DepositKey, List<GeologicalDeposit>> grouped = new HashMap<>();
            for (GeologicalDeposit deposit : deposits) {
                if (!deposit.isDiscovered()) continue;
                grouped.computeIfAbsent(new DepositKey(deposit.planetId(), deposit.materialId()),
                        ignored -> new ArrayList<>()).add(deposit);
            }
            grouped.replaceAll((key, values) -> values.stream()
                    .sorted(Comparator.comparing(GeologicalDeposit::id)).toList());
            depositsBySource = Map.copyOf(grouped);
        }

        private List<GeologicalDeposit> deposits(String body, String material) {
            return depositsBySource.getOrDefault(new DepositKey(body, material), List.of());
        }

        public double availableKg(String body, String material) {
            return deposits(body, material).stream()
                    .mapToDouble(deposit -> Math.max(0, deposit.remainingVolumeKg())).sum();
        }

        private double availableKg(String body, String material, Map<String, GeologicalDeposit> current) {
            return deposits(body, material).stream().map(snapshot -> current.get(snapshot.id())).filter(Objects::nonNull)
                    .mapToDouble(deposit -> Math.max(0, deposit.remainingVolumeKg())).sum();
        }
    }

    public enum Source { MARKET, DEPOSIT, WILD_RESOURCE_STOCK, SURFACE_LIQUID_WATER, AMBIENT_ATMOSPHERE }
    public ProcessInput(Source source, String materialId, double kgPerBatch) {
        this(source, materialId, kgPerBatch, 0);
    }
    public ProcessInput {
        if (source == null || materialId == null || materialId.isBlank() || !Double.isFinite(kgPerBatch) || kgPerBatch <= 0
                || !Double.isFinite(minimumPartialPressureAtm) || minimumPartialPressureAtm < 0
                || minimumPartialPressureAtm > 0 && source != Source.AMBIENT_ATMOSPHERE)
            throw new IllegalArgumentException("Invalid process input");
    }

    public static Map<String, Double> purchased(List<ProcessInput> inputs) {
        var result = new TreeMap<String, Double>();
        inputs.stream().filter(i -> i.source == Source.MARKET).forEach(i -> result.merge(i.materialId, i.kgPerBatch, Double::sum));
        return Map.copyOf(result);
    }

    public static boolean environmentAvailable(GameState state, String body, List<ProcessInput> inputs) {
        if (inputs.stream().noneMatch(i -> i.source == Source.SURFACE_LIQUID_WATER || i.source == Source.AMBIENT_ATMOSPHERE)) return true;
        for (var system : state.solarSystems()) for (var planet : system.planets()) {
            if (planet.id().equals(body)) return environmentAvailable(planet.hasLiquidWater(), planet.atmosphere(), inputs);
            for (var moon : planet.moons()) if (moon.id().equals(body))
                return environmentAvailable(moon.hasLiquidWater(), moon.atmosphere(), inputs);
        }
        return false;
    }
    public static boolean environmentAvailable(boolean water, String atmosphere, List<ProcessInput> inputs) {
        if (!water && inputs.stream().anyMatch(i -> i.source == Source.SURFACE_LIQUID_WATER)) return false;
        return inputs.stream().filter(i -> i.source == Source.AMBIENT_ATMOSPHERE)
                .allMatch(input -> {
                    double partialPressure = AtmosphericProfileCatalog.partialPressureAtm(atmosphere, input.materialId);
                    return partialPressure > 1e-12
                            && partialPressure + 1e-12 >= input.minimumPartialPressureAtm;
                });
    }

    /** Bound only non-market sources; live settlement separately checks the current hub ledger. */
    public static double maximumBatches(GameState state, String body, List<ProcessInput> inputs, Collection<GeologicalDeposit> deposits) {
        return maximumBatches(state, body, inputs, deposits, wildStocks(state));
    }

    public static double maximumBatches(GameState state, String body, List<ProcessInput> inputs,
                                        Collection<GeologicalDeposit> deposits,
                                        Map<String, com.spaceconquest.engine.ecology.WildResourceStock> wildStocks) {
        if (!environmentAvailable(state, body, inputs)) return 0;
        var depositsNeeded = depositNeeds(inputs);
        var wildNeeded = wildResourceNeeds(inputs);
        if (depositsNeeded.isEmpty() && wildNeeded.isEmpty()) return Double.MAX_VALUE;
        DepositIndex index = deposits == state.geologicalDeposits() ? indexForState(state) : null;
        double maximum = Double.MAX_VALUE;
        for (var need : depositsNeeded.entrySet()) {
            double available = index == null ? availableKg(deposits, body, need.getKey())
                    : index.availableKg(body, need.getKey());
            maximum = Math.min(maximum, available / need.getValue());
        }
        for (var need : wildNeeded.entrySet())
            maximum = Math.min(maximum, availableWildKg(wildStocks.values(), body, need.getKey()) / need.getValue());
        return maximum;
    }

    public static double maximumBatches(GameState state, String body, List<ProcessInput> inputs,
                                        DepositIndex index, Map<String, GeologicalDeposit> currentDeposits) {
        return maximumBatches(state, body, inputs, index, currentDeposits, wildStocks(state));
    }

    public static double maximumBatches(GameState state, String body, List<ProcessInput> inputs,
                                        DepositIndex index, Map<String, GeologicalDeposit> currentDeposits,
                                        Map<String, com.spaceconquest.engine.ecology.WildResourceStock> wildStocks) {
        if (!environmentAvailable(state, body, inputs)) return 0;
        var depositsNeeded = depositNeeds(inputs);
        var wildNeeded = wildResourceNeeds(inputs);
        if (depositsNeeded.isEmpty() && wildNeeded.isEmpty()) return Double.MAX_VALUE;
        double maximum = Double.MAX_VALUE;
        for (var need : depositsNeeded.entrySet())
            maximum = Math.min(maximum, index.availableKg(body, need.getKey(), currentDeposits) / need.getValue());
        for (var need : wildNeeded.entrySet())
            maximum = Math.min(maximum, availableWildKg(wildStocks.values(), body, need.getKey()) / need.getValue());
        return maximum;
    }

    private static Map<String, com.spaceconquest.engine.ecology.WildResourceStock> wildStocks(GameState state) {
        var result = new HashMap<String, com.spaceconquest.engine.ecology.WildResourceStock>();
        for (var stock : state.wildResourceStocks()) result.put(stock.id(), stock);
        return result;
    }

    private static Map<String, Double> wildResourceNeeds(List<ProcessInput> inputs) {
        var result = new TreeMap<String, Double>();
        inputs.stream().filter(i -> i.source == Source.WILD_RESOURCE_STOCK)
                .forEach(i -> result.merge(i.materialId, i.kgPerBatch, Double::sum));
        return result;
    }

    private static double availableWildKg(Collection<com.spaceconquest.engine.ecology.WildResourceStock> stocks,
                                          String body, String resource) {
        return stocks.stream().filter(stock -> stock.bodyId().equals(body) && stock.resourceId().equals(resource))
                .mapToDouble(com.spaceconquest.engine.ecology.WildResourceStock::dailyHarvestRemainingKg).sum();
    }

    public static DepositIndex indexForState(GameState state) {
        List<GeologicalDeposit> deposits = state.geologicalDeposits();
        synchronized (DEPOSIT_INDEXES) {
            IdentityListReference reference;
            while ((reference = (IdentityListReference) DEPOSIT_INDEX_QUEUE.poll()) != null)
                DEPOSIT_INDEXES.remove(reference);
            var lookup = new IdentityListReference(deposits, null);
            DepositIndex cached = DEPOSIT_INDEXES.get(lookup);
            if (cached != null) return cached;
            DepositIndex created = new DepositIndex(deposits);
            DEPOSIT_INDEXES.put(new IdentityListReference(deposits, DEPOSIT_INDEX_QUEUE), created);
            return created;
        }
    }

    private static double availableKg(Collection<GeologicalDeposit> deposits, String body, String material) {
        return deposits.stream().filter(deposit -> eligible(deposit, body, material))
                .mapToDouble(deposit -> Math.max(0, deposit.remainingVolumeKg())).sum();
    }

    public static void consumeDeposits(Map<String, GeologicalDeposit> deposits, String body, List<ProcessInput> inputs, double batches) {
        extractDeposits(deposits, body, inputs, batches);
    }

    public static OreInventory extractDeposits(Map<String, GeologicalDeposit> deposits, String body, List<ProcessInput> inputs, double batches) {
        return extractDeposits(new DepositIndex(deposits.values()), deposits, body, inputs, batches);
    }

    public static OreInventory extractDeposits(DepositIndex index, Map<String, GeologicalDeposit> deposits,
                                               String body, List<ProcessInput> inputs, double batches) {
        if (!Double.isFinite(batches) || batches < 0) throw new IllegalArgumentException("Invalid process quantity");
        var lots = new ArrayList<OreLot>();
        var needs = depositNeeds(inputs);
        for (var need : needs.entrySet()) {
            double required = need.getValue() * batches;
            double available = index.availableKg(body, need.getKey(), deposits);
            if (!Double.isFinite(required) || available + 1e-6 < required)
                throw new IllegalStateException("Process exceeded its quoted deposit input");
        }
        for (var need : needs.entrySet()) {
            double remaining = need.getValue() * batches;
            for (var snapshot : index.deposits(body, need.getKey())) {
                var deposit = deposits.get(snapshot.id());
                if (deposit == null || !eligible(deposit, body, need.getKey())) continue;
                double taken = Math.min(remaining, Math.max(0, deposit.remainingVolumeKg()));
                if (taken > 0) lots.add(new OreLot(deposit.materialId(), deposit.id(), taken, deposit.effectiveAssay()));
                deposits.put(deposit.id(), deposit.withRemainingVolumeKg(deposit.remainingVolumeKg() - taken));
                remaining -= taken;
                if (remaining <= 1e-8) break;
            }
            if (remaining > 1e-6) throw new IllegalStateException("Process exceeded its quoted deposit input");
        }
        return new OreInventory(lots);
    }

    private static Map<String, Double> depositNeeds(List<ProcessInput> inputs) {
        var result = new TreeMap<String, Double>();
        inputs.stream().filter(i -> i.source == Source.DEPOSIT).forEach(i -> result.merge(i.materialId, i.kgPerBatch, Double::sum));
        return result;
    }

    public static void extractWildResources(
            Map<String, com.spaceconquest.engine.ecology.WildResourceStock> stocks, String body,
            List<ProcessInput> inputs, double batches) {
        if (!Double.isFinite(batches) || batches < 0) throw new IllegalArgumentException("Invalid process quantity");
        for (var need : wildResourceNeeds(inputs).entrySet()) {
            double required = need.getValue() * batches;
            double available = availableWildKg(stocks.values(), body, need.getKey());
            if (!Double.isFinite(required) || available + 1e-6 < required)
                throw new IllegalStateException("Process exceeded its quoted renewable stock input: body="
                        + body + ", resource=" + need.getKey() + ", batches=" + batches
                        + ", requiredKg=" + required + ", availableKg=" + available);
        }
        for (var need : wildResourceNeeds(inputs).entrySet()) {
            double remaining = need.getValue() * batches;
            for (var stock : stocks.values().stream()
                    .filter(item -> item.bodyId().equals(body) && item.resourceId().equals(need.getKey()))
                    .sorted(Comparator.comparing(com.spaceconquest.engine.ecology.WildResourceStock::id)).toList()) {
                var harvest = stock.harvest(remaining);
                stocks.put(stock.id(), harvest.remainingStock());
                remaining -= harvest.harvestedKg();
                if (remaining <= 1e-8) break;
            }
            if (remaining > 1e-6) throw new IllegalStateException("Process exceeded its quoted renewable stock input: body="
                    + body + ", resource=" + need.getKey() + ", batches=" + batches
                    + ", remainingKg=" + remaining);
        }
    }
    public static boolean assaysSupported(IndustryRecipeCatalog.Recipe recipe, String body, Collection<GeologicalDeposit> deposits) {
        return assaysSupported(recipe, body, new DepositIndex(deposits));
    }

    public static boolean assaysSupported(IndustryRecipeCatalog.Recipe recipe, String body, DepositIndex index) {
        for (var need : depositNeeds(recipe.inputSources()).entrySet()) {
            if (Math.abs(recipe.outputsKg().getOrDefault(need.getKey(), 0.0) - need.getValue()) < 1e-6) continue;
            if (index.deposits(body, need.getKey()).stream().anyMatch(d -> d.remainingVolumeKg() > 0
                    && !d.effectiveAssay().sameElementalComposition(OreAssay.standard(need.getKey())))) return false;
        }
        return true;
    }
    private static boolean eligible(GeologicalDeposit deposit, String body, String material) {
        return deposit.planetId().equals(body) && deposit.materialId().equals(material) && deposit.isDiscovered();
    }
}

package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.Comparator;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleBiFunction;

/** Shared rules for matching graded manufactured stock to a minimum-grade requirement. */
public final class MaterialGradePolicy {
    private static final List<Material> MATERIALS = loadCatalog();
    private static final Map<String, Material> MATERIAL_BY_ID = indexMaterials(MATERIALS);
    private static final Map<String, List<String>> QUALIFYING_MATERIAL_IDS = indexQualifyingMaterials(MATERIALS);
    private static final Map<String, List<Material>> MATERIALS_BY_GRADE_FAMILY = indexGradeFamilies(MATERIALS);
    public record MarketStock(double availableKg, double pricePerKg) {}
    public record InputPlan(double batches, Map<String, Double> purchaseKg, double costCredits) {
        public InputPlan { purchaseKg = Map.copyOf(purchaseKg); }
    }

    private MaterialGradePolicy() {}

    private static final class MarketStockView extends AbstractMap<String, MarketStock> {
        private final Map<String, com.spaceconquest.engine.MarketOrder> orders;
        private final ToDoubleBiFunction<String, com.spaceconquest.engine.MarketOrder> price;
        private final Map<String, MarketStock> resolved = new HashMap<>();

        private MarketStockView(Map<String, com.spaceconquest.engine.MarketOrder> orders,
                                ToDoubleBiFunction<String, com.spaceconquest.engine.MarketOrder> price) {
            this.orders = orders;
            this.price = price;
        }

        @Override
        public MarketStock get(Object key) {
            if (!(key instanceof String id)) return null;
            MarketStock cached = resolved.get(id);
            if (cached != null) return cached;
            var order = orders.get(id);
            if (order == null) return null;
            var result = new MarketStock(order.supplyKg(), price.applyAsDouble(id, order));
            resolved.put(id, result);
            return result;
        }

        @Override
        public int size() {
            return orders.size();
        }

        @Override
        public Set<Entry<String, MarketStock>> entrySet() {
            return new AbstractSet<>() {
                @Override
                public Iterator<Entry<String, MarketStock>> iterator() {
                    var ids = orders.keySet().iterator();
                    return new Iterator<>() {
                        @Override public boolean hasNext() { return ids.hasNext(); }
                        @Override public Entry<String, MarketStock> next() {
                            String id = ids.next();
                            return Map.entry(id, get(id));
                        }
                    };
                }

                @Override
                public int size() {
                    return orders.size();
                }
            };
        }
    }

    public static List<String> qualifyingMaterialIds(String requiredMaterialId, Collection<Material> catalog) {
        if (usesDefaultCatalog(catalog)) {
            List<String> qualifying = QUALIFYING_MATERIAL_IDS.get(requiredMaterialId);
            return qualifying == null ? List.of(requiredMaterialId) : qualifying;
        }
        Material required = catalog.stream().filter(material -> material.id().equals(requiredMaterialId))
                .findFirst().orElse(null);
        if (required == null || required.gradeFamily() == null) return List.of(requiredMaterialId);
        return catalog.stream()
                .filter(material -> required.gradeFamily().equals(material.gradeFamily())
                        && material.grade() >= required.grade())
                .sorted(Comparator.comparingInt(Material::grade).thenComparing(Material::id))
                .map(Material::id)
                .toList();
    }

    public static int minimumGrade(String materialId, Collection<Material> catalog) {
        return gradeOf(materialId, catalog);
    }

    public static Map<String, Double> allocateSources(Map<String, Double> requirements,
            Map<String, Double> availableSources, Collection<Material> catalog) {
        var remaining = new HashMap<String, Double>(availableSources);
        var allocated = new HashMap<String, Double>();
        var orderedRequirements = requirements.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Double>>comparingInt(
                        entry -> gradeOf(entry.getKey(), catalog)).reversed()
                        .thenComparing(Map.Entry::getKey)).toList();
        for (var requirement : orderedRequirements) {
            double needed = requirement.getValue();
            double tolerance = quantityTolerance(needed);
            for (String candidate : qualifyingMaterialIds(requirement.getKey(), catalog)) {
                double quantity = Math.min(needed, remaining.getOrDefault(candidate, 0.0));
                if (quantity > 0) {
                    allocated.merge(candidate, quantity, Double::sum);
                    remaining.put(candidate, remaining.get(candidate) - quantity);
                    needed -= quantity;
                }
                if (needed <= tolerance) break;
            }
            if (needed > tolerance) return Map.of();
        }
        return Map.copyOf(allocated);
    }

    /** Returns the recipe inputs still needing purchase after allocating inventory already held by a facility. */
    public static Map<String, Double> requirementsAfterStock(Map<String, Double> requirements,
            Map<String, Double> heldStock, Collection<Material> catalog) {
        var remaining = new HashMap<String, Double>();
        heldStock.forEach((id, kg) -> {
            if (id != null && kg != null && Double.isFinite(kg) && kg > 0) remaining.put(id, kg);
        });
        var deficits = new HashMap<String, Double>();
        var ordered = requirements.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Double>>comparingInt(
                        entry -> gradeOf(entry.getKey(), catalog)).reversed()
                        .thenComparing(Map.Entry::getKey)).toList();
        for (var requirement : ordered) {
            double needed = Math.max(0, requirement.getValue());
            double tolerance = quantityTolerance(needed);
            for (String candidate : qualifyingMaterialIds(requirement.getKey(), catalog)) {
                double used = Math.min(needed, remaining.getOrDefault(candidate, 0.0));
                if (used > 0) {
                    remaining.put(candidate, remaining.get(candidate) - used);
                    needed -= used;
                }
                if (needed <= tolerance) break;
            }
            if (needed > tolerance) deficits.put(requirement.getKey(), needed);
        }
        return Map.copyOf(deficits);
    }

    /** Adds facility-held input inventory to market availability for production planning and quoting. */
    public static Map<String, MarketStock> includeHeldStock(Map<String, MarketStock> marketStock,
            Map<String, Double> heldStock, ToDoubleBiFunction<String, Double> fallbackPrice) {
        if (heldStock == null || heldStock.isEmpty()) return marketStock;
        return new HeldStockView(marketStock, heldStock, fallbackPrice);
    }

    private static final class HeldStockView extends AbstractMap<String, MarketStock> {
        private final Map<String, MarketStock> marketStock;
        private final Map<String, Double> heldStock;
        private final ToDoubleBiFunction<String, Double> fallbackPrice;

        private HeldStockView(Map<String, MarketStock> marketStock, Map<String, Double> heldStock,
                              ToDoubleBiFunction<String, Double> fallbackPrice) {
            this.marketStock = marketStock;
            this.heldStock = heldStock;
            this.fallbackPrice = fallbackPrice;
        }

        @Override
        public MarketStock get(Object key) {
            if (!(key instanceof String id)) return null;
            MarketStock market = marketStock.get(id);
            Double held = heldStock.get(id);
            if (held == null || !Double.isFinite(held) || held <= 0) return market;
            double available = (market == null ? 0 : Math.max(0, market.availableKg())) + held;
            double price = market == null ? fallbackPrice.applyAsDouble(id, held) : market.pricePerKg();
            return new MarketStock(available, Double.isFinite(price) && price >= 0 ? price : 0);
        }

        @Override
        public Set<Entry<String, MarketStock>> entrySet() {
            var keys = new java.util.LinkedHashSet<>(marketStock.keySet());
            keys.addAll(heldStock.keySet());
            return new AbstractSet<>() {
                @Override
                public Iterator<Entry<String, MarketStock>> iterator() {
                    var ids = keys.iterator();
                    return new Iterator<>() {
                        @Override public boolean hasNext() { return ids.hasNext(); }
                        @Override public Entry<String, MarketStock> next() {
                            String id = ids.next();
                            return Map.entry(id, get(id));
                        }
                    };
                }

                @Override
                public int size() {
                    return keys.size();
                }
            };
        }
    }

    public static InputPlan planMarketInputs(Map<String, Double> needsKgPerBatch, double requestedBatches,
                                             Map<String, MarketStock> stock, Collection<Material> catalog) {
        if (!Double.isFinite(requestedBatches) || requestedBatches < 0)
            throw new IllegalArgumentException("Invalid requested batch count");
        var requirements = needsKgPerBatch.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Double>>comparingInt(entry -> gradeOf(entry.getKey(), catalog))
                        .reversed().thenComparing(Map.Entry::getKey)).toList();
        var fullPurchase = allocate(requirements, requestedBatches, stock, catalog);
        if (fullPurchase != null) return plan(requestedBatches, fullPurchase, stock);
        double affordableBatches = maximumAffordableBatches(requirements, requestedBatches, stock, catalog);
        if (affordableBatches <= requestedBatches * 1e-9) return plan(0, Map.of(), stock);
        var purchase = allocate(requirements, affordableBatches, stock, catalog);
        if (purchase == null) return planFallback(requirements, requestedBatches, stock, catalog);
        return plan(affordableBatches, purchase, stock);
    }

    private static double maximumAffordableBatches(List<Map.Entry<String, Double>> requirements,
                                                   double requestedBatches, Map<String, MarketStock> stock,
                                                   Collection<Material> catalog) {
        double maximum = requestedBatches;
        var familyDemand = new HashMap<String, Map<Integer, Double>>();
        for (var requirement : requirements) {
            double rate = requirement.getValue();
            if (rate <= 0) continue;
            Material material = material(requirement.getKey(), catalog);
            if (material == null || material.gradeFamily() == null) {
                MarketStock exact = stock.get(requirement.getKey());
                maximum = Math.min(maximum, exact == null ? 0 : Math.max(0, exact.availableKg()) / rate);
            } else {
                familyDemand.computeIfAbsent(material.gradeFamily(), ignored -> new HashMap<>())
                        .merge(material.grade(), rate, Double::sum);
            }
        }
        for (var family : familyDemand.entrySet()) {
            var thresholds = family.getValue().keySet().stream().sorted(Comparator.reverseOrder()).toList();
            double cumulativeNeed = 0;
            var supplies = availableByGrade(family.getKey(), stock, catalog);
            for (int threshold : thresholds) {
                cumulativeNeed += family.getValue().get(threshold);
                double eligibleSupply = supplies.entrySet().stream()
                        .filter(supply -> supply.getKey() >= threshold)
                        .mapToDouble(Map.Entry::getValue).sum();
                maximum = Math.min(maximum, eligibleSupply / cumulativeNeed);
            }
        }
        return Math.max(0, maximum);
    }

    private static Map<Integer, Double> availableByGrade(String family, Map<String, MarketStock> stock,
                                                         Collection<Material> catalog) {
        var materials = usesDefaultCatalog(catalog) ? MATERIALS_BY_GRADE_FAMILY.getOrDefault(family, List.of())
                : catalog.stream().filter(material -> family.equals(material.gradeFamily())).toList();
        var available = new HashMap<Integer, Double>();
        for (Material material : materials) {
            MarketStock amount = stock.get(material.id());
            if (amount != null && amount.availableKg() > 0)
                available.merge(material.grade(), amount.availableKg(), Double::sum);
        }
        return available;
    }

    private static Material material(String id, Collection<Material> catalog) {
        return usesDefaultCatalog(catalog) ? MATERIAL_BY_ID.get(id)
                : catalog.stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElse(null);
    }

    private static boolean usesDefaultCatalog(Collection<Material> catalog) {
        return catalog == MATERIALS || catalog.size() == MATERIALS.size();
    }

    private static InputPlan planFallback(List<Map.Entry<String, Double>> requirements, double requestedBatches,
                                          Map<String, MarketStock> stock, Collection<Material> catalog) {
        double low = 0;
        double high = requestedBatches;
        for (int i = 0; i < 48 && low < high; i++) {
            double middle = (low + high) / 2;
            if (allocate(requirements, middle, stock, catalog) != null) low = middle;
            else high = middle;
        }
        var purchase = allocate(requirements, low, stock, catalog);
        return low <= requestedBatches * 1e-9 || purchase == null
                ? plan(0, Map.of(), stock) : plan(low, purchase, stock);
    }

    public static Map<String, Double> marketShortfallsKg(Map<String, Double> needsKgPerBatch,
                                                          double requestedBatches,
                                                          Map<String, MarketStock> stock,
                                                          Collection<Material> catalog) {
        var requirements = needsKgPerBatch.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Double>>comparingInt(
                        entry -> gradeOf(entry.getKey(), catalog)).reversed()
                        .thenComparing(Map.Entry::getKey)).toList();
        var remaining = new HashMap<String, Double>();
        var shortfalls = new HashMap<String, Double>();
        for (var requirement : requirements) {
            double needed = requirement.getValue() * requestedBatches;
            double tolerance = quantityTolerance(needed);
            for (String candidate : qualifyingMaterialIds(requirement.getKey(), catalog)) {
                double available = remaining.computeIfAbsent(candidate, id -> {
                    MarketStock amount = stock.get(id);
                    return amount == null ? 0.0 : Math.max(0.0, amount.availableKg());
                });
                double quantity = Math.min(needed, available);
                remaining.put(candidate, available - quantity);
                needed -= quantity;
                if (needed <= tolerance) break;
            }
            if (needed > tolerance) shortfalls.put(requirement.getKey(), needed);
        }
        return Map.copyOf(shortfalls);
    }

    private static InputPlan plan(double batches, Map<String, Double> purchase,
                                  Map<String, MarketStock> stock) {
        double cost = purchase.entrySet().stream().mapToDouble(entry -> entry.getValue()
                * Math.max(0, stock.get(entry.getKey()).pricePerKg())).sum();
        return new InputPlan(batches, purchase, cost);
    }

    public static List<Material> catalog() {
        return MATERIALS;
    }

    private static List<Material> loadCatalog() {
        try { return List.copyOf(DataModelLoader.loadMaterials()); }
        catch (IOException failure) { throw new UncheckedIOException(failure); }
    }

    public static List<Material> materialCatalog() {
        return MATERIALS;
    }

    public static Map<String, MarketStock> marketStock(CommercialHub hub) {
        return new MarketStockView(hub.activeOrders(), (id, order) ->
                com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(hub, order.pricePerKg()));
    }

    public static Map<String, MarketStock> marketStock(GameState state, IndustrialFacility facility,
                                                       CommercialHub hub) {
        boolean hive = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType());
        return new MarketStockView(hub.activeOrders(), (id, order) ->
                com.spaceconquest.engine.market.MarketTariffPolicy.quote(
                        state, hub, facility.ownerEntityId(), order.pricePerKg(), hive).totalPricePerKg());
    }

    private static Map<String, Double> allocate(List<Map.Entry<String, Double>> requirements, double batches,
                                                Map<String, MarketStock> stock, Collection<Material> catalog) {
        var purchases = new HashMap<String, Double>();
        for (var requirement : requirements) {
            double needed = requirement.getValue() * batches;
            double tolerance = quantityTolerance(needed);
            for (String candidate : qualifyingMaterialIds(requirement.getKey(), catalog)) {
                MarketStock candidateStock = stock.get(candidate);
                double available = candidateStock == null ? 0.0 : Math.max(0.0, candidateStock.availableKg());
                double unallocated = Math.max(0.0, available - purchases.getOrDefault(candidate, 0.0));
                double amount = Math.min(needed, unallocated);
                if (amount > 0) {
                    purchases.merge(candidate, amount, Double::sum);
                    needed -= amount;
                }
                if (needed <= tolerance) break;
            }
            if (needed > tolerance) return null;
        }
        return Map.copyOf(purchases);
    }

    private static int gradeOf(String materialId, Collection<Material> catalog) {
        if (usesDefaultCatalog(catalog)) {
            Material material = MATERIAL_BY_ID.get(materialId);
            return material == null ? 0 : material.grade();
        }
        return catalog.stream().filter(material -> material.id().equals(materialId))
                .mapToInt(Material::grade).findFirst().orElse(0);
    }

    private static Map<String, Material> indexMaterials(List<Material> catalog) {
        var byId = new HashMap<String, Material>();
        catalog.forEach(material -> byId.put(material.id(), material));
        return Map.copyOf(byId);
    }

    private static Map<String, List<String>> indexQualifyingMaterials(List<Material> catalog) {
        var byFamily = new HashMap<String, List<Material>>();
        catalog.stream().filter(material -> material.gradeFamily() != null).forEach(material ->
                byFamily.computeIfAbsent(material.gradeFamily(), ignored -> new java.util.ArrayList<>()).add(material));
        var qualifying = new HashMap<String, List<String>>();
        for (Material required : catalog) {
            if (required.gradeFamily() == null) {
                qualifying.put(required.id(), List.of(required.id()));
                continue;
            }
            qualifying.put(required.id(), byFamily.get(required.gradeFamily()).stream()
                    .filter(candidate -> candidate.grade() >= required.grade())
                    .sorted(Comparator.comparingInt(Material::grade).thenComparing(Material::id))
                    .map(Material::id).toList());
        }
        return Map.copyOf(qualifying);
    }

    private static Map<String, List<Material>> indexGradeFamilies(List<Material> catalog) {
        var families = new HashMap<String, List<Material>>();
        catalog.stream().filter(material -> material.gradeFamily() != null)
                .forEach(material -> families.computeIfAbsent(material.gradeFamily(), ignored -> new java.util.ArrayList<>())
                        .add(material));
        var result = new HashMap<String, List<Material>>();
        families.forEach((family, materials) -> result.put(family, List.copyOf(materials)));
        return Map.copyOf(result);
    }

    private static double quantityTolerance(double requiredKg) {
        return Math.ulp(Math.abs(requiredKg)) * 8;
    }
}

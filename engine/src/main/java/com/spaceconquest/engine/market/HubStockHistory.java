package com.spaceconquest.engine.market;

import com.spaceconquest.engine.MarketOrder;
import java.util.*;

/** Tick-owned gross stock movements. Missing observations are never treated as measured zero demand. */
public record HubStockHistory(List<Day> days) {
    public static final int WINDOW_DAYS = 30;
    private static final int MAX_FLOW_LAYERS = 64;
    // Keep the incomplete current day in addition to the completed rolling window.
    public record Flow(double withdrawnKg, double deliveredKg, boolean stockout) {
        public Flow {
            withdrawnKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(withdrawnKg);
            deliveredKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(deliveredKg);
        }
    }
    public record Day(long turn, Map<String, Flow> materials) {
        public Day { materials = materials instanceof FlowMap ? materials : Map.copyOf(materials); }
    }
    private static final class FlowMap extends AbstractMap<String, Flow> {
        private final Map<String, Flow> base;
        private final Map<String, Flow> changes;
        private final Set<String> keys;
        private final int depth;
        private volatile Map<String, Flow> flattened;

        private FlowMap(Map<String, Flow> base, Map<String, Flow> changes, int depth) {
            this.base = base;
            this.changes = Map.copyOf(changes);
            Set<String> baseKeys = base instanceof FlowMap previous ? previous.keys : base.keySet();
            if (baseKeys.containsAll(this.changes.keySet())) keys = baseKeys;
            else {
                var combined = new HashSet<>(baseKeys);
                combined.addAll(this.changes.keySet());
                keys = Set.copyOf(combined);
            }
            this.depth = depth;
        }

        private Map<String, Flow> flattened() {
            Map<String, Flow> cached = flattened;
            if (cached != null) return cached;
            var layers = new ArrayList<FlowMap>();
            Map<String, Flow> cursor = this;
            while (cursor instanceof FlowMap overlay) {
                cached = overlay.flattened;
                if (cached != null) break;
                layers.add(overlay);
                cursor = overlay.base;
            }
            var merged = new HashMap<>(cached == null ? cursor : cached);
            for (int i = layers.size() - 1; i >= 0; i--) merged.putAll(layers.get(i).changes);
            cached = Collections.unmodifiableMap(merged);
            flattened = cached;
            return cached;
        }

        @Override public Flow get(Object key) {
            Map<String, Flow> compacted = flattened;
            if (compacted != null) return compacted.get(key);
            return changes.containsKey(key) ? changes.get(key) : base.get(key);
        }

        @Override public boolean containsKey(Object key) {
            return keys.contains(key);
        }

        @Override public Set<String> keySet() { return keys; }

        @Override public Set<Entry<String, Flow>> entrySet() {
            return flattened().entrySet();
        }
        @Override public int size() { return keys.size(); }
    }
    public record Average(int observedDays, int stockoutDays, double withdrawnKg, double deliveredKg) {
        public double dailyWithdrawalKg() { return observedDays == 0 ? 0 : withdrawnKg / observedDays; }
        public double dailyDeliveryKg() { return observedDays == 0 ? 0 : deliveredKg / observedDays; }
    }
    public HubStockHistory {
        days = days == null ? List.of() : List.copyOf(days);
    }
    public static HubStockHistory empty() { return new HubStockHistory(List.of()); }
    public long currentTurn() { return days.isEmpty() ? 0 : days.getLast().turn(); }

    public HubStockHistory observe(long turn, Map<String, MarketOrder> orders) {
        if (!days.isEmpty()) {
            Day latest = days.getLast();
            if (latest.turn() == turn && latest.materials().keySet().containsAll(orders.keySet())) return this;
        }
        return change(turn, orders, orders);
    }

    public HubStockHistory change(long turn, Map<String, MarketOrder> before, Map<String, MarketOrder> after) {
        var update = prepareUpdate(turn);
        Map<String, Flow> base = update.current() == null ? Map.of() : update.current().materials();
        var changes = new HashMap<String, Flow>();
        for (var entry : before.entrySet()) {
            String material = entry.getKey();
            recordChange(changes, base, material, stock(entry.getValue()), stock(after.get(material)), update.current() == null);
        }
        for (var entry : after.entrySet()) {
            if (!before.containsKey(entry.getKey()))
                recordChange(changes, base, entry.getKey(), 0.0, stock(entry.getValue()), true);
        }
        return finishUpdate(turn, update, changes);
    }

    public HubStockHistory changeMaterial(long turn, String material, MarketOrder before, MarketOrder after) {
        var update = prepareUpdate(turn);
        Map<String, Flow> base = update.current() == null ? Map.of() : update.current().materials();
        var changes = new HashMap<String, Flow>();
        recordChange(changes, base, material, stock(before), stock(after), update.current() == null);
        return finishUpdate(turn, update, changes);
    }

    private Update prepareUpdate(long turn) {
        var retained = new ArrayList<Day>(Math.min(days.size() + 1, WINDOW_DAYS + 1));
        long firstTurn = turn - WINDOW_DAYS;
        Day current = days.isEmpty() || days.getLast().turn() != turn ? null : days.getLast();
        for (var day : days) {
            if (day.turn() >= firstTurn && day.turn() <= turn && day.turn() != turn) retained.add(day);
        }
        return new Update(retained, current);
    }

    private HubStockHistory finishUpdate(long turn, Update update, Map<String, Flow> changes) {
        if (update.current() != null && changes.isEmpty() && update.retained().size() == days.size() - 1) return this;
        Map<String, Flow> base = update.current() == null ? Map.of() : update.current().materials();
        Map<String, Flow> flows = update.current() == null ? Map.copyOf(changes) : layered(base, changes);
        update.retained().add(new Day(turn, flows));
        return new HubStockHistory(update.retained());
    }

    private record Update(ArrayList<Day> retained, Day current) {}

    private static void recordChange(Map<String, Flow> changes, Map<String, Flow> base,
                                     String material, double previous, double next, boolean observeUnchanged) {
        if (!observeUnchanged && base.containsKey(material) && previous == next) return;
        var old = changes.getOrDefault(material, base.getOrDefault(material, new Flow(0, 0, false)));
        // A newly stocked material is not a stockout; record only an observed empty closing balance.
        changes.put(material, new Flow(old.withdrawnKg() + Math.max(0, previous - next),
                old.deliveredKg() + Math.max(0, next - previous),
                old.stockout() || next <= 1e-6));
    }

    private static Map<String, Flow> layered(Map<String, Flow> base, Map<String, Flow> changes) {
        if (changes.isEmpty()) return base;
        if (base instanceof FlowMap previous && previous.depth >= MAX_FLOW_LAYERS)
            return new FlowMap(previous.flattened(), changes, 1);
        int depth = base instanceof FlowMap previous ? previous.depth + 1 : 1;
        return new FlowMap(base, changes, depth);
    }

    /** Only completed observed days within the last 30 calendar days contribute to the denominator. */
    public Average average(String material, long currentTurn) {
        int observed = 0, empty = 0;
        double withdrawn = 0, delivered = 0;
        for (var day : days) {
            if (day.turn() < currentTurn - WINDOW_DAYS || day.turn() >= currentTurn) continue;
            var flow = day.materials().get(material);
            if (flow == null) continue;
            observed++;
            if (flow.stockout()) empty++;
            withdrawn += flow.withdrawnKg();
            delivered += flow.deliveredKg();
        }
        return new Average(observed, empty, withdrawn, delivered);
    }

    private static double stock(MarketOrder order) {
        return order == null || !Double.isFinite(order.supplyKg()) ? 0 : Math.max(0, order.supplyKg());
    }
}

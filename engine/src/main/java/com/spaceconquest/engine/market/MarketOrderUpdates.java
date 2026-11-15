package com.spaceconquest.engine.market;

import com.spaceconquest.engine.MarketOrder;

import java.util.AbstractMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Lazily copies a hub order map only when a market refresh changes an order. */
final class MarketOrderUpdates extends AbstractMap<String, MarketOrder> {
    private final Map<String, MarketOrder> original;
    private Map<String, MarketOrder> changed;

    MarketOrderUpdates(Map<String, MarketOrder> original) {
        this.original = original;
    }

    @Override
    public MarketOrder get(Object key) {
        return (changed == null ? original : changed).get(key);
    }

    @Override
    public MarketOrder put(String key, MarketOrder value) {
        MarketOrder previous = get(key);
        if (java.util.Objects.equals(previous, value)) return previous;
        if (changed == null) changed = new HashMap<>(original);
        return changed.put(key, value);
    }

    @Override
    public boolean containsKey(Object key) {
        return (changed == null ? original : changed).containsKey(key);
    }

    @Override
    public Set<Entry<String, MarketOrder>> entrySet() {
        return (changed == null ? original : changed).entrySet();
    }

    @Override
    public int size() {
        return (changed == null ? original : changed).size();
    }

    Map<String, MarketOrder> immutableOrders() {
        return changed == null ? original : Map.copyOf(changed);
    }

    boolean changed() {
        return changed != null;
    }
}

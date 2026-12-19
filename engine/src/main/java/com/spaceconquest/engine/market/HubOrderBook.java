package com.spaceconquest.engine.market;

import com.spaceconquest.engine.MarketOrder;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Immutable single-order overlays used for frequent hub stock transactions. */
public final class HubOrderBook extends AbstractMap<String, MarketOrder> {
    private static final int MAX_DEPTH = 16;
    private final Map<String, MarketOrder> base;
    private final String changedId;
    private final MarketOrder changedOrder;
    private final boolean present;
    private final Set<String> keys;
    private final int depth;
    private volatile Map<String, MarketOrder> flattened;

    private HubOrderBook(Map<String, MarketOrder> base, String changedId, MarketOrder changedOrder) {
        this.base = base;
        this.changedId = changedId;
        this.changedOrder = changedOrder;
        present = changedOrder != null;
        Set<String> baseKeys = base instanceof HubOrderBook previous ? previous.keys : base.keySet();
        boolean alreadyPresent = baseKeys.contains(changedId);
        if (alreadyPresent == present) keys = baseKeys;
        else {
            var combined = new java.util.HashSet<>(baseKeys);
            if (present) combined.add(changedId); else combined.remove(changedId);
            keys = Set.copyOf(combined);
        }
        depth = base instanceof HubOrderBook previous ? previous.depth + 1 : 1;
    }

    public static Map<String, MarketOrder> withOrder(Map<String, MarketOrder> current,
                                                       String id, MarketOrder order) {
        if (current == null || id == null || id.isBlank()) throw new IllegalArgumentException("Order update needs a material ID");
        Map<String, MarketOrder> base = current;
        if (base instanceof HubOrderBook previous && previous.depth >= MAX_DEPTH) base = previous.flattened();
        return new HubOrderBook(base, id, order);
    }

    private Map<String, MarketOrder> flattened() {
        Map<String, MarketOrder> result = flattened;
        if (result != null) return result;
        var layers = new ArrayList<HubOrderBook>();
        Map<String, MarketOrder> cursor = this;
        while (cursor instanceof HubOrderBook overlay) {
            result = overlay.flattened;
            if (result != null) break;
            layers.add(overlay);
            cursor = overlay.base;
        }
        var copy = new HashMap<>(result == null ? cursor : result);
        for (int i = layers.size() - 1; i >= 0; i--) {
            HubOrderBook layer = layers.get(i);
            if (layer.present) copy.put(layer.changedId, layer.changedOrder);
            else copy.remove(layer.changedId);
        }
        result = Collections.unmodifiableMap(copy);
        flattened = result;
        return result;
    }

    @Override public MarketOrder get(Object key) {
        Map<String, MarketOrder> compacted = flattened;
        if (compacted != null) return compacted.get(key);
        return changedId.equals(key) ? (present ? changedOrder : null) : base.get(key);
    }

    @Override public boolean containsKey(Object key) {
        return keys.contains(key);
    }

    @Override public Set<String> keySet() {
        return keys;
    }

    @Override public Set<Entry<String, MarketOrder>> entrySet() {
        return flattened().entrySet();
    }

    @Override public int size() {
        return keys.size();
    }
}

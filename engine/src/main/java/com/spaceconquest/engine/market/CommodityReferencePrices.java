package com.spaceconquest.engine.market;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.util.Map;

/** Optional data-defined commodity price references, independent of application execution. */
final class CommodityReferencePrices {
    private CommodityReferencePrices() {}
    private static final Map<String, Double> PRICES = load();
    static Double find(String material) { return PRICES.get(material); }
    private static Map<String, Double> load() {
        try (var input = CommodityReferencePrices.class.getResourceAsStream("/commodity_reference_prices.json")) {
            if (input == null) throw new IOException("Missing commodity reference prices");
            Map<String, Double> prices = new ObjectMapper().readValue(input, new TypeReference<>() {});
            if (prices.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0))
                throw new IllegalArgumentException("Invalid commodity reference price");
            return Map.copyOf(prices);
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
    }
}

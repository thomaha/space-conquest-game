package com.spaceconquest.engine.market;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Data-defined baseline prices before local supply-and-demand adjustments. */
final class CommodityReferencePrices {
    private static final Configuration CONFIG = load();

    private CommodityReferencePrices() {}

    static double forMaterial(String materialId) {
        if (materialId == null) return CONFIG.defaultPricePerKg();
        Double configured = CONFIG.pricesPerKg().get(materialId);
        if (configured != null) return configured;
        return materialId.endsWith("_ore") ? CONFIG.defaultOrePricePerKg() : CONFIG.defaultPricePerKg();
    }

    private static Configuration load() {
        try (var input = CommodityReferencePrices.class.getResourceAsStream("/commodity_reference_prices.json")) {
            if (input == null) throw new IOException("Missing commodity reference prices");
            Configuration config = new ObjectMapper().readValue(input, Configuration.class);
            if (!validPrice(config.defaultPricePerKg()) || !validPrice(config.defaultOrePricePerKg())
                    || config.pricesPerKg().values().stream().anyMatch(value -> !validPrice(value)))
                throw new IllegalArgumentException("Invalid commodity reference price");
            Set<String> materialIds = com.spaceconquest.engine.DataModelLoader.loadMaterials().stream()
                    .map(com.spaceconquest.engine.Material::id).collect(Collectors.toSet());
            if (!materialIds.containsAll(config.pricesPerKg().keySet()))
                throw new IllegalArgumentException("Commodity reference prices contain an unknown material ID");
            return config;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static boolean validPrice(double value) {
        return Double.isFinite(value) && value >= 0;
    }

    private record Configuration(double defaultPricePerKg, double defaultOrePricePerKg,
                                 Map<String, Double> pricesPerKg) {
        private Configuration {
            pricesPerKg = Map.copyOf(pricesPerKg);
        }
    }
}

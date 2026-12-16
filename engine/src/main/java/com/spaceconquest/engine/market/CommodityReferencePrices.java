package com.spaceconquest.engine.market;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/** Data-defined baseline prices before local supply-and-demand adjustments. */
final class CommodityReferencePrices {
    private static final Configuration CONFIG = load();
    private static final Map<String, Double> SCRAP_MAXIMUMS = new ConcurrentHashMap<>();

    private CommodityReferencePrices() {}

    static double forMaterial(String materialId) {
        if (materialId == null) return CONFIG.defaultPricePerKg();
        Double configured = CONFIG.pricesPerKg().get(materialId);
        if (configured != null) return configured;
        return materialId.endsWith("_ore") ? CONFIG.defaultOrePricePerKg() : CONFIG.defaultPricePerKg();
    }

    static double maximumMarketPricePerKg(String materialId) {
        if (materialId == null) return Double.POSITIVE_INFINITY;
        Double configured = CONFIG.maximumMarketPricesPerKg().get(materialId);
        if (!materialId.endsWith("_scrap"))
            return configured == null ? Double.POSITIVE_INFINITY : configured;
        double recoverableValue = SCRAP_MAXIMUMS.computeIfAbsent(materialId,
                CommodityReferencePrices::recoverableScrapValuePerKg);
        return configured == null ? recoverableValue : Math.min(configured, recoverableValue);
    }

    private static double recoverableScrapValuePerKg(String materialId) {
        double recoverableValue = com.spaceconquest.engine.market.OrePricing.value(materialId,
                com.spaceconquest.engine.industry.OreAssay.standard(materialId), null);
        return Double.isFinite(recoverableValue) && recoverableValue > 0
                ? recoverableValue : forMaterial(materialId);
    }

    private static Configuration load() {
        try (var input = CommodityReferencePrices.class.getResourceAsStream("/commodity_reference_prices.json")) {
            if (input == null) throw new IOException("Missing commodity reference prices");
            Configuration config = new ObjectMapper().readValue(input, Configuration.class);
            if (!validPrice(config.defaultPricePerKg()) || !validPrice(config.defaultOrePricePerKg())
                    || config.pricesPerKg().values().stream().anyMatch(value -> !validPrice(value))
                    || config.maximumMarketPricesPerKg().values().stream().anyMatch(value -> !validPrice(value)))
                throw new IllegalArgumentException("Invalid commodity reference price");
            Set<String> materialIds = com.spaceconquest.engine.DataModelLoader.loadMaterials().stream()
                    .map(com.spaceconquest.engine.Material::id).collect(Collectors.toSet());
            if (!materialIds.containsAll(config.pricesPerKg().keySet())
                    || !materialIds.containsAll(config.maximumMarketPricesPerKg().keySet()))
                throw new IllegalArgumentException("Commodity pricing contains an unknown material ID");
            return config;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static boolean validPrice(double value) {
        return Double.isFinite(value) && value >= 0;
    }

    private record Configuration(double defaultPricePerKg, double defaultOrePricePerKg,
                                 Map<String, Double> pricesPerKg,
                                 Map<String, Double> maximumMarketPricesPerKg) {
        private Configuration {
            pricesPerKg = Map.copyOf(pricesPerKg);
            maximumMarketPricesPerKg = maximumMarketPricesPerKg == null
                    ? Map.of() : Map.copyOf(maximumMarketPricesPerKg);
        }
    }
}

package com.spaceconquest.engine.market;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Configured response of market demand forecasts to the currently posted buyer price. */
public record MarketDemandPriceResponsePolicy(double defaultElasticity,
                                              double minimumDemandMultiplier,
                                              double maximumDemandMultiplier,
                                              Map<String, Double> elasticityByResourceId) {
    private static final MarketDemandPriceResponsePolicy CURRENT = load();

    public MarketDemandPriceResponsePolicy {
        elasticityByResourceId = Map.copyOf(elasticityByResourceId);
        if (!validElasticity(defaultElasticity) || !Double.isFinite(minimumDemandMultiplier)
                || minimumDemandMultiplier <= 0 || minimumDemandMultiplier > 1
                || !Double.isFinite(maximumDemandMultiplier) || maximumDemandMultiplier < 1
                || elasticityByResourceId.values().stream().anyMatch(value -> !validElasticity(value)))
            throw new IllegalArgumentException("Invalid market demand price response policy");
    }

    public static MarketDemandPriceResponsePolicy current() { return CURRENT; }

    public double adjustedDemand(String resourceId, double requestedKg, CommercialHub hub) {
        if (!Double.isFinite(requestedKg) || requestedKg <= 0) return 0;
        double elasticity = elasticityByResourceId.getOrDefault(resourceId, defaultElasticity);
        if (elasticity == 0) return requestedKg;
        double referencePrice = MarketProcessor.basePricePerKg(resourceId);
        var order = hub == null ? null : hub.activeOrders().get(resourceId);
        double postedPrice = order == null ? referencePrice : order.pricePerKg();
        double buyerPrice = MarketHubPricing.buyerPrice(hub, postedPrice);
        if (!Double.isFinite(referencePrice) || referencePrice <= 0
                || !Double.isFinite(buyerPrice) || buyerPrice <= 0) return requestedKg;
        double multiplier = Math.pow(referencePrice / buyerPrice, elasticity);
        return requestedKg * Math.clamp(multiplier, minimumDemandMultiplier, maximumDemandMultiplier);
    }

    private static boolean validElasticity(double value) {
        return Double.isFinite(value) && value >= 0;
    }

    private static MarketDemandPriceResponsePolicy load() {
        try (var input = MarketDemandPriceResponsePolicy.class
                .getResourceAsStream("/market_demand_price_response.json")) {
            if (input == null) throw new IOException("Missing market demand price response policy");
            var policy = new ObjectMapper().readValue(input, MarketDemandPriceResponsePolicy.class);
            Set<String> materials = DataModelLoader.loadMaterials().stream()
                    .map(material -> material.id()).collect(Collectors.toSet());
            if (!materials.containsAll(policy.elasticityByResourceId().keySet()))
                throw new IllegalArgumentException("Market price response references an unknown material");
            return policy;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}

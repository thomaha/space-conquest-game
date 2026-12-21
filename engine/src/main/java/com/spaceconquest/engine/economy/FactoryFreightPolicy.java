package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.GridSupplyPricing;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import java.util.HashMap;
import java.util.Map;

/** Allocates private planetary goods-transport cost across facility input purchases. */
public final class FactoryFreightPolicy {
    private static final double MAX_FREIGHT_PER_INPUT_CREDIT = 0.25;
    private FactoryFreightPolicy() {}

    /** Returns credits of private freight per credit of facility input purchases, by body. */
    public static Map<String, Double> ratesByBody(GameState state) {
        var facilities = new HashMap<String, IndustrialFacility>();
        state.industrialFacilities().forEach(facility -> facilities.put(facility.id(), facility));
        var inputCosts = new HashMap<String, Double>();
        for (IndustryAccount account : state.industryAccounts()) {
            var facility = facilities.get(account.facilityId());
            if (facility == null || facility.tier() <= 0
                    || IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) continue;
            inputCosts.merge(facility.planetId(), Math.max(0, account.inputCostsCredits()), Double::sum);
        }
        return ratesByBody(state, inputCosts);
    }

    public static Map<String, Double> ratesByBody(GameState state, Map<String, Double> inputCostsByBody) {
        var surfaceBodies = PlanetaryTransportPolicy.planetarySurfaceBodyIds(state.solarSystems());
        var electricityPrices = GridSupplyPricing.postedTariffs(state);
        var rates = new HashMap<String, Double>();
        inputCostsByBody.forEach((bodyId, inputCost) -> {
            if (inputCost <= 0 || !surfaceBodies.contains(bodyId)) return;
            double transportPerResident = PlanetaryTransportPolicy.dailyTransportCostPerResident(
                    PlanetaryTransportPolicy.GOODS, bodyId, state.commercialHubs(),
                    PlanetaryTransportPolicy.biofuelShare(state, bodyId),
                    electricityPrices.getOrDefault(bodyId, 0.0));
            double freight = PlanetaryTransportPolicy.bodyPopulation(state, bodyId) * transportPerResident
                    * PlanetaryTransportPolicy.privateTransportShare(state, bodyId);
            // A temporary production pause must not allocate a whole planet's freight bill to near-zero purchases.
            rates.put(bodyId, Math.clamp(freight / inputCost, 0, MAX_FREIGHT_PER_INPUT_CREDIT));
        });
        return Map.copyOf(rates);
    }
}

package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import com.spaceconquest.engine.ship.*;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Factory engineering values use captured bills at reference prices; carrier valuations retain current local input prices. */
public final class BusinessAssets {
    private BusinessAssets() {}
    public static double facilityValue(GameState state, IndustrialFacility facility) {
        var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
        return FacilitySupplyPricing.capital(state, hub, facility);
    }
    public static boolean carrier(GameState state, ShipInstance ship) {
        var design = FleetSupplySimulation.design(state, ship);
        return ShipCapabilities.cargo(design);
    }
    public static double shipValue(GameState state, Fleet fleet, ShipInstance ship) {
        var design = FleetSupplySimulation.design(state, ship);
        if (design == null) return 0;
        var hub = state.commercialHubs().stream().filter(h -> FleetPositioning.atHub(state, fleet, h)).findFirst().orElse(null);
        return ShipConstructionRequirements.estimate(design).materialsKg().entrySet().stream().mapToDouble(e -> e.getValue()
                * (hub != null && hub.activeOrders().containsKey(e.getKey()) ? hub.activeOrders().get(e.getKey()).pricePerKg()
                : MarketProcessor.basePricePerKg(e.getKey()))).sum();
    }
    public static double ownerValue(GameState state, String owner) {
        return ownerValues(state, Set.of(owner)).getOrDefault(owner, 0.0);
    }

    public static Map<String, Double> ownerValues(GameState state, Collection<String> requestedOwners) {
        Set<String> owners = Set.copyOf(requestedOwners);
        var values = new HashMap<String, Double>();
        owners.forEach(owner -> values.put(owner, 0.0));
        for (var facility : state.industrialFacilities()) {
            String owner = facility.ownerEntityId();
            if (!owners.contains(owner) || IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) continue;
            values.merge(owner, facilityValue(state, facility), Double::sum);
        }
        for (var fleet : state.fleets()) {
            String owner = fleet.ownerEntityId();
            if (!owners.contains(owner)) continue;
            for (var ship : fleet.ships()) if (carrier(state, ship))
                values.merge(owner, shipValue(state, fleet, ship), Double::sum);
        }
        return Map.copyOf(values);
    }
}

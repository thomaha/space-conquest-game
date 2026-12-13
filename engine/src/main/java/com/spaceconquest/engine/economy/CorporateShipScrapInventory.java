package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.HullTechnology;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRetirementSalvage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Estimates material recoverable by dismantling corporate ships at their current site. */
public final class CorporateShipScrapInventory {
    private CorporateShipScrapInventory() {}

    public static List<CorporateMarketInventory.Holding> holdings(GameState state, String corporationId) {
        Map<String, com.spaceconquest.engine.ship.ShipDesign> designs = new HashMap<>();
        state.shipDesigns().forEach(design -> designs.put(design.id(), design));
        Map<String, CommercialHub> hubs = new HashMap<>();
        state.commercialHubs().forEach(hub -> hubs.put(hub.entityId(), hub));
        List<CorporateMarketInventory.Holding> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Fleet fleet : state.fleets()) for (ShipInstance ship : fleet.ships()) {
            if (corporationId.equals(ship.ownerEntityId()) && seen.add(ship.id()))
                add(result, state, ship, designs, fleet.location(), fleet.hasInterstellarOrder()
                        || fleet.isInWarp(), hubs);
        }
        for (IndependentShip independent : state.independentShips()) {
            ShipInstance ship = independent.ship();
            if (!corporationId.equals(ship.ownerEntityId()) || !seen.add(ship.id())) continue;
            var navigation = independent.navigation();
            add(result, state, ship, designs, independent.location(), navigation.targetSystemId() != null
                    && !navigation.targetSystemId().isBlank() || navigation.inWarp(), hubs);
        }
        return List.copyOf(result);
    }

    public static List<CorporateMarketInventory.Holding> independentCargoHoldings(GameState state,
            String corporationId) {
        Map<String, CommercialHub> hubs = new HashMap<>();
        state.commercialHubs().forEach(hub -> hubs.put(hub.entityId(), hub));
        List<CorporateMarketInventory.Holding> result = new ArrayList<>();
        for (IndependentShip independent : state.independentShips()) {
            if (!corporationId.equals(independent.ownerEntityId())) continue;
            ShipInstance ship = independent.ship();
            var navigation = independent.navigation();
            boolean travelling = navigation.inWarp() || navigation.targetSystemId() != null
                    && !navigation.targetSystemId().isBlank();
            String hubId = localHub(independent.location(), travelling, hubs);
            ship.storedCargoKg().forEach((materialId, massKg) -> result.add(
                    new CorporateMarketInventory.Holding("ship-cargo:" + ship.id(), hubId,
                            materialId, massKg)));
        }
        return List.copyOf(result);
    }

    private static void add(List<CorporateMarketInventory.Holding> result, GameState state, ShipInstance ship,
            Map<String, com.spaceconquest.engine.ship.ShipDesign> designs, FleetLocation location,
            boolean interstellarTransit, Map<String, CommercialHub> hubs) {
        var design = designs.get(ship.designId());
        if (design == null || design.assembly() == null || design.hullFrame() == null) return;
        Map<String, Double> recovered = recoverable(state, ship, design);
        if (recovered.isEmpty()) return;
        recovered.forEach((materialId, massKg) -> result.add(new CorporateMarketInventory.Holding(
                "ship-scrap:" + ship.id(), localHub(location, interstellarTransit, hubs), materialId, massKg)));
    }

    private static Map<String, Double> recoverable(GameState state, ShipInstance ship,
            com.spaceconquest.engine.ship.ShipDesign design) {
        var rules = HullTechnology.retirementTechnology(design.hullFrame());
        var receipt = state.shipyardLedger().materialReceipts().get(ship.id());
        Map<String, Double> recovered = new HashMap<>(ShipRetirementSalvage.materials(design, ship, rules, receipt));
        ship.storedCargoKg().forEach((id, amount) -> subtract(recovered, id, amount));
        recovered.values().removeIf(amount -> amount <= 1e-9);
        return Map.copyOf(recovered);
    }

    private static void subtract(Map<String, Double> stock, String materialId, double amount) {
        double remaining = stock.getOrDefault(materialId, 0.0) - amount;
        if (remaining <= 1e-9) stock.remove(materialId);
        else stock.put(materialId, remaining);
    }

    private static String localHub(FleetLocation location, boolean interstellarTransit,
            Map<String, CommercialHub> hubs) {
        if (interstellarTransit || location.inTransit()) return "";
        var site = location.current();
        if (site.kind() != FleetLocation.Kind.DOCKED && site.kind() != FleetLocation.Kind.SURFACE) return "";
        CommercialHub hub = hubs.get(site.entityId());
        return hub == null ? "" : hub.entityId();
    }
}

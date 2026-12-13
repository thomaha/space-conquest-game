package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class FleetRepairStatusTest {
    private GameState world(double fundedRepairPoints, boolean outage) {
        var modules = List.of(ShipRepairModuleCatalog.WORKSHOP, CombatModuleCatalog.GUN, ShipComponentCatalog.FISSION_REACTOR_ID);
        var profile = ShipPowerProfile.capture(modules.stream().map(ShipComponentCatalog::module).toList());
        var design = new ShipDesign("design", "Design", "owner", ShipRole.COMBAT_SHIP, "steel", modules, "steel", 0,
                1000, 1000, 1000, 100, 10, 0, 1000, false, false, ShipManufacturingProfile.baseline(), profile);
        var recipe = ShipModuleDamage.damageableModule(design, CombatModuleCatalog.GUN).materialCostsKg();
        var cargo = new HashMap<String, Double>();
        recipe.forEach((material, kg) -> cargo.put(material, kg * fundedRepairPoints / ShipModuleDamage.DURABILITY));
        var ship = new ShipInstance("ship", design.id(), "owner", 1000, 0, 100, cargo)
                .withModuleDamage(new ShipModuleDamage(Map.of(1, 20.0)))
                .withPowerState(new ShipPowerState(Map.of("refined_uranium", 1.0), "rp1", "uranium", 0, false, 1, 1, 0, 0, 0, outage ? 1 : 0, 0));
        var fleet = new Fleet("fleet", "Fleet", "owner", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ship));
        return GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet)).build();
    }

    @Test void explainsActualMaterialLimitedWorkWithoutSpendingStoresOrChangingTheSnapshot() {
        var initial = world(5, false); var fleet = initial.fleets().getFirst(); var ship = fleet.ships().getFirst();
        var status = FleetRepairStatus.inspect(initial, fleet);
        assertEquals(20, status.providers().getFirst().availablePoints());
        assertEquals(5, status.fundedOnboardPoints());
        var recipe = ShipModuleDamage.damageableModule(initial.shipDesigns().getFirst(), CombatModuleCatalog.GUN).materialCostsKg();
        var shortages = new HashMap<String, Double>();
        recipe.forEach((material, kg) -> shortages.put(material, kg * 15 / ShipModuleDamage.DURABILITY));
        assertEquals(shortages, status.providers().getFirst().firstRecipeShortages());
        assertEquals(1, status.ships().getFirst().mounts().getFirst().index());
        assertEquals(20, status.ships().getFirst().mounts().getFirst().damagePoints());
        assertSame(ship, initial.fleets().getFirst().ships().getFirst());
        assertEquals(recipe.entrySet().stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
                entry -> entry.getValue() * 5 / ShipModuleDamage.DURABILITY)), ship.storedCargoKg());
        assertEquals(20, ship.moduleDamage().damageByMount().get(1));
        assertEquals(status, FleetRepairStatus.inspect(initial, fleet));
        String material = recipe.keySet().iterator().next();
        assertThrows(UnsupportedOperationException.class, () -> status.providers().getFirst().firstRecipeShortages().put(material, 0.0));
        assertNull(status.base());
    }

    @Test void explainsPowerBlockersAndTheMissionRetainedForReturn() {
        var initial = world(100, true); var fleet = initial.fleets().getFirst();
        var guard = new FleetGuardOrder(FleetGuardOrder.TargetType.BODY, "earth", "sol", FleetLocation.Site.orbit("earth", 500));
        var saved = new FleetProtectionAssignment(guard, "", fleet.id(), guard.site(), FleetProtectionAssignment.Stage.REPAIRING, "");
        fleet = fleet.withInterceptOrder(new FleetInterceptOrder("owner", "old-target", "sol", saved));
        initial = initial.withFleets(List.of(fleet)); var status = FleetRepairStatus.inspect(initial, fleet);
        assertEquals(0, status.providers().getFirst().availablePoints());
        assertEquals(0, status.fundedOnboardPoints());
        assertTrue(status.providers().getFirst().blockers().contains("Recorded power shortfall"));
        assertEquals("Guard earth", status.savedMission());
        assertEquals(saved, initial.fleets().getFirst().interceptOrder().protection());
    }

    @Test void tradeCarrierRepairsFromOwnerStockBeforeFreightLoadsAndProtectsLoadedFreight() {
        var initial = world(100, false);
        var route = new com.spaceconquest.engine.logistics.TradeRoute("route", "Route", "owner", "source", "target",
                "steel", 20, 0, 100, List.of("ship"), 0, true);
        var loading = initial.withTradeRoutes(List.of(route));
        var ship = loading.fleets().getFirst().ships().getFirst();
        assertEquals(20, ShipRepairProcessor.capacity(loading, loading.fleets().getFirst(), ship));
        var repaired = ShipRepairProcessor.repair(loading, loading.fleets().getFirst());
        assertTrue(repaired.ships().getFirst().moduleDamage().damageByMount().getOrDefault(1, 0.0) < 20);

        var committedRoute = route.withLoadedCargo(1, 1);
        var carrying = initial.withTradeRoutes(List.of(committedRoute));
        var carrier = carrying.fleets().getFirst();
        assertEquals(0, ShipRepairProcessor.capacity(carrying, carrier, carrier.ships().getFirst()));
        assertTrue(FleetRepairStatus.inspect(carrying, carrier).providers().getFirst().blockers()
                .contains("Repair cargo protected for trade delivery"));
    }
}

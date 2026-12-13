package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.combat.ShipCombatStats;
import com.spaceconquest.engine.logistics.TradeRoute;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ShipRepairProcessorTest {
    @TempDir Path directory;
    private ShipDesign design(String id, String... hardware) {
        var modules = new ArrayList<>(List.of(hardware)); modules.add(ShipComponentCatalog.FISSION_REACTOR_ID);
        var profile = ShipPowerProfile.capture(modules.stream().map(ShipComponentCatalog::module).toList());
        return new ShipDesign(id, id, "owner", ShipRole.COMBAT_SHIP, "steel", modules, "steel", 0,
                1000, 10000, 1000, 500, 1, 0, 1000, false, false, ShipManufacturingProfile.baseline(), profile);
    }
    private ShipInstance ship(String id, ShipDesign design, double hull, Map<String, Double> cargo, Map<Integer, Double> damage) {
        return new ShipInstance(id, design.id(), "owner", hull, 0, 100, cargo)
                .withPowerState(new ShipPowerState(Map.of("refined_uranium", 1.0), "rp1", "uranium", 0, true, 1, 1, 0, 0, 0, 0, 0))
                .withModuleDamage(new ShipModuleDamage(damage));
    }
    private Fleet fleet(String id, ShipInstance... ships) {
        return new Fleet(id, id, "owner", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ships));
    }
    private GameState state(List<ShipDesign> designs, Fleet... fleets) {
        return GameState.builder().shipDesigns(designs).fleets(List.of(fleets)).build();
    }
    private Map<String, Double> moduleStock(String moduleId, double repairPoints) {
        var module = ShipModuleDamage.damageableModule(moduleId);
        var stock = new HashMap<String, Double>();
        module.materialCostsKg().forEach((id, kg) -> stock.put(id, kg * repairPoints / ShipModuleDamage.DURABILITY));
        return stock;
    }
    @SafeVarargs private final Map<String, Double> combine(Map<String, Double>... stocks) {
        var result = new HashMap<String, Double>();
        for (var stock : stocks) stock.forEach((id, kg) -> result.merge(id, kg, Double::sum));
        return result;
    }
    private GameState day(GameState state) { return state.withFleets(ShipPowerProcessor.advanceDay(state)).withTurn(state.turn() + 1); }
    private ShipInstance find(GameState state, String id) {
        return state.fleets().stream().flatMap(fleet -> fleet.ships().stream()).filter(ship -> ship.id().equals(id)).findFirst().orElseThrow();
    }

    @Test void atmosphericReturnAppliesApplicationDefinedWearOnlyWhenEnteringAnAtmosphere() {
        var driveDesign = design("returning", "mod_methalox_rocket");
        var ship = ship("returning", driveDesign, 1000, Map.of(), Map.of());
        var orbiting = fleet("returning-fleet", ship).withLocation(FleetLocation.at(FleetLocation.Site.orbit("world")));
        var landed = orbiting.withLocation(FleetLocation.at(FleetLocation.Site.surface("world")));
        var planet = new Planet("world", "World", "", 1, 1, 1, 0, 1, "terrestrial", "nitrogen_oxygen",
                true, 1, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "yellow", List.of(planet), List.of());
        var before = state(List.of(driveDesign), orbiting).withSolarSystems(List.of(system));
        var after = state(List.of(driveDesign), landed).withSolarSystems(List.of(system));

        var returned = ShipAtmosphericReentryWearProcessor.apply(before, after);
        assertEquals(1.0, find(returned, "returning").moduleDamage().damageByMount().get(0));
        assertEquals(ship.moduleDamage(), find(ShipAtmosphericReentryWearProcessor.apply(after,
                state(List.of(driveDesign), landed).withSolarSystems(List.of(system))), "returning").moduleDamage());
        var airless = new Planet("world", "World", "", 1, 1, 1, 0, 1, "terrestrial", "vacuum",
                false, 0, List.of(), List.of(), List.of());
        var airlessSystem = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "yellow", List.of(airless), List.of());
        var vacuumResult = ShipAtmosphericReentryWearProcessor.apply(
                before.withSolarSystems(List.of(airlessSystem)), after.withSolarSystems(List.of(airlessSystem)));
        assertEquals(ship.moduleDamage(), find(vacuumResult, "returning").moduleDamage());
    }

    @Test void propulsionWearAppliesOnlyDuringPoweredMovement() {
        var driveDesign = design("powered", "mod_methalox_rocket");
        var ship = ship("powered", driveDesign, 1000, Map.of(), Map.of());
        var deepSpace = FleetLocation.at(FleetLocation.Site.deepSpace());
        var beforeFleet = new Fleet("powered-fleet", "Powered", "owner", "sol", "alpha", 0, 0,
                0, false, "PASSIVE", List.of(ship), deepSpace, Fleet.MODE_WARP, 4, 0, 0, 0);
        var afterFleet = new Fleet("powered-fleet", "Powered", "owner", "sol", "alpha", 0, 0,
                0.25, true, "PASSIVE", List.of(ship), deepSpace, Fleet.MODE_WARP, 4, 0, 0, 1);
        var before = state(List.of(driveDesign), beforeFleet);
        var after = state(List.of(driveDesign), afterFleet);

        var moving = ShipPropulsionWearProcessor.apply(before, after);
        assertEquals(ShipModuleDamage.DURABILITY * 0.00001 * 24,
                find(moving, "powered").moduleDamage().damageByMount().get(0), 1e-9);
        assertEquals(ship.moduleDamage(), find(ShipPropulsionWearProcessor.apply(before, before),
                "powered").moduleDamage(), "Stationary ships do not accumulate engine duty wear");
    }

    @Test void repairsSelfThenFleetUsingOneSharedCapacityAndActualHostMaterialsAndPower() {
        var hostDesign = design("host", ShipRepairModuleCatalog.WORKSHOP, CombatModuleCatalog.GUN);
        var targetDesign = design("target", CombatModuleCatalog.GUN);
        var stock = combine(moduleStock(CombatModuleCatalog.GUN, 10), Map.of("steel", 10.0));
        var host = ship("host", hostDesign, 990, stock, Map.of(1, 5.0));
        var target = ship("target", targetDesign, 1000, Map.of(), Map.of(0, 30.0));
        var initial = state(List.of(hostDesign, targetDesign), fleet("fleet", target, host));
        var after = day(initial); var repairedHost = find(after, "host"); var repairedTarget = find(after, "target");
        assertEquals(1000, repairedHost.currentHullHealth()); assertEquals(ShipModuleDamage.empty(), repairedHost.moduleDamage());
        assertEquals(25, repairedTarget.moduleDamage().damageByMount().get(0));
        assertTrue(repairedHost.storedCargoKg().isEmpty());
        assertEquals(1 - 24 * 23.9 / 6_000_000,
                repairedHost.generatorFuelMassKg(), 1e-12);
        assertEquals(target.currentFuelKg(), repairedTarget.currentFuelKg());
        assertTrue(ShipCombatStats.of(targetDesign, repairedTarget).firepower() > ShipCombatStats.of(targetDesign, target).firepower());
        assertEquals(990, host.currentHullHealth()); assertEquals(stock, host.storedCargoKg());
    }

    @Test void limitingIngredientsBoundShieldRepairsAndNoShieldChargeIsCreated() {
        var hostDesign = design("host", ShipRepairModuleCatalog.WORKSHOP); var targetDesign = design("target", CombatModuleCatalog.SHIELD);
        var shieldStock = moduleStock(CombatModuleCatalog.SHIELD, 1.0);
        String limiting = shieldStock.keySet().iterator().next();
        shieldStock.put(limiting, shieldStock.get(limiting) * 0.5);
        var host = ship("host", hostDesign, 1000, shieldStock, Map.of());
        var target = ship("target", targetDesign, 1000, Map.of(), Map.of(0, 20.0));
        var initial = state(List.of(hostDesign, targetDesign), fleet("fleet", host, target));
        var after = initial.withFleets(ShipRepairProcessor.advanceDay(initial, initial.fleets()));
        assertEquals(19.5, find(after, "target").moduleDamage().damageByMount().get(0));
        assertEquals(0, find(after, "target").currentShieldHealth());
        assertFalse(find(after, "host").storedCargoKg().containsKey(limiting));
        assertEquals(find(after, "target").moduleDamage(), find(day(after), "target").moduleDamage());
        var powered = day(initial); var poweredTarget = find(powered, "target");
        assertEquals(160, poweredTarget.currentShieldHealth()); // Recharge precedes the one-point emitter repair.
        assertEquals(19.5, poweredTarget.moduleDamage().damageByMount().get(0));
        assertEquals(1 - (26 * 24 + 160 * ShipShieldRecharge.KWH_PER_POINT) / 6_000_000,
                poweredTarget.generatorFuelMassKg(), 1e-12);
    }

    @Test void workshopConditionLimitsCapacityAndDisabledWorkshopsCannotRepairThemselves() {
        var design = design("host", ShipRepairModuleCatalog.WORKSHOP);
        var materials = moduleStock(ShipRepairModuleCatalog.WORKSHOP, 10.0);
        var damaged = ship("host", design, 1000, materials, Map.of(0, 50.0));
        var after = day(state(List.of(design), fleet("fleet", damaged)));
        assertEquals(40, find(after, "host").moduleDamage().damageByMount().get(0));
        assertTrue(find(after, "host").storedCargoKg().isEmpty());
        var disabled = damaged.withModuleDamage(new ShipModuleDamage(Map.of(0, 100.0)));
        var blocked = day(state(List.of(design), fleet("fleet", disabled)));
        assertEquals(disabled.moduleDamage(), find(blocked, "host").moduleDamage());
        assertEquals(materials, find(blocked, "host").storedCargoKg());
        assertTrue(ShipModuleDamage.empty().hit(design, 100, null).damageByMount().containsKey(0));
    }

    @Test void twoWorkshopsStackButRestoringADisabledHostDoesNotAddWorkInTheSameTick() {
        var twin = design("twin", ShipRepairModuleCatalog.WORKSHOP, ShipRepairModuleCatalog.WORKSHOP);
        var targetDesign = design("target", CombatModuleCatalog.GUN);
        var host = ship("host", twin, 1000, moduleStock(CombatModuleCatalog.GUN, 40), Map.of());
        var target = ship("target", targetDesign, 1000, Map.of(), Map.of(0, 80.0));
        var after = day(state(List.of(twin, targetDesign), fleet("fleet", host, target)));
        assertEquals(40, find(after, "target").moduleDamage().damageByMount().get(0));
        var single = design("single", ShipRepairModuleCatalog.WORKSHOP);
        var active = ship("active", single, 1000, moduleStock(ShipRepairModuleCatalog.WORKSHOP, 20), Map.of());
        var disabled = ship("disabled", single, 1000, Map.of(), Map.of(0, 100.0));
        after = day(state(List.of(single, targetDesign), fleet("fleet", active, disabled, target)));
        assertEquals(80, find(after, "disabled").moduleDamage().damageByMount().get(0));
        assertEquals(target.moduleDamage(), find(after, "target").moduleDamage());
    }

    @Test void missingPowerMaterialsHardwareAndCommittedFreightPreventUnfundedRepairs() {
        var hostDesign = design("host", ShipRepairModuleCatalog.WORKSHOP); var targetDesign = design("target", CombatModuleCatalog.GUN);
        var host = ship("host", hostDesign, 1000, moduleStock(CombatModuleCatalog.GUN, 20), Map.of());
        var target = ship("target", targetDesign, 1000, Map.of(), Map.of(0, 20.0));
        for (var blockedHost : List.of(host.withPowerState(ShipPowerState.empty()),
                ship("host", hostDesign, 1000, Map.of(), Map.of()), ship("host", targetDesign, 1000, Map.of("steel", 100.0), Map.of()))) {
            var after = day(state(List.of(hostDesign, targetDesign), fleet("fleet", blockedHost, target)));
            assertEquals(target.moduleDamage(), find(after, "target").moduleDamage());
            assertEquals(target.storedCargoKg(), find(after, "target").storedCargoKg());
        }
        var route = new TradeRoute("route", "Route", "owner", "a", "b", "steel", 100, 0, 100,
                List.of("host"), 0, true).withLoadedCargo(1, 1);
        host = ship("host", hostDesign, 1000, moduleStock(CombatModuleCatalog.GUN, 20), Map.of());
        var initial = state(List.of(hostDesign, targetDesign), fleet("fleet", host, target)).withTradeRoutes(List.of(route));
        var after = day(initial);
        assertEquals(host.storedCargoKg(), find(after, "host").storedCargoKg());
        assertEquals(target.moduleDamage(), find(after, "target").moduleDamage());
    }

    @Test void repairsStayWithinOwnedFleetAndDoNotReviveDestroyedShips() {
        var hostDesign = design("host", ShipRepairModuleCatalog.WORKSHOP); var targetDesign = design("target", CombatModuleCatalog.GUN);
        var host = ship("host", hostDesign, 1000, Map.of(), Map.of());
        var outside = ship("outside", targetDesign, 900, Map.of(), Map.of(0, 20.0));
        var dead = ship("dead", targetDesign, 0, Map.of(), Map.of(0, 20.0));
        var foreign = new ShipInstance("foreign", targetDesign.id(), "foreign", 900, 0, 100, Map.of())
                .withModuleDamage(new ShipModuleDamage(Map.of(0, 20.0)));
        var after = day(state(List.of(hostDesign, targetDesign), fleet("fleet", host, dead, foreign), fleet("outside", outside)));
        for (var original : List.of(outside, dead, foreign)) {
            assertEquals(original.currentHullHealth(), find(after, original.id()).currentHullHealth());
            assertEquals(original.moduleDamage(), find(after, original.id()).moduleDamage());
        }
        assertEquals(host.storedCargoKg(), find(after, "host").storedCargoKg());
    }

    @Test void partialRepairAndMaterialsSurviveSaveReloadAndContinueIdentically() throws Exception {
        var hostDesign = design("host", ShipRepairModuleCatalog.WORKSHOP); var targetDesign = design("target", CombatModuleCatalog.GUN);
        var stock = moduleStock(CombatModuleCatalog.GUN, 30);
        var host = ship("host", hostDesign, 1000, stock, Map.of());
        var target = ship("target", targetDesign, 1000, Map.of(), Map.of(0, 30.0));
        var partial = day(state(List.of(hostDesign, targetDesign), fleet("fleet", host, target)));
        assertEquals(10, find(partial, "target").moduleDamage().damageByMount().get(0));
        var manager = new SaveGameManager(directory); var file = directory.resolve("repair.scsave").toFile();
        manager.save(file, partial, 1, "2027-01-01T08:00:00");
        var restored = manager.load(file).toGameState(partial.turn(), "RUNNING");
        assertEquals(partial.fleets(), restored.fleets()); assertEquals(day(partial).fleets(), day(restored).fleets());
        var finished = day(restored); assertEquals(ShipModuleDamage.empty(), find(finished, "target").moduleDamage());
        assertTrue(find(finished, "host").storedCargoKg().isEmpty());
    }
}

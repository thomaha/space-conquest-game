package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.ship.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Empty manufactured hardware must never stand in for an actual antimatter inventory. */
class AntimatterFuelBoundaryTest {
    private static final String EMPTY = "antimatter_containment_cell";
    private static final String FUEL = "contained_antimatter";
    @TempDir Path directory;

    @Test void fuelHasNoInventedNaturalOrIndustrialSource() throws Exception {
        var materials = DataModelLoader.loadMaterials();
        var fuel = materials.stream().filter(m -> m.id().equals(FUEL)).findFirst().orElseThrow();
        assertFalse(fuel.foundInNature());
        assertEquals(Map.of("AntiH", 100.0), fuel.composition());
        assertEquals(FUEL, PowerPlantCatalog.find("antimatter_power_app").fuelMaterialId());
        assertEquals(Map.of(FUEL, 2.0), PropulsionCatalog.drive("mod_antimatter_drive").propellantMaterials(2));
        assertEquals(List.of("antimatter_production_app"), IndustryRecipeCatalog.all().stream()
                .filter(r -> r.outputsKg().containsKey(FUEL)).map(IndustryRecipeCatalog.Recipe::applicationId).toList());
        assertEquals(Set.of(EMPTY), IndustryRecipeCatalog.find("synthesis_antimatter_cells").outputsKg().keySet());
    }

    @Test void manufacturedEmptyCellsCannotPowerAGeneratorOrRefuelAShipAcrossReload() throws Exception {
        var recipe = IndustryRecipeCatalog.find("synthesis_antimatter_cells");
        var work = recipe.work();
        var factory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", recipe.applicationId(), "owner",
                IndustrialFacility.PUBLIC_STATE, recipe.minTier(), recipe.workersPerBatch(),
                work.equipment().operatorProfession(), false, 0));
        var orders = new HashMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg * 100, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        orders.put(EMPTY, new MarketOrder(EMPTY, 0, 1e6, 1, 0));
        var before = state(orders).toBuilder().industrialFacilities(List.of(factory))
                .facilityMarketHubIds(Map.of("factory", "hub", "plant", "hub"))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e9))).build();
        var produced = new IndustryMarketProcessor().process(before, Map.of("factory", recipe.workersPerBatch()), Map.of(),
                Map.of("factory", recipe.workersPerBatch()),
                Map.of("factory", new ProductionWork.EnergyBudget(work.energyKwhPerBatch() * 100, 0)));
        double cells = produced.hubs().getFirst().activeOrders().get(EMPTY).supplyKg();
        assertTrue(cells > 0, "The actual factory must manufacture and sell physical empty cells");
        assertFalse(produced.hubs().getFirst().activeOrders().containsKey(FUEL));
        var after = reload(before.toBuilder().commercialHubs(produced.hubs()).marketAccounts(produced.marketAccounts())
                .industrialFacilities(List.of(plant())).industryAccounts(List.of(fundedPlant())).build());
        assertEquals(cells, stock(after, EMPTY));
        assertSame(after, ShipFueling.refuel(after, "ship", "earth", 1));
        var generation = generate(after);
        assertEquals(0, generation.generationKw().get("earth"));
        assertEquals(0, generation.accounts().getFirst().inputCostsCredits());
        assertEquals(cells, generation.hubs().getFirst().activeOrders().get(EMPTY).supplyKg());
    }

    @Test void generatorBuysOnlyFiniteChargedFuelAndStopsAfterItIsGone() throws Exception {
        var before = reload(state(Map.of(EMPTY, order(EMPTY, 100), FUEL, order(FUEL, 0.5))));
        var result = generate(before);
        var plant = PowerPlantCatalog.find("antimatter_power_app");
        assertEquals(plant.kwPerTier() * 0.5 / plant.fuelKgPerTierDay(), result.generationKw().get("earth"), 1e-6);
        assertEquals(100, result.hubs().getFirst().activeOrders().get(EMPTY).supplyKg());
        assertEquals(0, result.hubs().getFirst().activeOrders().get(FUEL).supplyKg());
        double fuelCost = .5 * com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(
                before.commercialHubs().getFirst(), 10);
        assertEquals(fuelCost, result.accounts().getFirst().inputCostsCredits());
        assertEquals(fuelCost, result.marketAccounts().getFirst().unsettledSalesCredits());
        assertEquals(1e6 - fuelCost, result.industryAccounts().getFirst().operatingCashCredits());
        var exhausted = reload(before.toBuilder().commercialHubs(result.hubs()).marketAccounts(result.marketAccounts())
                .industryAccounts(result.industryAccounts()).build());
        assertEquals(0, generate(exhausted).generationKw().get("earth"));
    }

    @Test void shipPaysForActualChargedFuelAndRetainsSeparateHardwareThroughReload() throws Exception {
        var before = reload(state(Map.of(EMPTY, order(EMPTY, 100), FUEL, order(FUEL, 3))));
        var after = ShipFueling.refuel(before, "ship", "earth", 2);
        assertNotSame(before, after);
        assertEquals(2, after.fleets().getFirst().ships().getFirst().currentFuelKg());
        assertEquals(1, stock(after, FUEL));
        assertEquals(100, stock(after, EMPTY));
        double fuelCost = 2 * com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(
                before.commercialHubs().getFirst(), 10);
        assertEquals(1e6 - fuelCost, after.empires().getFirst().treasuryCredits());
        assertEquals(fuelCost, after.marketAccounts().getFirst().unsettledSalesCredits());
        var restored = reload(after);
        assertEquals(after.fleets(), restored.fleets());
        assertEquals(after.commercialHubs(), restored.commercialHubs());
        assertSame(restored, ShipFueling.refuel(restored, "ship", "earth", 2), "Empty hardware cannot cover a fuel shortfall");
        var last = ShipFueling.refuel(restored, "ship", "earth", 1);
        assertEquals(3, last.fleets().getFirst().ships().getFirst().currentFuelKg());
        assertEquals(0, stock(last, FUEL));
        assertEquals(100, stock(last, EMPTY));
        assertSame(last, ShipFueling.refuel(last, "ship", "earth", 1));
    }

    @Test void chargedFuelWithoutFundsCannotRunEitherConsumer() throws Exception {
        var before = state(Map.of(EMPTY, order(EMPTY, 100), FUEL, order(FUEL, 100)));
        var original = before.empires().getFirst();
        var owner = new Empire(original.id(), original.name(), original.raceId(), original.societyStructure(), 0, 0,
                original.controlledSystemIds(), original.ministries(), original.systemGovernorAssignments(),
                original.unlockedTechIds(), original.activeShipDesignIds());
        var unfunded = before.toBuilder().empires(List.of(owner))
                .industryAccounts(List.of(IndustryAccount.empty("plant"))).build();
        assertEquals(0, generate(unfunded).generationKw().get("earth"));
        assertSame(unfunded, ShipFueling.refuel(unfunded, "ship", "earth", 1));
        assertEquals(100, stock(unfunded, FUEL));
    }

    private GameState state(Map<String, MarketOrder> orders) throws Exception {
        var knowledge = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { knowledge.add(t.id()); t.applications().forEach(a -> knowledge.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0,
                List.of("sol"), List.of(), Map.of(), knowledge, List.of());
        var design = new ShipDesign("design", "Antimatter ship", "owner", ShipRole.CARGO_TRANSPORT, "steel",
                List.of("mod_antimatter_drive", PropulsionCatalog.FUEL_TANK_MODULE_ID), "steel", 0,
                1000, 100, 100, 0, 100, 0, 1500000, false, false);
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0, Map.of(EMPTY, 5.0));
        var fleet = new Fleet("fleet", "Fleet", "owner", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.surface("earth")));
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).industrialFacilities(List.of(plant()))
                .industryAccounts(List.of(fundedPlant())).commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e9, stored, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).facilityMarketHubIds(Map.of("plant", "hub")).build();
    }

    private IndustrialFacility plant() {
        return com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("plant", "earth", "antimatter_power_app", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0));
    }

    private IndustryAccount fundedPlant() { return IndustryAccount.empty("plant").withOperatingCash(1e6); }
    private MarketOrder order(String id, double kg) { return new MarketOrder(id, kg, 0, 10, 0); }
    private double stock(GameState state, String id) { return state.commercialHubs().getFirst().activeOrders().get(id).supplyKg(); }
    private PowerGenerationProcessor.Result generate(GameState state) {
        return new PowerGenerationProcessor().process(state, Map.of("plant", 100), Map.of(), false);
    }
    private GameState reload(GameState state) throws Exception {
        var manager = new SaveGameManager(directory);
        var path = manager.save("antimatter", state, 1, GameClock.START_TIME.toString());
        return manager.load(path.toFile()).toGameState(state.turn(), state.status());
    }
}

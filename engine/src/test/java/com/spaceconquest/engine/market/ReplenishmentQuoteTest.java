package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReplenishmentQuoteTest {
    @Test void aThirtyDayReplenishmentRunDividesItsBillByTheWholeOfferedQuantity() throws Exception {
        var state = world("hydrogen_fluoride_production"); var hub = state.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        orders.put("hydrogen_fluoride", new MarketOrder("hydrogen_fluoride", 0, 1000, 10, 0));
        hub = hub.withInventory(0, hub.currentStoredWeightKg(), orders); state = state.withCommercialHubs(List.of(hub));
        var factory = state.industrialFacilities().getFirst();
        var offer = FacilitySupplyPricing.offers(state, hub, .02).stream().filter(o -> o.materialId().equals("hydrogen_fluoride")).findFirst().orElseThrow();
        assertEquals(30000, offer.quantityKg(), 1e-6);
        var recipe = IndustryRecipeCatalog.find(factory.applicationId()); double batches = 30000 / recipe.outputsKg().get("hydrogen_fluoride");
        int crew = 285;
        double cost = recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum() * batches
                + crew * Profession.getBaseWageForProfession("industrial_worker") + 80 + recipe.work().energyKwhPerBatch() * batches * .02;
        assertEquals(cost, offer.operatingCosts(), 1e-5);
        double required = SupplyPricingPolicy.current().costCoveringReceipts(cost, offer.capitalReserve(), 0);
        assertEquals(required, offer.quantityKg() * offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE, 1e-5);
        assertTrue(offer.retailPricePerKg() < required / 1000, "The run must not charge its entire bill again for every daily-demand slice");
    }

    @Test void aFundedOxygenOrderActivatesElectrolysisWhenHydrogenStockIsAlreadyFull() throws Exception {
        var state = world("water_electrolysis"); var factory = state.industrialFacilities().getFirst(); var hub = state.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        orders.put("hydrogen_gas", new MarketOrder("hydrogen_gas", 30, 1, 2, 0));
        orders.put("oxygen_gas", new MarketOrder("oxygen_gas", 0, 1000, 2, 0));
        hub = hub.withInventory(0, hub.currentStoredWeightKg() + 30, orders); state = state.withCommercialHubs(List.of(hub));
        assertEquals(0, FactoryStaffing.forAvailableWork(state, factory, 6100).allocatedWorkers());
        var offer = FacilitySupplyPricing.offers(state, hub, .02, Map.of(factory.id(), 6100.0), factory.id(), "oxygen_gas")
                .stream().filter(o -> o.materialId().equals("oxygen_gas")).findFirst().orElseThrow();
        assertEquals(890, offer.quantityKg(), 1e-7);
        double bid = offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE;
        var funded = SupplyProcurement.accept(state, "oxygen", factory.id(), hub.id(), "oxygen_gas", 890, bid, state.turn());
        assertNotSame(state, funded);
        assertEquals(state.marketAccounts().getFirst().unsettledSalesCredits(), funded.marketAccounts().getFirst().unsettledSalesCredits() + 890 * bid, 1e-6);
        assertEquals(10, FactoryStaffing.forAvailableWork(funded, factory, 6100).allocatedWorkers());
        var result = new IndustryMarketProcessor().process(funded, Map.of(factory.id(), 10), Map.of(), Map.of(factory.id(), 10),
                Map.of(factory.id(), new ProductionWork.EnergyBudget(6100, 6100, .02)));
        var account = result.industryAccounts().getFirst();
        assertEquals(890, account.soldKg().get("oxygen_gas"), 1e-7);
        assertEquals(110, account.unsoldStockKg().get("hydrogen_gas"), 1e-7);
        assertEquals(1000, account.inputCostsCredits(), 1e-7);
        assertEquals(122, account.powerCostsCredits(), 1e-7);
        assertEquals(SupplyContract.FULFILLED, result.businessLedger().contracts().getFirst().status());
    }

    private GameState world(String app) throws Exception {
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var factory = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, ProductionWork.initialEquipment(app).referenceOperators(), "industrial_worker", false, 0));
        var orders = new TreeMap<String, MarketOrder>();
        IndustryRecipeCatalog.find(app).inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        double stock = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        return GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems()).industrialFacilities(List.of(factory))
                .industryAccounts(List.of(IndustryAccount.empty(factory.id()).withOperatingCash(1e9)))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e12, stock, 10, orders)
                        .withTransactionProfitMarginRate(0)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e9)))
                .powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 1e12, 1e12, false))).build();
    }
}

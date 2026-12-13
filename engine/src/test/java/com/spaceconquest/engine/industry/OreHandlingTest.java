package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.*;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.ship.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OreHandlingTest {
    @Test void removingAllButAnUnrepresentablySmallAssayedRemainderDropsThatRemainder() {
        var inventory = new OreInventory(List.of(new OreLot("copper_ore", "tiny", 1e-323,
                OreAssay.standard("copper_ore"))));

        assertTrue(inventory.remove("copper_ore", 0.9, 1.0).lots().isEmpty());
    }

    @Test void splitMixPricingAndSaveRetainValuableContent() throws Exception {
        var rich = assay(25);
        var inventory = new OreInventory(List.of(new OreLot("copper_ore", "offworld", 1000, rich)));
        var taken = inventory.take("copper_ore", 250, 4000);
        var remaining = inventory.remove("copper_ore", 250, 4000);
        assertEquals(280, inventory.elementsKg("copper_ore", 4000).get("Cu"), 1e-9);
        assertEquals(17.5, taken.elementsKg("copper_ore", 250).get("Cu"), 1e-9);
        assertEquals(262.5, remaining.elementsKg("copper_ore", 3750).get("Cu"), 1e-9);
        var hub = hub(Map.of("copper_ore", new MarketOrder("copper_ore", 1000, 1000, 2, 0, inventory),
                "refined_copper", new MarketOrder("refined_copper", 0, 1000, 10, 0)));
        assertEquals(25, OrePricing.gradeFactor("copper_ore", rich, hub), 1e-9);
        var priced = new MarketProcessor().updateHub(hub);
        double baseOrePrice = MarketProcessor.basePricePerKg("copper_ore");
        assertEquals(SupplyPricingPolicy.current().adjustMarketPrice(2,
                        new MarketProcessor().calculateSpotPrice(baseOrePrice * 25, 1000, 1000)),
                priced.activeOrders().get("copper_ore").pricePerKg(), 1e-9);
        double lowGradeBid = OrePricing.bidPrice(priced, "copper_ore", assay(1));
        assertTrue(lowGradeBid > 0 && lowGradeBid < priced.activeOrders().get("copper_ore").pricePerKg());
        var uraniumRich = new OreAssay(Map.of("U", 90.0, "O", 10.0));
        assertTrue(OrePricing.gradeFactor("uranium_ore", uraniumRich, hub)
                > OrePricing.gradeFactor("uranium_ore", OreAssay.standard("uranium_ore"), hub));
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0, Map.of("copper_ore", 4000.0))
                .withOreInventory(inventory).withPowerState(null).withModuleDamage(ShipModuleDamage.empty());
        var account = new IndustryAccount("mine", Map.of("copper_ore", 4000.0), Map.of(), Map.of(), 0, 0, 0, 0, 0, 0)
                .withOreInventory(inventory).withOperatingCash(100).withPaidWorkers(1000);
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        assertEquals(ship, mapper.readValue(mapper.writeValueAsBytes(ship), ShipInstance.class));
        assertEquals(account, mapper.readValue(mapper.writeValueAsBytes(account), IndustryAccount.class));
        assertEquals(priced, mapper.readValue(mapper.writeValueAsBytes(priced), CommercialHub.class));
        assertThrows(IllegalArgumentException.class, () -> inventory.aligned(Map.of("copper_ore", 100.0)));
    }

    @Test void everyCopperStageConservesAllElementsForDifferentOreGrades() {
        for (double grade : List.of(.5, 1.0, 5.0, 25.0)) {
            String input = "copper_ore";
            double initial = IndustryRecipeCatalog.find("copper_flotation").inputsKg().get(input);
            double available = initial;
            var inventory = new OreInventory(List.of(new OreLot(input, "deposit", available, assay(grade))));
            for (String app : List.of("copper_flotation", "copper_smelting", "copper_refining")) {
                var recipe = IndustryRecipeCatalog.find(app);
                var feed = recipe.assayProcess().feedstock();
                var hub = hub(Map.of(feed, new MarketOrder(feed, available, 0, 2, 0, inventory)));
                var plan = AssayProcess.plan(recipe, hub);
                double batches = available / recipe.inputsKg().get(feed);
                var consumed = new TreeMap<String, Double>();
                for (var source : recipe.inputSources()) {
                    var amounts = source.materialId().equals(feed) ? inventory.assay(feed, available).elementsKg(source.kgPerBatch())
                            : OreAssay.standard(source.materialId()).elementsKg(source.kgPerBatch());
                    amounts.forEach((e, kg) -> consumed.merge(e, kg, Double::sum));
                }
                var made = new TreeMap<String, Double>();
                for (var lot : plan.outputsPerBatch().lots()) lot.assay().elementsKg(lot.massKg())
                        .forEach((e, kg) -> made.merge(e, kg, Double::sum));
                var elements = new HashSet<>(consumed.keySet()); elements.addAll(made.keySet());
                elements.forEach(e -> assertEquals(consumed.getOrDefault(e, 0.0), made.getOrDefault(e, 0.0), 1e-4, app + "/" + grade + "/" + e));
                input = app.equals("copper_flotation") ? "copper_concentrate" : app.equals("copper_smelting") ? "blister_copper" : "refined_copper";
                String selected = input;
                var next = plan.outputsPerBatch().lots().stream().filter(l -> l.materialId().equals(selected)).findFirst().orElseThrow().scale(batches);
                inventory = new OreInventory(List.of(next)); available = next.massKg();
            }
            double expectedCopper = initial * grade / 100;
            for (String app : List.of("copper_flotation", "copper_smelting", "copper_refining")) {
                var process = IndustryRecipeCatalog.find(app).assayProcess();
                String product = app.equals("copper_flotation") ? "copper_concentrate"
                        : app.equals("copper_smelting") ? "blister_copper" : "refined_copper";
                expectedCopper *= process.outputFractions().get(product).get("Cu");
            }
            assertEquals(expectedCopper, available, 1e-5);
            assertEquals(1, inventory.assay("refined_copper", available).fraction("Cu"), 1e-10);
        }
    }

    @Test void paidIndustrialMiningAndFlotationUseActualAssaysAndRetainUnsoldStock() throws Exception {
        var mining = facility("mine", "copper_ore_mining");
        var flotation = facility("float", "copper_flotation");
        double ore = IndustryRecipeCatalog.find("copper_ore_mining").outputsKg().get("copper_ore");
        var orders = new TreeMap<String, MarketOrder>();
        orders.put("purified_water", new MarketOrder("purified_water", 3500000, 0, 1, 0));
        for (String id : List.of("copper_ore", "copper_concentrate", "copper_wet_tailings", "copper_process_water"))
            orders.put(id, new MarketOrder(id, 0, 1e12, 2, 0));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e14, 0, List.of("sol"), List.of(), Map.of(),
                List.of("industrial_production", "electricity", "copper_ore_mining", "copper_flotation"), List.of());
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(mining, flotation)).commercialHubs(List.of(hub(orders)))
                .geologicalDeposits(List.of(new GeologicalDeposit("offworld", "earth", "copper_ore", ore, ore, 1, true, "owner", assay(25))))
                .industryAccounts(List.of(IndustryAccount.empty("mine").withOperatingCash(1e12), IndustryAccount.empty("float").withOperatingCash(1e12)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e12))).build();
        var workers = Map.of("mine", Math.toIntExact(mining.productionEquipment().referenceCrew()), "float", 1000);
        var budgets = Map.of("mine", new ProductionWork.EnergyBudget(120000, 0), "float", new ProductionWork.EnergyBudget(250000, 0));
        var result = new IndustryMarketProcessor().process(state, workers, Map.of(), workers, budgets);
        double minedOre = ore - result.deposits().getFirst().remainingVolumeKg();
        assertTrue(minedOre > 0);
        var market = result.hubs().getFirst();
        var concentrate = market.activeOrders().get("copper_concentrate");
        var flotationRecipe = IndustryRecipeCatalog.find("copper_flotation");
        var reference = flotationRecipe.assayProcess().outputs(flotationRecipe, OreAssay.standard("copper_ore"));
        double referenceCopperPerBatch = reference.get("copper_concentrate").get("Cu");
        double actualCopper = concentrate.oreInventory().elementsKg("copper_concentrate", concentrate.supplyKg()).get("Cu");
        assertTrue(actualCopper > referenceCopperPerBatch * (minedOre / flotationRecipe.inputsKg().get("copper_ore")) * 20,
                "25% ore should yield much more concentrate copper than the 1% reference assay");
        var dry = state.toBuilder().marketAccounts(List.of(new MarketAccount("hub", 0))).industrialFacilities(List.of(mining)).build();
        var retained = new IndustryMarketProcessor().process(dry, workers, Map.of(), workers, budgets);
        var marketStock = retained.hubs().getFirst().activeOrders().get("copper_ore");
        assertEquals(minedOre, marketStock.supplyKg(), 1e-6);
        assertEquals(.25, marketStock.oreInventory().assay("copper_ore", minedOre).fraction("Cu"), 1e-10);
    }

    private IndustrialFacility facility(String id, String app) {
        return ScenarioFactoryAssets.commission(new IndustrialFacility(id, "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, app.equals("copper_ore_mining")
                        ? (int) ProductionWork.initialEquipment(app).referenceCrew() : 1000,
                app.equals("copper_ore_mining") ? "miner" : "industrial_worker", false, 0));
    }
    private CommercialHub hub(Map<String, MarketOrder> orders) {
        return new CommercialHub("hub", "earth", 0, 1e14, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders);
    }
    private OreAssay assay(double copper) {
        var percentages = new TreeMap<String, Double>(Map.of("Cu", copper));
        OreAssay.standard("copper_ore").massPercent().forEach((e, p) -> { if (!e.equals("Cu")) percentages.put(e, p * (100 - copper) / 99); });
        return new OreAssay(percentages);
    }
}

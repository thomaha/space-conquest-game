package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ManganeseSlagRecyclingTest {
    @Test void usedManganeseSteelScrapReturnsToItsAlloyGrade() throws Exception {
        var remelted = execute("manganese_steel_remelting");
        assertEquals(98000, remelted.producedKg().get("manganese_alloy_steel"), 1e-4);
    }

    @Test void ferromanganeseSlagIsAConservedCoproductAndRecyclingFeed() throws Exception {
        var refined = execute("manganese_refining");
        assertEquals(36000, refined.producedKg().get("refined_manganese"), 1e-4);
        assertEquals(64000, refined.producedKg().get("manganese_refining_tailings"), 1e-4);
        var smelting = IndustryRecipeCatalog.find("ferromanganese_smelting");
        assertEquals(27777.77777777778, smelting.outputsKg().get("ferromanganese_slag"), 1e-4);
        assertTrue(smelting.refineryProcess().products().contains("ferromanganese_slag"));
        var smelted = execute("ferromanganese_smelting");
        assertEquals(27777.77777777778, smelted.producedKg().get("ferromanganese_slag"), 1e-4);
        var recovery = execute("manganese_slag_recovery");
        assertEquals(27000, recovery.producedKg().get("refined_manganese"), 1e-4);
        assertEquals(73000, recovery.producedKg().get("ferromanganese_slag_leach_residue"), 1e-4);
    }

    @Test void assayedOreGradeSetsManganeseRecoveryAndItsActualTailingsAssay() throws Exception {
        var ore = DataModelLoader.loadMaterials().stream().filter(material -> material.id().equals("manganese_ore"))
                .findFirst().orElseThrow();
        var highGrade = executeResult("manganese_refining", ore.depositAssays().get(2));
        var ferruginous = executeResult("manganese_refining", ore.depositAssays().get(3));
        for (var assay : List.of(ore.depositAssays().get(2), ore.depositAssays().get(3))) {
            var result = assay == ore.depositAssays().get(2) ? highGrade : ferruginous;
            var account = result.industryAccounts().getFirst();
            double recoveredMn = assay.fraction("Mn") * 100000 * .9;
            double tailingsKg = 100000 - recoveredMn;
            assertEquals(recoveredMn, account.producedKg().get("refined_manganese"), 1e-3);
            assertEquals(tailingsKg, account.producedKg().get("manganese_refining_tailings"), 1e-3);
            var tailings = outputElements(result, "manganese_refining_tailings");
            assertEquals(100000 * assay.fraction("Mn") * .1, tailings.get("Mn"), 1e-3);
            assertTrue(tailings.get("Fe") > 0);
            assertTrue(tailings.get("Si") > 0);
            assertTrue(tailings.get("Al") > 0);
            assertTrue(tailings.get("Ba") > 0);
            var input = assay.elementsKg(100000);
            var totalOutput = outputElements(result, "refined_manganese");
            tailings.forEach((element, kg) -> totalOutput.merge(element, kg, Double::sum));
            var elements = new HashSet<>(input.keySet()); elements.addAll(totalOutput.keySet());
            elements.forEach(element -> assertEquals(input.getOrDefault(element, 0.0),
                    totalOutput.getOrDefault(element, 0.0), 1e-3, element));
        }
        assertTrue(highGrade.industryAccounts().getFirst().producedKg().get("refined_manganese")
                > ferruginous.industryAccounts().getFirst().producedKg().get("refined_manganese"));
        assertTrue(outputElements(ferruginous, "manganese_refining_tailings").get("S") > 0);
    }

    private IndustryAccount execute(String applicationId) throws Exception {
        return executeResult(applicationId, null).industryAccounts().getFirst();
    }

    private IndustryMarketProcessor.TurnResult executeResult(String applicationId, OreAssay manganeseAssay) throws Exception {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        if (manganeseAssay != null) {
            var ore = orders.get("manganese_ore");
            orders.put("manganese_ore", ore.withInventory(new OreInventory(List.of(
                    new OreLot("manganese_ore", "assayed-manganese-feed", ore.supplyKg(), manganeseAssay)))));
        }
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, kg, 1, 0)));
        var knownApplications = List.of("manganese_ore_mining", "ferromanganese_smelting", "manganese_slag_recovery",
                "alloy_and_stainless_steel", "manganese_steel_alloying", "electricity", "industrial_production");
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0, List.of("sol"), List.of(),
                Map.of(), knownApplications, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", applicationId,
                "owner", IndustrialFacility.PUBLIC_STATE, 1, 1000, "industrial_worker", false, 0));
        var hub = new CommercialHub("hub", "earth", 0, 1e14,
                recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders);
        var state = GameState.builder().solarSystems(withPopulation(DataModelLoader.loadSolarSystems())).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).commercialHubs(List.of(hub))
                .developmentKnowledge(DevelopmentKnowledge.empty().learn("owner", applicationId, 1))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
        assertTrue(IndustryRecipeCatalog.isUnlocked(state, facility, owner), "factory not unlocked: " + applicationId);
        assertTrue(FacilityManufacturingCapacity.canOperate(state, facility), "factory capacity unavailable: " + applicationId);
        var quote = ProductionWork.quote(state, facility, 1000);
        assertTrue(quote.batchesPerDay() > 0, "factory work unavailable: " + quote.blocker());
        var result = new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000));
        var account = result.industryAccounts().getFirst();
        if (manganeseAssay == null) assertConserved(state, recipe, account);
        return result;
    }

    private Map<String, Double> outputElements(IndustryMarketProcessor.TurnResult result, String materialId) {
        var elements = new TreeMap<String, Double>();
        var account = result.industryAccounts().getFirst();
        double localKg = account.unsoldStockKg().getOrDefault(materialId, 0.0);
        if (localKg > 0) account.oreInventory().elementsKg(materialId, localKg)
                .forEach((element, kg) -> elements.merge(element, kg, Double::sum));
        var order = result.hubs().getFirst().activeOrders().get(materialId);
        if (order != null && order.supplyKg() > 0) order.oreInventory().elementsKg(materialId, order.supplyKg())
                .forEach((element, kg) -> elements.merge(element, kg, Double::sum));
        return elements;
    }

    private List<SolarSystem> withPopulation(List<SolarSystem> systems) {
        return systems.stream().map(system -> new SolarSystem(system.id(), system.name(), system.description(), system.x(),
                system.y(), system.z(), system.sunMass(), system.sunDiameter(), system.sunColor(),
                system.planets().stream().map(planet -> planet.id().equals("earth")
                        ? new Planet(planet.id(), planet.name(), planet.description(), planet.mass(), planet.gravity(),
                        planet.distance(), planet.inclination(), planet.diameter(), planet.type(), planet.atmosphere(),
                        planet.hasLiquidWater(), planet.waterLevel(), planet.resources(), planet.moons(),
                        List.of(new Population("human", Map.of(25, 20000L)))) : planet).toList(),
                system.asteroidBelts())).toList();
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        if (recipe.assayProcess() != null) {
            AssayProductionTestAssertions.assertMatchesDeclaredPlan(state, recipe, account);
            return;
        }
        var inputs = new TreeMap<String, Double>();
        var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch()).forEach((element, kg) -> inputs.merge(element, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> account.oreInventory().assay(id, kg).elementsKg(kg)
                .forEach((element, amount) -> outputs.merge(element, amount, Double::sum)));
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg()
                .forEach((element, amount) -> outputs.merge(element, amount, Double::sum));
        var elements = new HashSet<>(inputs.keySet());
        elements.addAll(outputs.keySet());
        elements.forEach(element -> assertEquals(inputs.getOrDefault(element, 0.0), outputs.getOrDefault(element, 0.0),
                1e-4, recipe.applicationId() + "/" + element + " products=" + account.producedKg()
                        + " residue=" + (account.refineryState().latestReceipt() == null ? "none"
                        : account.refineryState().latestReceipt().residue().elementsKg())));
    }
}

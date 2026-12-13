package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.scenario.StartingEconomySeeder;
import com.spaceconquest.engine.technology.ApplicationProduction;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ThoriumResearchProgressionTest {
    @Test void contemporaryAssetsDoNotGrantThoriumRefiningFuelOrPower() throws Exception {
        var systems = DataModelLoader.loadSolarSystems();
        var home = systems.stream().flatMap(s -> s.planets().stream()).filter(p -> p.id().equals("earth")).findFirst().orElseThrow();
        var owner = owner(GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies());
        var seeder = new StartingEconomySeeder(DataModelLoader.loadRaces());
        var assets = seeder.createHomeAssets(owner, home, GameStartScenario.PRE_SPACE_FLIGHT);
        for (String id : List.of("thorium_refining", "thorium_fuel_preparation", "thorium_power_app")) {
            assertFalse(owner.unlockedTechIds().contains(id));
            assertTrue(assets.facilities().stream().noneMatch(f -> f.applicationId().equals(id)), id);
        }
        assertTrue(assets.corporations().stream().flatMap(c -> c.ownedFacilityIds().stream())
                .noneMatch(id -> id.endsWith("thorium_refinery")));
        var hub = seeder.createOpeningHub("hub", home.id(), home.atmosphere(), home.populations(), 10);
        assertFalse(hub.activeOrders().containsKey("refined_thorium"));
        assertTrue(hub.activeOrders().containsKey("refined_uranium"));
    }

    @Test void thoriumPowerHasReachableResearchPathAndCannotBeResearchedImmediately() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        DevelopmentCatalogValidation.validate(catalog, DataModelLoader.loadMaterials());
        var known = new LinkedHashSet<>(GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies());
        assertFalse(ApplicationProduction.canResearch(owner(List.copyOf(known)), "thorium_power_app", true, catalog));
        var researched = new ArrayList<String>();
        research("thorium_power_app", known, catalog, new HashSet<>(), researched);
        for (String id : List.of("monazite_concentration", "monazite_acid_co_recovery", "thorium_refining",
                "thorium_fuel_preparation", "nuclear_power_app", "thorium_power_app")) assertTrue(known.contains(id), id);
        assertTrue(researched.indexOf("thorium_refining") < researched.indexOf("thorium_fuel_preparation"));
        assertTrue(researched.indexOf("thorium_fuel_preparation") < researched.indexOf("thorium_power_app"));
        assertTrue(ApplicationProduction.isAvailable(owner(List.copyOf(known)), "thorium_power_app"));
        var generation = DevelopmentKnowledge.definition("thorium_power_app").generation(1);
        assertEquals(1, generation.researchRequirements().get("thorium_fuel_preparation"));
        generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10),
                generation.size(10).materialsKg().get(id), 1e-6));
    }

    @Test void gridConsumesThoriumOnlyAfterItsOwnResearchAndRequiresLocalFuel() throws Exception {
        var catalog = DataModelLoader.loadTechnologies(); var known = new LinkedHashSet<>(GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies());
        research("thorium_power_app", known, catalog, new HashSet<>(), new ArrayList<>());
        var researched = List.copyOf(known); known.remove("thorium_power_app");
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("reactor", "earth", "thorium_power_app", "empire",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0));
        var hub = new CommercialHub("hub", "earth", 0, 1000, 10, 10,
                Map.of("refined_thorium", new MarketOrder("refined_thorium", 10, 0, 2, 0)));
        var state = GameState.builder().empires(List.of(owner(List.copyOf(known)))).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(hub)).industryAccounts(List.of(IndustryAccount.empty("reactor").withOperatingCash(1000)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
        var processor = new PowerGenerationProcessor();
        assertEquals(0, processor.process(state, Map.of("reactor", 100), Map.of(), false).generationKw().get("earth"));
        state = state.toBuilder().empires(List.of(owner(researched))).build();
        var powered = processor.process(state, Map.of("reactor", 100), Map.of(), false);
        assertEquals(10000, powered.generationKw().get("earth"), 1e-6);
        assertEquals(10 * com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(hub, 2),
                powered.accounts().getFirst().inputCostsCredits(), 1e-6);
        assertEquals(0, powered.hubs().getFirst().activeOrders().get("refined_thorium").supplyKg(), 1e-6);
        state = state.withCommercialHubs(List.of(hub.withInventory(0, 10,
                Map.of("refined_uranium", new MarketOrder("refined_uranium", 10, 0, 2, 0)))));
        assertEquals(0, processor.process(state, Map.of("reactor", 100), Map.of(), false).generationKw().get("earth"));
        assertEquals("refined_uranium", PowerPlantCatalog.find("nuclear_power_app").fuelMaterialId());
    }

    private void research(String id, Set<String> known, List<Technology> catalog, Set<String> visiting, List<String> order) {
        if (known.contains(id)) return;
        assertTrue(visiting.add(id), "Research cycle: " + id);
        var foundation = catalog.stream().filter(t -> t.id().equals(id)).findFirst().orElse(null);
        boolean application = foundation == null;
        List<String> requirements;
        if (application) {
            var parent = catalog.stream().filter(t -> t.applications().stream().anyMatch(a -> a.id().equals(id))).findFirst().orElseThrow();
            research(parent.id(), known, catalog, visiting, order);
            requirements = parent.applications().stream().filter(a -> a.id().equals(id)).findFirst().orElseThrow().requiredTechnologies();
        } else requirements = foundation.requiredTechnologies();
        for (String prerequisite : requirements) research(prerequisite, known, catalog, visiting, order);
        assertTrue(ApplicationProduction.canResearch(owner(List.copyOf(known)), id, application, catalog), id);
        known.add(id); order.add(id); visiting.remove(id);
    }
    private Empire owner(List<String> knowledge) {
        return new Empire("empire", "Empire", "human", "Individualist", 1000, 0, List.of("sol"), List.of(), Map.of(), knowledge, List.of());
    }
}

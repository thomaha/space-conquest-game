package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MetalFactoryDevelopmentTest {
    private static final List<String> APPLICATIONS = List.of("pyro_iron_smelting", "alloy_steel", "copper_refining", "aluminum_refining", "silicon_refining",
            "mining_outpost", "copper_ore_mining", "aluminum_ore_mining", "silicates_mining", "carbon_mining");
    @TempDir Path directory;

    @Test void applicationBillsAndProductionScaleTogetherAcrossEverySize() throws Exception {
        var state = world();
        for (String app : APPLICATIONS) {
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            double tools = generation.size(1).equipment().getFirst().quantityKg();
            for (int size = 1; size <= 10; size++) {
                double scale = FactorySizing.multiplier(size);
                var quote = command("owner", app, size, null).quote(state);
                assertTrue(quote.valid(), quote.blocker());
                assertEquals(tools * scale, quote.materialsKg().get("metalworking_tools_l0"), 1e-8);
                generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * scale, quote.materialsKg().get(id), 1e-8));
                assertEquals(500 * scale, quote.work(), 1e-8);
                var equipment = quote.equipment(); int crew = Math.toIntExact(equipment.referenceCrew());
                var facility = new IndustrialFacility("preview", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                        1, crew, equipment.operatorProfession(), false, 0, equipment);
                var production = ProductionWork.quote(state, facility, crew);
                assertEquals(scale, production.batchesPerDay(), 1e-8, production.blocker());
                assertEquals(generation.recipe().work().energyKwhPerBatch() * scale, production.energyKwh(), 1e-8);
            }
            assertFalse(command("owner", app, 11, null).validate(state));
            assertFalse(new BuildDevelopedFactoryCommand("owner", "earth", app, 2, 1, null).validate(state));
        }
    }

    @Test void researchAndSiteStockRemainIndependentConstructionGates() throws Exception {
        var state = world();
        var owner = state.empires().getFirst();
        var unknown = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                owner.treasuryCredits(), 0, List.of("sol"), List.of(), Map.of(), List.of("industrial_production"), List.of())));
        for (String app : APPLICATIONS) {
            assertFalse(command("owner", app, 1, null).validate(unknown));
            assertFalse(command("owner", app, 1, null).validate(stock(state, "metalworking_tools_l0", 0)));
        }
        var noIronKnowledge = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                owner.treasuryCredits(), 0, List.of("sol"), List.of(), Map.of(), List.of("industrial_production", "alloy_steel"), List.of())));
        assertFalse(command("owner", "alloy_steel", 1, null).validate(noIronKnowledge));
        var unequipped = new IndustrialFacility("missing", "earth", "alloy_steel", "owner", IndustrialFacility.PUBLIC_STATE,
                1, 10, "industrial_worker", false, 0);
        var invalid = state.withIndustrialFacilities(List.of(unequipped));
        assertEquals(0, ProductionWork.quote(invalid, unequipped, 10).batchesPerDay());
        assertFalse(new ExpandFacilityCommand("missing", 2, 0).validate(invalid));
        assertFalse(new SetFacilityRecipeCommand("missing", "alloy_steel").validate(invalid));
    }

    @Test void corporateBuildsAndExpansionPayForInstalledAssetsAndResumeAfterMaterialShortageAndReload() throws Exception {
        var state = world(); double treasury = state.empires().getFirst().treasuryCredits();
        for (String app : APPLICATIONS) {
            var build = command("company", app, 1, null);
            assertTrue(build.validate(state)); state = build.apply(state);
        }
        state = complete(reload(state));
        assertEquals(10, state.corporations().getFirst().ownedFacilityIds().size());
        assertEquals(100000 - 1600, stock(state, "metalworking_tools_l0"));
        var old = state.industrialFacilities().getFirst();
        var expand = command("company", old.applicationId(), 2, old.id());
        var quote = expand.quote(state); assertTrue(quote.valid(), quote.blocker());
        assertEquals(100, quote.work(), 1e-8);
        assertEquals(250, quote.materialsKg().get("refined_iron"), 1e-8);
        double tools = DevelopmentKnowledge.definition(old.applicationId()).generation(1).size(1).equipment().getFirst().quantityKg();
        assertEquals(tools * .5, quote.materialsKg().get("metalworking_tools_l0"), 1e-8);
        state = expand.apply(state);
        double iron = stock(state, "refined_iron");
        state = stock(state, "refined_iron", 0);
        state = new IndustryProcessor().processIndustrialProduction(state);
        assertFalse(state.expansionProjects().isEmpty());
        assertEquals(1, DevelopedFactory.installation(state.industrialFacilities().getFirst()).size());
        state = reload(state); state = stock(state, "refined_iron", iron);
        state = complete(state);
        var result = state.industrialFacilities().getFirst();
        assertEquals(1, result.tier()); assertEquals(2, DevelopedFactory.installation(result).size());
        assertEquals(tools * 1.5, DevelopedFactory.installation(result).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum(), 1e-8);
        assertEquals(100000 - 1600 - tools * .5, stock(state, "metalworking_tools_l0"), 1e-8);
        assertEquals(treasury, state.empires().getFirst().treasuryCredits());
        assertTrue(state.corporations().getFirst().liquidCapitalReserves() < 1e8);
        assertEquals(state.industrialFacilities(), reload(state).industrialFacilities());
    }

    private BuildDevelopedFactoryCommand command(String owner, String app, int size, String id) {
        return new BuildDevelopedFactoryCommand(owner, "earth", app, 1, size, id);
    }
    @Test void eachNewRefineryExpandsWithPaidMaterialsAndRetainsToolsAcrossReload() throws Exception {
        for (String app : List.of("copper_refining", "aluminum_refining", "silicon_refining")) {
            var state = complete(command("owner", app, 1, null).apply(world()));
            String id = state.industrialFacilities().getFirst().id();
            var expansion = command("owner", app, 2, id); var quote = expansion.quote(state);
            assertTrue(quote.valid(), quote.blocker());
            assertEquals(50, quote.materialsKg().get("metalworking_tools_l0"));
            assertEquals(250, quote.materialsKg().get("refined_iron"));
            assertEquals(100, quote.work());
            state = expansion.apply(state); double iron = stock(state, "refined_iron");
            state = new IndustryProcessor().processIndustrialProduction(stock(state, "refined_iron", 0));
            assertFalse(state.expansionProjects().isEmpty());
            assertEquals(1, DevelopedFactory.installation(state.industrialFacilities().getFirst()).size());
            state = complete(stock(reload(state), "refined_iron", iron));
            var installed = DevelopedFactory.installation(state.industrialFacilities().getFirst());
            assertEquals(2, installed.size()); assertEquals(1, installed.sophistication());
            assertEquals(150, installed.machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
            assertEquals(100000 - 150, stock(state, "metalworking_tools_l0"));
            assertEquals(state.industrialFacilities(), reload(state).industrialFacilities());
        }
    }

    @Test void openingLinePoolsMustSupplyMachineryAndExpansionCostsForEveryLine() throws Exception {
        var state = world(); var base = ProductionWork.initialEquipment("copper_refining");
        var pooled = new ProductionEquipment(base.id(), base.processType(), base.workUnitsPerDay(), base.referenceOperators(),
                base.operatorProfession(), 0, 1, 3);
        var factory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("pool", "earth", "copper_refining",
                "owner", IndustrialFacility.PUBLIC_STATE, 1, 30, base.operatorProfession(), false, 0, pooled));
        state = state.withIndustrialFacilities(List.of(factory));
        assertEquals(300, DevelopedFactory.installation(factory).machinery().getFirst().kg());
        var quote = command("owner", factory.applicationId(), 2, factory.id()).quote(state);
        assertTrue(quote.valid(), quote.blocker()); assertEquals(150, quote.materialsKg().get("metalworking_tools_l0"));
        assertEquals(750, quote.materialsKg().get("refined_iron")); assertEquals(300, quote.work());
        assertEquals(4.5, quote.equipment().effectiveLines());
        var requested = new RequestFactoryEquipmentStockCommand("owner", "earth", factory.applicationId(), 1, 2, factory.id()).apply(state);
        assertEquals(150, requested.commercialHubs().getFirst().stockTargets().get("metalworking_tools_l0").targetStockKg());
        state = complete(command("owner", factory.applicationId(), 2, factory.id()).apply(state));
        assertEquals(450, DevelopedFactory.installation(state.industrialFacilities().getFirst()).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
        assertEquals(state.industrialFacilities(), reload(state).industrialFacilities());
    }
    private GameState world() throws Exception {
        var orders = new HashMap<String, MarketOrder>();
        for (String id : List.of("refined_iron", "refined_aluminum", "refined_copper", "silicon", "metalworking_tools_l0"))
            orders.put(id, new MarketOrder(id, 100000, 0, 1, 0));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e8, 0, List.of("sol"), List.of(), Map.of(),
                java.util.stream.Stream.concat(java.util.stream.Stream.of("industrial_production"), APPLICATIONS.stream()).toList(), List.of());
        var company = new Corporation("company", "Company", "owner", "earth", "METALLURGY", 1e8, List.of(), List.of(), List.of());
        return GameState.builder().empires(List.of(owner)).corporations(List.of(company)).solarSystems(DataModelLoader.loadSolarSystems())
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e8, 500000, 10, orders))).build();
    }
    private double stock(GameState state, String material) { return state.commercialHubs().getFirst().activeOrders().get(material).supplyKg(); }
    private GameState stock(GameState state, String material, double kg) {
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        orders.put(material, new MarketOrder(material, kg, 0, 1, 0));
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private GameState complete(GameState state) {
        for (int day = 0; day < 20 && !state.expansionProjects().isEmpty(); day++) state = new IndustryProcessor().processIndustrialProduction(state);
        assertTrue(state.expansionProjects().isEmpty()); return state;
    }
    private GameState reload(GameState state) throws Exception {
        var manager = new SaveGameManager(directory); var file = manager.save("metals", state, 1, GameClock.START_TIME.toString());
        return manager.load(file.toFile()).toGameState(state.turn(), state.status());
    }
}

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

class PowerDevelopmentLifecycleTest {
    private static final List<String> PLANTS = PowerPlantCatalog.all().keySet().stream().sorted().toList();
    @TempDir Path directory;

    @Test void everySizeScalesTheActualBillCrewGenerationAndFuelTogether() {
        for (String app : PLANTS) {
            var state = new AIPowerInvestmentTest().world(app, "breathable", true);
            var plant = PowerPlantCatalog.find(app);
            var definition = DevelopmentKnowledge.definition(app).generation(1);
            for (int size = 1; size <= 10; size++) {
                double scale = FactorySizing.multiplier(size);
                var quote = new BuildDevelopedFactoryCommand("owner", "world", app, 1, size, null).quote(state);
                assertTrue(quote.valid(), quote.blocker());
                assertEquals(200 * scale, quote.materialsKg().get("metalworking_tools_l0"), 1e-8);
                plant.constructionMaterialsKg().forEach((id, kg) -> assertEquals(kg * scale, quote.materialsKg().get(id), 1e-8));
                assertEquals(plant.constructionWorkHoursPerTier() * scale, quote.work(), 1e-8);
                assertNull(definition.recipe()); assertEquals(plant, definition.powerPlant());
                int crew = Math.toIntExact(quote.equipment().referenceCrew());
                var facility = new IndustrialFacility("plant", "world", app, "owner", IndustrialFacility.PUBLIC_STATE,
                        1, crew, plant.workerProfessionId(), false, 0, quote.equipment());
                var installed = state.toBuilder().industrialFacilities(List.of(facility))
                        .industryAccounts(List.of(IndustryAccount.empty("plant").withOperatingCash(1e6))).build();
                assertEquals((long) Math.ceil(plant.requiredWorkers() * scale), GenerationCapacity.workers(facility, plant));
                assertEquals(scale, GenerationCapacity.scale(facility, plant, crew), 1e-8);
                var result = new PowerGenerationProcessor().process(installed, Map.of("plant", crew), Map.of(), false);
                double environment = PowerGenerationProcessor.environmentFactor(state.solarSystems(), facility);
                assertEquals(plant.kwPerTier() * scale * environment, result.generationKw().get("world"), 1e-7);
                int half = crew / 2;
                assertEquals(scale * half / crew, GenerationCapacity.scale(facility, plant, half), 1e-8);
                if (plant.fuelMaterialId() != null) {
                    double initial = stock(state, plant.fuelMaterialId());
                    assertEquals(initial - plant.fuelKgPerTierDay() * scale,
                            result.hubs().getFirst().activeOrders().get(plant.fuelMaterialId()).supplyKg(), 1e-8);
                    assertEquals(plant.fuelKgPerTierDay() * scale * 2, result.accounts().getFirst().inputCostsCredits(), 1e-8);
                    var scarce = stock(installed, plant.fuelMaterialId(), plant.fuelKgPerTierDay() * scale / 4);
                    var limited = new PowerGenerationProcessor().process(scarce, Map.of("plant", crew), Map.of(), false);
                    assertEquals(plant.kwPerTier() * scale * environment / 4, limited.generationKw().get("world"), 1e-7);
                    assertEquals(0, limited.hubs().getFirst().activeOrders().get(plant.fuelMaterialId()).supplyKg(), 1e-8);
                }
                assertEquals(0, new PowerGenerationProcessor().process(installed, Map.of(), Map.of(), false).generationKw().get("world"));
            }
            assertFalse(new BuildDevelopedFactoryCommand("owner", "world", app, 1, 11, null).validate(state));
            assertFalse(new BuildDevelopedFactoryCommand("owner", "world", app, 2, 1, null).validate(state));
        }
    }

    @Test void paidConstructionAndPausedExpansionRetainReceiptsAcrossReload() throws Exception {
        for (String app : PLANTS) {
            var state = new AIPowerInvestmentTest().world(app, "breathable", true);
            double openingCash = state.empires().getFirst().treasuryCredits();
            state = complete(new BuildDevelopedFactoryCommand("owner", "world", app, 1, 1, null).apply(state));
            assertEquals(9800, stock(state, "metalworking_tools_l0"));
            assertTrue(state.empires().getFirst().treasuryCredits() < openingCash - PowerPlantCatalog.find(app).operatingCapitalCredits());
            var facility = state.industrialFacilities().getFirst();
            var expand = new BuildDevelopedFactoryCommand("owner", "world", app, 1, 2, facility.id());
            var quote = expand.quote(state); assertTrue(quote.valid(), quote.blocker());
            assertEquals(100.0, quote.materialsKg().get("metalworking_tools_l0")); assertEquals(100, quote.work());
            state = stock(expand.apply(state), "metalworking_tools_l0", 0);
            state = new IndustryProcessor().processIndustrialProduction(state);
            assertFalse(state.expansionProjects().isEmpty());
            assertEquals(1, DevelopedFactory.installation(state.industrialFacilities().getFirst()).size());
            var resumed = reload(state); assertEquals(state.expansionProjects(), resumed.expansionProjects());
            state = complete(stock(resumed, "metalworking_tools_l0", 100));
            facility = state.industrialFacilities().getFirst();
            assertEquals(2, DevelopedFactory.installation(facility).size());
            assertEquals(300, DevelopedFactory.installation(facility).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
            assertEquals(150, facility.allocatedWorkers()); assertEquals(0, stock(state, "metalworking_tools_l0"));
            assertTrue(DevelopedFactory.canOperate(state, facility));
            assertEquals(state.industrialFacilities(), reload(state).industrialFacilities());
        }
    }

    @Test void researchToolsAndInstalledMachineryAreIndependentGates() {
        for (String app : PLANTS) {
            var state = new AIPowerInvestmentTest().world(app, "breathable", true);
            var build = new BuildDevelopedFactoryCommand("owner", "world", app, 1, 1, null);
            assertTrue(build.validate(state)); assertFalse(build.validate(stock(state, "metalworking_tools_l0", 0)));
            var owner = state.empires().getFirst();
            var unknown = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                    owner.treasuryCredits(), 0, owner.controlledSystemIds(), List.of(), Map.of(), List.of("electricity", "industrial_production", "nuclear_fission"), List.of())));
            assertFalse(build.validate(unknown));
            var bare = new IndustrialFacility("bare", "world", app, "owner", IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0);
            var missing = state.withIndustrialFacilities(List.of(bare));
            assertFalse(FacilityManufacturingCapacity.canOperate(missing, bare));
            assertFalse(new ExpandFacilityCommand("bare", 2, 0).validate(missing));
            assertEquals(0, new PowerGenerationProcessor().process(missing, Map.of("bare", 100), Map.of(), false).generationKw().get("world"));
        }
    }

    @Test void groupedOpeningGeneratorsRetainAllUnitsAndChargeExpansionForEveryUnit() {
        for (String app : PLANTS) {
            var state = new AIPowerInvestmentTest().world(app, "breathable", true);
            var plant = PowerPlantCatalog.find(app);
            var facility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(GenerationCapacity.pool(
                    new IndustrialFacility("pool", "world", app, "owner", IndustrialFacility.PUBLIC_STATE, 2, 100, plant.workerProfessionId(), false, 0), 3));
            state = state.withIndustrialFacilities(List.of(facility));
            assertEquals(3, GenerationCapacity.units(facility)); assertEquals(450, GenerationCapacity.workers(facility, plant));
            assertEquals(4.5, GenerationCapacity.scale(facility, plant, 450));
            assertEquals(900, DevelopedFactory.installation(facility).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
            var quote = new BuildDevelopedFactoryCommand("owner", "world", app, 1, 3, "pool").quote(state);
            assertTrue(quote.valid(), quote.blocker());
            assertEquals(450, quote.work()); assertEquals(450.0, quote.materialsKg().get("metalworking_tools_l0"));
            assertEquals(3, quote.equipment().parallelLines()); assertEquals(6.75, quote.equipment().effectiveLines());
        }
    }

    @Test void normalTicksPayForFuelStaffAndElectricityAcrossReload() throws Exception {
        for (String app : PLANTS) {
            var state = complete(new BuildDevelopedFactoryCommand("owner", "world", app, 1, 1, null)
                    .apply(new AIPowerInvestmentTest().world(app, "breathable", true)));
            var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
            for (String material : List.of("food_matrix", "purified_water", "oxygen_gas", "consumer_goods", "luxury_goods"))
                orders.put(material, new MarketOrder(material, 1e6, 0, 2, 0));
            state = state.withCommercialHubs(List.of(hub.withInventory(0, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
            var engine = new SpaceConquestEngine(42); engine.applyGameState(state); SpaceConquestEngine resumed = null;
            double wages = 0, fuel = 0, generation = 0, sales = 0;
            for (int day = 0; day < 12; day++) {
                engine.stepTurn(); var current = engine.getGameState();
                var receipt = current.industryAccounts().getFirst();
                wages += receipt.wageCostsCredits(); fuel += receipt.inputCostsCredits();
                generation += receipt.generatedKwh(); sales += receipt.salesCredits();
                if (resumed != null) {
                    resumed.stepTurn(); var restored = resumed.getGameState();
                    assertEquals(current.industryAccounts(), restored.industryAccounts());
                    assertEquals(current.commercialHubs(), restored.commercialHubs()); assertEquals(current.householdAccounts(), restored.householdAccounts());
                    assertEquals(current.empires(), restored.empires()); assertEquals(current.powerGrids(), restored.powerGrids());
                }
                if (day == 5) { resumed = new SpaceConquestEngine(42); resumed.applyGameState(reload(current)); }
            }
            assertTrue(wages > 0 && generation > 0 && sales > 0, app + " must settle actual electricity and payroll");
            var plant = PowerPlantCatalog.find(app);
            if (plant.fuelMaterialId() == null) assertEquals(0, fuel);
            else { assertTrue(fuel > 0); assertTrue(stock(engine.getGameState(), plant.fuelMaterialId()) < stock(state, plant.fuelMaterialId())); }
        }
    }

    @Test void corporateGeneratorsPurchaseTheirMachineryFromCorporateCash() {
        for (String app : PLANTS) {
            var state = new AIPowerInvestmentTest().world(app, "breathable", true);
            state = state.withCorporations(List.of(new Corporation("corp", "Grid", "owner", "world", "ENERGY", 1e6, List.of(), List.of(), List.of())));
            var build = new BuildDevelopedFactoryCommand("corp", "world", app, 1, 1, null);
            assertTrue(build.validate(state)); double treasury = state.empires().getFirst().treasuryCredits();
            state = complete(build.apply(state));
            assertEquals(treasury, state.empires().getFirst().treasuryCredits()); assertTrue(state.corporations().getFirst().liquidCapitalReserves() < 1e6);
            assertEquals(9800, stock(state, "metalworking_tools_l0"));
            assertTrue(DevelopedFactory.canOperate(state, state.industrialFacilities().getFirst()));
            assertEquals(List.of(state.industrialFacilities().getFirst().id()), state.corporations().getFirst().ownedFacilityIds());
        }
    }

    @Test void environmentalLimitsBlockConstructionAndInstalledGenerationAcrossReload() throws Exception {
        for (String app : PLANTS) {
            var plant = PowerPlantCatalog.find(app);
            if (plant.environment() != PowerPlantCatalog.Environment.ATMOSPHERE
                    && plant.environment() != PowerPlantCatalog.Environment.LIQUID_WATER) continue;
            var valid = new AIPowerInvestmentTest().world(app, "breathable", true);
            var command = new BuildDevelopedFactoryCommand("owner", "world", app, 1, 1, null);
            var invalid = new AIPowerInvestmentTest().world(app,
                    plant.environment() == PowerPlantCatalog.Environment.ATMOSPHERE ? "none" : "breathable",
                    plant.environment() != PowerPlantCatalog.Environment.LIQUID_WATER);
            assertFalse(command.validate(invalid)); assertSame(invalid, command.apply(invalid));
            var installed = complete(command.apply(valid)); var facility = installed.industrialFacilities().getFirst();
            invalid = reload(invalid.toBuilder().industrialFacilities(installed.industrialFacilities()).industryAccounts(installed.industryAccounts()).build());
            assertEquals(0, PowerGenerationProcessor.environmentFactor(invalid.solarSystems(), facility));
            var result = new PowerGenerationProcessor().process(invalid, Map.of(facility.id(), facility.allocatedWorkers()), Map.of(), false);
            assertEquals(0, result.generationKw().get("world")); assertEquals(0, result.accounts().getFirst().inputCostsCredits());
            assertEquals(invalid.commercialHubs().getFirst().activeOrders(), result.hubs().getFirst().activeOrders());
        }
    }

    @Test void eachDeclaredSupportingLevelIsRequiredForConstruction() {
        for (String app : PLANTS) {
            var state = new AIPowerInvestmentTest().world(app, "breathable", true); var owner = state.empires().getFirst();
            var command = new BuildDevelopedFactoryCommand("owner", "world", app, 1, 1, null);
            for (String support : DevelopmentKnowledge.definition(app).generation(1).constructionRequirements().keySet()) {
                var known = owner.unlockedTechIds().stream().filter(id -> !id.equals(support)).toList();
                var missing = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                        owner.treasuryCredits(), 0, owner.controlledSystemIds(), List.of(), Map.of(), known, List.of())));
                assertFalse(command.validate(missing), app + " requires " + support);
            }
        }
    }

    private GameState complete(GameState state) {
        for (int day = 0; day < 20 && !state.expansionProjects().isEmpty(); day++) state = new IndustryProcessor().processIndustrialProduction(state);
        assertTrue(state.expansionProjects().isEmpty()); return state;
    }
    private double stock(GameState state, String material) { return state.commercialHubs().getFirst().activeOrders().get(material).supplyKg(); }
    private GameState stock(GameState state, String material, double kg) {
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders()); var old = orders.get(material);
        orders.put(material, new MarketOrder(material, kg, old.demandKg(), old.pricePerKg(), old.shortcomingScore()));
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private GameState reload(GameState state) throws Exception {
        var file = directory.resolve("power.scsave").toFile(); var saves = new SaveGameManager(directory);
        saves.save(file, state, 1, GameClock.START_TIME.toString()); return saves.load(file).toGameState(state.turn(), state.status());
    }
}

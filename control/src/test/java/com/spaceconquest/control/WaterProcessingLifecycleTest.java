package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.HouseholdEconomyProcessor;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.CorporateInvestmentProcessor;
import com.spaceconquest.engine.technology.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class WaterProcessingLifecycleTest {
    @TempDir Path directory;

    @Test void waterTreatmentPlantCapacityAndCrewMatchTheDeclaredScale() {
        assertWaterLine("surface_water_treatment", 1_000, 0.4, 1);
        assertWaterLine("industrial_surface_water_treatment", 10_000_000, 4000, 2);
    }

    private void assertWaterLine(String applicationId, double capacityKg, double energyKwh, int operators) {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        var applicationRecipe = DevelopmentKnowledge.definition(applicationId).generation(1).recipe();
        assertEquals(capacityKg, recipe.outputsKg().get("purified_water"), 1e-8);
        assertEquals(capacityKg, applicationRecipe.outputsKg().get("purified_water"), 1e-8);
        assertEquals(operators, recipe.workersPerBatch());
        assertEquals(operators, applicationRecipe.workersPerBatch());
        assertEquals(operators, recipe.work().equipment().referenceOperators());
        assertEquals(operators, applicationRecipe.work().equipment().referenceOperators());
        assertEquals("technician", recipe.work().equipment().operatorProfession());
        assertEquals(energyKwh, recipe.work().energyKwhPerBatch(), 1e-8);
        assertEquals(energyKwh, applicationRecipe.work().energyKwhPerBatch(), 1e-8);
        assertEquals(0.4, energyKwh / (capacityKg / 1000), 1e-12);
        assertEquals(capacityKg, recipe.inputSources().getFirst().kgPerBatch(), 1e-8);
    }

    private GameState constructionDay(GameState state) throws Exception {
        var payroll = new HouseholdEconomyProcessor().process(state, DataModelLoader.loadRaces());
        state = state.toBuilder().empires(payroll.empires()).corporations(payroll.corporations())
                .householdAccounts(payroll.householdAccounts()).commercialHubs(payroll.commercialHubs())
                .marketAccounts(payroll.marketAccounts()).businessLedger(payroll.businessLedger())
                .industryAccounts(payroll.industryAccounts().stream().map(account -> account.withPaidWorkers(
                        payroll.paidWorkersByFacility().getOrDefault(account.facilityId(), 0))).toList()).build();
        return new IndustryProcessor().processIndustrialProduction(state, payroll.paidWorkersByFacility())
                .withTurn(state.turn() + 1);
    }

    @Test void fundedDiscoveryBuildsARealWaterPlantAndProducesMarketStockAfterCurrentFormatReload() throws Exception {
        var state = ResearchTestWorld.staffed(GameState.builder().empires(List.of(owner(List.of("industrial_production", "electricity")))).build());
        state = state.withCommercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e6, 100, 10,
                Map.of("metalworking_tools_l0", new MarketOrder("metalworking_tools_l0", 100, 0, 1, 0)))));
        var build = new BuildFacilityCommand("research-world", "surface_water_treatment", "owner", IndustrialFacility.PUBLIC_STATE, 10, "technician");
        assertFalse(build.validate(state));
        var queue = new CommandQueue(); queue.submit(new StartResearchCommand("owner", "surface_water_treatment", true, 30));
        state = queue.drainAndExecute(state);
        var research = new ResearchProcessor(new Random() { @Override public double nextDouble() { return .01; } });
        for (int tick = 0; tick < 100 && !state.researchProjects().isEmpty(); tick++) {
            var result = new ResearchTickProcessor().process(state, List.of(), research);
            state = state.toBuilder().empires(result.empires()).researchProjects(result.projects()).applicationOptimizations(result.optimizations()).build();
        }
        state = new ResolveApplicationResearchCommand("owner", "surface_water_treatment", true).apply(state);
        assertTrue(build.validate(state)); queue.submit(build); state = queue.drainAndExecute(state);
        var facility = state.industrialFacilities().getFirst();
        var bill = state.expansionProjects().getFirst().requiredMaterialsKg();
        var orders = new HashMap<String, MarketOrder>(); bill.forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        orders.put("metalworking_tools_l0", new MarketOrder("metalworking_tools_l0",
                bill.get("metalworking_tools_l0") + 50, 0, 1, 0));
        orders.put("purified_water", new MarketOrder("purified_water", 0, 10000, 1, 0));
        double storedWeight = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        state = state.toBuilder().commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e6,
                        storedWeight, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e6))).build();
        for (int day = 0; day < 80 && !state.expansionProjects().isEmpty(); day++) state = constructionDay(state);
        assertTrue(state.expansionProjects().isEmpty(), state.expansionProjects() + " teams=" + state.businessLedger().constructionTeams().values());
        var saves = new SaveGameManager(directory); var file = saves.save("water", state, 1, GameClock.START_TIME.toString());
        state = saves.load(file.toFile()).toGameState(state.turn(), state.status());
        var result = new IndustryMarketProcessor().process(state, Map.of(facility.id(), 10), Map.of(), Map.of(facility.id(), 10),
                Map.of(facility.id(), new ProductionWork.EnergyBudget(.4, 0)));
        assertEquals(1000, result.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElseThrow().producedKg().get("purified_water"), 1e-8);
        assertEquals(1000, result.hubs().getFirst().activeOrders().get("purified_water").supplyKg(), 1e-8);
    }

    @Test void corporateSelectionUsesDeclaredSourcesAndResearchRatherThanAFactoryNameFallback() {
        var processor = new CorporateInvestmentProcessor();
        var wet = processor.invest(world(true, List.of("surface_water_treatment", "ice_water_treatment")), "corp", "body", "INFRASTRUCTURE", 8000);
        assertEquals("surface_water_treatment", wet.industrialFacilities().getFirst().applicationId());
        var dry = processor.invest(world(false, List.of("surface_water_treatment", "ice_water_treatment")), "corp", "body", "INFRASTRUCTURE", 8000);
        assertEquals("ice_water_treatment", dry.industrialFacilities().getFirst().applicationId());
        var alternate = processor.invest(world(true, List.of("ice_water_treatment")), "corp", "body", "INFRASTRUCTURE", 8000);
        assertEquals("ice_water_treatment", alternate.industrialFacilities().getFirst().applicationId());
        assertEquals(100.0, alternate.expansionProjects().getFirst().requiredMaterialsKg().get("metalworking_tools_l0"));
        FactoryDefinition.find("ice_water_treatment").constructionMaterialsKg().forEach((id, kg) ->
                assertEquals(kg, alternate.expansionProjects().getFirst().requiredMaterialsKg().get(id)));
    }

    @Test void publicAndTileCommandsRejectMissingEnvironmentalInputsAndCaptureTheDeclaredProfession() {
        var dry = world(false, List.of("surface_water_treatment", "ice_water_treatment"));
        assertFalse(new BuildFacilityCommand("body", "surface_water_treatment", "owner", IndustrialFacility.PUBLIC_STATE, 10, "technician").validate(dry));
        assertFalse(new PlaceFacilityOnTileCommand("body", 0, "surface_water_treatment", "owner", IndustrialFacility.PUBLIC_STATE, 10, "technician").validate(dry));
        assertTrue(new BuildFacilityCommand("body", "ice_water_treatment", "owner", IndustrialFacility.PUBLIC_STATE, 10, "technician").validate(dry));
        var canonical = new BuildFacilityCommand("body", "ice_water_treatment", "owner", IndustrialFacility.PUBLIC_STATE, 10, "farmer").apply(dry);
        assertEquals("technician", canonical.industrialFacilities().getFirst().workerProfessionId());
    }

    private Empire owner(List<String> known) {
        return new Empire("owner", "Owner", "human", "Individualist", 1e7, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
    }
    private GameState world(boolean wet, List<String> applications) {
        var known = new ArrayList<>(applications); known.addAll(List.of("industrial_production", "electricity"));
        var planet = new Planet("body", "Body", "", 1e24, 9.81, SolarRadiation.AU_KM, 0, 12742, "terrestrial", "breathable", wet, wet ? 1 : 0, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG, 1392700, "Yellow", List.of(planet), List.of());
        var orders = new HashMap<String, MarketOrder>();
        orders.put("purified_water", new MarketOrder("purified_water", 0, 10000, 1, 1));
        orders.put("water_ice", new MarketOrder("water_ice", 10000, 0, 1, 0));
        for (String id : List.of("refined_iron", "refined_aluminum", "refined_copper", "silicon", "metalworking_tools_l0"))
            orders.put(id, new MarketOrder(id, 10000, 0, 1, 0));
        return GameState.builder().empires(List.of(owner(known))).solarSystems(List.of(system))
                .corporations(List.of(new Corporation("corp", "Corp", "owner", "body", "AGRICULTURE", 1e6, List.of(), List.of(), List.of())))
                .commercialHubs(List.of(new CommercialHub("hub", "body", 0, 1e9, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e6))).build();
    }
}

package com.spaceconquest.control;

import com.spaceconquest.control.ai.*;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class AISupplyExpansionTest {
    @TempDir Path directory;

    @Test void fundedShortageQueuesPhysicalExpansionAndIncreasesPaidDeliveriesAcrossReload() throws Exception {
        var state = world("food_processing", 1); var facility = supplier(state);
        double before = ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay();
        var quote = assess(state); assertNotNull(quote.quote(), quote.reason());
        var queue = new CommandQueue();
        var commands = SupplyChainInvestmentPlanner.plan(state, state.empires().getFirst());
        assertEquals(1, commands.size()); assertInstanceOf(RequestAISupplyExpansionCommand.class, commands.getFirst());
        commands.forEach(queue::submit); state = queue.drainAndExecute(state);
        var project = state.expansionProjects().getFirst();
        assertEquals(2, project.targetEquipment().installation().size());
        assertEquals(50, project.requiredMaterialsKg().get("metalworking_tools_l0"), 1e-9);
        assertEquals(15, project.targetEquipment().referenceCrew());
        var restored = reload(state);
        for (int day = 0; day < 20 && !state.expansionProjects().isEmpty(); day++) {
            state = new IndustryProcessor().processIndustrialProduction(state);
            restored = new IndustryProcessor().processIndustrialProduction(restored);
        }
        assertTrue(state.expansionProjects().isEmpty()); assertEquals(state.industrialFacilities(), restored.industrialFacilities());
        assertEquals(state.commercialHubs(), restored.commercialHubs()); assertEquals(state.empires(), restored.empires());
        facility = supplier(state); assertEquals(2, DevelopedFactory.installation(facility).size());
        assertEquals(before * 1.5, ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay(), 1e-9);
        assertEquals(150, DevelopedFactory.installation(facility).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum(), 1e-9);
        assertNull(assess(state).quote(), "Wait for the larger crew's payroll before another expansion");
        var forecast = GridSupplyPricing.forecast(state);
        var offer = FacilitySupplyPricing.offers(state, state.commercialHubs().getFirst(), forecast.tariffs().getOrDefault("research-world", .02),
                forecast.productionEnergyKwh(), facility.id(), "food_matrix").stream().filter(o -> o.materialId().equals("food_matrix")).findFirst().orElseThrow();
        state = SupplyProcurement.accept(state, "food-contract", facility.id(), "hub", "food_matrix", 2400,
                offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE * 1.1, state.turn() + 30);
        assertFalse(state.businessLedger().contracts().isEmpty());
        var engine = new SpaceConquestEngine(42); engine.applyGameState(state);
        var resumed = new SpaceConquestEngine(42); resumed.applyGameState(reload(state)); double delivered = 0; double largestDelivery = 0;
        for (int day = 0; day < 10; day++) {
            engine.stepTurn(); resumed.stepTurn(); state = engine.getGameState();
            var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals("supplier")).findFirst().orElseThrow();
            if (account.salesCredits() > 0) { double kg = account.producedKg().getOrDefault("food_matrix", 0.0); delivered += kg; largestDelivery = Math.max(largestDelivery, kg);
                assertTrue(account.wageCostsCredits() > 0); assertTrue(account.powerCostsCredits() > 0); assertTrue(account.inputCostsCredits() > 0); }
            assertEquals(state.industryAccounts(), resumed.getGameState().industryAccounts());
            assertEquals(state.commercialHubs(), resumed.getGameState().commercialHubs());
            assertEquals(state.marketAccounts(), resumed.getGameState().marketAccounts());
        }
        assertTrue(delivered > 800); assertEquals(1200, largestDelivery, 1e-7, "Expanded paid daily output must be 1.5 times size one's 800 kg");
    }

    @Test void missingToolsMaterialsCapitalWorkersAndStaleCommandsCannotStartExpansion() throws Exception {
        var state = world("food_processing", 1); var command = new RequestAISupplyExpansionCommand("owner", "supplier", 2);
        assertTrue(command.validate(state));
        for (String material : List.of("metalworking_tools_l0", "refined_iron")) {
            var missing = stock(state, material, 0); assertNull(assess(missing).quote());
            assertFalse(command.validate(missing)); assertSame(missing, command.apply(missing));
        }
        var empty = state.toBuilder().householdAccounts(List.of()).build(); assertNull(assess(empty).quote());
        var empire = state.empires().getFirst();
        var poor = state.withEmpires(List.of(new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), 0,
                empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(), empire.systemGovernorAssignments(), empire.unlockedTechIds(), empire.activeShipDesignIds())));
        assertFalse(command.validate(poor)); assertSame(poor, command.apply(poor));
        state = command.apply(state); assertFalse(command.validate(state)); assertSame(state, command.apply(state));
    }

    @Test void sizeTenAndActiveCropsBlockExpansion() throws Exception {
        var maximum = world("food_processing", 10); assertNull(assess(maximum).quote());
        var growing = world("hydroponic_growth_arrays", 1); assertNotNull(assess(growing).quote(), assess(growing).reason());
        growing = growing.withIndustryAccounts(growing.industryAccounts().stream().map(a -> a.facilityId().equals("supplier")
                ? a.withFarmingState(new FarmingState("hydroponic_growth_arrays", 0, 0, 1)) : a).toList());
        assertNull(assess(reload(growing)).quote());
    }

    @Test void targetPowerBlocksExpansionAndPendingEquipmentReservesItsFullLoad() throws Exception {
        var state = world("food_processing", 1); double free = SupplyInvestmentQuote.freePower(state, "research-world");
        var command = new RequestAISupplyExpansionCommand("owner", "supplier", 2); state = command.apply(state);
        assertEquals(150 * .5 / 24, free - SupplyInvestmentQuote.freePower(state, "research-world"), 1e-8);
        assertEquals(SupplyInvestmentQuote.freePower(state, "research-world"), SupplyInvestmentQuote.freePower(reload(state), "research-world"), 1e-9);
        var noPower = world("food_processing", 1);
        noPower = noPower.withIndustrialFacilities(List.of(supplier(noPower)));
        var blocked = assess(noPower); assertNull(blocked.quote()); assertTrue(blocked.additionalPowerKw() > 0, blocked.reason());
    }

    private GameState world(String application, int size) throws Exception {
        var state = new AISupplyChainCampaignTest().world(true); var p = state.solarSystems().getFirst().planets().getFirst();
        var planet = new Planet(p.id(), p.name(), "", 5.97e24, 9.81, SolarRadiation.AU_KM, 0, 12742, "terrestrial", "nitrogen_oxygen", true, .3,
                List.of(), List.of(), p.populations());
        state = state.withSolarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG, 1392700, "Yellow", List.of(planet), List.of())));
        var build = new BuildDevelopedFactoryCommand("owner", "research-world", application, 1, size, null);
        var quote = build.quote(state); assertTrue(quote.valid(), quote.blocker());
        var facility = new IndustrialFacility("supplier", "research-world", application, "owner", IndustrialFacility.PUBLIC_STATE,
                1, Math.toIntExact(quote.equipment().referenceCrew()), quote.equipment().operatorProfession(), false, 0, quote.equipment());
        var solar = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("solar", "research-world", "solar_power",
                "owner", IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0));
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        for (var material : DataModelLoader.loadMaterials()) if (material.equipment() != null && !material.id().equals("metalworking_tools_l0"))
            orders.put(material.id(), new MarketOrder(material.id(), 0, 0, 1, 0));
        orders.put("liquid_hydrogen", new MarketOrder("liquid_hydrogen", 1e9, 0, 1, 0));
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 1000000, 100, 10));
        return state.toBuilder().commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e14, 0, 10, orders)))
                .industrialFacilities(List.of(facility, solar)).industryAccounts(List.of(
                        IndustryAccount.empty("supplier").withOperatingCash(100000).withPaidWorkers(facility.allocatedWorkers()),
                        IndustryAccount.empty("solar").withOperatingCash(50000).withPaidWorkers(100))).build();
    }
    private IndustrialFacility supplier(GameState state) { return state.industrialFacilities().stream().filter(f -> f.id().equals("supplier")).findFirst().orElseThrow(); }
    private SupplyExpansionQuote.Assessment assess(GameState state) { return SupplyExpansionQuote.assess(state, state.empires().getFirst(), new SupplyChainNeeds.Goal("research-world", supplier(state).applicationId(), "food_matrix")); }
    private GameState stock(GameState state, String material, double kg) { var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders()); var old = orders.get(material); orders.put(material, new MarketOrder(material, kg, old.demandKg(), old.pricePerKg(), old.shortcomingScore())); return state.withCommercialHubs(List.of(hub.withInventory(0, 0, orders))); }
    private GameState reload(GameState state) throws Exception { var saves = new SaveGameManager(directory); var file = saves.save("expansion", state, 1, GameClock.START_TIME.toString()); return saves.load(file.toFile()).toGameState(state.turn(), state.status()); }
}

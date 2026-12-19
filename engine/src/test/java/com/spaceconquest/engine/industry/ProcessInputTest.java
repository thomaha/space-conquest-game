package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProcessInputTest {
    @Test void ambientGasInputsRequireAConfiguredGasAndTheDeclaredPartialPressure() {
        var earthCo2 = new ProcessInput(ProcessInput.Source.AMBIENT_ATMOSPHERE,
                "carbon_dioxide_gas", 1000, 0.0003);
        var oxygen = new ProcessInput(ProcessInput.Source.AMBIENT_ATMOSPHERE, "oxygen_gas", 1);
        assertTrue(ProcessInput.environmentAvailable(false, "nitrogen_oxygen", List.of(earthCo2)));
        assertTrue(ProcessInput.environmentAvailable(false, "dense_co2", List.of(earthCo2)));
        assertTrue(ProcessInput.environmentAvailable(false, "thin_co2", List.of(earthCo2)));
        assertFalse(ProcessInput.environmentAvailable(false, "trace_co2", List.of(earthCo2)));
        assertFalse(ProcessInput.environmentAvailable(false, "hydrogen_helium", List.of(earthCo2)));
        assertEquals(0.636 * 0.0016 / 101.325,
                AtmosphericProfileCatalog.partialPressureAtm("thin_co2", "oxygen_gas"), 1e-12);
        assertTrue(ProcessInput.environmentAvailable(false, "nitrogen_oxygen", List.of(oxygen)));
        assertFalse(ProcessInput.environmentAvailable(false, "nitrogen_argon", List.of(oxygen)));
        assertTrue(ProcessInput.environmentAvailable(false, "vacuum",
                List.of(new ProcessInput(ProcessInput.Source.MARKET, "carbon", 1))));
    }

    @Test void iceExtractionAndTreatmentRequireAWorldWithoutSurfaceLiquidWater() {
        var iceMining = IndustryRecipeCatalog.find("water_ice_mining").inputSources();
        var iceTreatment = IndustryRecipeCatalog.find("ice_water_treatment").inputSources();
        assertTrue(iceMining.stream().anyMatch(input -> input.source() == ProcessInput.Source.NO_SURFACE_LIQUID_WATER));
        assertTrue(iceTreatment.stream().anyMatch(input -> input.source() == ProcessInput.Source.NO_SURFACE_LIQUID_WATER));
        assertTrue(ProcessInput.environmentAvailable(false, "nitrogen_oxygen", iceMining));
        assertTrue(ProcessInput.environmentAvailable(false, "nitrogen_oxygen", iceTreatment));
        assertFalse(ProcessInput.environmentAvailable(true, "nitrogen_oxygen", iceMining));
        assertFalse(ProcessInput.environmentAvailable(true, "nitrogen_oxygen", iceTreatment));
    }

    @Test void atmosphericAccessComesOnlyFromEachApplicationsDeclaredGasInputs() {
        var airSeparation = IndustryRecipeCatalog.find("industrial_air_separation").inputSources();
        var directCapture = IndustryRecipeCatalog.find("direct_air_capture").inputSources();
        assertTrue(ProcessInput.environmentAvailable(false, "nitrogen_oxygen", airSeparation));
        assertFalse(ProcessInput.environmentAvailable(false, "hydrogen_helium", airSeparation));
        assertTrue(airSeparation.stream().anyMatch(input -> input.materialId().equals("argon_gas")));
        assertEquals(20_000, IndustryRecipeCatalog.find("industrial_air_separation")
                .outputsKg().get("argon_gas"), 1e-8);
        assertTrue(ProcessInput.environmentAvailable(false, "nitrogen_oxygen", directCapture));
        assertFalse(ProcessInput.environmentAvailable(false, "trace_co2", directCapture));
        assertFalse(ProcessInput.environmentAvailable(false, "vacuum", directCapture));
    }

    @Test void airFedOxidationUsesAmbientOxygenWhileOrbitalAcidUsesSuppliedOxygen() {
        for (var application : List.of("molybdenite_roasting", "zinc_ore_roasting",
                "lead_concentrate_roasting", "lead_bullion_smelting", "chromate_roasting_leaching",
                "sulfuric_acid_production", "industrial_nitric_acid_synthesis",
                "zinc_oxide_production", "thermal_phosphoric_acid_production", "zinc_gallium_co_recovery",
                "spodumene_activation", "nickel_process_steam_generation", "cumene_phenol_acetone_synthesis",
                "acrylonitrile_ammoxidation", "tungsten_scrap_oxidation", "pan_oxidative_stabilization",
                "magnesium_refining")) {
            var inputs = IndustryRecipeCatalog.find(application).inputSources();
            assertTrue(inputs.stream().anyMatch(input -> input.source() == ProcessInput.Source.AMBIENT_ATMOSPHERE
                    && input.materialId().equals("oxygen_gas")), application);
            assertFalse(ProcessInput.purchased(inputs).containsKey("oxygen_gas"), application);
            assertTrue(ProcessInput.environmentAvailable(false, "nitrogen_oxygen", inputs), application);
            assertFalse(ProcessInput.environmentAvailable(false, "vacuum", inputs), application);
        }
        var orbitalAcid = IndustryRecipeCatalog.find("orbital_sulfuric_acid_production").inputSources();
        assertTrue(orbitalAcid.stream().anyMatch(input -> input.source() == ProcessInput.Source.MARKET
                && input.materialId().equals("oxygen_gas")));
        var oxygenSteelmaking = IndustryRecipeCatalog.find("alloy_steel").inputSources();
        assertTrue(ProcessInput.purchased(oxygenSteelmaking).containsKey("oxygen_gas"));
        var copperSmelting = IndustryRecipeCatalog.find("copper_smelting").inputSources();
        assertTrue(copperSmelting.stream().anyMatch(input -> input.source() == ProcessInput.Source.AMBIENT_ATMOSPHERE
                && input.materialId().equals("oxygen_gas")));
        assertTrue(copperSmelting.stream().anyMatch(input -> input.source() == ProcessInput.Source.MARKET
                && input.materialId().equals("oxygen_gas")));
    }

    @Test void directAirCaptureProducesCarbonDioxideFromAnEligibleBodyAtmosphere() {
        var facility = facility("capture", "direct_air_capture");
        var state = world(false, List.of(facility), Map.of());
        var result = execute(state, 2222.2222222222);
        assertEquals(1000, result.industryAccounts().getFirst().producedKg().get("carbon_dioxide_gas"), 1e-8);
        assertTrue(result.productionEnergyKwh().get("body") > 0);
        var vacuumPlanet = new Planet("body", "Body", "", 1e24, 9.81, SolarRadiation.AU_KM, 0,
                12742, "terrestrial", "vacuum", false, 0, List.of(), List.of(), List.of());
        var vacuumSystem = new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG,
                1392700, "Yellow", List.of(vacuumPlanet), List.of());
        var vacuumState = state.toBuilder().solarSystems(List.of(vacuumSystem)).build();
        var vacuumResult = execute(vacuumState, 2222.2222222222);
        assertTrue(vacuumResult.industryAccounts().getFirst().producedKg().isEmpty());
    }

    @Test void immutableDepositSnapshotIsSharedAcrossDerivedGameStates() {
        var deposits = List.of(deposit("deposit", "iron_ore", 100));
        var state = world(false, List.of(), Map.of()).toBuilder().geologicalDeposits(deposits).build();
        var derived = state.toBuilder().build();

        assertSame(state.geologicalDeposits(), derived.geologicalDeposits());
        assertThrows(UnsupportedOperationException.class, () -> derived.geologicalDeposits().clear());
    }

    @Test void mixedSourcesBindEachMaterialAndConsumeSeveralDepositsWithoutReadingOutputNames() {
        var inputs = List.of(new ProcessInput(ProcessInput.Source.MARKET, "carbon", 5),
                new ProcessInput(ProcessInput.Source.DEPOSIT, "iron_ore", 100),
                new ProcessInput(ProcessInput.Source.DEPOSIT, "copper_ore", 20),
                new ProcessInput(ProcessInput.Source.SURFACE_LIQUID_WATER, "purified_water", 30));
        var deposits = new LinkedHashMap<String, GeologicalDeposit>();
        deposits.put("a", deposit("a", "iron_ore", 40)); deposits.put("b", deposit("b", "iron_ore", 60));
        deposits.put("c", deposit("c", "copper_ore", 10));
        assertEquals(Map.of("carbon", 5.0), ProcessInput.purchased(inputs));
        assertEquals(0, ProcessInput.maximumBatches(world(false, List.of(), Map.of()), "body", inputs, deposits.values()));
        assertEquals(.5, ProcessInput.maximumBatches(world(true, List.of(), Map.of()), "body", inputs, deposits.values()));
        var before = Map.copyOf(deposits);
        assertThrows(IllegalArgumentException.class, () -> ProcessInput.consumeDeposits(deposits, "body", inputs, -1));
        assertThrows(IllegalStateException.class, () -> ProcessInput.consumeDeposits(deposits, "body", inputs, 1));
        assertEquals(before, deposits);
        ProcessInput.consumeDeposits(deposits, "body", inputs, .5);
        assertEquals(0, deposits.get("a").remainingVolumeKg()); assertEquals(50, deposits.get("b").remainingVolumeKg());
        assertEquals(0, deposits.get("c").remainingVolumeKg());
    }

    @Test void competingFactoriesCannotConsumeTheSameDepositOrProduceBeyondItsActualInput() {
        var mines = List.of(facility("a", "mining_outpost"), facility("b", "mining_outpost"));
        var state = world(true, mines, Map.of()).toBuilder()
                .geologicalDeposits(List.of(deposit("a", "iron_ore", 40), deposit("b", "iron_ore", 60),
                        new GeologicalDeposit("hidden", "body", "iron_ore", 1000, 1000, 1, false, ""),
                        new GeologicalDeposit("offworld", "mars", "iron_ore", 1000, 1000, 1, true, "owner"))).build();
        var result = execute(state, 12000);
        assertEquals(100, result.industryAccounts().stream().mapToDouble(a -> a.producedKg().getOrDefault("iron_ore", 0.0)).sum(), 1e-8);
        assertEquals(0, result.deposits().stream().filter(d -> d.id().equals("a") || d.id().equals("b"))
                .mapToDouble(GeologicalDeposit::remainingVolumeKg).sum(), 1e-8);
        assertEquals(1000, result.deposits().stream().filter(d -> d.id().equals("hidden"))
                .findFirst().orElseThrow().remainingVolumeKg(), 1e-8);
        assertEquals(1000, result.deposits().stream().filter(d -> d.id().equals("offworld"))
                .findFirst().orElseThrow().remainingVolumeKg(), 1e-8);
        var miningInputs = IndustryRecipeCatalog.find("mining_outpost").inputSources();
        assertEquals(0, ProcessInput.maximumBatches(state, "body", miningInputs, result.deposits()));

        var nextDay = state.toBuilder().empires(result.empires()).corporations(result.corporations())
                .commercialHubs(result.hubs()).marketAccounts(result.marketAccounts())
                .geologicalDeposits(result.deposits()).industryAccounts(result.industryAccounts())
                .businessLedger(result.businessLedger()).build();
        var exhausted = execute(nextDay, 12000);
        assertEquals(0, exhausted.industryAccounts().stream().mapToDouble(a -> a.producedKg().getOrDefault("iron_ore", 0.0)).sum(), 1e-8);
        assertTrue(result.productionEnergyKwh().get("body") > 0);
        assertTrue(exhausted.productionEnergyKwh().isEmpty());
    }

    @Test void iceTreatmentAccountsForUnprocessedIceAndElectrolysisScalesAllProductsAndEnergy() {
        var iceState = world(false, List.of(facility("work", "ice_water_treatment")), Map.of());
        iceState = iceState.toBuilder().industryAccounts(List.of(IndustryAccount.empty("work")
                .withInputStockKg(Map.of("water_ice", 500.0)))).build();
        var ice = execute(iceState, 75);
        var receipt = ice.industryAccounts().getFirst();
        assertEquals(475, receipt.producedKg().getOrDefault("purified_water", 0.0), 1e-8, receipt.toString());
        assertEquals(25, receipt.producedKg().get("water_ice"), 1e-8);
        assertEquals(25, ice.hubs().getFirst().activeOrders().get("water_ice").supplyKg(), 1e-8);
        assertEquals(75, ice.productionEnergyKwh().get("body"), 1e-8);
        var gasState = world(false, List.of(facility("work", "water_electrolysis")), Map.of());
        gasState = gasState.toBuilder().industryAccounts(List.of(IndustryAccount.empty("work")
                .withInputStockKg(Map.of("purified_water", 500.0)))).build();
        var gas = execute(gasState, 3050);
        assertEquals(IndustryRecipeCatalog.find("water_electrolysis").outputsKg().get("hydrogen_gas") * .5, gas.industryAccounts().getFirst().producedKg().get("hydrogen_gas"), 1e-8);
        assertEquals(IndustryRecipeCatalog.find("water_electrolysis").outputsKg().get("oxygen_gas") * .5, gas.industryAccounts().getFirst().producedKg().get("oxygen_gas"), 1e-8);
        assertEquals(3050, gas.productionEnergyKwh().get("body"), 1e-8);
    }

    @Test void sourcePresenceControlsTheSameProcessOnWetAndDryBodies() {
        var facility = facility("arbitrary_facility_name", "surface_water_treatment");
        var dry = execute(world(false, List.of(facility), Map.of()), .4);
        assertTrue(dry.industryAccounts().getFirst().producedKg().isEmpty());
        assertTrue(dry.productionEnergyKwh().isEmpty());
        var wet = execute(world(true, List.of(facility), Map.of()), .4);
        assertEquals(1000, wet.industryAccounts().getFirst().producedKg().get("purified_water"), 1e-8);
    }

    @Test void installedParallelLinesScaleStaffingResidenceLimitsAndRetainedStorage() throws Exception {
        var equipment = new ProductionEquipment("parallel", "ALLOYING", 1e9, 10, "industrial_worker", 0, 1, 2);
        assertEquals(.5, equipment.staffedFraction(10)); assertEquals(1, equipment.staffedFraction(20));
        var fast = new ProductionEquipment("parallel", "ALLOYING", 1e9, 10, "industrial_worker", 1, 1, 2);
        var factory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("work", "body", "alloy_steel", "corp", IndustrialFacility.PRIVATE_CORPORATE, 1, 0, "industrial_worker", false, 0, fast));
        assertEquals(2, ProductionWork.quote(world(true, List.of(factory), Map.of()), factory, 0).batchesPerDay(), 1e-8);
        var mapper = new ObjectMapper(); assertEquals(fast, mapper.readValue(mapper.writeValueAsBytes(fast), ProductionEquipment.class));
        var base = ProductionWork.initialEquipment("graphite_purification");
        var parallel = new ProductionEquipment(base.id(), base.processType(), base.workUnitsPerDay(), base.referenceOperators(), base.operatorProfession(), 0, 1, 2);
        var refinery = new IndustrialFacility("work", "body", "graphite_purification", "corp", IndustrialFacility.PRIVATE_CORPORATE, 1, 20, "industrial_worker", false, 0, parallel);
        var singleLine = new IndustrialFacility("single", "body", "graphite_purification", "corp", IndustrialFacility.PRIVATE_CORPORATE, 1, 20, "industrial_worker", false, 0, base);
        var process = IndustryRecipeCatalog.find("graphite_purification").refineryProcess();
        assertEquals(2 * process.storageCapacityKg(singleLine), process.storageCapacityKg(refinery));
    }

    private GeologicalDeposit deposit(String id, String material, double mass) {
        return new GeologicalDeposit(id, "body", material, mass, mass, 1, true, "corp");
    }
    private IndustrialFacility facility(String id, String application) {
        var equipment = ProductionWork.initialEquipment(application);
        return com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(id, "body", application, "corp", IndustrialFacility.PRIVATE_CORPORATE, 1,
                equipment.referenceOperators(), equipment.operatorProfession(), false, 0));
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, double energy) {
        var workers = new HashMap<String, Integer>(); var budgets = new HashMap<String, ProductionWork.EnergyBudget>();
        state.industrialFacilities().forEach(f -> { workers.put(f.id(), f.allocatedWorkers()); budgets.put(f.id(), new ProductionWork.EnergyBudget(energy, 0)); });
        return new IndustryMarketProcessor().process(state, workers, Map.of(), workers, budgets);
    }
    private GameState world(boolean wet, List<IndustrialFacility> facilities, Map<String, Double> stock) {
        var orders = new HashMap<String, MarketOrder>();
        for (String id : List.of("water_ice", "purified_water", "oxygen_gas", "hydrogen_gas", "iron_ore", "steel", "carbon_dioxide_gas"))
            orders.put(id, new MarketOrder(id, stock.getOrDefault(id, 0.0), 1e6, 1, 0));
        var planet = new Planet("body", "Body", "", 1e24, 9.81, SolarRadiation.AU_KM, 0, 12742, "terrestrial", "breathable", wet, wet ? 1 : 0, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG, 1392700, "Yellow", List.of(planet), List.of());
        return GameState.builder().solarSystems(List.of(system)).industrialFacilities(facilities)
                .empires(List.of(new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of("sol"), List.of(), Map.of(),
                        List.of("industrial_production", "electricity", "surface_water_treatment", "ice_water_treatment", "water_electrolysis", "mining_outpost", "pyro_iron_smelting", "alloy_steel", "atmospheric_gas_capture", "direct_air_capture"), List.of())))
                .corporations(List.of(new Corporation("corp", "Corp", "owner", "body", "AGRICULTURE", 1e6, List.of(), List.of(), List.of())))
                .commercialHubs(List.of(new CommercialHub("hub", "body", 0, 1e9, stock.values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e6))).build();
    }
}

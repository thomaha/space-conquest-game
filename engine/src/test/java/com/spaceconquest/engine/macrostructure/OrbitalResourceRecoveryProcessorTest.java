package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.HouseholdWellbeing;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalResourceRecoveryProcessorTest {
    @Test
    void industrialVaporAndReductionGasProductsAreTypedForOrbitalCapture() throws Exception {
        var materials = DataModelLoader.loadMaterials().stream()
                .collect(java.util.stream.Collectors.toMap(com.spaceconquest.engine.Material::id, material -> material));
        var recipes = com.spaceconquest.engine.industry.IndustryRecipeCatalog.allDefinedRecipes();
        var expectedSources = Map.of(
                "kiln_water_vapor", "cement_clinker_production",
                "nickel_process_steam", "nickel_process_steam_generation",
                "zirconium_reduction_residue", "zirconium_hafnium_reduction");
        for (var entry : expectedSources.entrySet()) {
            assertTrue(materials.get(entry.getKey()).isGas(), entry.getKey() + " must be recognized as a gas");
            assertTrue(recipes.stream().anyMatch(recipe -> recipe.applicationId().equals(entry.getValue())
                            && recipe.outputsKg().containsKey(entry.getKey())),
                    entry.getValue() + " must emit " + entry.getKey() + " through its recipe");
        }
    }

    @Test
    void orbitalReclamationCapturesSteamWaterVaporAndArgonWithoutBuyers() throws Exception {
        var scenario = gasCaptureScenario(0);
        String facilityId = OrbitalFactoryFacilityProcessor.facilityId(scenario.smelterModule().id());
        var products = Map.of("kiln_water_vapor", 100.0, "nickel_process_steam", 150.0,
                "zirconium_reduction_residue", 250.0);
        var lots = products.entrySet().stream().map(entry -> new OreLot(entry.getKey(), "fixture:gas-products",
                entry.getValue(), OreAssay.standard(entry.getKey()))).toList();
        var fixtureStock = new IndustryAccount(facilityId, products, Map.of(), Map.of(), 0, 0, 0, 0, 0, 0)
                .withOreInventory(new OreInventory(lots)).withOperatingCash(1e12);
        var accounts = scenario.state().industryAccounts().stream()
                .filter(account -> !facilityId.equals(account.facilityId()))
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
        accounts.add(fixtureStock);
        var state = scenario.state().withIndustryAccounts(accounts);

        var result = new IndustryMarketProcessor().process(state, Map.of(), Map.of(), Map.of());

        var captured = account(result, scenario.smelterModule());
        assertEquals(products.values().stream().mapToDouble(Double::doubleValue).sum(),
                captured.capturedKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-3);
        assertTrue(captured.unsoldStockKg().isEmpty(), "the online orbital module should capture each gas without a buyer");
        products.forEach((id, kg) -> assertEquals(kg, hub(result, scenario.stationId()).activeOrders().get(id).supplyKg(), 1e-3));
    }

    private record GasCaptureScenario(GameState state, String stationId,
                                     com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe smelting,
                                     com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe sabatier,
                                     StationModule smelterModule, StationModule sabatierModule,
                                     Map<String, Integer> workers,
                                     Map<String, com.spaceconquest.engine.industry.ProductionWork.EnergyBudget> energy) {}
    private record HighThroughputTickScenario(SpaceConquestEngine engine, String stationId,
                                               String facilityId, StationModule recoveryModule,
                                               Map<String, Double> gasOutputs) {}

    @Test void dailyTickPowersAndStaffsIndustrialGasRecoveryBeforeCollectingBacklog() {
        var engine = SpaceConquestEngine.fromSolScenario();
        var opening = engine.getGameState();
        String stationId = "industrial_gas_tick_station";
        String moduleId = "copper_smelter";
        String facilityId = OrbitalFactoryFacilityProcessor.facilityId(moduleId);
        var control = new StationModule("control", "Station control", StationModule.TYPE_CONTROL,
                1, 1_000, 0, 0, Map.of(), "technician", 0, true);
        var solar = ShipyardTechnology.stationModuleTemplate("orbital_solar_array").module();
        var recovery = ShipyardTechnology.stationModuleTemplate("orbital_gas_reclamation_module").module();
        var lifeSupport = ShipyardTechnology.stationModuleTemplate("orbital_life_support").module();
        var radio = com.spaceconquest.engine.ship.SensorModuleCatalog.stationModule(
                com.spaceconquest.engine.ship.SensorModuleCatalog.BASIC);
        var factoryDesign = OrbitalFactoryModuleDesign.create("orbital_copper_smelting");
        var productiveFactory = factoryDesign.module(moduleId);
        var idleFactory = new StationModule(productiveFactory.id(), productiveFactory.name(), productiveFactory.type(),
                productiveFactory.slotSize(), productiveFactory.dryMassKg(), productiveFactory.powerDrawKw(),
                productiveFactory.powerOutputKw(), productiveFactory.powerStorageCapacityKwh(),
                productiveFactory.materialInputs(), productiveFactory.workforceProfessionId(), 0, true, 0, 0,
                productiveFactory.cargoCapacityKg(), productiveFactory.fuelStorageCapacityKg(),
                productiveFactory.habitationSupportCapacity(), productiveFactory.foodProductionCapacityKgPerDay(),
                productiveFactory.cultivationFacilityCapacitySlots(), productiveFactory.resourceRecovery(),
                productiveFactory.combatModule(), productiveFactory.combatDamage(), productiveFactory.powerFuelMaterialId(),
                productiveFactory.powerFuelKgPerDay(), productiveFactory.productionApplicationId());
        var station = new OrbitalStation(stationId, "Industrial gas recovery test", "sol", "earth",
                "terran_confederation", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40,
                List.of(control, solar, recovery, lifeSupport, idleFactory, radio), Map.of(), 0, 0, 0, 0, 100, 100,
                "steel", 0, true, List.of(new Population("human", Map.of(25, 600L))));
        var relayControl = new StationModule("relay-control", "Relay command core", StationModule.TYPE_CONTROL,
                1, 1_000, 0, 0, Map.of(), "technician", 1, true, 1, 0);
        var relay = new OrbitalStation("command_relay", "Manned command relay", "sol", "earth",
                "terran_confederation", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5,
                List.of(relayControl, com.spaceconquest.engine.ship.SensorModuleCatalog.stationModule(
                        com.spaceconquest.engine.ship.SensorModuleCatalog.BASIC)), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true,
                List.of(new Population("human", Map.of(25, 10L))));
        var gas = new OreInventory(List.of(new OreLot("carbon_dioxide_gas", "process:smelter",
                1_500, OreAssay.standard("carbon_dioxide_gas"))));
        var account = new IndustryAccount(facilityId, Map.of("carbon_dioxide_gas", 1_500.0),
                Map.of(), Map.of(), 0, 0, 0, 0, 0, 0).withOreInventory(gas).withOperatingCash(1e9);
        var hub = new CommercialHub("industrial_gas_tick_market", stationId, 0,
                10_000, 504, 10, Map.of(
                "carbon_dioxide_gas", new MarketOrder("carbon_dioxide_gas", 0, 0, 1, 0),
                "oxygen_gas", new MarketOrder("oxygen_gas", 504, 0, 1, 0)));
        var households = List.of(
                new HouseholdAccount(stationId, "sol", "terran_confederation", "human",
                        "industrial_worker", 590, 1e9, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                        HouseholdWellbeing.healthy(), HouseholdEmployment.none()),
                new HouseholdAccount(stationId, "sol", "terran_confederation", "human",
                        "technician", 10, 1e9, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                        HouseholdWellbeing.healthy(), HouseholdEmployment.none()));
        var marketAccounts = new java.util.ArrayList<>(opening.marketAccounts());
        marketAccounts.add(new MarketAccount(hub.id(), 1e9));
        var state = opening.toBuilder().orbitalStations(List.of(station, relay))
                .empires(withTreasury(opening.empires(), "terran_confederation", 1e12))
                .fleets(List.of()).independentShips(List.of())
                .commercialHubs(java.util.stream.Stream.concat(opening.commercialHubs().stream(), java.util.stream.Stream.of(hub)).toList())
                .industryAccounts(List.of(account)).industrialFacilities(List.of())
                .householdAccounts(java.util.stream.Stream.concat(opening.householdAccounts().stream(), households.stream()).toList())
                .marketAccounts(marketAccounts).build();
        assertTrue(CommandLinkCoverage.canReceiveStationOrders(state, station));
        state = state.toBuilder().orbitalStations(List.of(station)).build();
        assertFalse(CommandLinkCoverage.canReceiveStationOrders(state, station),
                "The autonomous factory station loses its command relay");
        state = new OrbitalFactoryFacilityProcessor().synchronize(state);
        engine.applyGameState(state);

        engine.stepTurn();

        var next = engine.getGameState();
        var nextStation = next.orbitalStations().stream().filter(item -> item.id().equals(stationId)).findFirst().orElseThrow();
        var paidRecovery = nextStation.modules().stream().filter(item -> recovery.id().equals(item.id())).findFirst().orElseThrow();
        var paidLifeSupport = nextStation.modules().stream().filter(item -> lifeSupport.id().equals(item.id())).findFirst().orElseThrow();
        var recovered = next.industryAccounts().stream().filter(item -> facilityId.equals(item.facilityId())).findFirst().orElseThrow();
        var nextHub = next.commercialHubs().stream().filter(item -> hub.id().equals(item.id())).findFirst().orElseThrow();
        assertTrue(nextStation.currentPowerGenerationKw() > 0, "the solar array must supply the station");
        assertEquals(10, paidRecovery.paidWorkers(), "the recovery module must receive its daily payroll");
        assertEquals(6, paidLifeSupport.paidWorkers(), "life support must be staffed separately");
        assertTrue(paidRecovery.isOnline());
        assertEquals(900, recovered.capturedKg().get("carbon_dioxide_gas"), 1e-3,
                "100 kg is sold to the local market and 900 kg is retained after demand settlement");
        assertEquals(500, recovered.unsoldStockKg().get("carbon_dioxide_gas"), 1e-3);
        assertEquals(1_000, nextHub.activeOrders().get("carbon_dioxide_gas").supplyKg(), 1e-3);
        assertEquals(600, nextStation.storedCargoKg().get("carbon_dioxide_gas"), 1e-3,
                "life support captures breathing exhaust into station cargo, independently of industrial recovery");
    }

    @Test void gameTicksCollectHouseholdWastewaterPayLifeSupportAndRunTheFarmOnTheNextDay() {
        var engine = SpaceConquestEngine.fromSolScenario();
        var opening = engine.getGameState();
        String stationId = "recovery_tick_station";
        var control = new StationModule("control", "Station control", StationModule.TYPE_CONTROL,
                1, 1_000, 0, 0, Map.of(), "technician", 0, true);
        var habitation = ShipyardTechnology.stationModuleTemplate("orbital_habitation_block").module()
                .withId("habitation");
        var lifeSupport = ShipyardTechnology.stationModuleTemplate("orbital_life_support").module();
        var food = ShipyardTechnology.stationModuleTemplate("orbital_food_production").module();
        var gasStorage = new StationModule("gas_storage", "Cabin gas reserve", StationModule.TYPE_STORAGE,
                1, 10_000, 0, 0, Map.of(), "technician", 0, true, 0, 0, 40_000, 0, 0);
        var station = new OrbitalStation(stationId, "Recovery test station", "sol", "earth",
                "terran_confederation", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 80,
                List.of(control, habitation, lifeSupport, food, gasStorage,
                        solarModule("solar_1"), solarModule("solar_2")),
                Map.of("nitrogen_gas", 10_000.0, "oxygen_gas", 18_000.0),
                0, 0, 100, 100, 100, 100,
                "steel", 1, true, List.of(new Population("human", Map.of(25, 600L))),
                null, null, OreInventory.empty(), Map.of());
        var facility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "recovery_tick_farm", stationId, "fully_automated_hydroponic_growth_arrays", "terran_confederation",
                IndustrialFacility.PUBLIC_STATE, 1, 4, "farmer", false, 0));
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(facility.applicationId());
        var orders = new java.util.HashMap<String, MarketOrder>();
        var deliveredWater = new OreInventory(List.of(new OreLot("purified_water", "delivered:station",
                240, OreAssay.standard("purified_water"))));
        orders.put("purified_water", new MarketOrder("purified_water", 240, 0, .1, 0, deliveredWater));
        orders.put("household_wastewater", new MarketOrder("household_wastewater", 0, 0, .1, 0));
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 0, 2, 0));
        double stored = 240;
        for (var input : recipe.inputsKg().keySet()) {
            if (input.equals("purified_water") || input.equals("nitrates")) continue;
            if (input.equals("carbon_dioxide_gas")) {
                double capturedSmelterGasKg = 8_800;
                var capturedGas = new OreInventory(List.of(new OreLot(input,
                        "process:orbital_copper_smelting", capturedSmelterGasKg, OreAssay.standard(input))));
                orders.put(input, new MarketOrder(input, capturedSmelterGasKg, 0, 1, 0, capturedGas));
                stored += capturedSmelterGasKg;
            } else {
                orders.put(input, new MarketOrder(input, 10_000, 0, 1, 0));
                stored += 10_000;
            }
        }
        orders.put("oxygen_gas", new MarketOrder("oxygen_gas", 0, 10_000, 1, 0));
        var hub = new CommercialHub("recovery_tick_hub", stationId, 0, 1_000_000, stored, 10, orders);
        var farmOre = new OreInventory(List.of(
                new OreLot("agricultural_biomass", "farm", 300, OreAssay.standard("agricultural_biomass")),
                new OreLot("cultivation_residue", "farm", 206.6, OreAssay.standard("cultivation_residue"))));
        var farmAccount = new IndustryAccount(facility.id(), Map.of("agricultural_biomass", 300.0,
                "cultivation_residue", 206.6), Map.of(), Map.of(), 0, 0, 0, 0, 0, 0)
                .withOreInventory(farmOre).withOperatingCash(1_000_000);
        var technologies = new java.util.HashSet<String>();
        opening.empires().stream().filter(empire -> empire.id().equals("terran_confederation"))
                .findFirst().orElseThrow().unlockedTechIds().forEach(technologies::add);
        technologies.addAll(List.of("industrial_production", "electricity", "computers", "robotics",
                "hydroponic_growth_arrays", "automated_biosphere_macro_farms", "supply_chain_automation",
                "fully_automated_hydroponic_growth_arrays"));
        var empires = opening.empires().stream().map(empire -> empire.id().equals("terran_confederation")
                ? new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(),
                1_000_000_000, empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(),
                empire.systemGovernorAssignments(), List.copyOf(technologies), empire.activeShipDesignIds())
                : empire).toList();
        var householdSavings = List.of("farmer", "technician", "industrial_worker", "unemployed").stream()
                .map(profession -> new HouseholdAccount(stationId, "sol", "terran_confederation", "human",
                        profession, 0, 1_000_000, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                        HouseholdWellbeing.healthy(), HouseholdEmployment.none())).toList();
        var marketAccounts = new java.util.ArrayList<>(opening.marketAccounts());
        marketAccounts.add(new MarketAccount(hub.id(), 1_000_000_000));
        var powerGrids = new java.util.ArrayList<>(opening.powerGrids());
        powerGrids.add(new com.spaceconquest.engine.industry.PowerGridState(stationId, 0, 0, 0,
                1_000_000, 1_000_000, false));
        var ready = opening.toBuilder().empires(empires)
                .orbitalStations(java.util.stream.Stream.concat(opening.orbitalStations().stream(), java.util.stream.Stream.of(station)).toList())
                .commercialHubs(java.util.stream.Stream.concat(opening.commercialHubs().stream(), java.util.stream.Stream.of(hub)).toList())
                .industrialFacilities(java.util.stream.Stream.concat(opening.industrialFacilities().stream(), java.util.stream.Stream.of(facility)).toList())
                .industryAccounts(java.util.stream.Stream.concat(opening.industryAccounts().stream(), java.util.stream.Stream.of(farmAccount)).toList())
                .householdAccounts(java.util.stream.Stream.concat(opening.householdAccounts().stream(), householdSavings.stream()).toList())
                .marketAccounts(marketAccounts).powerGrids(powerGrids).build();
        engine.applyGameState(ready);

        engine.stepTurn();
        var firstDay = engine.getGameState();
        var firstHub = firstDay.commercialHubs().stream().filter(item -> item.id().equals(hub.id())).findFirst().orElseThrow();
        var paidLifeSupport = firstDay.orbitalStations().stream().filter(item -> item.id().equals(stationId)).findFirst().orElseThrow()
                .modules().stream().filter(module -> module.resourceRecovery() != null).findFirst().orElseThrow();
        assertTrue(paidLifeSupport.paidWorkers() > 0);
        assertTrue(firstDay.householdAccounts().stream().filter(account -> stationId.equals(account.bodyId()))
                .mapToDouble(account -> account.water().purchasedKg()).sum() > 0);
        assertTrue(firstHub.activeOrders().get("purified_water").oreInventory().lots().stream()
                .anyMatch(lot -> lot.originId().equals("household:water") && lot.massKg() > 0));
        assertTrue(firstHub.activeOrders().get("nitrates").supplyKg() > 0);

        double waterBeforeSecondDay = firstHub.activeOrders().get("purified_water").supplyKg();
        engine.stepTurn();
        var secondDay = engine.getGameState();
        var secondHub = secondDay.commercialHubs().stream().filter(item -> item.id().equals(hub.id())).findFirst().orElseThrow();
        var secondFarm = secondDay.industryAccounts().stream().filter(account -> account.facilityId().equals(facility.id())).findFirst().orElseThrow();
        double householdWater = secondDay.householdAccounts().stream().filter(account -> stationId.equals(account.bodyId()))
                .mapToDouble(account -> account.water().purchasedKg()).sum();
        double recoveredWastewater = Math.min(100, householdWater * .8) * .98;
        double withoutFarmUse = waterBeforeSecondDay - householdWater + recoveredWastewater;
        assertTrue(secondFarm.farmingState().cultivatedBatches() > 0,
                "fully automated farm should run when the station needs food and local inputs are available");
        assertTrue(secondHub.activeOrders().get("purified_water").supplyKg() < withoutFarmUse,
                "household and industrial water use should reduce the amount left at the market");

        verifyMonthlyWaterBalance(engine, stationId, hub.id(),
                secondHub.activeOrders().get("purified_water").supplyKg(), householdWater);
    }

    private void verifyMonthlyWaterBalance(SpaceConquestEngine engine, String stationId, String hubId,
                                           double waterAtDayTwo, double householdWaterAtDayTwo) {
        for (int day = 3; day <= 30; day++) engine.stepTurn();
        var month = engine.getGameState();
        var monthHub = month.commercialHubs().stream().filter(item -> item.id().equals(hubId)).findFirst().orElseThrow();
        double monthHouseholdWater = month.householdAccounts().stream().filter(account -> stationId.equals(account.bodyId()))
                .mapToDouble(account -> account.water().purchasedKg()).sum();
        assertTrue(monthHub.activeOrders().get("purified_water").supplyKg() < waterAtDayTwo,
                "household, farm and life-support use should reduce market water stock without new deliveries");
        assertTrue(monthHouseholdWater < householdWaterAtDayTwo,
                "recovery reduces water losses but cannot replace water deliveries indefinitely");
    }

    @Test void recoveredWaterAndNutrientsSupplyTheFarmOnTheFollowingProductionCycle() {
        var lifeSupport = ShipyardTechnology.stationModuleTemplate("orbital_life_support").module()
                .withPayroll(6, 0);
        var food = ShipyardTechnology.stationModuleTemplate("orbital_food_production").module();
        var station = station(List.of(lifeSupport, food));
        var farm = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "farm", station.id(), "hydroponic_growth_arrays", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 4, "farmer", false, 0));
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(farm.applicationId());
        var orders = new java.util.HashMap<String, MarketOrder>();
        double initialStoredWeight = 96;
        for (var input : recipe.inputsKg().keySet()) {
            if (input.equals("purified_water") || input.equals("nitrates")) continue;
            orders.put(input, new MarketOrder(input, 10_000, 0, 1, 0));
            initialStoredWeight += 10_000;
        }
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 1_000, 2, 0));
        var wastewater = new OreInventory(List.of(new OreLot("household_wastewater", "household",
                96, OreAssay.standard("household_wastewater"))));
        orders.put("household_wastewater", new MarketOrder("household_wastewater", 96, 0, .1, 0, wastewater));
        var hub = new CommercialHub("station-hub", station.id(), 0, 100_000, initialStoredWeight, 10, orders);
        var organicStock = Map.of("agricultural_biomass", 300.0, "cultivation_residue", 206.6);
        var organicLots = new OreInventory(List.of(
                new OreLot("agricultural_biomass", "farm", 300, OreAssay.standard("agricultural_biomass")),
                new OreLot("cultivation_residue", "farm", 206.6, OreAssay.standard("cultivation_residue"))));
        var farmAccount = new IndustryAccount(farm.id(), organicStock, Map.of(), Map.of(), 0, 0,
                0, 0, 0, 0).withOreInventory(organicLots).withOperatingCash(1_000_000);
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of("sol"), List.of(), Map.of(), List.of("industrial_production", "electricity",
                "computers", "robotics", "hydroponic_growth_arrays", "automated_biosphere_macro_farms",
                "supply_chain_automation", "fully_automated_hydroponic_growth_arrays"), List.of());
        var state = GameState.builder().turn(3).empires(List.of(owner)).orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).industrialFacilities(List.of(farm))
                .industryAccounts(List.of(farmAccount)).build();

        var recovered = new OrbitalResourceRecoveryProcessor().process(state);
        var readyHub = recovered.commercialHubs().getFirst();
        assertTrue(readyHub.activeOrders().get("purified_water").supplyKg() > 0);
        assertTrue(readyHub.activeOrders().get("nitrates").supplyKg() > 0);
        assertTrue(com.spaceconquest.engine.industry.IndustryRecipeCatalog.isUnlocked(recovered, farm, owner));
        assertTrue(com.spaceconquest.engine.industry.FacilityManufacturingCapacity.canOperate(recovered, farm));
        var farmQuote = com.spaceconquest.engine.industry.ProductionWork.quote(recovered, farm, 4);
        assertTrue(farmQuote.batchesPerDay() > 0, farmQuote.blocker());
        var nextCycle = new IndustryMarketProcessor().process(recovered,
                Map.of(farm.id(), 4), Map.of(farm.id(), 0.0), Map.of(farm.id(), 4));

        var usedHub = nextCycle.hubs().getFirst();
        assertTrue(usedHub.activeOrders().get("purified_water").supplyKg()
                < readyHub.activeOrders().get("purified_water").supplyKg());
        assertTrue(usedHub.activeOrders().get("nitrates").supplyKg()
                < readyHub.activeOrders().get("nitrates").supplyKg());
        var usedFarm = nextCycle.industryAccounts().getFirst();
        assertTrue(usedFarm.farmingState().cultivatedBatches() > 0);
        assertEquals(usedFarm.farmingState().cultivatedBatches() * recipe.inputsKg().get("purified_water"),
                readyHub.activeOrders().get("purified_water").supplyKg()
                        - usedHub.activeOrders().get("purified_water").supplyKg(), 1e-6);
        assertEquals(usedFarm.farmingState().cultivatedBatches() * recipe.inputsKg().get("nitrates"),
                readyHub.activeOrders().get("nitrates").supplyKg()
                        - usedHub.activeOrders().get("nitrates").supplyKg(), 1e-6);
    }

    @Test void orbitalHydroponicsUsesCopperSmelterCarbonDioxideAndReturnsOxygenToTheStation() {
        String application = "fully_automated_hydroponic_growth_arrays";
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(application);
        var food = ShipyardTechnology.stationModuleTemplate("orbital_food_production").module();
        var station = station(List.of(food));
        var gasRecovery = ShipyardTechnology.stationModuleTemplate("orbital_gas_reclamation_module")
                .module().withPayroll(10, 0);
        var stationWithGasRecovery = station(List.of(food, gasRecovery));
        var farm = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "orbital-farm", station.id(), application, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 0, "farmer", false, 0));
        var orders = new java.util.HashMap<String, MarketOrder>();
        double storedKg = 0;
        for (var input : recipe.inputsKg().entrySet()) {
            double quantity = input.getValue();
            OreInventory inventory = OreInventory.empty();
            if (input.getKey().equals("carbon_dioxide_gas")) {
                inventory = new OreInventory(List.of(new OreLot(input.getKey(),
                        "process:orbital_copper_smelting", quantity, OreAssay.standard(input.getKey()))));
            }
            orders.put(input.getKey(), new MarketOrder(input.getKey(), quantity, 0, 1, 0, inventory));
            storedKg += quantity;
        }
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, kg * 2, 4, 0)));
        var hub = new CommercialHub("orbital-farm-market", station.id(), 0, 100_000,
                storedKg, 10, orders);
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1_000_000, 0,
                List.of(), List.of(), Map.of(), List.of("industrial_production", "electricity", "computers",
                "robotics", "hydroponic_growth_arrays", "supply_chain_automation",
                "fully_automated_hydroponic_growth_arrays"), List.of());
        var priorCrop = new com.spaceconquest.engine.industry.FarmingState(application, 0, 26, 0.05);
        var state = GameState.builder().turn(27).empires(List.of(owner)).orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).industrialFacilities(List.of(farm))
                .industryAccounts(List.of(IndustryAccount.empty(farm.id()).withOperatingCash(1_000_000)
                        .withFarmingState(priorCrop)))
                .marketAccounts(List.of(new MarketAccount(hub.id(), 1_000_000))).build();

        var processor = new IndustryMarketProcessor();
        var withoutCapture = processor.process(state, Map.of(farm.id(), 1000), Map.of(), Map.of(farm.id(), 0));
        assertEquals(0, withoutCapture.hubs().getFirst().activeOrders().get("oxygen_gas").supplyKg(), 1e-8);
        state = state.toBuilder().orbitalStations(List.of(stationWithGasRecovery)).build();
        var result = processor.process(state, Map.of(farm.id(), 1000),
                Map.of(), Map.of(farm.id(), 0));

        var account = result.industryAccounts().getFirst();
        var stationHub = result.hubs().getFirst();
        assertTrue(account.producedKg().getOrDefault("oxygen_gas", 0.0) > 0);
        assertTrue(stationHub.activeOrders().get("oxygen_gas").supplyKg() <= 1_000.0);
        assertTrue(stationHub.activeOrders().get("carbon_dioxide_gas").supplyKg()
                < recipe.inputsKg().get("carbon_dioxide_gas"));
        assertTrue(stationHub.activeOrders().get("oxygen_gas").supplyKg() > 0);
    }

    @Test void capturedIndustrialCarbonDioxideFeedsSabatierFromTheSameStationMarket() throws Exception {
        var scenario = gasCaptureScenario(0);
        var result = processGasCaptureScenario(scenario);
        var smelterAccount = account(result, scenario.smelterModule());
        var sabatierAccount = account(result, scenario.sabatierModule());
        var finalHub = hub(result, scenario.stationId());
        assertTrue(smelterAccount.producedKg().getOrDefault("carbon_dioxide_gas", 0.0) > 0);
        assertFalse(smelterAccount.soldKg().containsKey("carbon_dioxide_gas"));
        assertEquals(1_000, smelterAccount.capturedKg().get("carbon_dioxide_gas"), 1e-3);
        assertEquals(0, smelterAccount.salesCredits(), 1e-8,
                "Capturing gas without a buyer does not create sale revenue");
        assertTrue(smelterAccount.unsoldStockKg().getOrDefault("carbon_dioxide_gas", 0.0) > 0,
                "Gas above the reclamation module's daily capacity remains at the producing facility");
        assertTrue(smelterAccount.producedKg().getOrDefault("sulfur_dioxide_gas", 0.0) > 0);
        assertTrue(smelterAccount.unsoldStockKg().getOrDefault("sulfur_dioxide_gas", 0.0) > 0,
                "The same capture capacity is shared across gaseous coproducts");
        assertEquals(scenario.sabatier().outputsKg().get("purified_water"),
                sabatierAccount.producedKg().get("purified_water"), 1e-3);
        assertEquals(scenario.sabatier().outputsKg().get("hydrogen_gas"),
                sabatierAccount.producedKg().get("hydrogen_gas"), 1e-3,
                "the recovered excess hydrogen should reach the normal production account");
        assertEquals(395, finalHub.activeOrders().get("carbon_dioxide_gas").supplyKg(), 1e-3);
        assertEquals(scenario.sabatier().outputsKg().get("purified_water"),
                finalHub.activeOrders().get("purified_water").supplyKg(), 1e-3);

        var nextDayState = scenario.state().toBuilder().empires(result.empires()).commercialHubs(result.hubs())
                .industryAccounts(result.industryAccounts()).marketAccounts(result.marketAccounts()).build();
        var nextDay = new IndustryMarketProcessor().process(nextDayState, Map.of(), Map.of(), Map.of());
        assertEquals(1_000, account(nextDay, scenario.smelterModule()).capturedKg()
                .get("carbon_dioxide_gas"), 1e-3, "The next day's capacity processes gas left at the producer");
        assertEquals(1_395, hub(nextDay, scenario.stationId()).activeOrders()
                .get("carbon_dioxide_gas").supplyKg(), 1e-3);
    }

    @Test void highThroughputGasModuleCollectsAFullCopperSmeltingBatch() throws Exception {
        var scenario = gasCaptureScenario(0);
        String facilityId = OrbitalFactoryFacilityProcessor.facilityId(scenario.smelterModule().id());
        var gasOutputs = scenario.smelting().outputsKg().entrySet().stream()
                .filter(entry -> entry.getKey().endsWith("_gas"))
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        var gasLots = gasOutputs.entrySet().stream().map(entry -> new OreLot(entry.getKey(),
                "process:orbital_copper_smelting", entry.getValue(), OreAssay.standard(entry.getKey()))).toList();
        var stock = new IndustryAccount(facilityId, gasOutputs, Map.of(), Map.of(), 0, 0, 0, 0, 0, 0)
                .withOreInventory(new OreInventory(gasLots)).withOperatingCash(1e12);
        var originalStation = scenario.state().orbitalStations().getFirst();
        var highTemplate = ShipyardTechnology.stationModuleTemplate(
                "orbital_high_throughput_gas_reclamation_module");
        var highThroughput = highTemplate.module().withPayroll(100, 0);
        assertEquals(250_000, highTemplate.industrialGasCaptureCapacityKgPerDay(), 1e-9);
        assertEquals(highThroughput.dryMassKg(), highTemplate.constructionMaterialsKg().values()
                .stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        var modules = originalStation.modules().stream()
                .filter(module -> !StationModule.TYPE_ORBITAL_GAS_RECLAMATION.equalsIgnoreCase(module.type()))
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
        modules.add(highThroughput);
        var station = originalStation.withCombatState(originalStation.currentHullHealth(),
                originalStation.currentShieldHealth(), originalStation.storedCargoKg(), modules);
        var state = scenario.state().toBuilder().orbitalStations(List.of(station))
                .industryAccounts(List.of(stock)).build();

        var result = new IndustryMarketProcessor().process(state, Map.of(), Map.of(), Map.of());

        var captured = account(result, scenario.smelterModule());
        var finalHub = hub(result, scenario.stationId());
        double batchGasKg = gasOutputs.values().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(batchGasKg, captured.capturedKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-3);
        assertTrue(captured.unsoldStockKg().isEmpty(), "the 250-tonne/day module should clear this batch's gas coproducts");
        gasOutputs.forEach((materialId, quantityKg) -> assertEquals(quantityKg,
                finalHub.activeOrders().get(materialId).supplyKg(), 1e-3));
    }

    @Test void mixedGasRecoveryModuleSizesShareTheirDeclaredStationCapacity() throws Exception {
        var scenario = gasCaptureScenario(0);
        var originalStation = scenario.state().orbitalStations().getFirst();
        var highCapacity = ShipyardTechnology.stationModuleTemplate(
                "orbital_high_throughput_gas_reclamation_module").module().withPayroll(100, 0);
        var modules = new java.util.ArrayList<>(originalStation.modules());
        modules.add(highCapacity);
        var station = originalStation.withCombatState(originalStation.currentHullHealth(),
                originalStation.currentShieldHealth(), originalStation.storedCargoKg(), modules);
        String facilityId = OrbitalFactoryFacilityProcessor.facilityId(scenario.smelterModule().id());
        var gasLot = new OreLot("carbon_dioxide_gas", "process:orbital_copper_smelting",
                300_500, OreAssay.standard("carbon_dioxide_gas"));
        var stock = new IndustryAccount(facilityId, Map.of("carbon_dioxide_gas", 300_500.0),
                Map.of(), Map.of(), 0, 0, 0, 0, 0, 0)
                .withOreInventory(new OreInventory(List.of(gasLot))).withOperatingCash(1e12);
        var state = scenario.state().toBuilder().orbitalStations(List.of(station))
                .industryAccounts(List.of(stock)).build();

        var result = new IndustryMarketProcessor().process(state, Map.of(), Map.of(), Map.of());

        var producer = account(result, scenario.smelterModule());
        assertEquals(251_000, producer.capturedKg().get("carbon_dioxide_gas"), 1e-3);
        assertEquals(49_500, producer.unsoldStockKg().get("carbon_dioxide_gas"), 1e-3);
        assertEquals(251_000, hub(result, scenario.stationId()).activeOrders()
                .get("carbon_dioxide_gas").supplyKg(), 1e-3);
    }

    @Test void dailyTickPowersAndStaffsHighThroughputGasRecovery() throws Exception {
        var scenario = highThroughputTickScenario(4);
        var engine = scenario.engine();

        engine.stepTurn();

        var next = engine.getGameState();
        var nextStation = station(next, scenario.stationId());
        var staffed = nextStation.modules().stream().filter(item -> scenario.recoveryModule().id().equals(item.id())).findFirst().orElseThrow();
        var recovered = next.industryAccounts().stream().filter(item -> scenario.facilityId().equals(item.facilityId())).findFirst().orElseThrow();
        assertEquals(2_000, nextStation.currentPowerGenerationKw(), 1e-3);
        assertEquals(1_600, nextStation.currentPowerDemandKw(), 1e-3);
        assertTrue(staffed.isOnline());
        assertEquals(100, staffed.paidWorkers());
        assertEquals(scenario.gasOutputs().values().stream().mapToDouble(Double::doubleValue).sum(),
                recovered.capturedKg().values().stream().mapToDouble(Double::doubleValue).sum()
                        + recovered.soldKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-3);
    }

    @Test void dailyTickStopsGasRecoveryDuringBrownoutAndResumesWhenPowerReturns() throws Exception {
        var scenario = highThroughputTickScenario(1);
        scenario.engine().stepTurn();

        var outage = scenario.engine().getGameState();
        var offlineStation = station(outage, scenario.stationId());
        var offlineModule = offlineStation.modules().stream()
                .filter(item -> scenario.recoveryModule().id().equals(item.id())).findFirst().orElseThrow();
        var outageAccount = industryAccount(outage, scenario.facilityId());
        assertFalse(offlineModule.isOnline());
        assertTrue(outageAccount.capturedKg().isEmpty());
        assertEquals(scenario.gasOutputs().values().stream().mapToDouble(Double::doubleValue).sum(),
                outageAccount.unsoldStockKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-3);

        var restoredModules = new java.util.ArrayList<>(offlineStation.modules());
        restoredModules.addAll(List.of(solarModule("solar_restore_1"), solarModule("solar_restore_2"),
                solarModule("solar_restore_3")));
        var restoredStation = offlineStation.withCombatState(offlineStation.currentHullHealth(),
                offlineStation.currentShieldHealth(), offlineStation.storedCargoKg(), restoredModules);
        scenario.engine().applyGameState(outage.toBuilder().orbitalStations(
                outage.orbitalStations().stream().map(item -> item.id().equals(scenario.stationId())
                        ? restoredStation : item).toList()).build());

        scenario.engine().stepTurn();

        var restored = scenario.engine().getGameState();
        var poweredStation = station(restored, scenario.stationId());
        var poweredModule = poweredStation.modules().stream()
                .filter(item -> scenario.recoveryModule().id().equals(item.id())).findFirst().orElseThrow();
        assertTrue(poweredModule.isOnline());
        assertEquals(100, poweredModule.paidWorkers());
        assertEquals(2_000, poweredStation.currentPowerGenerationKw(), 1e-3);
        var restoredAccount = industryAccount(restored, scenario.facilityId());
        assertEquals(scenario.gasOutputs().values().stream().mapToDouble(Double::doubleValue).sum(),
                restoredAccount.capturedKg().values().stream().mapToDouble(Double::doubleValue).sum()
                        + restoredAccount.soldKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-3);
    }

    @Test void dailyTickUsesAndDepletesOrbitalBatteryStorageDuringSolarInterruption() throws Exception {
        var scenario = highThroughputTickScenario(0, 10);
        var opening = scenario.engine().getGameState();
        var original = station(opening, scenario.stationId());
        var compactRecovery = ShipyardTechnology.stationModuleTemplate("orbital_gas_reclamation_module").module();
        var modules = new java.util.ArrayList<>(original.modules().stream()
                .filter(module -> !module.id().equals(scenario.recoveryModule().id())).toList());
        modules.add(moduleWithId(compactRecovery, "compact_recovery"));
        var battery = ShipyardTechnology.stationModuleTemplate("orbital_power_storage").module();
        for (int index = 0; index < 4; index++) modules.add(moduleWithId(battery, "battery_" + index));
        var stationWithBatteries = original.withCombatState(original.currentHullHealth(),
                original.currentShieldHealth(), original.storedCargoKg(), modules);
        var grids = new java.util.ArrayList<>(opening.powerGrids());
        grids.add(new com.spaceconquest.engine.industry.PowerGridState(scenario.stationId(), 0, 0,
                0, 4_000, 4_000, false));
        scenario.engine().applyGameState(opening.toBuilder().orbitalStations(opening.orbitalStations().stream()
                .map(item -> item.id().equals(scenario.stationId()) ? stationWithBatteries : item).toList())
                .powerGrids(grids).build());

        scenario.engine().stepTurn();

        var firstDay = scenario.engine().getGameState();
        var firstStation = station(firstDay, scenario.stationId());
        var firstRecovery = firstStation.modules().stream()
                .filter(module -> module.id().equals("compact_recovery")).findFirst().orElseThrow();
        var firstGrid = firstDay.powerGrids().stream()
                .filter(grid -> grid.entityId().equals(scenario.stationId())).findFirst().orElseThrow();
        assertTrue(firstRecovery.isOnline(), "stored battery energy should carry the low-draw recovery module for one day; demand="
                + firstStation.currentPowerDemandKw() + ", generation=" + firstStation.currentPowerGenerationKw()
                + ", grid=" + firstGrid + ", modules=" + firstStation.modules().stream()
                .map(module -> module.type() + ":" + module.isOnline() + ":" + module.powerDrawKw()).toList());
        assertEquals(928, firstGrid.currentStoredKwh(), 1e-3);

        scenario.engine().stepTurn();

        var secondDay = scenario.engine().getGameState();
        var secondStation = station(secondDay, scenario.stationId());
        var secondRecovery = secondStation.modules().stream()
                .filter(module -> module.id().equals("compact_recovery")).findFirst().orElseThrow();
        var secondGrid = secondDay.powerGrids().stream()
                .filter(grid -> grid.entityId().equals(scenario.stationId())).findFirst().orElseThrow();
        assertFalse(secondRecovery.isOnline(), "the recovery module should shed after the stored charge is exhausted below its daily load");
        assertEquals(736, secondGrid.currentStoredKwh(), 1e-3,
                "battery modules continue to consume their own operating power after load shedding");

        var restoredModules = new java.util.ArrayList<>(secondStation.modules());
        for (int index = 0; index < 4; index++) restoredModules.add(solarModule("battery_test_solar_" + index));
        var restoredStation = secondStation.withCombatState(secondStation.currentHullHealth(),
                secondStation.currentShieldHealth(), secondStation.storedCargoKg(), restoredModules);
        scenario.engine().applyGameState(secondDay.toBuilder().orbitalStations(secondDay.orbitalStations().stream()
                .map(item -> item.id().equals(scenario.stationId()) ? restoredStation : item).toList()).build());
        scenario.engine().stepTurn();

        var recharged = scenario.engine().getGameState();
        assertTrue(station(recharged, scenario.stationId()).modules().stream()
                .filter(module -> module.id().equals("compact_recovery")).findFirst().orElseThrow().isOnline());
        assertEquals(4_000, recharged.powerGrids().stream()
                .filter(grid -> grid.entityId().equals(scenario.stationId())).findFirst().orElseThrow()
                .currentStoredKwh(), 1e-3, "solar surplus should recharge the orbital batteries");
    }

    private HighThroughputTickScenario highThroughputTickScenario(int solarCount) throws Exception {
        return highThroughputTickScenario(solarCount, 600);
    }

    private HighThroughputTickScenario highThroughputTickScenario(int solarCount, int residents) throws Exception {
        var engine = SpaceConquestEngine.fromSolScenario();
        var opening = engine.getGameState();
        String stationId = "high_throughput_gas_tick_station";
        String facilityId = OrbitalFactoryFacilityProcessor.facilityId("copper_smelter");
        var modules = new java.util.ArrayList<StationModule>();
        modules.add(new StationModule("control", "Station control", StationModule.TYPE_CONTROL,
                1, 1_000, 0, 0, Map.of(), "technician", 0, true));
        for (int index = 0; index < solarCount; index++) modules.add(solarModule("solar_" + index));
        var recovery = ShipyardTechnology.stationModuleTemplate(
                "orbital_high_throughput_gas_reclamation_module").module();
        modules.add(recovery);
        var productiveFactory = OrbitalFactoryModuleDesign.create("orbital_copper_smelting").module("copper_smelter");
        modules.add(moduleWithWorkers(productiveFactory, 0));
        var station = new OrbitalStation(stationId, "High-throughput gas recovery test", "sol", "earth",
                "terran_confederation", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 80, modules, Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true,
                List.of(new Population("human", Map.of(25, (long) residents))));
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("orbital_copper_smelting");
        var gasOutputs = recipe.outputsKg().entrySet().stream().filter(entry -> entry.getKey().endsWith("_gas"))
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        var gasLots = gasOutputs.entrySet().stream().map(entry -> new OreLot(entry.getKey(),
                "process:orbital_copper_smelting", entry.getValue(), OreAssay.standard(entry.getKey()))).toList();
        var stock = new IndustryAccount(facilityId, gasOutputs, Map.of(), Map.of(), 0, 0, 0, 0, 0, 0)
                .withOreInventory(new OreInventory(gasLots)).withOperatingCash(1e12);
        var orders = new java.util.HashMap<String, MarketOrder>();
        gasOutputs.keySet().forEach(id -> orders.put(id, new MarketOrder(id, 0, 0, 1, 0)));
        var hub = new CommercialHub("high_throughput_gas_tick_market", stationId, 0, 1_000_000, 0, 10, orders);
        var household = new HouseholdAccount(stationId, "sol", "terran_confederation", "human",
                "industrial_worker", residents, 1e9, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none());
        var marketAccounts = new java.util.ArrayList<>(opening.marketAccounts());
        marketAccounts.add(new MarketAccount(hub.id(), 1e12));
        var state = opening.toBuilder().orbitalStations(List.of(station))
                .empires(withTreasury(opening.empires(), "terran_confederation", 1e12))
                .commercialHubs(java.util.stream.Stream.concat(opening.commercialHubs().stream(), java.util.stream.Stream.of(hub)).toList())
                .industryAccounts(List.of(stock)).industrialFacilities(List.of())
                .householdAccounts(java.util.stream.Stream.concat(opening.householdAccounts().stream(), java.util.stream.Stream.of(household)).toList())
                .marketAccounts(marketAccounts).build();
        engine.applyGameState(new OrbitalFactoryFacilityProcessor().synchronize(state));
        return new HighThroughputTickScenario(engine, stationId, facilityId, recovery, gasOutputs);
    }

    private List<com.spaceconquest.engine.Empire> withTreasury(List<com.spaceconquest.engine.Empire> empires,
                                                                String empireId, double credits) {
        return empires.stream().map(empire -> empire.id().equals(empireId)
                ? new com.spaceconquest.engine.Empire(empire.id(), empire.name(), empire.raceId(),
                empire.societyStructure(), credits, empire.corporateTaxRate(), empire.controlledSystemIds(),
                empire.ministries(), empire.systemGovernorAssignments(), empire.unlockedTechIds(),
                empire.activeShipDesignIds()) : empire).toList();
    }

    private StationModule solarModule(String id) {
        return new StationModule(id, "Orbital solar array", StationModule.TYPE_SOLAR_ARRAY,
                4, 2_500, 0, 500, Map.of(), "technician", 0, true);
    }

    private StationModule moduleWithId(StationModule module, String id) {
        return new StationModule(id, module.name(), module.type(), module.slotSize(), module.dryMassKg(),
                module.powerDrawKw(), module.powerOutputKw(), module.powerStorageCapacityKwh(),
                module.materialInputs(), module.workforceProfessionId(), module.requiredWorkers(), true,
                module.paidWorkers(), module.dailyWageCostsCredits(), module.cargoCapacityKg(),
                module.fuelStorageCapacityKg(), module.habitationSupportCapacity(),
                module.foodProductionCapacityKgPerDay(), module.cultivationFacilityCapacitySlots(),
                module.resourceRecovery(), module.combatModule(), module.combatDamage(),
                module.powerFuelMaterialId(), module.powerFuelKgPerDay(), module.productionApplicationId(),
                module.powerStorageChargeKw(), module.powerStorageDischargeKw(),
                module.powerOutputMaterialGradeFamilyId(), module.powerOutputKwByMaterialGrade(),
                module.installedMaterialGradeMassKg(), module.installedMaterialSourcesKg(),
                module.constructionApplicationIds(), module.productionSophistication(), module.productionSize(),
                module.habitationAtmosphereProfileId(), module.habitationCapacityResidents());
    }

    private OrbitalStation station(GameState state, String stationId) {
        return state.orbitalStations().stream().filter(item -> item.id().equals(stationId)).findFirst().orElseThrow();
    }

    private IndustryAccount industryAccount(GameState state, String facilityId) {
        return state.industryAccounts().stream().filter(item -> facilityId.equals(item.facilityId())).findFirst().orElseThrow();
    }

    private StationModule moduleWithWorkers(StationModule module, int workers) {
        return new StationModule(module.id(), module.name(), module.type(), module.slotSize(), module.dryMassKg(),
                module.powerDrawKw(), module.powerOutputKw(), module.powerStorageCapacityKwh(), module.materialInputs(),
                module.workforceProfessionId(), workers, module.isOnline(), 0, 0, module.cargoCapacityKg(),
                module.fuelStorageCapacityKg(), module.habitationSupportCapacity(),
                module.foodProductionCapacityKgPerDay(), module.cultivationFacilityCapacitySlots(),
                module.resourceRecovery(), module.combatModule(), module.combatDamage(), module.powerFuelMaterialId(),
                module.powerFuelKgPerDay(), module.productionApplicationId());
    }

    @Test void capturedGasSplitsBetweenBuyerSalesAndLocalRecovery() throws Exception {
        var scenario = gasCaptureScenario(10);
        var result = processGasCaptureScenario(scenario);
        var smelterAccount = account(result, scenario.smelterModule());
        var finalHub = hub(result, scenario.stationId());

        assertEquals(300, smelterAccount.soldKg().get("carbon_dioxide_gas"), 1e-3);
        assertEquals(700, smelterAccount.capturedKg().get("carbon_dioxide_gas"), 1e-3);
        assertEquals(1_000, smelterAccount.soldKg().get("carbon_dioxide_gas")
                + smelterAccount.capturedKg().get("carbon_dioxide_gas"), 1e-3);
        var openingHub = hub(scenario.state(), scenario.stationId());
        double co2Price = com.spaceconquest.engine.market.OrePricing.bidPrice(
                openingHub, "carbon_dioxide_gas", OreAssay.standard("carbon_dioxide_gas"))
                * IndustryMarketProcessor.WHOLESALE_SHARE;
        assertEquals(300 * co2Price, smelterAccount.salesCredits(), 1e-3);
        assertEquals(395, finalHub.activeOrders().get("carbon_dioxide_gas").supplyKg(), 1e-3);
    }

    @Test void orbitalGasCaptureWaitsForStationStorageSpace() throws Exception {
        var scenario = gasCaptureScenario(0);
        String smelterId = OrbitalFactoryFacilityProcessor.facilityId(scenario.smelterModule().id());
        var originalHub = hub(scenario.state(), scenario.stationId());
        var fullHub = originalHub.withStorageCapacity(originalHub.currentStoredWeightKg());
        var gasLot = new OreLot("carbon_dioxide_gas", "process:orbital_copper_smelting",
                1_500, OreAssay.standard("carbon_dioxide_gas"));
        var storedGas = new IndustryAccount(smelterId, Map.of("carbon_dioxide_gas", 1_500.0),
                Map.of(), Map.of(), 0, 0, 0, 0, 0, 0)
                .withOreInventory(new OreInventory(List.of(gasLot))).withOperatingCash(1e12);
        var fullState = scenario.state().toBuilder()
                .commercialHubs(replaceHub(scenario.state().commercialHubs(), fullHub))
                .industryAccounts(scenario.state().industryAccounts().stream()
                        .map(account -> account.facilityId().equals(smelterId) ? storedGas : account).toList())
                .build();

        var blocked = new IndustryMarketProcessor().process(fullState, Map.of(), Map.of(), Map.of());
        var blockedSmelter = account(blocked, scenario.smelterModule());
        assertTrue(blockedSmelter.capturedKg().isEmpty());
        assertEquals(1_500, blockedSmelter.unsoldStockKg().get("carbon_dioxide_gas"), 1e-3);

        var openedHub = hub(blocked, scenario.stationId()).withStorageCapacity(
                hub(blocked, scenario.stationId()).currentStoredWeightKg() + 500);
        var openedState = fullState.toBuilder().commercialHubs(replaceHub(blocked.hubs(), openedHub))
                .industryAccounts(blocked.industryAccounts()).marketAccounts(blocked.marketAccounts()).build();
        var resumed = new IndustryMarketProcessor().process(openedState, Map.of(), Map.of(), Map.of());
        var resumedSmelter = account(resumed, scenario.smelterModule());
        assertEquals(500, resumedSmelter.capturedKg().get("carbon_dioxide_gas"), 1e-3);
        assertFalse(resumedSmelter.soldKg().containsKey("carbon_dioxide_gas"));
        assertEquals(1_000, resumedSmelter.unsoldStockKg().get("carbon_dioxide_gas"), 1e-3);
        assertEquals(500, hub(resumed, scenario.stationId()).activeOrders()
                .get("carbon_dioxide_gas").supplyKg(), 1e-3);
    }

    @Test void additionalGasRecoveryModulesAddCapacityAtTheirStaffingFraction() throws Exception {
        var scenario = gasCaptureScenario(0);
        var station = scenario.state().orbitalStations().getFirst();
        var firstModule = station.modules().stream()
                .filter(module -> StationModule.TYPE_ORBITAL_GAS_RECLAMATION.equalsIgnoreCase(module.type()))
                .findFirst().orElseThrow();
        var secondModule = copyStationModule(firstModule, "gas-recovery-half-staffed").withPayroll(5, 0);
        var modules = new java.util.ArrayList<>(station.modules());
        modules.add(secondModule);
        var expandedStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        String facilityId = OrbitalFactoryFacilityProcessor.facilityId(scenario.smelterModule().id());
        var gasLot = new OreLot("carbon_dioxide_gas", "process:orbital_copper_smelting",
                2_500, OreAssay.standard("carbon_dioxide_gas"));
        var stock = new IndustryAccount(facilityId, Map.of("carbon_dioxide_gas", 2_500.0),
                Map.of(), Map.of(), 0, 0, 0, 0, 0, 0)
                .withOreInventory(new OreInventory(List.of(gasLot))).withOperatingCash(1e12);
        var state = scenario.state().toBuilder().orbitalStations(List.of(expandedStation))
                .industryAccounts(scenario.state().industryAccounts().stream()
                        .map(account -> account.facilityId().equals(facilityId) ? stock : account).toList())
                .build();

        var result = new IndustryMarketProcessor().process(state, Map.of(), Map.of(), Map.of());
        var producer = account(result, scenario.smelterModule());
        assertEquals(1_500, producer.capturedKg().get("carbon_dioxide_gas"), 1e-3);
        assertEquals(1_000, producer.unsoldStockKg().get("carbon_dioxide_gas"), 1e-3);
        assertEquals(1_500, hub(result, scenario.stationId()).activeOrders()
                .get("carbon_dioxide_gas").supplyKg(), 1e-3);
    }

    private GasCaptureScenario gasCaptureScenario(double carbonDioxideDemand) throws Exception {
        String smeltingId = "orbital_copper_smelting";
        String sabatierId = "orbital_sabatier_water_recovery";
        var smelting = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(smeltingId);
        var sabatier = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(sabatierId);
        var smelterModule = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(smeltingId)
                .module("smelter");
        var sabatierModule = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(sabatierId)
                .module("sabatier");
        var gasRecovery = ShipyardTechnology.stationModuleTemplate("orbital_gas_reclamation_module")
                .module().withPayroll(10, 0);
        String stationId = "gas-capture-station";
        var station = new OrbitalStation(stationId, "Gas recovery station", "sol", "earth", "terran_confederation",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40, List.of(smelterModule, gasRecovery, sabatierModule),
                Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);

        var seeded = new java.util.HashMap<String, Double>();
        smelting.inputsKg().forEach((id, kg) -> seeded.merge(id, kg, Double::sum));
        sabatier.inputsKg().forEach((id, kg) -> {
            if (!"carbon_dioxide_gas".equals(id)) seeded.merge(id, kg, Double::sum);
        });
        var stockTargets = new java.util.HashMap<String, com.spaceconquest.engine.market.HubStockTarget>();
        smelting.outputsKg().forEach((id, kg) -> stockTargets.put(id,
                new com.spaceconquest.engine.market.HubStockTarget(0, kg)));
        sabatier.outputsKg().forEach((id, kg) -> stockTargets.put(id,
                new com.spaceconquest.engine.market.HubStockTarget(0, kg)));
        var orders = new java.util.HashMap<String, MarketOrder>();
        var allMaterials = new java.util.HashSet<String>(seeded.keySet());
        allMaterials.addAll(smelting.outputsKg().keySet());
        allMaterials.addAll(sabatier.inputsKg().keySet());
        allMaterials.addAll(sabatier.outputsKg().keySet());
        for (String id : allMaterials) {
            var inventory = id.equals("copper_concentrate")
                    ? new OreInventory(List.of(new OreLot(id, "process:orbital_copper_flotation",
                    seeded.get(id), OreAssay.standard(id)))) : OreInventory.empty();
            double demand = "carbon_dioxide_gas".equals(id) ? carbonDioxideDemand
                    : sabatier.outputsKg().getOrDefault(id, 0.0);
            orders.put(id, new MarketOrder(id, seeded.getOrDefault(id, 0.0), demand, 1, 0, inventory));
        }
        double storedKg = seeded.values().stream().mapToDouble(Double::doubleValue).sum();
        var stationHub = new CommercialHub("gas-capture-market", stationId, 0, 2_000_000,
                storedKg, 10, orders, stockTargets);
        var opening = SpaceConquestEngine.fromSolScenario().getGameState();
        var owner = opening.empires().stream().filter(empire -> "terran_confederation".equals(empire.id()))
                .findFirst().orElseThrow();
        var technologies = new java.util.HashSet<>(owner.unlockedTechIds());
        for (var technology : com.spaceconquest.engine.DataModelLoader.loadTechnologies()) {
            technologies.add(technology.id());
            technology.applications().forEach(application -> technologies.add(application.id()));
        }
        owner = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 1e12,
                owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                owner.systemGovernorAssignments(), List.copyOf(technologies), owner.activeShipDesignIds());
        var state = opening.toBuilder().empires(List.of(owner)).orbitalStations(List.of(station))
                .commercialHubs(java.util.stream.Stream.concat(opening.commercialHubs().stream(),
                        java.util.stream.Stream.of(stationHub)).toList())
                .industryAccounts(List.of(IndustryAccount.empty(
                        OrbitalFactoryFacilityProcessor.facilityId(smelterModule.id())).withOperatingCash(1e12),
                        IndustryAccount.empty(OrbitalFactoryFacilityProcessor.facilityId(sabatierModule.id()))
                                .withOperatingCash(1e12)))
                .marketAccounts(java.util.stream.Stream.concat(opening.marketAccounts().stream(),
                        java.util.stream.Stream.of(new MarketAccount(stationHub.id(), 1e12))).toList()).build();
        state = new OrbitalFactoryFacilityProcessor().synchronize(state);
        var facilities = state.industrialFacilities().stream().filter(item -> stationId.equals(item.planetId())).toList();
        var workers = facilities.stream().collect(java.util.stream.Collectors.toMap(
                com.spaceconquest.engine.industry.IndustrialFacility::id,
                com.spaceconquest.engine.industry.IndustrialFacility::allocatedWorkers));
        var energy = Map.of(OrbitalFactoryFacilityProcessor.facilityId(smelterModule.id()),
                        new com.spaceconquest.engine.industry.ProductionWork.EnergyBudget(
                                smelting.work().energyKwhPerBatch(), 0),
                OrbitalFactoryFacilityProcessor.facilityId(sabatierModule.id()),
                        new com.spaceconquest.engine.industry.ProductionWork.EnergyBudget(
                                sabatier.work().energyKwhPerBatch(), 0));
        return new GasCaptureScenario(state, stationId, smelting, sabatier, smelterModule,
                sabatierModule, workers, energy);
    }

    private IndustryMarketProcessor.TurnResult processGasCaptureScenario(GasCaptureScenario scenario) {
        return new IndustryMarketProcessor().process(scenario.state(), scenario.workers(), Map.of(),
                scenario.workers(), scenario.energy());
    }

    private IndustryAccount account(IndustryMarketProcessor.TurnResult result, StationModule module) {
        String facilityId = OrbitalFactoryFacilityProcessor.facilityId(module.id());
        return result.industryAccounts().stream().filter(account -> account.facilityId().equals(facilityId))
                .findFirst().orElseThrow();
    }

    private CommercialHub hub(IndustryMarketProcessor.TurnResult result, String stationId) {
        return result.hubs().stream().filter(hub -> stationId.equals(hub.entityId())).findFirst().orElseThrow();
    }

    private CommercialHub hub(GameState state, String stationId) {
        return state.commercialHubs().stream().filter(hub -> stationId.equals(hub.entityId())).findFirst().orElseThrow();
    }

    private List<CommercialHub> replaceHub(List<CommercialHub> hubs, CommercialHub replacement) {
        return hubs.stream().map(hub -> hub.id().equals(replacement.id())
                ? replacement : hub).toList();
    }

    private StationModule copyStationModule(StationModule module, String id) {
        return new StationModule(id, module.name(), module.type(), module.slotSize(), module.dryMassKg(),
                module.powerDrawKw(), module.powerOutputKw(), module.powerStorageCapacityKwh(),
                module.materialInputs(), module.workforceProfessionId(), module.requiredWorkers(), module.isOnline(),
                module.paidWorkers(), module.dailyWageCostsCredits(), module.cargoCapacityKg(),
                module.fuelStorageCapacityKg(), module.habitationSupportCapacity(),
                module.foodProductionCapacityKgPerDay(), module.cultivationFacilityCapacitySlots(),
                module.resourceRecovery(), module.combatModule(), module.combatDamage(),
                module.powerFuelMaterialId(), module.powerFuelKgPerDay(), module.productionApplicationId());
    }

    @Test void lifeSupportUsesLocalWastewaterAndFarmResidueAtApplicationDefinedRates() {
        var lifeSupport = ShipyardTechnology.stationModuleTemplate("orbital_life_support").module()
                .withPayroll(6, 0);
        var food = ShipyardTechnology.stationModuleTemplate("orbital_food_production").module();
        var station = station(List.of(lifeSupport, food));
        var wastewater = new OreInventory(List.of(new OreLot("household_wastewater", "household",
                96, OreAssay.standard("household_wastewater"))));
        var hub = new CommercialHub("station-hub", station.id(), 0, 10_000, 96, 10,
                Map.of("household_wastewater", new MarketOrder("household_wastewater", 96, 0,
                        0.1, 0, wastewater)));
        var farm = new IndustrialFacility("farm", station.id(), "hydroponic_growth_arrays", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 4, "farmer", false, 0);
        var farmStock = Map.of("agricultural_biomass", 300.0, "cultivation_residue", 206.6);
        var farmOre = new OreInventory(List.of(
                new OreLot("agricultural_biomass", "farm", 300, OreAssay.standard("agricultural_biomass")),
                new OreLot("cultivation_residue", "farm", 206.6, OreAssay.standard("cultivation_residue"))));
        var account = new IndustryAccount(farm.id(), farmStock, Map.of(), Map.of(), 0, 0,
                0, 0, 0, 0).withOreInventory(farmOre);
        var state = GameState.builder().turn(3).orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).industrialFacilities(List.of(farm))
                .industryAccounts(List.of(account)).build();

        var result = new OrbitalResourceRecoveryProcessor().process(state);
        var recoveredHub = result.commercialHubs().getFirst();
        assertEquals(0, recoveredHub.activeOrders().get("household_wastewater").supplyKg(), 1e-8);
        assertEquals(94.08, recoveredHub.activeOrders().get("purified_water").supplyKg(), 1e-8);
        assertEquals(1.92, recoveredHub.activeOrders().get("household_wastewater_residue").supplyKg(), 1e-8);

        double processedFraction = 60.0 / 506.6;
        assertEquals(37.5 * processedFraction,
                recoveredHub.activeOrders().get("nitrates").supplyKg(), 1e-8);
        assertEquals(10 * processedFraction,
                recoveredHub.activeOrders().get("phosphates").supplyKg(), 1e-8);
        assertEquals(10 * processedFraction,
                recoveredHub.activeOrders().get("potash").supplyKg(), 1e-8);
        var recoveredFarm = result.industryAccounts().getFirst();
        assertEquals(300 * (1 - processedFraction),
                recoveredFarm.unsoldStockKg().get("agricultural_biomass"), 1e-8);
        assertEquals(206.6 * (1 - processedFraction),
                recoveredFarm.unsoldStockKg().get("cultivation_residue"), 1e-8);
        assertEquals(60 - 57.5 * processedFraction,
                recoveredFarm.unsoldStockKg().get("biological_recovery_residue"), 1e-8);
        assertEquals(96 + 57.5 * processedFraction, recoveredHub.currentStoredWeightKg(), 1e-8);
    }

    @Test void recoveryRequiresBothOnlineModulesAndPaidLifeSupportWorkers() {
        var lifeSupport = ShipyardTechnology.stationModuleTemplate("orbital_life_support").module();
        var food = ShipyardTechnology.stationModuleTemplate("orbital_food_production").module();
        var wastewater = new OreInventory(List.of(new OreLot("household_wastewater", "household",
                100, OreAssay.standard("household_wastewater"))));
        var hub = new CommercialHub("station-hub", "station", 0, 10_000, 100, 10,
                Map.of("household_wastewater", new MarketOrder("household_wastewater", 100, 0,
                        0.1, 0, wastewater)));
        var processor = new OrbitalResourceRecoveryProcessor();
        for (var modules : List.of(List.of(lifeSupport.withPayroll(6, 0)), List.of(lifeSupport.withPayroll(6, 0),
                new StationModule(food.id(), food.name(), food.type(), food.slotSize(), food.dryMassKg(),
                        food.powerDrawKw(), food.powerOutputKw(), food.materialInputs(), food.workforceProfessionId(),
                        food.requiredWorkers(), false, food.paidWorkers(), food.dailyWageCostsCredits(),
                        food.cargoCapacityKg(), food.fuelStorageCapacityKg(), food.habitationSupportCapacity(),
                        food.foodProductionCapacityKgPerDay(), food.cultivationFacilityCapacitySlots(), food.resourceRecovery())))) {
            var state = GameState.builder().orbitalStations(List.of(station(modules))).commercialHubs(List.of(hub)).build();
            assertEquals(100, processor.process(state).commercialHubs().getFirst()
                    .activeOrders().get("household_wastewater").supplyKg(), 1e-8);
        }
        var unstaffed = GameState.builder().orbitalStations(List.of(station(List.of(lifeSupport, food))))
                .commercialHubs(List.of(hub)).build();
        assertEquals(100, processor.process(unstaffed).commercialHubs().getFirst()
                .activeOrders().get("household_wastewater").supplyKg(), 1e-8);
    }

    private OrbitalStation station(List<StationModule> modules) {
        return new OrbitalStation("station", "Station", "sol", "earth", "owner", "PUBLIC_STATE",
                30, modules, Map.of(), 100, 100, 100, 100, 100, 100,
                "steel", 1, true);
    }
}

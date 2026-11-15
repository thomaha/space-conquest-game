package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.AsteroidBelt;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketDemandProcessorTest {
    @Test
    void everyCatalogMaterialReceivesLocalStockpileDemand() throws IOException {
        var hub = new MarketDemandProcessor().refresh(state(1_000L), DataModelLoader.loadRaces()).getFirst();
        for (var material : DataModelLoader.loadMaterials()) {
            var order = hub.activeOrders().get(material.id());
            assertTrue(order != null && order.demandKg() > 0,
                    "The local stockpile should request " + material.id());
        }
    }

    @Test
    void meetingTheLocalStockpileTargetClearsItsRefillDemand() throws IOException {
        var initial = state(1_000L);
        var processor = new MarketDemandProcessor();
        var hub = processor.refresh(initial, DataModelLoader.loadRaces()).getFirst();
        var old = hub.activeOrders().get("recycled_polyethylene");
        var orders = new java.util.HashMap<>(hub.activeOrders());
        orders.put("recycled_polyethylene", new MarketOrder("recycled_polyethylene", 100,
                old.demandKg(), old.pricePerKg(), old.shortcomingScore()));
        var stockedHub = hub.withInventory(initial.turn(), hub.currentStoredWeightKg() + 100, orders);
        var stockedState = initial.withCommercialHubs(List.of(stockedHub));

        var replenished = processor.refresh(stockedState, DataModelLoader.loadRaces()).getFirst();

        assertEquals(0.0, replenished.activeOrders().get("recycled_polyethylene").demandKg());
    }

    @Test
    void unchangedDemandRefreshReusesHubAndOrderSnapshot() throws IOException {
        var state = state(1_000L);
        var races = DataModelLoader.loadRaces();
        var processor = new MarketDemandProcessor();
        var first = processor.refresh(state, races).getFirst();

        var repeated = processor.refresh(state.withCommercialHubs(List.of(first)), races).getFirst();

        assertSame(first, repeated);
        assertSame(first.activeOrders(), repeated.activeOrders());
    }

    @Test
    void photovoltaicRecoveryAndManufacturingFeedAutomaticLocalStockpileDemand() throws IOException {
        var base = state(1_000L);
        var old = base.empires().getFirst();
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), 1e8, 0,
                old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(), known, List.of());
        var applications = List.of("photovoltaic_panel_recycling", "photovoltaic_cell_silicon_purification",
                "photovoltaic_aluminum_hydroxide_calcination", "photovoltaic_silver_chloride_reduction",
                "photovoltaic_lead_oxide_reduction", "photovoltaic_zinc_chloride_electrolysis",
                "solar_panel_manufacturing", "aluminum_refining", "lead_refining", "glass_cullet_remelting",
                "aluminum_scrap_refining", "copper_scrap_refining", "polyethylene_recycling");
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        for (String applicationId : applications) {
            var definition = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(applicationId);
            if (definition == null) continue;
            var generation = definition.generation(1);
            knowledge = knowledge.learn(owner.id(), applicationId, 1);
            for (var requirement : generation.productRequirements().entrySet())
                knowledge = knowledge.learn(owner.id(), requirement.getKey(), requirement.getValue());
        }
        var facilities = new java.util.ArrayList<IndustrialFacility>();
        int index = 0;
        for (String applicationId : applications) {
            facilities.add(com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                    new IndustrialFacility("pv-factory-" + index++, "earth", applicationId, owner.id(),
                            IndustrialFacility.PUBLIC_STATE, 1, 100, "industrial_worker", false, 0)));
        }
        var state = base.toBuilder().empires(List.of(owner)).industrialFacilities(facilities)
                .developmentKnowledge(knowledge).build();
        var hub = new MarketDemandProcessor().refresh(state, DataModelLoader.loadRaces()).getFirst();

        for (String material : List.of("used_photovoltaic_panel_stock", "photovoltaic_cell_recyclate", "silicon",
                "aluminum_hydroxide", "silver_chloride", "lead_oxide", "zinc_chloride", "glass_cullet",
                "aluminum_scrap", "copper_scrap", "polyethylene_scrap")) {
            assertTrue(hub.activeOrders().get(material).demandKg() > 0,
                    material + " should have demand from a local downstream process");
        }
        var readyState = state.withCommercialHubs(List.of(hub));
        for (int facilityIndex = 0; facilityIndex < 6; facilityIndex++) {
            var facility = facilities.get(facilityIndex);
            assertTrue(com.spaceconquest.engine.industry.FactoryStaffing.replenishmentBatches(readyState, facility,
                    com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(facility.applicationId()), hub) > 0,
                    facility.applicationId() + " should schedule from a locally demanded primary output");
        }
    }

    @Test
    void photovoltaicRecoveryMaterialsFlowThroughAutomaticLocalProductionInOneTick() throws IOException {
        var base = state(1_000L);
        var old = base.empires().getFirst();
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), 1e12, 0,
                old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(), known, List.of());
        var applications = List.of("photovoltaic_panel_recycling", "photovoltaic_cell_silicon_purification",
                "photovoltaic_aluminum_hydroxide_calcination", "photovoltaic_silver_chloride_reduction",
                "photovoltaic_lead_oxide_reduction", "photovoltaic_zinc_chloride_electrolysis",
                "solar_panel_manufacturing", "aluminum_refining", "lead_refining", "glass_cullet_remelting",
                "aluminum_scrap_refining", "copper_scrap_refining", "polyethylene_recycling");
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        for (String applicationId : applications) {
            var definition = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(applicationId);
            if (definition == null) continue;
            var generation = definition.generation(1);
            knowledge = knowledge.learn(owner.id(), applicationId, 1);
            for (var requirement : generation.productRequirements().entrySet())
                knowledge = knowledge.learn(owner.id(), requirement.getKey(), requirement.getValue());
        }
        var facilities = new java.util.ArrayList<IndustrialFacility>();
        var workers = new java.util.HashMap<String, Integer>();
        int index = 0;
        for (String applicationId : applications) {
            int staff = applicationId.equals("solar_panel_manufacturing")
                    || applicationId.equals("polyethylene_recycling") ? 1_000 : 100;
            var facility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                    new IndustrialFacility("pv-chain-" + index++, "earth", applicationId, owner.id(),
                            IndustrialFacility.PUBLIC_STATE, 1, staff, "industrial_worker", false, 0));
            facilities.add(facility);
            workers.put(facility.id(), staff);
        }
        var stock = Map.ofEntries(Map.entry("used_photovoltaic_panel_stock", 1_000.0),
                Map.entry("caustic_soda", 302.0), Map.entry("nitric_acid", 10.0),
                Map.entry("purified_phosphoric_acid", 10.0), Map.entry("hydrochloric_acid", 5.25),
                Map.entry("refined_zinc", 230.0), Map.entry("carbon_monoxide_gas", 125.44),
                Map.entry("industrial_glass", 1_500.0), Map.entry("refined_aluminum", 300.0),
                Map.entry("polyethylene", 200.0), Map.entry("silicon", 70.0),
                Map.entry("refined_copper", 70.0), Map.entry("silver", 2.0),
                Map.entry("refined_lead", 1.0), Map.entry("purified_water", 2.0));
        var orders = new java.util.HashMap<String, MarketOrder>();
        stock.forEach((material, kg) -> orders.put(material, new MarketOrder(material, kg, 0,
                com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(material), 0)));
        double storedKg = stock.values().stream().mapToDouble(Double::doubleValue).sum();
        var hub = new CommercialHub("hub_earth", "earth", 0, 1_000_000, storedKg, 15, orders);
        var initial = base.toBuilder().empires(List.of(owner)).industrialFacilities(facilities)
                .developmentKnowledge(knowledge).commercialHubs(List.of(hub))
                .industryAccounts(facilities.stream().map(facility ->
                        com.spaceconquest.engine.industry.IndustryAccount.empty(facility.id()).withOperatingCash(1e9)).toList())
                .marketAccounts(List.of(new com.spaceconquest.engine.economy.MarketAccount("hub_earth", 1e12))).build();
        var refreshed = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces());
        var pvHub = refreshed.getFirst();
        assertTrue(pvHub.activeOrders().get("photovoltaic_panel_stock").demandKg() > 0,
                "The general stockpile should request photovoltaic panels without a dedicated buyer");
        assertTrue(pvHub.activeOrders().get("recycled_polyethylene").demandKg() > 0,
                "The general stockpile should request recycled polyethylene without a dedicated buyer");
        initial = initial.withCommercialHubs(List.of(pvHub));
        var result = new com.spaceconquest.engine.industry.IndustryMarketProcessor().process(initial, workers, Map.of());
        var accounts = result.industryAccounts().stream().collect(java.util.stream.Collectors.toMap(
                com.spaceconquest.engine.industry.IndustryAccount::facilityId, account -> account));
        var primaryOutputs = List.of("photovoltaic_cell_recyclate", "silicon", "alumina", "silver",
                "lead_bullion", "refined_zinc");
        for (int facilityIndex = 0; facilityIndex < primaryOutputs.size(); facilityIndex++) {
            var account = accounts.get(facilities.get(facilityIndex).id());
            assertTrue(account.producedKg().getOrDefault(primaryOutputs.get(facilityIndex), 0.0) > 0,
                    facilities.get(facilityIndex).applicationId() + " should produce from same-tick local inputs: "
                            + account + ", order=" + result.hubs().getFirst().activeOrders().get(primaryOutputs.get(facilityIndex)));
            if (facilityIndex > 0) assertTrue(account.inputCostsCredits() > 0,
                    facilities.get(facilityIndex).applicationId() + " should purchase intermediates or reagents locally");
        }
        var panelAccount = accounts.get(facilities.get(6).id());
        assertTrue(panelAccount.producedKg().getOrDefault("photovoltaic_panel_stock", 0.0) > 0,
                "The local construction buyer should activate panel production: " + panelAccount);
        var recycledOutputs = Map.of("glass_cullet_remelting", "industrial_glass",
                "aluminum_scrap_refining", "refined_aluminum", "copper_scrap_refining", "refined_copper",
                "polyethylene_recycling", "recycled_polyethylene");
        for (int facilityIndex = 9; facilityIndex < applications.size(); facilityIndex++) {
            var facility = facilities.get(facilityIndex);
            var account = accounts.get(facility.id());
            String output = recycledOutputs.get(facility.applicationId());
            assertTrue(account.producedKg().getOrDefault(output, 0.0) > 0,
                    facility.applicationId() + " should consume recovered panel scrap and produce " + output + ": " + account
                            + ", panel=" + panelAccount + ", scrapOrder=" + result.hubs().getFirst().activeOrders().get("polyethylene_scrap")
                            + ", waterOrder=" + result.hubs().getFirst().activeOrders().get("purified_water"));
            assertTrue(account.inputCostsCredits() > 0,
                    facility.applicationId() + " should pay for scrap delivered through the local market");
        }
    }

    @Test
    void producingGoodsCreatesInputDemandWithoutInventingBuyersForItsOutputs() throws IOException {
        var base = state(1_000L); var old = base.empires().getFirst();
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), 1e8, 0,
                old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(), known, List.of());
        base = base.withEmpires(List.of(owner));
        var processor = new MarketDemandProcessor(); var races = DataModelLoader.loadRaces();
        var without = processor.refresh(base, races).getFirst();
        var farm = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("farm", "earth", "hydroponic_growth_arrays", "terran", "PUBLIC_STATE", 1, 4, "farmer", false, 0));
        var producing = processor.refresh(base.withIndustrialFacilities(List.of(farm)), races).getFirst();
        assertEquals(without.activeOrders().get("food_matrix").demandKg(), producing.activeOrders().get("food_matrix").demandKg());
        assertEquals(without.activeOrders().get("oxygen_gas").demandKg(), producing.activeOrders().get("oxygen_gas").demandKg());
        assertEquals(without.activeOrders().get("cultivation_residue").demandKg(),
                producing.activeOrders().get("cultivation_residue").demandKg());
        assertEquals(without.activeOrders().get("harvested_crops").demandKg(),
                producing.activeOrders().get("harvested_crops").demandKg());
        assertTrue(producing.activeOrders().get("carbon_dioxide_gas").demandKg() > 0);
        var factory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("processor", "earth", "food_processing", "terran", "PUBLIC_STATE", 1, 10, "industrial_worker", false, 0));
        var buying = processor.refresh(base.withIndustrialFacilities(List.of(farm, factory)), races).getFirst();
        assertTrue(buying.activeOrders().get("harvested_crops").demandKg() > 0);
        assertEquals(producing.activeOrders().get("food_matrix").demandKg(), buying.activeOrders().get("food_matrix").demandKg());
    }

    @Test
    void productionInputDemandGoesOnlyToTheAssignedHubOnASharedBody() throws IOException {
        var base = state(1_000L);
        var previousOwner = base.empires().getFirst();
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var owner = new Empire(previousOwner.id(), previousOwner.name(), previousOwner.raceId(),
                previousOwner.societyStructure(), 1e8, 0, previousOwner.controlledSystemIds(),
                previousOwner.ministries(), previousOwner.systemGovernorAssignments(), known, List.of());
        var first = new CommercialHub("market_a", "earth", 0.05, 1_000_000, 150, 15, Map.of());
        var second = new CommercialHub("market_b", "earth", 0.05, 1_000_000, 150, 15, Map.of());
        var factory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("food_factory", "earth", "food_processing", owner.id(),
                        IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0));
        var baseline = base.toBuilder().empires(List.of(owner)).commercialHubs(List.of(first, second)).build();
        var withFactory = baseline.withIndustrialFacilities(List.of(factory));
        var processor = new MarketDemandProcessor();
        var races = DataModelLoader.loadRaces();
        var withoutDemand = processor.refresh(baseline, races);
        var withDemand = processor.refresh(withFactory, races);

        assertTrue(withDemand.getFirst().activeOrders().get("harvested_crops").demandKg()
                > withoutDemand.getFirst().activeOrders().get("harvested_crops").demandKg());
        assertEquals(withoutDemand.get(1).activeOrders().get("harvested_crops").demandKg(),
                withDemand.get(1).activeOrders().get("harvested_crops").demandKg());
    }

    @Test
    void populationGrowthChangesFoodAndConsumerDemandAndMarketShortage() throws IOException {
        MarketDemandProcessor demand = new MarketDemandProcessor();
        GameState initial = state(1_000L);
        CommercialHub first = demand.refresh(initial, DataModelLoader.loadRaces()).getFirst();
        CommercialHub grown = demand.refresh(state(2_000L), DataModelLoader.loadRaces()).getFirst();

        assertTrue(grown.activeOrders().get("food_matrix").demandKg()
                - first.activeOrders().get("food_matrix").demandKg() > 100.0);
        assertTrue(first.activeOrders().get("food_matrix").demandKg() > 100.0);
        assertTrue(grown.activeOrders().get("consumer_goods").demandKg() > 10.0);
        double firstPrice = new MarketProcessor().updateHub(first).activeOrders()
                .get("food_matrix").pricePerKg();
        double grownPrice = new MarketProcessor().updateHub(grown).activeOrders()
                .get("food_matrix").pricePerKg();
        assertTrue(grownPrice > firstPrice);
    }

    @Test
    void operatingReactorsCreateDemandForFuelTheyBuy() throws IOException {
        GameState base = state(1_000L);
        Empire old = base.empires().getFirst();
        Empire researched = new Empire(old.id(), old.name(), old.raceId(),
                old.societyStructure(), old.treasuryCredits(), old.corporateTaxRate(),
                old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(),
                List.of("electricity", "industrial_production", "nuclear_fission", "nuclear_power_app"), old.activeShipDesignIds());
        IndustrialFacility reactor = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("reactor", "earth",
                "nuclear_power_app", old.id(), IndustrialFacility.PUBLIC_STATE,
                1, 100, "technician", false, 0.0));
        GameState fueled = base.toBuilder().empires(List.of(researched))
                .industrialFacilities(List.of(reactor)).build();
        CommercialHub hub = new MarketDemandProcessor().refresh(fueled,
                DataModelLoader.loadRaces()).getFirst();
        assertTrue(hub.activeOrders().get("refined_uranium").demandKg() > 0);
    }

    @Test
    void woodChipDemandCombinesPowerGenerationAndMaterialProcessing() throws IOException {
        var initial = state(1_000L);
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var old = initial.empires().getFirst();
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), old.treasuryCredits(),
                old.corporateTaxRate(), old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(),
                known, old.activeShipDesignIds());
        var powerPlant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "biomass_plant", "earth", "wood_chip_biomass_power", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 25, "technician", false, 0));
        var siliconFactory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "silicon_plant", "earth", "silicon_refining", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 1_000, "industrial_worker", false, 0));
        var pulpFactory = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "pulp_plant", "earth", "cellulose_pulp_preparation", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 1_000, "industrial_worker", false, 0));
        var populated = initial.toBuilder().empires(List.of(owner))
                .industrialFacilities(List.of(powerPlant, siliconFactory, pulpFactory)).build();

        var demandProcessor = new MarketDemandProcessor();
        var baseline = demandProcessor.refresh(initial, DataModelLoader.loadRaces()).getFirst()
                .activeOrders().get("wood_chips").demandKg();
        var hub = demandProcessor.refresh(populated, DataModelLoader.loadRaces()).getFirst();
        double expected = baseline;
        for (var facility : List.of(powerPlant, siliconFactory, pulpFactory)) {
            var isolated = initial.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(facility)).build();
            double contribution = demandProcessor.refresh(isolated, DataModelLoader.loadRaces()).getFirst()
                    .activeOrders().get("wood_chips").demandKg() - baseline;
            assertTrue(contribution > 0, facility.applicationId() + " should create local chip demand");
            expected += contribution;
        }
        assertEquals(expected, hub.activeOrders().get("wood_chips").demandKg(), 10.0);
    }

    @Test
    void higherTimberPricesShiftChipPreparationDemandToAgriculturalBiomass() throws IOException {
        var initial = state(1_000L);
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var old = initial.empires().getFirst();
        var owner = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(), old.treasuryCredits(),
                old.corporateTaxRate(), old.controlledSystemIds(), old.ministries(), old.systemGovernorAssignments(),
                known, old.activeShipDesignIds());
        var chipper = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "chipper", "earth", "wood_chip_preparation", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 1_000, "industrial_worker", false, 0));
        var chipperState = initial.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(chipper)).build();
        var lowTimberPrice = hubWithChipFeedPrices(initial.commercialHubs().getFirst(), 10, 0.1);
        var highTimberPrice = hubWithChipFeedPrices(initial.commercialHubs().getFirst(), 0.1, 10);
        var processor = new MarketDemandProcessor();
        var cheapTimber = processor.refresh(chipperState.withCommercialHubs(List.of(lowTimberPrice)),
                DataModelLoader.loadRaces()).getFirst();
        var expensiveTimber = processor.refresh(chipperState.withCommercialHubs(List.of(highTimberPrice)),
                DataModelLoader.loadRaces()).getFirst();

        double timberDemandChange = cheapTimber.activeOrders().get("sawn_timber").demandKg()
                - expensiveTimber.activeOrders().get("sawn_timber").demandKg();
        double biomassDemandChange = cheapTimber.activeOrders().get("agricultural_biomass").demandKg()
                - expensiveTimber.activeOrders().get("agricultural_biomass").demandKg();
        assertTrue(timberDemandChange > 0);
        assertTrue(biomassDemandChange < 0);
    }

    @Test
    void dailyDemandForecastUsesPricesAfterTheMarketAdjustment() throws IOException {
        var initial = state(1_000L);
        var known = new java.util.ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            known.add(technology.id());
            technology.applications().forEach(application -> known.add(application.id()));
        });
        var oldOwner = initial.empires().getFirst();
        var owner = new Empire(oldOwner.id(), oldOwner.name(), oldOwner.raceId(), oldOwner.societyStructure(),
                oldOwner.treasuryCredits(), oldOwner.corporateTaxRate(), oldOwner.controlledSystemIds(),
                oldOwner.ministries(), oldOwner.systemGovernorAssignments(), known, oldOwner.activeShipDesignIds());
        var chipper = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "chipper", "earth", "wood_chip_preparation", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 1_000, "industrial_worker", false, 0));
        var processor = new MarketDemandProcessor();
        var races = DataModelLoader.loadRaces();
        var startingHub = hubWithChipFeedPrices(initial.commercialHubs().getFirst(), 10, 0.1);
        var productionState = initial.toBuilder().empires(List.of(owner)).industrialFacilities(List.of(chipper))
                .commercialHubs(List.of(startingHub)).build();

        var priorPriceDemand = processor.refresh(productionState, races);
        var repriced = new MarketProcessor().updateCommercialHubs(productionState, priorPriceDemand);
        var repricedState = productionState.withCommercialHubs(repriced);
        var currentDemand = processor.refresh(repricedState, races).getFirst();
        var baselineDemand = processor.refresh(initial.withCommercialHubs(repriced), races).getFirst();
        var currentRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.forFacility(repricedState, chipper);

        String selectedInput = currentRecipe.inputsKg().keySet().iterator().next();
        String alternateInput = selectedInput.equals("agricultural_biomass") ? "sawn_timber" : "agricultural_biomass";
        assertTrue(currentDemand.activeOrders().get(selectedInput).demandKg()
                > baselineDemand.activeOrders().get(selectedInput).demandKg());
        assertEquals(baselineDemand.activeOrders().get(alternateInput).demandKg(),
                currentDemand.activeOrders().get(alternateInput).demandKg(), 1e-6);
    }

    @Test
    void higherPricesReduceForecastDemandWithEssentialsLessElasticThanLuxuryGoods() throws IOException {
        var initial = state(1_000L);
        var baselineHub = new MarketDemandProcessor().refresh(initial, DataModelLoader.loadRaces()).getFirst();
        var orders = new java.util.HashMap<>(baselineHub.activeOrders());
        for (String resource : List.of("food_matrix", "luxury_goods")) {
            var old = orders.get(resource);
            double reference = Math.max(MarketProcessor.basePricePerKg(resource),
                    old == null ? 0 : old.pricePerKg());
            orders.put(resource, new MarketOrder(resource, old == null ? 0 : old.supplyKg(),
                    old == null ? 0 : old.demandKg(), reference * 2, old == null ? 0 : old.shortcomingScore()));
        }
        var expensiveHub = baselineHub.withInventory(initial.turn(), baselineHub.currentStoredWeightKg(), orders);
        var expensiveState = initial.withCommercialHubs(List.of(expensiveHub));
        var expensiveDemand = new MarketDemandProcessor().refresh(expensiveState, DataModelLoader.loadRaces()).getFirst();

        double foodDemand = baselineHub.activeOrders().get("food_matrix").demandKg();
        double luxuryDemand = baselineHub.activeOrders().get("luxury_goods").demandKg();
        double expensiveFoodDemand = expensiveDemand.activeOrders().get("food_matrix").demandKg();
        double expensiveLuxuryDemand = expensiveDemand.activeOrders().get("luxury_goods").demandKg();

        assertTrue(foodDemand > 0);
        assertTrue(luxuryDemand > 0);
        assertTrue(expensiveFoodDemand < foodDemand);
        assertTrue(expensiveLuxuryDemand < luxuryDemand);
        assertTrue(expensiveLuxuryDemand / luxuryDemand < expensiveFoodDemand / foodDemand);
    }

    @Test
    void householdDemandResponseRespectsConfiguredFloorAndCeiling() {
        var policy = MarketDemandPriceResponsePolicy.current();
        double referencePrice = MarketProcessor.basePricePerKg("luxury_goods");
        var expensive = new CommercialHub("hub", "body", 0, 0, 0, 0,
                Map.of("luxury_goods", new MarketOrder("luxury_goods", 0, 0,
                        referencePrice * 100, 0)));
        var subsidized = new CommercialHub("hub", "body", 0, 0, 0, 0,
                Map.of("luxury_goods", new MarketOrder("luxury_goods", 0, 0,
                        referencePrice * .01, 0)));

        assertEquals(25, policy.adjustedDemand("luxury_goods", 100, expensive), 1e-9);
        assertEquals(200, policy.adjustedDemand("luxury_goods", 100, subsidized), 1e-9);
    }

    private CommercialHub hubWithChipFeedPrices(CommercialHub template, double biomassPrice, double timberPrice) {
        var orders = new java.util.HashMap<>(template.activeOrders());
        orders.put("agricultural_biomass", new MarketOrder("agricultural_biomass", 40_000, 0, biomassPrice, 0));
        orders.put("sawn_timber", new MarketOrder("sawn_timber", 40_000, 0, timberPrice, 0));
        return template.withInventory(0, 80_000, orders);
    }

    @Test
    void shipsAtAHubCreatePropellantAndReactorReplenishmentDemand() throws IOException {
        ShipDesign design = new ShipDesign("fission", "Thermal ship", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_fission_thruster"),
                "steel", 0, 10_000, 1_000, 300, 0, 1, 0, 850_000, true, false);
        ShipInstance ship = new ShipInstance("ship", design.id(), "terran",
                100, 0, 0, Map.of());
        Fleet fleet = new Fleet("fleet", "Fleet", "terran", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.orbit("earth")));
        GameState state = state(1_000L).toBuilder().shipDesigns(List.of(design))
                .fleets(List.of(fleet)).build();
        CommercialHub hub = new MarketDemandProcessor().refresh(state,
                DataModelLoader.loadRaces()).getFirst();
        assertTrue(hub.activeOrders().get("hydrogen_gas").demandKg() > 0);
        assertTrue(hub.activeOrders().get("refined_uranium").demandKg() > 0.01);
        ShipInstance thorium = new ShipInstance("ship", design.id(), "terran",
                100, 0, 100, Map.of("refined_thorium", 0.12));
        GameState usingThorium = state.withFleets(List.of(fleet.withShips(List.of(thorium))));
        CommercialHub preferred = new MarketDemandProcessor().refresh(usingThorium,
                DataModelLoader.loadRaces()).getFirst();
        assertTrue(preferred.activeOrders().get("refined_thorium").demandKg() > 0.0);
    }

    @Test
    void stationResidentsCreateOrbitalConsumerDemand() throws IOException {
        GameState initial = state(1_000L);
        StationModule habitation = new StationModule("hab", "Habitation", StationModule.TYPE_HABITATION,
                6, 12_000, 30, 0, Map.of(), "technician", 3, true);
        OrbitalStation station = new OrbitalStation("station", "Orbital home", "sol", "earth",
                "terran", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 40, List.of(habitation),
                Map.of(), 0, 30, 0, 0, 100, 100, "steel", 1, true,
                List.of(new Population("human", Map.of(25, 200L))));
        CommercialHub orbitalHub = new CommercialHub("hub_station", station.id(), 0.05,
                50_000, 10_000, 10, Map.of());
        GameState populated = initial.toBuilder().orbitalStations(List.of(station))
                .commercialHubs(List.of(initial.commercialHubs().getFirst(), orbitalHub)).build();

        CommercialHub demand = new MarketDemandProcessor().refresh(populated,
                DataModelLoader.loadRaces()).stream().filter(hub -> "hub_station".equals(hub.id()))
                .findFirst().orElseThrow();
        assertTrue(demand.activeOrders().get("food_matrix").demandKg() > 0.0);
        assertTrue(demand.activeOrders().get("consumer_goods").demandKg() > 0.0);
        assertTrue(demand.activeOrders().get("refined_iron").demandKg() > 0.0);
    }

    @Test
    void asteroidMiningFacilityReceivesAHubForItsExports() throws IOException {
        GameState initial = state(1_000L);
        SolarSystem oldSystem = initial.solarSystems().getFirst();
        AsteroidBelt belt = new AsteroidBelt("belt", "Outer belt", "", List.of("iron_ore"), List.of());
        SolarSystem system = new SolarSystem(oldSystem.id(), oldSystem.name(), oldSystem.description(),
                oldSystem.x(), oldSystem.y(), oldSystem.z(), oldSystem.sunMass(),
                oldSystem.sunDiameter(), oldSystem.sunColor(), oldSystem.planets(), List.of(belt));
        IndustrialFacility mine = new IndustrialFacility("belt_mine", "belt", "mining_outpost",
                "terran", IndustrialFacility.PUBLIC_STATE, 1, 100, "miner", false, 0.0);
        Empire old = initial.empires().getFirst();
        Empire researched = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(),
                old.treasuryCredits(), old.corporateTaxRate(), old.controlledSystemIds(),
                old.ministries(), old.systemGovernorAssignments(), List.of("industrial_production", "mining_outpost"),
                old.activeShipDesignIds());
        GameState mining = initial.toBuilder().solarSystems(List.of(system))
                .industrialFacilities(List.of(mine)).empires(List.of(researched)).build();

        CommercialHub beltHub = new MarketDemandProcessor().refresh(mining,
                DataModelLoader.loadRaces()).stream().filter(hub -> "belt".equals(hub.entityId()))
                .findFirst().orElseThrow();
        assertTrue(beltHub.activeOrders().get("iron_ore").demandKg() > 0.0,
                "The local market stockpile should create a baseline ore sink");
        assertTrue(beltHub.activeOrders().get("food_matrix").demandKg() > 0.0);
    }

    private GameState state(long residents) {
        Population population = new Population("human", Map.of(25, residents));
        Planet planet = new Planet("earth", "Earth", "", 5.97e24, 9.81,
                149_600_000.0, 0.0, 12_742.0, "terrestrial", "nitrogen_oxygen",
                true, 0.71, List.of(), List.of(), List.of(population));
        SolarSystem system = new SolarSystem("sol", "Sol", "", 0.0, 0.0, 0.0,
                1.989e30, 1_392_700.0, "yellow", List.of(planet), List.of());
        Empire empire = new Empire("terran", "Terran", "human", "Individualist", 0.0,
                0.15, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        CommercialHub hub = new CommercialHub("hub_earth", "earth", 0.05, 1_000.0,
                150.0, 15.0, Map.of("food_matrix",
                new MarketOrder("food_matrix", 150.0, 1.0, 2.0, 0.0)));
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(empire))
                .commercialHubs(List.of(hub)).build();
    }
}

package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.MunicipalMaterialPolicy;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TitaniumIndustryTest {
    private static final List<String> APPS = List.of("titanium_ore_mining", "titanium_ore_beneficiation",
            "titanium_chlorination", "titanium_chloride_distillation", "argon_gas_extraction", "titanium_refining",
            "titanium_sponge_melting", "titanium_dioxide_oxidation", "titanium_scrap_preparation",
            "titanium_scrap_remelting", "alloy_titanium_aluminide", "titanium_aluminide_remelting",
            "titanium_parts_machining", "titanium_pigment_compounding", "titanium_pigmented_polymer_remelting");

    @Test void separateMetalAndPigmentRoutesConserveElementsAndScaleCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg,
                    account.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, account);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe, generation.recipe(), app);
            assertEquals(1000, recipe.work().equipment().referenceCrew(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(
                    kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
            if (recipe.extractsDeposit()) assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-6);
        }
        assertTrue(recipe("titanium_refining").outputsKg().containsKey("titanium_sponge"));
        assertFalse(recipe("titanium_refining").inputsKg().containsKey("titanium_ore"));
        assertFalse(recipe("titanium_dioxide_oxidation").outputsKg().containsKey("refined_titanium"));
        assertFalse(recipe("titanium_dioxide_oxidation").inputsKg().containsKey("refined_magnesium"));
        assertEquals(100000, recipe("titanium_sponge_melting").outputsKg().get("refined_titanium"));
        assertEquals(100000 / .6, recipe("titanium_dioxide_oxidation").outputsKg().get("industrial_titanium_dioxide"));
        assertEquals(10000, recipe("titanium_parts_machining").outputsKg().get("titanium_scrap"));
        var policy = MunicipalMaterialPolicy.load();
        assertTrue(policy.recovery().containsKey("titanium_pigmented_polypropylene"));
        assertEquals("titanium_scrap", policy.recovery().get("finished_titanium_parts").materialId());
        assertEquals("titanium_aluminide_scrap", policy.recovery().get("titanium_aluminide").materialId());
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        for (String material : List.of("titanium_ore", "argon_gas")) assertTrue(geology.geologicalDeposits().stream()
                .anyMatch(d -> d.planetId().equals("earth") && d.materialId().equals(material) && !d.isDiscovered()));
    }

    @Test void titaniumScrapRemeltingDoesNotConsumeOxidizer() {
        for (String remelting : List.of("titanium_scrap_remelting", "orbital_titanium_scrap_remelting")) {
            var remeltRecipe = recipe(remelting);
            assertFalse(remeltRecipe.inputsKg().containsKey("oxygen_gas"), remelting);
            assertFalse(remeltRecipe.outputsKg().containsKey("titanium_remelting_dross"), remelting);
            assertEquals(5000, remeltRecipe.outputsKg().get("titanium_scrap"), remelting);
            assertEquals(remeltRecipe, DevelopmentKnowledge.definition(remelting).generation(1).recipe(), remelting);
        }
    }

    @Test void krollRegenerationIsPhysicalPaidAndRequiresMakeup() throws Exception {
        var reduction = execute(world("titanium_refining"), "titanium_refining", 1).industryAccounts().getFirst();
        double chloride = reduction.producedKg().get("anhydrous_magnesium_chloride");
        var state = world("magnesium_chloride_electrolysis"); var orders = orders(state);
        orders.put("anhydrous_magnesium_chloride", orders.get("anhydrous_magnesium_chloride").withSupply(chloride));
        var regeneration = execute(withOrders(state, orders), "magnesium_chloride_electrolysis", 1);
        var recovered = regeneration.industryAccounts().getFirst();
        assertEquals(96190.4761904762, recovered.producedKg().get("refined_magnesium"), 1e-5);
        assertEquals(298791.6666666667, recovered.producedKg().get("chlorine_gas"), 1e-5);
        assertEquals(4809.5238095238, 115000 - reduction.producedKg().get("refined_magnesium")
                - recovered.producedKg().get("refined_magnesium"), 1e-5);
        assertEquals(21208.3333333333, 320000 - recovered.producedKg().get("chlorine_gas"), 1e-5);
        double primaryEnergy = List.of("titanium_chlorination", "titanium_chloride_distillation", "titanium_refining",
                "titanium_sponge_melting").stream().mapToDouble(id -> recipe(id).work().energyKwhPerBatch()).sum()
                + regeneration.productionEnergyKwh().get("earth");
        assertEquals(2204285.714285714, primaryEnergy, .01);
        assertTrue(execute(withOrders(state, Map.of()), "magnesium_chloride_electrolysis", 1)
                .industryAccounts().getFirst().producedKg().isEmpty());
    }

    @Test void actualOreAndSortedScrapRespectGradeSupplyAndEnergy() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        var oreMaterial = DataModelLoader.loadMaterials().stream()
                .filter(material -> material.id().equals("titanium_ore")).findFirst().orElseThrow();
        assertEquals(4, oreMaterial.depositAssays().size());
        for (var assay : oreMaterial.depositAssays()) {
            double grade = assay.massPercent().get("Ti");
            var state = world("titanium_ore_beneficiation"); var orders = orders(state); var feed = orders.get("titanium_ore");
            orders.put("titanium_ore", feed.withInventory(new OreInventory(List.of(new OreLot(
                    "titanium_ore", "actual", feed.supplyKg(), assay)))));
            state = withOrders(state, orders);
            var selectedRecipe = recipe("titanium_ore_beneficiation");
            var planned = AssayProcess.plan(selectedRecipe, state.commercialHubs().getFirst());
            var inputElements = assay.elementsKg(selectedRecipe.inputsKg().get("titanium_ore"));
            var outputElements = new TreeMap<String, Double>();
            planned.outputsPerBatch().lots().forEach(lot -> lot.assay().elementsKg(lot.massKg())
                    .forEach((element, kg) -> outputElements.merge(element, kg, Double::sum)));
            var elements = new HashSet<>(inputElements.keySet()); elements.addAll(outputElements.keySet());
            elements.forEach(element -> assertEquals(inputElements.getOrDefault(element, 0.0),
                    outputElements.getOrDefault(element, 0.0), 1e-4, "profile=" + assay + ", element=" + element));
            double concentrateKg = planned.recipe().outputsKg().get("rutile_concentrate");
            assertEquals(102600 * grade / 30,
                    planned.outputsPerBatch().elementsKg("rutile_concentrate", concentrateKg).get("Ti"), 1e-3);
        }
        for (String app : List.of("titanium_refining", "titanium_scrap_preparation", "titanium_scrap_remelting")) {
            var state = world(app);
            assertTrue(execute(withOrders(state, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty());
            assertTrue(execute(state, app, 0).industryAccounts().getFirst().producedKg().isEmpty());
        }
        var state = world("titanium_scrap_preparation"); var orders = orders(state); var scrap = orders.get("titanium_scrap");
        orders.put("titanium_scrap", scrap.withInventory(new OreInventory(List.of(new OreLot("titanium_scrap",
                "mixed alloy", scrap.supplyKg(), OreAssay.standard("titanium_aluminide"))))));
        assertTrue(execute(withOrders(state, orders), "titanium_scrap_preparation", 1).industryAccounts().getFirst().producedKg().isEmpty());
        var alloy = execute(world("titanium_aluminide_remelting"), "titanium_aluminide_remelting", 1).industryAccounts().getFirst();
        assertFalse(alloy.producedKg().containsKey("refined_titanium"));
        assertFalse(execute(world("titanium_pigmented_polymer_remelting"), "titanium_pigmented_polymer_remelting", 1)
                .industryAccounts().getFirst().producedKg().containsKey("refined_titanium"));
        state = world("titanium_refining"); orders = orders(state); orders.remove("argon_gas");
        var missingArgon = execute(withOrders(state, orders), "titanium_refining", 1).industryAccounts().getFirst();
        assertTrue(missingArgon.producedKg().isEmpty(), missingArgon.toString());
    }

    @Test void orbitalBeneficiationRunsFromStationDeliveredOreAndIgnoresPlanetStock() throws Exception {
        String application = "orbital_titanium_ore_beneficiation";
        String stationId = "orbital-processing-base";
        var base = world(application);
        var module = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(application)
                .module("factory-module");
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation(stationId,
                "Orbital processing base", "sol", "earth", "owner",
                com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                20, List.of(module), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var stationHub = new CommercialHub("station-hub", stationId, 0, 1_000_000, 0, 10,
                Map.of("rutile_concentrate", new MarketOrder("rutile_concentrate", 0, 6_000, 1, 0)));
        var state = base.toBuilder().industrialFacilities(List.of()).orbitalStations(List.of(station))
                .commercialHubs(List.of(base.commercialHubs().getFirst(), stationHub))
                  .industryAccounts(List.of(IndustryAccount.empty("orbital_factory_factory-module")
                          .withOperatingCash(1e12))).build();
        state = new com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor().synchronize(state);
        var facility = state.industrialFacilities().stream().filter(item -> item.planetId().equals(stationId))
                .findFirst().orElseThrow();
        double energyKwh = recipe(application).work().energyKwhPerBatch();
        var energy = Map.of(facility.id(), new ProductionWork.EnergyBudget(energyKwh, 0));
        var workers = Map.of(facility.id(), 1000);
        var industry = new IndustryMarketProcessor();

        assertTrue(FacilityManufacturingCapacity.canOperate(state, facility));
        assertTrue(com.spaceconquest.engine.economy.BusinessOperatingPlan.allowed(state, facility));

        var withoutLocalOre = industry.process(state, workers, Map.of(), workers, energy);
        var emptyStationAccount = withoutLocalOre.industryAccounts().stream()
                .filter(item -> facility.id().equals(item.facilityId())).findFirst().orElseThrow();
        assertTrue(emptyStationAccount.producedKg().values().stream().mapToDouble(Double::doubleValue).sum() < 1e-6,
                emptyStationAccount.toString());
        assertEquals(400_000.0, withoutLocalOre.hubs().stream().filter(hub -> hub.entityId().equals("earth"))
                .findFirst().orElseThrow().activeOrders().get("titanium_ore").supplyKg());

        var ore = new OreInventory(List.of(new OreLot("titanium_ore", "mine-to-station", 400_000,
                OreAssay.standard("titanium_ore"))));
        var deliveredOre = new MarketOrder("titanium_ore", 400_000, 0, 1, 0, ore);
        var deliveredHub = new CommercialHub("station-hub", stationId, 0, 1_000_000, 400_000, 10,
                Map.of("titanium_ore", deliveredOre,
                        "rutile_concentrate", new MarketOrder("rutile_concentrate", 0, 6_000, 1, 0)));
        state = state.withCommercialHubs(List.of(base.commercialHubs().getFirst(), deliveredHub));
        var localRecipe = IndustryRecipeCatalog.forFacility(state, facility);
        assertEquals(1.0, MaterialGradePolicy.planMarketInputs(localRecipe.inputsKg(), 1,
                MaterialGradePolicy.marketStock(deliveredHub), MaterialGradePolicy.catalog()).batches(), 1e-9);
        assertTrue(AssayProcess.accepts(localRecipe, deliveredHub));
        assertEquals(1.0, FactoryStaffing.replenishmentBatches(state, facility, localRecipe, deliveredHub), 1e-9);
        var processed = industry.process(state, workers, Map.of(), workers, energy);
        var account = processed.industryAccounts().stream().filter(item -> facility.id().equals(item.facilityId()))
                .findFirst().orElseThrow();
        assertEquals(180_000.0, account.producedKg().getOrDefault("rutile_concentrate", 0.0), 1e-3,
                "facility=" + facility + ", quote=" + ProductionWork.quote(state, facility, 1000)
                        + ", unlocked=" + IndustryRecipeCatalog.isUnlocked(state, facility, state.empires().getFirst())
                        + ", account=" + account);
        assertEquals(220_000.0, account.producedKg().getOrDefault("titanium_ore_beneficiation_residue", 0.0), 1e-3);
        assertEquals(energyKwh, processed.productionEnergyKwh().get(stationId), 1e-3);
        assertEquals(102_600.0, account.oreInventory().assay("rutile_concentrate", 180_000)
                .elementsKg(180_000).get("Ti"), 1e-3);
        assertEquals(0.0, processed.hubs().stream().filter(hub -> hub.entityId().equals(stationId))
                .findFirst().orElseThrow().activeOrders().get("titanium_ore").supplyKg(), 1e-3);
    }

    @Test void orbitalOreMovesFromStationDeliveryThroughProcessingAndFreighterShipment() throws Exception {
        String application = "orbital_titanium_ore_beneficiation";
        String stationId = "orbital-processing-base";
        var base = world(application);
        var factory = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(application)
                .module("factory-module");
        var warehouse = new com.spaceconquest.engine.macrostructure.StationModule("warehouse", "External storage",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_STORAGE, 1, 100, 0, 0,
                Map.of(), "technician", 0, true, 0, 0, 1_000_000, 0, 0, 0, 0, null);
        var hangar = new com.spaceconquest.engine.macrostructure.StationModule("hangar", "Cargo hangar",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_CIVILIAN_HANGAR, 1, 100, 0, 0,
                Map.of(), "technician", 0, true, 0, 0, 500_000, 0, 0, 0, 0, null);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation(stationId,
                "Orbital processing base", "sol", "earth", "owner",
                com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                20, List.of(factory, warehouse, hangar), Map.of("titanium_ore", 400_000.0),
                0, 0, 0, 0, 100, 100, "steel", 0, true)
                .withCargoAndOre(Map.of("titanium_ore", 400_000.0), new OreInventory(List.of(
                        new OreLot("titanium_ore", "mine-to-station", 400_000,
                                OreAssay.standard("titanium_ore")))));
        var destinationStation = new com.spaceconquest.engine.macrostructure.OrbitalStation("consumer-station",
                "Consumer station", "sol", "earth", "owner",
                com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                10, List.of(warehouse), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var stationHub = new CommercialHub("station-hub", stationId, 0, 1_000_000, 0, 10,
                Map.of("titanium_ore", new MarketOrder("titanium_ore", 0, 0, 1, 0),
                        "rutile_concentrate", new MarketOrder("rutile_concentrate", 0, 6_000, 1, 0),
                        "titanium_ore_beneficiation_residue", new MarketOrder(
                                "titanium_ore_beneficiation_residue", 0, 8_000, 1, 0)));
        var destinationHub = new CommercialHub("consumer-hub", destinationStation.id(), 0,
                1_000_000, 0, 10, Map.of("rutile_concentrate",
                new MarketOrder("rutile_concentrate", 0, 10_000, 10, 1)));
        var state = base.toBuilder().industrialFacilities(List.of()).orbitalStations(List.of(station, destinationStation))
                .commercialHubs(List.of(base.commercialHubs().getFirst(), stationHub, destinationHub))
                .industryAccounts(List.of(IndustryAccount.empty(
                        com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor
                                .facilityId(factory.id())).withOperatingCash(1e12)))
                .householdAccounts(List.of(new com.spaceconquest.engine.economy.HouseholdAccount(stationId,
                        "sol", "owner", "human", "industrial_worker", 100_000, 1e9, 0, 0, 0, 0,
                        Map.of(), 1, 1, 0, 0, null, null)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e12),
                        new MarketAccount(stationHub.id(), 1e12), new MarketAccount(destinationHub.id(), 1e12)))
                .build();
        state = new com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor().synchronize(state);

        state = new com.spaceconquest.engine.macrostructure.OrbitalStationCargoStorageProcessor().storeCargo(state);
        var storedOre = state.commercialHubs().stream().filter(hub -> hub.id().equals(stationHub.id()))
                .findFirst().orElseThrow();
        assertEquals(400_000, storedOre.activeOrders().get("titanium_ore").supplyKg(), 1e-3);
        assertEquals("mine-to-station", storedOre.activeOrders().get("titanium_ore")
                .oreInventory().lots().getFirst().originId());
        assertTrue(state.orbitalStations().getFirst().storedCargoKg().isEmpty());

        var facility = state.industrialFacilities().stream().filter(item -> item.planetId().equals(stationId))
                .findFirst().orElseThrow();
        double energyKwh = recipe(application).work().energyKwhPerBatch();
        var workers = Map.of(facility.id(), 1000);
        var processed = new IndustryMarketProcessor().process(state, workers, Map.of(), workers,
                Map.of(facility.id(), new ProductionWork.EnergyBudget(energyKwh, 0)));
        var account = processed.industryAccounts().stream().filter(item -> item.facilityId().equals(facility.id()))
                .findFirst().orElseThrow();
        assertEquals(180_000, account.producedKg().get("rutile_concentrate"), 1e-3);
        assertEquals(220_000, account.producedKg().get("titanium_ore_beneficiation_residue"), 1e-3);
        var processedHub = processed.hubs().stream().filter(hub -> hub.id().equals(stationHub.id()))
                .findFirst().orElseThrow();
        assertEquals(180_000, processedHub.activeOrders().get("rutile_concentrate").supplyKg(), 1e-3);
        assertEquals(220_000, processedHub.activeOrders()
                .get("titanium_ore_beneficiation_residue").supplyKg(), 1e-3);

        var design = new com.spaceconquest.engine.ship.ShipDesign("freighter-design", "Ore freighter", "owner",
                com.spaceconquest.engine.ship.ShipRole.CARGO_TRANSPORT, "steel", List.of(), "steel", 0,
                100_000, 50_000, 0, 0, 1, 0, 0, true, false);
        var ship = new com.spaceconquest.engine.ship.ShipInstance("freighter", design.id(), "owner",
                100, 0, 0, Map.of());
        var fleet = new com.spaceconquest.engine.ship.Fleet("freight-fleet", "Ore freighter", "owner",
                "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                com.spaceconquest.engine.ship.FleetLocation.at(
                        com.spaceconquest.engine.ship.FleetLocation.Site.docked(stationId)));
        var route = new com.spaceconquest.engine.logistics.TradeRoute("rutile-shipment", "Rutile shipment",
                "owner", stationHub.id(), destinationHub.id(), "rutile_concentrate", 10_000, 0,
                100_000, List.of(ship.id()), 0, true);
        state = state.toBuilder().empires(processed.empires()).corporations(processed.corporations())
                .commercialHubs(processed.hubs()).marketAccounts(processed.marketAccounts())
                .industryAccounts(processed.industryAccounts()).fleets(List.of(fleet)).shipDesigns(List.of(design))
                .tradeRoutes(List.of(route)).build();

        var logistics = new com.spaceconquest.engine.logistics.LogisticsProcessor();
        var loaded = logistics.processTradeRoutes(state).state();
        assertEquals(10_000, loaded.fleets().getFirst().ships().getFirst()
                .storedCargoKg().get("rutile_concentrate"), 1e-3);
        assertEquals(10_000, loaded.fleets().getFirst().ships().getFirst()
                .oreInventory().massKg("rutile_concentrate"), 1e-3);
        var arrived = loaded.withFleets(List.of(loaded.fleets().getFirst().withLocation(
                com.spaceconquest.engine.ship.FleetLocation.at(
                        com.spaceconquest.engine.ship.FleetLocation.Site.docked(destinationStation.id())))));
        var delivered = logistics.processTradeRoutes(arrived).state();
        var destinationStock = delivered.commercialHubs().stream()
                .filter(hub -> hub.id().equals(destinationHub.id())).findFirst().orElseThrow()
                .activeOrders().get("rutile_concentrate");
        assertEquals(10_000, destinationStock.supplyKg(), 1e-3);
        assertEquals(10_000, destinationStock.oreInventory().massKg("rutile_concentrate"), 1e-3);
        assertEquals("process:" + application, destinationStock.oreInventory().lots().getFirst().originId());
    }

    @Test void orbitalChromiteAndHeavySandsProduceOnTheStationGrid() throws Exception {
        for (String application : List.of("orbital_chromite_beneficiation",
                "orbital_heavy_sands_beneficiation")) assertOrbitalProductionRunsOnStationGrid(application);
    }

    @Test void orbitalDownstreamRoutesConsumeStationMarketFeed() throws Exception {
        for (String application : List.of("orbital_chromate_roasting_leaching",
                "orbital_ferrochromium_smelting", "orbital_titanium_chlorination",
                "orbital_titanium_chloride_distillation", "orbital_zircon_chlorination",
                "orbital_zirconium_hafnium_reduction", "orbital_magnesium_chloride_electrolysis",
                "orbital_titanium_refining", "orbital_titanium_sponge_melting",
                "orbital_alloy_titanium_aluminide", "orbital_titanium_aluminide_remelting",
                "orbital_titanium_parts_machining", "orbital_titanium_scrap_preparation",
                "orbital_titanium_scrap_remelting", "orbital_coal_direct_reduced_iron",
                "orbital_electric_arc_steelmaking", "orbital_steel_casting_rolling",
                "orbital_copper_flotation", "orbital_copper_smelting", "orbital_copper_refining",
                "orbital_sulfuric_acid_production", "orbital_carbon_monoxide_methanol_synthesis",
                "orbital_battery_electrolyte_manufacturing", "orbital_water_electrolysis",
                "orbital_sabatier_water_recovery", "orbital_methane_gas_liquefaction")) {
            var recipe = recipe(application);
            var base = world(application);
            var design = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(application);
            assertNotNull(design);
            var factory = design.module(application + "-factory");
            var station = new com.spaceconquest.engine.macrostructure.OrbitalStation(application + "-station",
                    "Orbital chromium plant", "sol", "earth", "owner",
                    com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                    20, List.of(factory), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
            var orders = new TreeMap<String, MarketOrder>();
            recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0,
                    Set.of("chromium_ore", "iron_ore", "copper_ore", "copper_concentrate", "blister_copper",
                            "direct_reduced_iron", "steel_scrap", "crude_steel",
                            "rutile_concentrate", "titanium_scrap", "clean_titanium_swarf",
                            "crude_titanium_tetrachloride",
                            "titanium_tetrachloride", "titanium_sponge", "refined_titanium",
                            "zircon_concentrate").contains(id)
                            ? new OreInventory(List.of(new OreLot(id, assaySource(application, id),
                            kg, OreAssay.standard(id))))
                            : OreInventory.empty())));
            recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                    ? new MarketOrder(id, 0, kg, 1, 0)
                    : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                            old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
            recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, existing) -> new MarketOrder(id,
                    existing == null ? 0 : existing.supplyKg(), kg / 30 + 1, 1, 0,
                    existing == null ? OreInventory.empty() : existing.oreInventory())));
            double inputMassKg = recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
            double outputMassKg = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
            var hub = new CommercialHub(application + "-station-hub", station.id(), 0,
                    Math.max(2_000_000, inputMassKg + outputMassKg + 1_000), inputMassKg, 10, orders,
                    recipe.outputsKg().entrySet().stream().collect(java.util.stream.Collectors.toMap(
                            Map.Entry::getKey, output -> new com.spaceconquest.engine.market.HubStockTarget(
                                    output.getValue() * 0.9, output.getValue()))));
            var state = base.toBuilder().industrialFacilities(List.of()).orbitalStations(List.of(station))
                    .commercialHubs(List.of(base.commercialHubs().getFirst(), hub))
                    .industryAccounts(List.of(IndustryAccount.empty(
                            com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor
                                    .facilityId(factory.id())).withOperatingCash(1e12)))
                    .marketAccounts(List.of(new MarketAccount("hub", 1e12), new MarketAccount(hub.id(), 1e12)))
                    .build();
            state = new com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor().synchronize(state);
            var facility = state.industrialFacilities().stream().filter(item -> item.planetId().equals(station.id()))
                    .findFirst().orElseThrow();
            var stationHub = state.commercialHubs().stream().filter(item -> item.id().equals(hub.id()))
                    .findFirst().orElseThrow();
            assertTrue(AssayProcess.accepts(recipe, stationHub), application + " rejected feed assay");
            assertTrue(ProcessInput.assaysSupported(recipe, facility.planetId(), state.geologicalDeposits()),
                    application + " has unsupported input provenance");
            assertTrue(com.spaceconquest.engine.industry.DevelopedFactory.canOperate(state, facility),
                    application + " lacks installed process capability");
            assertTrue(com.spaceconquest.engine.industry.IndustryRecipeCatalog.isUnlocked(state, facility,
                    state.empires().getFirst()), application + " is not unlocked");
            assertTrue(com.spaceconquest.engine.industry.FacilityManufacturingCapacity.canOperate(state, facility),
                    application + " lacks installed capacity");
            assertTrue(com.spaceconquest.engine.economy.BusinessOperatingPlan.allowed(state, facility),
                    application + " is not funded to operate");
            var marketPlan = MaterialGradePolicy.planMarketInputs(recipe.inputsKg(), 1,
                    MaterialGradePolicy.marketStock(stationHub), MaterialGradePolicy.catalog());
            assertEquals(1.0, marketPlan.batches(), 1e-6, application + " lacks local inputs "
                    + marketPlan.purchaseKg());
            var assayPlan = AssayProcess.plan(recipe, stationHub);
            if (assayPlan != null) {
                var plannedInputs = MaterialGradePolicy.planMarketInputs(assayPlan.recipe().inputsKg(), 1,
                        MaterialGradePolicy.marketStock(stationHub), MaterialGradePolicy.catalog());
                assertEquals(1.0, plannedInputs.batches(), 1e-6,
                        application + " assay-adjusted recipe lacks local inputs " + plannedInputs.purchaseKg());
            }
            var productionQuote = ProductionWork.quote(state, facility, 1000);
            assertTrue(productionQuote.batchesPerDay() > 0,
                    application + " has no process throughput: " + productionQuote);
            assertEquals(recipe.work().energyKwhPerBatch(), ProductionWork.definition(state, facility).energyKwhPerBatch(),
                    1e-6, application + " work data differs between recipe and installed generation");
            assertTrue(FactoryStaffing.replenishmentBatches(state, facility, recipe, stationHub) > 0,
                    application + " has no requested output replenishment");
            assertTrue(facility.allocatedWorkers() > 0,
                    application + " has no allocated workers: " + facility);
            assertTrue(facility.getEffectiveThroughputMultiplier() > 0,
                    application + " has no facility throughput multiplier: " + facility);
            assertTrue(com.spaceconquest.engine.technology.ApplicationProduction
                    .modifiersForFacility(state, facility).effectMultiplier() > 0,
                    application + " has no active application modifier");
            assertTrue(FactoryOutputStorage.maximumBatches(state, facility, recipe) > 0,
                    application + " has no retained output capacity");
            assertTrue(ProcessInput.maximumBatches(state, facility.planetId(), recipe.inputSources(),
                    state.geologicalDeposits()) > 0, application + " has no available process inputs");
            var workers = Map.of(facility.id(), 1000);
            var result = new IndustryMarketProcessor().process(state, workers, Map.of(), workers,
                    Map.of(facility.id(), new ProductionWork.EnergyBudget(recipe.work().energyKwhPerBatch(), 0)));
            var account = result.industryAccounts().stream().filter(item -> item.facilityId().equals(facility.id()))
                    .findFirst().orElseThrow();
            var expectedOutputs = assayPlan == null ? recipe.outputsKg() : assayPlan.recipe().outputsKg();
            double completedBatches = expectedOutputs.entrySet().stream().filter(entry -> entry.getValue() > 0)
                    .mapToDouble(entry -> account.producedKg().getOrDefault(entry.getKey(), 0.0) / entry.getValue())
                    .min().orElse(0);
            assertTrue(completedBatches > 0 && completedBatches <= 1 + 1e-6,
                    application + " produced invalid batch fraction " + completedBatches);
            expectedOutputs.forEach((id, kg) -> {
                assertEquals(kg * completedBatches, account.producedKg().getOrDefault(id, 0.0), 1e-3,
                        application + "/" + id + " account=" + account);
                var outputOrder = result.hubs().stream().filter(item -> item.id().equals(hub.id())).findFirst()
                        .orElseThrow().activeOrders().get(id);
                assertNotNull(outputOrder, id);
                assertTrue(outputOrder.supplyKg() + account.soldKg().getOrDefault(id, 0.0)
                        + account.unsoldStockKg().getOrDefault(id, 0.0) + 1e-3 >= kg * completedBatches,
                        application + "/" + id + " was neither stored nor sold: " + account);
            });
            recipe.inputsKg().keySet().forEach(id -> {
                if (recipe.outputsKg().containsKey(id)) return;
                var outputOrder = result.hubs().stream().filter(item -> item.id().equals(hub.id()))
                        .findFirst().orElseThrow().activeOrders().get(id);
                double startingKg = hub.activeOrders().get(id).supplyKg();
                double inputPerBatch = assayPlan == null ? recipe.inputsKg().get(id)
                        : assayPlan.recipe().inputsKg().get(id);
                assertEquals(Math.max(0, startingKg - inputPerBatch * completedBatches), outputOrder.supplyKg(),
                        1e-3, application + " input stock after processing " + id);
            });
        }
    }

    @Test void orbitalSulfuricAcidCapturesUnreactedStationInputs() {
        var recipe = recipe("orbital_sulfuric_acid_production");
        var plan = AssayProcess.plan(recipe, null);
        assertNotNull(plan);
        var outputs = plan.recipe().outputsKg();
        assertEquals(99_700, outputs.get("sulfuric_acid"), 1e-3);
        assertEquals(recipe.inputsKg().get("sulfur_dioxide_gas") * 0.003,
                outputs.get("sulfur_dioxide_gas"), 1e-3);
        assertEquals(recipe.inputsKg().get("oxygen_gas") * 0.003,
                outputs.get("oxygen_gas"), 1e-3);
        assertEquals(recipe.inputsKg().get("purified_water") * 0.003,
                outputs.get("purified_water"), 1e-3);
        assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                outputs.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-3);
    }

    @Test void orbitalGasCoproductsRemainAtTheFactoryWithoutMarketBuyers() throws Exception {
        String application = "orbital_chromate_roasting_leaching";
        var recipe = recipe(application);
        var base = world(application);
        var factory = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(application)
                .module("chromate-factory");
        String stationId = "chromate-station";
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation(stationId,
                "Chromate processing station", "sol", "earth", "owner",
                com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                20, List.of(factory), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> new MarketOrder(id,
                old == null ? 0 : old.supplyKg(), 0, 1, 0,
                old == null ? com.spaceconquest.engine.industry.OreInventory.empty() : old.oreInventory())));
        var targets = Map.of("sodium_chromate", new com.spaceconquest.engine.market.HubStockTarget(
                0, recipe.outputsKg().get("sodium_chromate")));
        double inputMass = recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        var hub = new CommercialHub("chromate-station-hub", stationId, 0, inputMass * 2,
                inputMass, 10, orders, targets);
        String facilityId = com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor
                .facilityId(factory.id());
        var state = base.toBuilder().industrialFacilities(List.of()).orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).industryAccounts(List.of(IndustryAccount.empty(facilityId)
                        .withOperatingCash(1e12))).marketAccounts(List.of(new MarketAccount(hub.id(), 1e12))).build();
        state = new com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor().synchronize(state);
        var workers = Map.of(facilityId, 1000);

        var result = new IndustryMarketProcessor().process(state, workers, Map.of(), workers,
                Map.of(facilityId, new ProductionWork.EnergyBudget(recipe.work().energyKwhPerBatch(), 0)));

        var account = result.industryAccounts().stream().filter(item -> item.facilityId().equals(facilityId))
                .findFirst().orElseThrow();
        assertEquals(33_458.425045160046, account.producedKg().get("oxygen_gas"), 1e-3);
        assertEquals(33_458.425045160046, account.unsoldStockKg().get("oxygen_gas"), 1e-3);
        var stationHub = result.hubs().stream().filter(item -> item.id().equals(hub.id())).findFirst().orElseThrow();
        assertEquals(0, stationHub.activeOrders().get("oxygen_gas").supplyKg(), 1e-3);
        assertEquals(0, stationHub.activeOrders().get("oxygen_gas").demandKg(), 1e-3);
    }

    private static String assaySource(String application, String materialId) {
        return switch (materialId) {
            case "chromium_ore" -> "process:orbital_chromite_beneficiation";
            case "iron_ore" -> "process:mining_outpost";
            case "copper_ore" -> "process:copper_ore_mining";
            case "copper_concentrate" -> "process:orbital_copper_flotation";
            case "blister_copper" -> "process:orbital_copper_smelting";
            case "carbon_monoxide_gas" -> "process:orbital_ferrochromium_smelting";
            case "direct_reduced_iron" -> "process:orbital_coal_direct_reduced_iron";
            case "steel_scrap" -> "process:orbital_steel_casting_rolling";
            case "crude_steel" -> "process:orbital_electric_arc_steelmaking";
            case "rutile_concentrate" -> "process:orbital_titanium_ore_beneficiation";
            case "crude_titanium_tetrachloride" -> "process:orbital_titanium_chlorination";
            case "titanium_tetrachloride" -> "process:orbital_titanium_chloride_distillation";
            case "titanium_sponge" -> "process:orbital_titanium_refining";
            case "refined_titanium" -> "process:orbital_titanium_sponge_melting";
            case "titanium_scrap" -> "process:orbital_titanium_parts_machining";
            case "clean_titanium_swarf" -> "process:orbital_titanium_scrap_preparation";
            case "zircon_concentrate" -> "process:orbital_heavy_sands_beneficiation";
            default -> "process:" + application;
        };
    }

    private void assertOrbitalProductionRunsOnStationGrid(String application) throws Exception {
        var recipe = recipe(application);
        String input = recipe.inputsKg().keySet().stream().sorted().findFirst().orElseThrow();
        double inputKg = recipe.inputsKg().get(input);
        var base = world(application);
        var factory = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(application)
                .module("factory-module");
        var warehouse = new com.spaceconquest.engine.macrostructure.StationModule("warehouse", "External storage",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_STORAGE, 1, 100, 0, 0,
                Map.of(), "technician", 0, true, 0, 0, 2_000_000, 0, 0, 0, 0, null);
        var hangar = new com.spaceconquest.engine.macrostructure.StationModule("hangar", "Cargo hangar",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_CIVILIAN_HANGAR, 1, 100, 0, 0,
                Map.of(), "technician", 0, true, 0, 0, 2_000_000, 0, 0, 0, 0, null);
        String stationId = "station-" + application;
        var command = new com.spaceconquest.engine.macrostructure.StationModule("command", "Command core",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_CONTROL, 6, 12_000, 50, 0,
                Map.of(), "bureaucrat", 0, true, 0, 0, 0, 0, 0, 0, 0, null);
        var panels = new ArrayList<com.spaceconquest.engine.macrostructure.StationModule>();
        for (int index = 0; index < 80; index++) panels.add(new com.spaceconquest.engine.macrostructure.StationModule(
                "array-" + index, "Orbital solar array",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_SOLAR_ARRAY, 4, 2500,
                0, 500, Map.of(), "technician", 0, true, 0, 0, 0, 0, 0, 0, 0, null));
        var stationModules = new ArrayList<>(List.of(factory, warehouse, hangar, command));
        stationModules.addAll(panels);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation(stationId, "Processing base",
                "sol", "earth", "owner", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                400, stationModules, Map.of(input, inputKg), 40_000, 65, 0, 0, 100, 100,
                "steel", 0, true, List.of(new Population("human", Map.of(25, 100_000L))), null, null)
                .withCargoAndOre(Map.of(input, inputKg), new OreInventory(List.of(
                new OreLot(input, "shipment-" + input, inputKg, OreAssay.standard(input)))));
        var stationOrders = new TreeMap<String, MarketOrder>();
        stationOrders.put(input, new MarketOrder(input, 0, 0, 1, 0));
        recipe.outputsKg().forEach((id, kg) -> stationOrders.put(id,
                new MarketOrder(id, 0, kg / 30 + 1, 1, 0)));
        var stationHub = new CommercialHub("hub-" + application, stationId, 0,
                2_000_000, 0, 10, stationOrders, recipe.outputsKg().entrySet().stream()
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
                        output -> new com.spaceconquest.engine.market.HubStockTarget(
                                output.getValue() * 0.9, output.getValue()))));
        var state = base.toBuilder().industrialFacilities(List.of())
                .orbitalStations(List.of(station))
                .commercialHubs(List.of(base.commercialHubs().getFirst(), stationHub))
                .industryAccounts(List.of(IndustryAccount.empty(
                        com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor
                                .facilityId(factory.id())).withOperatingCash(1e12)))
                .householdAccounts(List.of(new com.spaceconquest.engine.economy.HouseholdAccount(stationId,
                        "sol", "owner", "human", "industrial_worker", 100_000, 1e9, 0, 0, 0, 0,
                        Map.of(), 1, 1, 0, 0, null, null)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e12),
                        new MarketAccount(stationHub.id(), 1e12)))
                .build();
        state = new com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor().synchronize(state);
        state = new com.spaceconquest.engine.macrostructure.OrbitalStationCargoStorageProcessor().storeCargo(state);
        var localOre = state.commercialHubs().stream().filter(hub -> hub.id().equals(stationHub.id()))
                .findFirst().orElseThrow();
        assertEquals(inputKg, localOre.activeOrders().get(input).supplyKg(), 1e-3, application);
        assertEquals("shipment-" + input, localOre.activeOrders().get(input).oreInventory().lots()
                .getFirst().originId(), application);

        var facility = state.industrialFacilities().stream().filter(item -> item.planetId().equals(stationId))
                .findFirst().orElseThrow();
        var planned = com.spaceconquest.engine.economy.BusinessOperatingPlan.prepare(state)
                .businessLedger().operatingDecisions().get(facility.id());
        assertTrue(planned != null && planned.requestedWorkers() > 0, application
                + " fixture cannot staff production before the tick: decision=" + planned + ", hub="
                + state.commercialHubs().stream().filter(hub -> stationId.equals(hub.entityId())).toList()
                + ", quote=" + ProductionWork.quote(state, facility, facility.allocatedWorkers()));
        var engine = new SpaceConquestEngine();
        engine.applyGameState(state);
        engine.stepTurn();
        state = engine.getGameState();
        var production = state.industryAccounts().stream().filter(account -> account.facilityId().equals(facility.id()))
                .findFirst().orElseThrow();
        assertTrue(production.paidWorkers() > 0, application + " did not receive paid station workers: facility="
                + facility + ", decision=" + state.businessLedger().operatingDecisions().get(facility.id())
                + ", households=" + state.householdAccounts().stream()
                .filter(account -> stationId.equals(account.bodyId())).toList());
        var powerGrid = state.powerGrids().stream().filter(grid -> grid.entityId().equals(stationId))
                .findFirst().orElseThrow();
        assertTrue(production.powerCostsCredits() > 0, application + " did not incur its process power cost");
        assertTrue(powerGrid.totalDemandKw() >= recipe.work().energyKwhPerBatch() / 24.0,
                application + " process load was not included in station grid demand: " + powerGrid);
        assertFalse(powerGrid.isDeficitBrownoutActive(), application);
        assertTrue(powerGrid.totalGenerationKw() > powerGrid.totalDemandKw(), application);
        for (var output : recipe.outputsKg().entrySet()) {
            String id = output.getKey();
            double kg = output.getValue();
            assertEquals(kg, production.producedKg().get(id), 1e-3, application + "/" + id);
            assertEquals(0, production.unsoldStockKg().getOrDefault(id, 0.0), 1e-3, application + "/" + id);
            assertEquals(kg, state.commercialHubs().stream().filter(hub -> hub.id().equals(stationHub.id()))
                    .findFirst().orElseThrow().activeOrders().get(id).supplyKg(), 1e-3, application + "/" + id);
        }
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        if (recipe.assayProcess() != null) {
            AssayProductionTestAssertions.assertMatchesDeclaredPlan(state, recipe, account);
            return;
        }
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch()).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> account.oreInventory().assay(id, kg).elementsKg(kg)
                .forEach((e, amount) -> outputs.merge(e, amount, Double::sum)));
        var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0),
                1e-4, recipe.applicationId() + "/" + e));
    }

    private GameState world(String app) throws Exception {
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, existing) -> new MarketOrder(id,
                existing == null ? 0 : existing.supplyKg(), kg / 30 + 1, 1, 0,
                existing == null ? OreInventory.empty() : existing.oreInventory())));
        var known = new ArrayList<String>();
        for (var technology : DataModelLoader.loadTechnologies()) {
            known.add(technology.id()); technology.applications().forEach(a -> known.add(a.id()));
        }
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0,
                List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), "earth", i.materialId(), i.kgPerBatch(),
                        i.kgPerBatch(), 1, true, "owner")).toList();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).geologicalDeposits(deposits)
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14,
                        recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }

    private Map<String, MarketOrder> orders(GameState state) {
        return new TreeMap<>(state.commercialHubs().getFirst().activeOrders());
    }
    private GameState withOrders(GameState state, Map<String, MarketOrder> orders) {
        var hub = state.commercialHubs().getFirst();
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(),
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, String app, double energyFraction) {
        return new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(recipe(app).work().energyKwhPerBatch() * energyFraction, 0)));
    }
    private IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }
}

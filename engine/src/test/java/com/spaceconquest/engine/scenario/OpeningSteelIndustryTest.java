package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OpeningSteelIndustryTest {
    @Test void contemporaryStartKnowsAndProducesItsDeclaredIndustrialEnablers() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        var owner = state.empires().stream().filter(empire -> empire.id().equals(definition.empireId()))
                .findFirst().orElseThrow();
        var required = List.of("computers", "electronics", "robotics", "artificial_intelligence",
                "batteries", "civilian_sensor_arrays", "machinery_manufacturing",
                "machine_tool_manufacturing", "electronic_computers", "rocket_structural_materials",
                "manganese_metallurgy", "spacecraft_control_systems", "launch_facilities", "uncrewed_control_module_production",
                "crewed_command_capsule_production", "rocket_engines", "rocket_propellant_tanks");
        for (String technology : required) {
            assertTrue(owner.unlockedTechIds().contains(technology), technology + " should start researched");
            assertEquals(StartingEconomySetup.load().scenarioStartingGenerations().getOrDefault(GameStartScenario.PRE_SPACE_FLIGHT, Map.of())
                    .getOrDefault(technology, 1), state.developmentKnowledge().level(state, owner.id(), technology), technology);
        }
        assertFalse(owner.unlockedTechIds().contains("energy_weapons"),
                "Weapon-grade laser technology is not available as contemporary baseline knowledge");
        assertFalse(owner.unlockedTechIds().contains("laser_weapons"));
        assertEquals("launch_facilities", com.spaceconquest.engine.ship.ShipyardTechnology.application("surface_shipyard"));
        assertTrue(com.spaceconquest.engine.ship.ShipyardTechnology.yard("surface_shipyard").surface());
        assertEquals("space_stations", com.spaceconquest.engine.ship.ShipyardTechnology.application("SHIPYARD_GRID"));
        var factories = state.industrialFacilities().stream()
                .filter(facility -> facility.id().startsWith("opening:" + owner.id() + ":"))
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::applicationId, facility -> facility));
        for (String application : List.of("electronics", "machinery_manufacturing",
                "machine_tool_manufacturing", "electronic_computers", "batteries", "ship_structure_forming",
                "civilian_sensor_arrays", "uncrewed_control_module_production",
                "crewed_command_capsule_production", "rocket_engines", "rocket_propellant_tanks")) {
            var factory = factories.get(application);
            assertNotNull(factory, application + " factory should be operating at game start");
            assertTrue(ProductionWork.quote(state, factory, factory.allocatedWorkers()).batchesPerDay() > 0,
                    application + " should have a production-capable workforce and equipment");
        }
        var batteryFactory = factories.get("lead_acid_battery_manufacturing");
        assertNotNull(batteryFactory, "The contemporary baseline should produce established lead-acid batteries");
        assertTrue(ProductionWork.quote(state, batteryFactory, batteryFactory.allocatedWorkers()).batchesPerDay() > 0);
        var laser = DevelopmentKnowledge.definition("laser_weapons").generation(1);
        assertEquals(Map.of("electronics", 1), laser.researchRequirements());
        assertEquals(Map.of("electronics", 1), laser.productRequirements());
        assertFalse(laser.constructionRequirements().containsKey("electronic_computers"),
                "A level-one laser module needs matching electronics, not a separate computer grade");
        assertEquals(Map.of("electronics", 1, "electronic_computers", 1),
                DevelopmentKnowledge.definition("civilian_sensor_arrays").generation(1).productRequirements());
        var catalog = DataModelLoader.loadTechnologies();
        var laserTechnology = catalog.stream().filter(technology -> technology.id().equals("energy_weapons"))
                .findFirst().orElseThrow();
        var laserApplication = laserTechnology.applications().stream()
                .filter(application -> application.id().equals("laser_weapons")).findFirst().orElseThrow();
        assertFalse(laserTechnology.requiredTechnologies().contains("energy_fields"));
        assertFalse(laserApplication.requiredTechnologies().contains("energy_fields"));
        assertEquals(Map.of("industrial_production", 1, "computers", 1, "electronics", 1),
                DevelopmentKnowledge.definition("robotics").generation(1).researchRequirements());
    }

    @Test void contemporaryPanelProductionFundsLocalSolarPlantConstruction() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var factory = state.industrialFacilities().stream()
                .filter(f -> f.applicationId().equals("solar_panel_manufacturing")).findFirst().orElseThrow();
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(factory.planetId()))
                .findFirst().orElseThrow();
        var orders = new HashMap<>(hub.activeOrders());
        var existing = orders.get("photovoltaic_panel_stock");
        double price = existing == null ? com.spaceconquest.engine.market.MarketProcessor
                .basePricePerKg("photovoltaic_panel_stock")
                : existing.pricePerKg();
        orders.put("photovoltaic_panel_stock", new MarketOrder("photovoltaic_panel_stock",
                existing == null ? 0 : existing.supplyKg(), 100_000, price,
                existing == null ? 0 : existing.shortcomingScore()));
        var stockedHub = hub.withInventory(state.turn(), hub.currentStoredWeightKg(), orders);
        state = state.withCommercialHubs(state.commercialHubs().stream()
                .map(item -> item.id().equals(hub.id()) ? stockedHub : item).toList());
        var recipe = IndustryRecipeCatalog.find(factory.applicationId());
        var workers = Map.of(factory.id(), factory.allocatedWorkers());
        var energy = Map.of(factory.id(), new ProductionWork.EnergyBudget(recipe.work().energyKwhPerBatch(), 0));
        var production = new IndustryMarketProcessor().process(state, workers, Map.of(), workers, energy);
        var account = production.industryAccounts().stream()
                .filter(item -> item.facilityId().equals(factory.id())).findFirst().orElseThrow();
        assertTrue(account.producedKg().getOrDefault("photovoltaic_panel_stock", 0.0) > 0, account.toString());
        assertTrue(account.soldKg().getOrDefault("photovoltaic_panel_stock", 0.0) > 0);

        var settled = state.toBuilder().empires(production.empires()).corporations(production.corporations())
                .commercialHubs(production.hubs()).marketAccounts(production.marketAccounts())
                .industryAccounts(production.industryAccounts()).geologicalDeposits(production.deposits())
                .businessLedger(production.businessLedger()).build();
        var bill = PowerPlantCatalog.find("solar_power").constructionMaterialsKg();
        var construction = ConstructionProgress.advance(settled, factory.planetId(), factory.ownerEntityId(),
                bill, Map.of(), 0, 1, 1);
        assertTrue(construction.consumedKg().getOrDefault("photovoltaic_panel_stock", 0.0) > 0);
        assertTrue(construction.state().commercialHubs().stream().filter(item -> item.id().equals(hub.id()))
                .findFirst().orElseThrow().activeOrders().get("photovoltaic_panel_stock").supplyKg()
                < production.hubs().stream().filter(item -> item.id().equals(hub.id())).findFirst().orElseThrow()
                .activeOrders().get("photovoltaic_panel_stock").supplyKg());
    }

    @Test void contemporaryHomeStartsWithADataPlannedFundedSteelChainAndFiniteLocalScrap() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        var owner = state.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElseThrow();
        String prefix = "opening:" + owner.id() + ":";
        var facilities = state.industrialFacilities().stream().filter(f -> f.id().startsWith(prefix)).toList();
        assertFalse(facilities.isEmpty());
        var body = facilities.getFirst().planetId();
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(body)).findFirst().orElseThrow();
        var byApp = new HashMap<String, IndustrialFacility>();
        facilities.forEach(f -> byApp.put(f.applicationId(), f));
        assertTrue(byApp.keySet().containsAll(definition.roots().keySet()));
        var panelFactory = byApp.get("solar_panel_manufacturing");
        assertNotNull(panelFactory, "The contemporary start should include a photovoltaic panel factory");
        assertEquals(body, panelFactory.planetId(), "The factory must be on the local homeworld");
        var plan = openingPlan(state, definition);
        var needs = new HashMap<String, Double>();
        var outputs = new HashMap<String, Double>();
        double industrialKw = 0;
        for (var facility : facilities) {
            assertEquals(1, DevelopedFactory.installation(facility).size());
            assertEquals(facility.productionEquipment().referenceCrew(), facility.allocatedWorkers());
            assertTrue(DevelopedFactory.canOperate(state, facility), facility.applicationId() + " requirements="
                    + DevelopmentKnowledge.definition(facility.applicationId()).generation(1).productRequirements()
                    + " installed=" + DevelopedFactory.installation(facility).machinery());
            assertTrue(state.industryAccounts().stream().anyMatch(a -> a.facilityId().equals(facility.id()) && a.operatingCashCredits() > 0));
            var generation = DevelopmentKnowledge.definition(facility.applicationId()).generation(1);
            if (generation.recipe() == null) {
                needs.merge(generation.powerPlant().fuelMaterialId(), generation.powerPlant().fuelKgPerTierDay()
                        * facility.productionEquipment().effectiveLines(), Double::sum);
                continue;
            }
            var recipe = generation.recipe();
            var work = ProductionWork.quote(state, facility, facility.allocatedWorkers());
            assertTrue(work.batchesPerDay() > 0, facility.applicationId() + ": " + work.blocker());
            double batches = facility.productionEquipment().ratedWorkPerDay() / recipe.work().workPerBatch();
            if (recipe.work().minimumProcessingDays() > 0) batches = Math.min(batches,
                    facility.productionEquipment().effectiveLines() / recipe.work().minimumProcessingDays());
            double ratedBatches = batches;
            recipe.inputsKg().forEach((id, kg) -> needs.merge(id, kg * ratedBatches, Double::sum));
            recipe.outputsKg().forEach((id, kg) -> outputs.merge(id, kg * ratedBatches, Double::sum));
            industrialKw += recipe.work().energyKwhPerBatch() * batches / 24;
            for (var input : recipe.inputSources()) if (input.source() == ProcessInput.Source.DEPOSIT) {
                double reserve = state.geologicalDeposits().stream().filter(d -> d.id().startsWith(prefix)
                        && d.planetId().equals(body) && d.materialId().equals(input.materialId()) && d.isDiscovered())
                        .mapToDouble(GeologicalDeposit::remainingVolumeKg).sum();
                assertEquals(input.kgPerBatch() * batches * definition.depositReserveDays(), reserve, 1e-3);
            }
        }
        assertTrue(outputs.getOrDefault("photovoltaic_panel_stock", 0.0) > 0,
                "The opening factory should supply panel stock for local solar stations");
        assertTrue(outputs.getOrDefault("ship_battery_pack_equipment_l1", 0.0) > 0,
                "The opening industry should produce level-one lithium-ion battery packs");
        assertTrue(outputs.getOrDefault("formed_ship_structure", 0.0) > 0,
                "The contemporary opening district should produce ship structural stock");
        assertTrue(outputs.getOrDefault("civilian_sensor_equipment_l1", 0.0) > 0,
                "The contemporary opening district should produce level-one civilian sensor arrays");
        assertTrue(outputs.getOrDefault("mod_uncrewed_control_module", 0.0) > 0,
                "The contemporary opening district should produce uncrewed control modules");
        assertTrue(outputs.getOrDefault("mod_crewed_command_capsule", 0.0) > 0,
                "The contemporary opening district should produce Apollo-style crewed capsules");
        assertTrue(outputs.getOrDefault("mod_chemical_rocket", 0.0) > 0,
                "The contemporary opening district should produce level-one chemical rocket engines");
        assertTrue(outputs.getOrDefault("rp1_lox_tank_equipment_l1", 0.0) > 0,
                "The contemporary opening district should produce kerolox tank modules");
        for (var need : needs.entrySet()) {
            if (definition.residentWasteServices().containsValue(need.getKey())) {
                assertEquals(0, hub.activeOrders().get(need.getKey()).supplyKg(), 1e-9, "No fabricated opening household waste");
                continue;
            }
            int days = definition.externalReserveDays().getOrDefault(need.getKey(), definition.inputReserveDays());
            assertTrue(hub.activeOrders().get(need.getKey()).supplyKg() > 0, need.getKey());
            if (!definition.externalReserveDays().containsKey(need.getKey())) {
                assertTrue(byApp.containsKey(definition.suppliers().get(need.getKey())), need.getKey());
            }
        }
        plan.dailyInputs.forEach((material, kg) -> {
            if (plan.residentSources.containsKey(material) || definition.externalReserveDays().containsKey(material)) return;
            double plannedDemand = kg + plan.retainedDemand.getOrDefault(material, 0.0);
            assertTrue(outputs.getOrDefault(material, 0.0) + 1e-4 >= plannedDemand, material
                    + " output=" + outputs.getOrDefault(material, 0.0) + " planned demand=" + plannedDemand);
        });
        assertEquals(needs.get("steel_scrap") * 30, hub.activeOrders().get("steel_scrap").supplyKg(), 1e-6);
        assertFalse(state.geologicalDeposits().stream().anyMatch(d -> d.materialId().equals("steel_scrap")));
        var power = byApp.get(definition.powerApplication());
        assertTrue(PowerPlantCatalog.forFacility(power).kwPerTier() * power.productionEquipment().effectiveLines()
                >= industrialKw * definition.powerReserveFactor());
        assertTrue(owner.treasuryCredits() > 0);
        assertFalse(owner.unlockedTechIds().contains("thorium_fuel_preparation"));
        assertFalse(owner.unlockedTechIds().contains("thorium_power_app"));
        assertFalse(owner.unlockedTechIds().contains("ship_thorium_fuel_systems"));
        assertTrue(owner.unlockedTechIds().contains("household_wastewater_treatment"));
        assertTrue(owner.unlockedTechIds().contains("household_water_polishing"));
        assertTrue(owner.unlockedTechIds().contains("household_sewage_containment"));
        var waterPolicy = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load();
        var races = DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toMap(Race::id, r -> r));
        var home = state.solarSystems().stream().flatMap(s -> s.planets().stream()).filter(p -> p.id().equals(body)).findFirst().orElseThrow();
        double domesticWater = home.populations().stream().mapToDouble(p -> waterPolicy.requiredKg(p.totalCount(), races.get(p.raceId()))).sum();
        assertTrue(outputs.getOrDefault("purified_water", 0.0) >= plan.dailyInputs.getOrDefault("purified_water", 0.0) + domesticWater);
        var sanitation = byApp.get("household_sewage_containment");
        assertNotNull(sanitation);
        assertTrue(IndustryRecipeCatalog.find(sanitation.applicationId()).inputsKg().get("household_wastewater")
                * sanitation.productionEquipment().effectiveLines() >= domesticWater * waterPolicy.wastewaterFraction());
        assertFalse(state.industrialFacilities().stream().anyMatch(f -> f.applicationId().equals("household_wastewater_treatment")
                || f.applicationId().equals("household_water_polishing")));
        assertFalse(byApp.containsKey("thorium_refining"), "A market listing is not a thorium production capability");
        assertTrue(state.marketAccounts().stream().anyMatch(a -> a.hubId().equals(hub.id()) && a.unsettledSalesCredits() > 0));
        assertSame(state, OpeningIndustrySeeder.apply(state, GameStartScenario.PRE_SPACE_FLIGHT), "Opening assets must not replay");
        assertSame(state, OpeningIndustrySeeder.apply(state, GameStartScenario.ADVANCED_ROCKETRY));
    }

    @Test void openingReservesTransferExistingCapitalAndRejectAnUnaffordableDistrict() throws Exception {
        var generated = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        String prefix = "opening:" + definition.empireId() + ":";
        var base = generated.toBuilder()
                .industrialFacilities(generated.industrialFacilities().stream().filter(f -> !f.id().startsWith(prefix)).toList())
                .industryAccounts(generated.industryAccounts().stream().filter(a -> !a.facilityId().startsWith(prefix)).toList())
                .geologicalDeposits(generated.geologicalDeposits().stream().filter(d -> !d.id().startsWith(prefix)).toList()).build();
        double budget = 3_800_000_000.0;
        base = withTreasury(base, definition.empireId(), budget);
        var plan = openingPlan(base, definition);
        assertTrue(plan.plannedBatchesPerDay.get("silver_refining") < plan.baseBatches("silver_refining"),
                "The silver supplier chain should operate at its planned flow, below its installed nameplate capacity");
        double before = cash(base);
        var funded = OpeningIndustrySeeder.apply(base, GameStartScenario.PRE_SPACE_FLIGHT);
        assertEquals(before, cash(funded), 1e-3, "Facility and buyer reserves must debit the treasury");
        var owner = funded.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElseThrow();
        assertTrue(owner.treasuryCredits() >= budget * definition.treasuryReserveFraction());
        assertTrue(owner.treasuryCredits() < budget);
        var unaffordable = withTreasury(base, definition.empireId(), 1);
        var failure = assertThrows(IllegalArgumentException.class,
                () -> OpeningIndustrySeeder.apply(unaffordable, GameStartScenario.PRE_SPACE_FLIGHT));
        assertTrue(failure.getMessage().contains("available 0.75"));
        assertTrue(failure.getMessage().contains("uranium_refining"));
        assertEquals(1, unaffordable.empires().stream().filter(e -> e.id().equals(definition.empireId()))
                .findFirst().orElseThrow().treasuryCredits(), "Rejected setup must leave its input unchanged");
    }

    private OpeningIndustryPlan openingPlan(GameState state, OpeningIndustryDefinition definition) {
        String prefix = "opening:" + definition.empireId() + ":";
        var base = state.toBuilder()
                .industrialFacilities(state.industrialFacilities().stream().filter(f -> !f.id().startsWith(prefix)).toList())
                .industryAccounts(state.industryAccounts().stream().filter(a -> !a.facilityId().startsWith(prefix)).toList())
                .geologicalDeposits(state.geologicalDeposits().stream().filter(d -> !d.id().startsWith(prefix)).toList()).build();
        var owner = base.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElseThrow();
        var body = base.solarSystems().stream().filter(system -> owner.controlledSystemIds().contains(system.id()))
                .flatMap(system -> system.planets().stream()).filter(planet -> !planet.populations().isEmpty())
                .max(Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(Population::totalCount).sum())).orElseThrow();
        return new OpeningIndustryPlan(definition, base, owner, body);
    }

    private GameState withTreasury(GameState state, String ownerId, double credits) {
        return state.withEmpires(state.empires().stream().map(e -> !e.id().equals(ownerId) ? e
                : new Empire(e.id(), e.name(), e.raceId(), e.societyStructure(), credits, e.corporateTaxRate(),
                e.controlledSystemIds(), e.ministries(), e.systemGovernorAssignments(), e.unlockedTechIds(), e.activeShipDesignIds())).toList());
    }

    private double cash(GameState state) {
        return state.empires().stream().mapToDouble(Empire::treasuryCredits).sum()
                + state.industryAccounts().stream().mapToDouble(IndustryAccount::operatingCashCredits).sum()
                + state.marketAccounts().stream().mapToDouble(com.spaceconquest.engine.economy.MarketAccount::unsettledSalesCredits).sum();
    }
}


package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OpeningSteelIndustryTest {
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
        assertFalse(owner.unlockedTechIds().contains("household_wastewater_treatment"));
        assertFalse(owner.unlockedTechIds().contains("household_water_polishing"));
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
        assertFalse(hub.activeOrders().containsKey("refined_thorium"));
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

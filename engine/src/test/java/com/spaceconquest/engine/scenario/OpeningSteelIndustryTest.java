package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OpeningSteelIndustryTest {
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
        var needs = new HashMap<String, Double>();
        var outputs = new HashMap<String, Double>();
        double industrialKw = 0;
        for (var facility : facilities) {
            assertEquals(1, DevelopedFactory.installation(facility).size());
            assertEquals(facility.productionEquipment().referenceCrew(), facility.allocatedWorkers());
            assertTrue(DevelopedFactory.canOperate(state, facility), facility.applicationId());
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
        for (var need : needs.entrySet()) {
            if (definition.residentWasteServices().containsValue(need.getKey())) {
                assertEquals(0, hub.activeOrders().get(need.getKey()).supplyKg(), 1e-9, "No fabricated opening household waste");
                continue;
            }
            int days = definition.externalReserveDays().getOrDefault(need.getKey(), definition.inputReserveDays());
            assertTrue(hub.activeOrders().get(need.getKey()).supplyKg() + 1e-4 >= need.getValue() * days, need.getKey());
            if (!definition.externalReserveDays().containsKey(need.getKey())) {
                assertTrue(byApp.containsKey(definition.suppliers().get(need.getKey())), need.getKey());
                assertTrue(outputs.getOrDefault(need.getKey(), 0.0) + 1e-4 >= need.getValue(), need.getKey());
            }
        }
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
        assertTrue(outputs.getOrDefault("purified_water", 0.0) >= needs.getOrDefault("purified_water", 0.0) + domesticWater);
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

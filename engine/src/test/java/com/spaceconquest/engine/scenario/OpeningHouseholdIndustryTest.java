package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.HouseholdDemandPolicy;
import com.spaceconquest.engine.industry.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OpeningHouseholdIndustryTest {
    @Test void householdTargetHasACompleteLocalFundedChainWithoutGrantingLuxurySuppliers() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        var owner = state.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElseThrow();
        var assembly = state.industrialFacilities().stream().filter(f -> f.applicationId().equals("consumer_goods_mfg")
                && f.id().startsWith("opening:" + owner.id() + ":")).findFirst().orElseThrow();
        var body = state.solarSystems().stream().flatMap(s -> s.planets().stream())
                .filter(p -> p.id().equals(assembly.planetId())).findFirst().orElseThrow();
        var replacement = HouseholdDemandPolicy.load().replacementResidents(body.id(), body.populations());
        double target = definition.householdTarget(replacement).consumerKg();
        var recipe = IndustryRecipeCatalog.forFacility(state, assembly);
        double batches = ProductionWork.quote(state, assembly, assembly.allocatedWorkers()).batchesPerDay();
        double capacity = batches * recipe.outputsKg().get("consumer_goods");
        assertTrue(capacity >= target);
        assertTrue(capacity < target + recipe.outputsKg().get("consumer_goods"));
        assertTrue(capacity < replacement.consumerKg());
        assertFalse(state.industrialFacilities().stream().anyMatch(f -> f.planetId().equals(body.id())
                && f.applicationId().equals("luxury_goods_mfg")));
        var local = state.industrialFacilities().stream().filter(f -> f.planetId().equals(body.id())).toList();
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var facility : local) {
            if (!facility.id().startsWith("opening:")) continue;
            var r = IndustryRecipeCatalog.forFacility(state, facility); if (r == null) continue;
            double n = ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay();
            r.inputsKg().forEach((id, kg) -> inputs.merge(id, kg * n, Double::sum));
            r.outputsKg().forEach((id, kg) -> outputs.merge(id, kg * n, Double::sum));
        }
        for (String id : recipe.inputsKg().keySet())
            assertTrue(outputs.getOrDefault(id, 0.0) + 1e-6 >= inputs.get(id), id);
        var adults = new TreeMap<String, Long>(); var jobs = new TreeMap<String, Long>();
        body.populations().forEach(p -> p.toDemographics(body.id(), "", com.spaceconquest.engine.demographics.ColonyFocus.BALANCED)
                .cohorts().stream().filter(c -> c.ageBracket() >= 18 && c.ageBracket() < 65)
                .forEach(c -> adults.merge(c.professionId(), c.headcount(), Long::sum)));
        local.forEach(f -> jobs.merge(f.workerProfessionId(), (long) f.allocatedWorkers(), Long::sum));
        jobs.forEach((profession, count) -> assertTrue(count <= adults.getOrDefault(profession, 0L), profession));
        assertTrue(state.industryAccounts().stream().filter(a -> a.facilityId().equals(assembly.id()))
                .allMatch(a -> a.operatingCashCredits() > 0));
        assertFalse(owner.unlockedTechIds().contains("precious_contact_manufacturing"));
        assertFalse(owner.unlockedTechIds().contains("thorium_power_app"));
    }

    @Test void eligibleFoodTargetsIncludeTheirSharedSuppliersAndFiniteCropBridge() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var definition = OpeningIndustryDefinition.load().getFirst();
        String prefix = "opening:" + definition.empireId() + ":";
        var district = state.industrialFacilities().stream().filter(f -> f.id().startsWith(prefix)).toList();
        var body = state.solarSystems().stream().flatMap(s -> s.planets().stream())
                .filter(p -> p.id().equals(district.getFirst().planetId())).findFirst().orElseThrow();
        var races = DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toMap(Race::id, r -> r));
        var desired = com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load()
                .residentFood(body.id(), body.populations(), state.householdAccounts(), races);
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var facility : district) {
            var recipe = IndustryRecipeCatalog.forFacility(state, facility); if (recipe == null) continue;
            double n = ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay();
            recipe.inputsKg().forEach((id, kg) -> inputs.merge(id, kg * n, Double::sum));
            recipe.outputsKg().forEach((id, kg) -> outputs.merge(id, kg * n, Double::sum));
        }
        desired.forEach((id, kg) -> assertTrue(outputs.getOrDefault(id, 0.0) + 1e-6
                >= kg * definition.householdProductionFractions().get(id) + inputs.getOrDefault(id, 0.0), id));
        assertTrue(outputs.get("food_matrix") >= inputs.get("food_matrix"));
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(body.id())).findFirst().orElseThrow();
        assertEquals(inputs.get("harvested_crops") * definition.externalReserveDays().get("harvested_crops"),
                hub.activeOrders().get("harvested_crops").supplyKg(), 1e-3);
        assertFalse(state.geologicalDeposits().stream().anyMatch(d -> d.materialId().equals("harvested_crops")));
        for (String app : List.of("food_processing", "fine_food_preparation", "exclusive_food_preparation")) {
            var facility = district.stream().filter(f -> f.applicationId().equals(app)).findFirst().orElseThrow();
            assertTrue(DevelopedFactory.canOperate(state, facility));
            assertTrue(state.industryAccounts().stream().anyMatch(a -> a.facilityId().equals(facility.id()) && a.operatingCashCredits() > 0));
        }
    }

    @Test void openingFieldCropSeedReserveCoversOneLocalGrowingCycle() throws Exception {
        var state = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var farm = state.industrialFacilities().stream()
                .filter(facility -> facility.applicationId().equals("industrial_soil_cultivation"))
                .findFirst().orElseThrow();
        var recipe = IndustryRecipeCatalog.forFacility(state, farm);
        var quote = ProductionWork.quote(state, farm, farm.allocatedWorkers());
        double dailySeedDemand = quote.batchesPerDay() * recipe.inputsKg().get("field_crop_seed_stock");
        assertTrue(dailySeedDemand > 0);
        var hub = state.commercialHubs().stream().filter(candidate -> candidate.entityId().equals(farm.planetId()))
                .findFirst().orElseThrow();
        assertEquals(dailySeedDemand * (recipe.farming().growingDays() + 7),
                hub.activeOrders().get("field_crop_seed_stock").supplyKg(), 1e-3);
        assertFalse(state.commercialHubs().stream().filter(candidate -> !candidate.entityId().equals(farm.planetId()))
                .anyMatch(candidate -> candidate.activeOrders().containsKey("field_crop_seed_stock")
                        && candidate.activeOrders().get("field_crop_seed_stock").supplyKg() > 0));
    }
}

package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.refinement.RefinementProcessor;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FarmingApplicationDataTest {
    @Test void farmsAreApplicationOwnedRenewableCultivationAndExcludedFromTheFactoryRefinementCatalog() throws Exception {
        for (var application : DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream()).toList()) {
            var recipe = application.productionRecipe();
            if (recipe == null || recipe.farming() == null) continue;
            assertNull(recipe.factory()); assertNotNull(recipe.work()); assertFalse(recipe.extractsDeposit());
            assertEquals(recipe, IndustryRecipeCatalog.find(application.id()));
            assertTrue(RefinementProcessor.STANDARD_RECIPES.stream().noneMatch(r -> r.id().equals(application.id())));
            assertNotNull(application.operatingReserve());
        }
        for (String id : List.of("food_processing", "biomass_processing")) {
            assertNull(IndustryRecipeCatalog.find(id).farming()); assertNotNull(IndustryRecipeCatalog.find(id).factory());
        }
    }

    @Test void foodAndBiomassFactoriesRetainAllInputElementsInTheirMixedOutputs() throws Exception {
        var materials = new HashMap<String, Material>(); DataModelLoader.loadMaterials().forEach(m -> materials.put(m.id(), m));
        for (String id : List.of("food_processing", "biomass_processing")) {
            var recipe = IndustryRecipeCatalog.find(id); var balance = new TreeMap<String, Double>();
            recipe.inputsKg().forEach((m, kg) -> materials.get(m).composition().forEach((e, pct) -> balance.merge(e, kg * pct / 100, Double::sum)));
            recipe.outputsKg().forEach((m, kg) -> materials.get(m).composition().forEach((e, pct) -> balance.merge(e, -kg * pct / 100, Double::sum)));
            balance.forEach((element, kg) -> assertEquals(0, kg, 1e-8, id + ": " + element));
        }
    }

    @Test void soilCultivationConsumesAndReplenishesItsMixedFieldSeedLot() {
        var recipe = IndustryRecipeCatalog.find("industrial_soil_cultivation");
        assertEquals(600, recipe.inputsKg().get("field_crop_seed_stock"), 1e-9);
        assertEquals(600, recipe.outputsKg().get("field_crop_seed_stock"), 1e-9);
        assertEquals(3600, recipe.outputsKg().get("food_matrix"), 1e-9);
        assertTrue(recipe.infrastructure().byproductMaterialIds().contains("food_matrix"));
        assertEquals(14400, recipe.outputsKg().get("harvested_crops"), 1e-9);
        assertTrue(recipe.inputSources().stream().anyMatch(input ->
                input.source() == ProcessInput.Source.MARKET && input.materialId().equals("field_crop_seed_stock")
                        && Math.abs(input.kgPerBatch() - 600) < 1e-9));
        assertTrue(recipe.infrastructure().byproductMaterialIds().contains("field_crop_seed_stock"));
        assertEquals(120, recipe.farming().growingDays());
    }

    @Test void industrialFarmCanClaimSuitableLandWithoutFindingReplacementLandForArtisans() throws Exception {
        var recipe = IndustryRecipeCatalog.find("industrial_soil_cultivation");
        var base = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build();
        double artisanAllowance = com.spaceconquest.engine.economy.ArtisanFarmingPolicy.load()
                .artisanLandAllowanceHectares(base, "earth");
        assertTrue(artisanAllowance > 0);
        var household = new com.spaceconquest.engine.economy.HouseholdAccount("earth", "sol", "owner",
                "human", "farmer", 1, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                com.spaceconquest.engine.economy.HouseholdWellbeing.healthy(),
                com.spaceconquest.engine.economy.HouseholdEmployment.none())
                .withArtisanInventory(new com.spaceconquest.engine.economy.HouseholdArtisanInventory(
                        Map.of(), artisanAllowance));
        var occupied = base.withHouseholdAccounts(List.of(household));

        assertTrue(FarmingDefinition.canInstall(occupied, recipe.applicationId(), "earth", "industrial-farm", 1,
                recipe.work().equipment()));
    }

    @Test void industrialFarmDisplacesArtisanLandClaimsWhenUsingTheSameSuitableLand() throws Exception {
        var recipe = IndustryRecipeCatalog.find("industrial_soil_cultivation");
        var base = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build();
        var policy = com.spaceconquest.engine.economy.ArtisanFarmingPolicy.load();
        double combinedArtisanCapacity = policy.artisanLandAllowanceHectares(base, "earth");
        var household = new com.spaceconquest.engine.economy.HouseholdAccount("earth", "sol", "owner",
                "human", "farmer", 1, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                com.spaceconquest.engine.economy.HouseholdWellbeing.healthy(),
                com.spaceconquest.engine.economy.HouseholdEmployment.none())
                .withArtisanInventory(new com.spaceconquest.engine.economy.HouseholdArtisanInventory(
                        Map.of(), combinedArtisanCapacity));
        var occupied = base.withHouseholdAccounts(List.of(household));

        assertTrue(FarmingDefinition.canInstall(occupied, recipe.applicationId(), "earth", "industrial-farm", 1,
                recipe.work().equipment()));
        var expanded = occupied.toBuilder().industrialFacilities(List.of(new IndustrialFacility(
                "industrial-farm", "earth", recipe.applicationId(), "owner", IndustrialFacility.PUBLIC_STATE, 1, 0,
                recipe.work().equipment().operatorProfession(), false, 0, recipe.work().equipment()))).build();
        assertTrue(policy.retainedLandClaimFraction(expanded, "earth") < 1,
                "After industrial expansion, existing artisan claims shrink to the land that remains available");
    }

    @Test void managedForestrySuppliesAnnualRoundwoodAndRecoverableChips() {
        var recipe = IndustryRecipeCatalog.find("managed_forestry");
        assertEquals(60000, recipe.outputsKg().get("industrial_roundwood"), 1e-9);
        assertEquals(30000, recipe.outputsKg().get("wood_chips"), 1e-9);
        assertEquals(12.5, recipe.farming().hectaresPerLine(), 1e-9);
        assertEquals(365, recipe.farming().growingDays());
        assertTrue(recipe.inputSources().stream().anyMatch(input -> input.source() == ProcessInput.Source.WILD_RESOURCE_STOCK
                && input.materialId().equals("wild_forest_biomass") && input.kgPerBatch() == 90000));
        assertTrue(recipe.infrastructure().byproductMaterialIds().contains("wood_chips"));
    }

    @Test void sawmillingConvertsRoundwoodIntoTimberAndRecoverableResidue() {
        var recipe = IndustryRecipeCatalog.find("sawmilling");
        assertEquals(100000, recipe.inputsKg().get("industrial_roundwood"), 1e-9);
        assertEquals(42000, recipe.outputsKg().get("sawn_timber"), 1e-9);
        assertEquals(58000, recipe.outputsKg().get("wood_chips"), 1e-9);
        assertEquals(recipe.inputsKg().get("industrial_roundwood"),
                recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertTrue(recipe.infrastructure().byproductMaterialIds().contains("wood_chips"));
    }

    @Test void skillAndAutomationAffectOperatingWorkButCannotShortenBiologicalGrowth() throws Exception {
        var recipe = IndustryRecipeCatalog.find("industrial_soil_cultivation");
        var knowledge = List.of("industrial_production", recipe.applicationId());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e8, 0, List.of(), List.of(), Map.of(), knowledge, List.of());
        var equipment = recipe.work().equipment();
        var automatic = new ProductionEquipment("automatic", equipment.processType(), 1e6, 1, "farmer", 1, 2);
        var facility = commissionWithEquipment(new IndustrialFacility("farm", "earth", recipe.applicationId(), "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 0, "farmer", false, 0, automatic), automatic);
        var fullService = com.spaceconquest.engine.economy.ServiceDeliveryRecord.empty("earth")
                .settleAgainstCategories(0, 0, 0, 0, 0, 0, 100, 100, 100, 1,
                        Map.of("basic", 80.0, "skilled", 10.0, "professional", 10.0),
                        Map.of("basic", 80.0, "skilled", 10.0, "professional", 10.0));
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .businessLedger(com.spaceconquest.engine.economy.BusinessLedger.empty()
                        .withServiceDeliveryRecord("earth", fullService))
                .industrialFacilities(List.of(facility)).build();
        assertEquals(1.0 / recipe.farming().growingDays(), ProductionWork.quote(state, facility, 0).batchesPerDay(), 1e-12);
        var manual = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("farm", "earth", recipe.applicationId(), "owner", IndustrialFacility.PUBLIC_STATE, 1, 1, "farmer", false, 0));
        assertEquals(0, ProductionWork.quote(state, manual, 0).batchesPerDay());
        assertEquals(1.0 / recipe.farming().growingDays(), ProductionWork.quote(state, manual, 1).batchesPerDay(), 1e-12);
        var learnerEquipment = new ProductionEquipment("learner", equipment.processType(), equipment.workUnitsPerDay(), 1, "farmer", 0, .5);
        var learner = commissionWithEquipment(new IndustrialFacility("farm", "earth", recipe.applicationId(), "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1, "farmer", false, 0, learnerEquipment), learnerEquipment);
        assertEquals(.5 / recipe.farming().growingDays(), ProductionWork.quote(state, learner, 1).batchesPerDay(), 1e-12);
        assertFalse(recipe.farming().permits(state, new IndustrialFacility("dry", "moon", recipe.applicationId(), "owner", IndustrialFacility.PUBLIC_STATE, 1, 1, "farmer", false, 0)));
    }

    @Test void baselineProcessingPricesCoverMaterialsBeforeStaffingAndInvestment() {
        for (String id : List.of("food_processing", "biomass_processing")) {
            var recipe = IndustryRecipeCatalog.find(id);
            double input = recipe.inputsKg().entrySet().stream().mapToDouble(e -> e.getValue()
                    * com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(e.getKey())).sum();
            double sales = recipe.outputsKg().entrySet().stream().filter(e -> !recipe.factory().byproductMaterialIds().contains(e.getKey()))
                    .mapToDouble(e -> e.getValue() * com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(e.getKey()) * IndustryMarketProcessor.WHOLESALE_SHARE).sum();
            assertTrue(sales > input, id);
        }
    }

    private IndustrialFacility commissionWithEquipment(IndustrialFacility facility, ProductionEquipment equipment) {
        var commissioned = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(facility);
        return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                facility.ownershipType(), facility.tier(), facility.allocatedWorkers(), facility.workerProfessionId(),
                facility.isUndergoingExpansion(), facility.expansionProgress(),
                equipment.withInstallation(commissioned.productionEquipment().installation()));
    }
}

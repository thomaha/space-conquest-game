package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArtisanConsumerGoodsPolicyTest {
    private final ArtisanConsumerGoodsPolicy policy = ArtisanConsumerGoodsPolicy.load();

    @Test
    void formalInputsIncreaseOutputAndFallbackInputsCoverMissingFormalSupply() {
        var plan = policy.plan(10, Map.ofEntries(
                Map.entry("bio_polymers", 0.048), Map.entry("steel", 0.030),
                Map.entry("refined_aluminum", 0.0096), Map.entry("industrial_glass", 0.0144),
                Map.entry("polypropylene", 0.0096), Map.entry("refined_copper", 0.00588),
                Map.entry("silicon", 0.0024), Map.entry("tin_copper_solder", 0.00012),
                Map.entry("sawn_timber", 0.027), Map.entry("steel_scrap", 0.018),
                Map.entry("glass_cullet", 0.006), Map.entry("polypropylene_scrap", 0.006),
                Map.entry("copper_scrap", 0.003)));

        assertEquals(0.147, plan.outputKg(), 1e-9);
        assertEquals(4, plan.formalWorkerDays(), 1e-9);
        assertEquals(2.7, plan.fallbackWorkerDays(), 1e-9);
        assertEquals(3.3, plan.unservedWorkerDays(), 1e-9);
        assertEquals(plan.outputKg(), plan.inputKgByMaterial().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);
    }

    @Test
    void rawMaterialsAllowProductionWithoutFormalInputs() {
        var plan = policy.plan(10, Map.of("sawn_timber", 1.0, "steel_scrap", 1.0,
                "glass_cullet", 1.0, "polypropylene_scrap", 1.0, "copper_scrap", 1.0));

        assertEquals(0.1, plan.outputKg(), 1e-9);
        assertEquals(0, plan.formalWorkerDays(), 1e-9);
        assertEquals(10, plan.fallbackWorkerDays(), 1e-9);
        assertEquals(0, plan.unservedWorkerDays(), 1e-9);
    }

    @Test
    void unavailableInputsDoNotCreateOutput() {
        var plan = policy.plan(10, Map.of());

        assertEquals(0, plan.outputKg(), 1e-9);
        assertEquals(10, plan.unservedWorkerDays(), 1e-9);
    }

    @Test
    void householdLogsCanSupplyTheWoodcraftRoute() {
        var plan = policy.plan(10, Map.of("industrial_roundwood", 1.0));

        assertEquals(0.1, plan.outputKg(), 1e-9);
        assertEquals(0.1, plan.inputKgByMaterial().get("industrial_roundwood"), 1e-9);
        assertEquals(0.3, policy.householdInputReserveKg("industrial_roundwood", 10), 1e-9);
    }

    @Test
    void hunterHideCanBeReservedForTheHouseholdCraftRoute() {
        var plan = policy.plan(10, Map.of("raw_hide", 1.0));

        assertEquals(0.1, plan.outputKg(), 1e-9);
        assertEquals(0.1, plan.inputKgByMaterial().get("raw_hide"), 1e-9);
        assertEquals(0.3, policy.householdInputReserveKg("raw_hide", 10), 1e-9);
    }

    @Test
    void householdHelpersCanContributeSubstantiallyToCraftingWithoutEmployeeHeadcount() {
        assertEquals(5, policy.helperConsumerGoodsWorkerDays(10));
    }
}

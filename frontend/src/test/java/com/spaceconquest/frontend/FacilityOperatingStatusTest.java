package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.BusinessOperatingPlan;
import com.spaceconquest.engine.economy.ProductionConstraints;
import com.spaceconquest.engine.industry.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class FacilityOperatingStatusTest {
    @BeforeAll static void load() throws Exception { DataModelLoader.loadTechnologies(); }

    @Test void receiptsAndRecordedConstraintsDistinguishProductionFromKnownShortages() {
        var factory = facility("alloy_steel", 1, false);
        assertEquals("Awaiting first report", status(GameState.builder().build(), factory));
        var idle = GameState.builder().industryAccounts(List.of(account(Map.of(), 0, 10))).build();
        assertEquals("No output last day", status(idle, factory));
        assertEquals("Waiting for inputs", status(withLimit(idle, "Material"), factory));
        assertEquals("Short of power", status(withLimit(idle, "Electricity"), factory));
        var producing = GameState.builder().industryAccounts(List.of(account(Map.of("steel", 20.0), 0, 10))).build();
        assertEquals("Producing", status(producing, factory));
        assertEquals("Producing (limited)", status(withLimit(producing, "Material"), factory));
        var generated = GameState.builder().industryAccounts(List.of(account(Map.of(), 250, 10))).build();
        assertEquals("Producing", status(generated, facility("solar_power", 1, false)));
        var understaffed = GameState.builder().industryAccounts(List.of(account(Map.of(), 0, 2))).build();
        assertEquals("Short of workers", status(understaffed, factory));
    }

    @Test void constructionExpansionAndPausedDecisionsAreNotMistakenForInstalledProduction() {
        var state = GameState.builder().industryAccounts(List.of(account(Map.of("steel", 20.0), 0, 10))).build();
        assertEquals("Under construction", status(state, facility("alloy_steel", 0, false)));
        assertEquals("Expanding", status(state, facility("alloy_steel", 1, true)));
        var paused = new BusinessOperatingPlan.Decision(0, false, "Expected receipts do not cover costs", 0, 100);
        var idle = GameState.builder().industryAccounts(List.of(account(Map.of(), 0, 0))).build();
        idle = idle.toBuilder().businessLedger(idle.businessLedger().withDecisions(Map.of("facility", paused))).build();
        assertEquals("Paused", status(idle, facility("alloy_steel", 1, false)));
        String localizedReason = LocalizationCatalog.text("ui.industry.operating.decision.unavailable");
        assertTrue(FacilityOperatingStatus.summarize(idle, facility("alloy_steel", 1, false)).details().stream()
                .anyMatch(text -> text.contains(localizedReason)));
    }

    @Test void growingCropsAreDistinguishedFromMissingOutputAndStaleGrowth() {
        var farm = facility("industrial_soil_cultivation", 1, false);
        var growing = account(Map.of(), 0, 10).withFarmingState(new FarmingState(farm.applicationId(), 8, 10, .5));
        var state = GameState.builder().turn(10).industryAccounts(List.of(growing)).build();
        assertEquals("Growing crops", status(state, farm));
        assertEquals("No output last day", status(state.withTurn(15), farm));
    }

    @Test void explanationKeepsCurrentLocalStockSeparateFromReceiptsAndRemoteInventory() {
        var factory = facility("alloy_steel", 1, false);
        var local = hub("earth", 7); var secondLocal = new CommercialHub("earth-market-two", "earth", 0,
                1e15, 9000, 10, Map.of("steel_scrap", new MarketOrder("steel_scrap", 9000, 0, 1, 0)));
        var remote = hub("mars", 12000); var orbital = hub("earth-port", 5000);
        var state = withLimit(GameState.builder().commercialHubs(List.of(local, secondLocal, remote, orbital))
                .industryAccounts(List.of(account(Map.of("steel", 20.0), 0, 10))).build(), "Material");
        var summary = FacilityOperatingStatus.summarize(state, factory);
        var text = String.join("\n", summary.details());
        assertTrue(text.contains(MaterialDisplayNames.name("steel") + " 20.00 kg"));
        assertTrue(text.contains(MaterialDisplayNames.name("steel_scrap") + ": 7.00 kg of eligible stock locally"));
        assertTrue(text.contains("shared across facilities and not reserved"));
        assertTrue(text.contains("available 0.00 / required 10.00"));
        assertFalse(text.contains("9,000.00 kg of eligible stock locally"), text);
        assertFalse(text.contains("12,000.00 kg of eligible stock locally"), text);
        assertFalse(text.contains("5,000.00 kg of eligible stock locally"), text);
        assertEquals(7, local.activeOrders().get("steel_scrap").supplyKg());
        assertThrows(UnsupportedOperationException.class, () -> summary.details().add("mutation"));
    }

    @Test void localInputStockIncludesQualifyingHigherGrades() {
        var factory = facility("methalox_rocket_engines", 1, false);
        var required = "electronics";
        var hub = new CommercialHub("earth-market", "earth", 0, 10000, 100, 10,
                Map.of("electronics_l2", new MarketOrder("electronics_l2", 100, 0, 3, 0)));
        var details = FacilityOperatingStatus.summarize(
                GameState.builder().commercialHubs(List.of(hub)).build(), factory).details();

        assertTrue(details.stream().anyMatch(line -> line.contains(MaterialDisplayNames.name(required))
                && line.contains("100.00 kg of eligible stock locally")));
    }

    @Test void localStockExplanationUsesLocalizedBodyNameInsteadOfBodyId() {
        var state = SpaceConquestEngine.fromSolScenario().getGameState();
        var earth = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.name().equals("Earth")).findFirst().orElseThrow();
        var facility = new IndustrialFacility("factory", earth.id(), "alloy_steel", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0);
        state = state.toBuilder().commercialHubs(List.of(hub(earth.id(), 7))).build();
        var details = FacilityOperatingStatus.summarize(state, facility).details();
        assertTrue(details.contains(LocalizationCatalog.format("ui.industry.status.current_input_stock",
                LocalizationCatalog.textOr("body." + earth.id() + ".name", earth.name()))));
        assertFalse(details.stream().anyMatch(line -> line.contains(earth.id())));
    }

    @Test void attentionUsesRecordedProblemsAndSeparatesMissingReportsFromNormalProjects() {
        var factory = facility("alloy_steel", 1, false);
        var unreported = GameState.builder().build();
        var summary = FacilityOperatingStatus.summarize(unreported, factory);
        assertTrue(summary.awaitingReport()); assertFalse(summary.needsAttention());
        var healthy = GameState.builder().industryAccounts(List.of(account(Map.of("steel", 20.0), 0, 10))).build();
        assertFalse(FacilityOperatingStatus.summarize(healthy, factory).needsAttention());
        assertTrue(FacilityOperatingStatus.summarize(withLimit(healthy, "Material"), factory).needsAttention());
        assertTrue(FacilityOperatingStatus.summarize(withLimit(unreported, "Electricity"), factory).needsAttention());
        assertFalse(FacilityOperatingStatus.summarize(withLimit(unreported, "Material"), factory).awaitingReport());
        assertFalse(FacilityOperatingStatus.summarize(withLimit(healthy, "Material"), facility("alloy_steel", 1, true)).needsAttention());
        assertFalse(FacilityOperatingStatus.summarize(unreported, facility("alloy_steel", 0, false)).awaitingReport());
        var paused = new BusinessOperatingPlan.Decision(0, false, "Unfunded demand", 0, 100);
        var state = healthy.toBuilder().businessLedger(healthy.businessLedger().withDecisions(Map.of("facility", paused))).build();
        var limited = FacilityOperatingStatus.summarize(state, factory);
        assertTrue(limited.needsAttention()); assertEquals("Producing (limited)", limited.status());
        var transport = FacilityOperatingStatus.summarize(GameState.builder().industryAccounts(List.of(account(Map.of(), 0, 10))).build(),
                facility("cargo_terminal", 1, false));
        assertTrue(transport.awaitingReport()); assertFalse(transport.needsAttention());
    }
    @Test void publicCapacityReportsReachTheAttentionFilterAndHiveLaborIsNotMistakenForUnpaidStaffing() {
        var publicFactory = facility("alloy_steel", 1, false);
        var publicState = withLimit(GameState.builder().industryAccounts(List.of(account(Map.of(), 0, 10))).build(), "Material");
        var report = FacilityOperatingStatus.summarize(publicState, publicFactory);
        assertEquals("Waiting for inputs", report.status()); assertTrue(report.needsAttention());
        var hive = new IndustrialFacility(publicFactory.id(), publicFactory.planetId(), publicFactory.applicationId(), "owner",
                IndustrialFacility.HIVE_GRID, 1, 10, publicFactory.workerProfessionId(), false, 0);
        var hiveState = GameState.builder().industryAccounts(List.of(account(Map.of("steel", 20.0), 0, 0))).build();
        report = FacilityOperatingStatus.summarize(hiveState, hive);
        assertEquals("Producing", report.status()); assertFalse(report.needsAttention());
        assertTrue(report.details().stream().anyMatch(text -> text.contains("hive labor is not cash-paid")));
    }
    @Test void onlyConfirmedMaterialDepositAndFuelShortagesProvideCommodityTargets() {
        var limits = List.of(new ProductionConstraints.Constraint("Material", "refined_iron", 10, 0),
                new ProductionConstraints.Constraint("Material", "refined_iron", 20, 0),
                new ProductionConstraints.Constraint("Deposit", "iron_ore", 10, 0),
                new ProductionConstraints.Constraint("Rated generator fuel", "refined_uranium", 10, 0),
                new ProductionConstraints.Constraint("Electricity", "kWh", 10, 0),
                new ProductionConstraints.Constraint("Working capital", "credits", 10, 0),
                new ProductionConstraints.Constraint("Material", "carbon_dust", 10, 10));
        var decision = new BusinessOperatingPlan.Decision(10, true, "Measured limits", 0, 0, limits);
        var state = GameState.builder().build();
        state = state.toBuilder().businessLedger(state.businessLedger().withDecisions(Map.of("facility", decision))).build();
        var targets = FacilityOperatingStatus.summarize(state, facility("alloy_steel", 1, false)).missingMaterials();
        assertEquals(List.of("iron_ore", "refined_iron", "refined_uranium"), targets);
        assertThrows(UnsupportedOperationException.class, () -> targets.add("mutation"));
    }

    @Test void constraintResourcesUseLocalizedBodyApplicationAndUnitNames() {
        var state = SpaceConquestEngine.fromSolScenario().getGameState();
        var earth = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.name().equals("Earth")).findFirst().orElseThrow();
        assertEquals(LocalizationCatalog.textOr("body." + earth.id() + ".name", earth.name()),
                FacilityOperatingStatus.resourceName(state,
                        new ProductionConstraints.Constraint("Local marketplace", earth.id(), 1, 0)));
        assertEquals(TechnologyDisplayNames.application("alloy_steel"), FacilityOperatingStatus.resourceName(state,
                new ProductionConstraints.Constraint("Research", "alloy_steel", 1, 0)));
        assertEquals(LocalizationCatalog.text("ui.industry.resource.electricity"), FacilityOperatingStatus.resourceName(state,
                new ProductionConstraints.Constraint("Electricity", "kWh", 1, 0)));
        assertEquals("Incompatible installed equipment or profession", FacilityOperatingStatus.resourceName(state,
                new ProductionConstraints.Constraint("Work or site", "Incompatible installed equipment or profession", 1, 0)));
        assertEquals(LocalizationCatalog.text("ui.industry.resource.unknown"), FacilityOperatingStatus.resourceName(state,
                new ProductionConstraints.Constraint("Future constraint", "private_internal_resource_id", 1, 0)));
        assertEquals(LocalizationCatalog.text("ui.industry.constraint.other"),
                FacilityOperatingStatus.constraintName("Future constraint"));
    }

    private static String status(GameState state, IndustrialFacility facility) {
        return FacilityOperatingStatus.summarize(state, facility).status();
    }
    private static GameState withLimit(GameState state, String kind) {
        var decision = new BusinessOperatingPlan.Decision(10, true, "Recorded resource limit", 0, 0,
                List.of(new ProductionConstraints.Constraint(kind, "refined_iron", 10, 0)));
        return state.toBuilder().businessLedger(state.businessLedger().withDecisions(Map.of("facility", decision))).build();
    }
    private static IndustrialFacility facility(String application, int tier, boolean expanding) {
        return new IndustrialFacility("facility", "earth", application, "owner", IndustrialFacility.PUBLIC_STATE,
                tier, 10, "industrial_worker", expanding, 0);
    }
    private static IndustryAccount account(Map<String, Double> output, double kwh, int workers) {
        return new IndustryAccount("facility", Map.of(), output, Map.of(), 0, 0, 0, 0, kwh, 0, 0, false, 0, 0, workers);
    }
    private static CommercialHub hub(String body, double stock) {
        return new CommercialHub(body + "-market", body, 0, 100000, stock, 10,
                Map.of("steel_scrap", new MarketOrder("steel_scrap", stock, 0, 1, 0)));
    }
}

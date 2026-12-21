package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class PublicProductionReportsTest {
    private static final List<String> APPLICATIONS = List.of("alloy_steel", "hydroponic_growth_arrays", "mining_outpost", "nuclear_power_app");

    @Test void dailyPlanPublishesPublicFactoryFarmMineAndGeneratorLimitsWithoutChangingOrdersOrFunds() throws Exception {
        var state = world();
        var planned = BusinessOperatingPlan.prepare(state);
        assertEquals(state.industrialFacilities().size(), planned.businessLedger().operatingDecisions().size());
        for (var facility : state.industrialFacilities()) {
            var report = planned.businessLedger().operatingDecisions().get(facility.id());
            assertNotNull(report, facility.applicationId());
            assertEquals(report.requestedWorkers() > 0, report.operate(), facility.applicationId());
            assertTrue(report.requestedWorkers() <= facility.allocatedWorkers(), facility.applicationId());
            assertFalse(report.constraints().isEmpty(), facility.applicationId());
            assertEquals(report.operate(), BusinessOperatingPlan.allowed(planned, facility));
        }
        var reactor = planned.businessLedger().operatingDecisions().get("nuclear_power_app");
        assertTrue(reactor.constraints().stream().anyMatch(c -> c.kind().equals("Rated generator fuel") && c.available() == 0));
        assertEquals(state.industrialFacilities(), planned.industrialFacilities());
        assertEquals(state.empires(), planned.empires()); assertEquals(state.industryAccounts(), planned.industryAccounts());
        assertEquals(state.commercialHubs(), planned.commercialHubs()); assertEquals(state.geologicalDeposits(), planned.geologicalDeposits());
    }

    @Test void stateIndustryFollowsOrdersByDefaultAndCanRequireProfitabilityByPolicy() throws Exception {
        var base = BusinessTestWorld.create("household_sewage_containment");
        var application = "household_sewage_containment";
        var recipe = IndustryRecipeCatalog.find(application);
        var equipment = recipe.work().equipment();
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("state-sewage", "site", application,
                "owner", IndustrialFacility.PUBLIC_STATE, 1, equipment.referenceOperators(),
                equipment.operatorProfession(), false, 0));
        var state = base.toBuilder().industrialFacilities(List.of(facility))
                .industryAccounts(List.of(IndustryAccount.empty(facility.id()))).build();
        assertEquals("follow_orders", com.spaceconquest.engine.governance.EmpirePolicyCatalog.selectedOption(
                state, "owner", "state_industry_operation"));
        var orderDriven = BusinessOperatingPlan.prepare(state).businessLedger().operatingDecisions().get(facility.id());
        assertTrue(orderDriven.operate());
        assertEquals("ui.industry.operating.decision.assigned_capacity", orderDriven.reason());

        var restrictive = state.withEmpirePolicySettings(List.of(new com.spaceconquest.engine.governance.EmpirePolicySetting(
                "owner", "state_industry_operation", "profitability_first")));
        var decision = BusinessOperatingPlan.prepare(restrictive).businessLedger().operatingDecisions().get(facility.id());
        assertFalse(decision.operate());
        assertEquals("No funded cost-covering demand or available inputs", decision.reason());
    }

    @Test void theSamePhysicalChecksApplyAcrossOwnershipWhileHiveFacilitiesHaveNoCashLimits() throws Exception {
        var state = world();
        var forecast = new GridSupplyPricing.Forecast(Map.of("site", .5), Map.of());
        for (var facility : state.industrialFacilities()) {
            var publicLimits = ProductionConstraints.inspect(state, facility, forecast);
            var corporate = copy(facility, "producer-owner", IndustrialFacility.PRIVATE_CORPORATE);
            var company = new Corporation("producer-owner", "Producer", "owner", "site", "AUDIT", 0,
                    List.of(corporate.id()), List.of(), List.of());
            var corporateState = state.toBuilder().corporations(List.of(company)).industrialFacilities(List.of(corporate)).build();
            var corporateLimits = ProductionConstraints.inspect(corporateState, corporate, forecast);
            assertEquals(publicLimits.stream().filter(c -> !c.kind().equals("Working capital")).toList(),
                    corporateLimits.stream().filter(c -> !c.kind().equals("Working capital")).toList(), facility.applicationId());
            var publicCapital = publicLimits.stream().filter(c -> c.kind().equals("Working capital")).findFirst();
            var corporateCapital = corporateLimits.stream().filter(c -> c.kind().equals("Working capital")).findFirst();
            if (publicCapital.isPresent() && corporateCapital.isPresent())
                assertTrue(publicCapital.get().required() >= corporateCapital.get().required(), facility.applicationId());
            assertTrue(publicLimits.stream().anyMatch(c -> c.kind().contains("capital") || c.kind().contains("funding")), facility.applicationId());
            var hive = copy(facility, "owner", IndustrialFacility.HIVE_GRID);
            var hiveLimits = ProductionConstraints.inspect(state.withIndustrialFacilities(List.of(hive)), hive, forecast);
            assertEquals(publicLimits.stream().filter(c -> !c.kind().contains("capital") && !c.kind().contains("funding")).toList(),
                    hiveLimits, facility.applicationId());
        }
    }

    @Test void capacityFailuresRemainMeasurableAndResearchSurvivesAMissingMarketplace() throws Exception {
        var state = world(); var valid = state.industrialFacilities().getFirst();
        var missingEquipment = new IndustrialFacility(valid.id(), valid.planetId(), valid.applicationId(), valid.ownerEntityId(),
                valid.ownershipType(), 1, valid.allocatedWorkers(), valid.workerProfessionId(), false, 0);
        var limits = ProductionConstraints.inspect(state, missingEquipment, new GridSupplyPricing.Forecast(Map.of(), Map.of()));
        assertTrue(limits.stream().anyMatch(c -> c.kind().equals("Manufacturing capacity") && c.required() > c.available()));
        var owner = state.empires().getFirst();
        var unknown = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), owner.treasuryCredits(),
                owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), List.of(), List.of());
        var noHub = state.withEmpires(List.of(unknown)).toBuilder().commercialHubs(List.of()).build();
        limits = ProductionConstraints.inspect(noHub, missingEquipment, new GridSupplyPricing.Forecast(Map.of(), Map.of()));
        assertTrue(limits.stream().anyMatch(c -> c.kind().equals("Research")));
        assertTrue(limits.stream().anyMatch(c -> c.kind().equals("Local marketplace")));
        var reactor = state.industrialFacilities().getLast();
        var bareReactor = new IndustrialFacility(reactor.id(), reactor.planetId(), reactor.applicationId(), "owner", reactor.ownershipType(),
                1, reactor.allocatedWorkers(), reactor.workerProfessionId(), false, 0);
        assertTrue(ProductionConstraints.inspect(state, bareReactor, new GridSupplyPricing.Forecast(Map.of(), Map.of())).stream()
                .anyMatch(c -> c.kind().equals("Manufacturing capacity") && c.required() > c.available()));
    }

    private GameState world() throws Exception {
        var base = BusinessTestWorld.create("hydroponic_growth_arrays");
        var facilities = APPLICATIONS.stream().map(app -> {
            var plant = PowerPlantCatalog.find(app); var recipe = IndustryRecipeCatalog.find(app);
            int workers = plant == null ? recipe.work().equipment().referenceOperators() : plant.requiredWorkers();
            String profession = plant == null ? recipe.work().equipment().operatorProfession() : plant.workerProfessionId();
            return ScenarioFactoryAssets.commission(new IndustrialFacility(app, "site", app, "owner", IndustrialFacility.PUBLIC_STATE,
                    1, workers, profession, false, 0));
        }).toList();
        var hub = new CommercialHub("hub", "site", 0, 1e10, 0, 10, Map.of());
        return base.toBuilder().industrialFacilities(facilities).corporations(List.of()).commercialHubs(List.of(hub))
                .industryAccounts(facilities.stream().map(f -> IndustryAccount.empty(f.id())).toList()).build();
    }
    private IndustrialFacility copy(IndustrialFacility f, String owner, String ownership) {
        return new IndustrialFacility(f.id(), f.planetId(), f.applicationId(), owner, ownership, f.tier(), f.allocatedWorkers(),
                f.workerProfessionId(), f.isUndergoingExpansion(), f.expansionProgress(), f.productionEquipment());
    }
}

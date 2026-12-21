package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.ProductionEquipment;
import com.spaceconquest.engine.industry.FacilityPayroll;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MixedFacilityPayrollTest {
    @Test
    void facilityPaysItsApplicationDefinedCrewAcrossProfessionGroups() throws Exception {
        var state = BusinessTestWorld.create("industrial_soil_cultivation");
        var equipment = new ProductionEquipment("rolling-line", "PROCESSING", 1000, 80,
                "industrial_worker", 0, 1, 1, null, 1,
                Map.of("industrial_worker", 40, "technician", 20, "engineer", 8, "service_worker", 12));
        var facility = new IndustrialFacility("processor", "site", "steel_casting_rolling", "processor-owner",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 80, "industrial_worker", false, 0, equipment);
        var households = List.of(household("industrial_worker", 500), household("technician", 200),
                household("engineer", 100), household("service_worker", 200));
        state = state.toBuilder().industrialFacilities(List.of(facility))
                .industryAccounts(List.of(IndustryAccount.empty(facility.id())))
                .householdAccounts(households).build();

        var result = new HouseholdEconomyProcessor().processPrepared(state, DataModelLoader.loadRaces(),
                false, null, Map.of());

        assertEquals(80, result.paidWorkersByFacility().get(facility.id()));
        double expectedWages = 40 * 40 + 20 * 35 + 8 * 146 + 12 * 14;
        assertEquals(expectedWages, result.wagesByFacility().get(facility.id()), 1e-9);
        assertEquals(expectedWages, FacilityPayroll.dailyCostCredits(facility, 80), 1e-9);
        assertEquals(22, FacilityPayroll.affordableWorkers(facility, 1000));
    }

    private static HouseholdAccount household(String profession, int count) {
        return new HouseholdAccount("site", "sol", "owner", "human", profession, count,
                count * 10_000.0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), new HouseholdEmployment(count, 0, 0, 0));
    }
}

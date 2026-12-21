package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Profession;
import com.spaceconquest.engine.GameState;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublicSectorBudgetRequirementsTest {
    @Test
    void municipalReplacementBudgetUsesStableReferencePrices() {
        var materials = Map.of("gypsum_castings", 1_000_000.0, "precast_concrete", 2_000_000.0);
        double expected = materials.entrySet().stream().mapToDouble(entry -> entry.getValue()
                * com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(entry.getKey())).sum();

        assertEquals(expected, MunicipalAssetReplacementDemand.budgetCost(materials), 1e-9);
    }

    @Test
    void educationAndHealthStaffingRequirementsScaleWithResidentPopulation() {
        long residents = 7_800_000_000L;
        long expectedTeachers = Math.round(residents * 0.0129);
        long expectedMedicalWorkers = Math.round(residents * 0.0085);

        assertEquals(expectedTeachers, Math.round(residents * WorkforceSkillPolicy.teacherTargetPerResident()));
        assertEquals(expectedMedicalWorkers, Math.round(residents
                * HealthWorkforcePolicy.load().requiredWorkersPerResident()));
        assertTrue(expectedTeachers > 100_000_000L);
        assertTrue(expectedMedicalWorkers > 65_000_000L);
    }

    @Test
    void defaultRequirementComesFromTargetPayrollAndModeledOperatingCosts() {
        long residents = 1_000_000;
        var requirements = PublicSectorBudgetRequirements.forPopulation(residents);
        var staffing = PublicSectorStaffingPolicy.load();
        double lawPayroll = residents * staffing.policePerResident() * Profession.getBaseWageForProfession("police");
        double educationPayroll = residents * WorkforceSkillPolicy.teacherTargetPerResident()
                * Profession.getBaseWageForProfession("teacher")
                + residents * WorkforceSkillPolicy.scientistTargetPerResident()
                * Profession.getBaseWageForProfession("scientist");
        var serviceSupport = PublicSectorBudgetRequirements.serviceSupportRequirements(residents);
        double publicServiceNeed = PublicSectorBudgetRequirements.residentPublicServiceRequirement(null, "",
                residents, ServiceSectorPolicy.load().householdServiceRequirementShare());
        double bureaucratPayroll = residents * staffing.bureaucratsPerResident()
                * Profession.getBaseWageForProfession("bureaucrat");
        double bureaucratSupport = PublicSectorBudgetRequirements.serviceSupportRequirements(residents).get("services");

        assertEquals(lawPayroll + serviceSupport.get("law"), requirements.lawAndOrder(), 1e-9);
        assertEquals(educationPayroll + serviceSupport.get("education"), requirements.education(), 1e-9);
        assertEquals(publicServiceNeed + bureaucratPayroll + bureaucratSupport,
                requirements.publicServices(), 1e-9);
        assertEquals(requirements.education() + requirements.lawAndOrder() + requirements.healthServices()
                + requirements.welfare() + requirements.publicServices() + requirements.infrastructure()
                + requirements.planetaryMilitias(), requirements.total(), 1e-6);
    }

    @Test
    void fundingPercentagesIndependentlyScaleSectorNeed() {
        long residents = 100_000;
        var full = SystemEconomy.createDefault("system", "empire", residents);
        var halfEducation = new SystemEconomy("system", "empire", 0.5, 1, 1, 1, 1,
                full.totalBudgetCredits(), full.accumulatedMilitiaInvestment(), full.educationLevel(),
                full.lawAndOrderLevel(), full.healthAndWelfareLevel(), full.infrastructureLevel(),
                full.planetaryMilitiaLevel(), full.employedTeachers(), full.employedScientists(), full.employedPolice(),
                full.employedMedicalWorkers(), full.employedEngineers(), full.employedTechnicians(),
                full.employedSoldiers(), full.recruitableSoldiers(), full.taxRate(), full.empireContributionRate(),
                full.budgetCreditsPerResident(), full.householdServiceRequirementShare());

        assertEquals(PublicSectorBudgetRequirements.forPopulation(residents).education() * .5,
                halfEducation.sectorBudgetAtPopulation(residents, "education"), 1e-9);
        assertEquals(full.sectorBudgetAtPopulation(residents, "law"),
                halfEducation.sectorBudgetAtPopulation(residents, "law"), 1e-9);
        assertTrue(halfEducation.budgetAtPopulation(residents) < full.budgetAtPopulation(residents));
    }

    @Test
    void welfareNeedUsesFullClaimRatherThanSliderReducedPayout() {
        var household = new HouseholdAccount("body", "system", "empire", "human", "worker",
                100, 0, 0, 50, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                null, null, null, null, null, 100);
        var state = GameState.builder().householdAccounts(List.of(household)).build();

        var requirements = PublicSectorBudgetRequirements.forSystem(state, "system", "empire", 0, 0.5);

        assertEquals(100, requirements.welfare(), 1e-9);
    }

    @Test
    void healthServicesAndGeneralPublicServicesHaveDistinctRequirements() {
        long residents = 1_000_000;
        var requirements = PublicSectorBudgetRequirements.forPopulation(residents, 0.5);
        var expectedPublicServices = PublicSectorBudgetRequirements.residentPublicServiceRequirement(null, "",
                residents, 0.5);

        assertTrue(requirements.healthServices() > 0);
        double adminPayroll = residents * PublicSectorStaffingPolicy.load().bureaucratsPerResident()
                * Profession.getBaseWageForProfession("bureaucrat");
        double adminSupport = PublicSectorBudgetRequirements.serviceSupportRequirements(residents).get("services");
        assertEquals(expectedPublicServices + adminPayroll + adminSupport, requirements.publicServices(), 1e-9);
        assertEquals(0, requirements.welfare(), 1e-9);
    }

    @Test
    void liveSystemBudgetRetainsAdministrationPayrollAndWorkplaceSupport() {
        long residents = 1_000_000;
        double serviceShare = 0.5;
        var state = GameState.builder().build();
        var systemRequirements = PublicSectorBudgetRequirements.forSystem(state, "system", "empire",
                residents, serviceShare, 0.0, 0.0);
        var populationRequirements = PublicSectorBudgetRequirements.forPopulation(residents, serviceShare,
                0.0, 0.0);
        double populationResidentService = PublicSectorBudgetRequirements.residentPublicServiceRequirement(null,
                "", residents, serviceShare);
        assertEquals(populationRequirements.publicServices() - populationResidentService,
                systemRequirements.publicServices(), 1e-9);
    }

    @Test
    void publicAdministrationStaffGenerateFundedWorkplaceServiceDemand() {
        var admin = new HouseholdAccount("body", "system", "empire", "human", "bureaucrat",
                100, 0, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                null, new HouseholdEmployment(100, 100, 0, 0, 0, 0), null, null, null,
                0, 0, 0, HouseholdFoodPantry.empty());
        var state = GameState.builder().householdAccounts(List.of(admin)).build();
        var economy = SystemEconomy.createDefault("system", "empire", 1_000);
        double expected = PublicSectorServicePolicy.load().dailyCostCredits("services", 100)
                * economy.publicServicesAllocation();

        assertEquals(expected, PublicSectorBudgetRequirements.publicSectorServiceSupportNeed(state, "body",
                "system", "empire", economy), 1e-9);
    }
}

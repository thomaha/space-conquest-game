package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PublicIndustryFundingTest {
    @Test void serviceAppropriationIsReservedBeforePayrollEvenWhenCashIsTemporarilyFull() throws Exception {
        var state = world(1e6); var economy = state.systemEconomies().getFirst();
        assertEquals(economy.sectorBudget(state, "infrastructure") * .75,
                PublicIndustryFunding.reserved(state, economy), 1e-9);
        assertEquals(0, PublicIndustryFunding.request(state, state.industrialFacilities().getFirst(),
                state.industryAccounts().getFirst(), FactoryFreightPolicy.ratesByBody(state)));
        var disabled = state.withIndustryAccounts(List.of(state.industryAccounts().getFirst().withPublicSubsidy(false)));
        assertEquals(0, PublicIndustryFunding.reserved(disabled, economy));
        assertEquals(0, PublicIndustryFunding.reserved(state, SystemEconomy.createDefault("remote", "owner", 100)));
    }

    @Test void actualOperatingSupportCannotExceedTheExistingInfrastructureAppropriation() throws Exception {
        var state = world(0); var facility = state.industrialFacilities().getFirst();
        assertTrue(PublicIndustryFunding.request(state, facility, state.industryAccounts().getFirst(),
                FactoryFreightPolicy.ratesByBody(state)) > 0);
        var result = new PlanetaryMunicipalProcessor().processMunicipalFinances(state);
        var account = result.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElseThrow();
        var economy = state.systemEconomies().getFirst();
        assertTrue(account.subsidyCredits() > 0);
        assertTrue(account.subsidyCredits() <= economy.sectorBudget(state, "infrastructure"));
        assertEquals(account.subsidyCredits(), account.operatingCashCredits(), 1e-9);
        assertEquals(state.empires(), result.updatedEmpires());
    }

    @Test void freightMarkupCannotExplodeWhenDailyFactoryPurchasesTemporarilyCollapse() throws Exception {
        var state = world(1e6);
        double rate = FactoryFreightPolicy.ratesByBody(state, Map.of("earth", 1.0)).get("earth");

        assertEquals(0.25, rate, 1e-12);
    }

    private GameState world(double cash) throws Exception {
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var planet = new Planet("earth", "Earth", "", 1, 9.81, 1, 0, 1, "TERRESTRIAL", "BREATHABLE", true, .7,
                List.of(), List.of(), List.of(new Population("human", Map.of(25, 100L))));
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", List.of(planet), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("sewer", "earth", "household_sewage_containment",
                "owner", IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0));
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(owner)).industrialFacilities(List.of(facility))
                .industryAccounts(List.of(IndustryAccount.empty("sewer").withOperatingCash(cash).withPublicSubsidy(true)))
                .systemEconomies(List.of(SystemEconomy.createDefault("sol", "owner", 100)))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e9, 0, 10,
                        Map.of("household_wastewater", new MarketOrder("household_wastewater", 0, 1e6, 0, 0))))).build();
    }
}

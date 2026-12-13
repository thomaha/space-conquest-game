package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.logistics.TradeRoute;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CorporateProfitTaxProcessorTest {
    private final CorporateProfitTaxProcessor processor = new CorporateProfitTaxProcessor();

    @Test
    void annualNetLossPreventsTaxAfterProfitableAndLossMakingMonths() {
        GameState firstProfit = state(500.0, List.of(account("factory", 100.0, 0.0, 0.0)),
                new CorporateTaxAccount("corp", 0.0, 0.0, 0.0, 0.0, 0.0)).withTurn(1);
        var firstDay = processor.process(firstProfit);
        assertEquals(0.0, firstDay.accounts().getFirst().paidTaxCredits(), 0.001);
        assertEquals(100.0, firstDay.accounts().getFirst().yearToDateNetProfitCredits(), 0.001);

        GameState lateLoss = firstProfit.toBuilder().turn(300)
                .industryAccounts(List.of(account("factory", 0.0, 200.0, 0.0)))
                .corporateTaxAccounts(firstDay.accounts()).build();
        var beforeYearEnd = processor.process(lateLoss);
        assertEquals(0.0, beforeYearEnd.accounts().getFirst().assessedTaxCredits(), 0.001);
        assertEquals(-100.0, beforeYearEnd.accounts().getFirst().yearToDateNetProfitCredits(), 0.001);

        GameState yearEnd = lateLoss.toBuilder().turn(365)
                .industryAccounts(List.of(account("factory", 0.0, 0.25, 0.0)))
                .corporateTaxAccounts(beforeYearEnd.accounts()).build();
        var settled = processor.process(yearEnd);
        assertEquals(100.25, settled.accounts().getFirst().lossCarryforwardCredits(), 0.001);
        assertEquals(0.0, settled.accounts().getFirst().taxableProfitCredits(), 0.001);
        assertEquals(0.0, settled.accounts().getFirst().assessedTaxCredits(), 0.001);
        assertEquals(0.0, settled.accounts().getFirst().yearToDateNetProfitCredits(), 0.001);
        assertEquals(0.0, settled.accounts().getFirst().paidTaxCredits(), 0.001);
    }

    @Test
    void profitableAnnualNetIsAssessedOnceAtYearEnd() {
        GameState profitable = state(500.0, List.of(account("factory", 100.0, 0.0, 0.0)),
                new CorporateTaxAccount("corp", 0.0, 0.0, 0.0, 0.0, 0.0)).withTurn(1);
        var firstDay = processor.process(profitable);
        GameState yearEnd = profitable.toBuilder().turn(365)
                .industryAccounts(List.of(account("factory", 50.0, 0.0, 0.0)))
                .corporateTaxAccounts(firstDay.accounts()).build();
        var settled = processor.process(yearEnd);
        assertEquals(150.0, settled.accounts().getFirst().taxableProfitCredits(), 0.001);
        assertEquals(30.0, settled.accounts().getFirst().assessedTaxCredits(), 0.001);
        assertEquals(30.0, settled.accounts().getFirst().paidTaxCredits(), 0.001);
        assertEquals(0.0, settled.accounts().getFirst().yearToDateNetProfitCredits(), 0.001);
    }

    @Test
    void taxesRealizedNetProfitAfterLossCarryforwardAndCreditsLocalBody() {
        GameState state = state(500.0,
                List.of(account("factory", 200.0, 0.0, 0.0),
                        account("mine", 0.0, 50.0, 0.0)),
                new CorporateTaxAccount("corp", 25.0, 0.0, 0.0, 0.0, 0.0));

        var result = processor.process(state);
        CorporateTaxAccount tax = result.accounts().getFirst();
        assertEquals(125.0, tax.taxableProfitCredits(), 0.001);
        assertEquals(25.0, tax.assessedTaxCredits(), 0.001);
        assertEquals(25.0, tax.paidTaxCredits(), 0.001);
        assertEquals(0.0, tax.lossCarryforwardCredits(), 0.001);
        assertEquals(475.0, result.corporations().getFirst().liquidCapitalReserves(), 0.001);
        assertEquals(25.0, result.collectedByBody().get("earth"), 0.001);
    }

    @Test
    void unpaidTaxStaysWithCorporationAndLaterCashPaysItWithoutRetaxingLoss() {
        GameState first = state(5.0, List.of(account("factory", 100.0, 0.0, 0.0)),
                new CorporateTaxAccount("corp", 0.0, 0.0, 0.0, 0.0, 0.0));
        var assessed = processor.process(first);
        assertEquals(15.0, assessed.accounts().getFirst().unpaidTaxCredits(), 0.001);
        assertEquals(5.0, assessed.collectedByBody().get("earth"), 0.001);

        Corporation funded = new Corporation("corp", "Corp", "empire", "earth", "INDUSTRY",
                20.0, List.of("factory", "mine"), List.of(), List.of());
        var settled = processor.process(first.toBuilder().corporations(List.of(funded))
                .industryAccounts(List.of(account("factory", 0.0, 30.0, 0.0)))
                .corporateTaxAccounts(assessed.accounts()).build());
        assertEquals(0.0, settled.accounts().getFirst().taxableProfitCredits(), 0.001);
        assertEquals(30.0, settled.accounts().getFirst().lossCarryforwardCredits(), 0.001);
        assertEquals(15.0, settled.accounts().getFirst().paidTaxCredits(), 0.001);
        assertEquals(5.0, settled.corporations().getFirst().liquidCapitalReserves(), 0.001);
    }

    @Test
    void unpopulatedFacilityProfitIsCreditedToPopulatedHeadquarters() {
        var result = processor.process(state(100.0,
                List.of(account("mine", 100.0, 0.0, 0.0)),
                new CorporateTaxAccount("corp", 0.0, 0.0, 0.0, 0.0, 0.0)));

        assertEquals(Map.of("earth", 20.0), result.collectedByBody());
    }

    @Test
    void taxFromForeignHostedFacilityIsCreditedToItsTerritorialGovernment() {
        GameState initial = state(100.0, List.of(account("mine", 100.0, 0.0, 0.0)),
                new CorporateTaxAccount("corp", 0.0, 0.0, 0.0, 0.0, 0.0));
        Empire host = new Empire("host", "Host", "human", "Individualist", 0.0,
                0.1, List.of("foreign_system"), List.of(), Map.of(), List.of(), List.of());
        Planet foreign = new Planet("foreign", "Foreign", "", 1.0, 1.0, 1.0, 0.0, 1.0,
                "TERRESTRIAL", "BREATHABLE", true, 0.7, List.of(), List.of(),
                List.of(new Population("human", Map.of(25, 100L))));
        SolarSystem foreignSystem = new SolarSystem("foreign_system", "Foreign system", "",
                10.0, 0.0, 0.0, 1.0, 1.0, "Yellow", List.of(foreign), List.of());
        var facilities = List.of(facility("factory", "earth"), facility("mine", "foreign"));

        var result = processor.process(initial.toBuilder().empires(List.of(initial.empires().getFirst(), host))
                .solarSystems(List.of(initial.solarSystems().getFirst(), foreignSystem))
                .industrialFacilities(facilities).build());

        assertEquals(Map.of("foreign", 20.0), result.collectedByBody());
    }

    @Test
    void taxesOnlyQuotedNetAsteroidMiningProfitOnce() {
        GameState initial = state(1_000.0, List.of(),
                new CorporateTaxAccount("corp", 0.0, 0.0, 0.0, 0.0, 0.0));
        var material = new com.spaceconquest.engine.ship.MiningResourceEconomics(
                1, 0, 500.0, 600.0, 600.0, 200.0, 4, 4, 0);
        var totals = new com.spaceconquest.engine.ship.MiningEconomicsTotals("corp", "miner", "belt",
                Map.of("iron", material));
        var miningState = new com.spaceconquest.engine.ship.ShipMiningState(Map.of(), Map.of(
                com.spaceconquest.engine.ship.MiningEconomicsTotals.key("corp", "miner", "belt"), totals));
        GameState withMining = initial.toBuilder().shipMiningState(miningState).build();

        var taxed = processor.process(withMining);
        assertEquals(400.0, taxed.accounts().getFirst().taxableProfitCredits(), 1e-6);
        assertEquals(80.0, taxed.accounts().getFirst().paidTaxCredits(), 1e-6);
        assertEquals(400.0, taxed.accounts().getFirst().settledMiningProfitCredits(), 1e-6);

        var settledAgain = processor.process(withMining.toBuilder().corporations(taxed.corporations())
                .corporateTaxAccounts(taxed.accounts()).build());
        assertEquals(0.0, settledAgain.accounts().getFirst().taxableProfitCredits(), 1e-6);
        assertEquals(0.0, settledAgain.accounts().getFirst().paidTaxCredits(), 1e-6);

        var additionalSale = material.withSale(5, 200.0, 200.0, 100.0, true);
        var updatedTotals = new com.spaceconquest.engine.ship.MiningEconomicsTotals("corp", "miner", "belt",
                Map.of("iron", additionalSale));
        var laterMining = new com.spaceconquest.engine.ship.ShipMiningState(Map.of(), Map.of(
                com.spaceconquest.engine.ship.MiningEconomicsTotals.key("corp", "miner", "belt"), updatedTotals));
        var laterTax = processor.process(withMining.toBuilder().shipMiningState(laterMining)
                .corporations(taxed.corporations()).corporateTaxAccounts(taxed.accounts()).build());
        assertEquals(100.0, laterTax.accounts().getFirst().taxableProfitCredits(), 1e-6);
        assertEquals(20.0, laterTax.accounts().getFirst().paidTaxCredits(), 1e-6);

        var unquoted = new com.spaceconquest.engine.ship.MiningResourceEconomics(
                1, 1, 500.0, 600.0, 0.0, 0.0, 6, 6, 0);
        var unquotedTotals = new com.spaceconquest.engine.ship.MiningEconomicsTotals("corp", "miner", "belt",
                Map.of("iron", unquoted));
        var unquotedState = withMining.toBuilder().shipMiningState(new com.spaceconquest.engine.ship.ShipMiningState(
                Map.of(), Map.of(com.spaceconquest.engine.ship.MiningEconomicsTotals.key("corp", "miner", "belt"),
                        unquotedTotals))).build();
        var unquotedTax = processor.process(unquotedState);
        assertEquals(0.0, unquotedTax.accounts().getFirst().taxableProfitCredits(), 1e-6);
    }

    @Test
    void taxRemainsDueWhenNoMunicipalityCanReceiveIt() {
        GameState state = state(100.0, List.of(account("factory", 100.0, 0.0, 0.0)),
                new CorporateTaxAccount("corp", 0.0, 0.0, 0.0, 0.0, 0.0))
                .toBuilder().solarSystems(List.of()).build();

        var result = processor.process(state);
        assertEquals(20.0, result.accounts().getFirst().unpaidTaxCredits(), 0.001);
        assertEquals(0.0, result.accounts().getFirst().paidTaxCredits(), 0.001);
        assertEquals(100.0, result.corporations().getFirst().liquidCapitalReserves(), 0.001);
        assertEquals(Map.of(), result.collectedByBody());
    }

    @Test
    void independentCorporationIsNotChargedAnEmpireTaxWithoutAnAffiliation() {
        GameState affiliated = state(100.0, List.of(account("factory", 100.0, 0.0, 0.0)),
                new CorporateTaxAccount("corp", 0.0, 0.0, 0.0, 0.0, 0.0));
        Corporation original = affiliated.corporations().getFirst();
        Corporation independent = new Corporation(original.id(), original.name(), "", original.headquartersEntityId(),
                original.marketOrientation(), original.liquidCapitalReserves(), original.ownedFacilityIds(),
                original.ownedShipIds(), original.claimedVeinIds());

        var result = processor.process(affiliated.toBuilder().corporations(List.of(independent)).build());

        assertEquals(0.0, result.accounts().getFirst().assessedTaxCredits(), 0.001);
        assertEquals(0.0, result.accounts().getFirst().paidTaxCredits(), 0.001);
        assertEquals(100.0, result.corporations().getFirst().liquidCapitalReserves(), 0.001);
        assertEquals(Map.of(), result.collectedByBody());
    }

    @Test
    void freightProfitIsTaxedAndFreightLossCarriesForward() {
        TradeRoute profit = new TradeRoute("route", "Carrier", "corp", "source",
                "destination", "steel", 10, 0, 100, List.of("ship"), 10,
                true, TradeRoute.RETURNING, 0, 0, 40, 40);
        GameState state = state(100, List.of(),
                new CorporateTaxAccount("corp", 0, 0, 0, 0, 0))
                .withTradeRoutes(List.of(profit));
        Planet alternate = new Planet("a_body", "A body", "", 1.0, 1.0, 1.0, 0.0, 1.0,
                "TERRESTRIAL", "BREATHABLE", true, 0.7, List.of(), List.of(),
                List.of(new Population("human", Map.of(25, 100L))));
        SolarSystem original = state.solarSystems().getFirst();
        SolarSystem expanded = new SolarSystem(original.id(), original.name(), original.description(),
                original.x(), original.y(), original.z(), original.sunMass(), original.sunDiameter(), original.sunColor(),
                List.of(alternate, original.planets().getFirst()), original.asteroidBelts());
        Corporation originalCorporation = state.corporations().getFirst();
        Corporation unpopulatedHeadquarters = new Corporation(originalCorporation.id(), originalCorporation.name(),
                originalCorporation.empireId(), "zzz_unpopulated_hq", originalCorporation.marketOrientation(),
                originalCorporation.liquidCapitalReserves(), originalCorporation.ownedFacilityIds(),
                originalCorporation.ownedShipIds(), originalCorporation.claimedVeinIds());
        state = state.toBuilder().solarSystems(List.of(expanded))
                .corporations(List.of(unpopulatedHeadquarters)).build();
        var taxed = processor.process(state);
        assertEquals(40, taxed.accounts().getFirst().taxableProfitCredits(), 0.001);
        assertEquals(8, taxed.accounts().getFirst().paidTaxCredits(), 0.001);
        assertEquals(Map.of("a_body", 8.0), taxed.collectedByBody());

        TradeRoute loss = new TradeRoute("route", "Carrier", "corp", "source",
                "destination", "steel", 10, 0, 100, List.of("ship"), 10,
                true, TradeRoute.RETURNING, 0, 0, -25, 15);
        var carried = processor.process(state.withTradeRoutes(List.of(loss))
                .withCorporateTaxAccounts(taxed.accounts()));
        assertEquals(25, carried.accounts().getFirst().lossCarryforwardCredits(), 0.001);
        assertEquals(0, carried.accounts().getFirst().assessedTaxCredits(), 0.001);
    }

    private GameState state(double reserves, List<IndustryAccount> accounts, CorporateTaxAccount previous) {
        Empire empire = new Empire("empire", "Empire", "human", "Individualist", 0.0,
                0.2, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        Corporation corporation = new Corporation("corp", "Corp", "empire", "earth", "INDUSTRY",
                reserves, List.of("factory", "mine"), List.of(), List.of());
        IndustrialFacility factory = facility("factory", "earth");
        IndustrialFacility mine = facility("mine", "moon");
        Planet earth = new Planet("earth", "Earth", "", 1.0, 1.0, 1.0, 0.0, 1.0,
                "TERRESTRIAL", "BREATHABLE", true, 0.7, List.of(), List.of(),
                List.of(new Population("human", Map.of(25, 100L))));
        SolarSystem sol = new SolarSystem("sol", "Sol", "", 0.0, 0.0, 0.0,
                1.0, 1.0, "Yellow", List.of(earth), List.of());
        return GameState.builder().turn(365).empires(List.of(empire)).corporations(List.of(corporation))
                .solarSystems(List.of(sol))
                .industrialFacilities(List.of(factory, mine)).industryAccounts(accounts)
                .corporateTaxAccounts(List.of(previous)).build();
    }

    private IndustrialFacility facility(String id, String body) {
        return new IndustrialFacility(id, body, "consumer_goods_mfg", "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 100, "industrial_worker", false, 0.0);
    }

    private IndustryAccount account(String id, double sales, double inputs, double wages) {
        return new IndustryAccount(id, Map.of(), Map.of(), Map.of(), inputs, wages, sales, 0.0, 0.0, 0.0);
    }
}

package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks repeatability of the economy's main flows without dumping full entity snapshots on failure. */
class SeedRepeatabilityAuditTest {
    private record Flow(long paidWorkers, double outputKg, double salesKg, double salesCredits) {}
    private record Order(double supplyKg, double demandKg, double price) {}
    private record Snapshot(Map<String, Flow> applicationFlows, Map<String, Order> marketOrders,
                            double householdSavings, double corporateCash, double marketCash,
                            double municipalDebt, double generationKw, double loadKw) {}

    @Test void sameSeedProducesSameEconomyWithinOneJvm() throws Exception {
        Configurator.setLevel(SpaceConquestEngine.class.getName(), Level.WARN);
        Snapshot first = run(43, 100);
        Snapshot second = run(43, 100);
        assertEquals(first.applicationFlows(), second.applicationFlows(), "application production and sales");
        assertEquals(first.marketOrders(), second.marketOrders(), "market supply, demand and prices");
        assertEquals(first.householdSavings(), second.householdSavings(), "household savings");
        assertEquals(first.corporateCash(), second.corporateCash(), "corporate liquidity");
        assertEquals(first.marketCash(), second.marketCash(), "market cash");
        assertEquals(first.municipalDebt(), second.municipalDebt(), "municipal debt");
        assertEquals(first.generationKw(), second.generationKw(), "grid generation");
        assertEquals(first.loadKw(), second.loadKw(), "grid load");
    }

    private static Snapshot run(long seed, int days) throws Exception {
        GameState generated = new GalaxyGenerator(seed).generateGameState(2, 0,
                GameStartScenario.PRE_SPACE_FLIGHT);
        var rates = generated.systemEconomies().stream()
                .map(economy -> economy.withPersonalTaxRates(.20, .30, .40)).toList();
        var engine = new SpaceConquestEngine(seed);
        engine.applyGameState(generated.withSystemEconomies(rates));
        for (int day = 0; day < days; day++) engine.stepTurn();
        return snapshot(engine.getGameState());
    }

    private static Snapshot snapshot(GameState state) {
        var facilities = new HashMap<String, IndustrialFacility>();
        state.industrialFacilities().forEach(facility -> facilities.put(facility.id(), facility));
        var flows = new TreeMap<String, double[]>();
        for (IndustryAccount account : state.industryAccounts()) {
            IndustrialFacility facility = facilities.get(account.facilityId());
            if (facility == null) continue;
            double[] totals = flows.computeIfAbsent(facility.applicationId(), ignored -> new double[4]);
            totals[0] += account.paidWorkers();
            totals[1] += account.producedKg().values().stream().mapToDouble(Double::doubleValue).sum();
            totals[2] += account.soldKg().values().stream().mapToDouble(Double::doubleValue).sum();
            totals[3] += account.salesCredits();
        }
        var applicationFlows = new TreeMap<String, Flow>();
        flows.forEach((id, totals) -> applicationFlows.put(id,
                new Flow(Math.round(totals[0]), totals[1], totals[2], totals[3])));
        var orders = new TreeMap<String, Order>();
        for (var hub : state.commercialHubs()) for (var order : hub.activeOrders().values())
            orders.put(hub.entityId() + ":" + order.resourceId(),
                    new Order(order.supplyKg(), order.demandKg(), order.pricePerKg()));
        double householdSavings = state.householdAccounts().stream()
                .mapToDouble(HouseholdAccount::savingsCredits).sum();
        double corporateCash = state.corporations().stream()
                .mapToDouble(Corporation::liquidCapitalReserves).sum();
        double marketCash = state.marketAccounts().stream().mapToDouble(MarketAccount::unsettledSalesCredits).sum();
        double municipalDebt = state.planetaryBalanceSheets().stream()
                .mapToDouble(PlanetaryBalanceSheet::outstandingDebtCredits).sum();
        double generation = state.powerGrids().stream().mapToDouble(grid -> grid.totalGenerationKw()).sum();
        double load = state.powerGrids().stream().mapToDouble(grid -> grid.totalDemandKw()).sum();
        return new Snapshot(applicationFlows, orders, householdSavings, corporateCash, marketCash,
                municipalDebt, generation, load);
    }
}

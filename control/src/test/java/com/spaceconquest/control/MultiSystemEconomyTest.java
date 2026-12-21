package com.spaceconquest.control;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.DecimalNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.spaceconquest.control.ai.*;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.industry.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MultiSystemEconomyTest {
    @TempDir Path directory;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final class Decisions {
        final EmpireEconomicPlanner economy = new EmpireEconomicPlanner();
        final EmpirePowerPlanner power = new EmpirePowerPlanner();
        final EmpireOperatingCapitalPlanner cash = new EmpireOperatingCapitalPlanner();
        void submit(GameState state, CommandQueue queue) {
            var owner = state.empires().getFirst(); var recovery = cash.plan(state, owner); recovery.forEach(queue::submit);
            if (recovery.isEmpty() && !EmpireOperatingCapitalPlanner.needsSupport(state, owner)) power.plan(state, owner).forEach(queue::submit);
            economy.plan(state, owner).forEach(queue::submit);
        }
    }
    private IndustryAccount account(GameState state, String id) {
        return state.industryAccounts().stream().filter(value -> value.facilityId().equals(id)).findFirst().orElse(IndustryAccount.empty(id));
    }
    private String firstHubDifference(GameState expected, GameState actual) {
        for (var expectedHub : expected.commercialHubs()) {
            var actualHub = actual.commercialHubs().stream().filter(value -> value.id().equals(expectedHub.id()))
                    .findFirst().orElse(null);
            if (actualHub == null) return "Missing commercial hub " + expectedHub.id();
            var materialIds = new TreeSet<String>(expectedHub.activeOrders().keySet());
            materialIds.addAll(actualHub.activeOrders().keySet());
            for (String materialId : materialIds) {
                var expectedOrder = expectedHub.activeOrders().get(materialId);
                var actualOrder = actualHub.activeOrders().get(materialId);
                if (!sameOrder(expectedOrder, actualOrder))
                    return "Hub " + expectedHub.id() + " order " + materialId + ": expected "
                            + compact(expectedOrder) + " but was " + compact(actualOrder);
            }
            if (!sameHubMetadata(expectedHub, actualHub))
                return "Hub " + expectedHub.id() + " metadata differs: tariff "
                        + format(expectedHub.transactionTariffRate()) + "/" + format(actualHub.transactionTariffRate())
                        + ", capacity kg " + format(expectedHub.storageCapacityKg()) + "/" + format(actualHub.storageCapacityKg())
                        + ", stored kg " + format(expectedHub.currentStoredWeightKg()) + "/" + format(actualHub.currentStoredWeightKg())
                        + ", range " + format(expectedHub.logisticsRangeUnits()) + "/" + format(actualHub.logisticsRangeUnits())
                        + ", stock targets equal " + expectedHub.stockTargets().equals(actualHub.stockTargets())
                        + ", stock history equal " + expectedHub.stockHistory().equals(actualHub.stockHistory())
                        + ", reserved fuel equal " + expectedHub.reservedTradeFuel().equals(actualHub.reservedTradeFuel())
                        + ", margin " + format(expectedHub.transactionProfitMarginRate()) + "/"
                        + format(actualHub.transactionProfitMarginRate());
        }
        return "No commercial hub difference above the comparison tolerance was found";
    }
    private boolean sameOrder(MarketOrder first, MarketOrder second) {
        if (first == second) return true;
        if (first == null || second == null || !first.resourceId().equals(second.resourceId())
                || !close(first.supplyKg(), second.supplyKg()) || !close(first.demandKg(), second.demandKg())
                || !close(first.pricePerKg(), second.pricePerKg())
                || !close(first.shortcomingScore(), second.shortcomingScore())) return false;
        var firstLots = first.oreInventory().lots(); var secondLots = second.oreInventory().lots();
        if (firstLots.size() != secondLots.size()) return false;
        for (int index = 0; index < firstLots.size(); index++) {
            var firstLot = firstLots.get(index); var secondLot = secondLots.get(index);
            if (!firstLot.materialId().equals(secondLot.materialId())
                    || !firstLot.originId().equals(secondLot.originId())
                    || !close(firstLot.massKg(), secondLot.massKg())
                    || !firstLot.assay().sameComposition(secondLot.assay())) return false;
        }
        return true;
    }
    private boolean sameHubMetadata(CommercialHub first, CommercialHub second) {
        return first.id().equals(second.id()) && first.entityId().equals(second.entityId())
                && close(first.transactionTariffRate(), second.transactionTariffRate())
                && close(first.storageCapacityKg(), second.storageCapacityKg())
                && close(first.currentStoredWeightKg(), second.currentStoredWeightKg())
                && close(first.logisticsRangeUnits(), second.logisticsRangeUnits())
                && first.stockTargets().equals(second.stockTargets())
                && first.stockHistory().equals(second.stockHistory())
                && first.reservedTradeFuel().equals(second.reservedTradeFuel())
                && close(first.transactionProfitMarginRate(), second.transactionProfitMarginRate());
    }
    private boolean sameHubs(List<CommercialHub> first, List<CommercialHub> second) {
        if (first.size() != second.size()) return false;
        for (var hub : first) {
            var other = second.stream().filter(value -> value.id().equals(hub.id())).findFirst().orElse(null);
            if (other == null || !sameHubMetadata(hub, other)) return false;
            var materials = new HashSet<>(hub.activeOrders().keySet());
            materials.addAll(other.activeOrders().keySet());
            for (String material : materials)
                if (!sameOrder(hub.activeOrders().get(material), other.activeOrders().get(material))) return false;
        }
        return true;
    }
    private boolean close(double first, double second) { return Math.abs(first - second) <= 1e-8; }
    private JsonNode rounded(Object value) { return rounded(JSON.valueToTree(value)); }
    private JsonNode rounded(JsonNode node) {
        if (node.isObject()) {
            ObjectNode result = JSON.createObjectNode();
            node.fields().forEachRemaining(entry -> result.set(entry.getKey(), rounded(entry.getValue())));
            return result;
        }
        if (node.isArray()) {
            ArrayNode result = JSON.createArrayNode();
            node.forEach(value -> result.add(rounded(value)));
            return result;
        }
        if (node.isFloatingPointNumber())
            return DecimalNode.valueOf(node.decimalValue().setScale(2, java.math.RoundingMode.HALF_UP));
        return node.deepCopy();
    }
    private String compact(MarketOrder order) {
        return order == null ? "missing" : String.format(Locale.ROOT,
                "supply %.2f kg, demand %.2f kg, price %.2f, shortcoming %.2f, ore lots %s",
                order.supplyKg(), order.demandKg(), order.pricePerKg(), order.shortcomingScore(),
                order.oreInventory().lots().stream().map(lot -> lot.materialId() + "@" + lot.originId()
                        + ":" + format(lot.massKg()) + "kg " + lot.assay().massPercent()).toList());
    }
    private String format(double value) { return String.format(Locale.ROOT, "%.2f", value); }
    private String noOutputDiagnostic(GameState state, String facilityId, String outputId, int day) {
        var facility = state.industrialFacilities().stream().filter(value -> value.id().equals(facilityId))
                .findFirst().orElseThrow();
        var decision = state.businessLedger().operatingDecisions().get(facility.id());
        var facilityAccount = account(state, facility.id());
        String reason = decision == null ? "no operating decision" : decision.reason();
        String constraints = decision == null ? "none" : decision.constraints().stream()
                .map(value -> value.kind() + ":" + value.resource() + " " + format(value.available())
                        + "/" + format(value.required())).collect(java.util.stream.Collectors.joining(", "));
        return String.format(Locale.ROOT,
                "\nNo %s output at %s day %d: readiness=%s; decision=%s; requested workers=%d; paid workers=%d; "
                        + "cash=%.2f; inputs=%s; constraints=[%s].",
                outputId, facilityId, day,
                FacilityOperatingReadiness.inspect(state, facility.ownerEntityId(), facility.id()).status(), reason,
                decision == null ? 0 : decision.requestedWorkers(), facilityAccount.paidWorkers(),
                facilityAccount.operatingCashCredits(), facilityAccount.inputStockKg(), constraints);
    }

    private String cashSnapshot(GameState state, int day) {
        String industry = state.industryAccounts().stream()
                .map(value -> value.facilityId() + "=" + format(value.operatingCashCredits())).sorted()
                .collect(java.util.stream.Collectors.joining(", "));
        String markets = state.marketAccounts().stream()
                .map(value -> value.hubId() + "=" + format(value.unsettledSalesCredits())).sorted()
                .collect(java.util.stream.Collectors.joining(", "));
        String corporations = state.corporations().stream()
                .map(value -> value.id() + "=" + format(value.liquidCapitalReserves())).sorted()
                .collect(java.util.stream.Collectors.joining(", "));
        String municipalities = state.planetaryBalanceSheets().stream()
                .map(value -> value.planetId() + "=" + format(value.uncollectedLocalCredits())).sorted()
                .collect(java.util.stream.Collectors.joining(", "));
        double householdSavings = state.householdAccounts().stream().mapToDouble(HouseholdAccount::savingsCredits).sum();
        return String.format(Locale.ROOT,
                "\nCash snapshot day %d: empire treasury=%.2f; household savings=%.2f; "
                        + "industry operating cash={%s}; market cash={%s}; corporate reserves={%s}; municipal cash={%s}.",
                day, state.empires().stream().mapToDouble(Empire::treasuryCredits).sum(), householdSavings,
                industry, markets, corporations, municipalities);
    }
    private SystemEconomy economy(GameState state, String id) { return state.systemEconomies().stream().filter(value -> value.systemId().equals(id)).findFirst().orElseThrow(); }
    private PlanetaryBalanceSheet sheet(GameState state, String id) { return state.planetaryBalanceSheets().stream().filter(value -> value.systemId().equals(id)).findFirst().orElseThrow(); }
    @Test void aiReactsToMunicipalDebtAcrossRepeatedFiscalReviews() {
        var initial = MultiSystemEconomyWorld.create();
        var engine = new SpaceConquestEngine(42); engine.applyGameState(initial);
        var decisions = new Decisions(); var queue = new CommandQueue();
        double openingTax = economy(initial, "poor").taxRate();
        double openingDebt = sheet(initial, "poor").outstandingDebtCredits();
        double highestTax = openingTax;
        for (int day = 0; day < 20; day++) {
            decisions.submit(engine.getGameState(), queue); queue.processCommands(engine); engine.stepTurn();
            highestTax = Math.max(highestTax, economy(engine.getGameState(), "poor").taxRate());
        }
        var result = engine.getGameState();
        assertTrue(highestTax > openingTax);
        assertTrue(sheet(result, "poor").outstandingDebtCredits() < openingDebt);
    }

    @Test void normalDailyEconomyCoordinatesTwoSystemsAcrossAThirtyDayCheckpoint() throws Exception {
        var initial = MultiSystemEconomyWorld.create(); var engine = new SpaceConquestEngine(42); engine.applyGameState(initial);
        var decisions = new Decisions(); var queue = new CommandQueue(); SpaceConquestEngine resumed = null; Decisions resumedDecisions = null;
        var report = new StringBuilder("# Multi-system economy probe\n\n60 normal engine days with economic, power and operating-capital planners. Opening cash and stock are finite. "
                + "A disk checkpoint after day 30 runs alongside the uninterrupted path.\n\n"
                + "| Day | Treasury | Rich net | Poor debt | Rich transfer | Poor transfer | Poor plant size | Poor ammo kg | Rich tax | Poor tax |\n"
                + "| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |\n");
        int productionDays = 0, contributions = 0, subsidies = 0, recoveries = 0, constructionDays = 0, surplusDays = 0;
        double produced = 0, sold = 0, sales = 0, wages = 0, inputs = 0, power = 0, steel = 0;
        double steelSold = 0, steelSales = 0, steelWages = 0, steelInputs = 0, steelPower = 0, steelMaintenance = 0;
        int taxReversals = 0, lastDirection = 0; double previousTax = economy(initial, "rich").taxRate();
        var observations = new StringBuilder("\n## Production stops and cash snapshots\n");
        for (int day = 0; day < 60; day++) {
            var before = engine.getGameState(); decisions.submit(before, queue); queue.processCommands(engine); var ordered = engine.getGameState();
            double transfer = ordered.industryAccounts().stream().mapToDouble(value -> Math.max(0, value.operatingCashCredits() - account(before, value.facilityId()).operatingCashCredits())).sum();
            if (transfer > 0) { recoveries++; assertEquals(before.empires().getFirst().treasuryCredits() - transfer, ordered.empires().getFirst().treasuryCredits(), .001); }
            if (!ordered.expansionProjects().isEmpty()) constructionDays++;
            engine.stepTurn(); var state = engine.getGameState();
            var receipt = account(state, "poor-ammo");
            double dailyAmmo = receipt.producedKg().getOrDefault("cannon_round", 0.0);
            produced += dailyAmmo; sold += receipt.soldKg().getOrDefault("cannon_round", 0.0);
            sales += receipt.salesCredits(); wages += receipt.wageCostsCredits(); inputs += receipt.inputCostsCredits(); power += receipt.powerCostsCredits();
            var steelAccount = account(state, "poor-steel");
            steel += steelAccount.producedKg().getOrDefault("steel", 0.0);
            steelSold += steelAccount.soldKg().getOrDefault("steel", 0.0);
            steelSales += steelAccount.salesCredits(); steelWages += steelAccount.wageCostsCredits();
            steelInputs += steelAccount.inputCostsCredits(); steelPower += steelAccount.powerCostsCredits();
            steelMaintenance += steelAccount.maintenanceCostsCredits();
            assertTrue(state.marketAccounts().stream().allMatch(a -> a.unsettledSalesCredits() >= 0));
            if (dailyAmmo > 0) productionDays++;
            else observations.append(noOutputDiagnostic(state, "poor-ammo", "cannon-round", day + 1));
            if (account(state, "poor-steel").producedKg().getOrDefault("steel", 0.0) <= 0)
                observations.append(noOutputDiagnostic(state, "poor-steel", "steel", day + 1));
            if (day == 0 || day == 19 || day == 39 || day == 59) observations.append(cashSnapshot(state, day + 1));
            if (sheet(state, "rich").empireTransferCredits() > 0) contributions++;
            if (sheet(state, "poor").empireTransferCredits() < 0) subsidies++;
            if (sheet(state, "rich").netBalanceCredits() > 0) surplusDays++;
            double tax = economy(state, "rich").taxRate(); int direction = (int) Math.signum(tax - previousTax);
            if (direction != 0) { if (lastDirection != 0 && direction != lastDirection) taxReversals++; lastDirection = direction; } previousTax = tax;
            for (var budget : state.systemEconomies()) {
                for (double allocation : new double[]{budget.educationAllocation(), budget.lawAndOrderAllocation(),
                        budget.healthAndWelfareAllocation(), budget.welfareAllocation(), budget.publicServicesAllocation(),
                        budget.infrastructureAllocation(), budget.planetaryMilitiasAllocation()})
                    assertTrue(allocation >= 0 && allocation <= 1);
                assertTrue(Double.isFinite(budget.totalBudgetCredits()));
            }
            assertTrue(state.empires().getFirst().treasuryCredits() >= EconomicPolicy.current().treasuryReserveCredits());
            assertTrue(state.imperialBalanceSheets().stream().allMatch(value -> value.outstandingDebtCredits() == 0));
            int tier = DevelopedFactory.installation(state.industrialFacilities().stream().filter(value -> value.id().equals("poor-solar")).findFirst().orElseThrow()).size();
            report.append(String.format(Locale.ROOT, "| %d | %.2f | %.2f | %.2f | %.2f | %.2f | %d | %.2f | %.2f | %.2f |%n", day + 1,
                    state.empires().getFirst().treasuryCredits(), sheet(state, "rich").netBalanceCredits(), sheet(state, "poor").outstandingDebtCredits(),
                    sheet(state, "rich").empireTransferCredits(), sheet(state, "poor").empireTransferCredits(), tier,
                    account(state, "poor-ammo").producedKg().getOrDefault("cannon_round", 0.0), tax, economy(state, "poor").taxRate()));
            if (resumed != null) {
                var otherQueue = new CommandQueue(); resumedDecisions.submit(resumed.getGameState(), otherQueue); otherQueue.processCommands(resumed); resumed.stepTurn();
                var other = resumed.getGameState(); assertEquals(state.empires().getFirst().treasuryCredits(), other.empires().getFirst().treasuryCredits(), .01);
                assertEquals(rounded(state.systemEconomies()), rounded(other.systemEconomies()));
                assertEquals(state.expansionProjects().size(), other.expansionProjects().size());
                assertEquals(rounded(account(state, "poor-ammo").producedKg()), rounded(account(other, "poor-ammo").producedKg()));
                assertEquals(rounded(state.industrialFacilities()), rounded(other.industrialFacilities()));
                assertTrue(sameHubs(state.commercialHubs(), other.commercialHubs()), firstHubDifference(state, other));
                assertEquals(rounded(state.marketAccounts()), rounded(other.marketAccounts()));
                assertEquals(rounded(state.industryAccounts()), rounded(other.industryAccounts()));
                assertEquals(rounded(state.corporations()), rounded(other.corporations()));
                assertEquals(rounded(state.powerGrids()), rounded(other.powerGrids()));
            }
            if (day == 29) {
                var file = directory.resolve("economy.scsave").toFile(); var saves = new SaveGameManager(directory); saves.save(file, state, 1, GameClock.START_TIME.plusDays(state.turn()).toString());
                resumed = new SpaceConquestEngine(42); resumed.applyGameState(saves.load(file).toGameState(state.turn(), state.status())); resumedDecisions = new Decisions();
            }
        }
        report.append(observations);
        var end = engine.getGameState(); report.append("\nProduction days: " + productionDays + "; surplus days: " + surplusDays + "; positive transfer days: " + contributions
                + "; subsidy days: " + subsidies + "; recovery days: " + recoveries + "; construction days: " + constructionDays + "; rich tax direction reversals: " + taxReversals + ".\n");
        report.append("\nFinal public factory readiness: " + FacilityOperatingReadiness.inspect(end, "owner", "poor-ammo").status() + ".\n");
        for (var facility : end.industrialFacilities()) {
            var readiness = FacilityOperatingReadiness.inspect(end, "owner", facility.id());
            var facilityAccount = account(end, facility.id());
            report.append(String.format(Locale.ROOT,
                    "\nFacility %s: status %s, potential workers %d, daily cost %.2f, target cash %.2f, proposed transfer %.2f, paid workers %d, operating cash %.2f, input stock %s.",
                    facility.id(), readiness.status(), readiness.potentialWorkers(), readiness.dailyCostCredits(),
                    readiness.targetCashCredits(), readiness.transferCredits(), facilityAccount.paidWorkers(),
                    facilityAccount.operatingCashCredits(), facilityAccount.inputStockKg()));
        }
        for (var grid : end.powerGrids()) report.append(String.format(Locale.ROOT,
                "\nGrid %s: generation %.2f kW, demand %.2f kW, deficit %.2f kW, brownout %s.",
                grid.entityId(), grid.totalGenerationKw(), grid.totalDemandKw(), grid.netBalanceKw(),
                grid.isDeficitBrownoutActive()));
        for (var budget : end.systemEconomies()) report.append(String.format(Locale.ROOT,
                "\nSystem %s: total budget %.2f, tax %.2f%%, infrastructure allocation %.2f.",
                budget.systemId(), budget.totalBudgetCredits(), budget.taxRate() * 100,
                budget.infrastructureAllocation()));
        report.append("\nPublic ammunition: " + produced + " kg produced, " + sold + " kg sold for " + sales
                + " credits; wages " + wages + ", inputs " + inputs + " and electricity " + power + " credits. Local steel produced: " + steel + " kg.\n");
        report.append("Steel finishing: " + steel + " kg produced, " + steelSold + " kg sold for " + steelSales
                + " credits; wages " + steelWages + ", input purchases " + steelInputs + ", electricity " + steelPower
                + " and maintenance " + steelMaintenance + " credits. Input purchases include buffer refills, so these checkpoint totals are not a consumed-input unit cost or a full-rate margin.\n");
        Files.createDirectories(Path.of("target")); Files.writeString(Path.of("target/multi-system-economy.md"), report);
        assertTrue(surplusDays > 10); assertTrue(contributions > 5); assertTrue(subsidies >= 5); assertTrue(recoveries > 0);
        assertTrue(constructionDays > 0, "Persistent measured power shortages must reach funded construction");
        assertTrue(end.industrialFacilities().stream().anyMatch(value -> value.id().equals("poor-solar") && DevelopedFactory.installation(value).size() >= 2));
        assertTrue(productionDays > 15, "A recoverable public factory must not remain stalled");
        assertTrue(sold > 0 && sold <= produced && sales > 0 && wages > 0 && inputs > 0 && power > 0 && steel > 0,
                "Real funded sales must pay wages, material and electricity costs and use local steel production");
        assertEquals(initial.industrialFacilities().size(), end.industrialFacilities().size(), "Existing staffed plants should expand without duplicates");
        assertTrue(taxReversals <= 2, "Bounded fiscal correction should avoid repeated full-step tax overshoot");
    }
}

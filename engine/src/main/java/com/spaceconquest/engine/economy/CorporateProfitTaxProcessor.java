package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.logistics.LaunchServiceActivity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Assesses realized corporate earnings, carries losses and settles local tax receipts. */
public class CorporateProfitTaxProcessor {
    public record Result(List<Corporation> corporations, List<CorporateTaxAccount> accounts,
                         Map<String, Double> collectedByBody) {}

    public Result process(GameState state) {
        Set<String> corporationIds = new LinkedHashSet<>();
        for (Corporation corporation : state.corporations()) corporationIds.add(corporation.id());
        return process(state, BusinessEarnings.resultsByOwner(state, corporationIds));
    }

    Result process(GameState state, BusinessEarnings.OwnerResults earnings) {
        Map<String, IndustrialFacility> facilities = new HashMap<>();
        for (IndustrialFacility facility : state.industrialFacilities()) facilities.put(facility.id(), facility);
        Map<String, CorporateTaxAccount> previous = new HashMap<>();
        for (CorporateTaxAccount account : state.corporateTaxAccounts()) {
            previous.put(account.corporationId(), account);
        }
        Map<String, Empire> empires = new HashMap<>();
        for (Empire empire : state.empires()) empires.put(empire.id(), empire);
        Map<String, List<IndustryAccount>> accountsByOwner = accountsByOwner(state, facilities);
        Map<String, List<LaunchServiceActivity>> elevatorsByOwner = elevatorActivitiesByOwner(state, facilities);
        Set<String> eligibleBodies = eligibleTaxBodies(state);
        List<Corporation> corporations = new ArrayList<>();
        List<CorporateTaxAccount> accounts = new ArrayList<>();
        Map<String, Double> collected = new HashMap<>();
        for (Corporation corporation : state.corporations()) {
            List<IndustryAccount> owned = accountsByOwner.getOrDefault(corporation.id(), List.of());
            Empire empire = corporation.isIndependentNation() ? null : empires.get(corporation.empireId());
            double profit = earnings.resultCredits().getOrDefault(corporation.id(), 0.0);
            double nondeductibleInterest = earnings.interestExpenseCredits().getOrDefault(corporation.id(), 0.0)
                    * (1.0 - (empire == null ? 1.0 : empire.corporateInterestExpenseDeductibility()));
            profit += nondeductibleInterest;
            List<LaunchServiceActivity> elevators = elevatorsByOwner.getOrDefault(corporation.id(), List.of());
            CorporateTaxAccount old = previous.get(corporation.id());
            double yardProfit = state.shipyardLedger().cumulativeProfit().getOrDefault(corporation.id(), 0.0);
            double oldLoss = old == null ? 0.0 : old.lossCarryforwardCredits();
            double oldDue = old == null ? 0.0 : old.unpaidTaxCredits();
            double annualNetProfit = (old == null ? 0.0 : old.yearToDateNetProfitCredits()) + profit;
            boolean yearEnd = state.turn() > 0 && Math.floorMod(state.turn(), 365) == 0;
            double taxable = yearEnd ? Math.max(0.0, annualNetProfit - oldLoss) : 0.0;
            double loss = yearEnd ? Math.max(0.0, oldLoss - annualNetProfit) : oldLoss;
            double settledNetProfit = yearEnd ? 0.0 : annualNetProfit;
            double rate = empire == null ? 0.0 : Math.clamp(empire.corporateTaxRate(), 0.0, 1.0);
            double assessed = taxable * rate;
            double miningProfit = earnings.miningProfitCredits().getOrDefault(corporation.id(), 0.0);
            Set<String> recipients = corporation.isIndependentNation() ? Set.of() : eligibleBodies;
            Map<String, Double> weights = taxRecipientWeights(owned, elevators, facilities, recipients);
            Map<String, Double> newClaims = allocateTax(assessed, weights, recipients,
                    corporation.headquartersEntityId());
            Map<String, Double> unpaidByBody = old == null ? new HashMap<>()
                    : new HashMap<>(old.unpaidTaxByBody());
            newClaims.forEach((bodyId, amount) -> unpaidByBody.merge(bodyId, amount, Double::sum));
            double identifiedDue = sum(unpaidByBody);
            double paid = recipients.isEmpty() ? 0.0 : Math.min(Math.max(0.0,
                    corporation.liquidCapitalReserves()), identifiedDue);
            Map<String, Double> paidByBody = allocateTax(paid, unpaidByBody, unpaidByBody.keySet(), "");
            paidByBody.forEach((bodyId, amount) -> unpaidByBody.computeIfPresent(bodyId,
                    (id, balance) -> Math.max(0.0, balance - amount)));
            unpaidByBody.values().removeIf(amount -> amount <= 1e-9);
            double due = Math.max(0.0, assessed + oldDue - paid);
            corporations.add(new Corporation(corporation.id(), corporation.name(), corporation.empireId(),
                    corporation.headquartersEntityId(), corporation.marketOrientation(),
                    Math.max(0.0, corporation.liquidCapitalReserves() - paid), corporation.ownedFacilityIds(),
                    corporation.ownedShipIds(), corporation.claimedVeinIds(), corporation.controlledSystemIds()));
            accounts.add(new CorporateTaxAccount(corporation.id(), loss, due, taxable, assessed, paid,
                    yardProfit, miningProfit, corporation.empireId(), unpaidByBody, settledNetProfit));
            paidByBody.forEach((bodyId, amount) -> collected.merge(bodyId, amount, Double::sum));
        }
        return new Result(List.copyOf(corporations), List.copyOf(accounts), Map.copyOf(collected));
    }

    private Map<String, List<IndustryAccount>> accountsByOwner(GameState state,
            Map<String, IndustrialFacility> facilities) {
        Map<String, List<IndustryAccount>> grouped = new HashMap<>();
        for (IndustryAccount account : state.industryAccounts()) {
            IndustrialFacility facility = facilities.get(account.facilityId());
            if (facility != null && IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType()))
                grouped.computeIfAbsent(facility.ownerEntityId(), ignored -> new ArrayList<>()).add(account);
        }
        return grouped;
    }

    private Map<String, List<LaunchServiceActivity>> elevatorActivitiesByOwner(GameState state,
            Map<String, IndustrialFacility> facilities) {
        Set<String> elevatorIds = new LinkedHashSet<>();
        state.spaceElevators().forEach(elevator -> elevatorIds.add(elevator.id()));
        Map<String, List<LaunchServiceActivity>> grouped = new HashMap<>();
        for (LaunchServiceActivity activity : state.launchActivities()) {
            if (facilities.containsKey(activity.providerId()) || !elevatorIds.contains(activity.providerId())) continue;
            grouped.computeIfAbsent(activity.providerOwnerId(), ignored -> new ArrayList<>()).add(activity);
        }
        return grouped;
    }

    private Map<String, Double> taxRecipientWeights(List<IndustryAccount> owned,
            List<LaunchServiceActivity> elevators, Map<String, IndustrialFacility> facilities,
            Set<String> recipients) {
        Map<String, Double> weights = new HashMap<>();
        for (IndustryAccount account : owned) {
            double positive = Math.max(0.0, account.realizedResultCredits());
            String bodyId = facilities.get(account.facilityId()).planetId();
            if (positive > 0.0 && recipients.contains(bodyId)) {
                weights.merge(bodyId, positive, Double::sum);
            }
        }
        for (LaunchServiceActivity activity : elevators) {
            double positive = Math.max(0.0, activity.feeCredits() - activity.powerCostCredits());
            if (positive > 0.0 && recipients.contains(activity.bodyId()))
                weights.merge(activity.bodyId(), positive, Double::sum);
        }
        return Map.copyOf(weights);
    }

    private Map<String, Double> allocateTax(double amount, Map<String, Double> weights,
            Set<String> recipients, String headquartersId) {
        if (amount <= 1e-9 || recipients.isEmpty()) return Map.of();
        double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
        if (total > 1e-9) {
            Map<String, Double> allocated = new HashMap<>();
            weights.forEach((bodyId, weight) -> allocated.put(bodyId, amount * weight / total));
            return Map.copyOf(allocated);
        }
        String fallback = recipients.contains(headquartersId) ? headquartersId
                : recipients.stream().sorted().findFirst().orElseThrow();
        return Map.of(fallback, amount);
    }

    private double sum(Map<String, Double> amounts) {
        return amounts.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private Set<String> eligibleTaxBodies(GameState state) {
        Set<String> bodies = new LinkedHashSet<>();
        Map<String, String> systemOwners = new HashMap<>();
        for (Empire empire : state.empires()) {
            for (String systemId : empire.controlledSystemIds()) {
                systemOwners.putIfAbsent(systemId, empire.id());
            }
        }
        for (SolarSystem system : state.solarSystems()) {
            if (!systemOwners.containsKey(system.id())) continue;
            for (Planet planet : system.planets()) {
                if (hasPopulation(planet.populations())) bodies.add(planet.id());
                for (Moon moon : planet.moons()) {
                    if (hasPopulation(moon.populations())) bodies.add(moon.id());
                }
            }
            for (var belt : system.asteroidBelts())
                if (hasPopulation(belt.populations())) bodies.add(belt.id());
            for (var station : state.orbitalStations())
                if (system.id().equals(station.systemId()) && hasPopulation(station.populations()))
                    bodies.add(station.id());
        }
        return Set.copyOf(bodies);
    }

    private boolean hasPopulation(List<Population> populations) {
        return populations != null && populations.stream().anyMatch(population -> population.totalCount() > 0);
    }
}

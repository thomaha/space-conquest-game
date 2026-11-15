package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;

/** One-time scenario endowments; normal ticks never replenish these assets or inventories. */
public final class OpeningIndustrySeeder {
    private OpeningIndustrySeeder() {}

    public static GameState apply(GameState state, GameStartScenario scenario) {
        GameState current = state;
        for (var definition : OpeningIndustryDefinition.load()) {
            if (definition.scenario() != scenario) continue;
            var owner = current.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElse(null);
            if (owner == null) continue;
            var body = current.solarSystems().stream().filter(s -> owner.controlledSystemIds().contains(s.id()))
                    .flatMap(s -> s.planets().stream()).filter(p -> !p.populations().isEmpty())
                    .max(Comparator.comparingLong(p -> p.populations().stream().mapToLong(Population::totalCount).sum())).orElseThrow();
            String prefix = "opening:" + owner.id() + ":" + body.id() + ":";
            if (current.industrialFacilities().stream().anyMatch(f -> f.id().startsWith(prefix))) continue;
            current = seed(current, owner, body, definition);
        }
        return current;
    }

    private static GameState seed(GameState state, Empire owner, Planet body, OpeningIndustryDefinition definition) {
        var owners = new HashSet<String>(); owners.add(owner.id());
        state.corporations().stream().filter(c -> owner.id().equals(c.empireId())).forEach(c -> owners.add(c.id()));
        var removed = new HashSet<String>();
        state.industrialFacilities().stream().filter(f -> f.planetId().equals(body.id()) && owners.contains(f.ownerEntityId())
                && definition.replaceApplications().contains(f.applicationId())).forEach(f -> removed.add(f.id()));
        var facilities = new ArrayList<>(state.industrialFacilities().stream().filter(f -> !removed.contains(f.id())).toList());
        var plan = new OpeningIndustryPlan(definition, state, owner, body);
        plan.balancePower();
        var additions = plan.facilities();
        for (var facility : additions) {
            var generation = DevelopmentKnowledge.definition(facility.applicationId()).generation(1);
            if (generation.recipe() != null && (!generation.recipe().factory().permitsSite(state, body.id())
                    || !ProcessInput.environmentAvailable(state, body.id(), generation.recipe().inputSources())))
                throw new IllegalArgumentException("Opening process environment unavailable: " + facility.applicationId());
        }
        facilities.addAll(additions);
        var corporations = state.corporations().stream().map(c -> new Corporation(c.id(), c.name(), c.empireId(),
                c.headquartersEntityId(), c.marketOrientation(), c.liquidCapitalReserves(),
                c.ownedFacilityIds().stream().filter(id -> !removed.contains(id)).toList(), c.ownedShipIds(), c.claimedVeinIds())).toList();
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(body.id())).findFirst().orElseThrow();
        var orders = new HashMap<>(hub.activeOrders());
        plan.dailyInputs.forEach((material, kg) -> {
            var old = orders.get(material);
            int days = plan.residentSources.containsKey(material) ? 0
                    : definition.externalReserveDays().getOrDefault(material, definition.inputReserveDays());
            orders.put(material, new MarketOrder(material, (old == null ? 0 : old.supplyKg()) + kg * days,
                    (old == null ? 0 : old.demandKg()) + kg, old == null ? MarketProcessor.basePricePerKg(material) : old.pricePerKg(), 0, old == null ? null : old.withSupply((old == null ? 0 : old.supplyKg()) + kg * days).oreInventory()));
        });
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var updatedHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                Math.max(hub.storageCapacityKg(), stored * 1.5), stored, hub.logisticsRangeUnits(), orders,
                hub.stockTargets(), hub.stockHistory(), hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
        var builder = state.toBuilder().industrialFacilities(facilities).corporations(corporations)
                .commercialHubs(state.commercialHubs().stream().map(h -> h.id().equals(hub.id()) ? updatedHub : h).toList())
                .geologicalDeposits(deposits(state, plan));
        var prepared = builder.build();
        var known = StartingApplicationKnowledge.forAssets(owner, facilities, corporations);
        prepared = prepared.withEmpires(state.empires().stream().map(e -> e.id().equals(owner.id()) ? known : e).toList());
        return fund(prepared, plan, additions, hub.id(), removed);
    }

    private static List<GeologicalDeposit> deposits(GameState state, OpeningIndustryPlan plan) {
        var result = new ArrayList<>(state.geologicalDeposits());
        for (String app : plan.units.keySet()) {
            var recipe = DevelopmentKnowledge.definition(app).generation(1).recipe();
            if (recipe == null) continue;
            for (var input : recipe.inputSources()) if (input.source() == ProcessInput.Source.DEPOSIT) {
                double kg = input.kgPerBatch() * plan.baseBatches(app) * plan.units.get(app) * plan.definition.depositReserveDays();
                String id = "opening:" + plan.owner.id() + ":" + plan.body.id() + ":" + input.materialId();
                if (result.stream().anyMatch(d -> d.id().equals(id))) throw new IllegalArgumentException("Duplicate opening deposit: " + id);
                result.add(new GeologicalDeposit(id, plan.body.id(), input.materialId(), kg, kg, 1, true, plan.owner.id(),
                        com.spaceconquest.engine.industry.OreAssay.standard(input.materialId())));
            }
        }
        return result;
    }

    private static GameState fund(GameState state, OpeningIndustryPlan plan, List<IndustrialFacility> additions,
                                  String hubId, Set<String> removed) {
        var owner = state.empires().stream().filter(e -> e.id().equals(plan.owner.id())).findFirst().orElseThrow();
        var requested = new TreeMap<String, Double>();
        for (var facility : additions) {
            var generation = DevelopmentKnowledge.definition(facility.applicationId()).generation(1);
            double daily = facility.allocatedWorkers() * Profession.getBaseWageForProfession(facility.workerProfessionId());
            if (generation.recipe() != null) {
                double batches = plan.plannedBatchesPerDay.getOrDefault(facility.applicationId(),
                        plan.baseBatches(facility.applicationId()) * plan.units.get(facility.applicationId()));
                daily += generation.recipe().inputsKg().entrySet().stream().mapToDouble(e -> e.getValue() * batches * MarketProcessor.basePricePerKg(e.getKey())).sum();
                daily += generation.recipe().work().energyKwhPerBatch() * batches * PowerBillingProcessor.PRICE_PER_KWH;
            } else if (generation.powerPlant().fuelMaterialId() != null)
                daily += generation.powerPlant().fuelKgPerTierDay() * plan.units.get(facility.applicationId())
                        * MarketProcessor.basePricePerKg(generation.powerPlant().fuelMaterialId());
            var policy = OperatingReservePolicy.forApplication(facility.applicationId());
            double days = policy != null && (policy.infrastructureFundingShare() > 0 || policy.automaticFunding())
                    ? Math.max(plan.definition.operatingReserveDays(), policy.targetDays()) : plan.definition.operatingReserveDays();
            requested.put(facility.id(), daily * days);
        }
        double market = plan.dailyInputs.entrySet().stream().mapToDouble(e -> e.getValue() * MarketProcessor.basePricePerKg(e.getKey()))
                .sum() * plan.definition.operatingReserveDays();
        double total = market + requested.values().stream().mapToDouble(Double::doubleValue).sum();
        double available = owner.treasuryCredits() * (1 - plan.definition.treasuryReserveFraction());
        if (total > available) throw new IllegalArgumentException("Opening industry exceeds available scenario working capital: requested "
                + total + ", available " + available + ", market " + market + ", largest facility reserves "
                + requested.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(5).toList());
        var accounts = new ArrayList<>(state.industryAccounts().stream().filter(a -> !removed.contains(a.facilityId())).toList());
        requested.forEach((id, cash) -> {
            var facility = additions.stream().filter(f -> f.id().equals(id)).findFirst().orElseThrow();
            var policy = OperatingReservePolicy.forApplication(facility.applicationId());
            accounts.add(IndustryAccount.empty(id).withOperatingCash(cash).withPublicSubsidy(policy != null && policy.infrastructureFundingShare() > 0));
        });
        var markets = new ArrayList<>(state.marketAccounts());
        var old = markets.stream().filter(a -> a.hubId().equals(hubId)).findFirst().orElse(null);
        if (old != null) markets.remove(old);
        markets.add((old == null ? new MarketAccount(hubId, 0.0) : old).receive(market));
        var funded = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), owner.treasuryCredits() - total,
                owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds());
        return state.toBuilder().industryAccounts(accounts).marketAccounts(markets)
                .empires(state.empires().stream().map(e -> e.id().equals(owner.id()) ? funded : e).toList()).build();
    }
}

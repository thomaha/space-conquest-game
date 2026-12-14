package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdWaterPolicy;
import com.spaceconquest.engine.economy.BusinessLedger;
import com.spaceconquest.engine.economy.PlanetaryTransportPolicy;
import com.spaceconquest.engine.economy.ServiceSectorAccount;
import com.spaceconquest.engine.logistics.LaunchServiceActivity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Settles local electricity service before material production and credits generating plants. */
public class PowerBillingProcessor {
    private static final double HOURS_PER_DAY = 24.0;
    private static final double HOUSEHOLD_KW_PER_PERSON = ElectricityDemandReference.load().residentialKwPerPerson();

    public record Result(List<Empire> empires, List<Corporation> corporations,
                         List<HouseholdAccount> households, List<PowerGridState> grids,
                         Map<String, Integer> poweredWorkers, Map<String, Double> facilityPowerCosts,
                         Map<String, Double> plantSales, Map<String, Double> imperialReceipts,
                         Map<String, Double> imperialExpenses, List<IndustryAccount> industryAccounts,
                         List<LaunchServiceActivity> launchActivities,
                         Map<String, ProductionWork.EnergyBudget> productionEnergy,
                         Map<String, Double> transportElectricityCosts, BusinessLedger businessLedger) {}

    public static double householdDemandKwh(Empire empire, long headcount) {
        return householdDemandKwh(empire == null ? null : empire.unlockedTechIds(), empire != null
                && empire.societyStructure() != null && empire.societyStructure().toLowerCase().contains("hive"), headcount);
    }

    public static double householdDemandKwh(List<String> unlockedTechnologies, boolean hive, long headcount) {
        if (unlockedTechnologies == null || hive || !unlockedTechnologies.contains("electricity")
                || !unlockedTechnologies.contains("industrial_production")) return 0.0;
        return Math.max(0L, headcount) * HOUSEHOLD_KW_PER_PERSON * HOURS_PER_DAY;
    }

    public Result process(GameState state, PowerProcessor.DayResult balance,
                          List<IndustryAccount> generators, Map<String, Integer> paidWorkers) {
        return process(state, balance, generators, paidWorkers, GridSupplyPricing.tariffs(state, generators, balance));
    }
    /** Settles an explicit tariff quote; normal campaign billing uses the cost-derived tariff forecast. */
    public Result process(GameState state, PowerProcessor.DayResult balance,
                          List<IndustryAccount> generators, Map<String, Integer> paidWorkers, Map<String, Double> tariffs) {
        Ledger ledger = new Ledger(state);
        Map<String, Double> physical = new HashMap<>();
        Map<String, Double> billable = new HashMap<>();
        Map<String, Double> consumed = new HashMap<>();
        Map<String, Double> chargesByBody = new HashMap<>();
        Map<String, Double> costs = new HashMap<>();
        Map<String, Integer> powered = new HashMap<>(balance.poweredWorkers());
        Map<String, ProductionWork.EnergyBudget> workEnergy = new HashMap<>();
        Map<String, Empire> empireById = new HashMap<>();
        for (Empire empire : state.empires()) empireById.put(empire.id(), empire);
        var waterPolicy = HouseholdWaterPolicy.load();
        var orbitalBodies = state.orbitalStations().stream().map(com.spaceconquest.engine.macrostructure.OrbitalStation::id)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        for (PowerGridState grid : balance.grids()) {
            double stored = state.powerGrids().stream()
                    .filter(prior -> prior.entityId().equals(grid.entityId()))
                    .mapToDouble(PowerGridState::currentStoredKwh).findFirst().orElse(0.0);
            double available = Math.max(0.0, grid.totalGenerationKw() * HOURS_PER_DAY
                    + availableBatteryEnergy(state, grid.entityId(), stored));
            physical.put(grid.entityId(), Math.min(grid.totalDemandKw() * HOURS_PER_DAY, available));
            billable.put(grid.entityId(), Math.max(0.0, grid.totalGenerationKw() * HOURS_PER_DAY));
        }
        List<LaunchServiceActivity> launches = billLaunches(state, physical, billable,
                consumed, chargesByBody, ledger, tariffs);
        List<HouseholdAccount> households = new ArrayList<>();
        for (HouseholdAccount household : state.householdAccounts()) {
            String body = household.bodyId();
            double tariff = tariffs.getOrDefault(body, 0.0);
            Empire empire = empireById.get(household.empireId());
            double desired = empire == null ? household.unmetBasicElectricityKwh()
                    : householdDemandKwh(empire, household.headcount());
            double delivered = Math.min(desired, physical.getOrDefault(body, 0.0));
            double priced = Math.min(delivered, billable.getOrDefault(body, 0.0));
            double purchased = tariff <= 0 ? priced : Math.min(priced, household.savingsCredits() / tariff);
            double received = delivered - priced + purchased;
            double payment = purchased * tariff;
            boolean orbital = orbitalBodies.contains(body);
            households.add(household.withElectricitySettlement(desired, received, payment,
                    orbital ? waterPolicy.orbitalSanitationWellbeingPenalty() : waterPolicy.sanitationWellbeingPenalty(),
                    orbital ? waterPolicy.orbitalSanitationHealthStress() : waterPolicy.sanitationHealthStress()));
            physical.merge(body, -received, Double::sum);
            billable.merge(body, -purchased, Double::sum);
            consumed.merge(body, received, Double::sum);
            chargesByBody.merge(body, payment, Double::sum);
        }
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (ProductionWork.definition(facility.applicationId()) != null) {
                double energy = balance.productionEnergyKwh().getOrDefault(facility.id(), 0.0);
                double priced = Math.min(energy, Math.max(0, billable.getOrDefault(facility.planetId(), 0.0)));
                billable.merge(facility.planetId(), -priced, Double::sum);
                if (state.orbitalStations().stream().anyMatch(station -> station.id().equals(facility.planetId())))
                    consumed.merge(facility.planetId(), energy, Double::sum);
                workEnergy.put(facility.id(), new ProductionWork.EnergyBudget(energy, priced, tariffs.getOrDefault(facility.planetId(), 0.0)));
                continue;
            }
            billFacility(facility, paidWorkers, powered, billable, consumed,
                    chargesByBody, costs, ledger, tariffs.getOrDefault(facility.planetId(), 0.0));
        }
        TransportPowerSettlement transportPower = settleTransportElectricity(state, physical, billable,
                consumed, chargesByBody, tariffs);
        Map<String, Double> sales = payGenerators(state, generators, chargesByBody, ledger);
        List<PowerGridState> grids = settledGrids(state, balance.grids(), consumed, tariffs);
        return new Result(List.copyOf(ledger.empires.values()), List.copyOf(ledger.corporations.values()),
                List.copyOf(households), grids, Map.copyOf(powered), Map.copyOf(costs), Map.copyOf(sales),
                Map.copyOf(ledger.receipts), Map.copyOf(ledger.expenses), ledger.cash.snapshot(),
                List.copyOf(launches), Map.copyOf(workEnergy), transportPower.costs(), transportPower.ledger());
    }

    private TransportPowerSettlement settleTransportElectricity(GameState state,
            Map<String, Double> physical, Map<String, Double> billable, Map<String, Double> consumed,
            Map<String, Double> chargesByBody, Map<String, Double> tariffs) {
        BusinessLedger business = state.businessLedger();
        for (var entry : business.serviceSectorsByBody().entrySet())
            business = business.withServiceSectorAccount(entry.getKey(),
                    entry.getValue().beginTransportEnergySettlement());
        Map<String, Double> payments = new HashMap<>();
        Map<String, TransportPopulation> transportPopulation = transportPopulation(state);
        for (String bodyId : physical.keySet()) {
            TransportPopulation population = transportPopulation.get(bodyId);
            if (population == null || population.residents() <= 0 || !population.electricityEnabled()) continue;
            long residents = population.residents();
            double requested = PlanetaryTransportPolicy.dailyElectricityDemandKwh(
                    PlanetaryTransportPolicy.PERSONNEL, residents)
                    + PlanetaryTransportPolicy.dailyElectricityDemandKwh(PlanetaryTransportPolicy.GOODS, residents);
            double tariff = Math.max(1e-9, tariffs.getOrDefault(bodyId, 0.0));
            ServiceSectorAccount account = business.serviceSectorAccount(bodyId);
            double availableKwh = Math.min(Math.max(0, physical.getOrDefault(bodyId, 0.0)),
                    Math.max(0, billable.getOrDefault(bodyId, 0.0)));
            double paidKwh = Math.min(requested, Math.min(availableKwh,
                    account.transportReserveCredits() / tariff));
            double payment = paidKwh * tariff;
            business = business.withServiceSectorAccount(bodyId,
                    account.withTransportElectricitySettlement(payment, requested, paidKwh));
            if (payment <= 0) continue;
            physical.merge(bodyId, -paidKwh, Double::sum);
            billable.merge(bodyId, -paidKwh, Double::sum);
            consumed.merge(bodyId, paidKwh, Double::sum);
            chargesByBody.merge(bodyId, payment, Double::sum);
            payments.put(bodyId, payment);
        }
        return new TransportPowerSettlement(business, Map.copyOf(payments));
    }

    private Map<String, TransportPopulation> transportPopulation(GameState state) {
        Map<String, Empire> ownerBySystem = new HashMap<>();
        for (Empire empire : state.empires()) {
            if (empire.controlledSystemIds() == null) continue;
            for (String systemId : empire.controlledSystemIds()) ownerBySystem.putIfAbsent(systemId, empire);
        }
        Map<String, TransportPopulation> result = new HashMap<>();
        for (var system : state.solarSystems()) {
            Empire owner = ownerBySystem.get(system.id());
            boolean enabled = owner != null && owner.unlockedTechIds().contains("electricity")
                    && owner.unlockedTechIds().contains("industrial_production");
            for (var planet : system.planets()) {
                result.put(planet.id(), new TransportPopulation(planet.populations().stream()
                        .mapToLong(com.spaceconquest.engine.Population::totalCount).sum(), enabled));
                for (var moon : planet.moons()) result.put(moon.id(), new TransportPopulation(moon.populations()
                        .stream().mapToLong(com.spaceconquest.engine.Population::totalCount).sum(), enabled));
            }
        }
        return result;
    }

    private record TransportPopulation(long residents, boolean electricityEnabled) {}
    private record TransportPowerSettlement(BusinessLedger ledger, Map<String, Double> costs) {}

    private double availableBatteryEnergy(GameState state, String bodyId, double storedKwh) {
        var station = state.orbitalStations().stream().filter(item -> item.id().equals(bodyId))
                .findFirst().orElse(null);
        if (station == null) return storedKwh;
        double dischargeRateKw = station.modules().stream()
                .filter(com.spaceconquest.engine.macrostructure.StationModule::isOnline)
                .mapToDouble(com.spaceconquest.engine.macrostructure.StationModule::powerStorageDischargeKw).sum();
        return Math.min(storedKwh, dischargeRateKw * HOURS_PER_DAY);
    }

    private List<LaunchServiceActivity> billLaunches(GameState state,
                                                     Map<String, Double> physical,
                                                     Map<String, Double> billable,
                                                     Map<String, Double> consumed,
                                                     Map<String, Double> chargesByBody,
                                                     Ledger ledger, Map<String, Double> tariffs) {
        List<LaunchServiceActivity> settled = new ArrayList<>();
        for (LaunchServiceActivity activity : state.launchActivities()) {
            double delivered = Math.min(activity.powerKwh(),
                    Math.max(0.0, physical.getOrDefault(activity.bodyId(), 0.0)));
            double priced = Math.min(delivered,
                    Math.max(0.0, billable.getOrDefault(activity.bodyId(), 0.0)));
            double charge = Math.min(activity.powerCostCredits(), priced * tariffs.getOrDefault(activity.bodyId(), 0.0));
            double refund = activity.powerCostCredits() - charge;
            if (refund > 0.0) ledger.adjustProvider(state, activity, refund);
            physical.merge(activity.bodyId(), -delivered, Double::sum);
            billable.merge(activity.bodyId(), -priced, Double::sum);
            consumed.merge(activity.bodyId(), activity.powerKwh(), Double::sum);
            chargesByBody.merge(activity.bodyId(), charge, Double::sum);
            settled.add(activity.withPowerCost(charge));
        }
        return settled;
    }

    private void billFacility(IndustrialFacility facility, Map<String, Integer> paidWorkers,
                              Map<String, Integer> powered, Map<String, Double> billable,
                              Map<String, Double> consumed, Map<String, Double> chargesByBody,
                              Map<String, Double> costs, Ledger ledger, double tariff) {
        IndustryRecipeCatalog.Recipe recipe = IndustryRecipeCatalog.find(facility.applicationId());
        if (recipe == null) return;
        int workers = powered.getOrDefault(facility.id(), 0);
        boolean hive = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType());
        int paid = hive ? Math.max(0, facility.allocatedWorkers())
                : paidWorkers.getOrDefault(facility.id(), 0);
        if (!IndustryRecipeCatalog.isUnlocked(ledger.state, facility)
                || !com.spaceconquest.engine.economy.BusinessOperatingPlan.allowed(ledger.state, facility)
                || facility.tier() < recipe.minTier() || workers <= 0 || paid <= 0) {
            powered.put(facility.id(), 0);
            return;
        }
        String body = facility.planetId();
        double fullKwh = PowerProcessor.requestedIndustryKw(facility, paid)
                * HOURS_PER_DAY * workers / paid;
        if (fullKwh <= 0.0) return;
        if (hive) {
            consumed.merge(body, fullKwh, Double::sum);
            billable.merge(body, -Math.min(fullKwh, billable.getOrDefault(body, 0.0)), Double::sum);
            return;
        }
        double pricedKwh = Math.min(fullKwh, billable.getOrDefault(body, 0.0));
        double pricePerWorker = pricedKwh * tariff / workers;
        int affordable = pricePerWorker <= 0.0 ? workers : Math.min(workers,
                (int) Math.floor((ledger.ownerBalance(facility) + 0.0000001) / pricePerWorker));
        double payment = affordable * pricePerWorker;
        powered.put(facility.id(), affordable);
        ledger.changeOwnerBalance(facility, -payment);
        billable.merge(body, -payment / tariff, Double::sum);
        consumed.merge(body, fullKwh * affordable / workers, Double::sum);
        chargesByBody.merge(body, payment, Double::sum);
        costs.put(facility.id(), payment);
    }

    private Map<String, Double> payGenerators(GameState state, List<IndustryAccount> generators,
                                              Map<String, Double> chargesByBody, Ledger ledger) {
        Map<String, IndustrialFacility> facilities = new HashMap<>();
        for (IndustrialFacility facility : state.industrialFacilities()) facilities.put(facility.id(), facility);
        Map<String, Double> totalByBody = new HashMap<>();
        for (IndustryAccount account : generators) {
            IndustrialFacility facility = facilities.get(account.facilityId());
            if (facility != null && account.generatedKwh() > 0.0) {
                totalByBody.merge(facility.planetId(), account.generatedKwh(), Double::sum);
            }
        }
        Map<String, Double> sales = new HashMap<>();
        for (IndustryAccount account : generators) {
            IndustrialFacility facility = facilities.get(account.facilityId());
            if (facility == null || account.generatedKwh() <= 0.0) continue;
            String body = facility.planetId();
            double total = totalByBody.getOrDefault(body, 0.0);
            if (total <= 0.0) continue;
            double revenue = chargesByBody.getOrDefault(body, 0.0) * account.generatedKwh() / total;
            ledger.changeOwnerBalance(facility, revenue);
            sales.put(facility.id(), revenue);
        }
        return sales;
    }

    private List<PowerGridState> settledGrids(GameState state, List<PowerGridState> requested,
                                              Map<String, Double> consumed, Map<String, Double> tariffs) {
        PowerProcessor processor = new PowerProcessor();
        List<PowerGridState> grids = new ArrayList<>();
        for (PowerGridState grid : requested) {
            PowerGridState prior = state.powerGrids().stream()
                    .filter(item -> item.entityId().equals(grid.entityId())).findFirst().orElse(null);
            boolean stationGrid = state.orbitalStations().stream()
                    .anyMatch(station -> station.id().equals(grid.entityId()));
            if (stationGrid) {
                if (prior != null && prior.combatPowerDispatchActive()) {
                    grids.add(prior);
                    continue;
                }
                var station = state.orbitalStations().stream()
                        .filter(item -> item.id().equals(grid.entityId())).findFirst().orElseThrow();
                double demand = consumed.getOrDefault(grid.entityId(), 0.0)
                        + station.currentPowerDemandKw() * HOURS_PER_DAY;
                PowerGridState settled = processor.balanceBodyGrid(state, grid.entityId(),
                        grid.totalGenerationKw(), demand / HOURS_PER_DAY,
                        prior == null ? 0 : prior.currentStoredKwh(), grid.batteryCapacityKwh());
                settled = new PowerGridState(settled.entityId(), settled.totalGenerationKw(),
                        settled.totalDemandKw(), settled.netBalanceKw(), settled.batteryCapacityKwh(),
                        settled.currentStoredKwh(), settled.isDeficitBrownoutActive(),
                        prior == null ? 0 : prior.lastCombatBatteryDrawKwh(),
                        prior != null && prior.combatIndustrySuspended(), false,
                        tariffs.getOrDefault(grid.entityId(), 0.0));
                grids.add(settled);
                continue;
            }
            grids.add(grid.withElectricityTariffCreditsPerKwh(
                    tariffs.getOrDefault(grid.entityId(), 0.0)));
        }
        return List.copyOf(grids);
    }

    private static final class Ledger {
        private final GameState state;
        private final Map<String, Empire> empires = new LinkedHashMap<>();
        private final Map<String, Corporation> corporations = new LinkedHashMap<>();
        private final Map<String, Double> receipts = new HashMap<>();
        private final Map<String, Double> expenses = new HashMap<>();
        private final IndustryOperatingLedger cash;

        private Ledger(GameState state) {
            this.state = state;
            cash = new IndustryOperatingLedger(state.industryAccounts());
            for (Empire empire : state.empires()) empires.put(empire.id(), empire);
            for (Corporation corporation : state.corporations()) corporations.put(corporation.id(), corporation);
        }

        private double ownerBalance(IndustrialFacility facility) {
            if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) {
                return cash.balance(facility);
            }
            Corporation owner = corporations.get(facility.ownerEntityId());
            return owner == null ? 0.0 : Math.max(0.0, owner.liquidCapitalReserves());
        }

        private void changeOwnerBalance(IndustrialFacility facility, double delta) {
            if (delta == 0.0) return;
            if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) {
                cash.change(facility, delta);
            } else if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) {
                Corporation owner = corporations.get(facility.ownerEntityId());
                if (owner == null) return;
                corporations.put(owner.id(), new Corporation(owner.id(), owner.name(), owner.empireId(),
                        owner.headquartersEntityId(), owner.marketOrientation(),
                        Math.max(0.0, owner.liquidCapitalReserves() + delta), owner.ownedFacilityIds(),
                        owner.ownedShipIds(), owner.claimedVeinIds(), owner.controlledSystemIds()));
            }
        }

        private void adjustProvider(GameState state, LaunchServiceActivity activity,
                                    double delta) {
            IndustrialFacility facility = state.industrialFacilities().stream()
                    .filter(item -> activity.providerId().equals(item.id()))
                    .findFirst().orElse(null);
            if (facility != null && IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) {
                cash.change(facility, delta);
            } else if (corporations.containsKey(activity.providerOwnerId())) {
                Corporation owner = corporations.get(activity.providerOwnerId());
                corporations.put(owner.id(), new Corporation(owner.id(), owner.name(), owner.empireId(),
                        owner.headquartersEntityId(), owner.marketOrientation(),
                        owner.liquidCapitalReserves() + delta, owner.ownedFacilityIds(),
                        owner.ownedShipIds(), owner.claimedVeinIds(), owner.controlledSystemIds()));
            } else if (empires.containsKey(activity.providerOwnerId())) {
                Empire owner = empires.get(activity.providerOwnerId());
                empires.put(owner.id(), new Empire(owner.id(), owner.name(), owner.raceId(),
                        owner.societyStructure(), owner.treasuryCredits() + delta,
                        owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                        owner.systemGovernorAssignments(), owner.unlockedTechIds(),
                        owner.activeShipDesignIds(), owner.corporateInterestExpenseDeductibility()));
            }
        }
    }
}

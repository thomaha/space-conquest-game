package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.FactoryServicePurchasePolicy;
import com.spaceconquest.engine.economy.ServiceCategoryPolicy;
import com.spaceconquest.engine.market.*;
import java.util.*;

/** A uniform local tariff covering each participating supplier's share of expected funded sales. */
public final class GridSupplyPricing {
    public record Forecast(Map<String, Double> tariffs, Map<String, Double> productionEnergyKwh,
                           Map<String, Double> priceSignalEnergyKwh, Map<String, Double> demandKwByBody) {
        public Forecast(Map<String, Double> tariffs, Map<String, Double> productionEnergyKwh) {
            this(tariffs, productionEnergyKwh, productionEnergyKwh, Map.of());
        }
        public Forecast(Map<String, Double> tariffs, Map<String, Double> productionEnergyKwh,
                        Map<String, Double> priceSignalEnergyKwh) {
            this(tariffs, productionEnergyKwh, priceSignalEnergyKwh, Map.of());
        }
        public Forecast {
            tariffs = Map.copyOf(tariffs);
            productionEnergyKwh = Map.copyOf(productionEnergyKwh);
            priceSignalEnergyKwh = Map.copyOf(priceSignalEnergyKwh);
            demandKwByBody = demandKwByBody == null ? Map.of() : Map.copyOf(demandKwByBody);
        }
    }
    private GridSupplyPricing() {}
    public static double price(GameState state, String body) {
        var local = state.toBuilder().industrialFacilities(state.industrialFacilities().stream().filter(f -> f.planetId().equals(body)).toList())
                .commercialHubs(state.commercialHubs().stream().filter(h -> h.entityId().equals(body)).toList())
                .powerGrids(state.powerGrids().stream().filter(g -> g.entityId().equals(body)).toList()).build();
        return prices(local).getOrDefault(body, 0.0);
    }
    /** Discarded restart quote includes the prospective funded load rather than only idle demand. */
    public static double priceWithOperatingCash(GameState state, IndustrialFacility facility, double cash) {
        return priceWithFacility(state, facility, cash);
    }
    /** Read-only prospective installation or expansion, including its conditional working cash. */
    public static double priceWithFacility(GameState state, IndustrialFacility facility, double cash) {
        var facilities = new ArrayList<>(state.industrialFacilities());
        facilities.removeIf(f -> f.id().equals(facility.id())); facilities.add(facility);
        var accounts = new ArrayList<>(state.industryAccounts());
        var account = accounts.stream().filter(a -> a.facilityId().equals(facility.id())).findFirst()
                .orElse(IndustryAccount.empty(facility.id()));
        accounts.removeIf(a -> a.facilityId().equals(facility.id()));
        accounts.add(account.withOperatingCash(Math.max(account.operatingCashCredits(), cash)));
        return price(state.toBuilder().industrialFacilities(facilities).industryAccounts(accounts).build(), facility.planetId());
    }
    public static Map<String, Double> prices(GameState state) {
        return forecast(state).tariffs();
    }

    /** Current posted rates saved on local grids, used to settle same-day transfers. */
    public static Map<String, Double> postedTariffs(GameState state) {
        var result = new HashMap<String, Double>();
        state.powerGrids().forEach(grid -> result.putIfAbsent(grid.entityId(),
                grid.electricityTariffCreditsPerKwh()));
        return Map.copyOf(result);
    }
    public static Forecast forecast(GameState state) {
        long payrollTimingStart = MarketPerformanceDiagnostics.start();
        var workers = new HashMap<String, Integer>(); var wages = new HashMap<String, Double>();
        var cashByFacility = FacilitySupplyPricing.cashByFacility(state);
        var paidByFacility = new HashMap<String, Integer>();
        state.industryAccounts().forEach(account -> paidByFacility.put(account.facilityId(), account.paidWorkers()));
        state.industrialFacilities().forEach(f -> {
            var previousPlan = state.businessLedger().operatingDecisions().get(f.id());
            int paid = previousPlan != null ? previousPlan.requestedWorkers()
                    : paidByFacility.containsKey(f.id()) && paidByFacility.get(f.id()) > 0
                    ? paidByFacility.get(f.id())
                    : FacilityPayroll.affordableWorkers(f, cashByFacility.getOrDefault(f.id(), 0.0));
            if (previousPlan != null && previousPlan.operate() && hadElectricityShortfall(previousPlan)) {
                int demandBackedWorkers = FactoryStaffing.forAvailableWork(state, f,
                        Double.POSITIVE_INFINITY).allocatedWorkers();
                paid = Math.max(paid, demandBackedWorkers);
            }
            workers.put(f.id(), paid); wages.put(f.id(), FacilityPayroll.dailyCostCredits(f, paid));
        });
        MarketPerformanceDiagnostics.finish("grid_payroll", state.industrialFacilities().size(), payrollTimingStart);
        long generationTimingStart = MarketPerformanceDiagnostics.start();
        var power = new PowerGenerationProcessor().process(state, workers, wages);
        MarketPerformanceDiagnostics.finish("grid_generation", state.industrialFacilities().size(), generationTimingStart);
        long balanceTimingStart = MarketPerformanceDiagnostics.start();
        var balance = new PowerProcessor().balanceDay(state, power.generationKw(), workers);
        MarketPerformanceDiagnostics.finish("grid_balance", balance.grids().size(), balanceTimingStart);
        long energyTimingStart = MarketPerformanceDiagnostics.start();
        var energy = new HashMap<>(balance.productionEnergyKwh());
        state.industrialFacilities().stream().filter(f -> ProductionWork.definition(f.applicationId()) == null).forEach(f ->
                energy.put(f.id(), PowerProcessor.requestedIndustryKw(f, balance.poweredWorkers().getOrDefault(f.id(), 0)) * 24));
        MarketPerformanceDiagnostics.finish("grid_energy_budget", state.industrialFacilities().size(), energyTimingStart);
        var tariffs = tariffs(state, power.accounts(), balance);
        var priceSignalEnergy = priceSignalEnergyKwh(state, balance, energy);
        var demandKwByBody = new HashMap<String, Double>();
        balance.grids().forEach(grid -> demandKwByBody.put(grid.entityId(), grid.totalDemandKw()));
        return new Forecast(tariffs, Map.copyOf(energy), priceSignalEnergy, demandKwByBody);
    }

    private static boolean hadElectricityShortfall(com.spaceconquest.engine.economy.BusinessOperatingPlan.Decision decision) {
        return decision.constraints().stream().anyMatch(constraint -> "Electricity".equals(constraint.kind())
                && constraint.available() + Math.max(1e-7, constraint.required() * 1e-9)
                < constraint.required());
    }

    private static Map<String, Double> priceSignalEnergyKwh(GameState state, PowerProcessor.DayResult balance,
                                                              Map<String, Double> fundedEnergy) {
        var availableSurplus = new HashMap<String, Double>();
        balance.grids().forEach(grid -> availableSurplus.put(grid.entityId(),
                Math.max(0, grid.netBalanceKw()) * 24));
        state.powerGrids().forEach(grid -> availableSurplus.merge(grid.entityId(),
                Math.max(0, grid.netBalanceKw()) * 24, Math::max));
        var extraDemand = new HashMap<String, Double>();
        var demandByFacility = new HashMap<String, Double>();
        var facilitiesById = new HashMap<String, IndustrialFacility>();
        for (var facility : state.industrialFacilities()) {
            facilitiesById.putIfAbsent(facility.id(), facility);
            if (facility.tier() <= 0 || facility.isUndergoingExpansion()) continue;
            double demandBacked = demandBackedProductionEnergyKwh(state, facility);
            double extra = Math.max(0, demandBacked - fundedEnergy.getOrDefault(facility.id(), 0.0));
            if (extra <= 0) continue;
            demandByFacility.put(facility.id(), extra);
            extraDemand.merge(facility.planetId(), extra, Double::sum);
        }
        var result = new HashMap<String, Double>(fundedEnergy);
        for (var entry : demandByFacility.entrySet()) {
            var facility = facilitiesById.get(entry.getKey());
            if (facility == null) continue;
            double totalExtra = extraDemand.getOrDefault(facility.planetId(), 0.0);
            double surplus = availableSurplus.getOrDefault(facility.planetId(), 0.0);
            double allocated = totalExtra <= 0 ? 0 : Math.min(1, surplus / totalExtra) * entry.getValue();
            result.merge(facility.id(), allocated, Double::sum);
        }
        return Map.copyOf(result);
    }

    private static double ratedProductionEnergyKwh(GameState state, IndustrialFacility facility) {
        if (ProductionWork.definition(facility.applicationId()) != null) {
            var recipe = DevelopedFactory.recipe(facility);
            var definition = ProductionWork.definition(state, facility);
            if (recipe != null && definition != null)
                return ProductionWork.nominalBatches(state, facility, recipe) * definition.energyKwhPerBatch();
            return ProductionWork.nominalKw(facility, facility.allocatedWorkers()) * 24;
        }
        double efficiency = com.spaceconquest.engine.economy.ServiceSectorPolicy.load().efficiencyMultiplier(
                state.businessLedger().serviceCoverageRatio(facility.planetId(), facility.applicationId()));
        return PowerProcessor.requestedIndustryKw(facility, facility.allocatedWorkers()) * 24 * efficiency;
    }

    private static double demandBackedProductionEnergyKwh(GameState state, IndustrialFacility facility) {
        if (ProductionWork.definition(state, facility) == null) return ratedProductionEnergyKwh(state, facility);
        var demandBacked = FactoryStaffing.forAvailableWork(state, facility, Double.POSITIVE_INFINITY);
        if (demandBacked.allocatedWorkers() <= 0) return 0;
        return ProductionWork.quote(state, demandBacked, demandBacked.allocatedWorkers()).energyKwh();
    }
    public static Map<String, Double> tariffs(GameState state, List<IndustryAccount> generators, PowerProcessor.DayResult balance) {
        long timingStart = MarketPerformanceDiagnostics.start();
        var result = new HashMap<String, Double>();
        var facilities = new HashMap<String, IndustrialFacility>();
        state.industrialFacilities().forEach(f -> facilities.put(f.id(), f));
        var generatorsByBody = new HashMap<String, List<IndustryAccount>>();
        for (var account : generators) {
            var facility = facilities.get(account.facilityId());
            if (facility != null && PowerPlantCatalog.find(facility.applicationId()) != null)
                generatorsByBody.computeIfAbsent(facility.planetId(), ignored -> new ArrayList<>()).add(account);
        }
        var taxRateByOwner = SupplyPricingPolicy.taxRatesByOwner(state);
        var hubsByBody = new HashMap<String, CommercialHub>();
        state.commercialHubs().forEach(hub -> hubsByBody.putIfAbsent(hub.entityId(), hub));
        var previousTariffByBody = new HashMap<String, Double>();
        state.powerGrids().forEach(grid -> previousTariffByBody.putIfAbsent(grid.entityId(),
                grid.electricityTariffCreditsPerKwh()));
        var policy = ElectricityPricingPolicy.current();
        for (var grid : balance.grids()) {
            var participants = generatorsByBody.getOrDefault(grid.entityId(), List.of());
            double generated = participants.stream().mapToDouble(IndustryAccount::generatedKwh).sum();
            double sold = Math.min(generated, grid.totalDemandKw() * 24);
            double targetPrice = 0.0;
            var costsByOwner = new HashMap<String, Double>();
            var reservesByOwner = new HashMap<String, Double>();
            var generationByOwner = new HashMap<String, Double>();
            if (sold > 0 && generated > 0) {
                collectOwnerCosts(state, participants, facilities, hubsByBody, costsByOwner,
                        reservesByOwner, generationByOwner);
                targetPrice = requiredCostPrice(generated, costsByOwner, reservesByOwner,
                        generationByOwner, taxRateByOwner);
                targetPrice *= policy.scarcityMultiplier(grid.totalDemandKw() * 24, generated);
            }
            result.put(grid.entityId(), policy.adjustTariff(
                    previousTariffByBody.getOrDefault(grid.entityId(), 0.0), targetPrice));
        }
        MarketPerformanceDiagnostics.finish("grid_tariff_calculation", balance.grids().size(), timingStart);
        return Map.copyOf(result);
    }

    private static void collectOwnerCosts(GameState state, List<IndustryAccount> participants,
            Map<String, IndustrialFacility> facilities, Map<String, CommercialHub> hubsByBody,
            Map<String, Double> costsByOwner, Map<String, Double> reservesByOwner,
            Map<String, Double> generationByOwner) {
        for (var account : participants) {
            var facility = facilities.get(account.facilityId());
            if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) continue;
            double maintenance = FacilitySupplyPricing.declaredMaintenance(facility)
                    + FacilityMaintenancePolicy.dailyMaterialCostCredits(state, facility,
                    hubsByBody.get(facility.planetId()));
            double factoryServices = FactoryServicePurchasePolicy.baselineCostCredits(
                    ServiceCategoryPolicy.load(), facility.applicationId(), account.paidWorkers());
            double costs = account.inputCostsCredits() + account.wageCostsCredits() + maintenance
                    + factoryServices;
            double reserve = FacilitySupplyPricing.capital(state, facility)
                    / SupplyPricingPolicy.current().capitalRecoveryDays();
            costsByOwner.merge(facility.ownerEntityId(), costs, Double::sum);
            reservesByOwner.merge(facility.ownerEntityId(), reserve, Double::sum);
            generationByOwner.merge(facility.ownerEntityId(), account.generatedKwh(), Double::sum);
        }
    }

    private static double requiredCostPrice(double generated,
            Map<String, Double> costsByOwner, Map<String, Double> reservesByOwner,
            Map<String, Double> generationByOwner, Map<String, Double> taxRateByOwner) {
        double price = 0.0;
        for (var owner : costsByOwner.keySet()) {
            double receipts = SupplyPricingPolicy.current().costCoveringReceipts(costsByOwner.get(owner),
                    reservesByOwner.get(owner), taxRateByOwner.getOrDefault(owner, 0.0));
            double required = receipts / generationByOwner.get(owner);
            if (Double.isFinite(required)) price = Math.max(price, required);
        }
        return price;
    }
}

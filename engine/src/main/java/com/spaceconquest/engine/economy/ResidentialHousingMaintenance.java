package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.market.MarketPurchaseQueue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Retires installed residential material, funds local replacement and sells recovered byproducts locally. */
public final class ResidentialHousingMaintenance {
    public record Result(GameState state, ResidentialHousing housing, double saleCredits) {}

    private ResidentialHousingMaintenance() {}

    public static Result process(GameState state, String bodyId, String empireId, ResidentialHousing housing) {
        return process(state, bodyId, empireId, housing, null);
    }

    public static Result process(GameState state, String bodyId, String empireId, ResidentialHousing housing,
                                 MarketPurchaseQueue sharedPurchases) {
        if (housing.designedMaterials().lots().isEmpty()) return new Result(state, housing, 0);
        var policy = MunicipalMaterialPolicy.load();
        var retired = retire(housing.designedMaterials(), housing.installedMaterials(),
                housing.maintenanceWasteElementsKg(), policy);
        GameState current = state;
        if (!retired.replacementDemand().isEmpty()) {
            var purchase = ConstructionMaterials.buyUpTo(current, bodyId, empireId,
                    retired.replacementDemand(), Double.POSITIVE_INFINITY, sharedPurchases);
            current = purchase.state();
            retired = retired.withInstalled(addPurchased(retired.installed(), purchase.acquiredSourcesKg()));
        }
        var hubs = new TreeMap<String, com.spaceconquest.engine.CommercialHub>();
        current.commercialHubs().forEach(hub -> hubs.put(hub.id(), hub));
        var accounts = new TreeMap<String, MarketAccount>();
        current.marketAccounts().forEach(account -> accounts.put(account.hubId(), account));
        var recoveredStock = housing.recoveredMaterials().plus(retired.recovered());
        var sale = LocalMaterialSales.sell(current, current.turn(), bodyId, recoveredStock, hubs, accounts);
        GameState sold = current.toBuilder().commercialHubs(List.copyOf(hubs.values()))
                .marketAccounts(List.copyOf(accounts.values())).build();
        var financialLedger = sold.financialDebtLedger();
        for (var payment : sale.hubPayments()) financialLedger = financialLedger.recordPublicMaterialSale(
                bodyId, payment.hubId(), payment.cashPaid(), payment.supplierCreditIssued(), sold.turn());
        sold = sold.toBuilder().financialDebtLedger(financialLedger).build();
        var updated = housing.withMaintainedMaterials(retired.installed(), sale.remaining(), retired.wasteElementsKg());
        return new Result(sold, updated, sale.credits());
    }

    private record Retirement(OreInventory installed, OreInventory recovered,
                              Map<String, Double> replacementDemand, Map<String, Double> wasteElementsKg) {
        Retirement withInstalled(OreInventory materials) {
            return new Retirement(materials, recovered, replacementDemand, wasteElementsKg);
        }
    }

    private static Retirement retire(OreInventory designed, OreInventory installed, Map<String, Double> priorWaste,
                                     MunicipalMaterialPolicy materialPolicy) {
        var kept = new ArrayList<OreLot>();
        var recovered = new ArrayList<OreLot>();
        var waste = new TreeMap<String, Double>(priorWaste);
        for (var lot : installed.lots()) {
            double retiredMass = lot.massKg()
                    * com.spaceconquest.engine.industry.ConstructionMaterialMaintenance
                    .residentialHousingAnnualReplacementFraction()
                    / com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.daysPerYear();
            double retainedMass = lot.massKg() - retiredMass;
            if (retainedMass > 1e-8) kept.add(lot.scale(retainedMass / lot.massKg()));
            recover(lot, retiredMass, materialPolicy, recovered, waste);
        }
        var retained = new OreInventory(kept);
        var replacements = replacementDemand(designed, retained);
        return new Retirement(retained, new OreInventory(recovered), Map.copyOf(replacements), Map.copyOf(waste));
    }

    private static Map<String, Double> replacementDemand(OreInventory designed, OreInventory retained) {
        var remaining = new TreeMap<String, Double>();
        retained.lots().forEach(lot -> remaining.merge(lot.materialId(), lot.massKg(), Double::sum));
        var catalog = com.spaceconquest.engine.industry.MaterialGradePolicy.catalog();
        var requiredMaterials = designed.lots().stream().map(OreLot::materialId).distinct()
                .sorted(java.util.Comparator.<String>comparingInt(id ->
                        com.spaceconquest.engine.industry.MaterialGradePolicy.minimumGrade(id, catalog)).reversed()
                        .thenComparing(String::compareTo)).toList();
        var demand = new TreeMap<String, Double>();
        for (String required : requiredMaterials) {
            double needed = designed.massKg(required);
            for (String eligible : com.spaceconquest.engine.industry.MaterialGradePolicy
                    .qualifyingMaterialIds(required, catalog)) {
                double used = Math.min(needed, remaining.getOrDefault(eligible, 0.0));
                if (used <= 0) continue;
                remaining.merge(eligible, -used, Double::sum);
                needed -= used;
                if (needed <= 1e-8) break;
            }
            if (needed > 1e-8) demand.put(required, needed);
        }
        return Map.copyOf(demand);
    }

    private static void recover(OreLot lot, double retiredMass, MunicipalMaterialPolicy policy,
                                List<OreLot> recovered, Map<String, Double> waste) {
        var rule = policy.recovery().get(lot.materialId());
        double fraction = rule == null ? 0 : rule.fraction();
        if (fraction > 0) recovered.add(new OreLot(rule.materialId(), "housing-recovery:" + lot.originId(),
                retiredMass * fraction, lot.assay()));
        lot.assay().elementsKg(retiredMass * (1 - fraction)).forEach((element, kg) -> waste.merge(element, kg, Double::sum));
    }

    private static OreInventory addPurchased(OreInventory installed, Map<String, Double> sourcesKg) {
        var lots = new ArrayList<OreLot>();
        sourcesKg.forEach((material, kg) -> {
            if (kg > 1e-8) lots.add(new OreLot(material, "housing-maintenance:" + material,
                    kg, OreAssay.standard(material)));
        });
        return lots.isEmpty() ? installed : installed.plus(new OreInventory(lots));
    }
}

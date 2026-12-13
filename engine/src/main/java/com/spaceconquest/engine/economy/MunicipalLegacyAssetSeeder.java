package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.scenario.OpeningIndustryDefinition;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Seeds the public asset stock implied by the contemporary opening's material procurement plan. */
final class MunicipalLegacyAssetSeeder {
    private MunicipalLegacyAssetSeeder() {}

    static List<PlanetaryBalanceSheet> seed(GameState state, List<PlanetaryBalanceSheet> sheets,
                                            GameStartScenario scenario) {
        boolean enabled = OpeningIndustryDefinition.load().stream().anyMatch(definition ->
                definition.scenario() == scenario && definition.seedMunicipalLegacyAssets());
        if (!enabled || state.turn() != 0) return sheets;
        var policy = MunicipalMaterialPolicy.load();
        var economyBySystemEmpire = new TreeMap<String, SystemEconomy>();
        for (var economy : state.systemEconomies())
            economyBySystemEmpire.put(economy.systemId() + "/" + economy.empireId(), economy);
        var seeded = new ArrayList<PlanetaryBalanceSheet>(sheets.size());
        for (var sheet : sheets) {
            var economy = economyBySystemEmpire.get(sheet.systemId() + "/" + sheet.empireId());
            long systemPopulation = SystemEconomyPopulation.count(state, sheet.systemId());
            long bodyPopulation = bodyPopulation(state, sheet.planetId());
            if (economy == null || systemPopulation <= 0 || bodyPopulation <= 0) {
                seeded.add(sheet);
                continue;
            }
            var current = sheet.municipalMaterials();
            var sectorAssets = new TreeMap<String, OreInventory>(current.sectorAssets());
            double bodyShare = Math.clamp((double) bodyPopulation / systemPopulation, 0, 1);
            for (var entry : policy.sectors().entrySet()) {
                if (sectorAssets.containsKey(entry.getKey())) continue;
                var stock = legacyStock(state, sheet, economy, entry.getKey(), entry.getValue(), bodyShare, policy);
                if (!stock.lots().isEmpty()) sectorAssets.put(entry.getKey(), stock);
            }
            if (sectorAssets.equals(current.sectorAssets())) {
                seeded.add(sheet);
                continue;
            }
            var municipal = new MunicipalMaterials(current.lastProcessedTurn(), sectorAssets,
                    current.recoveredStock(), current.wasteElementsKg(), current.purchasesKg(), current.recoveredKg(),
                    current.purchaseCredits(), current.recyclingSalesCredits(), current.serviceCoverage());
            seeded.add(sheet.withMunicipalMaterials(municipal, 0));
        }
        return List.copyOf(seeded);
    }

    private static OreInventory legacyStock(GameState state, PlanetaryBalanceSheet sheet, SystemEconomy economy,
                                             String sectorId, MunicipalMaterialPolicy.Sector sector,
                                             double bodyShare, MunicipalMaterialPolicy policy) {
        Map<String, Double> basket = sector.basket(state, sheet.empireId(), sheet.planetId());
        double basketCost = basket.entrySet().stream().mapToDouble(entry -> entry.getValue()
                * MunicipalAssetReplacementDemand.unitPrice(state, sheet.planetId(), entry.getKey())).sum();
        double dailyMaterialBudget = Math.max(0, economy.sectorBudget(state, sectorId))
                * sector.materialShare() * bodyShare;
        if (!Double.isFinite(basketCost) || basketCost <= 0 || dailyMaterialBudget <= 0) return OreInventory.empty();
        double replacement = policy.annualReplacementRate();
        if (replacement <= 0) return OreInventory.empty();
        double stockYears = 1 / replacement;
        double annualizedDays = com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.daysPerYear();
        var lots = new ArrayList<OreLot>();
        for (var item : basket.entrySet()) {
            double kgPerDay = dailyMaterialBudget / basketCost * item.getValue();
            double kg = kgPerDay * annualizedDays * stockYears;
            if (kg > 1e-8) lots.add(new OreLot(item.getKey(), "legacy-municipal:" + sheet.planetId()
                    + ":" + sectorId + ":" + item.getKey(), kg, OreAssay.standard(item.getKey())));
        }
        return new OreInventory(lots);
    }

    private static long bodyPopulation(GameState state, String bodyId) {
        for (var system : state.solarSystems()) {
            for (var planet : system.planets()) {
                if (planet.id().equals(bodyId)) return planet.populations().stream().mapToLong(p -> p.totalCount()).sum();
                for (var moon : planet.moons()) if (moon.id().equals(bodyId))
                    return moon.populations().stream().mapToLong(p -> p.totalCount()).sum();
            }
            for (var belt : system.asteroidBelts()) if (belt.id().equals(bodyId))
                return belt.populations().stream().mapToLong(p -> p.totalCount()).sum();
        }
        for (var station : state.orbitalStations()) if (station.id().equals(bodyId))
            return station.populations().stream().mapToLong(p -> p.totalCount()).sum();
        return 0;
    }
}

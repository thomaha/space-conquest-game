package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionProgress;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.market.MarketPurchaseQueue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Advances funded housing projects against local market supply and the application work rate. */
public final class ResidentialConstructionProcessor {
    public GameState advance(GameState state) {
        return advance(state, null);
    }

    public GameState advance(GameState state, MarketPurchaseQueue sharedPurchases) {
        if (state == null || state.planetaryBalanceSheets().isEmpty()) return state;
        var sheets = new ArrayList<>(state.planetaryBalanceSheets());
        GameState current = state;
        for (int sheetIndex = 0; sheetIndex < sheets.size(); sheetIndex++) {
            var sheet = sheets.get(sheetIndex);
            var housing = sheet.residentialHousing();
            if (housing.projects().isEmpty() && housing.designedMaterials().lots().isEmpty()
                    || housing.lastProcessedTurn() >= state.turn()) continue;
            var maintenance = ResidentialHousingMaintenance.process(current, sheet.planetId(), sheet.empireId(), housing,
                    sharedPurchases);
            current = maintenance.state();
            housing = maintenance.housing();
            for (var project : List.copyOf(housing.projects().values()).stream()
                    .sorted(java.util.Comparator.comparing(ResidentialHousing.ConstructionProject::id)).toList()) {
                var capability = ResidentialBuildingCatalog.find(project.applicationId());
                var materialOption = capability == null ? null : capability.materialOption(project.materialOptionId());
                if (materialOption == null) continue;
                var step = ConstructionProgress.advance(current, sheet.planetId(), sheet.empireId(),
                        materialOption.materialsKg(), quantities(project.reservedMaterials()),
                        project.reservedMaterialSourcesKg(),
                        project.completedWork(), capability.requiredWorkHours(),
                        capability.constructionWorkHoursPerDay(), sharedPurchases);
                current = step.state();
                var progressed = project.withProgress(step.workHours(),
                        addAcquired(project.reservedMaterials(), step.consumedKg()), step.consumedSourcesKg());
                housing = housing.updateProject(progressed);
                if (step.complete()) housing = housing.completeProject(project.id());
            }
            housing = housing.withLastProcessedTurn(state.turn());
            var updatedSheet = sheet.withResidentialHousing(housing);
            if (maintenance.saleCredits() > 0) updatedSheet = updatedSheet.withLocalAssetSaleCredits(maintenance.saleCredits());
            sheets.set(sheetIndex, updatedSheet);
        }
        return current.toBuilder().planetaryBalanceSheets(sheets).build();
    }

    private static OreInventory addAcquired(OreInventory existing, Map<String, Double> acquired) {
        var previous = quantities(existing);
        var added = new ArrayList<OreLot>();
        acquired.forEach((material, total) -> {
            double delta = total - previous.getOrDefault(material, 0.0);
            if (delta > 1e-8) added.add(new OreLot(material, "residential-construction:" + material,
                    delta, OreAssay.standard(material)));
        });
        return added.isEmpty() ? existing : existing.plus(new OreInventory(added));
    }

    private static Map<String, Double> quantities(OreInventory inventory) {
        var amounts = new TreeMap<String, Double>();
        inventory.lots().forEach(lot -> amounts.merge(lot.materialId(), lot.massKg(), Double::sum));
        return Map.copyOf(amounts);
    }
}

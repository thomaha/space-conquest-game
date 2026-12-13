package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.DevelopedFactory;
import com.spaceconquest.engine.industry.FactoryConstructionMaterialReceipt;
import com.spaceconquest.engine.industry.FactoryInstallation;
import com.spaceconquest.engine.industry.IndustrialFacility;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Material outputs recoverable from corporate facilities through their recorded dismantling routes. */
public final class CorporateScrapInventory {
    private CorporateScrapInventory() {}

    public static List<CorporateMarketInventory.Holding> facilityHoldings(GameState state, String corporationId) {
        if (state == null || corporationId == null || corporationId.isBlank()) return List.of();
        List<CorporateMarketInventory.Holding> holdings = new ArrayList<>();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (!IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    || !corporationId.equals(facility.ownerEntityId())) continue;
            Map<String, Double> recovered = recoverableFacilityMaterials(facility);
            recovered.forEach((material, kg) -> holdings.add(new CorporateMarketInventory.Holding(
                    "scrap:facility:" + facility.id(), facility.planetId(), material, kg)));
        }
        return List.copyOf(holdings);
    }

    static Map<String, Double> recoverableFacilityMaterials(IndustrialFacility facility) {
        FactoryInstallation installation = DevelopedFactory.installation(facility);
        if (installation == null) return Map.of();
        Map<String, Double> materials = new HashMap<>();
        if (installation.constructionMaterialReceipts().isEmpty()) {
            installation.embodiedMaterialsKg().forEach((source, kg) -> addRecovery(materials, kg,
                    installation.constructionRecoveryOutputsKgPerInputKg().get(source)));
        } else {
            for (FactoryConstructionMaterialReceipt receipt : installation.constructionMaterialReceipts())
                addRecovery(materials, receipt.quantityKg(),
                        receipt.recoveryOutputsKgPerInputKg());
        }
        installation.machinery().forEach(machine -> addRecovery(materials, machine.kg(),
                machine.recoveryOutputsKgPerInputKg()));
        installation.retiredMachinery().forEach(machine -> addRecovery(materials, machine.kg(),
                machine.recoveryOutputsKgPerInputKg()));
        return Map.copyOf(materials);
    }

    private static void addRecovery(Map<String, Double> materials, double inputKg,
                                    Map<String, Double> outputsPerInputKg) {
        if (outputsPerInputKg == null || outputsPerInputKg.isEmpty()) return;
        outputsPerInputKg.forEach((outputId, ratio) -> {
            if (outputId != null && !outputId.isBlank() && Double.isFinite(ratio) && ratio > 0.0)
                materials.merge(outputId, inputKg * ratio, Double::sum);
        });
    }
}

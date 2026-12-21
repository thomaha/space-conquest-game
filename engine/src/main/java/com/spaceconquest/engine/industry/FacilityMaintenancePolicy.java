package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.market.MarketTariffPolicy;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.technology.DevelopmentDefinition;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;

import java.util.HashMap;
import java.util.Map;

/** Applies separate structural and installed-equipment replacement rates to constructed facilities. */
public final class FacilityMaintenancePolicy {
    private FacilityMaintenancePolicy() {}

    private record MaterialBill(Map<String, Double> structureKg, Map<String, Double> equipmentKg) {
        private MaterialBill {
            structureKg = Map.copyOf(structureKg);
            equipmentKg = Map.copyOf(equipmentKg);
        }

        Map<String, Double> dailyRequirements() {
            var daily = new HashMap<>(ConstructionMaterialMaintenance.dailyStructuralReplacementRequirements(structureKg));
            ConstructionMaterialMaintenance.dailyEquipmentReplacementRequirements(equipmentKg)
                    .forEach((material, kg) -> daily.merge(material, kg, Double::sum));
            return Map.copyOf(daily);
        }
    }

    public static Map<String, Double> dailyMaterialRequirements(GameState state, IndustrialFacility facility) {
        if (facility == null || facility.tier() < 1) return Map.of();
        return installedMaterialBill(state, facility).dailyRequirements();
    }

    private static MaterialBill installedMaterialBill(GameState state, IndustrialFacility facility) {
        var elevator = state.spaceElevators().stream()
                .filter(asset -> asset.id().equals(facility.id()))
                .findFirst().orElse(null);
        if (elevator != null && !elevator.constructionMaterialSourcesKg().isEmpty())
            return new MaterialBill(elevator.constructionMaterialSourcesKg(), Map.of());
        var installation = DevelopedFactory.installation(facility);
        if (installation == null) {
            try {
                var structure = ConstructionMaterialCatalog.facility(state, facility, facility.tier());
                return new MaterialBill(structure, legacyInstalledEquipment(facility, structure));
            } catch (IllegalArgumentException missingConstructionDefinition) {
                return new MaterialBill(Map.of(), Map.of());
            }
        }
        var structure = new HashMap<>(installation.embodiedMaterialsKg());
        var equipment = new HashMap<String, Double>();
        installation.machinery().forEach(machine -> equipment.merge(machine.materialId(), machine.kg(), Double::sum));
        if (structure.isEmpty() && equipment.isEmpty()) structure.putAll(installation.installedMaterialSourcesKg());
        return new MaterialBill(structure, equipment);
    }

    private static Map<String, Double> legacyInstalledEquipment(IndustrialFacility facility,
                                                                  Map<String, Double> structure) {
        DevelopmentDefinition definition = DevelopmentKnowledge.definition(facility.applicationId());
        if (definition == null) return Map.of();
        DevelopmentDefinition.Generation generation = definition.generation(1);
        DevelopmentDefinition.SizeDefinition size = generation == null ? null : generation.size(1);
        if (size == null || size.equipment().isEmpty()) return Map.of();

        var catalog = MaterialGradePolicy.catalog();
        var equipment = new HashMap<String, Double>();
        for (var required : size.equipment()) {
            double alreadyIncludedKg = catalog.stream().filter(material -> structure.containsKey(material.id())
                            && material.equipment() != null
                            && required.type().equals(material.equipment().type())
                            && material.equipment().level() >= required.minimumLevel())
                    .mapToDouble(material -> structure.get(material.id())).sum();
            double requiredKg = required.quantityKg() * Math.max(1, facility.tier())
                    * ConstructionMaterialCatalog.installedLines(facility);
            double missingKg = Math.max(0, requiredKg - alreadyIncludedKg);
            if (missingKg <= 0) continue;
            Material replacement = catalog.stream().filter(material -> material.equipment() != null
                            && required.type().equals(material.equipment().type())
                            && material.equipment().level() >= required.minimumLevel())
                    .min(java.util.Comparator.comparingInt((Material material) -> material.equipment().level())
                            .thenComparing(Material::id)).orElse(null);
            if (replacement != null) equipment.merge(replacement.id(), missingKg, Double::sum);
        }
        return Map.copyOf(equipment);
    }

    public static double dailyMaterialCostCredits(GameState state, IndustrialFacility facility,
                                                  CommercialHub hub) {
        if (state == null || facility == null || hub == null) return 0;
        double cost = 0;
        for (var requirement : dailyMaterialRequirements(state, facility).entrySet()) {
            String materialId = pricedRequirement(requirement.getKey(), hub);
            MarketOrder order = hub.activeOrders().get(materialId);
            double listedPrice = order == null ? MarketProcessor.basePricePerKg(materialId) : order.pricePerKg();
            boolean hive = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType());
            double unitPrice = MarketTariffPolicy.quote(state, hub, facility.ownerEntityId(), listedPrice, hive)
                    .totalPricePerKg();
            cost += requirement.getValue() * unitPrice;
        }
        return cost;
    }

    private static String pricedRequirement(String requiredMaterialId, CommercialHub hub) {
        var qualifying = MaterialGradePolicy.qualifyingMaterialIds(requiredMaterialId, MaterialGradePolicy.catalog());
        return qualifying.stream().filter(id -> {
                    MarketOrder order = hub.activeOrders().get(id);
                    return order != null && order.supplyKg() > 0;
                }).findFirst()
                .orElseGet(() -> qualifying.stream().filter(hub.activeOrders()::containsKey)
                        .findFirst().orElse(requiredMaterialId));
    }
}

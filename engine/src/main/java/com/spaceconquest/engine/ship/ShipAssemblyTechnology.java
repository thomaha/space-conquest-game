package com.spaceconquest.engine.ship;

import java.util.*;

/** Hull-application production rules; placeholders resolve to the selected structural materials. */
public record ShipAssemblyTechnology(Map<String, Double> frameMaterialsPerKg, Map<String, Double> componentMaterialsPerKg,
        List<String> frameMaterialIds,
        double frameWorkPerKg, double armorWorkPerKg, double componentWorkPerKg, double installationWorkPerSlot, double minimumFrameWork,
        double armorKgPerCapacityCm, double internalVolumeM3PerCapacity, double defaultHullLengthToDiameterRatio,
        double defaultHullNoseLengthToDiameterRatio,
        double returnProtectionKgPerSquareMeter,
        String returnProtectionMaterialFamily, String returnProtectionApplicationId, double returnProtectionWorkPerKg,
        Map<String, Double> returnProtectionAttachmentMaterialsKgPerSquareMeter,
        Map<String, String> returnProtectionAttachmentApplicationIds,
        double returnProtectionWearFractionPerEntry) {
    public ShipAssemblyTechnology(Map<String, Double> frameMaterialsPerKg, Map<String, Double> componentMaterialsPerKg,
            List<String> frameMaterialIds, double frameWorkPerKg, double armorWorkPerKg, double componentWorkPerKg,
            double installationWorkPerSlot, double minimumFrameWork, double armorKgPerCapacityCm) {
        this(frameMaterialsPerKg, componentMaterialsPerKg, frameMaterialIds, frameWorkPerKg, armorWorkPerKg,
                componentWorkPerKg, installationWorkPerSlot, minimumFrameWork, armorKgPerCapacityCm,
                0, 0, 0, 0, null, null, 0, Map.of(), Map.of(), 0);
    }
    public ShipAssemblyTechnology {
        frameMaterialsPerKg = Map.copyOf(frameMaterialsPerKg); componentMaterialsPerKg = Map.copyOf(componentMaterialsPerKg);
        returnProtectionAttachmentMaterialsKgPerSquareMeter = returnProtectionAttachmentMaterialsKgPerSquareMeter == null
                ? Map.of() : Map.copyOf(returnProtectionAttachmentMaterialsKgPerSquareMeter);
        returnProtectionAttachmentApplicationIds = returnProtectionAttachmentApplicationIds == null
                ? Map.of() : Map.copyOf(returnProtectionAttachmentApplicationIds);
        frameMaterialIds = frameMaterialIds == null
                ? frameMaterialsPerKg.keySet().stream().filter(id -> !"@hull".equals(id)).sorted().toList()
                : List.copyOf(frameMaterialIds);
        for (var recipe : List.of(frameMaterialsPerKg, componentMaterialsPerKg))
            if (recipe.isEmpty() || recipe.entrySet().stream().anyMatch(entry -> entry.getKey().isBlank() || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0))
                throw new IllegalArgumentException("Invalid structural production recipe");
        if (frameMaterialIds.isEmpty() || frameMaterialIds.stream().anyMatch(String::isBlank)
                || frameMaterialIds.stream().distinct().count() != frameMaterialIds.size())
            throw new IllegalArgumentException("Invalid structural stock choices");
        if (frameMaterialsPerKg.containsKey("@hull") && frameMaterialsPerKg.size() != 1
                || !frameMaterialsPerKg.containsKey("@hull")
                && (frameMaterialIds.size() != 1 || !frameMaterialIds.getFirst().equals(frameMaterialsPerKg.keySet().iterator().next())))
            throw new IllegalArgumentException("Structural stock choices must match the frame material recipe");
        for (double value : new double[]{frameWorkPerKg, armorWorkPerKg, componentWorkPerKg, installationWorkPerSlot, minimumFrameWork, armorKgPerCapacityCm})
            if (!Double.isFinite(value) || value <= 0) throw new IllegalArgumentException("Invalid assembly work");
        if (!Double.isFinite(internalVolumeM3PerCapacity) || internalVolumeM3PerCapacity < 0
                || !Double.isFinite(defaultHullLengthToDiameterRatio) || defaultHullLengthToDiameterRatio < 0
                || !Double.isFinite(defaultHullNoseLengthToDiameterRatio) || defaultHullNoseLengthToDiameterRatio < 0
                || !Double.isFinite(returnProtectionKgPerSquareMeter) || returnProtectionKgPerSquareMeter < 0
                || (returnProtectionMaterialFamily == null) != (returnProtectionApplicationId == null)
                || returnProtectionMaterialFamily != null && (returnProtectionMaterialFamily.isBlank()
                || returnProtectionApplicationId.isBlank() || internalVolumeM3PerCapacity <= 0
                || defaultHullLengthToDiameterRatio <= 0
                || returnProtectionKgPerSquareMeter <= 0))
            throw new IllegalArgumentException("Invalid whole-vehicle return protection allowance");
        if (!Double.isFinite(returnProtectionWorkPerKg) || returnProtectionWorkPerKg < 0
                || returnProtectionMaterialFamily != null && returnProtectionWorkPerKg <= 0)
            throw new IllegalArgumentException("Invalid whole-vehicle return protection work");
        if (!Double.isFinite(returnProtectionWearFractionPerEntry) || returnProtectionWearFractionPerEntry < 0
                || returnProtectionWearFractionPerEntry > 1
                || returnProtectionMaterialFamily == null && returnProtectionWearFractionPerEntry > 0)
            throw new IllegalArgumentException("Invalid return-protection entry wear");
        if (!returnProtectionAttachmentMaterialsKgPerSquareMeter.keySet().equals(returnProtectionAttachmentApplicationIds.keySet())
                || returnProtectionAttachmentMaterialsKgPerSquareMeter.entrySet().stream().anyMatch(entry -> entry.getKey().isBlank()
                || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0)
                || returnProtectionAttachmentApplicationIds.values().stream().anyMatch(id -> id == null || id.isBlank())
                || !returnProtectionAttachmentMaterialsKgPerSquareMeter.isEmpty() && returnProtectionMaterialFamily == null)
            throw new IllegalArgumentException("Invalid return-protection attachment recipe");
    }
    public ShipProductionReceipt recipe(Map<String, Double> recipe, double mass, String hull, double work) {
        var materials = new HashMap<String, Double>(); recipe.forEach((id, kg) -> materials.merge("@hull".equals(id) ? hull : id, kg * mass, Double::sum));
        return new ShipProductionReceipt(materials, work);
    }
}

package com.spaceconquest.engine.ship;

/** Application-defined dismantling effort and condition-sensitive material recovery. */
public record ShipRetirementTechnology(double dismantlingWorkFraction, double frameRecoveryFraction,
        double armorRecoveryFraction, double componentRecoveryFraction,
        java.util.Map<String, String> recoveredMaterialIds) {
    public ShipRetirementTechnology(double work, double frame, double armor, double components) {
        this(work, frame, armor, components, java.util.Map.of());
    }
    public ShipRetirementTechnology {
        recoveredMaterialIds = recoveredMaterialIds == null ? java.util.Map.of() : java.util.Map.copyOf(recoveredMaterialIds);
        if (recoveredMaterialIds.entrySet().stream().anyMatch(e -> e.getKey().isBlank() || e.getValue().isBlank()))
            throw new IllegalArgumentException("Invalid recovered material mapping");
        if (!Double.isFinite(dismantlingWorkFraction) || dismantlingWorkFraction <= 0)
            throw new IllegalArgumentException("Invalid dismantling work");
        for (double value : new double[]{frameRecoveryFraction, armorRecoveryFraction, componentRecoveryFraction})
            if (!Double.isFinite(value) || value < 0 || value > 1) throw new IllegalArgumentException("Invalid salvage recovery");
    }

    public java.util.Map<String, Double> recoveredHardware(java.util.Map<String, Double> hardwareKg) {
        var result = new java.util.HashMap<String, Double>();
        hardwareKg.forEach((id, kg) -> result.merge(recoveredMaterialIds.getOrDefault(id, id), kg, Double::sum));
        return java.util.Map.copyOf(result);
    }

    public void validateMaterials(java.util.List<com.spaceconquest.engine.Material> materials) {
        var catalog = new java.util.HashMap<String, com.spaceconquest.engine.Material>();
        materials.forEach(material -> catalog.put(material.id(), material));
        recoveredMaterialIds.forEach((source, target) -> {
            var from = catalog.get(source); var to = catalog.get(target);
            if (from == null || to == null || !from.composition().equals(to.composition()))
                throw new IllegalArgumentException("Recovered material mapping must preserve composition: " + source);
        });
    }
}

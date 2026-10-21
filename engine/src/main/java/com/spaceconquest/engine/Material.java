package com.spaceconquest.engine;

import java.util.Map;

public record Material(
    String id,
    String name,
    String description,
    boolean foundInNature,
    Map<String, Double> composition,
    double weightPerUnit,
    double strength,
    int complexity,
    com.spaceconquest.engine.industry.EquipmentCapability equipment,
    java.util.List<com.spaceconquest.engine.industry.OreAssay> depositAssays
) {
    public Material {
        composition = Map.copyOf(composition);
        depositAssays = depositAssays == null ? java.util.List.of() : java.util.List.copyOf(depositAssays);
    }
    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity,
                    com.spaceconquest.engine.industry.EquipmentCapability equipment) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity, equipment, null);
    }
    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity, null);
    }
}

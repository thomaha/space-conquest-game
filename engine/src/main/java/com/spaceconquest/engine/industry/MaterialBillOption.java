package com.spaceconquest.engine.industry;

import java.util.Map;

/** One complete, data-defined material route for making or building a product. */
public record MaterialBillOption(String id, Map<String, Double> materialsKg,
                                 Map<String, Map<String, Double>> outputAssays) {
    public MaterialBillOption(String id, Map<String, Double> materialsKg) {
        this(id, materialsKg, Map.of());
    }
    public MaterialBillOption {
        id = id == null ? "" : id;
        materialsKg = materialsKg == null ? Map.of() : Map.copyOf(materialsKg);
        var assays = new java.util.HashMap<String, Map<String, Double>>();
        if (outputAssays != null) outputAssays.forEach((materialId, elements) -> {
            if (materialId == null || materialId.isBlank() || elements == null)
                throw new IllegalArgumentException("Invalid material bill output assay");
            new OreAssay(elements);
            assays.put(materialId, Map.copyOf(elements));
        });
        outputAssays = Map.copyOf(assays);
        if (id.isBlank() || materialsKg.isEmpty() || materialsKg.entrySet().stream().anyMatch(entry ->
                entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null
                        || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0))
            throw new IllegalArgumentException("Invalid material bill option");
    }
}

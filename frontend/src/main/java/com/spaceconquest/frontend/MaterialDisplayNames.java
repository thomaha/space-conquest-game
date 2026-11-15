package com.spaceconquest.frontend;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Resolves material IDs to their localized material catalog names. */
public final class MaterialDisplayNames {
    private MaterialDisplayNames() {}

    public static String fieldId(String materialId) {
        return "material." + materialId + ".name";
    }

    public static String name(String materialId) {
        if (materialId == null || materialId.isBlank()) return LocalizationCatalog.text("ui.material.unknown");
        return LocalizationCatalog.textOr(fieldId(materialId), LocalizationCatalog.text("ui.material.unknown"));
    }

    public static String quantitiesKg(Map<String, Double> quantities) {
        return quantities(quantities, "ui.unit.kilogram");
    }

    public static String quantitiesHours(Map<String, Double> quantities) {
        return quantities(quantities, "ui.unit.hour");
    }

    private static String quantities(Map<String, Double> quantities, String unitFieldId) {
        if (quantities == null || quantities.isEmpty()) return LocalizationCatalog.text("ui.material.none");
        String unit = LocalizationCatalog.text(unitFieldId);
        return new TreeMap<>(quantities).entrySet().stream()
                .map(entry -> LocalizationCatalog.format("ui.material.quantity", name(entry.getKey()),
                        String.format(Locale.getDefault(), "%,.2f", entry.getValue()), unit))
                .collect(Collectors.joining(LocalizationCatalog.text("ui.material.quantity_separator")));
    }
}

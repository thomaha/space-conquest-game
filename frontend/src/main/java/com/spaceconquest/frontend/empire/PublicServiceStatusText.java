package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.MunicipalMaterials;
import java.util.Locale;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Read-only status text from the settled municipal snapshot. */
final class PublicServiceStatusText {
    private PublicServiceStatusText() {}
    static String describe(String bodyName, MunicipalMaterials materials) {
        if (materials.serviceCoverage().isEmpty()) return bodyName + ": daily service supplies not yet assessed";
        return bodyName + " — daily service supplies: " + new TreeMap<>(materials.serviceCoverage()).entrySet().stream()
                .map(e -> String.format(Locale.ROOT, "%s %.0f%%", e.getKey(), 100 * e.getValue().fraction()))
                .collect(Collectors.joining(" | "));
    }
}

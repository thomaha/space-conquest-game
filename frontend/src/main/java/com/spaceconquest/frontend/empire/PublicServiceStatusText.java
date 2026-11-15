package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.MunicipalMaterials;
import com.spaceconquest.frontend.LocalizationCatalog;
import java.util.Locale;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Read-only status text from the settled municipal snapshot. */
final class PublicServiceStatusText {
    private PublicServiceStatusText() {}
    static String describe(String bodyName, MunicipalMaterials materials) {
        if (materials.serviceCoverage().isEmpty())
            return LocalizationCatalog.format("ui.economy.public_services.not_assessed", bodyName);
        String coverage = new TreeMap<>(materials.serviceCoverage()).entrySet().stream()
                .map(e -> LocalizationCatalog.format("ui.economy.public_services.coverage_item",
                        serviceName(e.getKey()),
                        String.format(Locale.getDefault(), "%.0f", 100 * e.getValue().fraction())))
                .collect(Collectors.joining(" | "));
        return LocalizationCatalog.format("ui.economy.public_services.daily_supplies", bodyName, coverage);
    }

    static String serviceName(String id) {
        if (id == null || id.isBlank()) return LocalizationCatalog.text("ui.economy.public_services.unknown_service");
        return LocalizationCatalog.textOr("service." + id + ".name",
                LocalizationCatalog.text("ui.economy.public_services.unknown_service"));
    }
}

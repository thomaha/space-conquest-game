package com.spaceconquest.frontend;

import com.spaceconquest.engine.industry.MaterialGradePolicy;

import java.util.Arrays;

/** Localizes research-history reason prose while resolving referenced materials through the catalog. */
final class ResearchHistoryDisplayText {
    private ResearchHistoryDisplayText() {}

    static String decisionReason(String source) {
        if (source == null || source.isBlank()) return LocalizationCatalog.text("ui.research_history.no_reason");
        if (source.startsWith("Performance meets an urgent need"))
            return LocalizationCatalog.text("ui.research_history.reason.performance_path");
        if (source.startsWith("Miniaturization suits general development"))
            return LocalizationCatalog.text("ui.research_history.reason.miniaturization_path");
        if (source.startsWith("Resume paused work")) return LocalizationCatalog.text("ui.research_history.reason.resume");
        if (source.startsWith("Accept improvement")) return LocalizationCatalog.text("ui.research_history.reason.accept");
        if (source.startsWith("Discard flawed prototype")) return LocalizationCatalog.text("ui.research_history.reason.discard_flaw");
        if (source.startsWith("Discard improvement")) return LocalizationCatalog.text("ui.research_history.reason.discard_capacity");
        return LocalizationCatalog.text("ui.research_history.reason.other");
    }

    static String applicationContext(String source) {
        if (source == null || source.isBlank()) return LocalizationCatalog.text("ui.research_history.reason.other");
        if (source.startsWith("Maintain continuous geological fieldwork"))
            return LocalizationCatalog.text("ui.research_history.context.survey");
        if (source.startsWith("Existing public or corporate facility"))
            return LocalizationCatalog.text("ui.research_history.context.application_discovery");
        if (source.startsWith("Local power deficit; improve"))
            return LocalizationCatalog.text("ui.research_history.context.installed_generation");
        if (source.startsWith("Local power deficit; discover"))
            return LocalizationCatalog.text("ui.research_history.context.fuel_free_generation");
        if (source.startsWith("Funded local demand"))
            return LocalizationCatalog.text("ui.research_history.context.funded_supply_goal");
        if (source.startsWith("Empty factory inputs, generation fuel or fleet magazines need:"))
            return inputMaterials(source);
        if (source.startsWith("Active war raises"))
            return LocalizationCatalog.text("ui.research_history.context.war");
        if (source.startsWith("Supports components installed"))
            return LocalizationCatalog.text("ui.research_history.context.fleet_components");
        if (source.startsWith("Usable factory or generation"))
            return LocalizationCatalog.text("ui.research_history.context.factory_development");
        if (source.startsWith("Usable combat or auxiliary"))
            return LocalizationCatalog.text("ui.research_history.context.combat_development");
        if (source.startsWith("Usable application development"))
            return LocalizationCatalog.text("ui.research_history.context.general_development");
        return LocalizationCatalog.text("ui.research_history.context.other");
    }

    private static String inputMaterials(String source) {
        int start = source.indexOf(':');
        if (start < 0) return LocalizationCatalog.text("ui.research_history.context.production_inputs");
        String names = Arrays.stream(source.substring(start + 1).replaceAll("\\.$", "").split(",\\s*"))
                .map(String::trim).map(ResearchHistoryDisplayText::materialName).filter(name -> !name.isBlank())
                .distinct().collect(java.util.stream.Collectors.joining(", "));
        return names.isBlank() ? LocalizationCatalog.text("ui.research_history.context.production_inputs")
                : LocalizationCatalog.format("ui.research_history.context.production_inputs_named", names);
    }

    private static String materialName(String token) {
        return MaterialGradePolicy.catalog().stream()
                .filter(material -> material.id().replace('_', ' ').equalsIgnoreCase(token))
                .map(material -> MaterialDisplayNames.name(material.id())).findFirst().orElse("");
    }
}

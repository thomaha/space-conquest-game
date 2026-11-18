package com.spaceconquest.frontend;

import com.spaceconquest.engine.Technology;
import com.spaceconquest.engine.technology.ResearchFeedback;

import java.util.List;
import java.util.Map;

/** Localizes structured factory-generation research status data. */
final class FactoryResearchStatusDisplay {
    private FactoryResearchStatusDisplay() {}

    static String text(ResearchFeedback.DevelopmentStatus status, List<Technology> catalog) {
        return switch (status.code()) {
            case SELECT_GENERATION -> LocalizationCatalog.text("ui.industry.factory_research.select_generation");
            case NO_EMPIRE -> "";
            case NO_GENERATION_RESEARCH -> LocalizationCatalog.text("ui.industry.factory_research.no_generation_research");
            case UNDEFINED_GENERATION -> LocalizationCatalog.text("ui.industry.factory_research.undefined_generation");
            case ALREADY_RESEARCHED -> LocalizationCatalog.text("ui.industry.factory_research.already_researched");
            case PREVIOUS_GENERATION_REQUIRED -> LocalizationCatalog.format(
                    "ui.industry.factory_research.previous_generation_required", status.relatedLevel());
            case RESEARCH_PREREQUISITES -> LocalizationCatalog.format(
                    "ui.industry.factory_research.prerequisites", join(status.prerequisiteIds().stream()
                            .map(id -> displayName(id, catalog)).toList(), "ui.industry.factory_research.join_and"));
            case NO_RESEARCH_PATH -> LocalizationCatalog.text("ui.industry.factory_research.no_research_path");
            case BASELINE_BUNDLE -> LocalizationCatalog.format("ui.industry.factory_research.baseline_bundle",
                    TechnologyDisplayNames.technology(status.prerequisiteIds().getFirst()));
            case EQUIPMENT_REQUIREMENTS -> equipmentRequirements(status.requirementOptions(), catalog);
            case PENDING_OUTCOME -> LocalizationCatalog.text("ui.industry.factory_research.pending_outcome");
            case PROJECT_EXISTS -> LocalizationCatalog.text("ui.industry.factory_research.project_exists");
            case NO_FUNDED_SCIENTISTS -> LocalizationCatalog.text("ui.industry.factory_research.no_funded_scientists");
            case SCIENTISTS_RESERVED -> LocalizationCatalog.text("ui.industry.factory_research.scientists_reserved");
            case AVAILABLE -> catalog.isEmpty() ? "" : LocalizationCatalog.format(
                    "ui.industry.factory_card.generation_research_available", status.level());
        };
    }

    private static String equipmentRequirements(List<Map<String, Integer>> options, List<Technology> catalog) {
        var alternatives = options.stream().map(option -> option.entrySet().stream()
                .sorted(java.util.Comparator.comparing(entry -> displayName(entry.getKey(), catalog)))
                .map(entry -> LocalizationCatalog.format("ui.industry.factory_research.requirement_item",
                        displayName(entry.getKey(), catalog), entry.getValue()))
                .toList()).map(items -> join(items, "ui.industry.factory_research.join_and")).toList();
        String joined = join(alternatives, "ui.industry.factory_research.join_or");
        return LocalizationCatalog.format(options.size() == 1
                ? "ui.industry.factory_research.requirements" : "ui.industry.factory_research.requirements_one_of", joined);
    }

    private static String join(List<String> values, String patternId) {
        if (values.isEmpty()) return "";
        if (values.size() == 1) return values.getFirst();
        String result = values.getFirst();
        for (int i = 1; i < values.size(); i++)
            result = LocalizationCatalog.format(patternId, result, values.get(i));
        return result;
    }

    private static String displayName(String id, List<Technology> catalog) {
        for (var technology : catalog) {
            if (technology.id().equals(id)) return TechnologyDisplayNames.technology(id, technology.name());
            for (var application : technology.applications()) if (application.id().equals(id))
                return TechnologyDisplayNames.application(id, application.name());
        }
        return TechnologyDisplayNames.application(id);
    }
}

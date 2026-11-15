package com.spaceconquest.frontend;

import com.spaceconquest.engine.Technology;
import java.util.List;

/** Localizes player-facing research availability and progress explanations. */
final class ResearchMessageDisplayText {
    private ResearchMessageDisplayText() {}

    static String translate(String message, List<Technology> technologies) {
        if (message == null || message.isBlank()) return "";
        if (message.startsWith("Requires research: ")) {
            String names = message.substring("Requires research: ".length()).replaceFirst("\\.$", "");
            String localized = java.util.Arrays.stream(names.split(",\\s*"))
                    .map(name -> researchName(name, technologies)).distinct()
                    .collect(java.util.stream.Collectors.joining(", "));
            return LocalizationCatalog.format("ui.technology.blocked.requires_research", localized);
        }
        String key = switch (message) {
            case "No empire selected." -> "blocked.no_empire";
            case "Unknown research target or incorrect target type." -> "blocked.unknown_target";
            case "Already researched." -> "blocked.already_researched";
            case "Resolve the completed outcome before further research." -> "blocked.resolve_outcome";
            case "Project exists. Update its assignment or resume it above." -> "blocked.project_exists";
            case "No funded scientists. Check controlled population, education funding and scientist staffing." -> "blocked.no_funded_scientists";
            case "All funded scientists are reserved. Reduce or pause another project above." -> "blocked.scientists_reserved";
            case "No available research path satisfies this generation's requirements." -> "blocked.no_research_path";
            case "Complete; unlock and outcome processing occurs on the next tick." -> "estimate.complete";
            case "Paused: assign scientists to resume. Earned progress is retained." -> "estimate.paused";
            case "No funded progress. Check controlled population, education funding, scientist staffing and project speed." -> "estimate.no_progress";
            case "Staffing shortage: available scientists are shared across active projects." -> "estimate.staffing_shortage";
            default -> "blocked.other";
        };
        return LocalizationCatalog.text("ui.technology." + key);
    }

    private static String researchName(String sourceName, List<Technology> technologies) {
        if (technologies != null) for (var technology : technologies) {
            if (technology.name().equals(sourceName)) return TechnologyDisplayNames.technology(technology.id(), sourceName);
            for (var application : technology.applications()) if (application.name().equals(sourceName))
                return TechnologyDisplayNames.application(application.id(), sourceName);
        }
        return LocalizationCatalog.text("ui.technology.unknown");
    }
}

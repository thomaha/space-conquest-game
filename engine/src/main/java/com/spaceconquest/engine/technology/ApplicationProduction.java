package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Technology;

import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** Resolves an empire's researched application modifiers without changing the shared catalog. */
public final class ApplicationProduction {
    private static final ResearchVarianceResult BASELINE = new ResearchVarianceResult("BASELINE", 1.0, 1.0, 0);
    private static volatile Map<String, List<ApplicationResearchLink>> researchLinksByApplication;

    private record ApplicationResearchLink(String technologyId, List<String> requiredTechnologies) {}

    private ApplicationProduction() {}

    public static boolean canOptimize(Empire empire, String applicationId, List<Technology> technologies) {
        if (empire == null || !empire.unlockedTechIds().contains(applicationId)) return false;
        return canResearch(empire, applicationId, true, technologies);
    }

    /** Catalog applications require both their own discovery and their parent/prerequisite discoveries. */
    public static boolean isAvailable(Empire empire, String applicationId) {
        if (applicationId == null) return true;
        try {
            List<ApplicationResearchLink> links = researchLinksByApplication()
                    .get(applicationId);
            if (links == null) return true;
            if (empire == null || !empire.unlockedTechIds().contains(applicationId)) return false;
            return links.stream().anyMatch(link -> empire.unlockedTechIds().contains(link.technologyId())
                    && empire.unlockedTechIds().containsAll(link.requiredTechnologies()));
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }

    private static Map<String, List<ApplicationResearchLink>> researchLinksByApplication() throws java.io.IOException {
        var cached = researchLinksByApplication;
        if (cached != null) return cached;
        synchronized (ApplicationProduction.class) {
            cached = researchLinksByApplication;
            if (cached == null) {
                Map<String, List<ApplicationResearchLink>> links = new HashMap<>();
                for (var technology : com.spaceconquest.engine.DataModelLoader.loadTechnologies()) {
                    for (var application : technology.applications()) {
                        links.computeIfAbsent(application.id(), ignored -> new ArrayList<>())
                                .add(new ApplicationResearchLink(technology.id(), application.requiredTechnologies()));
                    }
                }
                links.replaceAll((id, values) -> List.copyOf(values));
                cached = Map.copyOf(links);
                researchLinksByApplication = cached;
            }
        }
        return cached;
    }

    public static boolean canResearch(Empire empire, String targetId, boolean isApplication, List<Technology> technologies) {
        if (empire == null || targetId == null || targetId.isBlank()) return false;
        if (!isApplication) return technologies.stream().anyMatch(technology -> targetId.equals(technology.id())
                && empire.unlockedTechIds().containsAll(technology.requiredTechnologies()));
        return technologies.stream().anyMatch(technology -> empire.unlockedTechIds().contains(technology.id())
                && technology.applications().stream().anyMatch(application -> application.id().equals(targetId)
                && empire.unlockedTechIds().containsAll(application.requiredTechnologies())));
    }

    public static ResearchVarianceResult modifiers(GameState state, String empireId, String applicationId) {
        if (state == null || empireId == null || applicationId == null) return BASELINE;
        boolean researched = state.empires().stream().anyMatch(empire -> empire.id().equals(empireId)
                && empire.unlockedTechIds().contains(applicationId));
        if (!researched) return BASELINE;
        int level = Math.max(1, state.developmentKnowledge().level(state, empireId, applicationId));
        return modifiers(state, empireId, applicationId, level);
    }

    public static ResearchVarianceResult modifiers(GameState state, String empireId, String applicationId, int level) {
        return state.applicationOptimizations().stream()
                .filter(selection -> empireId.equals(selection.empireId())
                        && applicationId.equals(selection.applicationId()) && selection.generationLevel() == level)
                .map(ApplicationOptimization::result).findFirst().orElse(BASELINE);
    }

    public static ResearchVarianceResult modifiersForFacility(GameState state, com.spaceconquest.engine.industry.IndustrialFacility facility) {
        var equipment = facility.productionEquipment();
        if (equipment == null || equipment.installation() == null) return modifiersForOwner(state, facility.ownerEntityId(), facility.applicationId());
        String owner = state.corporations().stream().filter(c -> c.id().equals(facility.ownerEntityId()))
                .map(com.spaceconquest.engine.Corporation::empireId).findFirst().orElse(facility.ownerEntityId());
        return modifiers(state, owner, facility.applicationId(), equipment.installation().sophistication());
    }

    public static ResearchVarianceResult modifiersForOwner(GameState state, String ownerId, String applicationId) {
        String empireId = state.corporations().stream().filter(corporation -> corporation.id().equals(ownerId))
                .map(corporation -> corporation.empireId()).findFirst().orElse(ownerId);
        return modifiers(state, empireId, capabilityApplication(applicationId));
    }

    public static String capabilityApplication(String type) {
        var service = com.spaceconquest.engine.logistics.InfrastructureService.find(type);
        if (service != null) return service.applicationId();
        String yard = com.spaceconquest.engine.ship.ShipyardTechnology.application(type);
        return yard == null ? type : yard;
    }

    public static double constructionWorkHours(GameState state, String ownerId, String applicationId,
                                                double baseWorkHours) {
        return baseWorkHours * modifiersForOwner(state, ownerId, applicationId).costMultiplier();
    }
}

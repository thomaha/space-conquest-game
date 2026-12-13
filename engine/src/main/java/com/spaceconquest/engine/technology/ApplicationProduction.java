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

    public static boolean isAvailable(GameState state, String ownerId, ResearchOwnerType ownerType,
                                      String applicationId) {
        if (applicationId == null) return true;
        try {
            List<ApplicationResearchLink> links = researchLinksByApplication().get(applicationId);
            if (links == null) return true;
            java.util.function.Predicate<String> known = technologyId ->
                    state != null && ownerId != null && ownerType != null
                            && state.developmentKnowledge().level(state, ownerId, technologyId) > 0;
            if (!known.test(applicationId)) return false;
            return links.stream().anyMatch(link -> known.test(link.technologyId())
                    && link.requiredTechnologies().stream().allMatch(known));
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }

    public static ResearchOwnerType researchOwnerType(GameState state, String ownerId) {
        if (state == null || ownerId == null) return ResearchOwnerType.EMPIRE;
        return state.corporations().stream().anyMatch(corporation -> ownerId.equals(corporation.id())
                && corporation.isIndependentNation()) ? ResearchOwnerType.CORPORATION : ResearchOwnerType.EMPIRE;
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

    /** Checks research prerequisites against owner-scoped knowledge, including independent corporations. */
    public static boolean canResearch(GameState state, String ownerId, ResearchOwnerType ownerType,
                                      String targetId, boolean isApplication, List<Technology> technologies) {
        if (state == null || ownerType == null) return false;
        if (ownerType == ResearchOwnerType.EMPIRE) {
            var empire = state.empires().stream()
                    .filter(value -> ownerId != null && ownerId.equals(value.id())).findFirst().orElse(null);
            return canResearch(empire, targetId, isApplication, technologies);
        }
        if (state == null || ownerId == null || targetId == null || targetId.isBlank()
                || state.corporations().stream().noneMatch(corporation -> ownerId.equals(corporation.id())
                && corporation.isIndependentNation())) return false;
        java.util.function.Predicate<String> known = id -> state.developmentKnowledge().level(state, ownerId, id) > 0;
        if (!isApplication) return technologies.stream().anyMatch(technology -> targetId.equals(technology.id())
                && technology.requiredTechnologies().stream().allMatch(known));
        return technologies.stream().anyMatch(technology -> known.test(technology.id())
                && technology.applications().stream().anyMatch(application -> targetId.equals(application.id())
                && application.requiredTechnologies().stream().allMatch(known)));
    }

    public static ResearchVarianceResult modifiers(GameState state, String empireId, String applicationId) {
        return modifiers(state, empireId, applicationId, ResearchOwnerType.EMPIRE);
    }

    public static ResearchVarianceResult modifiers(GameState state, String ownerId, String applicationId,
                                                    ResearchOwnerType ownerType) {
        if (state == null || ownerId == null || applicationId == null || ownerType == null) return BASELINE;
        boolean researched = ownerType == ResearchOwnerType.EMPIRE
                ? state.empires().stream().anyMatch(empire -> empire.id().equals(ownerId)
                && empire.unlockedTechIds().contains(applicationId))
                : state.corporations().stream().anyMatch(corporation -> corporation.id().equals(ownerId)
                && corporation.isIndependentNation())
                && state.developmentKnowledge().level(state, ownerId, applicationId) > 0;
        if (!researched) return BASELINE;
        int level = Math.max(1, state.developmentKnowledge().level(state, ownerId, applicationId));
        return modifiers(state, ownerId, applicationId, level, ownerType);
    }

    public static ResearchVarianceResult modifiers(GameState state, String empireId, String applicationId, int level) {
        return modifiers(state, empireId, applicationId, level, ResearchOwnerType.EMPIRE);
    }

    private static ResearchVarianceResult modifiers(GameState state, String ownerId, String applicationId, int level,
                                                     ResearchOwnerType ownerType) {
        return state.applicationOptimizations().stream()
                .filter(selection -> selection.ownerType() == ownerType && ownerId.equals(selection.empireId())
                        && applicationId.equals(selection.applicationId()) && selection.generationLevel() == level)
                .map(ApplicationOptimization::result).findFirst().orElse(BASELINE);
    }

    public static ResearchVarianceResult modifiersForFacility(GameState state, com.spaceconquest.engine.industry.IndustrialFacility facility) {
        var equipment = facility.productionEquipment();
        if (equipment == null || equipment.installation() == null) return modifiersForOwner(state, facility.ownerEntityId(), facility.applicationId());
        var corporation = state.corporations().stream()
                .filter(value -> value.id().equals(facility.ownerEntityId())).findFirst().orElse(null);
        if (corporation != null && corporation.isIndependentNation())
            return modifiers(state, corporation.id(), facility.applicationId(),
                    equipment.installation().sophistication(), ResearchOwnerType.CORPORATION);
        String empireId = corporation == null ? facility.ownerEntityId() : corporation.empireId();
        return modifiers(state, empireId, facility.applicationId(), equipment.installation().sophistication(),
                ResearchOwnerType.EMPIRE);
    }

    public static ResearchVarianceResult modifiersForOwner(GameState state, String ownerId, String applicationId) {
        var corporation = state.corporations().stream().filter(value -> value.id().equals(ownerId)).findFirst().orElse(null);
        if (corporation != null && corporation.isIndependentNation())
            return modifiers(state, ownerId, capabilityApplication(applicationId), ResearchOwnerType.CORPORATION);
        String empireId = corporation == null ? ownerId : corporation.empireId();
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

package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import java.util.List;

/** Shared generation eligibility for commands, funded research allocation and completion. */
public final class DevelopmentResearch {
    private DevelopmentResearch() {}
    public static boolean eligible(GameState state, Empire empire, ResearchProject project, List<Technology> catalog) {
        if (!ApplicationProduction.canResearch(empire, project.targetTechOrAppId(), project.isApplication(), catalog)) return false;
        var definition = DevelopmentKnowledge.definition(project.targetTechOrAppId());
        var target = project.generation();
        if (definition == null) return target == null;
        if (target == null) return false;
        var generation = definition.generation(target.level());
        int known = state.developmentKnowledge().level(state, empire.id(), project.targetTechOrAppId());
        return generation != null && state.developmentKnowledge().meets(state, empire.id(), generation.researchRequirements())
                && (target.refinement() ? project.isApplication() && known == target.level() : known == target.level() - 1);
    }
}

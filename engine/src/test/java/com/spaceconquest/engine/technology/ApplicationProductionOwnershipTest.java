package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.FactoryInstallation;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.ProductionEquipment;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApplicationProductionOwnershipTest {
    @Test
    void independentCorporationRecipeBonusDoesNotBorrowSameIdEmpireResearch() {
        String sharedId = "shared-owner-id";
        var empire = new Empire(sharedId, "Empire", "human", "Individualist", 1000,
                0, List.of(), List.of(), Map.of(), List.of("support_technology"), List.of());
        var corporation = new Corporation(sharedId, "Independent", null, "home", "METALLURGY",
                1000, List.of(), List.of(), List.of(), List.of("home-system"));
        var recipe = new IndustryRecipeCatalog.Recipe("test", List.of(),
                Map.of("support_technology", 0.5), Map.of(), Map.of("steel", 1.0),
                1, 1, 0, false);
        var state = GameState.builder().empires(List.of(empire)).corporations(List.of(corporation))
                .developmentKnowledge(DevelopmentKnowledge.empty()).build();

        assertEquals(1.0, recipe.technologyMultiplier(state, sharedId), 1e-9);
        var corporateKnowledge = DevelopmentKnowledge.empty().learn(sharedId, "support_technology", 1);
        var researchedState = state.toBuilder().developmentKnowledge(corporateKnowledge).build();
        assertEquals(1.5, recipe.technologyMultiplier(researchedState, sharedId), 1e-9);
    }

    @Test
    void installedIndependentCorporationFactoryUsesItsOwnApplicationImprovement() {
        String sharedId = "shared-owner-id";
        var empire = new Empire(sharedId, "Empire", "human", "Individualist", 1000,
                0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var corporation = new Corporation(sharedId, "Independent", null, "home", "METALLURGY",
                1000, List.of(), List.of(), List.of(), List.of("home-system"));
        var empireResult = new ResearchVarianceResult("INCREMENTAL_GAIN", 1.2, 1, 0);
        var corporationResult = new ResearchVarianceResult("CRITICAL_BREAKTHROUGH", 1.8, 1, 0);
        var empireOptimization = optimization(sharedId, empireResult, ResearchOwnerType.EMPIRE);
        var corporationOptimization = optimization(sharedId, corporationResult, ResearchOwnerType.CORPORATION);
        var installation = new FactoryInstallation(1, 1, List.of(), List.of());
        var equipment = new ProductionEquipment("equipment", "forming", 10, 1,
                "technician", 0, 1, 1, installation);
        var facility = new IndustrialFacility("factory", "home", "steelmaking", sharedId,
                IndustrialFacility.PRIVATE_CORPORATE, 1, 1, "technician", false, 0, equipment);
        var state = GameState.builder().empires(List.of(empire)).corporations(List.of(corporation))
                .applicationOptimizations(List.of(empireOptimization, corporationOptimization)).build();

        var actual = ApplicationProduction.modifiersForFacility(state, facility);

        assertEquals(1.8, actual.effectMultiplier(), 1e-9);
    }

    private static ApplicationOptimization optimization(String ownerId, ResearchVarianceResult result,
                                                        ResearchOwnerType ownerType) {
        return new ApplicationOptimization(ownerId, "steelmaking", "RESEARCH", result, null,
                1, 1, ownerType);
    }
}

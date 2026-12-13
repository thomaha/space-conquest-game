package com.spaceconquest.engine.market;

import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.ProductionWork;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorporateInvestmentEligibilityTest {
    @Test
    void populationInitiatedProductionIsNeverAnAutomaticFacilityInvestmentCandidate() {
        var recipes = IndustryRecipeCatalog.all();

        assertTrue(recipes.stream().anyMatch(recipe -> {
            var work = ProductionWork.definition(recipe.applicationId());
            return work != null && work.populationInitiated();
        }));
        assertFalse(recipes.stream().filter(CorporateInvestmentProcessor::infrastructureInvestmentCandidate)
                .anyMatch(recipe -> ProductionWork.definition(recipe.applicationId()) != null
                        && ProductionWork.definition(recipe.applicationId()).populationInitiated()));
    }
}

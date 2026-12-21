package com.spaceconquest.engine.scenario;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SocietalEconomicOwnershipPolicyTest {
    private final SocietalEconomicOwnershipPolicy policy = SocietalEconomicOwnershipPolicy.load();

    @Test
    void societyProfilesSetDistinctPublicOwnershipAndServiceShares() {
        var individualist = policy.forSociety("Individualist");
        var collectivist = policy.forSociety("Collectivist");
        var corporate = policy.forSociety("Corporate Oligarchy");

        assertEquals(0.25, individualist.publicIndustryFacilityShare());
        assertEquals(0.70, collectivist.publicIndustryFacilityShare());
        assertEquals(0.10, corporate.publicIndustryFacilityShare());
        assertEquals(0.40, individualist.publicServiceDeliveryShare());
        assertEquals(0.70, collectivist.publicServiceDeliveryShare());
        assertEquals(0.60, policy.householdServiceRequirementShare("Individualist"));
        assertEquals(0.30, policy.householdServiceRequirementShare("Collectivist"), 1e-9);
        assertEquals(0.35, individualist.publicEducationFundingShare());
        assertEquals(0.30, individualist.publicHealthFundingShare());
        assertEquals(0.10, individualist.publicWelfareFundingShare());
        assertTrue(collectivist.publicEducationFundingShare() > individualist.publicEducationFundingShare());
        assertTrue(collectivist.publicHealthFundingShare() > individualist.publicHealthFundingShare());
        assertTrue(collectivist.publicWelfareFundingShare() > individualist.publicWelfareFundingShare());
        assertNotEquals(individualist.publicServiceDeliveryShare(), corporate.publicServiceDeliveryShare());
    }

    @Test
    void applicationOwnershipIsStableAndApproximatesConfiguredFacilityShare() {
        int publicApplications = 0;
        for (int index = 0; index < 10_000; index++)
            if (policy.isPublicIndustry("Individualist", "application_" + index)) publicApplications++;

        assertTrue(publicApplications > 2_300 && publicApplications < 2_700, "count=" + publicApplications);
        assertTrue(policy.isPublicIndustry("Hive Mind", "any_application"));
        assertFalse(policy.isPublicIndustry("Corporate Oligarchy", "household_sewage_containment"));
    }
}

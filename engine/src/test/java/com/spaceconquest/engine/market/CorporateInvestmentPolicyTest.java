package com.spaceconquest.engine.market;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorporateInvestmentPolicyTest {
    @Test
    void infrastructureGateUsesConfiguredShortcomingThresholdInclusively() {
        var policy = CorporateInvestmentPolicy.current();
        double threshold = policy.infrastructureShortcomingThreshold();

        assertFalse(policy.qualifiesForInfrastructure(threshold - 1e-6));
        assertTrue(policy.qualifiesForInfrastructure(threshold));
        assertTrue(policy.qualifiesForInfrastructure(threshold + 1e-6));
    }
}

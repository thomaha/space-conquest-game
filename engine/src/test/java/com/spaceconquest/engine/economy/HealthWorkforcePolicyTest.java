package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HealthWorkforcePolicyTest {
    @Test
    void medicalWorkerProfessionRepresentsTheHealthcareWorkforce() {
        var policy = HealthWorkforcePolicy.load();
        assertEquals("medical_worker", policy.professionId());
        assertEquals(0.0085, policy.requiredWorkersPerResident(), 0.0000001);
        double coverage = policy.coverage(85, 10_000);
        assertEquals(1.0, coverage, 0.000001);
    }

    @Test
    void absentAndUnrelatedWorkersDoNotSatisfyHealthcareNeed() {
        var policy = HealthWorkforcePolicy.load();
        assertEquals(0.0, policy.coverage(0, 20_000), 0.000001);
        assertEquals(0.5, policy.coverage(85, 20_000), 0.000001);
    }
}

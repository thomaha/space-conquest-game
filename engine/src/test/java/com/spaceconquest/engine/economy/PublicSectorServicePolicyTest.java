package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class PublicSectorServicePolicyTest {
    @Test
    void publicSectorsHaveDataDefinedBasicSkilledAndProfessionalSupport() {
        var policy = PublicSectorServicePolicy.load();
        var health = policy.dailyCategoryUnits("health", 100);
        var law = policy.dailyCategoryUnits("law", 100);

        assertEquals(5.0, health.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(5.0, law.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertNotEquals(health.get("skilled"), law.get("skilled"));
        assertNotEquals(health.get("professional"), law.get("professional"));
        assertEquals(ServiceCategoryPolicy.load().requirementCredits(health),
                policy.dailyCostCredits("health", 100), 1e-9);
    }
}

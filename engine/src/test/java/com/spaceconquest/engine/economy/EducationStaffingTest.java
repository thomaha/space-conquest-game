package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EducationStaffingTest {
    @Test
    void publicPositionsUseEducationAllocationOnce() {
        long population = 1_000_000;
        var configured = SystemEconomy.createDefault("sol", "owner", population)
                .withSocietalFundingShares(0.35, 0.30, 0.10, population);
        var processed = new SystemEconomyProcessor().processSystemEconomy(configured, population, false);

        var positions = EducationStaffing.fundedPositions(processed);

        assertEquals(Math.round(population * WorkforceSkillPolicy.teacherTargetPerResident() * 0.35),
                positions.teachers());
        assertEquals(Math.round(population * WorkforceSkillPolicy.scientistTargetPerResident() * 0.35),
                positions.scientists());
    }
}

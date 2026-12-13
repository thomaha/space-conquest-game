package com.spaceconquest.engine;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

class StellarAgePolicyTest {
    private final StellarAgePolicy policy = StellarAgePolicy.load();

    @Test
    void mainSequenceAgeLimitDependsOnStellarMass() {
        StarProperty mainSequence = new StarProperty("G (Main Sequence)", "yellow",
                0.8, 1.04, 1.0, 1.0, 0.0);
        StarProperty massiveStar = new StarProperty("B (Main Sequence)", "blue",
                2.1, 16.0, 1.0, 1.0, 0.0);

        double solarMassAge = policy.sampleAgeBillionsOfYears(mainSequence, 1.0, new Random(17));
        double massiveStarAge = policy.sampleAgeBillionsOfYears(massiveStar, 10.0, new Random(17));

        assertTrue(solarMassAge > 0 && solarMassAge < 10.0);
        assertTrue(massiveStarAge > 0 && massiveStarAge < 0.032);
    }

    @Test
    void nonMainSequenceSystemsRemainBoundedByUniverseAge() {
        StarProperty remnant = new StarProperty("White Dwarf", "white",
                0.1, 1.4, 1.0, 1.0, 0.0);

        double age = policy.sampleAgeBillionsOfYears(remnant, 0.6, new Random(91));

        assertTrue(age > 0 && age < 13.8);
    }
}

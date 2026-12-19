package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.ServiceDeliveryRecord;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceSettlementCoverageTest {
    @Test
    void reportsUnsettledActiveBodiesWithoutCountingUnrelatedAccounts() {
        var accounts = List.of(ServiceDeliveryRecord.empty("earth").settle(0, 0, 0,
                0, 0, 0, 0, 0, 1), ServiceDeliveryRecord.empty("unrelated"));

        var coverage = ServiceSettlementCoverage.from(Set.of("earth", "mars"), accounts);

        assertEquals(1, coverage.settledBodies());
        assertEquals(2, coverage.activeBodies());
        assertFalse(coverage.complete());
    }

    @Test
    void emptyActiveSetIsComplete() {
        assertTrue(ServiceSettlementCoverage.from(Set.of(), List.of()).complete());
    }
}

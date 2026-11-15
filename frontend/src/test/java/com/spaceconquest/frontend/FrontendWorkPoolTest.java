package com.spaceconquest.frontend;

import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrontendWorkPoolTest {
    @Test
    void previewTasksUseDedicatedFrontendWorkers() throws Exception {
        String worker = FrontendWorkPool.supplyAsync(() -> Thread.currentThread().getName())
                .get(5, TimeUnit.SECONDS);

        assertTrue(worker.startsWith("space-conquest-frontend-"));
    }

    @Test
    void workerCountLeavesCapacityForTheUiAndSimulation() {
        assertEquals(1, FrontendWorkPool.parallelismFor(1));
        assertEquals(1, FrontendWorkPool.parallelismFor(2));
        assertEquals(2, FrontendWorkPool.parallelismFor(4));
        assertEquals(3, FrontendWorkPool.parallelismFor(16));
    }

    @Test
    void configuredParallelismIsBoundedAndInvalidValuesUseTheDefault() {
        assertEquals(2, FrontendWorkPool.parallelismFor(8, "2"));
        assertEquals(4, FrontendWorkPool.parallelismFor(4, "12"));
        assertEquals(FrontendWorkPool.parallelismFor(8), FrontendWorkPool.parallelismFor(8, "invalid"));
    }
}

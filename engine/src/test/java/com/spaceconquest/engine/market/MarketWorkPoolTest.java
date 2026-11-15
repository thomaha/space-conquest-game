package com.spaceconquest.engine.market;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketWorkPoolTest {
    @Test
    void calculationsRunOnNamedDaemonWorkers() {
        String threadName = MarketWorkPool.invoke(() -> Thread.currentThread().getName());

        assertTrue(threadName.startsWith("space-conquest-market-"));
        assertTrue(MarketWorkPool.invoke(() -> Thread.currentThread().isDaemon()));
    }

    @Test
    void poolLeavesAtLeastOneProcessorForOtherWork() {
        assertTrue(MarketWorkPool.parallelismFor(8) <= 7);
        assertTrue(MarketWorkPool.parallelismFor(1) == 1);
    }

    @Test
    void configuredParallelismIsBoundedAndInvalidValuesUseTheDefault() {
        assertTrue(MarketWorkPool.parallelismFor(8, "3") == 3);
        assertTrue(MarketWorkPool.parallelismFor(4, "12") == 4);
        assertTrue(MarketWorkPool.parallelismFor(8, "invalid") == MarketWorkPool.parallelismFor(8));
    }
}

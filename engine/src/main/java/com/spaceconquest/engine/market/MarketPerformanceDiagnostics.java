package com.spaceconquest.engine.market;

import java.util.concurrent.ConcurrentHashMap;

/** Opt-in rolling timing summaries for expensive market phases. */
public final class MarketPerformanceDiagnostics {
    private static final boolean ENABLED = Boolean.getBoolean("spaceconquest.profile.market");
    private static final int WINDOW_SIZE = Math.max(1,
            Integer.getInteger("spaceconquest.profile.market.samples", 100));
    private static final System.Logger LOGGER = System.getLogger(MarketPerformanceDiagnostics.class.getName());
    private static final ConcurrentHashMap<String, Window> WINDOWS = new ConcurrentHashMap<>();

    private MarketPerformanceDiagnostics() {}

    public static long start() {
        return ENABLED ? System.nanoTime() : 0;
    }

    public static void finish(String phase, int units, long startedAtNanos) {
        if (!ENABLED) return;
        long elapsed = Math.max(0, System.nanoTime() - startedAtNanos);
        Window window = WINDOWS.computeIfAbsent(phase, ignored -> new Window());
        window.record(phase, units, elapsed);
    }

    private static final class Window {
        private int count;
        private long totalUnits;
        private long totalNanos;
        private long maximumNanos;

        private synchronized void record(String phase, int units, long elapsedNanos) {
            count++;
            totalUnits += units;
            totalNanos += elapsedNanos;
            maximumNanos = Math.max(maximumNanos, elapsedNanos);
            if (count < WINDOW_SIZE) return;
            LOGGER.log(System.Logger.Level.INFO,
                    "market.profile phase={0} samples={1} averageUnits={2} averageMs={3} maxMs={4}",
                    phase, count, totalUnits / count, totalNanos / (count * 1_000_000.0),
                    maximumNanos / 1_000_000.0);
            count = 0;
            totalUnits = 0;
            totalNanos = 0;
            maximumNanos = 0;
        }

    }
}

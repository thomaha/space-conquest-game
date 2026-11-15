package com.spaceconquest.engine;

/** Opt-in wall-clock summaries for major daily simulation phases. */
public final class EngineTickPerformanceDiagnostics {
    private static final boolean ENABLED = Boolean.getBoolean("spaceconquest.profile.tick");
    private static final System.Logger LOGGER = System.getLogger(EngineTickPerformanceDiagnostics.class.getName());

    private EngineTickPerformanceDiagnostics() {}

    public static long start() {
        return ENABLED ? System.nanoTime() : 0L;
    }

    public static void finish(long turn, String phase, int workItems, long startNanos) {
        if (!ENABLED) return;
        double elapsedMs = Math.max(0L, System.nanoTime() - startNanos) / 1_000_000.0;
        LOGGER.log(System.Logger.Level.INFO, "tick.profile turn={0} phase={1} workItems={2} elapsedMs={3}",
                turn, phase, workItems, elapsedMs);
    }
}

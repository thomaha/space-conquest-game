package com.spaceconquest.engine.market;

import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Dedicated workers for independent, read-only market calculations. */
public final class MarketWorkPool {
    private static final String PARALLELISM_PROPERTY = "spaceconquest.market.parallelism";
    private static final int AVAILABLE_PROCESSORS = Runtime.getRuntime().availableProcessors();
    private static final int PARALLELISM = parallelismFor(AVAILABLE_PROCESSORS,
            System.getProperty(PARALLELISM_PROPERTY));
    private static final AtomicInteger THREAD_IDS = new AtomicInteger();
    private static final ForkJoinPool EXECUTOR = new ForkJoinPool(PARALLELISM, MarketWorkPool::newWorker,
            null, true);

    private MarketWorkPool() {}

    public static <T> T invoke(Supplier<T> task) {
        if (ForkJoinTask.getPool() == EXECUTOR) return task.get();
        return CompletableFuture.supplyAsync(task, EXECUTOR).join();
    }

    static int parallelismFor(int availableProcessors) {
        return Math.max(1, Math.min(4, availableProcessors - 1));
    }

    static int parallelismFor(int availableProcessors, String configured) {
        int fallback = parallelismFor(availableProcessors);
        if (configured == null || configured.isBlank()) return fallback;
        try {
            return Math.max(1, Math.min(Math.max(1, availableProcessors), Integer.parseInt(configured)));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static ForkJoinWorkerThread newWorker(ForkJoinPool pool) {
        ForkJoinWorkerThread worker = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
        worker.setName("space-conquest-market-" + THREAD_IDS.incrementAndGet());
        worker.setDaemon(true);
        return worker;
    }
}

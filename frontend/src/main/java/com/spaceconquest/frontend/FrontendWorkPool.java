package com.spaceconquest.frontend;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Dedicated workers for read-only frontend previews and diagnostics. */
public final class FrontendWorkPool {
    private static final String PARALLELISM_PROPERTY = "spaceconquest.frontend.parallelism";
    private static final int AVAILABLE_PROCESSORS = Runtime.getRuntime().availableProcessors();
    private static final int PARALLELISM = parallelismFor(AVAILABLE_PROCESSORS,
            System.getProperty(PARALLELISM_PROPERTY));
    private static final AtomicInteger THREAD_IDS = new AtomicInteger();
    private static final ForkJoinPool EXECUTOR = new ForkJoinPool(PARALLELISM, FrontendWorkPool::newWorker,
            null, true);

    private FrontendWorkPool() {}

    public static Executor executor() {
        return EXECUTOR;
    }

    public static <T> CompletableFuture<T> supplyAsync(Supplier<T> task) {
        return CompletableFuture.supplyAsync(task, EXECUTOR);
    }

    public static <T> CompletableFuture<T> supplyAsync(Supplier<T> task, Executor executor) {
        return CompletableFuture.supplyAsync(task, executor);
    }

    static int parallelismFor(int availableProcessors) {
        return Math.max(1, Math.min(3, availableProcessors - 2));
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
        worker.setName("space-conquest-frontend-" + THREAD_IDS.incrementAndGet());
        worker.setDaemon(true);
        return worker;
    }
}

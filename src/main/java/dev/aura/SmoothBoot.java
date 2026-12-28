package dev.aura;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Conservative Smooth Boot-style tuning for resource-loading workers only.
 * The original priority is restored when the feature is disabled.
 */
public final class SmoothBoot {
    private static long nextScanNanos;
    private static final Map<Thread, Integer> ORIGINAL_PRIORITIES = new WeakHashMap<>();

    private SmoothBoot() {}

    public static void tick() {
        if (AuraClient.config == null) return;
        if (!AuraClient.config.smoothBoot) {
            restorePriorities();
            nextScanNanos = 0L;
            return;
        }
        long now = System.nanoTime();
        if (now < nextScanNanos) return;
        nextScanNanos = now + 2_000_000_000L;

        try {
            for (Thread thread : Thread.getAllStackTraces().keySet()) {
                if (thread == null || !thread.isAlive() || thread == Thread.currentThread()) continue;
                String name = thread.getName();
                boolean backgroundWorker = name.startsWith("Worker-Main")
                        || name.startsWith("Worker-ResourceReload")
                        || name.startsWith("ForkJoinPool.commonPool-worker");
                if (backgroundWorker && thread.getPriority() > Thread.NORM_PRIORITY - 1) {
                    ORIGINAL_PRIORITIES.putIfAbsent(thread, thread.getPriority());
                    try {
                        thread.setPriority(Thread.NORM_PRIORITY - 1);
                    } catch (SecurityException ignored) {
                        ORIGINAL_PRIORITIES.remove(thread);
                    }
                }
            }
        } catch (SecurityException ignored) {
            // Thread enumeration is optional; the client must keep running.
        }
    }

    private static void restorePriorities() {
        for (Map.Entry<Thread, Integer> entry : ORIGINAL_PRIORITIES.entrySet()) {
            Thread thread = entry.getKey();
            if (thread == null || !thread.isAlive()) continue;
            try {
                thread.setPriority(entry.getValue());
            } catch (SecurityException ignored) {
                // Permission may have changed since the priority was lowered.
            }
        }
        ORIGINAL_PRIORITIES.clear();
    }
}

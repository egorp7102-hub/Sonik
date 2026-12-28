package dev.aura;

import java.util.Map;
import java.util.WeakHashMap;

/** Conservative background resource-worker priority tuning for the legacy client. */
public final class SmoothBoot {
    private static long nextScanNanos;
    private static final Map<Thread, Integer> ORIGINAL_PRIORITIES = new WeakHashMap<Thread, Integer>();

    private SmoothBoot() {}

    public static void tick() {
        if (AuraClient.config == null) return;
        if (!AuraClient.config.smoothBoot) {
            restore();
            nextScanNanos = 0L;
            return;
        }
        long now = System.nanoTime();
        if (now < nextScanNanos) return;
        nextScanNanos = now + 2000000000L;
        try {
            for (Thread thread : Thread.getAllStackTraces().keySet()) {
                if (thread == null || !thread.isAlive() || thread == Thread.currentThread()) continue;
                String name = thread.getName();
                boolean worker = name.startsWith("Worker-Main")
                        || name.startsWith("Worker-ResourceReload")
                        || name.startsWith("ForkJoinPool.commonPool-worker");
                if (worker && thread.getPriority() > Thread.NORM_PRIORITY - 1) {
                    ORIGINAL_PRIORITIES.put(thread, Integer.valueOf(thread.getPriority()));
                    try {
                        thread.setPriority(Thread.NORM_PRIORITY - 1);
                    } catch (SecurityException ignored) {
                        ORIGINAL_PRIORITIES.remove(thread);
                    }
                }
            }
        } catch (SecurityException ignored) {
        }
    }

    private static void restore() {
        for (Map.Entry<Thread, Integer> entry : ORIGINAL_PRIORITIES.entrySet()) {
            Thread thread = entry.getKey();
            if (thread == null || !thread.isAlive()) continue;
            try {
                thread.setPriority(entry.getValue().intValue());
            } catch (SecurityException ignored) {
            }
        }
        ORIGINAL_PRIORITIES.clear();
    }
}

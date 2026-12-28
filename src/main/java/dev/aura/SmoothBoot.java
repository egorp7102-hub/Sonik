package dev.aura;

/**
 * Small client-side startup smoothness helper.
 *
 * It leaves the render, client, network and server threads untouched. Only
 * known background resource workers are lowered slightly so they do not
 * compete as aggressively with the render thread during resource loading.
 */
public final class SmoothBoot {
    private static long nextScanNanos;

    private SmoothBoot() {}

    public static void tick() {
        if (AuraClient.config == null || !AuraClient.config.smoothBoot) return;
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
                    try {
                        thread.setPriority(Thread.NORM_PRIORITY - 1);
                    } catch (SecurityException ignored) {
                        // Some runtimes restrict thread-priority changes.
                    }
                }
            }
        } catch (SecurityException ignored) {
            // Thread enumeration is optional; the client must keep running.
        }
    }
}

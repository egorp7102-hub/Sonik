package dev.aura;

/** Keeps background resource workers from competing with the render thread. */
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
                boolean worker = name.startsWith("Worker-Main")
                        || name.startsWith("Worker-ResourceReload")
                        || name.startsWith("ForkJoinPool.commonPool-worker");
                if (worker && thread.getPriority() > Thread.NORM_PRIORITY - 1) {
                    try { thread.setPriority(Thread.NORM_PRIORITY - 1); }
                    catch (SecurityException ignored) {}
                }
            }
        } catch (SecurityException ignored) {}
    }
}

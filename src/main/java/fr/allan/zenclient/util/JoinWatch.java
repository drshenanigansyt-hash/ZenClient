package fr.allan.zenclient.util;

import com.mojang.logging.LogUtils;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import org.slf4j.Logger;

public final class JoinWatch {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long SLOW_NS = 40000000L;
    private static long started;
    private static long lastGcMs;
    private static long lastGcCount;
    private static final long[] STARTS = new long[8];
    private static final String[] NAMES = new String[8];

    private JoinWatch() {
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    public static void screen(String what, String screen) {
        long t = now();
        if (started == 0L || t - started > 20000L) {
            started = t;
        }

        LOGGER.info("[ZenClient] Join: +{} ms {} {}", new Object[]{t - started, what, screen});
    }

    public static void begin(String step) {
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i] == null || NAMES[i].equals(step)) {
                NAMES[i] = step;
                STARTS[i] = System.nanoTime();
                return;
            }
        }
    }

    public static void end(String step) {
        for (int i = 0; i < NAMES.length; i++) {
            if (step.equals(NAMES[i])) {
                long took = System.nanoTime() - STARTS[i];
                NAMES[i] = null;
                if (took >= 40000000L) {
                    long t = now();
                    LOGGER.info(
                        "[ZenClient] Join: {} took {} ms on the main thread (+{} ms into the join)",
                        new Object[]{step, took / 1000000L, started == 0L ? 0L : t - started}
                    );
                }

                return;
            }
        }
    }

    private static long[] gc() {
        long ms = 0L;
        long count = 0L;

        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            ms += Math.max(0L, bean.getCollectionTime());
            count += Math.max(0L, bean.getCollectionCount());
        }

        return new long[]{ms, count};
    }

    public static void frame() {
        long[] g = gc();
        lastGcMs = g[0];
        lastGcCount = g[1];
    }

    public static void stall(String where, long gapMs) {
        long[] g = gc();
        long ms = g[0] - lastGcMs;
        long count = g[1] - lastGcCount;
        lastGcMs = g[0];
        lastGcCount = g[1];
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) / 1048576L;
        long max = rt.maxMemory() / 1048576L;
        LOGGER.info(
            "[ZenClient] Stall: a {} ms frame {} ({} garbage collections took {} ms of it; heap {} / {} MB)", new Object[]{gapMs, where, count, ms, used, max}
        );
    }
}

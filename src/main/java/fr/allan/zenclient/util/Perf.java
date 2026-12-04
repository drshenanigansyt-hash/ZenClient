package fr.allan.zenclient.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Cheap per-module timing for the Optimizer's lag check: only measures while a check is running. */
public final class Perf {
    public static volatile boolean on;
    private static final Map<String, long[]> TIMES = new HashMap<>();
    private static long startNanos;
    private static int frames;

    private Perf() {
    }

    public static long start() {
        return on ? System.nanoTime() : 0L;
    }

    public static void stop(String what, long started) {
        if (on && started != 0L) {
            TIMES.computeIfAbsent(what, k -> new long[1])[0] += System.nanoTime() - started;
        }
    }

    public static void frame() {
        if (on) {
            frames++;
        }
    }

    public static void begin() {
        TIMES.clear();
        frames = 0;
        startNanos = System.nanoTime();
        on = true;
    }

    public record Entry(String name, double msPerSecond) {
    }

    /** Ends the check: each entry is the time it took per second of play (1000 = it used the whole second). */
    public static List<Entry> end() {
        on = false;
        double seconds = Math.max(0.001, (System.nanoTime() - startNanos) / 1.0E9);
        List<Entry> out = new ArrayList<>();
        for (Map.Entry<String, long[]> e : TIMES.entrySet()) {
            out.add(new Entry(e.getKey(), e.getValue()[0] / 1.0E6 / seconds));
        }
        out.sort((Entry a, Entry b) -> Double.compare(b.msPerSecond(), a.msPerSecond()));
        return out;
    }

    public static double fps() {
        double seconds = Math.max(0.001, (System.nanoTime() - startNanos) / 1.0E9);
        return frames / seconds;
    }
}

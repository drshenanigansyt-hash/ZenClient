package fr.allan.zenclient.module.scan;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

public final class SusSignals {
    public static final int KELP_GENERATED_MAX = 23;
    public static final int TICKED_AGE = 3;
    public static final int SPAWNER_START_DELAY = 20;

    private SusSignals() {
    }

    public static boolean kelpGrown(int age) {
        return age > 23;
    }

    public static boolean plantTicked(int age) {
        return age >= 3;
    }

    public static boolean spawnerActivated(int delay) {
        return delay != 20 && delay != 0;
    }

    public static List<SusSignals.Area> areas(int[] xs, int[] zs, double[] scores, int gap, int minChunks) {
        int n = xs.length;
        int[] parent = new int[n];
        Map<Long, Integer> index = new HashMap<>();

        for (int i = 0; i < n; i++) {
            parent[i] = i;
            index.put(pack(xs[i], zs[i]), i);
        }

        for (int i = 0; i < n; i++) {
            for (int dx = -gap; dx <= gap; dx++) {
                for (int dz = -gap; dz <= gap; dz++) {
                    Integer j = index.get(pack(xs[i] + dx, zs[i] + dz));
                    if (j != null) {
                        int a = find(parent, i);
                        int b = find(parent, j);
                        if (a != b) {
                            parent[a] = b;
                        }
                    }
                }
            }
        }

        Map<Integer, SusSignals.Area> groups = new HashMap<>();

        for (int i = 0; i < n; i++) {
            groups.computeIfAbsent(find(parent, i), k -> new SusSignals.Area()).add(xs[i], zs[i], scores[i]);
        }

        List<SusSignals.Area> out = new ArrayList<>();

        for (SusSignals.Area a : groups.values()) {
            if (a.chunks >= minChunks) {
                out.add(a);
            }
        }

        out.sort((ax, bx) -> ax.chunks != bx.chunks ? Integer.compare(bx.chunks, ax.chunks) : Double.compare(bx.score, ax.score));
        return out;
    }

    private static long pack(int x, int z) {
        return (long)x << 32 | z & 4294967295L;
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }

        return i;
    }

    public static final class Area {
        public int minX = Integer.MAX_VALUE;
        public int minZ = Integer.MAX_VALUE;
        public int maxX = Integer.MIN_VALUE;
        public int maxZ = Integer.MIN_VALUE;
        public int chunks;
        public double score;

        void add(int x, int z, double s) {
            this.minX = Math.min(this.minX, x);
            this.minZ = Math.min(this.minZ, z);
            this.maxX = Math.max(this.maxX, x);
            this.maxZ = Math.max(this.maxZ, z);
            this.chunks++;
            this.score += s;
        }

        public double centerX() {
            return (this.minX + this.maxX + 1) * 8.0;
        }

        public double centerZ() {
            return (this.minZ + this.maxZ + 1) * 8.0;
        }

        public int width() {
            return this.maxX - this.minX + 1;
        }

        public int depth() {
            return this.maxZ - this.minZ + 1;
        }
    }

    public enum Signal {
        GROWN_KELP("grown kelp", "grown kelp", 2.5, 25.0, true),
        TICKED_PLANTS("ticked plant", "ticked plants", 2.0, 14.0, true),
        ACTIVATED_SPAWNER("activated spawner", "activated spawners", 10.0, 20.0, false),
        ROTATED_DEEPSLATE("rotated deepslate", "rotated deepslate", 5.0, 20.0, false),
        PLACED_LEAVES("placed leaves", "placed leaves", 1.0, 10.0, false),
        HONEY_NEST("bee nest with honey", "bee nests with honey", 5.0, 15.0, true),
        PICKED_BERRIES("picked berry bush", "picked berry bushes", 2.0, 14.0, true),
        SAPLINGS("planted sapling", "planted saplings", 2.5, 15.0, false),
        LOOTED_END_SHIP("looted End ship", "looted End ships", 10.0, 10.0, false),
        LISTED_BLOCKS("listed block", "listed blocks", 5.0, 25.0, false),
        NETHER_ROOF("block on the Nether roof", "blocks on the Nether roof", 2.0, 20.0, false),
        CUT_KELP("kelp farm (cut flat)", "kelp farms (cut flat)", 15.0, 15.0, false),
        LONG_VINES("long vine column", "long vine columns", 8.0, 24.0, true),
        STACKED_BAMBOO("bamboo stacked over 16", "bamboo stalks stacked over 16", 8.0, 24.0, false);

        public final String one;
        public final String many;
        public final double weight;
        public final double cap;
        public final boolean growth;

        Signal(String one, String many, double weight, double cap, boolean growth) {
            this.one = one;
            this.many = many;
            this.weight = weight;
            this.cap = cap;
            this.growth = growth;
        }
    }

    public static final class Tally {
        private final int[] counts = new int[SusSignals.Signal.values().length];
        public EnumSet<SusSignals.Signal> ignored = EnumSet.noneOf(SusSignals.Signal.class);

        public void add(SusSignals.Signal s) {
            this.counts[s.ordinal()]++;
        }

        public void add(SusSignals.Signal s, int n) {
            this.counts[s.ordinal()] += Math.max(0, n);
        }

        public int count(SusSignals.Signal s) {
            return this.counts[s.ordinal()];
        }

        private double part(SusSignals.Signal s, int n) {
            return this.ignored.contains(s) ? 0.0 : Math.min(n * s.weight, s.cap);
        }

        public void set(SusSignals.Signal s, int n) {
            this.counts[s.ordinal()] = Math.max(0, n);
        }

        public double score() {
            double total = 0.0;

            for (SusSignals.Signal s : SusSignals.Signal.values()) {
                total += this.part(s, this.counts[s.ordinal()]);
            }

            return total;
        }

        public double scoreOf(SusSignals.Signal s) {
            return this.part(s, this.counts[s.ordinal()]);
        }

        public double growthScore() {
            double total = 0.0;

            for (SusSignals.Signal s : SusSignals.Signal.values()) {
                if (s.growth) {
                    total += this.part(s, this.counts[s.ordinal()]);
                }
            }

            return total;
        }

        public String reasons(int max, UnaryOperator<String> translate) {
            List<SusSignals.Signal> present = new ArrayList<>();

            for (SusSignals.Signal s : SusSignals.Signal.values()) {
                if (this.counts[s.ordinal()] > 0 && !this.ignored.contains(s)) {
                    present.add(s);
                }
            }

            present.sort((a, b) -> Double.compare(this.part(b, this.counts[b.ordinal()]), this.part(a, this.counts[a.ordinal()])));
            StringBuilder sb = new StringBuilder();

            for (int i = 0; i < present.size() && i < max; i++) {
                SusSignals.Signal s = present.get(i);
                int n = this.counts[s.ordinal()];
                if (sb.length() > 0) {
                    sb.append(", ");
                }

                sb.append(n).append(' ').append(translate.apply(n == 1 ? s.one : s.many));
            }

            return sb.toString();
        }
    }
}

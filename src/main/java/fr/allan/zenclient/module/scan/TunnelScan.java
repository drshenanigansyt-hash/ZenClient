package fr.allan.zenclient.module.scan;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class TunnelScan {
    private TunnelScan() {
    }

    public static long pack(int x, int y, int z) {
        return (x & 67108863L) << 38 | (z & 67108863L) << 12 | y & 4095;
    }

    public static int cell(WorldView w, int x, int y, int z, int tall, TunnelScan.Stats stats) {
        if (stats != null) {
            stats.positions++;
        }

        if (!w.solid(x, y - 1, z)) {
            return -1;
        }

        if (stats != null) {
            stats.floors++;
        }

        for (int i = 0; i < tall; i++) {
            if (!w.passable(x, y + i, z)) {
                return -1;
            }
        }

        if (stats != null) {
            stats.columns++;
        }

        if (!w.solid(x, y + tall, z)) {
            return -1;
        }

        if (stats != null) {
            stats.capped++;
        }

        boolean wallsOnX = walls(w, x, y, z, 1, 0, tall);
        boolean wallsOnZ = walls(w, x, y, z, 0, 1, tall);
        if (wallsOnX == wallsOnZ) {
            return -1;
        }

        if (stats != null) {
            stats.cells++;
        }

        return wallsOnX ? 1 : 0;
    }

    private static boolean walls(WorldView w, int x, int y, int z, int dx, int dz, int tall) {
        for (int i = 0; i < tall; i++) {
            if (!w.solid(x + dx, y + i, z + dz) || !w.solid(x - dx, y + i, z - dz)) {
                return false;
            }
        }

        return true;
    }

    public static List<TunnelScan.Run> runs(Map<Long, int[]> cells, int minLength) {
        List<TunnelScan.Run> runs = new ArrayList<>();

        for (int[] cell : cells.values()) {
            int x = cell[0];
            int y = cell[1];
            int z = cell[2];
            int axis = cell[3];
            int dx = axis == 0 ? 1 : 0;
            int dz = axis == 0 ? 0 : 1;
            int[] before = cells.get(pack(x - dx, y, z - dz));
            if (before == null || before[3] != axis) {
                int length = 1;

                while (true) {
                    int[] next = cells.get(pack(x + dx * length, y, z + dz * length));
                    if (next == null || next[3] != axis) {
                        if (length >= minLength) {
                            runs.add(new TunnelScan.Run(x, y, z, length, axis));
                        }
                        break;
                    }

                    length++;
                }
            }
        }

        return runs;
    }

    public record Run(int x, int y, int z, int length, int axis) {
    }

    public static final class Stats {
        public int positions;
        public int floors;
        public int columns;
        public int capped;
        public int cells;
    }
}

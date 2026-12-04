package fr.allan.zenclient.module.scan;

public final class HoleScan {
    private static final int[][] SIDES = new int[][]{{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    private HoleScan() {
    }

    private static boolean face(WorldView w, int x, int y, int z, boolean weak) {
        return w.resistant(x, y, z) || weak && w.solid(x, y, z);
    }

    private static HoleScan.Kind kind(boolean allResistant, boolean allBedrock) {
        return allBedrock ? HoleScan.Kind.BEDROCK : (allResistant ? HoleScan.Kind.OBSIDIAN : HoleScan.Kind.WEAK);
    }

    public static HoleScan.Hole check(WorldView w, int x, int y, int z, boolean doubles, boolean weak, HoleScan.Stats stats) {
        if (stats != null) {
            stats.positions++;
        }

        if (!face(w, x, y - 1, z, weak)) {
            return null;
        }

        if (stats != null) {
            stats.floors++;
        }

        if (w.passable(x, y, z) && w.passable(x, y + 1, z)) {
            if (stats != null) {
                stats.standing++;
            }

            boolean allResistant = w.resistant(x, y - 1, z);
            boolean allBedrock = w.bedrock(x, y - 1, z);
            int walls = 0;
            int openX = 0;
            int openZ = 0;

            for (int[] d : SIDES) {
                int sx = x + d[0];
                int sz = z + d[1];
                if (face(w, sx, y, sz, weak)) {
                    walls++;
                    allResistant &= w.resistant(sx, y, sz);
                    allBedrock &= w.bedrock(sx, y, sz);
                } else {
                    openX = d[0];
                    openZ = d[1];
                }
            }

            if (walls == 3 && stats != null) {
                stats.nearly++;
            }

            if (walls == 4) {
                if (stats != null) {
                    stats.enclosed++;
                }

                return new HoleScan.Hole(x, y, z, x + 1, z + 1, kind(allResistant, allBedrock), false);
            } else if (doubles && walls == 3 && (openX == 1 || openZ == 1)) {
                int ox = x + openX;
                int oz = z + openZ;
                if (w.passable(ox, y, oz) && w.passable(ox, y + 1, oz) && face(w, ox, y - 1, oz, weak)) {
                    allResistant &= w.resistant(ox, y - 1, oz);
                    allBedrock &= w.bedrock(ox, y - 1, oz);

                    for (int[] d : SIDES) {
                        if (d[0] != -openX || d[1] != -openZ) {
                            if (!face(w, ox + d[0], y, oz + d[1], weak)) {
                                return null;
                            }

                            allResistant &= w.resistant(ox + d[0], y, oz + d[1]);
                            allBedrock &= w.bedrock(ox + d[0], y, oz + d[1]);
                        }
                    }

                    if (stats != null) {
                        stats.enclosed++;
                    }

                    return new HoleScan.Hole(
                        Math.min(x, ox), y, Math.min(z, oz), Math.max(x, ox) + 1, Math.max(z, oz) + 1, kind(allResistant, allBedrock), true
                    );
                } else {
                    return null;
                }
            } else {
                return null;
            }
        } else {
            return null;
        }
    }

    public record Hole(int minX, int y, int minZ, int maxX, int maxZ, HoleScan.Kind kind, boolean isDouble) {
    }

    public enum Kind {
        BEDROCK,
        OBSIDIAN,
        WEAK;
    }

    public static final class Stats {
        public int positions;
        public int floors;
        public int standing;
        public int nearly;
        public int enclosed;
    }
}

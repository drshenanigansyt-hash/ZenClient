package fr.allan.zenclient.module.scan;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Finds player-made routes (ice roads, nether highways, torch lines, paths, rails, bridges) with no game state: it only
 * reads blocks through a BlockGetter. Step 1, {@link #scanChunk}, turns a chunk into "cells" (positions that look like part
 * of a route). Step 2, {@link #segments}, joins the cells of many chunks into straight segments along the 4 axes/diagonals.
 */
public final class TrailScan {
    public enum Kind {
        ICE_ROAD, HIGHWAY, TORCH_LINE, PATH, RAILS, BRIDGE
    }

    private static final int ICE = 1, TORCH = 2, PATHB = 3, RAIL = 4, BRIDGEB = 5, VILLAGE = 6, MINE = 7;
    private static final Map<Block, Integer> CODE = new IdentityHashMap<>();

    static {
        put(ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE);
        put(TORCH, Blocks.TORCH, Blocks.WALL_TORCH, Blocks.SOUL_TORCH, Blocks.SOUL_WALL_TORCH, Blocks.LANTERN, Blocks.SOUL_LANTERN);
        put(PATHB, Blocks.DIRT_PATH);
        put(RAIL, Blocks.RAIL, Blocks.POWERED_RAIL, Blocks.DETECTOR_RAIL, Blocks.ACTIVATOR_RAIL);
        put(BRIDGEB, Blocks.COBBLESTONE, Blocks.OBSIDIAN, Blocks.STONE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.COBBLED_DEEPSLATE, Blocks.BLACKSTONE);
        put(VILLAGE, Blocks.BELL, Blocks.COMPOSTER, Blocks.LECTERN, Blocks.HAY_BLOCK, Blocks.CARTOGRAPHY_TABLE,
            Blocks.FLETCHING_TABLE, Blocks.SMITHING_TABLE, Blocks.GRINDSTONE, Blocks.LOOM);
        put(MINE, Blocks.OAK_FENCE, Blocks.COBWEB);
    }

    /** True for a block that {@link #scanChunk} looks at (cheap palette test for a whole section). */
    public static boolean interesting(BlockState state) {
        return CODE.containsKey(state.getBlock());
    }

    private static void put(int code, Block... blocks) {
        for (Block b : blocks) {
            CODE.put(b, code);
        }
    }

    /** Candidate positions found in some chunks (packed BlockPos longs). */
    public static final class Cells {
        public final LongOpenHashSet ice = new LongOpenHashSet();
        /** nether highway cells whose corridor runs along X / along Z */
        public final LongOpenHashSet hwX = new LongOpenHashSet();
        public final LongOpenHashSet hwZ = new LongOpenHashSet();
        public final LongOpenHashSet torch = new LongOpenHashSet();
        public final LongOpenHashSet path = new LongOpenHashSet();
        public final LongOpenHashSet rail = new LongOpenHashSet();
        public final LongOpenHashSet bridge = new LongOpenHashSet();
        public final LongOpenHashSet village = new LongOpenHashSet();
        public final LongOpenHashSet mine = new LongOpenHashSet();

        public void addAll(Cells o) {
            this.ice.addAll(o.ice);
            this.hwX.addAll(o.hwX);
            this.hwZ.addAll(o.hwZ);
            this.torch.addAll(o.torch);
            this.path.addAll(o.path);
            this.rail.addAll(o.rail);
            this.bridge.addAll(o.bridge);
            this.village.addAll(o.village);
            this.mine.addAll(o.mine);
        }

        public int size() {
            return this.ice.size() + this.hwX.size() + this.hwZ.size() + this.torch.size() + this.path.size() + this.rail.size()
                + this.bridge.size() + this.village.size() + this.mine.size();
        }
    }

    /** A straight route. (x1,y1,z1) is the end with the smaller x (or z for a north-south route), (x2,y2,z2) the other one. */
    public record Segment(Kind kind, double x1, double y1, double z1, double x2, double y2, double z2, int dirX, int dirZ, int width, int length) {
    }

    // ---------- step 1: cells of one chunk ----------

    /**
     * @param sectionFilter given the first Y of a 16-block layer, says whether it can hold anything interesting (cheap
     *                      palette test in the game; always true in tests)
     * @param highway       also look for nether-highway cells (only meaningful in the nether)
     */
    public static void scanChunk(BlockGetter level, int cx, int cz, int minY, int maxY, boolean highway, IntPredicate sectionFilter, Cells out) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int sy = Math.floorDiv(minY, 16) * 16; sy <= maxY; sy += 16) {
            if (!sectionFilter.test(sy)) {
                continue;
            }
            for (int y = Math.max(sy, minY); y < sy + 16 && y <= maxY; y++) {
                for (int z = cz << 4; z < (cz << 4) + 16; z++) {
                    for (int x = cx << 4; x < (cx << 4) + 16; x++) {
                        BlockState s = level.getBlockState(p.set(x, y, z));
                        if (s.isAir()) {
                            if (highway) {
                                highwayCell(level, p, x, y, z, out);
                            }
                            continue;
                        }
                        Integer code = CODE.get(s.getBlock());
                        if (code == null) {
                            continue;
                        }
                        switch (code) {
                            case ICE -> {
                                if (open(level, p, x, y + 1, z)) {
                                    out.ice.add(BlockPos.asLong(x, y, z));
                                }
                            }
                            case TORCH -> out.torch.add(BlockPos.asLong(x, y, z));
                            case PATHB -> {
                                if (open(level, p, x, y + 1, z)) {
                                    out.path.add(BlockPos.asLong(x, y, z));
                                }
                            }
                            case RAIL -> out.rail.add(BlockPos.asLong(x, y, z));
                            case BRIDGEB -> {
                                if (open(level, p, x, y + 1, z) && open(level, p, x, y + 2, z) && !level.getBlockState(p.set(x, y - 1, z)).blocksMotion()
                                    && !level.getBlockState(p.set(x, y - 2, z)).blocksMotion()) {
                                    out.bridge.add(BlockPos.asLong(x, y, z));
                                }
                            }
                            case VILLAGE -> out.village.add(BlockPos.asLong(x, y, z));
                            case MINE -> out.mine.add(BlockPos.asLong(x, y, z));
                            default -> {
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean open(BlockGetter level, BlockPos.MutableBlockPos p, int x, int y, int z) {
        return !level.getBlockState(p.set(x, y, z)).blocksMotion();
    }

    private static boolean floorOk(BlockGetter level, BlockPos.MutableBlockPos p, int x, int y, int z) {
        return level.getBlockState(p.set(x, y - 1, z)).blocksMotion() && isFree(level, p, x, y, z) && isFree(level, p, x, y + 1, z);
    }

    private static boolean isFree(BlockGetter level, BlockPos.MutableBlockPos p, int x, int y, int z) {
        BlockState s = level.getBlockState(p.set(x, y, z));
        return s.isAir() || !s.blocksMotion() && s.getFluidState().isEmpty();
    }

    /** A standing spot (air above a solid floor) in a 2-4 wide, 2-4 tall corridor with solid walls and ceiling. */
    private static void highwayCell(BlockGetter level, BlockPos.MutableBlockPos p, int x, int y, int z, Cells out) {
        if (!level.getBlockState(p.set(x, y - 1, z)).blocksMotion() || !isFree(level, p, x, y + 1, z)) {
            return;
        }
        int h = 0;
        for (int dy = 2; dy <= 4; dy++) {
            if (level.getBlockState(p.set(x, y + dy, z)).blocksMotion()) {
                h = dy;
                break;
            }
            if (!isFree(level, p, x, y + dy, z)) {
                return;
            }
        }
        if (h == 0) {
            return;
        }
        // corridor along X means the width is measured along Z, and the other way round
        int wz = width(level, p, x, y, z, 0, 1);
        if (wz >= 2 && wz <= 4) {
            out.hwX.add(BlockPos.asLong(x, y, z));
        }
        int wx = width(level, p, x, y, z, 1, 0);
        if (wx >= 2 && wx <= 4) {
            out.hwZ.add(BlockPos.asLong(x, y, z));
        }
    }

    /** Width of the floor-and-headroom strip through (x,y,z) along (dx,dz); 0 when a side is not walled (-1 style open edge). */
    private static int width(BlockGetter level, BlockPos.MutableBlockPos p, int x, int y, int z, int dx, int dz) {
        int w = 1;
        for (int sign = -1; sign <= 1; sign += 2) {
            int k = 1;
            while (k <= 5 && floorOk(level, p, x + sign * k * dx, y, z + sign * k * dz)) {
                k++;
            }
            if (k > 5 || !level.getBlockState(p.set(x + sign * k * dx, y, z + sign * k * dz)).blocksMotion()) {
                return 0;
            }
            w += k - 1;
        }
        return w;
    }

    // ---------- step 2: segments ----------

    private static final int[][] DIRS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private static final class Seg {
        Kind kind;
        int dir;
        int t0, t1, l0, l1, y0, y1;
        boolean fixedWidth;
    }

    /** @param kinds the kinds wanted; @param minLen shortest segment (blocks) to report */
    public static List<Segment> segments(Cells c, EnumSet<Kind> kinds, int minLen) {
        List<Seg> all = new ArrayList<>();
        int floor = Math.max(4, Math.min(8, minLen));
        if (kinds.contains(Kind.ICE_ROAD)) {
            runs(c.ice, Kind.ICE_ROAD, true, floor, all, -1);
        }
        if (kinds.contains(Kind.PATH)) {
            runs(c.path, Kind.PATH, true, floor, all, -1);
        }
        if (kinds.contains(Kind.RAILS)) {
            runs(c.rail, Kind.RAILS, true, floor, all, -1);
        }
        if (kinds.contains(Kind.BRIDGE)) {
            runs(c.bridge, Kind.BRIDGE, false, floor, all, -1);
        }
        if (kinds.contains(Kind.HIGHWAY)) {
            LongOpenHashSet any = new LongOpenHashSet(c.hwX);
            any.addAll(c.hwZ);
            for (int d = 0; d < 4; d++) {
                runs(d == 0 ? c.hwX : d == 1 ? c.hwZ : any, Kind.HIGHWAY, false, floor, all, d);
            }
        }
        List<Seg> merged = new ArrayList<>();
        for (Kind k : Kind.values()) {
            if (k != Kind.TORCH_LINE) {
                merge(all, k, merged);
            }
        }
        if (kinds.contains(Kind.TORCH_LINE)) {
            torchLines(c.torch, merged);
        }

        List<Segment> out = new ArrayList<>();
        for (Seg s : merged) {
            Segment seg = toSegment(s);
            int maxW = switch (s.kind) {
                case ICE_ROAD, PATH, BRIDGE -> 4;
                case HIGHWAY -> 5;
                case RAILS -> 3;
                case TORCH_LINE -> 3;
            };
            if (seg.width() > maxW || seg.length() < minLen) {
                continue;
            }
            if (s.kind == Kind.PATH && near(c.village, seg, 40, 1)) {
                continue;
            }
            if (s.kind == Kind.RAILS && near(c.mine, seg, 5, 2)) {
                continue;
            }
            out.add(seg);
        }
        return out;
    }

    private static boolean near(LongOpenHashSet marks, Segment s, int inflate, int needed) {
        double minX = Math.min(s.x1(), s.x2()) - inflate, maxX = Math.max(s.x1(), s.x2()) + inflate;
        double minZ = Math.min(s.z1(), s.z2()) - inflate, maxZ = Math.max(s.z1(), s.z2()) + inflate;
        double minY = Math.min(s.y1(), s.y2()) - inflate, maxY = Math.max(s.y1(), s.y2()) + inflate;
        int n = 0;
        for (long l : marks) {
            int x = BlockPos.getX(l), y = BlockPos.getY(l), z = BlockPos.getZ(l);
            if (x >= minX && x <= maxX && z >= minZ && z <= maxZ && y >= minY && y <= maxY && ++n >= needed) {
                return true;
            }
        }
        return false;
    }

    private static boolean has(LongOpenHashSet set, int x, int y, int z) {
        return set.contains(BlockPos.asLong(x, y, z));
    }

    /** Walk every maximal run of cells along dirs[d] (or all 4 when d is -1). */
    private static void runs(LongOpenHashSet set, Kind kind, boolean stepY, int floor, List<Seg> out, int onlyDir) {
        if (set.isEmpty()) {
            return;
        }
        for (int d = 0; d < 4; d++) {
            if (onlyDir >= 0 && d != onlyDir) {
                continue;
            }
            int dx = DIRS[d][0], dz = DIRS[d][1];
            for (long l : set) {
                int x = BlockPos.getX(l), y = BlockPos.getY(l), z = BlockPos.getZ(l);
                if (has(set, x - dx, y, z - dz) || stepY && (has(set, x - dx, y + 1, z - dz) || has(set, x - dx, y - 1, z - dz))) {
                    continue;
                }
                int sx = x, sy = y, sz = z;
                int n = 1;
                while (n < 4096) {
                    if (has(set, x + dx, y, z + dz)) {
                        x += dx;
                        z += dz;
                    } else if (stepY && has(set, x + dx, y + 1, z + dz)) {
                        x += dx;
                        z += dz;
                        y++;
                    } else if (stepY && has(set, x + dx, y - 1, z + dz)) {
                        x += dx;
                        z += dz;
                        y--;
                    } else {
                        break;
                    }
                    n++;
                }
                if (n >= floor && out.size() < 30000) {
                    out.add(make(kind, d, sx, sy, sz, x, y, z));
                }
            }
        }
    }

    private static int tOf(int d, int x, int z) {
        return d == 1 ? z : x;
    }

    private static int lOf(int d, int x, int z) {
        return switch (d) {
            case 0 -> z;
            case 1 -> x;
            case 2 -> z - x;
            default -> x + z;
        };
    }

    private static Seg make(Kind kind, int d, int x1, int y1, int z1, int x2, int y2, int z2) {
        Seg s = new Seg();
        s.kind = kind;
        s.dir = d;
        s.t0 = tOf(d, x1, z1);
        s.t1 = tOf(d, x2, z2);
        s.l0 = s.l1 = lOf(d, x1, z1);
        s.y0 = y1;
        s.y1 = y2;
        return s;
    }

    /** Joins runs of one kind that lie side by side (lanes of a wide road) or continue each other with a small gap. */
    private static void merge(List<Seg> all, Kind kind, List<Seg> out) {
        List<Seg> mine = new ArrayList<>();
        for (Seg s : all) {
            if (s.kind == kind) {
                mine.add(s);
            }
        }
        boolean changed = true;
        while (changed && mine.size() > 1) {
            changed = false;
            for (int i = 0; i < mine.size() && !changed; i++) {
                for (int j = i + 1; j < mine.size(); j++) {
                    Seg a = mine.get(i), b = mine.get(j);
                    if (a.dir != b.dir || b.l0 > a.l1 + 1 || a.l0 > b.l1 + 1 || b.t0 > a.t1 + 3 || a.t0 > b.t1 + 3) {
                        continue;
                    }
                    if (b.t0 < a.t0) {
                        a.t0 = b.t0;
                        a.y0 = b.y0;
                    }
                    if (b.t1 > a.t1) {
                        a.t1 = b.t1;
                        a.y1 = b.y1;
                    }
                    a.l0 = Math.min(a.l0, b.l0);
                    a.l1 = Math.max(a.l1, b.l1);
                    mine.remove(j);
                    changed = true;
                    break;
                }
            }
        }
        out.addAll(mine);
    }

    /** Torches / lanterns at a regular spacing (2..12) along a line, at least 4 of them. */
    private static void torchLines(LongOpenHashSet torches, List<Seg> out) {
        if (torches.size() < 4) {
            return;
        }
        List<Seg> found = new ArrayList<>();
        for (int d = 0; d < 4; d++) {
            int dx = DIRS[d][0], dz = DIRS[d][1];
            for (long l : torches) {
                int x = BlockPos.getX(l), y = BlockPos.getY(l), z = BlockPos.getZ(l);
                int bestN = 0, bestS = 0;
                for (int sp = 2; sp <= 12; sp++) {
                    if (has(torches, x - dx * sp, y, z - dz * sp)) {
                        continue;
                    }
                    int n = 1;
                    while (n < 512 && has(torches, x + dx * sp * n, y, z + dz * sp * n)) {
                        n++;
                    }
                    if (n > bestN) {
                        bestN = n;
                        bestS = sp;
                    }
                }
                if (bestN >= 4 && found.size() < 5000) {
                    int ex = x + dx * bestS * (bestN - 1), ez = z + dz * bestS * (bestN - 1);
                    found.add(make(Kind.TORCH_LINE, d, x, y, z, ex, y, ez));
                }
            }
        }
        // identical lines found twice (different spacing) join through the normal merge, with a wider gap than runs have
        merge(found, Kind.TORCH_LINE, out);
    }

    private static Segment toSegment(Seg s) {
        double lc = (s.l0 + s.l1) / 2.0;
        double[] a = pos(s.dir, s.t0, lc);
        double[] b = pos(s.dir, s.t1, lc);
        int width = s.l1 - s.l0 + 1;
        int dx = DIRS[s.dir][0], dz = DIRS[s.dir][1];
        double len = Math.round(Math.hypot(b[0] - a[0], b[1] - a[1]) + (dx != 0 && dz != 0 ? 1.4 : 1.0));
        return new Segment(s.kind, a[0] + 0.5, s.y0, a[1] + 0.5, b[0] + 0.5, s.y1, b[1] + 0.5, dx, dz, width, (int)len);
    }

    /** (x, z) from the along-coordinate and the lateral coordinate. */
    private static double[] pos(int d, int t, double l) {
        return switch (d) {
            case 0 -> new double[]{t, l};
            case 1 -> new double[]{l, t};
            case 2 -> new double[]{t, l + t};
            default -> new double[]{t, l - t};
        };
    }

    /** "N", "NE", ... for a horizontal vector (north is -Z, east is +X). */
    public static String compass(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        String[] names = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int i = (int)Math.round(((angle % 360.0) + 360.0) % 360.0 / 45.0) % 8;
        return names[i];
    }
}

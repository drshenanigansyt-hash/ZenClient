package fr.allan.zenclient.module.scan;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class SusScanner {
    private static final int GROWER = 1;
    private static final int ROTATED = 2;
    private static final int FREE_LEAVES = 4;
    private static final int SCULK = 8;
    private static final int TRIAL = 16;
    private static final int ANY_LEAVES = 32;
    private static final int PERSISTENT_LEAVES = 64;
    private static final int PRESENCE = 128;
    private static final int MANSION = 256;
    private static final int LISTED = 512;
    private static final int VINE = 1024;
    private static final int BAMBOO = 2048;
    /** Kelp tips sharing one height under the surface: a piston or hand cut. */
    public static final int CUT_KELP_MIN = 10;
    /** Vines grow down only near players, and trees hang them 4 blocks at most. */
    public static final int VINE_MIN = 30;
    /** Bamboo grows (and bone meal pushes it) to 16 at most: taller means stacked by hand. */
    public static final int BAMBOO_MAX_NATURAL = 16;
    private static final int NETHER_ROOF_Y = 128;
    private static final int MIN_LEAVES = 3;
    private static final int MIN_SAPLINGS = 3;
    private static final double END_ISLAND = 500.0;
    private static final Map<BlockState, Integer> FLAGS = new IdentityHashMap<>();

    private SusScanner() {
    }

    private static synchronized int flags(BlockState state) {
        Integer cached = FLAGS.get(state);
        if (cached != null) {
            return cached;
        }

        Block b = state.getBlock();
        int k = 0;
        if (b == Blocks.KELP || b == Blocks.SUGAR_CANE || b == Blocks.CACTUS) {
            k |= 1;
        }

        if (rotatedDeepslate(state)) {
            k |= 2;
        }

        if (b instanceof LeavesBlock) {
            k |= 32;
            if (persistent(state)) {
                k |= 64;
                if (freeLeaves(state)) {
                    k |= 4;
                }
            }
        }

        if (b == Blocks.BEE_NEST || b == Blocks.BEEHIVE || b == Blocks.SWEET_BERRY_BUSH || sapling(b)) {
            k |= 128;
        }

        String p = BuiltInRegistries.BLOCK.getKey(b).getPath();
        if (p.startsWith("sculk") || p.equals("reinforced_deepslate")) {
            k |= 8;
        }

        if (p.contains("tuff_brick")
            || p.equals("chiseled_tuff")
            || p.startsWith("polished_tuff")
            || p.startsWith("waxed_") && p.contains("copper")
            || p.contains("copper_bulb")
            || p.equals("trial_spawner")
            || p.equals("vault")) {
            k |= 16;
        }

        if (b == Blocks.DARK_OAK_PLANKS) {
            k |= 256;
        }

        if (b == Blocks.VINE) {
            k |= VINE;
        }

        if (b == Blocks.BAMBOO) {
            k |= BAMBOO;
        }

        FLAGS.put(state, k);
        return k;
    }

    static boolean rotatedDeepslate(BlockState s) {
        return (s.is(Blocks.DEEPSLATE) || s.is(Blocks.INFESTED_DEEPSLATE))
            && s.hasProperty(BlockStateProperties.AXIS)
            && s.getValue(BlockStateProperties.AXIS) != Axis.Y;
    }

    static boolean persistent(BlockState s) {
        return s.getBlock() instanceof LeavesBlock && s.hasProperty(BlockStateProperties.PERSISTENT) && s.getValue(BlockStateProperties.PERSISTENT);
    }

    static boolean freeLeaves(BlockState s) {
        return persistent(s) && s.hasProperty(BlockStateProperties.DISTANCE) && s.getValue(BlockStateProperties.DISTANCE) >= 7;
    }

    static boolean sapling(Block b) {
        return b == Blocks.OAK_SAPLING
            || b == Blocks.SPRUCE_SAPLING
            || b == Blocks.BIRCH_SAPLING
            || b == Blocks.JUNGLE_SAPLING
            || b == Blocks.ACACIA_SAPLING
            || b == Blocks.DARK_OAK_SAPLING
            || b == Blocks.CHERRY_SAPLING
            || b == Blocks.PALE_OAK_SAPLING;
    }

    public static SusScanner.Result scan(
        LevelChunk chunk,
        String dimension,
        boolean growth,
        boolean placed,
        boolean leaves,
        boolean surface,
        List<? extends Entity> entities,
        Set<Block> listed,
        Provider registries,
        SusScanner.SpawnerJudge judge
    ) {
        return scan(chunk, dimension, growth, placed, leaves, surface, false, entities, listed, registries, judge);
    }

    public static SusScanner.Result scan(
        LevelChunk chunk,
        String dimension,
        boolean growth,
        boolean placed,
        boolean leaves,
        boolean surface,
        boolean farms,
        List<? extends Entity> entities,
        Set<Block> listed,
        Provider registries,
        SusScanner.SpawnerJudge judge
    ) {
        // block Y ranges (section bottoms) holding kelp, vines and bamboo, for the farm column pass
        int[] kelpY = {Integer.MAX_VALUE, Integer.MIN_VALUE};
        int[] vineY = {Integer.MAX_VALUE, Integer.MIN_VALUE};
        int[] bambooY = {Integer.MAX_VALUE, Integer.MIN_VALUE};
        SusScanner.Result r = new SusScanner.Result();
        SusSignals.Tally t = r.tally;
        boolean nether = dimension.equals("minecraft:the_nether");

        for (BlockEntity be : chunk.getBlockEntities().values()) {
            if (be instanceof SpawnerBlockEntity spawner) {
                r.spawners++;
                if (judge != null) {
                    int delay;
                    try {
                        delay = spawner.getUpdateTag(registries).getShortOr("Delay", (short)20);
                    } catch (RuntimeException e) {
                        continue;
                    }

                    BlockPos p = be.getBlockPos();
                    Boolean verdict = judge.activated(p, delay);
                    if (verdict == null) {
                        r.spawnersUndecided++;
                    } else if (verdict) {
                        r.spawnersActivated++;
                        t.add(SusSignals.Signal.ACTIVATED_SPAWNER);
                        r.include(p.getX(), p.getY(), p.getZ());
                    }
                }
            }
        }

        if (entities != null && dimension.equals("minecraft:the_end")) {
            for (Entity e : entities) {
                if (e.getType() == EntityType.ITEM_FRAME && e instanceof ItemFrame frame && (Math.abs(e.getX()) > 500.0 || Math.abs(e.getZ()) > 500.0)) {
                    r.endFrames++;
                    if (frame.getItem().isEmpty()) {
                        r.endFramesEmpty++;
                        if (surface && r.endFramesEmpty == 1) {
                            t.add(SusSignals.Signal.LOOTED_END_SHIP);
                            r.include(e.getX(), e.getY(), e.getZ());
                        }
                    }
                }
            }
        }

        LevelChunkSection[] sections = chunk.getSections();
        MutableBlockPos m = new MutableBlockPos();
        int bx = chunk.getPos().getMinBlockX();
        int bz = chunk.getPos().getMinBlockZ();
        SusScanner.Bounds leafBox = new SusScanner.Bounds();
        SusScanner.Bounds saplingBox = new SusScanner.Bounds();

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (!section.hasOnlyAir()) {
                int by = chunk.getSectionYFromSectionIndex(i) << 4;
                if (nether && by >= 128) {
                    if (placed) {
                        for (int y = 0; y < 16; y++) {
                            for (int z = 0; z < 16; z++) {
                                for (int x = 0; x < 16; x++) {
                                    BlockState s = section.getBlockState(x, y, z);
                                    if (!s.isAir() && !s.is(Blocks.BROWN_MUSHROOM) && !s.is(Blocks.RED_MUSHROOM)) {
                                        t.add(SusSignals.Signal.NETHER_ROOF);
                                        r.include(bx + x, by + y, bz + z);
                                    }
                                }
                            }
                        }
                    }
                } else {
                    int[] mask = new int[1];
                    boolean global = section.maybeHas(state -> {
                        mask[0] |= flags(state);
                        if (!listed.isEmpty() && listed.contains(state.getBlock())) {
                            mask[0] |= 512;
                        }

                        return false;
                    });
                    int k = mask[0];
                    if (global) {
                        k = 0;

                        for (int y = 0; y < 16; y++) {
                            for (int z = 0; z < 16; z++) {
                                for (int x = 0; x < 16; x++) {
                                    BlockState s = section.getBlockState(x, y, z);
                                    k |= flags(s);
                                    if (!listed.isEmpty() && listed.contains(s.getBlock())) {
                                        k |= 512;
                                    }
                                }
                            }
                        }
                    }

                    if ((k & 32) != 0) {
                        r.leafy = true;
                    }

                    if ((k & 1) != 0) {
                        widen(kelpY, by);
                    }

                    if ((k & VINE) != 0) {
                        widen(vineY, by);
                    }

                    if ((k & BAMBOO) != 0) {
                        widen(bambooY, by);
                    }

                    if ((k & 64) != 0 && (k & 16) == 0) {
                        r.persistentLeaves = true;
                        if ((k & 4) != 0) {
                            r.freeLeaves = true;
                        }
                    }

                    boolean growers = growth && (k & 1) != 0;
                    boolean rotated = placed && (k & 2) != 0 && (k & 8) == 0;
                    boolean leafy = leaves && (k & 4) != 0 && (k & 16) == 0;
                    boolean presence = (k & 128) != 0;
                    boolean mansion = (k & 256) != 0;
                    boolean listedHere = (k & 512) != 0;
                    if ((k & 4) != 0 && (k & 16) == 0) {
                        leafy = true;
                    }

                    if (growers || rotated || leafy || presence || listedHere) {
                        for (int y = 0; y < 16; y++) {
                            for (int z = 0; z < 16; z++) {
                                for (int x = 0; x < 16; x++) {
                                    BlockState s = section.getBlockState(x, y, z);
                                    Block b = s.getBlock();
                                    int wx = bx + x;
                                    int wy = by + y;
                                    int wz = bz + z;
                                    if (growers) {
                                        if (b == Blocks.KELP) {
                                            r.kelpTips++;
                                            if (SusSignals.kelpGrown(s.getValue(GrowingPlantHeadBlock.AGE))) {
                                                r.kelpGrown++;
                                                t.add(SusSignals.Signal.GROWN_KELP);
                                                r.include(wx, wy, wz);
                                            }
                                            continue;
                                        }

                                        if (b == Blocks.SUGAR_CANE || b == Blocks.CACTUS) {
                                            if (chunk.getBlockState(m.set(wx, wy + 1, wz)).isAir()) {
                                                int age;
                                                if (b == Blocks.SUGAR_CANE) {
                                                    int height = 1;
                                                    m.set(wx, wy - 1, wz);

                                                    while (height < 3 && chunk.getBlockState(m).is(Blocks.SUGAR_CANE)) {
                                                        height++;
                                                        m.move(Direction.DOWN);
                                                    }

                                                    if (height >= 3) {
                                                        continue;
                                                    }

                                                    age = s.getValue(SugarCaneBlock.AGE);
                                                } else {
                                                    age = s.getValue(CactusBlock.AGE);
                                                }

                                                r.plantTops++;
                                                if (SusSignals.plantTicked(age)) {
                                                    r.plantsTicked++;
                                                    t.add(SusSignals.Signal.TICKED_PLANTS);
                                                    r.include(wx, wy, wz);
                                                }
                                            }
                                            continue;
                                        }
                                    }

                                    if (presence) {
                                        if (b == Blocks.BEE_NEST || b == Blocks.BEEHIVE) {
                                            r.nests++;
                                            if (s.getValue(BeehiveBlock.HONEY_LEVEL) > 0) {
                                                r.nestsWithHoney++;
                                                if (surface) {
                                                    t.add(SusSignals.Signal.HONEY_NEST);
                                                    r.include(wx, wy, wz);
                                                }
                                            }
                                            continue;
                                        }

                                        if (b == Blocks.SWEET_BERRY_BUSH) {
                                            r.bushes++;
                                            if (s.getValue(SweetBerryBushBlock.AGE) < 3) {
                                                r.bushesPicked++;
                                                if (surface) {
                                                    t.add(SusSignals.Signal.PICKED_BERRIES);
                                                    r.include(wx, wy, wz);
                                                }
                                            }
                                            continue;
                                        }

                                        if (sapling(b) && (!mansion || b != Blocks.DARK_OAK_SAPLING)) {
                                            saplingBox.add(wx, wy, wz);
                                            continue;
                                        }
                                    }

                                    if (listedHere && listed.contains(b)) {
                                        r.listedCount++;
                                        if (r.listedFound == null) {
                                            r.listedFound = new HashSet<>();
                                        }

                                        r.listedFound.add(b);
                                        t.add(SusSignals.Signal.LISTED_BLOCKS);
                                        r.include(wx, wy, wz);
                                    } else if (rotated && rotatedDeepslate(s)) {
                                        t.add(SusSignals.Signal.ROTATED_DEEPSLATE);
                                        r.include(wx, wy, wz);
                                    } else if (leafy && freeLeaves(s)) {
                                        leafBox.add(wx, wy, wz);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        r.saplings = saplingBox.n;
        if (surface && saplingBox.n >= 3) {
            t.add(SusSignals.Signal.SAPLINGS, saplingBox.n);
            saplingBox.into(r);
        }

        r.freeLeafCount = leafBox.n;
        if (leaves && leafBox.n >= 3) {
            t.add(SusSignals.Signal.PLACED_LEAVES, leafBox.n);
            leafBox.into(r);
        }

        if (farms) {
            farmColumns(chunk, r, kelpY, vineY, bambooY);
        }

        return r;
    }

    private static void widen(int[] range, int sectionBottom) {
        range[0] = Math.min(range[0], sectionBottom);
        range[1] = Math.max(range[1], sectionBottom + 15);
    }

    private static boolean kelp(BlockState s) {
        return s.is(Blocks.KELP) || s.is(Blocks.KELP_PLANT);
    }

    private static boolean tree(BlockState s) {
        return s.is(net.minecraft.tags.BlockTags.LOGS) || s.getBlock() instanceof LeavesBlock;
    }

    /**
     * Column checks no single block can show:
     * - kelp cut flat: 10+ kelp columns (2+ tall) ending at the same height under the surface, and at least half of the
     *   chunk's kelp tips there. Wild kelp stops at random heights or at the surface.
     * - long vines: an unbroken run of 30+ vines not hanging from a tree (trees hang vines 4 blocks at most; the rest grows
     *   only while a player is near) and not along a trunk.
     * - stacked bamboo: a stalk taller than 16, which growth and bone meal never reach (placed bamboo on bamboo).
     */
    static void farmColumns(LevelChunk chunk, SusScanner.Result r, int[] kelpY, int[] vineY, int[] bambooY) {
        MutableBlockPos m = new MutableBlockPos();
        int bx = chunk.getPos().getMinBlockX();
        int bz = chunk.getPos().getMinBlockZ();
        SusSignals.Tally t = r.tally;
        if (kelpY[0] <= kelpY[1]) {
            Map<Integer, Integer> byHeight = new java.util.HashMap<>();
            int tips = 0;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = kelpY[0]; y <= kelpY[1]; y++) {
                        if (!chunk.getBlockState(m.set(bx + x, y, bz + z)).is(Blocks.KELP)) {
                            continue;
                        }
                        tips++;
                        boolean column = kelp(chunk.getBlockState(m.set(bx + x, y - 1, bz + z)));
                        boolean deep = chunk.getBlockState(m.set(bx + x, y + 1, bz + z)).is(Blocks.WATER)
                            && chunk.getBlockState(m.set(bx + x, y + 2, bz + z)).is(Blocks.WATER);
                        if (column && deep) {
                            byHeight.merge(y, 1, Integer::sum);
                        }
                    }
                }
            }
            int bestY = 0;
            int best = 0;
            for (Map.Entry<Integer, Integer> e : byHeight.entrySet()) {
                if (e.getValue() > best) {
                    best = e.getValue();
                    bestY = e.getKey();
                }
            }
            r.kelpCutColumns = best;
            if (best >= CUT_KELP_MIN && best * 2 >= tips) {
                t.add(SusSignals.Signal.CUT_KELP);
                r.include(bx, bestY, bz);
                r.include(bx + 15, bestY, bz + 15);
            }
        }

        if (vineY[0] <= vineY[1]) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int run = 0;
                    for (int y = vineY[0]; y <= vineY[1] + 1; y++) {
                        if (y <= vineY[1] && chunk.getBlockState(m.set(bx + x, y, bz + z)).is(Blocks.VINE)) {
                            run++;
                            continue;
                        }
                        if (run >= VINE_MIN && !treeVine(chunk, m, bx, bz, x, z, y, run)) {
                            r.longVines++;
                            t.add(SusSignals.Signal.LONG_VINES);
                            r.include(bx + x, y - run, bz + z);
                            r.include(bx + x, y - 1, bz + z);
                        }
                        run = 0;
                    }
                }
            }
        }

        if (bambooY[0] <= bambooY[1]) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int run = 0;
                    for (int y = bambooY[0]; y <= bambooY[1] + 1; y++) {
                        if (y <= bambooY[1] && chunk.getBlockState(m.set(bx + x, y, bz + z)).is(Blocks.BAMBOO)) {
                            run++;
                            continue;
                        }
                        if (run > BAMBOO_MAX_NATURAL) {
                            r.stackedBamboo++;
                            t.add(SusSignals.Signal.STACKED_BAMBOO);
                            r.include(bx + x, y - run, bz + z);
                            r.include(bx + x, y - 1, bz + z);
                        }
                        run = 0;
                    }
                }
            }
        }
    }

    /** A vine run whose top hangs from a log or leaves, or that runs along a trunk (checked inside this chunk only). */
    private static boolean treeVine(LevelChunk chunk, MutableBlockPos m, int bx, int bz, int x, int z, int above, int run) {
        if (tree(chunk.getBlockState(m.set(bx + x, above, bz + z)))) {
            return true;
        }
        int[] heights = {above - 1, above - run / 2, above - run};
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int h : heights) {
            for (int[] d : sides) {
                int nx = x + d[0];
                int nz = z + d[1];
                if (nx >= 0 && nx < 16 && nz >= 0 && nz < 16 && chunk.getBlockState(m.set(bx + nx, h, bz + nz)).is(net.minecraft.tags.BlockTags.LOGS)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final class Bounds {
        int n;
        double x1 = Double.MAX_VALUE;
        double y1 = Double.MAX_VALUE;
        double z1 = Double.MAX_VALUE;
        double x2 = -Double.MAX_VALUE;
        double y2 = -Double.MAX_VALUE;
        double z2 = -Double.MAX_VALUE;

        void add(int x, int y, int z) {
            this.n++;
            this.x1 = Math.min(this.x1, x);
            this.y1 = Math.min(this.y1, y);
            this.z1 = Math.min(this.z1, z);
            this.x2 = Math.max(this.x2, x);
            this.y2 = Math.max(this.y2, y);
            this.z2 = Math.max(this.z2, z);
        }

        void into(SusScanner.Result r) {
            r.include(this.x1, this.y1, this.z1);
            r.include(this.x2, this.y2, this.z2);
        }
    }

    public static final class Result {
        public final SusSignals.Tally tally = new SusSignals.Tally();
        public int kelpTips;
        public int kelpGrown;
        public int plantTops;
        public int plantsTicked;
        public int spawners;
        public int spawnersActivated;
        public int spawnersUndecided;
        public int nests;
        public int nestsWithHoney;
        public int bushes;
        public int bushesPicked;
        public int saplings;
        public int endFrames;
        public int endFramesEmpty;
        public int freeLeafCount;
        public int listedCount;
        public int kelpCutColumns;
        public int longVines;
        public int stackedBamboo;
        public Set<Block> listedFound;
        public boolean leafy;
        public boolean persistentLeaves;
        public boolean freeLeaves;
        public double x1 = Double.MAX_VALUE;
        public double y1 = Double.MAX_VALUE;
        public double z1 = Double.MAX_VALUE;
        public double x2 = -Double.MAX_VALUE;
        public double y2 = -Double.MAX_VALUE;
        public double z2 = -Double.MAX_VALUE;

        void include(double x, double y, double z) {
            this.x1 = Math.min(this.x1, x);
            this.y1 = Math.min(this.y1, y);
            this.z1 = Math.min(this.z1, z);
            this.x2 = Math.max(this.x2, x + 1.0);
            this.y2 = Math.max(this.y2, y + 1.0);
            this.z2 = Math.max(this.z2, z + 1.0);
        }

        public boolean hasBounds() {
            return this.x1 <= this.x2;
        }
    }

    public interface SpawnerJudge {
        Boolean activated(BlockPos blockPos, int i);
    }
}

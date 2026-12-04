package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.TargetMemory;
import fr.allan.zenclient.setting.Setting;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BlockSearch extends EspModule {
    private static final int MAX_SCANNED = 2000000;
    private static final int RESCAN_TICKS = 20;
    private static final long SCAN_BUDGET_NANOS = 1500000L;
    private static final int MAX_CHUNK_RADIUS = 34;
    private final Setting.BlockList blocks = this.add(
        new Setting.BlockList("Blocks", "Click to choose the blocks to look for", "minecraft:diamond_ore", "minecraft:deepslate_diamond_ore")
    );
    private final Setting.Number range = this.add(new Setting.Number("Range", "Search distance in blocks", 32.0, 8.0, 4096.0).curved(3.0));
    private final Setting.Number maxShown = this.add(
        new Setting.Number("Max blocks shown", "Most blocks one scan keeps, nearest first. High values cost FPS", 3000.0, 100.0, 200000.0).curved(3.0)
    );
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", -10682448));
    private final Setting.Bool veinFilter = this.add(new Setting.Bool("Vein size filter", "Only show veins whose size is between the two limits below", false));
    private final Setting.Number minVein = this.add(
        new Setting.Number("Min vein size", "Hide veins smaller than this many blocks", 1.0, 1.0, 10000.0).curved(3.0)
    );
    private final Setting.Number maxVein = this.add(
        new Setting.Number("Max vein size", "Hide veins bigger than this many blocks", 30.0, 1.0, 100000.0).curved(3.0)
    );
    private final Setting.Bool remember = this.add(new Setting.Bool("Remember", "Keep blocks seen earlier even after their chunk unloads", true));
    private List<EspModule.Target> found = List.of();
    private final TargetMemory memory = new TargetMemory();
    private boolean capped;
    private int timer;
    private int lastSignature;
    private boolean scanning;
    private final ArrayDeque<ChunkPos> pending = new ArrayDeque<>();
    private Long2ObjectOpenHashMap<Block> hits = new Long2ObjectOpenHashMap();
    private final Set<Block> wanted = new HashSet<>();
    private final Map<Block, String> labels = new HashMap<>();
    private Vec3 scanCam = Vec3.ZERO;
    private double scanMaxSq;
    private int scanCenterX;
    private int scanCenterZ;
    private int scanRadius;
    private boolean scanCapped;
    private CompletableFuture<BlockSearch.Result> finishing;
    private final List<EspModule.Target> remembered = new ArrayList<>();
    private Vec3 rememberedCam = Vec3.ZERO;
    private double rememberedRange;
    private boolean rememberedStale = true;

    public BlockSearch() {
        super("Block Search", "Highlights specific blocks through walls (ores, spawners, ...).");
        this.defaultKey(75);
    }

    private void cancelScan() {
        this.scanning = false;
        this.finishing = null;
        this.pending.clear();
        this.hits.clear();
    }

    @Override
    public void onReload() {
        this.found = List.of();
        this.memory.clear();
        this.rememberedStale = true;
        this.cancelScan();
        this.lastSignature = 0;
        this.timer = 20;
    }

    @Override
    public void onDisable() {
        this.found = List.of();
        this.cancelScan();
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            int signature = (
                        (((Set)this.blocks.get()).hashCode() * 31 + (int)((Double)this.range.get()).doubleValue()) * 31
                            + ((Double)this.maxShown.get()).intValue()
                    )
                    * 31
                + (this.veinFilter.get() ? 1 + 7 * ((Double)this.minVein.get()).intValue() + 1000 * ((Double)this.maxVein.get()).intValue() : 0);
            if (signature != this.lastSignature) {
                this.cancelScan();
                this.memory.clear();
                this.rememberedStale = true;
                this.lastSignature = signature;
                this.timer = 0;
                this.beginScan();
            } else if (this.finishing != null) {
                if (this.finishing.isDone()) {
                    this.applyResult();
                }
            } else if (this.scanning) {
                this.scanSome();
            } else if (++this.timer >= (this.range.get() > 128.0 ? 60 : 20)) {
                this.timer = 0;
                this.beginScan();
            }
        }
    }

    private void beginScan() {
        this.wanted.clear();
        this.labels.clear();

        for (String id : this.blocks.get()) {
            Identifier identifier = Identifier.tryParse(id);
            if (identifier != null && BuiltInRegistries.BLOCK.containsKey(identifier)) {
                Block block = BuiltInRegistries.BLOCK.getValue(identifier);
                this.wanted.add(block);
                this.labels.put(block, block.getName().getString());
            }
        }

        if (this.wanted.isEmpty()) {
            this.found = List.of();
            this.memory.clear();
            this.rememberedStale = true;
            this.capped = false;
        } else {
            this.memory.setCapacity(Math.max(20000, ((Double)this.maxShown.get()).intValue()));
            this.scanCam = MC.gameRenderer.getMainCamera().position();
            this.scanMaxSq = (Double)this.range.get() * (Double)this.range.get();
            this.scanRadius = Math.min(34, (int)Math.ceil((Double)this.range.get() / 16.0));
            ChunkPos center = new ChunkPos(BlockPos.containing(this.scanCam));
            this.scanCenterX = center.x;
            this.scanCenterZ = center.z;
            this.hits.clear();
            this.pending.clear();
            this.scanCapped = false;
            List<ChunkPos> order = new ArrayList<>();

            for (int cx = center.x - this.scanRadius; cx <= center.x + this.scanRadius; cx++) {
                for (int cz = center.z - this.scanRadius; cz <= center.z + this.scanRadius; cz++) {
                    if (MC.level.getChunkSource().hasChunk(cx, cz)) {
                        order.add(new ChunkPos(cx, cz));
                    }
                }
            }

            order.sort(Comparator.comparingInt(c -> (c.x - center.x) * (c.x - center.x) + (c.z - center.z) * (c.z - center.z)));
            this.pending.addAll(order);
            this.scanning = true;
        }
    }

    private void scanSome() {
        MutableBlockPos pos = new MutableBlockPos();
        long deadline = System.nanoTime() + 1500000L;

        while (!this.pending.isEmpty() && System.nanoTime() < deadline) {
            ChunkPos c = this.pending.poll();
            LevelChunk chunk = MC.level.getChunkSource().getChunk(c.x, c.z, ChunkStatus.FULL, false);
            if (chunk != null) {
                LevelChunkSection[] sections = chunk.getSections();

                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection section = sections[i];
                    if (!section.hasOnlyAir() && section.maybeHas(state -> this.wanted.contains(state.getBlock()))) {
                        int baseY = chunk.getSectionYFromSectionIndex(i) << 4;

                        for (int y = 0; y < 16; y++) {
                            for (int z = 0; z < 16; z++) {
                                for (int x = 0; x < 16; x++) {
                                    Block block = section.getBlockState(x, y, z).getBlock();
                                    if (this.wanted.contains(block)) {
                                        pos.set((c.x << 4) + x, baseY + y, (c.z << 4) + z);
                                        if (pos.distToCenterSqr(this.scanCam) <= this.scanMaxSq) {
                                            if (this.hits.size() < 2000000) {
                                                this.hits.put(pos.asLong(), block);
                                            } else {
                                                this.scanCapped = true;
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (this.pending.isEmpty()) {
            this.finishScan();
        }
    }

    private void finishScan() {
        this.scanning = false;
        Long2ObjectOpenHashMap<Block> all = this.hits;
        this.hits = new Long2ObjectOpenHashMap();
        boolean filter = (Boolean)this.veinFilter.get();
        int min = ((Double)this.minVein.get()).intValue();
        int max = ((Double)this.maxVein.get()).intValue();
        int limit = ((Double)this.maxShown.get()).intValue();
        int tint = (Integer)this.color.get();
        Vec3 cam = this.scanCam;
        boolean cut = this.scanCapped;
        Map<Block, String> names = Map.copyOf(this.labels);
        this.finishing = CompletableFuture.supplyAsync(() -> select(all, filter, min, max, limit, tint, cam, cut, names), Util.backgroundExecutor());
    }

    private static double distSq(long key, Vec3 cam) {
        double dx = BlockPos.getX(key) + 0.5 - cam.x;
        double dy = BlockPos.getY(key) + 0.5 - cam.y;
        double dz = BlockPos.getZ(key) + 0.5 - cam.z;
        return dx * dx + dy * dy + dz * dz;
    }

    private static BlockSearch.Result select(
        Long2ObjectOpenHashMap<Block> all, boolean filter, int min, int max, int limit, int tint, Vec3 cam, boolean cut, Map<Block, String> names
    ) {
        long[] keys = (filter ? filterVeins(all, min, max) : all.keySet()).toLongArray();
        double farthest = Double.MAX_VALUE;
        if (keys.length > limit) {
            double[] distances = new double[keys.length];

            for (int i = 0; i < keys.length; i++) {
                distances[i] = distSq(keys[i], cam);
            }

            Arrays.sort(distances);
            farthest = distances[limit - 1];
            cut = true;
        }

        Map<BlockPos, EspModule.Target> targets = new HashMap<>();

        for (long key : keys) {
            if (targets.size() >= limit) {
                break;
            }

            if (distSq(key, cam) <= farthest) {
                BlockPos p = BlockPos.of(key);
                targets.put(p, new EspModule.Target(new AABB(p), tint, p, names.get(all.get(key))));
            }
        }

        return new BlockSearch.Result(targets, cut);
    }

    private void applyResult() {
        BlockSearch.Result result;
        try {
            result = this.finishing.join();
        } catch (RuntimeException var3) {
            result = new BlockSearch.Result(Map.of(), false);
        }

        this.finishing = null;
        this.capped = result.capped;
        this.found = new ArrayList<>(result.targets.values());
        if ((Boolean)this.remember.get()) {
            this.memory
                .merge(
                    result.targets,
                    MC.level,
                    this.scanCenterX - this.scanRadius,
                    this.scanCenterX + this.scanRadius,
                    this.scanCenterZ - this.scanRadius,
                    this.scanCenterZ + this.scanRadius,
                    this.capped,
                    this.scanCam
                );
        } else {
            this.memory.clear();
        }

        this.rememberedStale = true;
    }

    private static LongSet filterVeins(Long2ObjectOpenHashMap<Block> all, int min, int max) {
        LongOpenHashSet kept = new LongOpenHashSet();
        LongOpenHashSet seen = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        LongArrayList vein = new LongArrayList();
        LongIterator var7 = all.keySet().iterator();

        while (var7.hasNext()) {
            long start = var7.next();
            if (seen.add(start)) {
                Block type = (Block)all.get(start);
                vein.clear();
                queue.clear();
                queue.enqueue(start);
                vein.add(start);

                while (!queue.isEmpty()) {
                    long p = queue.dequeueLong();
                    int px = BlockPos.getX(p);
                    int py = BlockPos.getY(p);
                    int pz = BlockPos.getZ(p);

                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dy = -1; dy <= 1; dy++) {
                            for (int dz = -1; dz <= 1; dz++) {
                                if (dx != 0 || dy != 0 || dz != 0) {
                                    long n = BlockPos.asLong(px + dx, py + dy, pz + dz);
                                    if (all.get(n) == type && seen.add(n)) {
                                        queue.enqueue(n);
                                        vein.add(n);
                                    }
                                }
                            }
                        }
                    }
                }

                if (vein.size() >= min && vein.size() <= max) {
                    kept.addAll(vein);
                }
            }
        }

        return kept;
    }

    @Override
    public String info() {
        int var10000 = this.remember.get() ? this.memory.size() : this.found.size();
        return var10000 + (this.capped ? "+" : "");
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        if (!(Boolean)this.remember.get()) {
            out.addAll(this.found);
        } else {
            double reach = (Double)this.range.get();
            if (this.rememberedStale || reach != this.rememberedRange || cameraPos.distanceToSqr(this.rememberedCam) > 4.0) {
                this.remembered.clear();
                this.memory.addWithin(cameraPos, reach, this.remembered);
                this.rememberedCam = cameraPos;
                this.rememberedRange = reach;
                this.rememberedStale = false;
            }

            out.addAll(this.remembered);
        }
    }

    private record Result(Map<BlockPos, EspModule.Target> targets, boolean capped) {
    }
}

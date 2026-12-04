package fr.allan.zenclient.module.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.module.ChunkQueue;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.DiffRules;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.RegionReader;
import fr.allan.zenclient.util.WorldKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Compares the loaded world with the seed world block by block: whatever generation did not make, a player did
 * (placed blocks, tunnels, mined ores, looted structures). Trees, plants, fluids and anything the server may fake are left out.
 */
public class SeedDiff extends EspModule {
    private static final int COLOR_CHUNK = 0xFFFF5C7C;
    private static final int[] KIND_COLORS = {0, 0xFF7CFF6B, 0xFFB0FFA0, 0xFFFF9A3C, 0xFF4AEAFF, 0xFFFF9A3C};
    private static final int MAX_MARKS_PER_KIND = 600;
    private static final int MAX_IN_FLIGHT = 24;
    private final Setting.Number minScore = this.add(
        new Setting.Number("Min score", "Mark chunks that score at least this much: each placed block counts 1, each mined ore 3, each dug block 0.25", 40.0, 5.0, 500.0)
            .curved(2.0)
    );
    private final Setting.Bool countDug = this.add(
        new Setting.Bool("Dug out", "Count natural ground that is now air (tunnels, rooms, mining) and structure blocks taken away", true)
    );
    private final Setting.Bool showBlocks = this.add(
        new Setting.Bool("Show blocks", "Outline each changed block near the camera: placed (green), dug out (orange), mined ore (cyan)", true)
    );
    private final Setting.Number blockRange = this.add(new Setting.Number("Block range", "Mark blocks up to this far from the camera (blocks)", 48.0, 16.0, 128.0));
    private final Setting.Number range = this.add(
        new Setting.Number("Range", "Show found chunks up to this far from the camera (blocks)", 1024.0, 64.0, 100000.0).curved(4.0)
    );
    private final Setting.Bool remember = this.add(new Setting.Bool("Remember", "Keep found chunks after you leave, saved per server", true));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Show the counts above each found chunk", true));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell you when a chunk is found", true));
    private final Setting.Action report = this.add(
        new Setting.Action("Scan report", "Tell in chat what was compared so far: chunks, chunks missing from the seed world, sections the server hid", this::report)
    );
    private final Setting.Action forgetAll = this.add(new Setting.Action("Forget all", "Clear the found chunks of this server", this::forget));
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ZenClient Seed Diff");
        t.setDaemon(true);
        return t;
    });
    private final ChunkQueue queue = new ChunkQueue();
    private final ConcurrentLinkedQueue<SeedDiff.Pending> ready = new ConcurrentLinkedQueue<>();
    private final AtomicInteger inFlight = new AtomicInteger();
    private final AtomicInteger generation = new AtomicInteger();
    private final Map<String, SeedDiff.Found> found = new LinkedHashMap<>();
    private final Map<Long, SeedDiff.Changes> changes = new HashMap<>();
    private final Map<Block, Integer> kinds = new IdentityHashMap<>();
    private final Map<String, Block> byName = new HashMap<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private volatile RegionReader reader;
    private String context = "";
    private String loadedWorld = "";
    private boolean dirty;
    private boolean missingTold;
    private long ticks;
    private int compared;
    private int missing;
    private int notGenerated;
    private int hiddenSections;

    public SeedDiff() {
        super("Seed Diff", "Compares the loaded world with the seed world: every block world generation did not make was placed, dug or mined by a player.");
    }

    private record Pending(long key, List<RegionReader.Section> sections, boolean missing, int generation) {
    }

    private record Changes(long[] positions, byte[] kinds) {
    }

    public static final class Found {
        final String dimension;
        final int cx;
        final int cz;
        double score;
        int placed;
        int dug;
        int mined;
        AABB box;

        Found(String dimension, int cx, int cz) {
            this.dimension = dimension;
            this.cx = cx;
            this.cz = cz;
        }
    }

    /** The player-made chunks found in a dimension, for the companion map. */
    public JsonArray foundChunks(String dimension) {
        JsonArray out = new JsonArray();
        for (SeedDiff.Found f : this.found.values()) {
            if (f.dimension.equals(dimension)) {
                JsonObject j = new JsonObject();
                j.addProperty("cx", f.cx);
                j.addProperty("cz", f.cz);
                j.addProperty("score", Math.round(f.score));
                j.addProperty("placed", f.placed);
                j.addProperty("dug", f.dug);
                j.addProperty("mined", f.mined);
                out.add(j);
            }
        }
        return out;
    }

    private static String key(String dimension, int cx, int cz) {
        return dimension + "|" + cx + "|" + cz;
    }

    private String dimension() {
        return MC.level.dimension().identifier().toString();
    }

    private Path file() {
        return Config.directory().resolve("seeddiff").resolve(this.loadedWorld + ".json");
    }

    private void tell(String text) {
        if (Modules.notifications != null && Modules.notifications.isActive()) {
            Modules.notifications.push("Seed Diff", text, COLOR_CHUNK);
        } else if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Seed Diff] " + text), false);
        }
    }

    private void ensureLoaded() {
        String key = WorldKey.current();
        if (!key.equals(this.loadedWorld)) {
            if (this.dirty) {
                this.save();
            }

            this.loadedWorld = key;
            this.found.clear();
            this.dirty = false;
            Path f = this.file();
            if (this.remember.get() && Files.exists(f)) {
                try {
                    for (JsonElement e : JsonParser.parseString(Files.readString(f)).getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        SeedDiff.Found d = new SeedDiff.Found(o.get("dimension").getAsString(), o.get("cx").getAsInt(), o.get("cz").getAsInt());
                        d.score = o.get("score").getAsDouble();
                        d.placed = o.get("placed").getAsInt();
                        d.dug = o.get("dug").getAsInt();
                        d.mined = o.get("mined").getAsInt();
                        d.box = new AABB(
                            o.get("x1").getAsDouble(), o.get("y1").getAsDouble(), o.get("z1").getAsDouble(),
                            o.get("x2").getAsDouble(), o.get("y2").getAsDouble(), o.get("z2").getAsDouble()
                        );
                        this.found.put(key(d.dimension, d.cx, d.cz), d);
                    }
                } catch (RuntimeException | IOException var7) {
                    this.found.clear();
                }
            }
        }
    }

    private void save() {
        if (!this.loadedWorld.isEmpty() && this.remember.get()) {
            JsonArray array = new JsonArray();

            for (SeedDiff.Found d : this.found.values()) {
                JsonObject o = new JsonObject();
                o.addProperty("dimension", d.dimension);
                o.addProperty("cx", d.cx);
                o.addProperty("cz", d.cz);
                o.addProperty("score", d.score);
                o.addProperty("placed", d.placed);
                o.addProperty("dug", d.dug);
                o.addProperty("mined", d.mined);
                o.addProperty("x1", d.box.minX);
                o.addProperty("y1", d.box.minY);
                o.addProperty("z1", d.box.minZ);
                o.addProperty("x2", d.box.maxX);
                o.addProperty("y2", d.box.maxY);
                o.addProperty("z2", d.box.maxZ);
                array.add(o);
            }

            try {
                Files.createDirectories(this.file().getParent());
                Files.writeString(this.file(), array.toString());
            } catch (IOException var5) {
            }
        }

        this.dirty = false;
    }

    private void forget() {
        this.ensureLoaded();
        this.found.clear();
        this.changes.clear();
        this.queue.rescanAll();
        this.dirty = true;
        this.save();
    }

    private void resetReader() {
        this.generation.incrementAndGet();
        RegionReader old = this.reader;
        this.reader = null;
        if (old != null) {
            this.io.execute(old::close);
        }

        this.ready.clear();
        this.queue.clear();
        this.changes.clear();
        this.compared = this.missing = this.notGenerated = this.hiddenSections = 0;
    }

    @Override
    public void onDisable() {
        if (this.dirty) {
            this.save();
        }

        this.resetReader();
        this.context = "";
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            if (this.dirty) {
                this.save();
            }

            return;
        }

        this.ensureLoaded();
        this.ticks++;
        Path base = Modules.seedWorld == null ? null : Modules.seedWorld.seedFolder();
        String dimension = this.dimension();
        String now = base + "|" + dimension;
        if (!now.equals(this.context)) {
            this.resetReader();
            this.context = now;
            if (base == null || !Files.isDirectory(base)) {
                // Chunks found earlier still show; nothing new is compared until the seed world is set
                if (!this.missingTold) {
                    this.missingTold = true;
                    this.tell(Lang.t("Set the seed world in Seed World first (Seed Diff uses the same one)"));
                }
            } else {
                this.missingTold = false;
                this.reader = new RegionReader(SeedWorld.regionDir(base, dimension));
            }
        }

        RegionReader r = this.reader;
        if (r != null) {
            ChunkPos center = MC.player.chunkPosition();
            if (this.ticks % 20L == 0L && this.queue.isEmpty()) {
                this.queue.refill(MC.level, center.x, center.z, Math.min(32, MC.options.getEffectiveRenderDistance() + 1), this.ticks, 1200L);
            }

            int gen = this.generation.get();

            while (!this.queue.isEmpty() && this.inFlight.get() < MAX_IN_FLIGHT) {
                long key = this.queue.poll();
                this.queue.scanned(key, this.ticks);
                this.inFlight.incrementAndGet();
                this.io.execute(() -> this.read(r, key, gen));
            }

            long deadline = System.nanoTime() + 1500000L;

            while (!this.ready.isEmpty() && System.nanoTime() < deadline) {
                SeedDiff.Pending p = this.ready.poll();
                if (p.generation() == this.generation.get()) {
                    if (p.missing()) {
                        this.missing++;
                    } else if (p.sections() == null) {
                        this.notGenerated++;
                    } else {
                        LevelChunk chunk = MC.level.getChunkSource().getChunk(ChunkPos.getX(p.key()), ChunkPos.getZ(p.key()), ChunkStatus.FULL, false);
                        if (chunk != null) {
                            this.compare(chunk, p.sections(), dimension);
                        }
                    }
                }
            }
        }

        if (this.ticks % 10L == 0L) {
            this.rebuild(dimension);
        }

        if (this.ticks % 200L == 0L && this.dirty) {
            this.save();
        }
    }

    private void read(RegionReader r, long key, int gen) {
        try {
            if (gen == this.generation.get()) {
                CompoundTag tag = r.read(ChunkPos.getX(key), ChunkPos.getZ(key));
                if (tag == null) {
                    this.ready.add(new SeedDiff.Pending(key, null, true, gen));
                } else if (!RegionReader.decorated(tag)) {
                    this.ready.add(new SeedDiff.Pending(key, null, false, gen));
                } else {
                    this.ready.add(new SeedDiff.Pending(key, RegionReader.sections(tag), false, gen));
                }
            }
        } catch (IOException | RuntimeException var8) {
            this.ready.add(new SeedDiff.Pending(key, null, true, gen));
        } finally {
            this.inFlight.decrementAndGet();
        }
    }

    private int kind(Block block) {
        return this.kinds.computeIfAbsent(block, b -> DiffRules.kind(BuiltInRegistries.BLOCK.getKey(b).toString()));
    }

    private Block block(String name) {
        return this.byName.computeIfAbsent(name, n -> {
            Identifier id = Identifier.tryParse(n);
            return id != null && BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.getValue(id) : Blocks.AIR;
        });
    }

    private void compare(LevelChunk chunk, List<RegionReader.Section> seed, String dimension) {
        this.compared++;
        ChunkPos cp = chunk.getPos();
        Map<Integer, RegionReader.Section> seedByY = new HashMap<>();

        for (RegionReader.Section s : seed) {
            seedByY.put(s.y(), s);
        }

        int[] totals = new int[6];
        List<Long> positions = new ArrayList<>();
        List<Byte> marked = new ArrayList<>();
        int[] markedPerKind = new int[6];
        int x1 = Integer.MAX_VALUE;
        int y1 = Integer.MAX_VALUE;
        int z1 = Integer.MAX_VALUE;
        int x2 = Integer.MIN_VALUE;
        int y2 = Integer.MIN_VALUE;
        int z2 = Integer.MIN_VALUE;
        LevelChunkSection[] sections = chunk.getSections();
        boolean dug = this.countDug.get();

        for (int i = 0; i < sections.length; i++) {
            int sy = MC.level.getSectionYFromSectionIndex(i);
            LevelChunkSection real = sections[i];
            RegionReader.Section s = seedByY.get(sy);
            boolean seedEmpty = s == null || s.palette().length == 1 && RegionReader.isAir(s.palette()[0]);
            if (!real.hasOnlyAir() || !seedEmpty) {
                Block[] palette = new Block[s == null ? 0 : s.palette().length];

                for (int p = 0; p < palette.length; p++) {
                    palette[p] = this.block(s.palette()[p]);
                }

                int[] counts = new int[6];
                List<Long> sectionPositions = new ArrayList<>();
                List<Byte> sectionKinds = new ArrayList<>();

                for (int idx = 0; idx < 4096; idx++) {
                    int x = idx & 15;
                    int y = idx >> 8;
                    int z = idx >> 4 & 15;
                    Block now = real.getBlockState(x, y, z).getBlock();
                    Block was = s == null ? Blocks.AIR : palette[s.index(idx)];
                    if (now != was) {
                        int verdict = DiffRules.verdict(this.kind(now), this.kind(was));
                        if (verdict != DiffRules.NONE) {
                            counts[verdict]++;
                            sectionPositions.add(BlockPos.asLong(cp.getMinBlockX() + x, (sy << 4) + y, cp.getMinBlockZ() + z));
                            sectionKinds.add((byte)verdict);
                        }
                    }
                }

                // A section that is suddenly almost all air is the server hiding it, not a player digging it out
                if (counts[DiffRules.DUG] + counts[DiffRules.REMOVED] + counts[DiffRules.MINED] > 2048) {
                    this.hiddenSections++;
                    counts[DiffRules.DUG] = counts[DiffRules.REMOVED] = counts[DiffRules.MINED] = 0;
                }

                for (int k = 0; k < sectionPositions.size(); k++) {
                    int verdict = sectionKinds.get(k);
                    if (counts[verdict] != 0 && (dug || verdict != DiffRules.DUG && verdict != DiffRules.REMOVED)) {
                        long pos = sectionPositions.get(k);
                        int px = BlockPos.getX(pos);
                        int py = BlockPos.getY(pos);
                        int pz = BlockPos.getZ(pos);
                        x1 = Math.min(x1, px);
                        y1 = Math.min(y1, py);
                        z1 = Math.min(z1, pz);
                        x2 = Math.max(x2, px);
                        y2 = Math.max(y2, py);
                        z2 = Math.max(z2, pz);
                        if (markedPerKind[verdict] < MAX_MARKS_PER_KIND) {
                            markedPerKind[verdict]++;
                            positions.add(pos);
                            marked.add((byte)verdict);
                        }
                    }
                }

                for (int k = 0; k < 6; k++) {
                    totals[k] += counts[k];
                }
            }
        }

        int placed = totals[DiffRules.PLACED] + totals[DiffRules.WEAK_PLACED];
        int dugOut = dug ? totals[DiffRules.DUG] + totals[DiffRules.REMOVED] : 0;
        int mined = totals[DiffRules.MINED];
        double score = totals[DiffRules.PLACED] + totals[DiffRules.WEAK_PLACED] * 0.3 + mined * 3.0 + dugOut * 0.25;
        long[] pos = new long[positions.size()];
        byte[] kindsArray = new byte[marked.size()];

        for (int k = 0; k < pos.length; k++) {
            pos[k] = positions.get(k);
            kindsArray[k] = marked.get(k);
        }

        this.changes.put(cp.toLong(), new SeedDiff.Changes(pos, kindsArray));
        String k = key(dimension, cp.x, cp.z);
        SeedDiff.Found old = this.found.get(k);
        double min = this.minScore.get();
        if (score >= min && x1 != Integer.MAX_VALUE) {
            SeedDiff.Found d = old != null ? old : new SeedDiff.Found(dimension, cp.x, cp.z);
            boolean changed = old == null || Math.abs(old.score - score) > 0.5;
            d.score = score;
            d.placed = placed;
            d.dug = dugOut;
            d.mined = mined;
            d.box = new AABB(x1, y1, z1, x2 + 1, y2 + 1, z2 + 1);
            this.found.put(k, d);
            if (changed) {
                this.dirty = true;
            }

            if (old == null && this.alerts.get()) {
                this.tell(Lang.f("Player-made at %d %d: %d placed, %d dug, %d ores mined", (x1 + x2) / 2, (z1 + z2) / 2, placed, dugOut, mined));
            }
        } else if (old != null && score < min * 0.7) {
            this.found.remove(k);
            this.dirty = true;
        }
    }

    private void rebuild(String dimension) {
        this.targets.clear();
        Vec3 camera = MC.gameRenderer.getMainCamera().position();
        double max = this.range.get();
        int shown = 0;

        for (SeedDiff.Found d : this.found.values()) {
            if (d.dimension.equals(dimension) && d.box.getCenter().distanceToSqr(camera) <= max * max) {
                this.targets.add(new EspModule.Target(d.box.inflate(0.1), COLOR_CHUNK, d, Lang.f("Player-made %d", Math.round(d.score))));
                shown++;
            }
        }

        if (this.showBlocks.get()) {
            double blockMax = this.blockRange.get();
            int cx = (int)Math.floor(camera.x) >> 4;
            int cz = (int)Math.floor(camera.z) >> 4;
            int radius = (int)Math.ceil(blockMax / 16.0) + 1;
            List<double[]> near = new ArrayList<>();
            List<long[]> picked = new ArrayList<>();

            for (Map.Entry<Long, SeedDiff.Changes> e : this.changes.entrySet()) {
                long ck = e.getKey();
                if (Math.abs(ChunkPos.getX(ck) - cx) <= radius && Math.abs(ChunkPos.getZ(ck) - cz) <= radius) {
                    SeedDiff.Changes c = e.getValue();

                    for (int i = 0; i < c.positions().length; i++) {
                        long p = c.positions()[i];
                        double dist = camera.distanceToSqr(BlockPos.getX(p) + 0.5, BlockPos.getY(p) + 0.5, BlockPos.getZ(p) + 0.5);
                        if (dist <= blockMax * blockMax) {
                            near.add(new double[]{dist, picked.size()});
                            picked.add(new long[]{p, c.kinds()[i]});
                        }
                    }
                }
            }

            near.sort(Comparator.comparingDouble(a -> a[0]));

            for (int i = 0; i < Math.min(3000, near.size()); i++) {
                long[] m = picked.get((int)near.get(i)[1]);
                int x = BlockPos.getX(m[0]);
                int y = BlockPos.getY(m[0]);
                int z = BlockPos.getZ(m[0]);
                this.targets.add(new EspModule.Target(new AABB(x, y, z, x + 1, y + 1, z + 1).deflate(0.06), KIND_COLORS[(int)m[1]]));
            }
        }

        // Keep the per-block changes of chunks around you only
        if (this.changes.size() > 4000) {
            ChunkPos me = MC.player.chunkPosition();
            this.changes.keySet().removeIf(k -> Math.abs(ChunkPos.getX(k) - me.x) > 40 || Math.abs(ChunkPos.getZ(k) - me.z) > 40);
        }

        this.setCount(shown);
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && this.labels.get() && !MC.options.hideGui && MC.screen == null && MC.player != null) {
            Vec3 me = MC.player.position();

            for (EspModule.Target t : this.targets) {
                if (t.key() instanceof SeedDiff.Found d) {
                    String text = Lang.f("Player-made %d: %d placed, %d dug, %d mined", Math.round(d.score), d.placed, d.dug, d.mined)
                        + " · " + Math.round(Math.sqrt(d.box.getCenter().distanceToSqr(me))) + "m";
                    LeakFinder.drawTag(g, new Vec3(d.box.getCenter().x, d.box.maxY + 0.6, d.box.getCenter().z), text, COLOR_CHUNK);
                }
            }
        }
    }

    private void report() {
        if (MC.player != null) {
            this.ensureLoaded();
            MC.player.displayClientMessage(
                Component.literal(
                    "[Seed Diff] "
                        + Lang.f(
                            "Compared %d chunks; %d are not in the seed world and %d are not fully generated there; %d sections looked hidden by the server (not counted). %d player-made chunks found.",
                            this.compared,
                            this.missing,
                            this.notGenerated,
                            this.hiddenSections,
                            this.found.size()
                        )
                ),
                false
            );
        }
    }
}

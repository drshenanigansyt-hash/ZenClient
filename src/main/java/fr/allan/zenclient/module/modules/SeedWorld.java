package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.DiffRules;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.RegionReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Uses a singleplayer world made with the server's seed as a map of what the server's world generated:
 * ores and structures anywhere, read from that world's save files, shown around the (Freecam) camera.
 */
public class SeedWorld extends EspModule {
    private static final int MAX_CACHED = 40000;
    private final Setting.Text world = this.add(
        new Setting.Text("Seed world", "Folder name of a singleplayer world made with this server's seed, in your saves folder (or a full path)", "")
    );
    private final Setting.BlockList blocks = this.add(
        new Setting.BlockList(
            "Blocks to show",
            "Blocks to mark where the seed world has them (click to edit): ores, spawners, budding amethyst...",
            "minecraft:diamond_ore",
            "minecraft:deepslate_diamond_ore",
            "minecraft:ancient_debris"
        )
    );
    private final Setting.Number blockRange = this.add(
        new Setting.Number("Block range", "Mark blocks up to this far from the camera (blocks)", 48.0, 16.0, 256.0).curved(2.0)
    );
    private final Setting.Number maxShown = this.add(new Setting.Number("Max blocks shown", "Most blocks marked at once, nearest first", 1500.0, 100.0, 10000.0).curved(2.0));
    private final Setting.Bool hideMined = this.add(
        new Setting.Bool("Hide mined", "Skip blocks the loaded world shows as air: someone already dug them out", true)
    );
    private final Setting.Bool structures = this.add(
        new Setting.Bool("Structures", "Mark trial chambers, ancient cities, strongholds and the other structures, with their names", true)
    );
    private final Setting.Number structureRange = this.add(
        new Setting.Number("Structure range", "Mark structures up to this far from the camera (blocks)", 512.0, 64.0, 1024.0).curved(2.0)
    );
    private final Setting.Bool small = this.add(
        new Setting.Bool("Small structures", "Also mineshafts, ruined portals, shipwrecks, ocean ruins and buried treasure (there are many)", false)
    );
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Name each structure and how far it is", true));
    private final Setting.Action check = this.add(
        new Setting.Action("Check seed", "Compare the loaded world with the seed world and tell how well the ground matches", this::check)
    );
    private final Setting.Action reload = this.add(
        new Setting.Action("Reload seed world", "Read the seed world again, after you generated more of it", this::reset)
    );
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ZenClient Seed World");
        t.setDaemon(true);
        return t;
    });
    private final Map<Long, SeedWorld.Ref> chunks = new ConcurrentHashMap<>();
    private final Set<Long> requested = ConcurrentHashMap.newKeySet();
    private final AtomicInteger generation = new AtomicInteger();
    private final Map<String, Block> blockByName = new HashMap<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private final List<SeedWorld.Mark> marks = new ArrayList<>();
    private int[] offsets = new int[0];
    private int offsetRadius = -1;
    private volatile RegionReader reader;
    private Set<String> extracting = Set.of();
    private String context = "";
    private boolean missingTold;
    private long ticks;

    public SeedWorld() {
        super("Seed World", "Shows ores and structures anywhere from a singleplayer world made with the server's seed, even where the server hides them.");
    }

    private record Ref(List<RegionReader.Found> found, List<RegionReader.Structure> structures) {
        static final SeedWorld.Ref MISSING = new SeedWorld.Ref(List.of(), List.of());
    }

    private record Mark(Vec3 at, String name, int color) {
    }

    /** The seed world's folder, whether or not this module is on (Seed Diff uses it too). */
    public Path seedFolder() {
        return this.base();
    }

    private Path base() {
        String text = this.world.get().trim();
        if (text.isEmpty()) {
            return null;
        }

        try {
            Path p = Paths.get(text);
            return p.isAbsolute() ? p : MC.gameDirectory.toPath().resolve("saves").resolve(text);
        } catch (RuntimeException var3) {
            return null;
        }
    }

    static Path regionDir(Path base, String dimension) {
        return switch (dimension) {
            case "minecraft:overworld" -> base.resolve("region");
            case "minecraft:the_nether" -> base.resolve("DIM-1").resolve("region");
            case "minecraft:the_end" -> base.resolve("DIM1").resolve("region");
            default -> {
                Identifier id = Identifier.tryParse(dimension);
                yield id == null ? base.resolve("region") : base.resolve("dimensions").resolve(id.getNamespace()).resolve(id.getPath()).resolve("region");
            }
        };
    }

    private void reset() {
        this.generation.incrementAndGet();
        RegionReader old = this.reader;
        this.reader = null;
        if (old != null) {
            this.io.execute(old::close);
        }

        this.chunks.clear();
        this.requested.clear();
        this.targets.clear();
        this.marks.clear();
        this.context = "";
    }

    @Override
    public void onDisable() {
        this.reset();
    }

    private void tell(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Seed World] " + text), false);
        }
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            this.ticks++;
            Path base = this.base();
            String dimension = MC.level.dimension().identifier().toString();
            String now = base + "|" + dimension;
            if (!now.equals(this.context)) {
                this.reset();
                this.context = now;
                if (base == null || !Files.isDirectory(base)) {
                    if (!this.missingTold) {
                        this.missingTold = true;
                        this.tell(base == null ? Lang.t("Set Seed world to the folder name of your seed world first") : Lang.f("Seed world not found: %s", base));
                    }

                    return;
                }

                this.missingTold = false;
                this.reader = new RegionReader(regionDir(base, dimension));
            }

            if (this.reader != null) {
                Set<String> wanted = this.blocks.get();
                if (!this.extracting.containsAll(wanted)) {
                    // A block was added to the list: read the chunks again to pick it up
                    this.extracting = Set.copyOf(new HashSet<>(wanted));
                    this.generation.incrementAndGet();
                    this.chunks.clear();
                    this.requested.clear();
                }

                if (this.ticks % 10L == 0L) {
                    Vec3 camera = MC.gameRenderer.getMainCamera().position();
                    this.request(camera);
                    this.rebuild(camera, wanted);
                }
            }
        }
    }

    private int radiusChunks() {
        double blocks = Math.max(this.blockRange.get(), this.structures.get() ? this.structureRange.get() : 0.0);
        return (int)Math.ceil(blocks / 16.0) + 1;
    }

    private void buildOffsets(int radius) {
        List<int[]> list = new ArrayList<>();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz <= radius * radius) {
                    list.add(new int[]{dx, dz, dx * dx + dz * dz});
                }
            }
        }

        list.sort(Comparator.comparingInt(a -> a[2]));
        this.offsets = new int[list.size() * 2];

        for (int i = 0; i < list.size(); i++) {
            this.offsets[i * 2] = list.get(i)[0];
            this.offsets[i * 2 + 1] = list.get(i)[1];
        }

        this.offsetRadius = radius;
    }

    // Nearest chunks first, a few hundred at a time so the reading thread is never buried
    private void request(Vec3 camera) {
        int radius = this.radiusChunks();
        if (radius != this.offsetRadius) {
            this.buildOffsets(radius);
        }

        int cx = (int)Math.floor(camera.x) >> 4;
        int cz = (int)Math.floor(camera.z) >> 4;
        int queued = 0;
        int gen = this.generation.get();
        RegionReader r = this.reader;
        Set<String> extract = this.extracting;

        for (int i = 0; i < this.offsets.length && queued < 300; i += 2) {
            int x = cx + this.offsets[i];
            int z = cz + this.offsets[i + 1];
            long key = ChunkPos.asLong(x, z);
            if (!this.chunks.containsKey(key) && this.requested.add(key)) {
                queued++;
                this.io.execute(() -> this.load(r, x, z, key, extract, gen));
            }
        }

        if (this.chunks.size() > MAX_CACHED) {
            int keep = radius + 8;
            this.chunks.keySet().removeIf(k -> Math.abs(ChunkPos.getX(k) - cx) > keep || Math.abs(ChunkPos.getZ(k) - cz) > keep);
            this.requested.removeIf(k -> !this.chunks.containsKey(k));
        }
    }

    private void load(RegionReader r, int cx, int cz, long key, Set<String> extract, int gen) {
        if (gen == this.generation.get()) {
            SeedWorld.Ref ref;
            try {
                CompoundTag tag = r.read(cx, cz);
                if (tag == null) {
                    ref = SeedWorld.Ref.MISSING;
                } else {
                    List<RegionReader.Found> found = new ArrayList<>();
                    if (RegionReader.decorated(tag)) {
                        RegionReader.collect(RegionReader.sections(tag), cx, cz, extract, found);
                    }

                    List<RegionReader.Structure> starts = new ArrayList<>();
                    RegionReader.structures(tag, starts);
                    ref = new SeedWorld.Ref(found, starts);
                }
            } catch (IOException | RuntimeException var11) {
                ref = SeedWorld.Ref.MISSING;
            }

            if (gen == this.generation.get()) {
                this.chunks.put(key, ref);
            }
        }
    }

    private Block block(String name) {
        return this.blockByName.computeIfAbsent(name, n -> {
            Identifier id = Identifier.tryParse(n);
            return id != null && BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.getValue(id) : Blocks.AIR;
        });
    }

    static int colorOf(String name) {
        if (name.contains("diamond")) {
            return 0xFF4AEAFF;
        } else if (name.contains("debris")) {
            return 0xFFB06A4A;
        } else if (name.contains("emerald")) {
            return 0xFF4AFF7A;
        } else if (name.contains("gold")) {
            return 0xFFFFD24A;
        } else if (name.contains("iron")) {
            return 0xFFE8C7A8;
        } else if (name.contains("redstone")) {
            return 0xFFFF4A4A;
        } else if (name.contains("lapis")) {
            return 0xFF4A6BFF;
        } else if (name.contains("copper")) {
            return 0xFFE08A4A;
        } else if (name.contains("coal")) {
            return 0xFF8A8A8A;
        } else if (name.contains("spawner")) {
            return 0xFFB86BFF;
        } else {
            return name.contains("amethyst") ? 0xFFC080FF : 0xFFF2F2F2;
        }
    }

    private static String structureName(String id) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        StringBuilder sb = new StringBuilder();

        for (String word : path.split("_")) {
            if (!word.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append(' ');
                }

                sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }

        return sb.toString();
    }

    private static boolean isSmall(String id) {
        return id.contains("mineshaft") || id.contains("ruined_portal") || id.contains("shipwreck") || id.contains("ocean_ruin") || id.contains("buried_treasure");
    }

    private static int structureColor(String id) {
        if (id.contains("ancient_city")) {
            return 0xFF4AD7FF;
        } else if (id.contains("trial_chambers")) {
            return 0xFFFF9A3C;
        } else if (id.contains("stronghold")) {
            return 0xFFB86BFF;
        } else {
            return id.contains("mansion") ? 0xFFB06A4A : 0xFFF2F2F2;
        }
    }

    private void rebuild(Vec3 camera, Set<String> wanted) {
        this.targets.clear();
        this.marks.clear();
        int cx = (int)Math.floor(camera.x) >> 4;
        int cz = (int)Math.floor(camera.z) >> 4;
        double blockMax = this.blockRange.get();
        int blockRadius = (int)Math.ceil(blockMax / 16.0) + 1;
        List<double[]> near = new ArrayList<>();
        List<RegionReader.Found> nearFound = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int dx = -blockRadius; dx <= blockRadius; dx++) {
            for (int dz = -blockRadius; dz <= blockRadius; dz++) {
                SeedWorld.Ref ref = this.chunks.get(ChunkPos.asLong(cx + dx, cz + dz));
                if (ref != null) {
                    boolean loaded = MC.level.getChunkSource().getChunk(cx + dx, cz + dz, ChunkStatus.FULL, false) != null;

                    for (RegionReader.Found f : ref.found()) {
                        if (wanted.contains(f.name())) {
                            double d = camera.distanceToSqr(f.x() + 0.5, f.y() + 0.5, f.z() + 0.5);
                            if (d <= blockMax * blockMax && !(loaded && this.hideMined.get() && MC.level.getBlockState(pos.set(f.x(), f.y(), f.z())).isAir())) {
                                near.add(new double[]{d, nearFound.size()});
                                nearFound.add(f);
                            }
                        }
                    }
                }
            }
        }

        near.sort(Comparator.comparingDouble(a -> a[0]));
        int limit = Math.min(near.size(), this.maxShown.get().intValue());

        for (int i = 0; i < limit; i++) {
            RegionReader.Found f = nearFound.get((int)near.get(i)[1]);
            this.targets.add(new EspModule.Target(new AABB(f.x(), f.y(), f.z(), f.x() + 1, f.y() + 1, f.z() + 1).deflate(0.05), colorOf(f.name()), null, this.block(f.name()).getName().getString()));
        }

        if (this.structures.get()) {
            double max = this.structureRange.get();
            int radius = (int)Math.ceil(max / 16.0) + 1;

            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    SeedWorld.Ref ref = this.chunks.get(ChunkPos.asLong(cx + dx, cz + dz));
                    if (ref != null) {
                        for (RegionReader.Structure s : ref.structures()) {
                            if (!this.small.get() && isSmall(s.id())) {
                                continue;
                            }

                            int[] b = s.box();
                            AABB box = new AABB(b[0], b[1], b[2], b[3] + 1, b[4] + 1, b[5] + 1);
                            Vec3 centre = box.getCenter();
                            if (centre.distanceToSqr(camera) <= max * max) {
                                int color = structureColor(s.id());
                                this.targets.add(new EspModule.Target(box, color, s, structureName(s.id())));
                                this.marks.add(new SeedWorld.Mark(new Vec3(centre.x, box.maxY + 1.0, centre.z), structureName(s.id()), color));
                            }
                        }
                    }
                }
            }
        }

        this.setCount(this.targets.size());
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && this.labels.get() && !this.marks.isEmpty() && !MC.options.hideGui && MC.screen == null && MC.player != null) {
            Vec3 me = MC.player.position();

            for (SeedWorld.Mark m : this.marks) {
                LeakFinder.drawTag(g, m.at(), m.name() + " · " + Math.round(Math.sqrt(m.at().distanceToSqr(me))) + "m", m.color());
            }
        }
    }

    static boolean ground(String name) {
        return DiffRules.isGround(name);
    }

    /** Height of the top natural ground block in each column (players' builds, trees and water are skipped), or MIN_VALUE. */
    private static int[] groundHeights(LevelChunk chunk, Map<Block, Boolean> cache) {
        int[] top = new int[256];
        Arrays.fill(top, Integer.MIN_VALUE);
        LevelChunkSection[] sections = chunk.getSections();
        int left = 256;

        for (int i = sections.length - 1; i >= 0 && left > 0; i--) {
            LevelChunkSection section = sections[i];
            if (!section.hasOnlyAir()) {
                int baseY = MC.level.getSectionYFromSectionIndex(i) << 4;

                for (int c = 0; c < 256; c++) {
                    if (top[c] == Integer.MIN_VALUE) {
                        for (int y = 15; y >= 0; y--) {
                            BlockState state = section.getBlockState(c & 15, y, c >> 4);
                            if (cache.computeIfAbsent(state.getBlock(), b -> ground(BuiltInRegistries.BLOCK.getKey(b).toString()))) {
                                top[c] = baseY + y;
                                left--;
                                break;
                            }
                        }
                    }
                }
            }
        }

        return top;
    }

    private static int[] groundHeights(List<RegionReader.Section> sections) {
        int[] top = new int[256];
        Arrays.fill(top, Integer.MIN_VALUE);
        List<RegionReader.Section> sorted = new ArrayList<>(sections);
        sorted.sort(Comparator.comparingInt(RegionReader.Section::y).reversed());

        for (RegionReader.Section s : sorted) {
            boolean any = false;

            for (String name : s.palette()) {
                any |= ground(name);
            }

            if (any) {
                for (int c = 0; c < 256; c++) {
                    if (top[c] == Integer.MIN_VALUE) {
                        for (int y = 15; y >= 0; y--) {
                            if (ground(s.at(c & 15, y, c >> 4))) {
                                top[c] = (s.y() << 4) + y;
                                break;
                            }
                        }
                    }
                }
            }
        }

        return top;
    }

    private void check() {
        RegionReader r = this.reader;
        if (MC.level == null || MC.player == null) {
            return;
        }

        if (r == null) {
            this.tell(this.isActive() ? Lang.t("Set Seed world to the folder name of your seed world first") : Lang.t("Turn Seed World on first"));
            return;
        }

        ChunkPos center = MC.player.chunkPosition();
        List<long[]> loaded = new ArrayList<>();
        int radius = MC.options.getEffectiveRenderDistance();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (MC.level.getChunkSource().getChunk(center.x + dx, center.z + dz, ChunkStatus.FULL, false) != null) {
                    loaded.add(new long[]{dx * dx + dz * dz, ChunkPos.asLong(center.x + dx, center.z + dz)});
                }
            }
        }

        loaded.sort(Comparator.comparingLong(a -> a[0]));
        Map<Long, int[]> client = new HashMap<>();
        Map<Block, Boolean> cache = new IdentityHashMap<>();

        for (long[] l : loaded.subList(0, Math.min(64, loaded.size()))) {
            LevelChunk chunk = MC.level.getChunkSource().getChunk(ChunkPos.getX(l[1]), ChunkPos.getZ(l[1]), ChunkStatus.FULL, false);
            if (chunk != null) {
                client.put(l[1], groundHeights(chunk, cache));
            }
        }

        this.tell(Lang.f("Comparing %d chunks with the seed world...", client.size()));
        this.io.execute(() -> {
            int columns = 0;
            int matching = 0;
            int compared = 0;
            int missing = 0;

            for (Map.Entry<Long, int[]> e : client.entrySet()) {
                CompoundTag tag;
                try {
                    tag = r.read(ChunkPos.getX(e.getKey()), ChunkPos.getZ(e.getKey()));
                } catch (IOException | RuntimeException var13) {
                    tag = null;
                }

                if (tag == null) {
                    missing++;
                } else {
                    compared++;
                    int[] seed = groundHeights(RegionReader.sections(tag));
                    int[] real = e.getValue();

                    for (int c = 0; c < 256; c++) {
                        if (seed[c] != Integer.MIN_VALUE && real[c] != Integer.MIN_VALUE) {
                            columns++;
                            if (Math.abs(seed[c] - real[c]) <= 1) {
                                matching++;
                            }
                        }
                    }
                }
            }

            int fColumns = columns;
            int fMatching = matching;
            int fCompared = compared;
            int fMissing = missing;
            MC.execute(() -> this.report(fColumns, fMatching, fCompared, fMissing));
        });
    }

    private void report(int columns, int matching, int compared, int missing) {
        if (compared == 0 || columns == 0) {
            this.tell(Lang.t("Nothing to compare: the seed world has none of the loaded chunks. Open it and fly over this area first."));
            return;
        }

        int pct = Math.round(100.0F * matching / columns);
        this.tell(Lang.f("%d%% of %d ground columns match the seed world (%d chunks compared).", pct, columns, compared));
        if (missing > 0) {
            this.tell(Lang.f("%d loaded chunks are not in the seed world yet: open it and fly over this area to add them.", missing));
        }

        if (pct >= 85) {
            this.tell(Lang.t("It matches: what Seed World shows here is the real layout."));
        } else if (pct >= 50) {
            this.tell(Lang.t("It partly matches: the ground was changed a lot here, or part of the world was made by another version."));
        } else {
            this.tell(Lang.t("It does not match: wrong world, another seed, or another Minecraft version."));
        }
    }

    @Override
    public String info() {
        return this.reader == null ? Lang.t("no world") : String.valueOf(this.targets.size());
    }
}

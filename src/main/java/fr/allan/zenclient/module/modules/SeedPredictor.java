package fr.allan.zenclient.module.modules;

import com.mojang.logging.LogUtils;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.mixin.BiomeManagerAccessor;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.SeedSim;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/**
 * Predicts where ores are from the world seed alone: SeedSim replays vanilla world generation for the chunks around
 * the (Freecam) camera on background threads, and the blocks you asked for are marked like an ESP.
 */
public class SeedPredictor extends EspModule {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int MAX_PENDING = 12;
    private static final int LABELS = 6;
    private final Setting.Text seed = this.add(
        new Setting.Text(
            "Seed",
            "Click and type the server's world seed (the number, or the text it came from), or use /predictseed <seed> in chat. Empty in singleplayer: that world's seed",
            ""
        ) {
            @Override
            public String display() {
                return this.get().trim().isEmpty() ? Lang.t("click to type") : super.display();
            }
        }
    );
    private final Setting.BlockList blocks = this.add(
        new Setting.BlockList(
            "Blocks to find",
            "What to predict (click to edit): only the blocks picked here are shown. Deep ores are the deepslate kind (Deepslate Diamond Ore), a block of its own",
            "minecraft:diamond_ore",
            "minecraft:deepslate_diamond_ore",
            "minecraft:ancient_debris"
        )
    );
    private final Setting.Number range = this.add(
        new Setting.Number("Range", "Predict blocks up to this far from the camera (blocks)", 64.0, 16.0, 192.0).curved(2.0)
    );
    private final Setting.Number maxShown = this.add(new Setting.Number("Max blocks shown", "Most blocks marked at once, nearest first", 600.0, 50.0, 5000.0).curved(2.0));
    private final Setting.Bool caves = this.add(
        new Setting.Bool(
            "Simulate caves",
            "Rebuild the seed's caves, water, lava and bedrock, so ores the game could not have placed there are left out and the next veins stay exact (more CPU)",
            true
        )
    );
    private final Setting.Bool hideMined = this.add(
        new Setting.Bool("Hide mined", "Skip blocks the loaded world shows as air: dug out already, or a cave the prediction missed", true)
    );
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Name the nearest veins and how far they are", true));
    private final Setting.Action check = this.add(
        new Setting.Action("Check seed", "Tell whether this is the server's seed: compares the biomes around you, and the seed hash the server sent", this::check)
    );
    private final Setting.Action nearest = this.add(new Setting.Action("Nearest in chat", "Write where the 5 nearest veins are in chat", this::nearest));
    private final Setting.Action oreTest = this.add(
        new Setting.Action("Ore test", "Compare the predicted ores with the chunks that are loaded around you and say how many match", this::oreTest)
    );
    private final Map<Long, List<SeedSim.Found>> results = new ConcurrentHashMap<>();
    private final Set<Long> queued = ConcurrentHashMap.newKeySet();
    private final AtomicInteger pending = new AtomicInteger();
    private final AtomicInteger generation = new AtomicInteger();
    private final Set<String> told = new HashSet<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private List<SeedPredictor.Vein> veins = List.of();
    private ExecutorService worker;
    private ExecutorService pool;
    private volatile SeedSim sim;
    private volatile String status = "";
    private String simKey = "";
    private Set<String> wantedNames;
    // What the simulation records, and what of it is shown (exactly the picked blocks). Taking a block out of the list
    // only hides it; adding one records again.
    private Set<Block> wanted = Set.of();
    private Set<Block> shown = Set.of();
    private int[] offsets = new int[0];
    private int offsetRadius = -1;
    private long ticks;

    public SeedPredictor() {
        super("Seed Predictor", "Type the server's world seed and the blocks you want: it works out where the seed puts them, even where the server hides them.");
    }

    /** Blocks of one vein that are shown, for labels and the chat list. */
    private record Vein(Vec3 center, Block block, int count, double distance) {
    }

    private void tell(String text) {
        if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Seed Predictor] " + text), false);
        }
    }

    private void tellOnce(String key, String text) {
        if (this.told.add(key)) {
            this.tell(text);
        }
    }

    /** The typed seed, or in singleplayer (nothing typed) the world's own. */
    public OptionalLong seedValue() {
        OptionalLong typed = WorldOptions.parseSeed(this.seed.get());
        if (typed.isPresent()) {
            return typed;
        }

        IntegratedServer server = MC.getSingleplayerServer();
        return server != null ? OptionalLong.of(server.overworld().getSeed()) : OptionalLong.empty();
    }

    // Once per session: a chat line whose link puts "/predictseed " in the chat box, ready to type
    private void askForSeed() {
        if (MC.player != null && this.told.add("seed")) {
            MutableComponent link = Component.literal(Lang.t("[click here to type it]"))
                .withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true).withClickEvent(new ClickEvent.SuggestCommand("/predictseed ")));
            MC.player
                .displayClientMessage(
                    Component.literal("[Seed Predictor] " + Lang.t("Type the server's world seed in Seed, or in chat with /predictseed <seed>") + " ").append(link), false
                );
        }
    }

    /** /predictseed: sets Seed and switches the module on. */
    public void typeSeed(String text) {
        String value = text.trim();
        OptionalLong parsed = WorldOptions.parseSeed(value);
        if (parsed.isEmpty()) {
            this.tell(Lang.f("Seed is %s. To change it: /predictseed <seed>", this.seed.get().isBlank() ? Lang.t("not set") : this.seed.get()));
            return;
        }

        this.seed.set(value);
        if (!this.isActive()) {
            this.setActive(true);
        }

        Config.save();
        // A text seed becomes a number the way the game does it (its hash)
        String number = String.valueOf(parsed.getAsLong());
        this.tell(number.equals(value) ? Lang.f("Seed set to %s", value) : Lang.f("Seed set to %s (number %s)", value, number));
    }

    private void threads() {
        if (this.worker == null) {
            this.worker = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "ZenClient Seed Predictor");
                t.setDaemon(true);
                t.setPriority(Thread.NORM_PRIORITY - 1);
                return t;
            });
        }

        if (this.pool == null) {
            int n = Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() / 4));
            AtomicInteger id = new AtomicInteger();
            this.pool = Executors.newFixedThreadPool(n, r -> {
                Thread t = new Thread(r, "ZenClient Seed Terrain " + id.incrementAndGet());
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY + 1);
                return t;
            });
        }
    }

    private void clear() {
        this.generation.incrementAndGet();
        SeedSim old = this.sim;
        if (old != null) {
            old.close();
        }

        this.sim = null;
        this.results.clear();
        this.queued.clear();
        this.targets.clear();
        this.veins = List.of();
        this.wantedNames = null;
        this.wanted = Set.of();
        this.shown = Set.of();
        this.setCount(0);
    }

    @Override
    public void onDisable() {
        this.clear();
        this.simKey = "";
        this.status = "";
        this.told.clear();
        if (this.worker != null) {
            this.worker.shutdown();
            this.worker = null;
        }

        if (this.pool != null) {
            this.pool.shutdown();
            this.pool = null;
        }
    }

    private void restart(long seedValue, ResourceKey<Level> level, boolean terrain) {
        this.clear();
        this.threads();
        int gen = this.generation.get();
        RegistryAccess access = MC.level.registryAccess();
        ExecutorService terrainPool = this.pool;
        this.status = Lang.t("loading");
        this.worker.execute(() -> {
            if (gen == this.generation.get()) {
                try {
                    long start = System.nanoTime();
                    SeedSim s = SeedSim.create(seedValue, level, terrain, access, terrainPool);
                    if (gen != this.generation.get()) {
                        if (s != null) {
                            s.close();
                        }

                        return;
                    }

                    if (s == null) {
                        this.status = "-";
                        MC.execute(() -> this.tellOnce("dim|" + level.identifier(), Lang.t("This dimension has no ores the seed can predict")));
                        return;
                    }

                    LOG.info("Seed Predictor ready for {} in {} ms", level.identifier(), (System.nanoTime() - start) / 1000000L);
                    if (!s.unsupported().isEmpty()) {
                        LOG.warn("Seed Predictor left out: {}", s.unsupported());
                    }

                    this.sim = s;
                    this.status = "";
                } catch (Throwable e) {
                    LOG.error("Seed Predictor could not start", e);
                    this.status = Lang.t("error");
                    MC.execute(() -> this.tell(Lang.f("Could not start: %s", e)));
                }
            }
        });
    }

    @Override
    public void onTick() {
        if (MC.level == null || MC.player == null) {
            return;
        }

        if (this.ticks++ % 10L != 0L) {
            return;
        }

        OptionalLong seedValue = this.seedValue();
        if (seedValue.isEmpty()) {
            if (!this.simKey.isEmpty()) {
                this.clear();
                this.simKey = "";
            }

            this.status = Lang.t("no seed");
            this.askForSeed();
            return;
        }

        ResourceKey<Level> level = MC.level.dimension();
        String key = seedValue.getAsLong() + "|" + level.identifier() + "|" + this.caves.get();
        if (!key.equals(this.simKey)) {
            this.simKey = key;
            this.restart(seedValue.getAsLong(), level, this.caves.get());
            return;
        }

        SeedSim s = this.sim;
        if (s != null) {
            this.updateWanted(s, level);
            Vec3 camera = MC.gameRenderer.getMainCamera().position();
            this.request(s, camera);
            this.rebuild(camera);
        }
    }

    private void updateWanted(SeedSim s, ResourceKey<Level> level) {
        Set<String> names = this.blocks.get();
        if (!names.equals(this.wantedNames)) {
            this.wantedNames = Set.copyOf(names);
            Set<Block> base = new HashSet<>();

            for (String name : names) {
                Identifier id = Identifier.tryParse(name);
                Block block = id != null && BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.getValue(id) : null;
                if (block != null && s.predictable().contains(block)) {
                    base.add(block);
                } else {
                    String label = block != null ? block.getName().getString() : name;
                    this.tellOnce(
                        level.identifier() + "|" + name,
                        Lang.f("%s is not made by any ore here, so the seed cannot place it (ores, gravel, tuff... and with Simulate caves the big iron and copper veins)", label)
                    );
                }
            }

            this.shown = Set.copyOf(base);
            if (!this.wanted.containsAll(this.shown)) {
                this.wanted = this.shown;
                this.generation.incrementAndGet();
                this.results.clear();
                this.queued.clear();
                this.worker.execute(s::resetDecorations);
            }
        }
    }

    private int radiusChunks() {
        return (int)Math.ceil(this.range.get() / 16.0) + 1;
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

    // Nearest chunks first, a few at a time so moving around keeps the closest ones coming first
    private void request(SeedSim s, Vec3 camera) {
        int radius = this.radiusChunks();
        if (radius != this.offsetRadius) {
            this.buildOffsets(radius);
        }

        int cx = (int)Math.floor(camera.x) >> 4;
        int cz = (int)Math.floor(camera.z) >> 4;
        int gen = this.generation.get();
        Set<Block> want = this.wanted;
        if (!want.isEmpty()) {
            for (int i = 0; i < this.offsets.length && this.pending.get() < MAX_PENDING; i += 2) {
                int x = cx + this.offsets[i];
                int z = cz + this.offsets[i + 1];
                long key = ChunkPos.asLong(x, z);
                if (!this.results.containsKey(key) && this.queued.add(key)) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            s.prefetch(x + dx, z + dz);
                        }
                    }

                    this.pending.incrementAndGet();
                    this.worker.execute(() -> this.decorate(s, x, z, key, want, gen));
                }
            }
        }

        int keep = radius + 3;
        List<Long> far = new ArrayList<>();

        for (Long k : this.results.keySet()) {
            if (Math.abs(ChunkPos.getX(k) - cx) > keep || Math.abs(ChunkPos.getZ(k) - cz) > keep) {
                far.add(k);
            }
        }

        if (!far.isEmpty()) {
            far.forEach(this.results::remove);
            this.worker.execute(() -> far.forEach(s::forget));
        }

        s.trim(cx, cz, radius + 4);
    }

    private void decorate(SeedSim s, int x, int z, long key, Set<Block> want, int gen) {
        try {
            if (gen == this.generation.get() && s == this.sim) {
                List<SeedSim.Found> found;
                try {
                    found = s.decorate(x, z, want);
                } catch (Throwable e) {
                    if (this.told.add("crash")) {
                        LOG.error("Seed Predictor failed on chunk {} {}", x, z, e);
                    }

                    found = List.of();
                }

                if (gen == this.generation.get()) {
                    this.results.put(key, found);
                    this.queued.remove(key);
                }
            }
        } finally {
            this.pending.decrementAndGet();
        }
    }

    private void rebuild(Vec3 camera) {
        int cx = (int)Math.floor(camera.x) >> 4;
        int cz = (int)Math.floor(camera.z) >> 4;
        int radius = this.radiusChunks();
        double max = this.range.get();
        List<SeedSim.Found> near = new ArrayList<>();
        Map<SeedSim.Found, Double> distance = new HashMap<>();
        Map<Long, Boolean> loaded = new HashMap<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean hide = this.hideMined.get();
        Set<Block> show = this.shown;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                List<SeedSim.Found> list = this.results.get(ChunkPos.asLong(cx + dx, cz + dz));
                if (list != null) {
                    for (SeedSim.Found f : list) {
                        double d = camera.distanceToSqr(f.x() + 0.5, f.y() + 0.5, f.z() + 0.5);
                        if (show.contains(f.block()) && d <= max * max && !(hide && this.mined(f, loaded, pos))) {
                            near.add(f);
                            distance.put(f, d);
                        }
                    }
                }
            }
        }

        near.sort(Comparator.comparingDouble(distance::get));
        int limit = Math.min(near.size(), this.maxShown.get().intValue());
        this.targets.clear();
        Map<Integer, List<SeedSim.Found>> byVein = new LinkedHashMap<>();

        for (int i = 0; i < limit; i++) {
            SeedSim.Found f = near.get(i);
            int color = SeedWorld.colorOf(BuiltInRegistries.BLOCK.getKey(f.block()).toString());
            this.targets.add(new EspModule.Target(new AABB(f.x(), f.y(), f.z(), f.x() + 1, f.y() + 1, f.z() + 1).deflate(0.05), color, null, f.block().getName().getString()));
            byVein.computeIfAbsent(f.vein(), v -> new ArrayList<>()).add(f);
        }

        List<SeedPredictor.Vein> list = new ArrayList<>();

        for (List<SeedSim.Found> blocksOfVein : byVein.values()) {
            double x = 0.0;
            double y = 0.0;
            double z = 0.0;

            for (SeedSim.Found f : blocksOfVein) {
                x += f.x() + 0.5;
                y += f.y() + 0.5;
                z += f.z() + 0.5;
            }

            int n = blocksOfVein.size();
            Vec3 center = new Vec3(x / n, y / n, z / n);
            list.add(new SeedPredictor.Vein(center, blocksOfVein.get(0).block(), n, Math.sqrt(center.distanceToSqr(camera))));
        }

        list.sort(Comparator.comparingDouble(SeedPredictor.Vein::distance));
        this.veins = list;
        this.setCount(this.targets.size());
    }

    private boolean mined(SeedSim.Found f, Map<Long, Boolean> loaded, BlockPos.MutableBlockPos pos) {
        int x = f.x() >> 4;
        int z = f.z() >> 4;
        boolean isLoaded = loaded.computeIfAbsent(ChunkPos.asLong(x, z), k -> MC.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null);
        return isLoaded && MC.level.getBlockState(pos.set(f.x(), f.y(), f.z())).isAir();
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && this.labels.get() && !MC.options.hideGui && MC.screen == null && MC.player != null) {
            List<SeedPredictor.Vein> list = this.veins;

            for (int i = 0; i < Math.min(LABELS, list.size()); i++) {
                SeedPredictor.Vein v = list.get(i);
                String count = v.count() > 1 ? " x" + v.count() : "";
                int color = SeedWorld.colorOf(BuiltInRegistries.BLOCK.getKey(v.block()).toString());
                LeakFinder.drawTag(g, v.center().add(0.0, 0.9, 0.0), v.block().getName().getString() + count + " · " + Math.round(v.distance()) + "m", color);
            }
        }
    }

    private void nearest() {
        if (MC.player == null) {
            return;
        }

        List<SeedPredictor.Vein> list = this.veins;
        if (!this.isActive() || list.isEmpty()) {
            this.tell(this.isActive() ? Lang.t("Nothing predicted near you yet") : Lang.t("Turn Seed Predictor on first"));
            return;
        }

        for (int i = 0; i < Math.min(5, list.size()); i++) {
            SeedPredictor.Vein v = list.get(i);
            this.tell(
                Lang.f(
                    "%s x%d at %d %d %d (%d m)",
                    v.block().getName().getString(),
                    v.count(),
                    (int)Math.floor(v.center().x),
                    (int)Math.floor(v.center().y),
                    (int)Math.floor(v.center().z),
                    Math.round(v.distance())
                )
            );
        }
    }

    private void check() {
        if (MC.level == null || MC.player == null) {
            return;
        }

        OptionalLong seedValue = this.seedValue();
        if (seedValue.isEmpty()) {
            this.told.remove("seed");
            this.askForSeed();
            return;
        }

        SeedSim s = this.sim;
        if (s == null || s.seed != seedValue.getAsLong()) {
            this.tell(this.isActive() ? Lang.t("Still loading the seed, try again in a few seconds") : Lang.t("Turn Seed Predictor on first"));
            return;
        }

        boolean hashMatches = fr.allan.zenclient.late.Access.of(BiomeManagerAccessor.class, MC.level.getBiomeManager()).zenclient$zoomSeed() == BiomeManager.obfuscateSeed(s.seed);
        // The biomes the server sent with the loaded chunks, against the seed's
        List<int[]> points = new ArrayList<>();
        List<String> real = new ArrayList<>();
        ChunkPos center = MC.player.chunkPosition();
        int radius = Math.min(6, MC.options.getEffectiveRenderDistance());
        int[] heights = s.level == Level.NETHER ? new int[]{32, 64, 96} : new int[]{-40, 0, 64};

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                LevelChunk chunk = MC.level.getChunkSource().getChunk(center.x + dx, center.z + dz, ChunkStatus.FULL, false);
                if (chunk != null) {
                    for (int y : heights) {
                        for (int q = 0; q < 4; q++) {
                            int qx = (chunk.getPos().x << 2) + (q & 1) * 2 + 1;
                            int qz = (chunk.getPos().z << 2) + (q >> 1) * 2 + 1;
                            int qy = y >> 2;
                            points.add(new int[]{qx, qy, qz});
                            real.add(chunk.getNoiseBiome(qx, qy, qz).unwrapKey().map(k -> k.identifier().toString()).orElse("?"));
                        }
                    }
                }
            }
        }

        if (points.isEmpty()) {
            this.tell(Lang.t("No loaded chunks to compare yet"));
            return;
        }

        this.threads();
        this.worker.execute(() -> {
            int same = 0;

            for (int i = 0; i < points.size(); i++) {
                int[] p = points.get(i);
                String predicted = s.biomeAt(p[0], p[1], p[2]).unwrapKey().map(k -> k.identifier().toString()).orElse("!");
                if (predicted.equals(real.get(i))) {
                    same++;
                }
            }

            int pct = Math.round(100.0F * same / points.size());
            MC.execute(() -> this.report(pct, hashMatches));
        });
    }

    /** Checks the prediction against the real chunks around the player: of the ores it placed, how many are there, and how many real ones it had. */
    private void oreTest() {
        if (MC.level == null || MC.player == null) {
            return;
        }

        if (!this.isActive() || this.sim == null) {
            this.tell(Lang.t("Turn Seed Predictor on first"));
            return;
        }

        Set<Block> show = this.shown;
        if (show.isEmpty()) {
            this.tell(Lang.t("Pick at least one block to find first"));
            return;
        }

        ChunkPos center = MC.player.chunkPosition();
        int radius = Math.min(3, MC.options.getEffectiveRenderDistance());
        int chunks = 0;
        int hit = 0;
        int other = 0;
        int dug = 0;
        int real = 0;
        int realPredicted = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int cx = center.x + dx;
                int cz = center.z + dz;
                List<SeedSim.Found> list = this.results.get(ChunkPos.asLong(cx, cz));
                LevelChunk chunk = MC.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (list == null || chunk == null) {
                    continue;
                }

                chunks++;
                Set<Long> predicted = new HashSet<>();
                for (SeedSim.Found f : list) {
                    if (!show.contains(f.block())) {
                        continue;
                    }

                    predicted.add(BlockPos.asLong(f.x(), f.y(), f.z()));
                    var state = MC.level.getBlockState(pos.set(f.x(), f.y(), f.z()));
                    if (state.is(f.block())) {
                        hit++;
                    } else if (state.isAir()) {
                        dug++;
                    } else {
                        other++;
                    }
                }

                var sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    var section = sections[i];
                    if (section == null || section.hasOnlyAir() || !section.maybeHas(st -> show.contains(st.getBlock()))) {
                        continue;
                    }

                    int baseY = (chunk.getMinSectionY() + i) << 4;
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                if (show.contains(section.getBlockState(x, y, z).getBlock())) {
                                    real++;
                                    if (predicted.contains(BlockPos.asLong((cx << 4) + x, baseY + y, (cz << 4) + z))) {
                                        realPredicted++;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (chunks == 0) {
            this.tell(Lang.t("No chunk with a finished prediction yet: wait a few seconds and try again"));
            return;
        }

        int judged = hit + other;
        this.tell(Lang.f("Ore test over %d chunks around you:", chunks));
        if (judged == 0) {
            this.tell(Lang.t("The prediction put no ore where there is solid ground to check."));
        } else {
            this.tell(Lang.f("Predicted ores that are really there: %d of %d (%d%%)", hit, judged, Math.round(100.0F * hit / judged)));
        }

        if (dug > 0) {
            this.tell(Lang.f("%d more predicted spots are air (mined, a cave, or hidden by the server): not counted", dug));
        }

        if (real == 0) {
            this.tell(Lang.t("No real ore of these blocks is loaded here (a server that hides ores shows none)."));
        } else {
            this.tell(Lang.f("Real ores the prediction had: %d of %d (%d%%)", realPredicted, real, Math.round(100.0F * realPredicted / real)));
        }

        if (judged >= 10 && hit * 10 >= judged * 9) {
            this.tell(Lang.t("Verdict: the seed and the version match."));
        } else if (judged >= 10 && hit * 2 >= judged) {
            this.tell(Lang.t("Verdict: partly matching. Try Simulate caves, or the server changed its world generation."));
        } else if (judged >= 10) {
            this.tell(Lang.t("Verdict: does not match. Wrong seed, another version, or ores hidden by the server."));
        } else {
            this.tell(Lang.t("Too few ores to tell: try near a spot with more of them."));
        }
    }

    private void report(int pct, boolean hashMatches) {
        if (pct >= 90) {
            this.tell(Lang.f("The seed matches: %d%% of the biomes around you are the seed's.", pct));
        } else if (pct >= 50) {
            this.tell(
                Lang.f(
                    "It partly matches (%d%% of the biomes): the seed is likely right but the server changed its world generation, or this part was made by another Minecraft version.",
                    pct
                )
            );
        } else {
            this.tell(Lang.f("The seed does not match (%d%% of the biomes): wrong seed, or the server makes its world another way.", pct));
        }

        this.tell(
            hashMatches
                ? Lang.t("The seed hash the server sent matches too.")
                : Lang.t("The seed hash the server sent is different (many servers hide it, so the biomes are what counts).")
        );
    }

    @Override
    public String info() {
        if (this.sim == null) {
            return this.status;
        } else {
            return this.targets.size() + (this.pending.get() > 0 ? "…" : "");
        }
    }
}

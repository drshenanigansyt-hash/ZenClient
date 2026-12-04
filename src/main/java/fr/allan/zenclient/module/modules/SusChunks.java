package fr.allan.zenclient.module.modules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.BaseFinderScreen;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.ChunkQueue;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.scan.SusLearning;
import fr.allan.zenclient.module.scan.SusScanner;
import fr.allan.zenclient.module.scan.SusSignals;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelData.RespawnData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

public class SusChunks extends EspModule {
    private static final Gson GSON = new GsonBuilder().create();
    private static final Logger LOG = LogUtils.getLogger();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "ZenClient Sus Chunks save");
        thread.setDaemon(true);
        return thread;
    });
    private static final int MINE_SECONDS = 30;
    private static final int KEEP_SECONDS = 15;
    private static final int AREA_GAP = 2;
    private static final int AREA_MIN = 4;
    private static final double NEAR_SPAWNER = 24.0;
    private static final int SPOT_COLOR = -4165377;
    private static final int AREA_COLOR = -12525313;
    private static final long RESCAN_TICKS = 600L;
    private static final long BUDGET_NANOS = 750000L;
    private static final int LABELS_MAX = 24;
    private final Setting.Number minScore = this.add(
        new Setting.Number(
            "Min score", "Mark chunks that score at least this much (4 grown kelp, 1 activated spawner or 2 listed blocks is 10)", 10.0, 3.0, 60.0
        )
    );
    private final Setting.Number range = this.add(
        new Setting.Number("Range", "Scan and show chunks up to this far (blocks; you can only scan what is loaded)", 512.0, 64.0, 4096.0).curved(2.0)
    );
    private final Setting.Bool growth = this.add(
        new Setting.Bool("Plant growth", "Grown kelp, ticked sugar cane and cactus: plants only grow while a player is near", true)
    );
    private final Setting.Bool placed = this.add(
        new Setting.Bool("Placed blocks", "Rotated deepslate and blocks on the Nether roof: world generation never makes those", true)
    );
    private final Setting.Bool leaves = this.add(
        new Setting.Bool("Placed leaves", "Persistent leaves with no log nearby (hedges, leaf walls); trees never count, even pasted ones", true)
    );
    private final Setting.Bool surface = this.add(
        new Setting.Bool("Surface traces", "Bee nests with honey, picked berry bushes, planted saplings, looted End ships: all visible from the air", true)
    );
    private final Setting.Bool farms = this.add(
        new Setting.Bool("Farms", "Kelp cut flat under the surface, 30+ vines not hanging from a tree, bamboo stacked taller than 16", true)
    );
    private final Setting.Bool spawners = this.add(
        new Setting.Bool("Activated spawners", "Spawners whose countdown moved: someone came within 16 blocks", true)
    );
    private final Setting.BlockList listed = this.add(
        new Setting.BlockList(
            "Sus blocks",
            "Blocks that make a chunk sus, like a block list config (click to edit); the default ones are in no vanilla structure",
            "minecraft:scaffolding",
            "minecraft:respawn_anchor",
            "minecraft:crafter",
            "minecraft:observer",
            "minecraft:piston",
            "minecraft:slime_block",
            "minecraft:honey_block",
            "minecraft:lodestone",
            "minecraft:beacon",
            "minecraft:enchanting_table",
            "minecraft:anvil",
            "minecraft:chipped_anvil",
            "minecraft:netherite_block",
            "minecraft:emerald_block",
            "minecraft:jukebox",
            "minecraft:dropper",
            "minecraft:shulker_box",
            "minecraft:white_shulker_box",
            "minecraft:light_gray_shulker_box",
            "minecraft:gray_shulker_box",
            "minecraft:black_shulker_box",
            "minecraft:brown_shulker_box",
            "minecraft:red_shulker_box",
            "minecraft:orange_shulker_box",
            "minecraft:yellow_shulker_box",
            "minecraft:lime_shulker_box",
            "minecraft:green_shulker_box",
            "minecraft:cyan_shulker_box",
            "minecraft:light_blue_shulker_box",
            "minecraft:blue_shulker_box",
            "minecraft:purple_shulker_box",
            "minecraft:magenta_shulker_box",
            "minecraft:pink_shulker_box"
        )
    );
    private final Setting.Bool learn = this.add(
        new Setting.Bool("Learn the world", "Ignore traces this server's own world generation makes (found in many chunks); Forget all starts over", true)
    );
    private final Setting.Bool areasOn = this.add(
        new Setting.Bool("Areas", "Group nearby chunks with growth and mark their middle: where someone stayed", true)
    );
    private final Setting.Bool ignoreMine = this.add(
        new Setting.Bool(
            "Ignore my chunks", "Do not count growth in chunks you kept loaded yourself for 30 seconds or more (counted even while this is off)", true
        )
    );
    private final Setting.Bool remember = this.add(new Setting.Bool("Remember", "Keep found chunks after you leave, saved per server", true));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Show the score and the reasons above the nearest found chunks", true));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell you when chunks or an area are found", true));
    private final Setting.Action openList = this.add(
        new Setting.Action(
            "Open list", "Areas and found chunks: where, how far, and why", () -> MC.setScreen(new BaseFinderScreen(MC.screen, this.listSource()))
        )
    );
    private final Setting.Action report = this.add(
        new Setting.Action("Scan report", "What it has seen so far this session, and what it ignores on this server", this::printReport)
    );
    private final Setting.Action forgetAll = this.add(
        new Setting.Action("Forget all", "Clear the found chunks and what it learned about this server (your own chunks are kept)", this::clearAll)
    );
    private final Map<String, SusChunks.Spot> found = new LinkedHashMap<>();
    private final ChunkQueue chunks = new ChunkQueue();
    private final Map<String, Boolean> verdicts = new HashMap<>();
    private final Set<String> activated = new HashSet<>();
    private final Set<String> nearSpawners = new HashSet<>();
    private final Map<String, Long2IntOpenHashMap> footprint = new HashMap<>();
    private final Set<String> alerted = new HashSet<>();
    private final List<SusChunks.AreaMark> alertedAreas = new ArrayList<>();
    private final List<SusChunks.Spot> pending = new ArrayList<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private final List<SusChunks.Label> labelList = new ArrayList<>();
    private SusChunks.Stats stats = new SusChunks.Stats();
    private final Map<Long, List<Entity>> endFrames = new HashMap<>();
    private final EnumSet<SusSignals.Signal> natural = EnumSet.noneOf(SusSignals.Signal.class);
    private final Set<String> naturalBlocks = new HashSet<>();
    private SusLearning learning = new SusLearning();
    private Set<Block> activeListed = new HashSet<>();
    private int activeListedKey = Integer.MIN_VALUE;
    private int loggedChunks;
    private List<SusChunks.Spot> areaSpots = new ArrayList<>();
    private String loadedWorld = "";
    private String scanDimension = "";
    private String settingsKey = "";
    private boolean dirty;
    private boolean footDirty;
    private boolean areasPrimed;
    private long ticks;
    private long lastSave;
    private long lastFootSave;
    private long lastSlowLog = -10000L;
    private int secondTimer;
    private int backgroundSeconds;
    private String infoText = "0";

    public SusChunks() {
        super("Sus Chunks", "Marks chunks with traces players leave without building: grown kelp, ticked plants, activated spawners, listed blocks...");
    }

    private static String key(String dim, int cx, int cz) {
        return dim + "|" + cx + "|" + cz;
    }

    private String dimension() {
        return MC.level == null ? "" : MC.level.dimension().identifier().toString();
    }

    private Path file(String key) {
        return Config.directory().resolve("sus").resolve(key + ".json");
    }

    private void ensureLoaded() {
        String key = WorldKey.current();
        if (!key.equals(this.loadedWorld)) {
            if ((this.dirty || this.footDirty) && !this.loadedWorld.isEmpty()) {
                this.save(false);
            }

            this.loadedWorld = key;
            this.found.clear();
            this.alerted.clear();
            this.alertedAreas.clear();
            this.chunks.clear();
            this.verdicts.clear();
            this.activated.clear();
            this.nearSpawners.clear();
            this.footprint.clear();
            this.pending.clear();
            this.natural.clear();
            this.naturalBlocks.clear();
            this.activeListedKey = Integer.MIN_VALUE;
            this.stats = new SusChunks.Stats();
            this.learning = new SusLearning();
            this.loggedChunks = 0;
            this.areaSpots = new ArrayList<>();
            this.areasPrimed = false;
            this.dirty = false;
            this.footDirty = false;
            Path f = this.file(key);
            if (Files.exists(f) && (Boolean)this.remember.get()) {
                try {
                    JsonObject root = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                    int version = root.has("version") ? root.get("version").getAsInt() : 1;
                    if (root.has("leavesIgnored") && root.get("leavesIgnored").getAsBoolean()) {
                        this.natural.add(SusSignals.Signal.PLACED_LEAVES);
                    }

                    if (root.has("natural")) {
                        for (JsonElement e : root.getAsJsonArray("natural")) {
                            try {
                                this.natural.add(SusSignals.Signal.valueOf(e.getAsString()));
                            } catch (IllegalArgumentException var19) {
                            }
                        }
                    }

                    if (root.has("naturalBlocks")) {
                        for (JsonElement e : root.getAsJsonArray("naturalBlocks")) {
                            this.naturalBlocks.add(e.getAsString());
                        }
                    }

                    for (JsonElement e : root.getAsJsonArray("spots")) {
                        JsonObject o = e.getAsJsonObject();
                        String dim = o.get("dimension").getAsString();
                        int cx = o.get("cx").getAsInt();
                        int cz = o.get("cz").getAsInt();
                        AABB box = new AABB(
                            o.get("x1").getAsDouble(),
                            o.get("y1").getAsDouble(),
                            o.get("z1").getAsDouble(),
                            o.get("x2").getAsDouble(),
                            o.get("y2").getAsDouble(),
                            o.get("z2").getAsDouble()
                        );
                        String k = key(dim, cx, cz);
                        SusChunks.Spot s = new SusChunks.Spot(
                            dim,
                            cx,
                            cz,
                            o.get("score").getAsDouble(),
                            o.get("reasons").getAsString(),
                            box,
                            o.get("time").getAsLong(),
                            o.get("growth").getAsBoolean()
                        );
                        if (version < 3
                            && (
                                s.reasons.contains(Lang.t("placed leaves"))
                                    || s.reasons.contains(Lang.t("planted saplings"))
                                    || s.reasons.contains(Lang.t("bee nests with honey"))
                                    || s.reasons.contains(Lang.t("bee nest with honey"))
                            )) {
                            this.dirty = true;
                        } else {
                            if (o.has("counts")) {
                                s.counts = new int[SusSignals.Signal.values().length];
                                JsonObject c = o.getAsJsonObject("counts");

                                for (SusSignals.Signal sig : SusSignals.Signal.values()) {
                                    if (c.has(sig.name())) {
                                        s.counts[sig.ordinal()] = c.get(sig.name()).getAsInt();
                                    }
                                }
                            }

                            this.found.put(k, s);
                            this.alerted.add(k);
                        }
                    }

                    for (JsonElement e : root.getAsJsonArray("activated")) {
                        this.activated.add(e.getAsString());
                    }

                    for (JsonElement e : root.getAsJsonArray("near")) {
                        this.nearSpawners.add(e.getAsString());
                    }

                    JsonObject feet = root.getAsJsonObject("footprint");

                    for (String dim : feet.keySet()) {
                        Long2IntOpenHashMap map = new Long2IntOpenHashMap();

                        for (String entry : feet.get(dim).getAsString().split(";")) {
                            String[] p = entry.split(",");
                            if (p.length == 3) {
                                map.put(ChunkPos.asLong(Integer.parseInt(p[0]), Integer.parseInt(p[1])), Integer.parseInt(p[2]));
                            }
                        }

                        this.footprint.put(dim, map);
                    }
                } catch (RuntimeException | IOException var14) {
                    this.found.clear();
                }
            }
        }
    }

    private void save(boolean async) {
        if (!this.loadedWorld.isEmpty() && (Boolean)this.remember.get()) {
            JsonObject root = new JsonObject();
            root.addProperty("version", 3);
            JsonArray array = new JsonArray();

            for (SusChunks.Spot f : this.found.values()) {
                JsonObject o = new JsonObject();
                o.addProperty("dimension", f.dimension);
                o.addProperty("cx", f.cx);
                o.addProperty("cz", f.cz);
                o.addProperty("score", Math.round(f.score * 10.0) / 10.0);
                o.addProperty("reasons", f.reasons);
                o.addProperty("x1", f.box.minX);
                o.addProperty("y1", f.box.minY);
                o.addProperty("z1", f.box.minZ);
                o.addProperty("x2", f.box.maxX);
                o.addProperty("y2", f.box.maxY);
                o.addProperty("z2", f.box.maxZ);
                o.addProperty("time", f.time);
                o.addProperty("growth", f.growth);
                if (f.counts != null) {
                    JsonObject c = new JsonObject();

                    for (SusSignals.Signal sig : SusSignals.Signal.values()) {
                        if (f.counts[sig.ordinal()] > 0) {
                            c.addProperty(sig.name(), f.counts[sig.ordinal()]);
                        }
                    }

                    o.add("counts", c);
                }

                array.add(o);
            }

            root.add("spots", array);
            JsonArray nat = new JsonArray();

            for (SusSignals.Signal s : this.natural) {
                nat.add(s.name());
            }

            root.add("natural", nat);
            JsonArray natBlocks = new JsonArray();

            for (String s : this.naturalBlocks) {
                natBlocks.add(s);
            }

            root.add("naturalBlocks", natBlocks);
            JsonArray act = new JsonArray();

            for (String s : this.activated) {
                act.add(s);
            }

            root.add("activated", act);
            JsonArray near = new JsonArray();

            for (String s : this.nearSpawners) {
                near.add(s);
            }

            root.add("near", near);
            JsonObject feet = new JsonObject();

            for (Entry<String, Long2IntOpenHashMap> e : this.footprint.entrySet()) {
                StringBuilder sb = new StringBuilder();
                ObjectIterator var12 = e.getValue().long2IntEntrySet().iterator();

                while (var12.hasNext()) {
                    it.unimi.dsi.fastutil.longs.Long2IntMap.Entry c = (it.unimi.dsi.fastutil.longs.Long2IntMap.Entry)var12.next();
                    if (c.getIntValue() >= 15) {
                        sb.append(ChunkPos.getX(c.getLongKey()))
                            .append(',')
                            .append(ChunkPos.getZ(c.getLongKey()))
                            .append(',')
                            .append(c.getIntValue())
                            .append(';');
                    }
                }

                feet.addProperty(e.getKey(), sb.toString());
            }

            root.add("footprint", feet);
            String json = GSON.toJson(root);
            Path path = this.file(this.loadedWorld);
            Runnable write = () -> {
                try {
                    Files.createDirectories(path.getParent());
                    Files.writeString(path, json);
                } catch (IOException var3x) {
                }
            };
            if (async) {
                IO.execute(write);
            } else {
                write.run();
            }

            this.dirty = false;
            this.footDirty = false;
        }
    }

    public List<SusChunks.Spot> all() {
        this.ensureLoaded();
        List<SusChunks.Spot> list = new ArrayList<>(this.areaSpots);
        List<SusChunks.Spot> spots = new ArrayList<>();
        double min = (Double)this.minScore.get();

        for (SusChunks.Spot s : this.found.values()) {
            if (s.score >= min) {
                spots.add(s);
            }
        }

        spots.sort((a, b) -> Double.compare(b.score, a.score));
        list.addAll(spots);
        return list;
    }

    public void forget(BaseFinder.Found f) {
        if (f instanceof SusChunks.Spot s && s.area) {
            int x1 = (int)Math.floor(s.box.minX) >> 4;
            int z1 = (int)Math.floor(s.box.minZ) >> 4;
            int x2 = (int)Math.floor(s.box.maxX - 1.0) >> 4;
            int z2 = (int)Math.floor(s.box.maxZ - 1.0) >> 4;
            this.found.values().removeIf(o -> o.dimension.equals(s.dimension) && o.cx >= x1 && o.cx <= x2 && o.cz >= z1 && o.cz <= z2);
            this.areaSpots.remove(s);
        } else {
            this.found.remove(key(f.dimension, f.cx, f.cz));
        }

        this.dirty = true;
        this.save(false);
    }

    private void clearAll() {
        this.ensureLoaded();
        this.found.clear();
        this.areaSpots = new ArrayList<>();
        this.natural.clear();
        this.naturalBlocks.clear();
        this.activeListedKey = Integer.MIN_VALUE;
        this.chunks.rescanAll();
        this.dirty = true;
        this.save(false);
    }

    private BaseFinderScreen.Source listSource() {
        return new BaseFinderScreen.Source() {
            @Override
            public String title() {
                return Lang.t("SUS CHUNKS");
            }

            @Override
            public String name() {
                return "Sus Chunks";
            }

            @Override
            public String emptyText() {
                return Lang.t("Nothing found yet. Travel around with Sus Chunks on.");
            }

            @Override
            public List<? extends BaseFinder.Found> all() {
                return SusChunks.this.all();
            }

            @Override
            public void forget(BaseFinder.Found f) {
                SusChunks.this.forget(f);
            }

            @Override
            public String waypointName(BaseFinder.Found f) {
                return f instanceof SusChunks.Spot s && s.area ? Lang.t("Someone stayed here?") : Lang.f("Sus %d", Math.round(f.score));
            }

            @Override
            public String badge(BaseFinder.Found f) {
                return f instanceof SusChunks.Spot s && s.area
                    ? (s.chunks < 100 ? s.chunks + "c" : String.valueOf(s.chunks))
                    : String.valueOf(Math.round(f.score));
            }

            @Override
            public int badgeColor(BaseFinder.Found f) {
                return f instanceof SusChunks.Spot s && s.area ? -12525313 : SusChunks.this.colorFor(f.score);
            }
        };
    }

    @Override
    public void onReload() {
        if (this.dirty || this.footDirty) {
            this.save(false);
        }

        this.loadedWorld = "";
    }

    @Override
    public void onDisable() {
        if (this.dirty || this.footDirty) {
            this.save(false);
        }

        this.chunks.clear();
        this.targets.clear();
        this.labelList.clear();
    }

    public boolean mine(String dim, int cx, int cz) {
        Long2IntOpenHashMap map = this.footprint.get(dim);
        return map != null && map.get(ChunkPos.asLong(cx, cz)) >= 30;
    }

    private boolean spawnChunk(String dim, int cx, int cz) {
        try {
            RespawnData spawn = MC.level.getLevelData().getRespawnData();
            if (!spawn.dimension().identifier().toString().equals(dim)) {
                return false;
            }

            BlockPos p = spawn.pos();
            return Math.abs((p.getX() >> 4) - cx) <= 3 && Math.abs((p.getZ() >> 4) - cz) <= 3;
        } catch (RuntimeException var6) {
            return false;
        }
    }

    public void backgroundTick() {
        if (MC.level != null && MC.player != null) {
            if (++this.secondTimer >= 20) {
                this.secondTimer = 0;
                this.ensureLoaded();
                String dim = this.dimension();
                int sd = MC.level.getServerSimulationDistance();
                if (sd <= 0) {
                    sd = 10;
                }

                sd = Math.min(sd, 32);
                Long2IntOpenHashMap map = this.footprint.computeIfAbsent(dim, kx -> new Long2IntOpenHashMap());
                if (map.size() < 400000) {
                    ChunkPos c = MC.player.chunkPosition();

                    for (int dx = -sd; dx <= sd; dx++) {
                        for (int dz = -sd; dz <= sd; dz++) {
                            map.addTo(ChunkPos.asLong(c.x + dx, c.z + dz), 1);
                        }
                    }

                    this.footDirty = true;
                }

                ChunkPos c = MC.player.chunkPosition();

                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        LevelChunk chunk = MC.level.getChunkSource().getChunk(c.x + dx, c.z + dz, ChunkStatus.FULL, false);
                        if (chunk != null) {
                            for (BlockEntity be : chunk.getBlockEntities().values()) {
                                if (be instanceof SpawnerBlockEntity && MC.player.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) <= 576.0) {
                                    String k = dim + "|" + be.getBlockPos().asLong();
                                    if (!this.activated.contains(k) && this.nearSpawners.add(k)) {
                                        this.dirty = true;
                                    }
                                }
                            }
                        }
                    }
                }

                if (!this.isActive() && ++this.backgroundSeconds >= 300) {
                    this.backgroundSeconds = 0;
                    if (this.footDirty || this.dirty) {
                        this.save(true);
                    }
                }
            }
        }
    }

    private Boolean judge(String dim, BlockPos pos, int delay) {
        String k = dim + "|" + pos.asLong();
        if (this.activated.contains(k)) {
            return Boolean.TRUE;
        }

        if (this.nearSpawners.contains(k)) {
            return Boolean.FALSE;
        }

        Boolean v = this.verdicts.get(k);
        if (v != null) {
            return v;
        }

        if (MC.player.distanceToSqr(Vec3.atCenterOf(pos)) < 576.0) {
            return null;
        }

        v = SusSignals.spawnerActivated(delay);
        this.verdicts.put(k, v);
        if (v) {
            this.activated.add(k);
            this.dirty = true;
        }

        return v;
    }

    private Set<Block> activeListed() {
        int key = ((Set)this.listed.get()).hashCode() * 31 + this.naturalBlocks.hashCode();
        if (key != this.activeListedKey) {
            this.activeListedKey = key;
            Set<Block> set = new HashSet<>();

            for (String id : this.listed.get()) {
                Identifier identifier = Identifier.tryParse(id);
                if (identifier != null && !this.naturalBlocks.contains(identifier.toString()) && BuiltInRegistries.BLOCK.containsKey(identifier)) {
                    set.add(BuiltInRegistries.BLOCK.getValue(identifier));
                }
            }

            this.activeListed = set;
        }

        return this.activeListed;
    }

    private String settingsKey() {
        return this.growth.get()
            + "|"
            + this.placed.get()
            + "|"
            + this.leaves.get()
            + "|"
            + this.surface.get()
            + "|"
            + this.spawners.get()
            + "|"
            + this.farms.get()
            + "|"
            + this.ignoreMine.get()
            + "|"
            + this.minScore.get()
            + "|"
            + this.learn.get()
            + "|"
            + ((Set)this.listed.get()).hashCode();
    }

    private static int[] counts(SusSignals.Tally t) {
        int[] c = new int[SusSignals.Signal.values().length];

        for (SusSignals.Signal s : SusSignals.Signal.values()) {
            c[s.ordinal()] = t.count(s);
        }

        return c;
    }

    private void scan(LevelChunk chunk, String dim, boolean first) {
        ChunkPos cp = chunk.getPos();
        String k = key(dim, cp.x, cp.z);
        SusChunks.Spot old = this.found.get(k);
        boolean own = (Boolean)this.ignoreMine.get() && this.mine(dim, cp.x, cp.z) || this.spawnChunk(dim, cp.x, cp.z);
        if (!own || old == null) {
            SusScanner.Result r = SusScanner.scan(
                chunk,
                dim,
                (Boolean)this.growth.get() && !own,
                (Boolean)this.placed.get(),
                (Boolean)this.leaves.get(),
                (Boolean)this.surface.get(),
                this.farms.get() && !own,
                this.endFrames.get(cp.toLong()),
                this.activeListed(),
                MC.level.registryAccess(),
                this.spawners.get() ? (pos, delay) -> this.judge(dim, pos, delay) : null
            );
            if (first) {
                this.stats.add(r);
                this.learnFrom(r);
            }

            SusSignals.Tally t = r.tally;
            if ((Boolean)this.learn.get()) {
                t.ignored = this.natural;
            }

            double score = t.score();
            double min = (Double)this.minScore.get();
            if (score >= min) {
                AABB box;
                if (r.hasBounds()) {
                    box = new AABB(r.x1, r.y1, r.z1, r.x2, r.y2, r.z2);
                } else {
                    double y = Math.floor(MC.player.getY());
                    box = new AABB(cp.getMinBlockX(), y, cp.getMinBlockZ(), cp.getMaxBlockX() + 1, y + 1.0, cp.getMaxBlockZ() + 1);
                }

                String reasons = t.reasons(3, Lang::t);
                boolean grew = t.growthScore() >= score * 0.5;
                if (old == null) {
                    SusChunks.Spot s = new SusChunks.Spot(dim, cp.x, cp.z, score, reasons, box, System.currentTimeMillis(), grew);
                    s.counts = counts(t);
                    this.found.put(k, s);
                    this.dirty = true;
                    if (this.alerted.add(k)) {
                        this.pending.add(s);
                    }
                } else {
                    if (Math.abs(old.score - score) > 0.01 || !old.reasons.equals(reasons) || old.growth != grew) {
                        this.dirty = true;
                    }

                    old.score = score;
                    old.reasons = reasons;
                    old.box = box;
                    old.growth = grew;
                    old.counts = counts(t);
                    old.time = System.currentTimeMillis();
                }
            } else if (old != null && score < min * 0.7) {
                this.found.remove(k);
                this.dirty = true;
            }
        }
    }

    private void learnFrom(SusScanner.Result r) {
        int[] raw = new int[SusSignals.Signal.values().length];
        raw[SusSignals.Signal.GROWN_KELP.ordinal()] = r.kelpGrown;
        raw[SusSignals.Signal.TICKED_PLANTS.ordinal()] = r.plantsTicked;
        raw[SusSignals.Signal.HONEY_NEST.ordinal()] = r.nestsWithHoney;
        raw[SusSignals.Signal.PICKED_BERRIES.ordinal()] = r.bushesPicked;
        raw[SusSignals.Signal.SAPLINGS.ordinal()] = r.saplings;
        raw[SusSignals.Signal.PLACED_LEAVES.ordinal()] = r.freeLeafCount;
        raw[SusSignals.Signal.ROTATED_DEEPSLATE.ordinal()] = r.tally.count(SusSignals.Signal.ROTATED_DEEPSLATE);
        raw[SusSignals.Signal.NETHER_ROOF.ordinal()] = r.tally.count(SusSignals.Signal.NETHER_ROOF);
        raw[SusSignals.Signal.CUT_KELP.ordinal()] = r.tally.count(SusSignals.Signal.CUT_KELP);
        raw[SusSignals.Signal.LONG_VINES.ordinal()] = r.longVines;
        raw[SusSignals.Signal.STACKED_BAMBOO.ordinal()] = r.stackedBamboo;
        List<String> ids = null;
        if (r.listedFound != null) {
            ids = new ArrayList<>();

            for (Block b : r.listedFound) {
                ids.add(BuiltInRegistries.BLOCK.getKey(b).toString());
            }
        }

        this.learning.chunk(raw, ids, r.nests, r.nestsWithHoney, r.bushes, r.bushesPicked, r.kelpTips, r.kelpGrown, r.plantTops, r.plantsTicked);
    }

    private void checkNatural() {
        if ((Boolean)this.learn.get()) {
            List<Object> newly = this.learning.decide(this.natural, this.naturalBlocks);
            if (!newly.isEmpty()) {
                List<String> names = new ArrayList<>();

                for (Object o : newly) {
                    if (o instanceof SusSignals.Signal sig) {
                        names.add(Lang.t(sig.many));
                    } else {
                        Identifier identifier = Identifier.tryParse(o.toString());
                        names.add(
                            identifier != null && BuiltInRegistries.BLOCK.containsKey(identifier)
                                ? BuiltInRegistries.BLOCK.getValue(identifier).getName().getString()
                                : o.toString()
                        );
                    }
                }

                this.rescore();
                this.activeListedKey = Integer.MIN_VALUE;
                this.chunks.rescanAll();
                this.dirty = true;
                this.tell(Lang.f("This server's world makes these by itself, ignored here from now on: %s", String.join(", ", names)));
            }
        }
    }

    private void rescore() {
        double min = (Double)this.minScore.get();
        this.found.values().removeIf(s -> {
            if (s.counts == null) {
                for (SusSignals.Signal sig : this.natural) {
                    if (s.reasons.contains(Lang.t(sig.one)) || s.reasons.contains(Lang.t(sig.many))) {
                        return true;
                    }
                }

                return false;
            } else {
                SusSignals.Tally t = new SusSignals.Tally();

                for (SusSignals.Signal sig : SusSignals.Signal.values()) {
                    t.set(sig, s.counts[sig.ordinal()]);
                }

                t.ignored = this.natural;
                double score = t.score();
                if (score < min) {
                    return true;
                }

                s.score = score;
                s.reasons = t.reasons(3, Lang::t);
                s.growth = t.growthScore() >= score * 0.5;
                return false;
            }
        });
    }

    private void printReport() {
        if (MC.player != null) {
            this.ensureLoaded();
            SusChunks.Stats s = this.stats;
            int areas = this.areaSpots.size();
            this.say(
                Lang.f(
                    "Seen this session: %d chunks. Kelp tips %d (%d grown), cane/cactus tops %d (%d ticked).",
                    s.chunks,
                    s.kelpTips,
                    s.kelpGrown,
                    s.plantTops,
                    s.plantsTicked
                )
            );
            this.say(
                Lang.f(
                    "Spawners %d (%d activated, %d too close to judge), rotated deepslate %d, blocks on the Nether roof %d.",
                    s.spawners,
                    s.spawnersActivated,
                    s.spawnersUndecided,
                    s.rotated,
                    s.roof
                )
            );
            this.say(
                Lang.f(
                    "Bee nests %d (%d with honey), berry bushes %d (%d picked), saplings %d, End ship frames %d (%d empty).",
                    s.nests,
                    s.nestsWithHoney,
                    s.bushes,
                    s.bushesPicked,
                    s.saplings,
                    s.endFrames,
                    s.endFramesEmpty
                )
            );
            this.say(
                Lang.f(
                    "Chunks with listed blocks %d, chunks with leaves away from any tree %d. Found %d chunks, %d areas.",
                    s.listedChunks,
                    s.freeLeafy,
                    this.found.size(),
                    areas
                )
            );
            List<String> ignored = new ArrayList<>();

            for (SusSignals.Signal sig : this.natural) {
                ignored.add(Lang.t(sig.many));
            }

            for (String id : this.naturalBlocks) {
                Identifier identifier = Identifier.tryParse(id);
                ignored.add(
                    identifier != null && BuiltInRegistries.BLOCK.containsKey(identifier)
                        ? BuiltInRegistries.BLOCK.getValue(identifier).getName().getString()
                        : id
                );
            }

            this.say(
                ignored.isEmpty()
                    ? Lang.t("Nothing is ignored on this server.")
                    : Lang.f("Ignored on this server (its world makes them): %s", String.join(", ", ignored))
            );
        }
    }

    private void say(String text) {
        MC.player.displayClientMessage(Component.literal("[Sus Chunks] " + text), false);
    }

    private void rebuildAreas(String dim) {
        List<SusChunks.Spot> grown = new ArrayList<>();
        double min = (Double)this.minScore.get();

        for (SusChunks.Spot s : this.found.values()) {
            if (s.growth && s.dimension.equals(dim) && s.score >= min) {
                grown.add(s);
            }
        }

        List<SusChunks.Spot> result = new ArrayList<>();
        if ((Boolean)this.areasOn.get() && grown.size() >= 4) {
            int[] xs = new int[grown.size()];
            int[] zs = new int[grown.size()];
            double[] scores = new double[grown.size()];

            for (int i = 0; i < grown.size(); i++) {
                xs[i] = grown.get(i).cx;
                zs[i] = grown.get(i).cz;
                scores[i] = grown.get(i).score;
            }

            for (SusSignals.Area a : SusSignals.areas(xs, zs, scores, 2, 4)) {
                double ySum = 0.0;
                int n = 0;

                for (SusChunks.Spot s : grown) {
                    if (s.cx >= a.minX && s.cx <= a.maxX && s.cz >= a.minZ && s.cz <= a.maxZ) {
                        ySum += s.box.minY;
                        n++;
                    }
                }

                double y = n == 0 ? MC.player.getY() : Math.floor(ySum / n);
                AABB box = new AABB(a.minX * 16, y, a.minZ * 16, (a.maxX + 1) * 16, y + 1.0, (a.maxZ + 1) * 16);
                int cx = (int)Math.floor(a.centerX()) >> 4;
                int cz = (int)Math.floor(a.centerZ()) >> 4;
                SusChunks.Spot area = new SusChunks.Spot(
                    dim,
                    cx,
                    cz,
                    a.score,
                    Lang.f("plants grew in %d chunks (%dx%d chunks)", a.chunks, a.width(), a.depth()),
                    box,
                    System.currentTimeMillis(),
                    true
                );
                area.area = true;
                area.chunks = a.chunks;
                result.add(area);
                boolean known = false;

                for (SusChunks.AreaMark m : this.alertedAreas) {
                    double dx = m.x() - a.centerX();
                    double dz = m.z() - a.centerZ();
                    if (m.dimension().equals(dim) && dx * dx + dz * dz < 25600.0) {
                        known = true;
                        break;
                    }
                }

                if (!known) {
                    this.alertedAreas.add(new SusChunks.AreaMark(dim, a.centerX(), a.centerZ()));
                    if (this.areasPrimed && (Boolean)this.alerts.get()) {
                        this.tell(
                            Lang.f(
                                "Someone stayed around %d %d: plants grew in %d chunks", (int)Math.floor(a.centerX()), (int)Math.floor(a.centerZ()), a.chunks
                            )
                        );
                    }
                }
            }
        }

        this.areaSpots = result;
        this.areasPrimed = true;
    }

    private boolean inArea(SusChunks.Spot s) {
        for (SusChunks.Spot a : this.areaSpots) {
            if (a.dimension.equals(s.dimension)
                && s.centerX() >= a.box.minX
                && s.centerX() <= a.box.maxX
                && s.centerZ() >= a.box.minZ
                && s.centerZ() <= a.box.maxZ) {
                return true;
            }
        }

        return false;
    }

    private void flushAlerts() {
        if (!this.pending.isEmpty()) {
            double min = (Double)this.minScore.get();
            this.pending.removeIf(s -> !this.found.containsValue(s) || s.score < min);
            if ((Boolean)this.alerts.get() && !this.pending.isEmpty()) {
                SusChunks.Spot best = this.pending.get(0);

                for (SusChunks.Spot s : this.pending) {
                    if (s.score > best.score) {
                        best = s;
                    }
                }

                int x = (int)Math.floor(best.centerX());
                int z = (int)Math.floor(best.centerZ());
                if (this.pending.size() == 1) {
                    this.tell(Lang.f("Sus chunk at %d %d (score %d): %s", x, z, Math.round(best.score), best.reasons));
                } else {
                    this.tell(Lang.f("%d sus chunks found, strongest at %d %d: %s", this.pending.size(), x, z, best.reasons));
                }
            }

            this.pending.clear();
        }
    }

    private void tell(String text) {
        if (Modules.notifications != null && Modules.notifications.isActive()) {
            Modules.notifications.push("Sus Chunks", text, -4165377);
        } else if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Sus Chunks] " + text), false);
        }
    }

    private int colorFor(double score) {
        double min = (Double)this.minScore.get();
        float f = (float)Math.max(0.0, Math.min(1.0, (score - min) / (min * 2.0)));
        int r = (int)(176.0F * (1.0F - f) + 255.0F * f);
        int g = (int)(112.0F * (1.0F - f) + 64.0F * f);
        int b = (int)(255.0F * (1.0F - f) + 176.0F * f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            long start = System.nanoTime();
            this.ticks++;
            this.ensureLoaded();
            String dim = this.dimension();
            String key = this.settingsKey();
            if (!dim.equals(this.scanDimension)) {
                this.chunks.clear();
                this.scanDimension = dim;
            } else if (!key.equals(this.settingsKey)) {
                this.chunks.rescanAll();
            }

            this.settingsKey = key;
            if (this.ticks % 20L == 0L) {
                this.endFrames.clear();
                if (dim.equals("minecraft:the_end")) {
                    for (Entity e : MC.level.entitiesForRendering()) {
                        if (e.getType() == EntityType.ITEM_FRAME) {
                            this.endFrames.computeIfAbsent(ChunkPos.asLong(e.blockPosition()), k -> new ArrayList<>()).add(e);
                        }
                    }
                }
            }

            ChunkPos center = MC.player.chunkPosition();
            int radius = Math.max(1, Math.min(Math.min(48, (int)Math.ceil((Double)this.range.get() / 16.0)), MC.options.getEffectiveRenderDistance() + 1));
            if (this.ticks % 100L == 0L) {
                this.chunks.dropQueue();
            }

            if (this.chunks.isEmpty() && this.ticks % 20L == 0L || this.ticks % 100L == 0L) {
                this.chunks.refill(MC.level, center.x, center.z, radius, this.ticks, 600L);
            }

            long deadline = start + 750000L;
            long scanStart = System.nanoTime();
            int done = 0;

            while (!this.chunks.isEmpty() && (done == 0 || System.nanoTime() < deadline)) {
                long pos = this.chunks.poll();
                LevelChunk chunk = MC.level.getChunkSource().getChunk(ChunkPos.getX(pos), ChunkPos.getZ(pos), ChunkStatus.FULL, false);
                if (chunk != null) {
                    boolean first = !this.chunks.seen(pos);
                    this.scan(chunk, dim, first);
                    this.chunks.scanned(pos, this.ticks);
                    done++;
                }
            }

            long scanNanos = System.nanoTime() - scanStart;
            if (this.ticks % 40L == 0L) {
                this.checkNatural();
                this.rebuildAreas(dim);
            }

            if (this.ticks % 200L == 0L) {
                this.flushAlerts();
            }

            this.targets.clear();
            this.labelList.clear();
            double maxSq = (Double)this.range.get() * (Double)this.range.get();
            double px = MC.player.getX();
            double pz = MC.player.getZ();
            int count = 0;
            List<SusChunks.Label> spotLabels = new ArrayList<>();
            double shownMin = (Double)this.minScore.get();

            for (SusChunks.Spot f : this.found.values()) {
                if (f.dimension.equals(dim) && f.score >= shownMin) {
                    count++;
                    double dx = f.centerX() - px;
                    double dz = f.centerZ() - pz;
                    double d = dx * dx + dz * dz;
                    if (d <= maxSq) {
                        int color = this.colorFor(f.score);
                        this.targets.add(new EspModule.Target(f.box, color, key(f.dimension, f.cx, f.cz), Math.round(f.score) + ""));
                        if ((Boolean)this.labels.get() && (!f.growth || !this.inArea(f))) {
                            spotLabels.add(new SusChunks.Label(f.centerX(), f.box.maxY + 0.6, f.centerZ(), f.head(), f.reasons, color, d));
                        }
                    }
                }
            }

            for (int i = 0; i < this.areaSpots.size(); i++) {
                SusChunks.Spot a = this.areaSpots.get(i);
                double dx = a.centerX() - px;
                double dz = a.centerZ() - pz;
                if (dx * dx + dz * dz <= maxSq * 4.0) {
                    double y = a.box.minY;
                    this.targets.add(new EspModule.Target(a.box, -12525313, "sus-area|" + i, a.chunks + ""));
                    AABB pillar = new AABB(a.centerX() - 0.5, y, a.centerZ() - 0.5, a.centerX() + 0.5, y + 48.0, a.centerZ() + 0.5);
                    this.targets.add(new EspModule.Target(pillar, -12525313, "sus-area-mid|" + i, ""));
                    this.labelList.add(new SusChunks.Label(a.centerX(), y + 48.6, a.centerZ(), Lang.t("Someone stayed here?"), a.reasons, -12525313, 0.0));
                }
            }

            if (spotLabels.size() > 24) {
                spotLabels.sort((ax, b) -> Double.compare(ax.distSq(), b.distSq()));
                spotLabels = spotLabels.subList(0, 24);
            }

            this.labelList.addAll(spotLabels);
            this.infoText = this.areaSpots.isEmpty() ? String.valueOf(count) : count + " / " + this.areaSpots.size();
            if (this.dirty && this.ticks - this.lastSave >= 200L) {
                this.lastSave = this.ticks;
                this.save(true);
            } else if (this.footDirty && this.ticks - this.lastFootSave >= 6000L) {
                this.lastFootSave = this.ticks;
                this.save(true);
            }

            if (this.ticks % 1200L == 0L && this.stats.chunks != this.loggedChunks) {
                this.loggedChunks = this.stats.chunks;
                SusChunks.Stats s = this.stats;
                LOG.info(
                    "[ZenClient] Sus Chunks stats: {} chunks, kelp tips {} ({} grown), cane/cactus tops {} ({} ticked), spawners {} ({} activated, {} undecided), bee nests {} ({} with honey), berry bushes {} ({} picked), saplings {} (in {} chunks), End frames {} ({} empty), rotated deepslate {}, roof {}, leafy chunks {} ({} persistent, {} free-standing), chunks with listed blocks {}, ignored here {} {}, found {}",
                    new Object[]{
                        s.chunks,
                        s.kelpTips,
                        s.kelpGrown,
                        s.plantTops,
                        s.plantsTicked,
                        s.spawners,
                        s.spawnersActivated,
                        s.spawnersUndecided,
                        s.nests,
                        s.nestsWithHoney,
                        s.bushes,
                        s.bushesPicked,
                        s.saplings,
                        this.learning.chunksWith[SusSignals.Signal.SAPLINGS.ordinal()],
                        s.endFrames,
                        s.endFramesEmpty,
                        s.rotated,
                        s.roof,
                        s.leafy,
                        s.persistentLeafy,
                        s.freeLeafy,
                        s.listedChunks,
                        this.natural,
                        this.naturalBlocks,
                        this.found.size()
                    }
                );
            }

            long took = System.nanoTime() - start;
            if (took > 4000000L && this.ticks - this.lastSlowLog >= 200L) {
                this.lastSlowLog = this.ticks;
                LOG.info(
                    "[ZenClient] Sus Chunks: slow tick {} ms, of which scanning {} ms ({} chunks scanned, {} found)",
                    new Object[]{Math.round(took / 100000.0) / 10.0, Math.round(scanNanos / 100000.0) / 10.0, done, this.found.size()}
                );
            }
        } else {
            if (this.dirty || this.footDirty) {
                this.save(false);
            }
        }
    }

    @Override
    public String info() {
        return this.infoText;
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        out.addAll(this.targets);
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && (Boolean)this.labels.get() && !this.labelList.isEmpty() && !MC.options.hideGui && MC.screen == null) {
            Font font = MC.font;
            Theme t = ThemeManager.current();

            for (SusChunks.Label l : this.labelList) {
                float[] screen = EspRenderer.project(new Vec3(l.x(), l.y(), l.z()), g.guiWidth(), g.guiHeight());
                if (screen != null) {
                    int w = Math.max(font.width(l.head()), font.width(l.reasons()));
                    g.pose().pushMatrix();
                    g.pose().translate(screen[0], screen[1]);
                    g.pose().scale(0.8F, 0.8F);
                    g.fill(-w / 2 - 3, -2, w / 2 + 3, 19, -1341124584);
                    g.fill(-w / 2 - 3, 19, w / 2 + 3, 20, l.color());
                    g.drawString(font, l.head(), -font.width(l.head()) / 2, 0, l.color());
                    g.drawString(font, l.reasons(), -font.width(l.reasons()) / 2, 10, t.headerText);
                    g.pose().popMatrix();
                }
            }
        }
    }

    private record AreaMark(String dimension, double x, double z) {
    }

    private record Label(double x, double y, double z, String head, String reasons, int color, double distSq) {
    }

    public static final class Spot extends BaseFinder.Found {
        public boolean growth;
        public boolean area;
        public int chunks;
        public int[] counts;
        private String head;
        private double headScore = -1.0;

        Spot(String dimension, int cx, int cz, double score, String reasons, AABB box, long time, boolean growth) {
            super(dimension, cx, cz, score, reasons, box, time);
            this.growth = growth;
        }

        String head() {
            if (this.headScore != this.score) {
                this.headScore = this.score;
                this.head = Lang.f("Sus %d", Math.round(this.score));
            }

            return this.head;
        }
    }

    private static final class Stats {
        int chunks;
        int kelpTips;
        int kelpGrown;
        int plantTops;
        int plantsTicked;
        int spawners;
        int spawnersActivated;
        int spawnersUndecided;
        int rotated;
        int roof;
        int leafy;
        int persistentLeafy;
        int freeLeafy;
        int nests;
        int nestsWithHoney;
        int bushes;
        int bushesPicked;
        int saplings;
        int endFrames;
        int endFramesEmpty;
        int listedChunks;

        void add(SusScanner.Result r) {
            this.chunks++;
            this.kelpTips = this.kelpTips + r.kelpTips;
            this.kelpGrown = this.kelpGrown + r.kelpGrown;
            this.plantTops = this.plantTops + r.plantTops;
            this.plantsTicked = this.plantsTicked + r.plantsTicked;
            this.spawners = this.spawners + r.spawners;
            this.spawnersActivated = this.spawnersActivated + r.spawnersActivated;
            this.spawnersUndecided = this.spawnersUndecided + r.spawnersUndecided;
            this.rotated = this.rotated + r.tally.count(SusSignals.Signal.ROTATED_DEEPSLATE);
            this.roof = this.roof + r.tally.count(SusSignals.Signal.NETHER_ROOF);
            this.nests = this.nests + r.nests;
            this.nestsWithHoney = this.nestsWithHoney + r.nestsWithHoney;
            this.bushes = this.bushes + r.bushes;
            this.bushesPicked = this.bushesPicked + r.bushesPicked;
            this.saplings = this.saplings + r.saplings;
            this.endFrames = this.endFrames + r.endFrames;
            this.endFramesEmpty = this.endFramesEmpty + r.endFramesEmpty;
            if (r.listedCount > 0) {
                this.listedChunks++;
            }

            if (r.leafy) {
                this.leafy++;
                if (r.persistentLeaves) {
                    this.persistentLeafy++;
                }

                if (r.freeLeaves) {
                    this.freeLeafy++;
                }
            }
        }
    }
}

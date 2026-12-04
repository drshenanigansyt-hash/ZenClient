package fr.allan.zenclient.module.modules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.StashListScreen;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.render.GhostBlocks;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class StashFinder extends EspModule {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int SCAN_TICKS = 40;
    private final Setting.Number minimum = this.add(
        new Setting.Number("Minimum storage", "Storage blocks needed in one chunk to count as a stash", 4.0, 1.0, 1000.0).curved(3.0)
    );
    private final Setting.Bool chests = this.add(new Setting.Bool("Chests", "Count chests and trapped chests", true));
    private final Setting.Bool barrels = this.add(new Setting.Bool("Barrels", "Count barrels", true));
    private final Setting.Bool shulkers = this.add(new Setting.Bool("Shulker boxes", "Count shulker boxes", true));
    private final Setting.Bool hoppers = this.add(new Setting.Bool("Hoppers", "Count hoppers (common in farms)", false));
    private final Setting.Bool others = this.add(new Setting.Bool("Furnaces and dispensers", "Count furnaces, dispensers and droppers", false));
    private final Setting.Number minDistance = this.add(
        new Setting.Number("Min distance from spawn", "Ignore stashes closer than this to 0,0 (blocks)", 0.0, 0.0, 3.0E7).curved(5.0)
    );
    private final Setting.Number scanRadius = this.add(new Setting.Number("Scan radius", "Chunks around you to scan", 16.0, 1.0, 34.0));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Highlight distance in blocks", 1024.0, 64.0, 1.0E8).curved(5.0));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", -26052));
    private final Setting.Bool autoExport = this.add(
        new Setting.Bool("Auto export CSV", "Keep the CSV file up to date by itself whenever a stash is found", true)
    );
    private final Setting.Bool snapshotsOn = this.add(
        new Setting.Bool("Snapshots", "Save the blocks around each stash, so you can look at it later from anywhere with Freecam (middle click in the list)", true)
    );
    private final Setting.Number margin = this.add(new Setting.Number("Snapshot margin", "Blocks saved around the storage on each side", 8.0, 2.0, 24.0));
    private final Setting.Bool hideNatural = this.add(
        new Setting.Bool("Hide natural blocks", "Leave stone, dirt, deepslate, water and the like out of the snapshot view, so the build and its storage show", true)
    );
    private final Setting.Number snapshotOpacity = this.add(new Setting.Number("Snapshot opacity", "How solid the saved blocks look", 0.8, 0.2, 1.0));
    private final Setting.Action openList = this.add(
        new Setting.Action("Open list", "Show the stashes found on this server", () -> MC.setScreen(new StashListScreen(MC.screen)))
    );
    private final Setting.Action exportCsv = this.add(new Setting.Action("Export CSV", "Write the list to a CSV file", this::exportCsv));
    private final Setting.Action clearList = this.add(new Setting.Action("Clear list", "Forget every stash saved for this server", this::clearAll));
    private final Map<String, StashFinder.Stash> stashes = new LinkedHashMap<>();
    private final StashSnapshots snapshots = new StashSnapshots();
    private final Set<String> capturedThisSession = new HashSet<>();
    private final Map<BlockState, GhostBlocks.Mesh> meshes = new HashMap<>();
    private final List<EspModule.Target> storageTargets = new ArrayList<>();
    private List<GhostBlocks.Entry> ghosts = List.of();
    private List<StashSnapshots.Snapshot> shown = List.of();
    private boolean shownHidingNatural;
    private Vec3 ghostsSortedFrom;
    private String loadedWorld = "";
    private int timer;
    private boolean dirty;

    public StashFinder() {
        super("Stash Finder", "Finds chunks with many chests, barrels or shulker boxes.");
        this.defaultKey(78);
    }

    private String worldKey() {
        return WorldKey.current();
    }

    private Path dir() {
        return Config.directory().resolve("stashes");
    }

    private Path file(String key, String extension) {
        return this.dir().resolve(key + "." + extension);
    }

    private void load(String key) {
        this.stashes.clear();
        Path file = this.file(key, "json");
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                for (JsonElement e : JsonParser.parseReader(r).getAsJsonArray()) {
                    JsonObject o = e.getAsJsonObject();
                    StashFinder.Stash s = new StashFinder.Stash(o.get("dimension").getAsString(), o.get("chunkX").getAsInt(), o.get("chunkZ").getAsInt());
                    s.total = o.get("total").getAsInt();
                    s.chests = o.get("chests").getAsInt();
                    s.barrels = o.get("barrels").getAsInt();
                    s.shulkers = o.get("shulkers").getAsInt();
                    s.hoppers = o.get("hoppers").getAsInt();
                    s.others = o.get("others").getAsInt();
                    s.minX = o.get("minX").getAsInt();
                    s.minY = o.get("minY").getAsInt();
                    s.minZ = o.get("minZ").getAsInt();
                    s.maxX = o.get("maxX").getAsInt();
                    s.maxY = o.get("maxY").getAsInt();
                    s.maxZ = o.get("maxZ").getAsInt();
                    this.stashes.put(s.key(), s);
                }
            } catch (RuntimeException | IOException var10) {
                this.stashes.clear();
            }
        }
    }

    private void save() {
        JsonArray array = new JsonArray();

        for (StashFinder.Stash s : this.stashes.values()) {
            JsonObject o = new JsonObject();
            o.addProperty("dimension", s.dimension);
            o.addProperty("chunkX", s.chunkX);
            o.addProperty("chunkZ", s.chunkZ);
            o.addProperty("total", s.total);
            o.addProperty("chests", s.chests);
            o.addProperty("barrels", s.barrels);
            o.addProperty("shulkers", s.shulkers);
            o.addProperty("hoppers", s.hoppers);
            o.addProperty("others", s.others);
            o.addProperty("minX", s.minX);
            o.addProperty("minY", s.minY);
            o.addProperty("minZ", s.minZ);
            o.addProperty("maxX", s.maxX);
            o.addProperty("maxY", s.maxY);
            o.addProperty("maxZ", s.maxZ);
            array.add(o);
        }

        try {
            Files.createDirectories(this.dir());

            try (Writer w = Files.newBufferedWriter(this.file(this.loadedWorld, "json"))) {
                GSON.toJson(array, w);
            }
        } catch (IOException var7) {
        }

        if ((Boolean)this.autoExport.get()) {
            this.writeCsv();
        }

        this.dirty = false;
        if ((Boolean)this.autoExport.get()) {
            this.writeCsv();
        }
    }

    private void exportCsv() {
        this.ensureLoaded();
        if (this.writeCsv()) {
            this.say(Lang.f("Exported %d stashes to %s", this.stashes.size(), this.file(this.loadedWorld, "csv").getFileName()));
        } else {
            this.say(Lang.t("Could not write the CSV file"));
        }
    }

    private boolean writeCsv() {
        Path csv = this.file(this.loadedWorld, "csv");

        try {
            Files.createDirectories(this.dir());

            try (Writer w = Files.newBufferedWriter(csv)) {
                w.write("dimension,chunkX,chunkZ,x,y,z,total,chests,barrels,shulkers,hoppers,other\n");

                for (StashFinder.Stash s : this.sorted("")) {
                    CharSequence[] var10002 = new CharSequence[]{
                        s.dimension,
                        String.valueOf(s.chunkX),
                        String.valueOf(s.chunkZ),
                        String.valueOf(s.centerX()),
                        String.valueOf(s.centerY()),
                        String.valueOf(s.centerZ()),
                        String.valueOf(s.total),
                        String.valueOf(s.chests),
                        String.valueOf(s.barrels),
                        String.valueOf(s.shulkers),
                        String.valueOf(s.hoppers),
                        String.valueOf(s.others)
                    };
                    w.write(String.join(",", var10002) + "\n");
                }
            }

            return true;
        } catch (IOException var7) {
            return false;
        }
    }

    private void clearAll() {
        this.ensureLoaded();
        for (String key : this.stashes.keySet()) {
            this.snapshots.delete(key);
        }

        this.stashes.clear();
        this.save();
        this.say(Lang.t("Stash list cleared"));
    }

    private void say(String text) {
        if (Modules.notifications != null && Modules.notifications.isActive()) {
            Modules.notifications.push("Stash Finder", text, (Integer)this.color.get());
        } else if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Stash Finder] " + text), true);
        }
    }

    private void ensureLoaded() {
        String key = this.worldKey();
        if (!key.equals(this.loadedWorld)) {
            this.loadedWorld = key;
            this.load(key);
            this.snapshots.useWorld(key);
            this.capturedThisSession.clear();
            this.meshes.clear();
            this.shown = List.of();
            this.ghosts = List.of();
            this.storageTargets.clear();
        }
    }

    public List<StashFinder.Stash> sorted(String dimension) {
        this.ensureLoaded();
        List<StashFinder.Stash> list = new ArrayList<>();

        for (StashFinder.Stash s : this.stashes.values()) {
            if (dimension.isEmpty() || s.dimension.equals(dimension)) {
                list.add(s);
            }
        }

        list.sort(Comparator.<StashFinder.Stash>comparingInt(sx -> sx.total).reversed());
        return list;
    }

    public void remove(StashFinder.Stash stash) {
        this.stashes.remove(stash.key());
        this.snapshots.delete(stash.key());
        this.save();
    }

    public int color() {
        return (Integer)this.color.get();
    }

    @Override
    public void onEnable() {
        this.timer = 40;
    }

    @Override
    public void onReload() {
        this.timer = 40;
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            this.ensureLoaded();
            if (++this.timer >= 40) {
                this.timer = 0;
                this.scan();
                if (this.dirty) {
                    this.save();
                }
            }
        }
    }

    private int classify(BlockEntity be) {
        if (be instanceof ChestBlockEntity) {
            return this.chests.get() ? 1 : 0;
        } else if (be instanceof BarrelBlockEntity) {
            return this.barrels.get() ? 2 : 0;
        } else if (be instanceof ShulkerBoxBlockEntity) {
            return this.shulkers.get() ? 3 : 0;
        } else if (be instanceof HopperBlockEntity) {
            return this.hoppers.get() ? 4 : 0;
        } else if (!(be instanceof AbstractFurnaceBlockEntity) && !(be instanceof DispenserBlockEntity)) {
            return 0;
        } else {
            return this.others.get() ? 5 : 0;
        }
    }

    private void scan() {
        String dimension = MC.level.dimension().identifier().toString();
        ChunkPos center = new ChunkPos(MC.player.blockPosition());
        int radius = ((Double)this.scanRadius.get()).intValue();
        double minDistSq = (Double)this.minDistance.get() * (Double)this.minDistance.get();
        StashFinder.Stash capture = null;

        for (int cx = center.x - radius; cx <= center.x + radius; cx++) {
            for (int cz = center.z - radius; cz <= center.z + radius; cz++) {
                LevelChunk chunk = MC.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk != null) {
                    StashFinder.Stash found = new StashFinder.Stash(dimension, cx, cz);
                    found.minX = found.minY = found.minZ = Integer.MAX_VALUE;
                    found.maxX = found.maxY = found.maxZ = Integer.MIN_VALUE;

                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        int kind = this.classify(be);
                        if (kind != 0) {
                            found.total++;
                            switch (kind) {
                                case 1:
                                    found.chests++;
                                    break;
                                case 2:
                                    found.barrels++;
                                    break;
                                case 3:
                                    found.shulkers++;
                                    break;
                                case 4:
                                    found.hoppers++;
                                    break;
                                default:
                                    found.others++;
                            }

                            BlockPos p = be.getBlockPos();
                            found.minX = Math.min(found.minX, p.getX());
                            found.minY = Math.min(found.minY, p.getY());
                            found.minZ = Math.min(found.minZ, p.getZ());
                            found.maxX = Math.max(found.maxX, p.getX());
                            found.maxY = Math.max(found.maxY, p.getY());
                            found.maxZ = Math.max(found.maxZ, p.getZ());
                        }
                    }

                    String key = found.key();
                    StashFinder.Stash old = this.stashes.get(key);
                    double cxBlock = (cx << 4) + 8;
                    double czBlock = (cz << 4) + 8;
                    boolean qualifies = found.total >= (Double)this.minimum.get() && cxBlock * cxBlock + czBlock * czBlock >= minDistSq;
                    if (qualifies) {
                        if (old == null
                            || old.total != found.total
                            || old.chests != found.chests
                            || old.barrels != found.barrels
                            || old.shulkers != found.shulkers
                            || old.hoppers != found.hoppers
                            || old.others != found.others) {
                            this.stashes.put(key, found);
                            this.dirty = true;
                            this.capturedThisSession.remove(key);
                        }

                        if (capture == null && this.snapshotsOn.get() && !this.capturedThisSession.contains(key)) {
                            capture = found;
                        }
                    } else if (old != null) {
                        this.stashes.remove(key);
                        this.snapshots.delete(key);
                        this.dirty = true;
                    }
                }
            }
        }

        // One snapshot per scan: copying the blocks takes a few milliseconds
        if (capture != null) {
            this.snapshots
                .capture(capture.key(), capture.minX, capture.minY, capture.minZ, capture.maxX, capture.maxY, capture.maxZ, this.margin.get().intValue());
            this.capturedThisSession.add(capture.key());
            this.shown = List.of();
        }
    }

    public boolean hasSnapshot(StashFinder.Stash stash) {
        return this.snapshots.has(stash.key());
    }

    public float snapshotOpacity() {
        return this.snapshotOpacity.get().floatValue();
    }

    /** Ghost blocks of the saved stashes near the camera whose chunks are not loaded (the real blocks show when they are). */
    public List<GhostBlocks.Entry> snapshotGhosts(Vec3 camera) {
        if (!this.isActive() || MC.level == null) {
            return List.of();
        }

        this.ensureLoaded();
        String dimension = MC.level.dimension().identifier().toString();
        List<StashFinder.Stash> near = new ArrayList<>();

        for (StashFinder.Stash s : this.stashes.values()) {
            if (s.dimension.equals(dimension)
                && this.snapshots.has(s.key())
                && camera.distanceToSqr(s.centerX() + 0.5, s.centerY() + 0.5, s.centerZ() + 0.5) <= 65536.0
                && MC.level.getChunkSource().getChunk(s.chunkX, s.chunkZ, ChunkStatus.FULL, false) == null) {
                near.add(s);
            }
        }

        near.sort(Comparator.comparingDouble(s -> camera.distanceToSqr(s.centerX() + 0.5, s.centerY() + 0.5, s.centerZ() + 0.5)));
        List<StashSnapshots.Snapshot> wanted = new ArrayList<>();

        for (StashFinder.Stash s : near.subList(0, Math.min(4, near.size()))) {
            StashSnapshots.Snapshot snap = this.snapshots.get(s.key());
            if (snap != null) {
                wanted.add(snap);
            }
        }

        boolean hide = this.hideNatural.get();
        if (!wanted.equals(this.shown) || hide != this.shownHidingNatural) {
            this.combine(wanted, hide);
            this.ghostsSortedFrom = null;
        }

        // See-through blocks blend right only when drawn far to near
        if (!this.ghosts.isEmpty() && (this.ghostsSortedFrom == null || this.ghostsSortedFrom.distanceToSqr(camera) > 64.0)) {
            this.ghosts.sort(Comparator.comparingDouble((GhostBlocks.Entry e) -> camera.distanceToSqr(e.x() + 0.5, e.y() + 0.5, e.z() + 0.5)).reversed());
            this.ghostsSortedFrom = camera;
        }

        return this.ghosts;
    }

    // Snapshots of neighbouring chunks overlap: each block is drawn once
    private void combine(List<StashSnapshots.Snapshot> wanted, boolean hide) {
        List<GhostBlocks.Entry> all = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        LongOpenHashSet seenStorage = new LongOpenHashSet();
        this.storageTargets.clear();

        for (StashSnapshots.Snapshot snap : wanted) {
            StashSnapshots.build(snap, hide, this.meshes);

            for (GhostBlocks.Entry e : snap.entries) {
                if (seen.add(BlockPos.asLong(e.x(), e.y(), e.z()))) {
                    all.add(e);
                }
            }

            for (int i = 0; i < snap.storage.size(); i++) {
                AABB box = snap.storage.get(i);
                if (seenStorage.add(BlockPos.asLong((int)Math.floor(box.minX), (int)Math.floor(box.minY), (int)Math.floor(box.minZ)))) {
                    this.storageTargets.add(new EspModule.Target(box, snap.storageColors.get(i)));
                }
            }
        }

        this.ghosts = all;
        this.shown = wanted;
        this.shownHidingNatural = hide;
    }

    /** Puts the Freecam camera above the stash, looking at it. */
    public void view(StashFinder.Stash s) {
        if (MC.player != null && Modules.freecam != null) {
            Vec3 centre = new Vec3(s.centerX() + 0.5, s.centerY() + 0.5, s.centerZ() + 0.5);
            Vec3 eye = centre.add(-9.0, 7.0, -9.0);
            double dx = centre.x - eye.x;
            double dy = centre.y - eye.y;
            double dz = centre.z - eye.z;
            float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
            float pitch = (float)-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            Modules.freecam.setActive(true);
            Modules.freecam.placeCamera(eye, yaw, pitch);
            MC.setScreen(null);
        }
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        if (MC.level != null) {
            this.ensureLoaded();
            String dimension = MC.level.dimension().identifier().toString();
            double maxSq = (Double)this.range.get() * (Double)this.range.get();

            for (StashFinder.Stash s : this.stashes.values()) {
                if (s.dimension.equals(dimension)) {
                    Vec3 centre = new Vec3(s.centerX() + 0.5, s.centerY() + 0.5, s.centerZ() + 0.5);
                    if (!(centre.distanceToSqr(cameraPos) > maxSq)) {
                        AABB box = new AABB(s.minX, s.minY, s.minZ, s.maxX + 1, s.maxY + 1, s.maxZ + 1).inflate(0.4);
                        out.add(new EspModule.Target(box, (Integer)this.color.get(), s.key(), Lang.f("%d storage blocks", s.total)));
                    }
                }
            }

            if (!this.shown.isEmpty()) {
                out.addAll(this.storageTargets);
            }
        }
    }

    @Override
    public String info() {
        String dimension = MC.level == null ? "" : MC.level.dimension().identifier().toString();
        return String.valueOf(this.sorted(dimension).size());
    }

    public static final class Stash {
        public final String dimension;
        public final int chunkX;
        public final int chunkZ;
        public int total;
        public int chests;
        public int barrels;
        public int shulkers;
        public int hoppers;
        public int others;
        public int minX;
        public int minY;
        public int minZ;
        public int maxX;
        public int maxY;
        public int maxZ;

        Stash(String dimension, int chunkX, int chunkZ) {
            this.dimension = dimension;
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
        }

        public int centerX() {
            return (this.minX + this.maxX) / 2;
        }

        public int centerY() {
            return (this.minY + this.maxY) / 2;
        }

        public int centerZ() {
            return (this.minZ + this.maxZ) / 2;
        }

        public String summary() {
            List<String> parts = new ArrayList<>();
            if (this.chests > 0) {
                parts.add(Lang.f("%d chests", this.chests));
            }

            if (this.barrels > 0) {
                parts.add(Lang.f("%d barrels", this.barrels));
            }

            if (this.shulkers > 0) {
                parts.add(Lang.f("%d shulkers", this.shulkers));
            }

            if (this.hoppers > 0) {
                parts.add(Lang.f("%d hoppers", this.hoppers));
            }

            if (this.others > 0) {
                parts.add(Lang.f("%d other", this.others));
            }

            return String.join(", ", parts);
        }

        String key() {
            return this.dimension + ":" + this.chunkX + "," + this.chunkZ;
        }
    }
}

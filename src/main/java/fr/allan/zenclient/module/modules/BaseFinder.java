package fr.allan.zenclient.module.modules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.BaseFinderScreen;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.ChunkQueue;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.scan.BaseSignals;
import fr.allan.zenclient.module.scan.ChunkScanner;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class BaseFinder extends EspModule {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Setting.Number minScore = this.add(
        new Setting.Number("Min score", "Mark chunks that score at least this much (a stash of 3 shulker boxes is 24, a small base 40+)", 20.0, 5.0, 150.0)
    );
    private final Setting.Number range = this.add(
        new Setting.Number("Range", "Scan and show chunks up to this far (blocks; you can only scan what is loaded)", 512.0, 64.0, 4096.0).curved(2.0)
    );
    private final Setting.Bool structures = this.add(
        new Setting.Bool("Ignore structures", "Score villages, mansions, outposts, trial chambers and ancient cities much lower", true)
    );
    private final Setting.Bool activity = this.add(
        new Setting.Bool("Player activity", "Count players there now, players Player Tracker saw there, and logout spots", true)
    );
    private final Setting.Bool remember = this.add(new Setting.Bool("Remember", "Keep found chunks after you leave, saved per server", true));
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Show the score and the reasons above each found chunk", true));
    private final Setting.Bool alerts = this.add(new Setting.Bool("Alerts", "Tell you when a chunk is found", true));
    private final Setting.Action openList = this.add(
        new Setting.Action("Open list", "All found chunks: score, where, how far, and why", () -> MC.setScreen(new BaseFinderScreen(MC.screen)))
    );
    private final Setting.Action forgetAll = this.add(new Setting.Action("Forget all", "Clear the found chunks of this server", this::clearAll));
    private final Map<String, BaseFinder.Found> found = new LinkedHashMap<>();
    private final ChunkQueue chunks = new ChunkQueue();
    private final Map<Long, List<Entity>> entities = new HashMap<>();
    private final Map<Long, Integer> seenHere = new HashMap<>();
    private final Map<Long, Integer> logoutsHere = new HashMap<>();
    private final Set<String> alerted = new HashSet<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private String loadedWorld = "";
    private String cycleDimension = "";
    private long ticks;
    private boolean dirty;
    private int saveTimer;
    private String infoText = "0";

    public BaseFinder() {
        super("Base Finder", "Scores loaded chunks on how much they look like a base (storage, frames, lights, activity...) and marks the likely ones.");
    }

    private static String key(String dim, int cx, int cz) {
        return dim + "|" + cx + "|" + cz;
    }

    private String dimension() {
        return MC.level == null ? "" : MC.level.dimension().identifier().toString();
    }

    private Path file(String key) {
        return Config.directory().resolve("bases").resolve(key + ".json");
    }

    private void ensureLoaded() {
        String key = WorldKey.current();
        if (!key.equals(this.loadedWorld)) {
            if (this.dirty && !this.loadedWorld.isEmpty()) {
                this.save();
            }

            this.loadedWorld = key;
            this.found.clear();
            this.alerted.clear();
            this.chunks.clear();
            this.dirty = false;
            Path f = this.file(key);
            if (Files.exists(f) && (Boolean)this.remember.get()) {
                try {
                    for (JsonElement e : JsonParser.parseString(Files.readString(f)).getAsJsonArray()) {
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
                        this.found
                            .put(
                                k,
                                new BaseFinder.Found(dim, cx, cz, o.get("score").getAsDouble(), o.get("reasons").getAsString(), box, o.get("time").getAsLong())
                            );
                        this.alerted.add(k);
                    }
                } catch (RuntimeException | IOException var12) {
                    this.found.clear();
                }
            }
        }
    }

    private void save() {
        if (!this.loadedWorld.isEmpty() && (Boolean)this.remember.get()) {
            JsonArray array = new JsonArray();

            for (BaseFinder.Found f : this.found.values()) {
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
                array.add(o);
            }

            try {
                Files.createDirectories(this.file(this.loadedWorld).getParent());
                Files.writeString(this.file(this.loadedWorld), GSON.toJson(array));
            } catch (IOException var5) {
            }

            this.dirty = false;
        }
    }

    public List<BaseFinder.Found> all() {
        this.ensureLoaded();
        List<BaseFinder.Found> list = new ArrayList<>(this.found.values());
        list.sort((a, b) -> Double.compare(b.score, a.score));
        return list;
    }

    public void forget(BaseFinder.Found f) {
        this.found.remove(key(f.dimension, f.cx, f.cz));
        this.dirty = true;
        this.save();
    }

    private void clearAll() {
        this.ensureLoaded();
        this.found.clear();
        this.dirty = true;
        this.save();
    }

    @Override
    public void onReload() {
        if (this.dirty) {
            this.save();
        }

        this.loadedWorld = "";
    }

    @Override
    public void onDisable() {
        if (this.dirty) {
            this.save();
        }

        this.chunks.clear();
    }

    private void refreshContext() {
        this.cycleDimension = this.dimension();
        this.entities.clear();

        for (Entity e : MC.level.entitiesForRendering()) {
            if (e != MC.player) {
                this.entities.computeIfAbsent(ChunkPos.asLong(e.blockPosition()), k -> new ArrayList<>()).add(e);
            }
        }

        this.seenHere.clear();
        this.logoutsHere.clear();
        if ((Boolean)this.activity.get()) {
            if (Modules.playerTracker != null) {
                for (PlayerTracker.Seen s : Modules.playerTracker.all()) {
                    if (s.dimension.equals(this.cycleDimension)) {
                        this.seenHere.merge(ChunkPos.asLong(BlockPos.containing(s.x, s.y, s.z)), 1, Integer::sum);
                    }
                }
            }

            if (Modules.logoutSpots != null && Modules.logoutSpots.isActive()) {
                for (AABB b : Modules.logoutSpots.spotBoxes()) {
                    this.logoutsHere.merge(ChunkPos.asLong(BlockPos.containing(b.getCenter())), 1, Integer::sum);
                }
            }
        }
    }

    private void scan(LevelChunk chunk, String dim) {
        ChunkPos cp = chunk.getPos();
        ChunkScanner.Result r = ChunkScanner.scan(chunk, this.entities.get(cp.toLong()), MC.player, dim, (Boolean)this.activity.get());
        BaseSignals.Tally t = r.tally;
        boolean village = r.village;
        boolean structure = r.structure;
        int lowSection = r.lowSection;
        int highSection = r.highSection;
        if ((Boolean)this.activity.get()) {
            t.add(BaseSignals.Signal.PLAYER_SEEN, this.seenHere.getOrDefault(cp.toLong(), 0));
            t.add(BaseSignals.Signal.LOGOUT, this.logoutsHere.getOrDefault(cp.toLong(), 0));
        }

        if ((Boolean)this.structures.get()) {
            if (structure) {
                t.multiplier = 0.3;
            } else if (village) {
                t.multiplier = 0.35;
            }
        }

        if (Modules.newChunks != null && Modules.newChunks.isActive() && Modules.newChunks.isNew(cp.x, cp.z)) {
            t.multiplier = 0.0;
        }

        double score = t.score();
        String k = key(dim, cp.x, cp.z);
        BaseFinder.Found old = this.found.get(k);
        double min = (Double)this.minScore.get();
        if (score >= min) {
            AABB box;
            if (r.hasBounds()) {
                box = new AABB(r.x1, r.y1, r.z1, r.x2, r.y2, r.z2);
            } else {
                int lo = lowSection == Integer.MAX_VALUE ? (int)Math.floor(MC.player.getY()) >> 4 : lowSection;
                int hi = highSection == Integer.MIN_VALUE ? lo : highSection;
                box = new AABB(cp.getMinBlockX(), lo * 16, cp.getMinBlockZ(), cp.getMaxBlockX() + 1, hi * 16 + 16, cp.getMaxBlockZ() + 1);
            }

            String reasons = t.reasons(4, Lang::t);
            if (old == null) {
                this.found.put(k, new BaseFinder.Found(dim, cp.x, cp.z, score, reasons, box, System.currentTimeMillis()));
                this.dirty = true;
                if (this.alerted.add(k) && (Boolean)this.alerts.get()) {
                    this.tell(
                        Lang.f(
                            "Possible base at %d %d (score %d): %s",
                            (int)Math.floor((box.minX + box.maxX) / 2.0),
                            (int)Math.floor((box.minZ + box.maxZ) / 2.0),
                            Math.round(score),
                            reasons
                        )
                    );
                }
            } else {
                if (Math.abs(old.score - score) > 0.01 || !old.reasons.equals(reasons)) {
                    this.dirty = true;
                }

                old.score = score;
                old.reasons = reasons;
                old.box = box;
                old.time = System.currentTimeMillis();
            }
        } else if (old != null && score < min * 0.7) {
            this.found.remove(k);
            this.dirty = true;
        }
    }

    private void tell(String text) {
        if (Modules.notifications != null && Modules.notifications.isActive()) {
            Modules.notifications.push("Base Finder", text, -19641);
        } else if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Base Finder] " + text), false);
        }
    }

    private int colorFor(double score) {
        double min = (Double)this.minScore.get();
        float f = (float)Math.max(0.0, Math.min(1.0, (score - min) / (min * 2.0)));
        int g = (int)(215.0F * (1.0F - f) + 60.0F * f);
        return -65536 | g << 8 | 64;
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            this.ensureLoaded();
            this.ticks++;
            String dim = this.dimension();
            if (!dim.equals(this.cycleDimension)) {
                this.chunks.clear();
                this.refreshContext();
            }

            ChunkPos center = MC.player.chunkPosition();
            int radius = Math.max(1, Math.min(Math.min(48, (int)Math.ceil((Double)this.range.get() / 16.0)), MC.options.getEffectiveRenderDistance() + 1));
            if (this.ticks % 100L == 0L) {
                this.chunks.dropQueue();
            }

            if (this.ticks % 20L == 0L) {
                this.refreshContext();
                if (this.chunks.isEmpty()) {
                    this.chunks.refill(MC.level, center.x, center.z, radius, this.ticks, 200L);
                }
            }

            long deadline = System.nanoTime() + 750000L;
            int done = 0;

            while (!this.chunks.isEmpty() && (done == 0 || System.nanoTime() < deadline)) {
                long pos = this.chunks.poll();
                LevelChunk chunk = MC.level.getChunkSource().getChunk(ChunkPos.getX(pos), ChunkPos.getZ(pos), ChunkStatus.FULL, false);
                if (chunk != null) {
                    this.scan(chunk, dim);
                    this.chunks.scanned(pos, this.ticks);
                    done++;
                }
            }

            this.targets.clear();
            double maxSq = (Double)this.range.get() * (Double)this.range.get();
            int count = 0;

            for (BaseFinder.Found f : this.found.values()) {
                if (f.dimension.equals(dim)) {
                    count++;
                    double dx = f.centerX() - MC.player.getX();
                    double dz = f.centerZ() - MC.player.getZ();
                    if (dx * dx + dz * dz <= maxSq) {
                        this.targets.add(new EspModule.Target(f.box, this.colorFor(f.score), key(f.dimension, f.cx, f.cz), Math.round(f.score) + ""));
                    }
                }
            }

            this.infoText = String.valueOf(count);
            if (++this.saveTimer >= 200) {
                this.saveTimer = 0;
                if (this.dirty) {
                    this.save();
                }
            }
        } else {
            if (this.dirty) {
                this.save();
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
        if (this.isActive() && (Boolean)this.labels.get() && !this.targets.isEmpty() && !MC.options.hideGui && MC.screen == null) {
            Font font = MC.font;
            Theme t = ThemeManager.current();

            for (EspModule.Target target : this.targets) {
                BaseFinder.Found f = this.found.get(target.key());
                if (f != null) {
                    float[] screen = EspRenderer.project(new Vec3(f.centerX(), f.box.maxY + 0.6, f.centerZ()), g.guiWidth(), g.guiHeight());
                    if (screen != null) {
                        String head = Lang.f("Base? %d", Math.round(f.score));
                        int w = Math.max(font.width(head), font.width(f.reasons));
                        int color = target.color();
                        g.pose().pushMatrix();
                        g.pose().translate(screen[0], screen[1]);
                        g.pose().scale(0.8F, 0.8F);
                        g.fill(-w / 2 - 3, -2, w / 2 + 3, 19, -1341124584);
                        g.fill(-w / 2 - 3, 19, w / 2 + 3, 20, color);
                        g.drawString(font, head, -font.width(head) / 2, 0, color);
                        g.drawString(font, f.reasons, -font.width(f.reasons) / 2, 10, t.headerText);
                        g.pose().popMatrix();
                    }
                }
            }
        }
    }

    public static class Found {
        public final String dimension;
        public final int cx;
        public final int cz;
        public double score;
        public String reasons;
        public AABB box;
        public long time;

        public Found(String dimension, int cx, int cz, double score, String reasons, AABB box, long time) {
            this.dimension = dimension;
            this.cx = cx;
            this.cz = cz;
            this.score = score;
            this.reasons = reasons;
            this.box = box;
            this.time = time;
        }

        public double centerX() {
            return (this.box.minX + this.box.maxX) / 2.0;
        }

        public double centerY() {
            return this.box.minY;
        }

        public double centerZ() {
            return (this.box.minZ + this.box.maxZ) / 2.0;
        }
    }
}

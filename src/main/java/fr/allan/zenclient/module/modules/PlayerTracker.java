package fr.allan.zenclient.module.modules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.PlayerTrackerScreen;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class PlayerTracker extends EspModule {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int MAX_RECORDS = 1000;
    private final Setting.Bool coords = this.add(
        new Setting.Bool("Coordinates on labels", "Add the player's coordinates and their direction from you to Player ESP's labels", true)
    );
    private final Setting.Bool markers = this.add(
        new Setting.Bool("Last seen markers", "Mark where players out of range were last seen, with their name and how long ago", true)
    );
    private final Setting.Number markerRange = this.add(
        new Setting.Number("Marker range", "Only show markers closer than this (blocks)", 3000.0, 50.0, 100000.0).curved(3.0)
    );
    private final Setting.Color color = this.add(new Setting.Color("Colour", "Colour of the last seen markers", -5635841));
    private final Setting.Action openList = this.add(
        new Setting.Action(
            "Open list", "Everyone seen on this server: where, when, how far and which way", () -> MC.setScreen(new PlayerTrackerScreen(MC.screen))
        )
    );
    private final Map<UUID, PlayerTracker.Seen> seen = new LinkedHashMap<>();
    private final Set<UUID> inSight = new HashSet<>();
    private final List<EspModule.Target> targets = new ArrayList<>();
    private String loadedWorld = "";
    private boolean dirty;
    private int saveTimer;
    private String infoText = "0";

    public PlayerTracker() {
        super("Player Tracker", "Remembers where every player was last seen, shows coordinates on Player ESP and marks last seen spots.");
    }

    public boolean coordsOnLabels() {
        return this.isActive() && (Boolean)this.coords.get();
    }

    public static String compass(double dx, double dz) {
        if (dx * dx + dz * dz < 0.25) {
            return "-";
        }

        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        if (angle < 0.0) {
            angle += 360.0;
        }

        String[] names = new String[]{"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return names[(int)Math.round(angle / 45.0) % 8];
    }

    public static String ago(long time) {
        long minutes = (System.currentTimeMillis() - time) / 60000L;
        if (minutes < 1L) {
            return Lang.t("just now");
        } else if (minutes < 60L) {
            return Lang.f("%d min ago", minutes);
        } else {
            return minutes < 2880L ? Lang.f("%d h ago", minutes / 60L) : Lang.f("%d days ago", minutes / 1440L);
        }
    }

    private Path file(String key) {
        return Config.directory().resolve("players").resolve(key + ".json");
    }

    private void ensureLoaded() {
        String key = WorldKey.current();
        if (!key.equals(this.loadedWorld)) {
            if (this.dirty && !this.loadedWorld.isEmpty()) {
                this.save();
            }

            this.loadedWorld = key;
            this.seen.clear();
            this.inSight.clear();
            this.dirty = false;
            Path f = this.file(key);
            if (Files.exists(f)) {
                try {
                    for (JsonElement e : JsonParser.parseString(Files.readString(f)).getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        UUID id = UUID.fromString(o.get("id").getAsString());
                        this.seen
                            .put(
                                id,
                                new PlayerTracker.Seen(
                                    id,
                                    o.get("name").getAsString(),
                                    o.get("dimension").getAsString(),
                                    o.get("x").getAsDouble(),
                                    o.get("y").getAsDouble(),
                                    o.get("z").getAsDouble(),
                                    o.get("time").getAsLong()
                                )
                            );
                    }
                } catch (RuntimeException | IOException var7) {
                    this.seen.clear();
                }
            }
        }
    }

    private void save() {
        if (!this.loadedWorld.isEmpty()) {
            JsonArray array = new JsonArray();

            for (PlayerTracker.Seen s : this.seen.values()) {
                JsonObject o = new JsonObject();
                o.addProperty("id", s.id.toString());
                o.addProperty("name", s.name);
                o.addProperty("dimension", s.dimension);
                o.addProperty("x", Math.floor(s.x));
                o.addProperty("y", Math.floor(s.y));
                o.addProperty("z", Math.floor(s.z));
                o.addProperty("time", s.time);
                array.add(o);
            }

            try {
                Files.createDirectories(this.file(this.loadedWorld).getParent());
                Files.writeString(this.file(this.loadedWorld), GSON.toJson(array));
                this.dirty = false;
            } catch (IOException var5) {
            }
        }
    }

    public List<PlayerTracker.Seen> all() {
        this.ensureLoaded();
        List<PlayerTracker.Seen> list = new ArrayList<>(this.seen.values());
        list.sort((a, b) -> Long.compare(b.time, a.time));
        return list;
    }

    public boolean isInSight(UUID id) {
        return this.inSight.contains(id);
    }

    public void forget(UUID id) {
        this.seen.remove(id);
        this.dirty = true;
        this.save();
    }

    public void forgetAll() {
        this.seen.clear();
        this.dirty = true;
        this.save();
    }

    private String dimension() {
        return MC.level == null ? "" : MC.level.dimension().identifier().toString();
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
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null) {
            this.ensureLoaded();
            long now = System.currentTimeMillis();
            String dim = this.dimension();
            this.inSight.clear();

            for (AbstractClientPlayer p : MC.level.players()) {
                if (p != MC.player) {
                    UUID id = p.getUUID();
                    this.inSight.add(id);
                    PlayerTracker.Seen s = this.seen.get(id);
                    if (s == null) {
                        s = new PlayerTracker.Seen(id, p.getName().getString(), dim, p.getX(), p.getY(), p.getZ(), now);
                        this.seen.put(id, s);
                    } else {
                        s.name = p.getName().getString();
                        s.dimension = dim;
                        s.x = p.getX();
                        s.y = p.getY();
                        s.z = p.getZ();
                        s.time = now;
                    }

                    this.dirty = true;
                }
            }

            if (this.seen.size() > 1000) {
                List<PlayerTracker.Seen> oldest = this.all();

                for (int i = 1000; i < oldest.size(); i++) {
                    this.seen.remove(oldest.get(i).id);
                }
            }

            this.targets.clear();
            if ((Boolean)this.markers.get()) {
                double maxSq = (Double)this.markerRange.get() * (Double)this.markerRange.get();

                for (PlayerTracker.Seen s : this.seen.values()) {
                    if (!this.inSight.contains(s.id) && s.dimension.equals(dim) && MC.player.distanceToSqr(s.x, s.y, s.z) <= maxSq) {
                        this.targets
                            .add(
                                new EspModule.Target(
                                    new AABB(s.x - 0.3, s.y, s.z - 0.3, s.x + 0.3, s.y + 1.8, s.z + 0.3), (Integer)this.color.get(), s.id, s.name
                                )
                            );
                    }
                }
            }

            this.infoText = this.inSight.size() + "/" + this.seen.size();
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
        if (this.isActive() && (Boolean)this.markers.get() && !this.targets.isEmpty() && !MC.options.hideGui && MC.screen == null) {
            Font font = MC.font;
            Theme t = ThemeManager.current();

            for (EspModule.Target target : this.targets) {
                PlayerTracker.Seen s = this.seen.get(target.key());
                if (s != null) {
                    float[] screen = EspRenderer.project(new Vec3(s.x, s.y + 2.2, s.z), g.guiWidth(), g.guiHeight());
                    if (screen != null) {
                        String text = s.name + "  " + ago(s.time);
                        int w = font.width(text);
                        g.pose().pushMatrix();
                        g.pose().translate(screen[0], screen[1]);
                        g.pose().scale(0.8F, 0.8F);
                        g.fill(-w / 2 - 3, -2, w / 2 + 3, 9, -1341124584);
                        g.fill(-w / 2 - 3, 9, w / 2 + 3, 10, (Integer)this.color.get());
                        g.drawString(font, text, -w / 2, 0, t.headerText);
                        g.pose().popMatrix();
                    }
                }
            }
        }
    }

    public static final class Seen {
        public final UUID id;
        public String name;
        public String dimension;
        public double x;
        public double y;
        public double z;
        public long time;

        Seen(UUID id, String name, String dimension, double x, double y, double z, long time) {
            this.id = id;
            this.name = name;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.time = time;
        }
    }
}

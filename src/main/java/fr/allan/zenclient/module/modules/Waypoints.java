package fr.allan.zenclient.module.modules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.gui.WaypointListScreen;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.WorldDrawable;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.WorldKey;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class Waypoints extends EspModule implements WorldDrawable {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String DEATH_NAME = "Last death";
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Show the name and distance on screen", true));
    private final Setting.Bool beams = this.add(new Setting.Bool("Beams", "Draw a tall vertical line above each waypoint", true));
    private final Setting.Bool deathPoint = this.add(new Setting.Bool("Death waypoint", "Drop a waypoint where you die", true));
    private final Setting.Number labelScale = this.add(new Setting.Number("Label scale", "Size of the labels", 1.0, 0.1, 5.0));
    private final Setting.Number range = this.add(
        new Setting.Number("Max distance", "Hide waypoints farther than this (blocks)", 20000.0, 100.0, 1.0E8).curved(5.0)
    );
    private final Setting.Action addHere = this.add(new Setting.Action("Add here", "Save a waypoint at your position", () -> this.addHere("")));
    private final Setting.Action addAtCoords = this.add(
        new Setting.Action("Add at coordinates", "Type X Y Z (or X Z) and save a waypoint there", () -> MC.setScreen(new WaypointListScreen(MC.screen, true)))
    );
    private final Setting.Action openList = this.add(
        new Setting.Action("Open list", "Show, hide and delete waypoints", () -> MC.setScreen(new WaypointListScreen(MC.screen)))
    );
    private final List<Waypoints.Waypoint> waypoints = new ArrayList<>();
    private String loadedWorld = "";
    private boolean wasDead;
    private int counter = 1;

    public Waypoints() {
        super("Waypoints", "Saved positions with labels, beams and tracers, kept per server.");
        this.startsEnabled = true;
    }

    private Path file(String key) {
        return Config.directory().resolve("waypoints").resolve(key + ".json");
    }

    private void ensureLoaded() {
        String key = WorldKey.current();
        if (!key.equals(this.loadedWorld)) {
            this.loadedWorld = key;
            this.waypoints.clear();
            this.counter = 1;
            if (Files.exists(this.file(key))) {
                try (Reader r = Files.newBufferedReader(this.file(key))) {
                    for (JsonElement e : JsonParser.parseReader(r).getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        Waypoints.Waypoint w = new Waypoints.Waypoint(
                            o.get("id").getAsString(),
                            o.get("name").getAsString(),
                            o.get("dimension").getAsString(),
                            o.get("x").getAsDouble(),
                            o.get("y").getAsDouble(),
                            o.get("z").getAsDouble(),
                            o.get("color").getAsInt()
                        );
                        w.visible = !o.has("visible") || o.get("visible").getAsBoolean();
                        this.waypoints.add(w);
                    }

                    this.counter = this.waypoints.size() + 1;
                } catch (RuntimeException | IOException var9) {
                    this.waypoints.clear();
                }
            }
        }
    }

    private void save() {
        JsonArray array = new JsonArray();

        for (Waypoints.Waypoint w : this.waypoints) {
            JsonObject o = new JsonObject();
            o.addProperty("id", w.id);
            o.addProperty("name", w.name);
            o.addProperty("dimension", w.dimension);
            o.addProperty("x", w.x);
            o.addProperty("y", w.y);
            o.addProperty("z", w.z);
            o.addProperty("color", w.color);
            o.addProperty("visible", w.visible);
            array.add(o);
        }

        try {
            Files.createDirectories(this.file(this.loadedWorld).getParent());

            try (Writer writer = Files.newBufferedWriter(this.file(this.loadedWorld))) {
                GSON.toJson(array, writer);
            }
        } catch (IOException var7) {
        }
    }

    public List<Waypoints.Waypoint> all() {
        this.ensureLoaded();
        return this.waypoints;
    }

    public void changed() {
        this.save();
    }

    public void remove(Waypoints.Waypoint w) {
        this.waypoints.remove(w);
        this.save();
    }

    private String dimension() {
        return MC.level == null ? "" : MC.level.dimension().identifier().toString();
    }

    public Waypoints.Waypoint addHere(String name) {
        if (MC.player != null && MC.level != null) {
            Vec3 at = Modules.freecam != null && Modules.freecam.isActive() ? Modules.freecam.getPos(1.0F) : MC.player.position();
            return this.addAt(name, at.x, at.y, at.z);
        } else {
            return null;
        }
    }

    public Waypoints.Waypoint addAt(String name, double x, double y, double z) {
        if (MC.player != null && MC.level != null) {
            this.ensureLoaded();
            String label = name != null && !name.isBlank() ? name.trim() : "Waypoint " + this.counter;
            this.counter++;
            int color = Setting.Color.PALETTE[this.waypoints.size() % Setting.Color.PALETTE.length];
            Waypoints.Waypoint w = new Waypoints.Waypoint(
                UUID.randomUUID().toString(), label, this.dimension(), Math.floor(x), Math.floor(y), Math.floor(z), color
            );
            this.waypoints.add(w);
            this.save();
            this.announce(Lang.f("Waypoint added: %s", Lang.t(label)) + " (" + (long)w.x + " " + (long)w.y + " " + (long)w.z + ")");
            return w;
        } else {
            return null;
        }
    }

    private void announce(String text) {
        if (Modules.notifications != null && Modules.notifications.isActive()) {
            Modules.notifications.push("Waypoints", text, -10696449);
        } else if (MC.player != null) {
            MC.player.displayClientMessage(Component.literal("[Waypoints] " + text), true);
        }
    }

    @Override
    public void onTick() {
        if (MC.player != null && MC.level != null) {
            this.ensureLoaded();
            boolean dead = MC.player.getHealth() <= 0.0F || MC.player.isDeadOrDying();
            if (dead && !this.wasDead && (Boolean)this.deathPoint.get()) {
                this.waypoints.removeIf(w -> w.name.equals("Last death"));
                Vec3 at = MC.player.position();
                this.waypoints
                    .add(
                        new Waypoints.Waypoint(
                            UUID.randomUUID().toString(), "Last death", this.dimension(), Math.floor(at.x), Math.floor(at.y), Math.floor(at.z), -41860
                        )
                    );
                this.save();
                this.announce(Lang.t("Death point saved"));
            }

            this.wasDead = dead;
        }
    }

    @Override
    public void onReload() {
        this.loadedWorld = "";
    }

    private boolean shown(Waypoints.Waypoint w, Vec3 cameraPos) {
        if (w.visible && w.dimension.equals(this.dimension())) {
            double dx = w.x + 0.5 - cameraPos.x;
            double dy = w.y + 0.5 - cameraPos.y;
            double dz = w.z + 0.5 - cameraPos.z;
            return dx * dx + dy * dy + dz * dz <= (Double)this.range.get() * (Double)this.range.get();
        } else {
            return false;
        }
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        if (MC.level != null) {
            this.ensureLoaded();

            for (Waypoints.Waypoint w : this.waypoints) {
                if (this.shown(w, cameraPos)) {
                    out.add(new EspModule.Target(new AABB(w.x, w.y, w.z, w.x + 1.0, w.y + 1.0, w.z + 1.0), w.color, w.id, Lang.t(w.name)));
                }
            }
        }
    }

    @Override
    public void draw(EspRenderer.Drawer drawer) {
        if ((Boolean)this.beams.get() && MC.level != null) {
            for (Waypoints.Waypoint w : this.waypoints) {
                if (this.shown(w, drawer.cameraPos)) {
                    drawer.line(w.x + 0.5, w.y + 1.0, w.z + 0.5, w.x + 0.5, w.y + 65.0, w.z + 0.5, w.color);
                }
            }
        }
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && (Boolean)this.labels.get() && MC.level != null && MC.player != null && !MC.options.hideGui && MC.screen == null) {
            Font font = MC.font;
            Theme t = ThemeManager.current();
            float scale = ((Double)this.labelScale.get()).floatValue();
            Vec3 cam = EspRenderer.lastCameraPos;
            List<Waypoints.Waypoint> ordered = new ArrayList<>(this.waypoints);
            ordered.sort(
                Comparator.<Waypoints.Waypoint>comparingDouble(wx -> Math.pow(wx.x - cam.x, 2.0) + Math.pow(wx.y - cam.y, 2.0) + Math.pow(wx.z - cam.z, 2.0))
                    .reversed()
            );

            for (Waypoints.Waypoint w : ordered) {
                if (this.shown(w, cam)) {
                    float[] screen = EspRenderer.project(new Vec3(w.x + 0.5, w.y + 1.6, w.z + 0.5), g.guiWidth(), g.guiHeight());
                    if (screen != null) {
                        long distance = Math.round(
                            Math.sqrt(Math.pow(w.x + 0.5 - cam.x, 2.0) + Math.pow(w.y + 0.5 - cam.y, 2.0) + Math.pow(w.z + 0.5 - cam.z, 2.0))
                        );
                        String var10000 = Lang.t(w.name);
                        String text = var10000 + "  " + distance + "m";
                        int width = font.width(text) + 16;
                        g.pose().pushMatrix();
                        g.pose().translate(screen[0], screen[1]);
                        g.pose().scale(scale, scale);
                        Draw.bordered(g, -width / 2, -13, width / 2, 0, -1442840576, t.border);
                        g.fill(-width / 2 + 3, -10, -width / 2 + 7, -3, w.color | 0xFF000000);
                        g.drawString(font, text, -width / 2 + 11, -10, -1);
                        g.pose().popMatrix();
                    }
                }
            }
        }
    }

    @Override
    public String info() {
        String dim = this.dimension();
        return String.valueOf(this.waypoints.stream().filter(w -> w.dimension.equals(dim)).count());
    }

    public static final class Waypoint {
        public final String id;
        public String name;
        public final String dimension;
        public final double x;
        public final double y;
        public final double z;
        public int color;
        public boolean visible = true;

        Waypoint(String id, String name, String dimension, double x, double y, double z, int color) {
            this.id = id;
            this.name = name;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
        }
    }
}

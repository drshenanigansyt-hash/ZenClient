package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.EspModule;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class LogoutSpots extends EspModule {
    private final Setting.Bool labels = this.add(new Setting.Bool("Labels", "Show the name and how long ago above each spot", true));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", -26052));
    private final Map<UUID, LogoutSpots.Seen> lastSeen = new HashMap<>();
    private final Map<UUID, LogoutSpots.Spot> spots = new LinkedHashMap<>();

    public LogoutSpots() {
        super("Logout Spots", "Marks where players left the server, with their name and the time.");
    }

    @Override
    public void onReload() {
        this.lastSeen.clear();
        this.spots.clear();
    }

    @Override
    public void onTick() {
        if (MC.level != null && MC.player != null && MC.getConnection() != null) {
            Map<UUID, LogoutSpots.Seen> now = new HashMap<>();

            for (AbstractClientPlayer p : MC.level.players()) {
                if (p != MC.player) {
                    now.put(p.getUUID(), new LogoutSpots.Seen(p.getName().getString(), p.getBoundingBox()));
                }
            }

            for (Entry<UUID, LogoutSpots.Seen> e : this.lastSeen.entrySet()) {
                if (!now.containsKey(e.getKey()) && MC.getConnection().getPlayerInfo(e.getKey()) == null) {
                    this.spots.put(e.getKey(), new LogoutSpots.Spot(e.getValue().name(), e.getValue().box(), System.currentTimeMillis()));
                }
            }

            this.spots.keySet().removeIf(id -> now.containsKey(id) || MC.getConnection().getPlayerInfo(id) != null);
            this.lastSeen.clear();
            this.lastSeen.putAll(now);
        }
    }

    @Override
    public String info() {
        return String.valueOf(this.spots.size());
    }

    @Override
    public void collect(Vec3 cameraPos, float tickDelta, List<EspModule.Target> out) {
        for (Entry<UUID, LogoutSpots.Spot> e : this.spots.entrySet()) {
            out.add(new EspModule.Target(e.getValue().box(), (Integer)this.color.get(), e.getKey(), e.getValue().name()));
        }
    }

    private static String ago(long leftAt) {
        long minutes = (System.currentTimeMillis() - leftAt) / 60000L;
        return minutes < 1L ? Lang.t("just now") : (minutes < 60L ? Lang.f("%d min ago", minutes) : Lang.f("%d h ago", minutes / 60L));
    }

    public void renderLabels(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && (Boolean)this.labels.get() && !this.spots.isEmpty() && !MC.options.hideGui && MC.screen == null) {
            Font font = MC.font;
            Theme t = ThemeManager.current();

            for (LogoutSpots.Spot spot : this.spots.values()) {
                AABB b = spot.box();
                float[] screen = EspRenderer.project(new Vec3((b.minX + b.maxX) / 2.0, b.maxY + 0.4, (b.minZ + b.maxZ) / 2.0), g.guiWidth(), g.guiHeight());
                if (screen != null) {
                    String var10000 = spot.name();
                    String text = var10000 + "  " + ago(spot.leftAt());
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

    public List<AABB> spotBoxes() {
        List<AABB> boxes = new ArrayList<>();

        for (LogoutSpots.Spot s : this.spots.values()) {
            boxes.add(s.box());
        }

        return boxes;
    }

    public void addSpot(UUID id, String name, AABB box) {
        this.spots.put(id, new LogoutSpots.Spot(name, box, System.currentTimeMillis()));
    }

    private record Seen(String name, AABB box) {
    }

    private record Spot(String name, AABB box, long leftAt) {
    }
}

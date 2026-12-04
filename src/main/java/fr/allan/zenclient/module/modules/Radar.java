package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

public class Radar extends Module {
    private final Setting.Number size = this.add(new Setting.Number("Size", "Diameter of the radar on screen", 100.0, 50.0, 240.0));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Blocks from the centre to the edge", 64.0, 16.0, 1024.0).curved(2.0));
    private final Setting.Choice<Notifications.Corner> corner = this.add(
        new Setting.Choice<>("Position", "Where the radar sits on the screen", Notifications.Corner.TOP_LEFT)
    );
    private final Setting.Bool players = this.add(new Setting.Bool("Players", "Show players (red)", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Hostile mobs", "Show hostile mobs (orange)", false));
    private final Setting.Bool waypoints = this.add(new Setting.Bool("Waypoints", "Show waypoints, at the edge when they are far", true));
    private final Setting.Bool stashes = this.add(new Setting.Bool("Stashes", "Show the stashes Stash Finder found", true));

    public Radar() {
        super("Radar", "A round map of the players, mobs, waypoints and stashes around you.", Category.HUD);
    }

    public int bottomInTopLeft() {
        return this.isActive() && this.corner.get() == Notifications.Corner.TOP_LEFT ? ((Double)this.size.get()).intValue() + 52 : 0;
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && MC.player != null && MC.level != null && !MC.options.hideGui) {
            Theme t = ThemeManager.current();
            int r = ((Double)this.size.get()).intValue() / 2;
            boolean right = this.corner.get() == Notifications.Corner.TOP_RIGHT || this.corner.get() == Notifications.Corner.BOTTOM_RIGHT;
            boolean bottom = this.corner.get() == Notifications.Corner.BOTTOM_RIGHT || this.corner.get() == Notifications.Corner.BOTTOM_LEFT;
            int cx = right ? g.guiWidth() - r - 6 : r + 6;
            int cy = bottom ? g.guiHeight() - r - 48 : r + 52;
            HudLayout.push(g, "Radar", cx - r, cy - r, 2 * r + 1, 2 * r + 1);

            for (int dy = -r; dy <= r; dy++) {
                int half = (int)Math.sqrt((double)r * r - dy * dy);
                g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, -1609560040);
                g.fill(cx - half, cy + dy, cx - half + 1, cy + dy + 1, t.accent);
                g.fill(cx + half, cy + dy, cx + half + 1, cy + dy + 1, t.accent);
            }

            g.fill(cx - r + 4, cy, cx + r - 3, cy + 1, Draw.fade(t.border, 0.6F));
            g.fill(cx, cy - r + 4, cx + 1, cy + r - 3, Draw.fade(t.border, 0.6F));
            float partial = tracker.getGameTimeDeltaPartialTick(false);
            double px = MC.player.xOld + (MC.player.getX() - MC.player.xOld) * partial;
            double pz = MC.player.zOld + (MC.player.getZ() - MC.player.zOld) * partial;
            double yaw = Math.toRadians(MC.player.getViewYRot(partial));
            double scale = r / (Double)this.range.get();
            String dimension = MC.level.dimension().identifier().toString();
            if ((Boolean)this.stashes.get() && Modules.stashFinder != null) {
                for (StashFinder.Stash s : Modules.stashFinder.sorted(dimension)) {
                    dot(g, cx, cy, r, px, pz, yaw, scale, s.centerX() + 0.5, s.centerZ() + 0.5, Modules.stashFinder.color(), 3, false);
                }
            }

            if ((Boolean)this.waypoints.get() && Modules.waypoints != null) {
                for (Waypoints.Waypoint w : Modules.waypoints.all()) {
                    if (w.dimension.equals(dimension)) {
                        dot(g, cx, cy, r, px, pz, yaw, scale, w.x, w.z, w.color | 0xFF000000, 3, true);
                    }
                }
            }

            for (Entity e : MC.level.entitiesForRendering()) {
                if (e != MC.player) {
                    if ((Boolean)this.players.get() && e instanceof AbstractClientPlayer) {
                        dot(g, cx, cy, r, px, pz, yaw, scale, e.getX(), e.getZ(), -41892, 3, false);
                    } else if ((Boolean)this.mobs.get() && e instanceof Mob && e instanceof Enemy) {
                        dot(g, cx, cy, r, px, pz, yaw, scale, e.getX(), e.getZ(), -26052, 2, false);
                    }
                }
            }

            g.fill(cx - 1, cy - 3, cx + 2, cy + 3, -1);
            g.fill(cx - 2, cy - 1, cx + 3, cy + 1, -1);
            int nx = cx + (int)Math.round(Math.sin(yaw) * (r - 8));
            int ny = cy + (int)Math.round(Math.cos(yaw) * (r - 8));
            g.drawString(MC.font, "N", nx - 2, ny - 4, t.accent2, false);
            HudLayout.pop(g);
        }
    }

    private static void dot(
        GuiGraphics g, int cx, int cy, int r, double px, double pz, double yaw, double scale, double x, double z, int color, int dotSize, boolean clampToEdge
    ) {
        double dx = x - px;
        double dz = z - pz;
        double sin = Math.sin(yaw);
        double cos = Math.cos(yaw);
        double right = dx * -cos + dz * -sin;
        double forward = dx * -sin + dz * cos;
        double sx = right * scale;
        double sy = -forward * scale;
        double distance = Math.sqrt(sx * sx + sy * sy);
        double edge = r - dotSize - 1;
        if (distance > edge) {
            if (!clampToEdge) {
                return;
            }

            sx = sx / distance * edge;
            sy = sy / distance * edge;
        }

        int x0 = cx + (int)Math.round(sx);
        int y0 = cy + (int)Math.round(sy);
        g.fill(x0 - dotSize / 2, y0 - dotSize / 2, x0 - dotSize / 2 + dotSize, y0 - dotSize / 2 + dotSize, color);
    }
}

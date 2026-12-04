package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public class Compass extends Module {
    private static final int WIDTH = 220;
    private static final int HEIGHT = 16;
    private static final float SPAN = 90.0F;
    private final Setting.Bool waypoints = this.add(new Setting.Bool("Waypoints", "Show waypoints on the compass, with their distance", true));

    public Compass() {
        super("Compass", "A compass strip at the top of the screen, with your waypoints on it.", Category.HUD);
    }

    private static String label(int degrees) {
        return switch (Math.floorMod(degrees, 360)) {
            case 0 -> "S";
            case 45 -> "SW";
            case 90 -> "W";
            case 135 -> "NW";
            case 180 -> "N";
            case 225 -> "NE";
            case 270 -> "E";
            case 315 -> "SE";
            default -> null;
        };
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && MC.player != null && MC.level != null && !MC.options.hideGui) {
            Theme t = ThemeManager.current();
            int x = (g.guiWidth() - 220) / 2;
            int y = 50;
            HudLayout.push(g, "Compass", x, y, 220, 26);
            float yaw = MC.player.getViewYRot(tracker.getGameTimeDeltaPartialTick(false));
            g.fill(x, y, x + 220, y + 16, -1877995496);
            g.fill(x, y + 16 - 1, x + 220, y + 16, Draw.fade(t.accent | 0xFF000000, 0.6F));
            g.enableScissor(x, y, x + 220, y + 16 + 10);
            int first = (int)Math.floor((yaw - 90.0F) / 15.0F) * 15;

            for (int d = first; d <= yaw + 90.0F; d += 15) {
                float rel = Mth.wrapDegrees(d - yaw);
                int px = x + 110 + Math.round(rel / 90.0F * 110.0F);
                String name = label(d);
                float fade = 1.0F - Math.abs(rel) / 90.0F;
                if (name != null) {
                    Component c = HudText.of(name);
                    int color = name.equals("N") ? t.accent2 | 0xFF000000 : t.headerText;
                    g.drawString(MC.font, c, px - MC.font.width(c) / 2, y + 4, Draw.fade(color, 0.3F + 0.7F * fade));
                } else {
                    g.fill(px, y + 9, px + 1, y + 16 - 2, Draw.fade(t.textDim | 0xFF000000, fade));
                }
            }

            if ((Boolean)this.waypoints.get() && Modules.waypoints != null) {
                String dimension = MC.level.dimension().identifier().toString();

                for (Waypoints.Waypoint w : Modules.waypoints.all()) {
                    if (w.dimension.equals(dimension)) {
                        double dx = w.x - MC.player.getX();
                        double dz = w.z - MC.player.getZ();
                        float toward = (float)Math.toDegrees(Math.atan2(-dx, dz));
                        float rel = Mth.wrapDegrees(toward - yaw);
                        if (!(Math.abs(rel) > 90.0F)) {
                            int px = x + 110 + Math.round(rel / 90.0F * 110.0F);
                            int color = w.color | 0xFF000000;
                            g.fill(px - 2, y + 16, px + 3, y + 16 + 2, color);
                            g.fill(px - 1, y + 16 + 2, px + 2, y + 16 + 3, color);
                            double var10000 = Math.sqrt(dx * dx + dz * dz);
                            Component dist = HudText.of(Math.round(var10000) + "m");
                            g.drawString(MC.font, dist, px - MC.font.width(dist) / 2, y + 16 + 3, color);
                        }
                    }
                }
            }

            g.disableScissor();
            g.fill(x + 110, y, x + 110 + 1, y + 16, t.accent2 | 0xFF000000);
            HudLayout.pop(g);
        }
    }
}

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
import fr.allan.zenclient.util.Lang;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;

public class InfoHud extends Module {
    private static final DateTimeFormatter WITH_SECONDS = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter NO_SECONDS = DateTimeFormatter.ofPattern("HH:mm");
    private final Setting.Bool clock = this.add(new Setting.Bool("Clock", "Show the real time", true));
    private final Setting.Bool seconds = this.add(new Setting.Bool("Seconds", "Show seconds on the clock", true));
    private final Setting.Bool gameTime = this.add(new Setting.Bool("Game time", "Show the Minecraft time of day", false));
    private final Setting.Bool height = this.add(new Setting.Bool("Height", "Show your height (Y level)", true));
    private final Setting.Bool coords = this.add(new Setting.Bool("Coordinates", "Show X, Y and Z instead of just the height", false));
    private final Setting.Bool ping = this.add(new Setting.Bool("Ping", "Show your ping to the server", true));
    private final Setting.Bool fps = this.add(new Setting.Bool("FPS", "Show the frame rate", false));
    private final Setting.Bool speed = this.add(new Setting.Bool("Speed", "Show your horizontal speed in blocks per second", false));
    private final double[] stepLen = new double[10];
    private int stepIdx;
    private int stepCount;
    private double lastX;
    private double lastZ;
    private boolean haveLast;
    private String speedText = "";
    private final Setting.Choice<InfoHud.Spot> spot =this.add(new Setting.Choice<>("Position", "Where the box is drawn", InfoHud.Spot.TOP_CENTER));
    private final Setting.Number scale = this.add(new Setting.Number("Scale", "Size of the text", 1.0, 0.25, 5.0));

    public InfoHud() {
        super("Info HUD", "Shows the time and your ping on screen.", Category.HUD);
        this.defaultKey(73);
    }

    @Override
    public void onTick() {
        if (MC.player == null || !this.speed.get()) {
            this.haveLast = false;
            this.stepCount = 0;
            return;
        }
        double x = MC.player.getX();
        double z = MC.player.getZ();
        if (this.haveLast) {
            double dx = x - this.lastX;
            double dz = z - this.lastZ;
            this.stepLen[this.stepIdx] = Math.sqrt(dx * dx + dz * dz);
            this.stepIdx = (this.stepIdx + 1) % this.stepLen.length;
            this.stepCount = Math.min(this.stepCount + 1, this.stepLen.length);
            double sum = 0.0;
            for (int i = 0; i < this.stepCount; i++) {
                sum += this.stepLen[i];
            }
            // blocks per tick * 20 ticks per second, averaged over up to 10 ticks
            this.speedText = Lang.f("Speed: %.1f b/s", sum / this.stepCount * 20.0);
        }
        this.lastX = x;
        this.lastZ = z;
        this.haveLast = true;
    }

    private String pingText() {
        if (MC.getConnection() != null && MC.player != null) {
            PlayerInfo info = MC.getConnection().getPlayerInfo(MC.player.getUUID());
            if (info == null) {
                return Lang.t("Ping: -");
            } else {
                return MC.hasSingleplayerServer() ? Lang.t("Ping: solo") : Lang.f("Ping: %d ms", info.getLatency());
            }
        } else {
            return Lang.t("Ping: -");
        }
    }

    private String gameTimeText() {
        long ticks = MC.level.getDayTime() % 24000L;
        int hours = (int)((ticks / 1000L + 6L) % 24L);
        int minutes = (int)(ticks % 1000L * 60L / 1000L);
        return Lang.f("Game: %02d:%02d", hours, minutes);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && !MC.options.hideGui && MC.level != null && MC.player != null) {
            List<String> lines = new ArrayList<>();
            if ((Boolean)this.clock.get()) {
                lines.add(LocalTime.now().format(this.seconds.get() ? WITH_SECONDS : NO_SECONDS));
            }

            if ((Boolean)this.gameTime.get()) {
                lines.add(this.gameTimeText());
            }

            if ((Boolean)this.coords.get()) {
                lines.add(NameProtect.hideCoords() ? Lang.t("XYZ: ???") : Lang.f("XYZ: %d %d %d", MC.player.getBlockX(), MC.player.getBlockY(), MC.player.getBlockZ()));
            } else if ((Boolean)this.height.get()) {
                lines.add(NameProtect.hideCoords() ? Lang.t("Y: ???") : Lang.f("Y: %d", MC.player.getBlockY()));
            }

            if ((Boolean)this.ping.get()) {
                lines.add(this.pingText());
            }

            if ((Boolean)this.fps.get()) {
                lines.add(Lang.f("FPS: %d", MC.getFps()));
            }

            if ((Boolean)this.speed.get() && !this.speedText.isEmpty()) {
                lines.add(this.speedText);
            }

            int tpsLine = -1;
            if (Modules.lagMeter != null && Modules.lagMeter.isActive()) {
                tpsLine = lines.size();
                lines.add(Lang.f("TPS: %.1f", Modules.lagMeter.tps()));
            }

            if (!lines.isEmpty()) {
                Font font = MC.font;
                Theme t = ThemeManager.current();
                float s = ((Double)this.scale.get()).floatValue();
                int w = 0;

                for (String line : lines) {
                    w = Math.max(w, font.width(HudText.of(line)));
                }

                int boxW = w + 12;
                int boxH = lines.size() * 11 + 6;

                float x = switch ((InfoHud.Spot)this.spot.get()) {
                    case BOTTOM_LEFT, TOP_LEFT -> 6.0F;
                    case BOTTOM_RIGHT -> g.guiWidth() - boxW * s - 6.0F;
                    case TOP_CENTER -> (g.guiWidth() - boxW * s) / 2.0F;
                };

                float y = switch ((InfoHud.Spot)this.spot.get()) {
                    case BOTTOM_LEFT, BOTTOM_RIGHT -> g.guiHeight() - boxH * s - 34.0F;
                    case TOP_LEFT, TOP_CENTER -> 6.0F;
                };
                HudLayout.push(g, "Info HUD", Math.round(x), Math.round(y), Math.round(boxW * s), Math.round(boxH * s));
                g.pose().pushMatrix();
                g.pose().translate(x, y);
                g.pose().scale(s, s);
                Draw.bordered(g, 0, 0, boxW, boxH, -1442840576, t.border);

                for (int i = 0; i < lines.size(); i++) {
                    int color = i == 0 && this.clock.get() ? t.accent | 0xFF000000 : (i == tpsLine ? LagMeter.color(Modules.lagMeter.tps()) : -1);
                    g.drawString(font, HudText.of(lines.get(i)), 6, 4 + i * 11, color);
                }

                g.pose().popMatrix();
                HudLayout.pop(g);
            }
        }
    }

    public enum Spot {
        BOTTOM_LEFT("Bottom left"),
        BOTTOM_RIGHT("Bottom right"),
        TOP_LEFT("Top left"),
        TOP_CENTER("Top centre");

        private final String label;

        Spot(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}

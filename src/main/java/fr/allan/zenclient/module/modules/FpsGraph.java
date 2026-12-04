package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

public class FpsGraph extends Module {
    private static final int SAMPLES = 96;
    private static final int WIDTH = 100;
    private static final int HEIGHT = 44;
    private final float[] frameMs = new float[96];
    private int next;
    private long lastNanos;

    public FpsGraph() {
        super("FPS Graph", "A graph of the frame times, the FPS and your speed in blocks per second.", Category.HUD);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && MC.player != null && !MC.options.hideGui) {
            long now = System.nanoTime();
            if (this.lastNanos != 0L) {
                this.frameMs[this.next] = (float)(now - this.lastNanos) / 1000000.0F;
                this.next = (this.next + 1) % 96;
            }

            this.lastNanos = now;
            Theme t = ThemeManager.current();
            int x = Math.max(2, g.guiWidth() / 2 - 91 - 10 - 100);
            int y = g.guiHeight() - 44 - 2;
            HudLayout.push(g, "FPS Graph", x, y, 100, 44);
            g.fill(x, y, x + 100, y + 44, -1609560040);
            int graphTop = y + 12;
            int graphH = 30;
            int line60 = graphTop + graphH - Math.round(graphH * 16.7F / 50.0F);
            g.fill(x + 2, line60, x + 100 - 2, line60 + 1, Draw.fade(t.border | 0xFF000000, 0.8F));

            for (int i = 0; i < 96; i++) {
                float ms = this.frameMs[(this.next + i) % 96];
                int barH = Math.min(graphH, Math.round(graphH * ms / 50.0F));
                int color = ms < 17.0F ? -10682502 : (ms < 34.0F ? -11684 : -41892);
                g.fill(x + 2 + i, graphTop + graphH - barH, x + 3 + i, graphTop + graphH, Draw.fade(color, 0.8F));
            }

            Vec3 v = MC.player.getDeltaMovement();
            double speed = Math.sqrt(v.x * v.x + v.z * v.z) * 20.0;
            int var10000 = MC.getFps();
            Component text = HudText.of(var10000 + " FPS  " + String.format("%.1f", speed) + " b/s");
            g.drawString(MC.font, text, x + 3, y + 2, t.headerText);
            HudLayout.pop(g);
        }
    }
}

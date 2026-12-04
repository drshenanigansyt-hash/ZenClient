package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.PixelFont;
import fr.allan.zenclient.gui.Splash;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.gui.WhatsNewScreen;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

public class Watermark extends Module {
    private String version;

    public Watermark() {
        super("Watermark", "The animated ZenClient logo in a corner of the screen.", Category.HUD);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (Ghost.shouldSilenceWatermark()) return;
        if (this.isActive() && !MC.options.hideGui) {
            if (this.version == null) {
                this.version = WhatsNewScreen.newest();
            }

            int cell = 1;
            int w = PixelFont.width("ZEN // CLIENT", cell);
            int x = 6;
            int y = 6;
            HudLayout.push(g, "Watermark", x, y, w, 7 * cell + 9);
            Splash.drawLogo(g, x + w / 2, y, cell, 1.0F, 1.0F, System.currentTimeMillis());
            PixelFont.draw(
                g, this.version, x, y + 7 * cell + 3, cell, new int[]{Draw.fade(ThemeManager.current().textDim | 0xFF000000, 1.0F)}, Integer.MAX_VALUE
            );
            HudLayout.pop(g);
        }
    }
}

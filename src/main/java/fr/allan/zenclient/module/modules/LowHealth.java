package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

/** Red edges that pulse faster the lower your health gets, under the warning level. */
public class LowHealth extends Module {
    private final Setting.Number under = this.add(new Setting.Number("Under", "Health (in hearts) under which the edges turn red", 4.0, 1.0, 10.0));
    private final Setting.Number strength = this.add(new Setting.Number("Strength", "How strong the red gets", 0.6, 0.1, 1.0));

    public LowHealth() {
        super("Low Health", "The screen edges glow red and pulse when your health is low, faster the lower it gets.", Category.RENDER);
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.player == null || MC.options.hideGui || MC.player.isCreative() || MC.player.isSpectator()) {
            return;
        }
        float hearts = (MC.player.getHealth() + MC.player.getAbsorptionAmount()) / 2.0F;
        double limit = this.under.get();
        if (hearts >= limit || !MC.player.isAlive()) {
            return;
        }
        double danger = 1.0 - hearts / limit;
        double pulse = 0.65 + 0.35 * Math.sin(System.currentTimeMillis() / (260.0 - 160.0 * danger));
        int alpha = (int)(255 * this.strength.get() * (0.35 + 0.65 * danger) * pulse);
        int w = g.guiWidth();
        int h = g.guiHeight();
        int band = Math.max(12, Math.min(w, h) / 6);
        // bands that fade towards the middle, drawn as steps
        for (int i = 0; i < band; i += 2) {
            int a = alpha * (band - i) / band;
            int c = Math.max(0, Math.min(255, a)) << 24 | 0xC00000;
            g.fill(i, i, w - i, i + 2, c);
            g.fill(i, h - i - 2, w - i, h - i, c);
            g.fill(i, i + 2, i + 2, h - i - 2, c);
            g.fill(w - i - 2, i + 2, w - i, h - i - 2, c);
        }
    }
}

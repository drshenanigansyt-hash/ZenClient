package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.HudText;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

public class HealthBar extends Module {
    private final Setting.Bool numbers = this.add(new Setting.Bool("Numbers", "Write your health on the bar", true));
    private final Setting.Bool lowHealth = this.add(new Setting.Bool("Low health warning", "The edges of the screen pulse red when your health is low", true));
    private float shown = -1.0F;
    private float trail = -1.0F;
    private long lastFrame;

    public HealthBar() {
        super("Health Bar", "A smooth health bar in place of the hearts, and a red warning when you are low.", Category.HUD);
    }

    public void drawBar(GuiGraphics g, Player player, int x, int y) {
        Theme t = ThemeManager.current();
        long now = System.currentTimeMillis();
        float dt = this.lastFrame == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.lastFrame) / 1000.0F);
        this.lastFrame = now;
        float max = Math.max(1.0F, player.getMaxHealth());
        float health = Math.min(player.getHealth(), max);
        if (this.shown < 0.0F) {
            this.shown = health;
            this.trail = health;
        }

        this.shown = this.shown + (health - this.shown) * Math.min(1.0F, dt * 10.0F);
        this.trail = health > this.trail ? health : this.trail + (health - this.trail) * Math.min(1.0F, dt * 2.5F);
        int w = 81;
        int h = 9;
        g.fill(x, y, x + w, y + h, -1072689128);
        int trailW = Math.round(w * this.trail / max);
        int barW = Math.round(w * this.shown / max);
        g.fill(x + 1, y + 1, x + Math.max(1, trailW - 1), y + h - 1, -2130706433);
        float ratio = this.shown / max;
        int color = ratio > 0.6F ? -10682502 : (ratio > 0.3F ? -11684 : -41892);
        Draw.gradientH(g, x + 1, y + 1, x + Math.max(1, barW - 1), y + h - 1, Draw.lerp(color, -16777216, 0.25F), color);
        float absorption = player.getAbsorptionAmount();
        if (absorption > 0.0F) {
            int absW = Math.min(w - 2, Math.round(w * absorption / max));
            g.fill(x + 1, y + h - 3, x + 1 + absW, y + h - 1, -10496);
        }

        g.fill(x, y + h, x + w, y + h + 1, Draw.fade(t.accent | 0xFF000000, 0.6F));
        if ((Boolean)this.numbers.get()) {
            int var10000 = Math.round(health);
            Component text = HudText.of(var10000 + (absorption > 0.0F ? "+" + Math.round(absorption) : "") + " / " + Math.round(max));
            g.drawString(MC.font, text, x + w / 2 - MC.font.width(text) / 2, y + 1, -1);
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && (Boolean)this.lowHealth.get() && MC.player != null && !MC.player.isCreative() && !MC.player.isSpectator()) {
            float ratio = MC.player.getHealth() / Math.max(1.0F, MC.player.getMaxHealth());
            if (!(ratio >= 0.3F) && !MC.player.isDeadOrDying()) {
                float pulse = 0.35F + 0.25F * (float)Math.sin(System.currentTimeMillis() / 180.0);
                float strength = (0.3F - ratio) / 0.3F * pulse + 0.15F;
                int red = Draw.fade(-65536, Math.min(0.75F, strength));
                int w = g.guiWidth();
                int h = g.guiHeight();
                int edge = Math.min(w, h) / 6;
                Draw.gradientV(g, 0, 0, w, edge, red, 16711680);
                Draw.gradientV(g, 0, h - edge, w, h, 16711680, red);
                Draw.gradientH(g, 0, 0, edge, h, red, 16711680);
                Draw.gradientH(g, w - edge, 0, w, h, 16711680, red);
            }
        }
    }
}

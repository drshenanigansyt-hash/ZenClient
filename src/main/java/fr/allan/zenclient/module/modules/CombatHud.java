package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.ZenSounds;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public class CombatHud extends Module {
    private final Setting.Bool damageDirection = this.add(new Setting.Bool("Damage direction", "A red arc on the side the last hit came from", true));
    private final Setting.Bool hitMarkers = this.add(new Setting.Bool("Hit markers", "A small cross around the crosshair when your hit lands", true));
    private final Setting.Bool hitSound = this.add(new Setting.Bool("Hit sound", "A short click with each hit marker", true));
    private long hurtAt;
    private float hurtDir;
    private long hitAt;

    public CombatHud() {
        super("Combat HUD", "A red arc where hits come from, and a hit marker when yours land.", Category.HUD);
    }

    public void onHurt(float direction) {
        this.hurtAt = System.currentTimeMillis();
        this.hurtDir = direction;
    }

    public void onAttack(Entity target) {
        if (this.isActive() && (Boolean)this.hitMarkers.get() && target instanceof LivingEntity living && living.isAlive()) {
            this.hitAt = System.currentTimeMillis();
            if ((Boolean)this.hitSound.get()) {
                ZenSounds.play(ZenSounds.CLICK, 0.6F);
            }
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (this.isActive() && MC.player != null && !MC.options.hideGui) {
            Theme t = ThemeManager.current();
            long now = System.currentTimeMillis();
            int cx = g.guiWidth() / 2;
            int cy = g.guiHeight() / 2;
            if ((Boolean)this.damageDirection.get() && now - this.hurtAt < 1500L) {
                float fade = 1.0F - (float)(now - this.hurtAt) / 1500.0F;
                double rel = Math.toRadians(this.hurtDir - 90.0F);

                for (int i = -10; i <= 10; i++) {
                    double a = rel + i * 0.04;
                    int px = cx + (int)Math.round(Math.sin(a) * 34.0);
                    int py = cy - (int)Math.round(Math.cos(a) * 34.0);
                    g.fill(px - 1, py - 1, px + 2, py + 2, Draw.fade(-53200, fade * (1.0F - Math.abs(i) / 12.0F)));
                }
            }

            if ((Boolean)this.hitMarkers.get() && now - this.hitAt < 250L) {
                float fade = 1.0F - (float)(now - this.hitAt) / 250.0F;
                int color = Draw.fade(-1, fade);

                for (int i = 3; i <= 6; i++) {
                    g.fill(cx - i, cy - i, cx - i + 1, cy - i + 1, color);
                    g.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, color);
                    g.fill(cx - i, cy + i, cx - i + 1, cy + i + 1, color);
                    g.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, color);
                }

                g.fill(cx, cy, cx + 1, cy + 1, Draw.fade(t.accent2 | 0xFF000000, fade));
            }
        }
    }
}

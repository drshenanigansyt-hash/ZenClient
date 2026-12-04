package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * A glowing ring that slides up and down around who you are fighting: the last enemy you hit (for a few seconds), else the
 * enemy under your crosshair, else (with "Nearest") the closest enemy. Only you see it.
 */
public class TargetGlow extends Module {
    private final Setting.Choice<Mode> mode = this.add(new Setting.Choice<>("Mode", "Wave: a ring sliding up and down with a trail. Ring: a still ring at their feet. Pulse: rings spreading out", Mode.WAVE));
    private final Setting.Bool nearest = this.add(new Setting.Bool("Nearest", "With no fight going on, ring the closest enemy", false));
    private final Setting.Number range = this.add(new Setting.Number("Range", "Only targets this close, in blocks", 8.0, 3.0, 32.0));
    private final Setting.Number speed = this.add(new Setting.Number("Speed", "How fast the ring moves", 1.0, 0.2, 3.0));
    private final Setting.Bool rainbow = this.add(new Setting.Bool("Rainbow", "Rainbow colours instead of the theme's", false));
    private LivingEntity hit;
    private long hitAt;

    public enum Mode {
        WAVE("Wave"),
        RING("Ring"),
        PULSE("Pulse");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }

    public TargetGlow() {
        super("Target Glow", "A glowing ring around the enemy you are fighting. Only you see it.", Category.STYLE);
    }

    /** Called after each of your attacks. */
    public void afterAttack(Entity target) {
        if (target instanceof LivingEntity l) {
            this.hit = l;
            this.hitAt = System.currentTimeMillis();
        }
    }

    private LivingEntity target() {
        if (MC.player == null) {
            return null;
        }
        double r = this.range.get();
        if (this.hit != null && this.hit.isAlive() && System.currentTimeMillis() - this.hitAt < 4000L && this.hit.distanceTo(MC.player) <= r) {
            return this.hit;
        }
        LivingEntity aimed = CombatUtil.aimed();
        if (aimed != null && aimed.distanceTo(MC.player) <= r) {
            return aimed;
        }
        return this.nearest.get() ? CombatUtil.nearestEnemy(r) : null;
    }

    public void draw(EspRenderer.Drawer drawer, float tickDelta) {
        LivingEntity t = this.target();
        if (t == null) {
            return;
        }
        Vec3 feet = t.getPosition(tickDelta);
        double w = t.getBbWidth() * 0.75 + 0.1;
        double h = t.getBbHeight();
        double time = System.currentTimeMillis() / 1000.0 * this.speed.get();
        Theme theme = ThemeManager.current();
        switch (this.mode.get()) {
            case WAVE -> {
                double k = (Math.sin(time * 2.0) + 1.0) / 2.0;
                double y = h * k;
                double dir = Math.cos(time * 2.0) >= 0.0 ? -1.0 : 1.0; // the trail follows behind the moving ring
                this.ring(drawer, feet.add(0.0, y, 0.0), w, 1.0F, time, theme);
                for (int i = 1; i <= 5; i++) {
                    double ty = Mth.clamp(y + dir * i * 0.06, 0.0, h);
                    this.ring(drawer, feet.add(0.0, ty, 0.0), w, 0.5F / i, time, theme);
                }
            }
            case RING -> {
                this.ring(drawer, feet.add(0.0, 0.03, 0.0), w, 1.0F, time, theme);
                this.ring(drawer, feet.add(0.0, 0.03, 0.0), w + 0.06, 0.35F, time, theme);
            }
            case PULSE -> {
                for (int i = 0; i < 3; i++) {
                    double k = (time * 0.8 + i / 3.0) % 1.0;
                    this.ring(drawer, feet.add(0.0, 0.03, 0.0), w * (0.4 + k), (float)(1.0 - k), time, theme);
                }
            }
        }
    }

    private void ring(EspRenderer.Drawer drawer, Vec3 c, double r, float alpha, double time, Theme t) {
        int segments = 36;
        for (int i = 0; i < segments; i++) {
            double a1 = time + i * Math.PI * 2.0 / segments;
            double a2 = time + (i + 1) * Math.PI * 2.0 / segments;
            float along = (float)i / segments;
            int color = this.rainbow.get()
                ? Mth.hsvToArgb((float)((time / 3.0 + along) % 1.0), 0.6F, 1.0F, 255)
                : Draw.lerp(t.accent2 | 0xFF000000, t.accent | 0xFF000000, Math.abs(along * 2.0F - 1.0F));
            drawer.line(c.x + Math.cos(a1) * r, c.y, c.z + Math.sin(a1) * r, c.x + Math.cos(a2) * r, c.y, c.z + Math.sin(a2) * r, EspRenderer.alpha(color, alpha));
        }
    }
}

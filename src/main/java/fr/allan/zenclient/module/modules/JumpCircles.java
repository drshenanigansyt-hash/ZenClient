package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.render.EspRenderer;
import fr.allan.zenclient.setting.Setting;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A ring that spreads out on the ground and fades where you jump (and land, if you want). Only you see it. */
public class JumpCircles extends Module {
    private final Setting.Number radius = this.add(new Setting.Number("Radius", "How wide the ring spreads, in blocks", 1.4, 0.5, 4.0));
    private final Setting.Number duration = this.add(new Setting.Number("Duration", "How long a ring lasts, in seconds", 0.9, 0.3, 3.0));
    private final Setting.Bool landing = this.add(new Setting.Bool("On landing", "Also a ring where you land", false));
    private final Setting.Bool glow = this.add(new Setting.Bool("Glow", "Two softer rings around the main one", true));
    private final Setting.Bool rainbow = this.add(new Setting.Bool("Rainbow", "Rainbow colours instead of the theme's", false));
    private final Deque<Circle> circles = new ArrayDeque<>();
    private boolean wasOnGround = true;

    private record Circle(Vec3 at, long start) {
    }

    public JumpCircles() {
        super("Jump Circles", "A ring spreads out on the ground where you jump. Only you see it.", Category.STYLE);
    }

    @Override
    public void onDisable() {
        this.circles.clear();
    }

    @Override
    public void onTick() {
        if (MC.player == null) {
            return;
        }
        boolean ground = MC.player.onGround();
        boolean jumped = this.wasOnGround && !ground && MC.player.getDeltaMovement().y > 0.2;
        boolean landed = !this.wasOnGround && ground;
        if (jumped || landed && this.landing.get()) {
            this.circles.addLast(new Circle(MC.player.position().add(0.0, 0.02, 0.0), System.currentTimeMillis()));
            while (this.circles.size() > 12) {
                this.circles.pollFirst();
            }
        }
        this.wasOnGround = ground;
    }

    public void draw(EspRenderer.Drawer drawer, float tickDelta) {
        long now = System.currentTimeMillis();
        long life = (long)(this.duration.get() * 1000.0);
        this.circles.removeIf(c -> now - c.start() > life);
        Theme t = ThemeManager.current();
        for (Circle c : this.circles) {
            float k = (float)(now - c.start()) / life;
            // ease out: fast spread, slow finish
            double r = this.radius.get() * (1.0 - Math.pow(1.0 - k, 3.0));
            float alpha = 1.0F - k;
            this.ring(drawer, c.at(), r, alpha, now, t);
            if (this.glow.get()) {
                this.ring(drawer, c.at(), r * 0.92, alpha * 0.45F, now, t);
                this.ring(drawer, c.at(), r * 0.84, alpha * 0.2F, now, t);
            }
        }
    }

    private void ring(EspRenderer.Drawer drawer, Vec3 c, double r, float alpha, long now, Theme t) {
        int segments = 40;
        for (int i = 0; i < segments; i++) {
            double a1 = i * Math.PI * 2.0 / segments;
            double a2 = (i + 1) * Math.PI * 2.0 / segments;
            float along = (float)i / segments;
            int color = this.rainbow.get()
                ? Mth.hsvToArgb((now / 2000.0F + along) % 1.0F, 0.6F, 1.0F, 255)
                : Draw.lerp(t.accent2 | 0xFF000000, t.accent | 0xFF000000, Math.abs(along * 2.0F - 1.0F));
            drawer.line(c.x + Math.cos(a1) * r, c.y, c.z + Math.sin(a1) * r, c.x + Math.cos(a2) * r, c.y, c.z + Math.sin(a2) * r, EspRenderer.alpha(color, alpha));
        }
    }
}

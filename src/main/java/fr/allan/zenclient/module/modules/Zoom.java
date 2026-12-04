package fr.allan.zenclient.module.modules;

import com.mojang.blaze3d.platform.InputConstants;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;

public class Zoom extends Module {
    private final Setting.Number factor = this.add(new Setting.Number("Zoom", "How many times closer things look", 4.0, 1.5, 50.0).curved(2.0));
    private final Setting.Bool slowMouse = this.add(new Setting.Bool("Slower mouse", "Turn slower while zoomed, so aiming stays precise", true));
    private final Setting.Bool smooth = this.add(new Setting.Bool("Smooth", "Zoom in and out gradually instead of all at once", true));
    private final Setting.Bool scroll = this.add(new Setting.Bool("Scroll to adjust", "While zoomed, the mouse wheel zooms further in or out", true));
    private float current = 1.0F;
    private float extra = 1.0F;
    private long lastNanos;

    public Zoom() {
        super("Zoom", "Hold its key to zoom in, like a spyglass.", Category.CAMERA);
        this.defaultKey(67);
    }

    @Override
    public boolean holdsKey() {
        return true;
    }

    public boolean zooming() {
        return this.isActive() && MC.screen == null && this.keybind >= 0 && InputConstants.isKeyDown(MC.getWindow(), this.keybind);
    }

    public float apply(float fov) {
        if (!this.isActive()) {
            this.current = 1.0F;
            return fov;
        }

        long now = System.nanoTime();
        float dt = this.lastNanos == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.lastNanos) / 1.0E9F);
        this.lastNanos = now;
        boolean on = this.zooming();
        if (!on) {
            this.extra = 1.0F;
        }

        float target = on ? ((Double)this.factor.get()).floatValue() * this.extra : 1.0F;
        this.current = this.smooth.get() ? this.current + (target - this.current) * Math.min(1.0F, dt * 14.0F) : target;
        if (!on && this.current < 1.002F) {
            this.current = 1.0F;
        }

        return fov / this.current;
    }

    public boolean scroll(double amount) {
        if (this.zooming() && (Boolean)this.scroll.get() && amount != 0.0) {
            this.extra = (float)Math.max(0.25, Math.min(10.0, this.extra * (amount > 0.0 ? 1.2 : 0.8333333333333334)));
            return true;
        } else {
            return false;
        }
    }

    public double mouseScale() {
        return this.zooming() && this.slowMouse.get() ? 1.0 / Math.max(1.0F, this.current) : 1.0;
    }
}

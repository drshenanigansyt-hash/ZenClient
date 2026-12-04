package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.HashMap;
import java.util.Map;

public class EspLook extends Module {
    private static final long FADE_MS = 350L;
    private final Setting.Choice<EspLook.Style> style = this.add(new Setting.Choice<>("Style", "How the targets are drawn", EspLook.Style.BOX));
    private final Setting.Number fillOpacity = this.add(new Setting.Number("Fill opacity", "How solid the filled boxes and the glow are", 0.2, 0.05, 0.8));
    private final Setting.Bool fadeIn = this.add(new Setting.Bool("Fade in", "New targets appear gently instead of all at once", true));
    private final Setting.Bool gradientTracers = this.add(
        new Setting.Bool("Gradient tracers", "Tracers start clear at the crosshair and get their colour toward the target", true)
    );
    private final Map<Object, long[]> seen = new HashMap<>();
    private long frame;
    private long lastPrune;

    public EspLook() {
        super("ESP Look", "The look of every ESP: boxes, corners, filled boxes or a glow, and how targets appear.", Category.STYLE);
    }

    @Override
    public boolean showInList() {
        return false;
    }

    public EspLook.Style style() {
        return this.isActive() ? this.style.get() : EspLook.Style.BOX;
    }

    public float fillOpacity() {
        return ((Double)this.fillOpacity.get()).floatValue();
    }

    public boolean gradientTracers() {
        return this.isActive() && (Boolean)this.gradientTracers.get();
    }

    public void startFrame() {
        this.frame = System.currentTimeMillis();
        if (this.frame - this.lastPrune > 2000L) {
            this.lastPrune = this.frame;
            this.seen.values().removeIf(v -> this.frame - v[1] > 2000L);
        }
    }

    public float fade(Object key) {
        if (this.isActive() && (Boolean)this.fadeIn.get() && key != null) {
            long[] v = this.seen.get(key);
            if (v == null) {
                this.seen.put(key, new long[]{this.frame, this.frame});
                return 0.0F;
            } else {
                v[1] = this.frame;
                return Math.min(1.0F, (float)(this.frame - v[0]) / 350.0F);
            }
        } else {
            return 1.0F;
        }
    }

    public enum Style {
        BOX("Box"),
        CORNERS("Corners"),
        FILLED("Filled"),
        GLOW("Glow");

        private final String label;

        Style(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}

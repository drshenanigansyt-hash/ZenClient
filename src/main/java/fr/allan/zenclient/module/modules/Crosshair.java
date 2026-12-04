package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.Draw;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

public class Crosshair extends Module {
    private final Setting.Choice<Crosshair.Shape> shape = this.add(new Setting.Choice<>("Shape", "What the crosshair looks like", Crosshair.Shape.CROSS_DOT));
    private final Setting.Color color = this.add(new Setting.Color("Colour", "", -1));
    private final Setting.Number size = this.add(new Setting.Number("Size", "Length of each arm (pixels)", 4.0, 1.0, 16.0));
    private final Setting.Number gap = this.add(new Setting.Number("Gap", "Space in the middle (pixels)", 2.0, 0.0, 10.0));
    private final Setting.Number thickness = this.add(new Setting.Number("Thickness", "Width of the lines (pixels)", 1.0, 1.0, 4.0));
    private final Setting.Bool dynamic = this.add(new Setting.Bool("Dynamic", "The gap opens while you move or jump", true));
    private final Setting.Bool cooldown = this.add(new Setting.Bool("Attack cooldown", "A thin bar under the crosshair while your attack recharges", true));
    private float spread;
    private long lastFrame;

    public Crosshair() {
        super("Crosshair", "Your own crosshair: shape, colour, size, and a gap that opens as you move.", Category.HUD);
    }

    public void draw(GuiGraphics g) {
        if (MC.player != null) {
            Theme t = ThemeManager.current();
            long now = System.currentTimeMillis();
            float dt = this.lastFrame == 0L ? 0.0F : Math.min(0.1F, (float)(now - this.lastFrame) / 1000.0F);
            this.lastFrame = now;
            float target = 0.0F;
            if ((Boolean)this.dynamic.get()) {
                Vec3 v = MC.player.getDeltaMovement();
                target = (float)Math.min(6.0, Math.sqrt(v.x * v.x + v.z * v.z) * 14.0) + (MC.player.onGround() ? 0.0F : 3.0F);
            }

            this.spread = this.spread + (target - this.spread) * Math.min(1.0F, dt * 12.0F);
            int cx = g.guiWidth() / 2;
            int cy = g.guiHeight() / 2;
            int c = (Integer)this.color.get();
            int len = ((Double)this.size.get()).intValue();
            int th = ((Double)this.thickness.get()).intValue();
            int gp = ((Double)this.gap.get()).intValue() + Math.round(this.spread);
            int half = th / 2;
            Crosshair.Shape s = this.shape.get();
            g.nextStratum();
            if (s == Crosshair.Shape.CROSS || s == Crosshair.Shape.CROSS_DOT) {
                g.fill(cx - gp - len, cy - half, cx - gp, cy - half + th, c);
                g.fill(cx + gp + 1, cy - half, cx + gp + 1 + len, cy - half + th, c);
                g.fill(cx - half, cy - gp - len, cx - half + th, cy - gp, c);
                g.fill(cx - half, cy + gp + 1, cx - half + th, cy + gp + 1 + len, c);
            }

            if (s == Crosshair.Shape.DOT || s == Crosshair.Shape.CROSS_DOT) {
                g.fill(cx - half, cy - half, cx - half + th, cy - half + th, c);
            }

            if (s == Crosshair.Shape.CIRCLE) {
                int r = gp + len;

                for (int i = 0; i < 48; i++) {
                    double a = i * Math.PI / 24.0;
                    int px = cx + (int)Math.round(Math.cos(a) * r);
                    int py = cy + (int)Math.round(Math.sin(a) * r);
                    g.fill(px, py, px + th, py + th, c);
                }
            }

            if ((Boolean)this.cooldown.get()) {
                float charge = MC.player.getAttackStrengthScale(0.0F);
                if (charge < 1.0F) {
                    int w = 16;
                    int y = cy + gp + len + 4;
                    g.fill(cx - w / 2, y, cx + w / 2, y + 1, Integer.MIN_VALUE);
                    g.fill(cx - w / 2, y, cx - w / 2 + Math.round(w * charge), y + 1, Draw.lerp(t.accent2 | 0xFF000000, t.accent | 0xFF000000, charge));
                }
            }
        }
    }

    public enum Shape {
        CROSS("Cross"),
        CROSS_DOT("Cross and dot"),
        DOT("Dot"),
        CIRCLE("Circle");

        private final String label;

        Shape(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return this.label;
        }
    }
}

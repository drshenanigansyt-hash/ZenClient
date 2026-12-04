package fr.allan.zenclient.gui;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Moves the HUD elements: drag one (it snaps to the screen edges, the centre and the other elements, with guide lines;
 * hold Shift to place it freely), scroll to resize, right click to put it back. Click one to select it, then the arrow
 * keys nudge it (Shift: 10 px), + / - resize it and R resets it.
 */
public class HudEditorScreen extends Screen {
    private static final float SNAP = 5.0F;
    private final Screen parent;
    private String dragging;
    private String selected;
    private float grabX;
    private float grabY;
    private float guideX = Float.NaN;
    private float guideY = Float.NaN;
    private long openedAt;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("HUD"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HudLayout.editing = true;
        if (this.openedAt == 0L) {
            this.openedAt = System.currentTimeMillis();
        }
    }

    @Override
    public void removed() {
        HudLayout.editing = false;
        Config.save();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partialTick) {
    }

    private HudLayout.Frame under(double mx, double my) {
        HudLayout.Frame found = null;
        for (HudLayout.Frame f : HudLayout.frames()) {
            if (mx >= f.x() && mx < f.x() + f.w() && my >= f.y() && my < f.y() + f.h()) {
                found = f;
            }
        }
        return found;
    }

    private HudLayout.Frame frame(String id) {
        for (HudLayout.Frame f : HudLayout.frames()) {
            if (f.id().equals(id)) {
                return f;
            }
        }
        return null;
    }

    private int[] resetBox() {
        String label = Lang.t("Reset all");
        int w = this.font.width(label) + 16;
        return new int[]{this.width - w - 8, 8, w, 18};
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        int acc = t.accent | 0xFF000000;
        int acc2 = t.accent2 | 0xFF000000;
        float in = Math.min(1.0F, (System.currentTimeMillis() - this.openedAt) / 300.0F);
        // a faint grid and the centre lines, so things line up by eye too
        g.fill(0, 0, this.width, this.height, Draw.fade(0xFF000000, 0.25F * in));
        int grid = Draw.fade(0xFFFFFFFF, 0.04F * in);
        for (int x = 0; x < this.width; x += 20) {
            g.fill(x, 0, x + 1, this.height, grid);
        }
        for (int y = 0; y < this.height; y += 20) {
            g.fill(0, y, this.width, y + 1, grid);
        }
        int centre = Draw.fade(acc, 0.18F * in);
        g.fill(this.width / 2, 0, this.width / 2 + 1, this.height, centre);
        g.fill(0, this.height / 2, this.width, this.height / 2 + 1, centre);

        HudLayout.Frame hover = this.under(mx, my);
        int count = 0;
        for (HudLayout.Frame f : HudLayout.frames()) {
            count++;
            boolean drag = f.id().equals(this.dragging);
            boolean sel = f.id().equals(this.selected);
            boolean hv = hover != null && f.id().equals(hover.id());
            int color = drag || sel ? acc2 : hv ? Draw.fade(acc2, 0.85F) : Draw.fade(acc, 0.6F);
            if (drag || hv || sel) {
                g.fill(f.x(), f.y(), f.x() + f.w(), f.y() + f.h(), Draw.fade(acc, drag ? 0.2F : 0.1F));
            }
            g.fill(f.x() - 1, f.y() - 1, f.x() + f.w() + 1, f.y(), color);
            g.fill(f.x() - 1, f.y() + f.h(), f.x() + f.w() + 1, f.y() + f.h() + 1, color);
            g.fill(f.x() - 1, f.y(), f.x(), f.y() + f.h(), color);
            g.fill(f.x() + f.w(), f.y(), f.x() + f.w() + 1, f.y() + f.h(), color);
            // corner handles
            for (int[] c : new int[][]{{f.x(), f.y()}, {f.x() + f.w(), f.y()}, {f.x(), f.y() + f.h()}, {f.x() + f.w(), f.y() + f.h()}}) {
                g.fill(c[0] - 2, c[1] - 2, c[0] + 2, c[1] + 2, color);
            }
            if (drag || hv || sel) {
                HudLayout.Placement p = HudLayout.placement(f.id());
                String name = Lang.t(f.id()) + "  " + Math.round(p.scale * 100.0F) + "%";
                int nw = this.font.width(name) + 8;
                int ny = f.y() > 14 ? f.y() - 13 : f.y() + f.h() + 3;
                g.fill(f.x(), ny, f.x() + nw, ny + 11, Draw.fade(0xFF0A0C14, 0.85F));
                g.drawString(this.font, name, f.x() + 4, ny + 2, acc2, false);
            }
        }
        // snap guides
        if (this.dragging != null) {
            if (!Float.isNaN(this.guideX)) {
                int gx = Math.round(this.guideX);
                g.fill(gx, 0, gx + 1, this.height, Draw.fade(acc2, 0.9F));
            }
            if (!Float.isNaN(this.guideY)) {
                int gy = Math.round(this.guideY);
                g.fill(0, gy, this.width, gy + 1, Draw.fade(acc2, 0.9F));
            }
        }

        // help bar and Reset all
        String help = count == 0
            ? Lang.t("No HUD element is on: switch some on in the HUD category, then come back")
            : Lang.t("Drag to move (Shift: no snapping) · wheel to resize · right click resets · arrows nudge · Esc when done");
        int hw = this.font.width(help);
        int hx = (this.width - hw) / 2;
        g.fill(hx - 8, 8, hx + hw + 8, 26, Draw.fade(0xFF0A0C14, 0.85F * in));
        g.fill(hx - 8, 26, hx + hw + 8, 27, Draw.fade(acc, 0.6F * in));
        g.drawString(this.font, help, hx, 13, Draw.fade(0xFFFFFFFF, in), false);
        int[] r = this.resetBox();
        boolean rh = mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
        g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], rh ? Draw.fade(0xFFFF6E5A, 0.35F) : Draw.fade(0xFF0A0C14, 0.85F));
        g.fill(r[0], r[1] + r[3] - 1, r[0] + r[2], r[1] + r[3], Draw.fade(0xFFFF6E5A, 0.8F));
        g.drawString(this.font, Lang.t("Reset all"), r[0] + 8, r[1] + 5, 0xFFFFD9D2, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int[] r = this.resetBox();
        if (event.x() >= r[0] && event.x() < r[0] + r[2] && event.y() >= r[1] && event.y() < r[1] + r[3]) {
            HudLayout.resetAll();
            this.selected = null;
            return true;
        }
        HudLayout.Frame f = this.under(event.x(), event.y());
        if (f == null) {
            this.selected = null;
            return super.mouseClicked(event, doubleClick);
        }
        this.selected = f.id();
        if (event.button() == 1) {
            HudLayout.reset(f.id());
            return true;
        }
        this.dragging = f.id();
        this.grabX = (float)event.x() - f.x();
        this.grabY = (float)event.y() - f.y();
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.dragging == null) {
            return super.mouseDragged(event, dx, dy);
        }
        HudLayout.Frame f = this.frame(this.dragging);
        if (f == null) {
            return true;
        }
        HudLayout.Placement p = HudLayout.placement(this.dragging);
        float baseX = f.x() - p.dx;
        float baseY = f.y() - p.dy;
        float wantX = (float)event.x() - this.grabX;
        float wantY = (float)event.y() - this.grabY;
        this.guideX = Float.NaN;
        this.guideY = Float.NaN;
        if (!this.shift()) {
            float[] sx = this.snap(wantX, f.w(), this.width, true);
            float[] sy = this.snap(wantY, f.h(), this.height, false);
            wantX = sx[0];
            wantY = sy[0];
            this.guideX = sx[1];
            this.guideY = sy[1];
        }
        wantX = Math.max(0.0F, Math.min(this.width - f.w(), wantX));
        wantY = Math.max(0.0F, Math.min(this.height - f.h(), wantY));
        p.dx = wantX - baseX;
        p.dy = wantY - baseY;
        return true;
    }

    /** Snaps one axis: the element's start, middle or end to the screen edges, the centre, or another element's edges. */
    private float[] snap(float pos, int size, int screen, boolean horizontal) {
        float best = SNAP + 1.0F;
        float result = pos;
        float guide = Float.NaN;
        java.util.List<Float> targets = new java.util.ArrayList<>(java.util.List.of(4.0F, screen / 2.0F, screen - 4.0F));
        for (HudLayout.Frame o : HudLayout.frames()) {
            if (o.id().equals(this.dragging)) {
                continue;
            }
            int s = horizontal ? o.x() : o.y();
            int l = horizontal ? o.w() : o.h();
            targets.add((float)s);
            targets.add(s + l / 2.0F);
            targets.add((float)(s + l));
            targets.add((float)(s + l + 2)); // just after it, stacked with a 2 px gap
            targets.add((float)(s - 2));
        }
        float[] anchors = {0.0F, size / 2.0F, size};
        for (float target : targets) {
            for (float a : anchors) {
                float d = Math.abs(pos + a - target);
                if (d < best) {
                    best = d;
                    result = target - a;
                    guide = target;
                }
            }
        }
        return new float[]{result, guide};
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.dragging = null;
        this.guideX = Float.NaN;
        this.guideY = Float.NaN;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        HudLayout.Frame f = this.under(x, y);
        if (f != null) {
            this.resize(f.id(), (float)Math.signum(vertical) * 0.1F);
        }
        return true;
    }

    private void resize(String id, float by) {
        HudLayout.Placement p = HudLayout.placement(id);
        p.scale = Math.max(0.3F, Math.min(4.0F, Math.round((p.scale + by) * 10.0F) / 10.0F));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (this.selected != null) {
            HudLayout.Placement p = HudLayout.placement(this.selected);
            float step = this.shift() ? 10.0F : 1.0F;
            switch (key) {
                case 262 -> p.dx += step;
                case 263 -> p.dx -= step;
                case 264 -> p.dy += step;
                case 265 -> p.dy -= step;
                case 61, 334 -> this.resize(this.selected, 0.1F);
                case 45, 333 -> this.resize(this.selected, -0.1F);
                case 82 -> HudLayout.reset(this.selected);
                default -> {
                    return super.keyPressed(event);
                }
            }
            return true;
        }
        return super.keyPressed(event);
    }

    private boolean shift() {
        var w = this.minecraft.getWindow();
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(w, 340) || com.mojang.blaze3d.platform.InputConstants.isKeyDown(w, 344);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}

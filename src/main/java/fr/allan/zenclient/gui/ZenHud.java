package fr.allan.zenclient.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;

public final class ZenHud {
    private static final int GLASS = -1072689128;
    private static float selX = Float.NaN;
    private static long selLast;
    private static float slotX;
    private static float slotY;
    private static float slotAlpha;
    private static long slotLast;

    private ZenHud() {
    }

    private static int opaque(int rgb) {
        return rgb | 0xFF000000;
    }

    private static float step(long lastNs, long nowNs) {
        long gap = nowNs - lastNs;
        return lastNs != 0L && gap <= 300000000L ? Math.min(0.1F, (float)gap / 1.0E9F) : -1.0F;
    }

    private static float approach(float dt, float speed) {
        return 1.0F - (float)Math.exp(-dt * speed);
    }

    public static void hotbar(GuiGraphics g, int x, int y, int w, int h) {
        Theme t = ThemeManager.current();
        long now = System.currentTimeMillis();
        int accent = opaque(t.accent);
        int border = opaque(t.border);
        float breathe = 0.5F + 0.5F * (float)Math.sin(now / 900.0);
        Draw.chamfer(g, x, y, x + w, y + h, -1072689128, 3);
        Draw.outline(g, x, y, x + w, y + h, Draw.fade(Draw.lerp(border, accent, 0.4F), 0.9F), 3);

        for (int i = 0; i < 8; i++) {
            int sx = x + 21 + i * 20;
            g.fill(sx, y + 5, sx + 1, y + h - 5, Draw.fade(border, 0.4F));
        }

        int mid = x + w / 2;
        Draw.gradientH(g, x + 8, y, mid, y + 1, Draw.fade(accent, 0.0F), Draw.fade(accent, 0.25F + 0.3F * breathe));
        Draw.gradientH(g, mid, y, x + w - 8, y + 1, Draw.fade(accent, 0.25F + 0.3F * breathe), Draw.fade(accent, 0.0F));
        float drift = (float)(now % 5200L) / 5200.0F;
        int light = x + 4 + Math.round(drift * (w - 8));
        int from = Math.max(x + 3, light - 14);
        int to = Math.min(x + w - 3, light + 14);
        if (to > from) {
            Draw.gradientH(g, from, y + 2, Math.max(from, Math.min(to, light)), y + h - 2, Draw.fade(accent, 0.0F), Draw.fade(accent, 0.1F));
            Draw.gradientH(g, Math.max(from, Math.min(to, light)), y + 2, to, y + h - 2, Draw.fade(accent, 0.1F), Draw.fade(accent, 0.0F));
        }
    }

    public static void selection(GuiGraphics g, int x, int y, int w, int h) {
        Theme t = ThemeManager.current();
        long nowNs = System.nanoTime();
        long now = System.currentTimeMillis();
        float dt = step(selLast, nowNs);
        selLast = nowNs;
        if (!Float.isNaN(selX) && !(dt < 0.0F) && !(Math.abs(selX - x) > 400.0F)) {
            selX = selX + (x - selX) * approach(dt, 22.0F);
        } else {
            selX = x;
        }

        int left = Math.round(selX);
        int accent = opaque(t.accent);
        int accent2 = opaque(t.accent2);
        float pulse = 0.5F + 0.5F * (float)Math.sin(now / 260.0);
        int x1 = left + 2;
        int y1 = y + 2;
        int x2 = left + w - 2;
        int y2 = y + h - 1;
        Draw.halo(g, x1, y1, x2, y2, accent, 3, 1.0F + 0.5F * pulse);
        g.fill(x1, y1, x2, y2, Draw.fade(accent, 0.16F + 0.08F * pulse));
        g.fill(x1, y1, x2, y1 + 1, accent);
        Draw.brackets(g, x1 - 1, y1 - 1, x2 + 1, y2 + 1, Draw.lerp(accent, accent2, pulse), 4);
    }

    public static void slotBack(GuiGraphics g, Slot hovered) {
        Theme t = ThemeManager.current();
        long nowNs = System.nanoTime();
        float dt = step(slotLast, nowNs);
        slotLast = nowNs;
        if (dt < 0.0F) {
            slotAlpha = 0.0F;
            dt = 0.1F;
        }

        if (hovered != null && hovered.isHighlightable()) {
            if (slotAlpha <= 0.02F) {
                slotX = hovered.x;
                slotY = hovered.y;
            } else {
                float k = approach(dt, 26.0F);
                slotX = slotX + (hovered.x - slotX) * k;
                slotY = slotY + (hovered.y - slotY) * k;
            }

            slotAlpha = Math.min(1.0F, slotAlpha + dt * 10.0F);
        } else {
            slotAlpha = Math.max(0.0F, slotAlpha - dt * 8.0F);
        }

        if (!(slotAlpha <= 0.0F)) {
            int accent = opaque(t.accent);
            int x = Math.round(slotX);
            int y = Math.round(slotY);
            float pulse = 0.5F + 0.5F * (float)Math.sin(System.currentTimeMillis() / 240.0);
            Draw.halo(g, x - 1, y - 1, x + 17, y + 17, accent, 3, (0.9F + 0.4F * pulse) * slotAlpha);
            g.fill(x, y, x + 16, y + 16, Draw.fade(accent, (0.18F + 0.08F * pulse) * slotAlpha));
        }
    }

    public static void slotFront(GuiGraphics g) {
        if (!(slotAlpha <= 0.0F)) {
            Theme t = ThemeManager.current();
            float pulse = 0.5F + 0.5F * (float)Math.sin(System.currentTimeMillis() / 240.0);
            int x = Math.round(slotX);
            int y = Math.round(slotY);
            int out = 2 - Math.round(pulse);
            Draw.brackets(g, x - out, y - out, x + 16 + out, y + 16 + out, Draw.fade(Draw.lerp(opaque(t.accent), opaque(t.accent2), pulse), slotAlpha), 3);
        }
    }
}

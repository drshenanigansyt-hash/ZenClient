package fr.allan.zenclient.gui;

import net.minecraft.client.gui.GuiGraphics;

public final class ZenPause {
    private static long openedAt;
    private static Object last;

    private ZenPause() {
    }

    private static int opaque(int rgb) {
        return rgb | 0xFF000000;
    }

    private static float opening(Object owner, long now) {
        if (owner != last) {
            last = owner;
            openedAt = now;
        }

        float open = Math.min(1.0F, (float)(now - openedAt) / 450.0F);
        return 1.0F - (1.0F - open) * (1.0F - open) * (1.0F - open);
    }

    public static void backdrop(GuiGraphics g, Object owner, int w, int h) {
        long now = System.currentTimeMillis();
        backdrop(g, w, h, now, opening(owner, now));
    }

    public static void draw(GuiGraphics g, Object owner, int w, int h, int[] bounds) {
        draw(g, owner, w, h, bounds, System.currentTimeMillis());
    }

    public static void draw(GuiGraphics g, Object owner, int w, int h, int[] bounds, long now) {
        float e = opening(owner, now);
        backdrop(g, w, h, now, e);
        panel(g, w, h, bounds, now, e);
    }

    private static void backdrop(GuiGraphics g, int w, int h, long now, float e) {
        Theme t = ThemeManager.current();
        int accent = opaque(t.accent);
        int accent2 = opaque(t.accent2);
        float breathe = 0.5F + 0.5F * (float)Math.sin(now / 1400.0);
        g.fill(0, 0, w, h, Cyber.alpha(Draw.lerp(-16381420, accent, 0.06F), 0.58F * e));
        int edge = Math.max(24, w / 14);
        float glow = (0.14F + 0.07F * breathe) * e;
        Draw.gradientH(g, 0, 0, edge, h, Cyber.alpha(accent, glow), Cyber.alpha(accent, 0.0F));
        Draw.gradientH(g, w - edge, 0, w, h, Cyber.alpha(accent2, 0.0F), Cyber.alpha(accent2, glow));
        Draw.gradientV(g, 0, h - edge / 2, w, h, Cyber.alpha(accent, 0.0F), Cyber.alpha(accent, glow * 0.8F));

        for (int y = 0; y < h; y += 4) {
            g.fill(0, y, w, y + 1, Cyber.alpha(accent, 0.045F * e));
        }

        float sweep = (float)(now % 6500L) / 6500.0F;
        int band = Math.round(sweep * (h + 80)) - 40;
        Draw.gradientV(g, 0, band - 26, w, band, Cyber.alpha(accent, 0.0F), Cyber.alpha(accent, 0.09F * e));
        g.fill(0, band, w, band + 1, Cyber.alpha(accent, 0.26F * e));
        int horizon = Math.round(h * 0.64F);
        float flow = (float)(now % 2600L) / 2600.0F;

        for (int k = 0; k < 9; k++) {
            float p = (k + flow) / 9.0F;
            float y = horizon + (h - horizon) * p * p;
            g.fill(0, Math.round(y), w, Math.round(y) + 1, Cyber.alpha(accent, (0.04F + 0.18F * p) * e));
        }

        for (int i = -9; i <= 9; i++) {
            float xTop = w / 2.0F + (float)i * w / 70.0F;
            float xBottom = w / 2.0F + (float)i * w / 9.0F;
            Cyber.line(g, xTop, horizon, xBottom, h, 1.0F, Cyber.alpha(i % 3 == 0 ? accent2 : accent, 0.1F * e));
        }

        for (int i = 0; i < 38; i++) {
            float depth = 0.3F + 0.7F * Cyber.random(i * 5 + 3);
            float speed = 14.0F + 46.0F * depth;
            float y = h - ((float)now / 1000.0F * speed + Cyber.random(i * 5 + 2) * h) % (h + 12.0F) + 6.0F;
            float x = Cyber.random(i * 5 + 1) * w + (float)Math.sin(now / 1700.0 + i) * 7.0F * depth;
            int size = depth > 0.75F ? 2 : 1;
            int px = Math.round(x);
            int py = Math.round(y);
            g.fill(px, py, px + size, py + size, Cyber.alpha(i % 4 == 0 ? accent2 : accent, (0.22F + 0.45F * depth) * e));
        }

        Draw.brackets(g, 8, 8, w - 8, h - 8, Cyber.alpha(accent, 0.4F * e), Math.round(14.0F + 8.0F * breathe));
    }

    private static void panel(GuiGraphics g, int w, int h, int[] bounds, long now, float e) {
        Theme t = ThemeManager.current();
        int accent = opaque(t.accent);
        int accent2 = opaque(t.accent2);
        float breathe = 0.5F + 0.5F * (float)Math.sin(now / 1400.0);
        int[] b = bounds != null ? bounds : new int[]{w / 2 - 102, h / 4, w / 2 + 102, h / 4 + 150};
        int x1 = b[0] - 18;
        int x2 = b[2] + 18;
        int y1 = b[1] - 12;
        int y2 = b[3] + 14;
        int mid = (y1 + y2) / 2;
        int half = Math.round((y2 - y1) / 2.0F * e);
        int top = mid - half;
        int bottom = mid + half;
        Draw.halo(g, x1, top, x2, bottom, accent, 4, 0.55F * e);
        Draw.chamfer(g, x1, top, x2, bottom, Cyber.alpha(-16315368, 0.55F * e), 6);
        Draw.outline(g, x1, top, x2, bottom, Cyber.alpha(accent, 0.7F * e), 6);
        if (e > 0.6F) {
            float shown = (e - 0.6F) / 0.4F;

            for (int i = 0; i < 3; i++) {
                float blink = 0.3F + 0.7F * (0.5F + 0.5F * (float)Math.sin(now / 420.0 - i * 1.2));
                int lx = x2 - 14 - i * 7;
                g.fill(lx, top + 5, lx + 3, top + 8, Cyber.alpha(i == 0 ? accent2 : accent, blink * shown));
            }
        }

        int run = 46;
        float lap = (float)(now % 3200L) / 3200.0F;
        int rx = x1 + Math.round(lap * (x2 - x1 + run)) - run;
        lightSegment(g, Math.max(x1 + 6, rx), Math.min(x2 - 6, rx + run), top, accent, e);
        int bx = x2 - Math.round(lap * (x2 - x1 + run));
        lightSegment(g, Math.max(x1 + 6, bx), Math.min(x2 - 6, bx + run), bottom - 1, accent2, e);
        int slide = Math.round((1.0F - e) * 18.0F);
        Draw.brackets(g, x1 - 4 - slide, top - 4 - slide, x2 + 4 + slide, bottom + 4 + slide, Cyber.alpha(accent, 0.9F * e), 8 + Math.round(2.0F * breathe));
    }

    private static void lightSegment(GuiGraphics g, int from, int to, int y, int color, float e) {
        if (to - from >= 4) {
            int centre = (from + to) / 2;
            Draw.gradientH(g, from, y, centre, y + 1, Cyber.alpha(color, 0.0F), Cyber.alpha(color, 0.95F * e));
            Draw.gradientH(g, centre, y, to, y + 1, Cyber.alpha(color, 0.95F * e), Cyber.alpha(color, 0.0F));
        }
    }
}

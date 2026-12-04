package fr.allan.zenclient.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

public final class Draw {
    private Draw() {
    }

    public static void chamfer(GuiGraphics g, int x1, int y1, int x2, int y2, int color, int cut) {
        int c = Math.max(0, Math.min(cut, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));

        for (int j = 0; j < c; j++) {
            g.fill(x1 + (c - j), y1 + j, x2, y1 + j + 1, color);
        }

        g.fill(x1, y1 + c, x2, y2 - c, color);

        for (int j = 0; j < c; j++) {
            g.fill(x1, y2 - c + j, x2 - (j + 1), y2 - c + j + 1, color);
        }
    }

    public static void round(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(x1 + 2, y1, x2 - 2, y1 + 1, color);
        g.fill(x1 + 1, y1 + 1, x2 - 1, y1 + 2, color);
        g.fill(x1, y1 + 2, x2, y2 - 2, color);
        g.fill(x1 + 1, y2 - 2, x2 - 1, y2 - 1, color);
        g.fill(x1 + 2, y2 - 1, x2 - 2, y2, color);
    }

    public static void bordered(GuiGraphics g, int x1, int y1, int x2, int y2, int fill, int border) {
        chamfer(g, x1 - 1, y1 - 1, x2 + 1, y2 + 1, border, 4);
        chamfer(g, x1, y1, x2, y2, fill, 3);
    }

    public static void outline(GuiGraphics g, int x1, int y1, int x2, int y2, int color, int cut) {
        int c = Math.max(0, Math.min(cut, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        g.fill(x1 + c, y1, x2 - c, y1 + 1, color);
        g.fill(x1 + c, y2 - 1, x2 - c, y2, color);
        g.fill(x1, y1 + c, x1 + 1, y2 - c, color);
        g.fill(x2 - 1, y1 + c, x2, y2 - c, color);

        for (int j = 0; j < c; j++) {
            g.fill(x1 + c - 1 - j, y1 + j, x1 + c - j, y1 + j + 1, color);
            g.fill(x2 - c + j, y1 + j, x2 - c + j + 1, y1 + j + 1, color);
            g.fill(x1 + c - 1 - j, y2 - 1 - j, x1 + c - j, y2 - j, color);
            g.fill(x2 - c + j, y2 - 1 - j, x2 - c + j + 1, y2 - j, color);
        }
    }

    public static void halo(GuiGraphics g, int x1, int y1, int x2, int y2, int color, int layers, float strength) {
        for (int i = 1; i <= layers; i++) {
            int c = fade(color, strength * (layers - i + 1) / (layers * layers));
            g.fill(x1 - i, y1 - i, x2 + i, y1 - i + 1, c);
            g.fill(x1 - i, y2 + i - 1, x2 + i, y2 + i, c);
            g.fill(x1 - i, y1 - i + 1, x1 - i + 1, y2 + i - 1, c);
            g.fill(x2 + i - 1, y1 - i + 1, x2 + i, y2 + i - 1, c);
        }
    }

    public static void brackets(GuiGraphics g, int x1, int y1, int x2, int y2, int color, int len) {
        g.fill(x1, y1, x1 + len, y1 + 1, color);
        g.fill(x1, y1, x1 + 1, y1 + len, color);
        g.fill(x2 - len, y1, x2, y1 + 1, color);
        g.fill(x2 - 1, y1, x2, y1 + len, color);
        g.fill(x1, y2 - 1, x1 + len, y2, color);
        g.fill(x1, y2 - len, x1 + 1, y2, color);
        g.fill(x2 - len, y2 - 1, x2, y2, color);
        g.fill(x2 - 1, y2 - len, x2, y2, color);
    }

    public static void gradientH(GuiGraphics g, int x1, int y1, int x2, int y2, int left, int right) {
        int w = x2 - x1;
        if (w > 0) {
            int step = 2;

            for (int x = 0; x < w; x += step) {
                g.fill(x1 + x, y1, Math.min(x2, x1 + x + step), y2, lerp(left, right, (float)x / w));
            }
        }
    }

    public static void gradientV(GuiGraphics g, int x1, int y1, int x2, int y2, int top, int bottom) {
        int h = y2 - y1;
        if (h > 0) {
            int step = 3;

            for (int y = 0; y < h; y += step) {
                g.fill(x1, y1 + y, x2, Math.min(y2, y1 + y + step), lerp(top, bottom, (float)y / h));
            }
        }
    }

    public static int lerp(int a, int b, float t) {
        int aa = a >>> 24 & 0xFF;
        int ar = a >>> 16 & 0xFF;
        int ag = a >>> 8 & 0xFF;
        int ab = a & 0xFF;
        int ba = b >>> 24 & 0xFF;
        int br = b >>> 16 & 0xFF;
        int bg = b >>> 8 & 0xFF;
        int bb = b & 0xFF;
        return (int)(aa + (ba - aa) * t) << 24 | (int)(ar + (br - ar) * t) << 16 | (int)(ag + (bg - ag) * t) << 8 | (int)(ab + (bb - ab) * t);
    }

    public static void led(GuiGraphics g, int x, int y, boolean on, Theme t) {
        if (on) {
            g.fill(x - 1, y - 1, x + 6, y + 6, fade(t.accent, 0.25F));
            g.fill(x, y, x + 5, y + 5, t.accent);
            g.fill(x + 1, y + 1, x + 3, y + 3, -1);
        } else {
            g.fill(x, y, x + 5, y + 5, t.track);
            g.fill(x + 1, y + 1, x + 4, y + 4, t.settingBg);
        }
    }

    public static void toggle(GuiGraphics g, int x, int y, boolean on, Theme t) {
        chamfer(g, x, y, x + 18, y + 9, on ? fade(t.accent, 0.35F) : t.track, 2);
        g.fill(x, y, x + 18, y + 1, on ? t.accent : t.border);
        g.fill(x, y + 8, x + 18, y + 9, on ? t.accent : t.border);
        int knob = on ? x + 11 : x + 2;
        g.fill(knob, y + 2, knob + 5, y + 7, on ? t.accent : t.textDim);
    }

    public static void window(GuiGraphics g, Font font, Theme t, int x, int y, int w, int h, String title) {
        window(g, font, t, x, y, w, h, title, 18);
    }

    public static void window(GuiGraphics g, Font font, Theme t, int x, int y, int w, int h, String title, int titleH) {
        bordered(g, x, y, x + w, y + h, t.panel, t.border);
        gradientV(g, x + 2, y + 1, x + w - 2, y + titleH - 2, fade(t.header, 1.0F), t.panel);
        gradientH(g, x + 4, y + titleH - 2, x + w - 4, y + titleH - 1, t.accent, t.accent2);
        brackets(g, x - 1, y - 1, x + w + 1, y + h + 1, t.accent, 5);
        g.drawString(font, title, x + 8, y + 5, t.headerText);
    }

    public static void glow(GuiGraphics g, int x1, int y1, int x2, int y2, int color, int layers, float strength) {
        for (int i = layers; i >= 1; i--) {
            float a = strength * (layers - i + 1) / ((float)layers * layers);
            chamfer(g, x1 - i, y1 - i, x2 + i, y2 + i, fade(color, a), 3 + i);
        }
    }

    public static void bigToggle(GuiGraphics g, int x, int y, float p, Theme t) {
        int w = 30;
        int h = 14;
        chamfer(g, x, y, x + w, y + h, lerp(t.track, fade(t.accent, 0.4F), p), 3);
        g.fill(x + 2, y, x + w - 2, y + 1, lerp(t.border, t.accent, p));
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, lerp(t.border, t.accent, p));
        int knobX = x + 2 + Math.round((w - 14) * p);
        if (p > 0.5F) {
            g.fill(knobX - 1, y + 1, knobX + 11, y + h - 1, fade(t.accent, 0.35F));
        }

        chamfer(g, knobX, y + 2, knobX + 10, y + h - 2, lerp(t.textDim, -1, p), 1);
    }

    private static int inset(int r, int j) {
        double dy = r - j - 0.5;
        return (int)Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
    }

    /** Filled rectangle with round corners of radius r. */
    public static void rounded(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int color) {
        if (x2 <= x1 || y2 <= y1) {
            return;
        }
        r = Math.max(0, Math.min(r, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        for (int j = 0; j < r; j++) {
            int in = inset(r, j);
            g.fill(x1 + in, y1 + j, x2 - in, y1 + j + 1, color);
            g.fill(x1 + in, y2 - j - 1, x2 - in, y2 - j, color);
        }
        g.fill(x1, y1 + r, x2, y2 - r, color);
    }

    /** 1px outline of a round-cornered rectangle. */
    public static void roundedOutline(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int color) {
        if (x2 - x1 < 2 || y2 - y1 < 2) {
            return;
        }
        r = Math.max(0, Math.min(r, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        if (r == 0) {
            g.fill(x1, y1, x2, y1 + 1, color);
            g.fill(x1, y2 - 1, x2, y2, color);
            g.fill(x1, y1 + 1, x1 + 1, y2 - 1, color);
            g.fill(x2 - 1, y1 + 1, x2, y2 - 1, color);
            return;
        }
        int in0 = inset(r, 0);
        g.fill(x1 + in0, y1, x2 - in0, y1 + 1, color);
        g.fill(x1 + in0, y2 - 1, x2 - in0, y2, color);
        for (int j = 1; j < r; j++) {
            int in = inset(r, j);
            int w = Math.max(1, inset(r, j - 1) - in);
            g.fill(x1 + in, y1 + j, x1 + in + w, y1 + j + 1, color);
            g.fill(x2 - in - w, y1 + j, x2 - in, y1 + j + 1, color);
            g.fill(x1 + in, y2 - j - 1, x1 + in + w, y2 - j, color);
            g.fill(x2 - in - w, y2 - j - 1, x2 - in, y2 - j, color);
        }
        g.fill(x1, y1 + r, x1 + 1, y2 - r, color);
        g.fill(x2 - 1, y1 + r, x2, y2 - r, color);
    }

    public static void box(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int fill, int border) {
        rounded(g, x1, y1, x2, y2, r, fill);
        roundedOutline(g, x1, y1, x2, y2, r, border);
    }

    /** Soft halo around a round-cornered rectangle. */
    public static void softGlow(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int color, int layers, float strength) {
        for (int i = layers; i >= 1; i--) {
            roundedOutline(g, x1 - i, y1 - i, x2 + i, y2 + i, r + i, fade(color, strength * (layers - i + 1) / (float)layers));
        }
    }

    /** Pill switch: p = 0 off, 1 on (a spring may overshoot a little). */
    public static void pillToggle(GuiGraphics g, int x, int y, int w, int h, float p, Theme t) {
        float q = Math.max(0.0F, Math.min(1.0F, p));
        int on = t.accent | 0xFF000000;
        if (q > 0.05F) {
            softGlow(g, x, y, x + w, y + h, h / 2, on, 3, 0.22F * q);
        }
        rounded(g, x, y, x + w, y + h, h / 2, lerp(t.track | 0xFF000000, on, q));
        if (q < 0.95F) {
            roundedOutline(g, x, y, x + w, y + h, h / 2, fade(lerp(t.border, t.track, 0.3F) | 0xFF000000, 1.0F - q));
        }
        int k = h - 4;
        float pos = Math.max(-0.08F, Math.min(1.08F, p));
        int kx = x + 2 + Math.round((w - k - 4) * pos);
        rounded(g, kx, y + 2, kx + k, y + 2 + k, k / 2, 0xFFFFFFFF);
    }

    /** Thin circle, used by the menu's shockwave. */
    public static void ring(GuiGraphics g, float cx, float cy, float radius, int size, int color) {
        if (radius < 1.0F || (color >>> 24) == 0) {
            return;
        }
        int n = Math.max(32, Math.min(420, (int)(radius * 0.9F)));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2.0 * i / n;
            int px = Math.round(cx + (float)Math.cos(a) * radius);
            int py = Math.round(cy + (float)Math.sin(a) * radius);
            g.fill(px, py, px + size, py + size, color);
        }
    }

    public static int fade(int argb, float factor) {
        int a = (int)((argb >>> 24 & 0xFF) * Math.max(0.0F, Math.min(1.0F, factor)));
        return a << 24 | argb & 16777215;
    }
}

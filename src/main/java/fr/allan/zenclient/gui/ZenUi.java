package fr.allan.zenclient.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

public final class ZenUi {
    private ZenUi() {
    }

    private static int opaque(int rgb) {
        return rgb | 0xFF000000;
    }

    private static int accent() {
        return opaque(ThemeManager.current().accent);
    }

    private static int accent2() {
        return opaque(ThemeManager.current().accent2);
    }

    private static float pulse(long now, double period) {
        return 0.5F + 0.5F * (float)Math.sin(now / period);
    }

    public static void listBackground(GuiGraphics g, int x1, int y1, int x2, int y2, boolean inWorld) {
        int accent = accent();
        g.fill(x1, y1, x2, y2, Cyber.alpha(-16447214, inWorld ? 0.5F : 0.58F));

        for (int y = y1 + 1; y < y2; y += 4) {
            g.fill(x1, y, x2, y + 1, Cyber.alpha(accent, 0.03F));
        }
    }

    public static void listSeparators(GuiGraphics g, int x1, int y1, int x2, int y2, long now) {
        int accent = accent();
        int mid = (x1 + x2) / 2;
        float breathe = 0.65F + 0.35F * pulse(now, 1500.0);

        for (int i = 0; i < 2; i++) {
            int y = i == 0 ? y1 - 2 : y2;
            Draw.gradientH(g, x1, y, mid, y + 1, Cyber.alpha(accent, 0.0F), Cyber.alpha(accent, 0.85F * breathe));
            Draw.gradientH(g, mid, y, x2, y + 1, Cyber.alpha(accent, 0.85F * breathe), Cyber.alpha(accent, 0.0F));
            g.fill(x1, y + 1, x2, y + 2, Cyber.alpha(accent, 0.1F));
        }
    }

    public static void selection(GuiGraphics g, int x1, int y1, int x2, int y2, boolean focused, long now) {
        int accent = accent();
        float lit = focused ? 1.0F : 0.55F;
        g.fill(x1, y1, x2, y2, Cyber.alpha(accent, 0.13F * lit));
        Draw.outline(g, x1, y1, x2, y2, Cyber.alpha(accent, 0.85F * lit), 2);
        float p = 0.7F + 0.3F * pulse(now, 420.0);
        g.fill(x1 + 1, y1 + 3, x1 + 3, y2 - 3, Cyber.alpha(accent, p * lit));
    }

    public static void scrollbar(GuiGraphics g, int x, int y, int w, int h, boolean thumb) {
        int accent = accent();
        if (!thumb) {
            g.fill(x + w / 2 - 1, y, x + w / 2 + 1, y + h, Cyber.alpha(accent, 0.12F));
        } else {
            Draw.chamfer(g, x, y, x + w, y + h, Cyber.alpha(accent, 0.8F), 1);
            g.fill(x + 1, y + 1, x + 2, y + h - 1, Cyber.alpha(-1, 0.35F));
        }
    }

    public static void editBox(GuiGraphics g, int x, int y, int w, int h, boolean focused, long now) {
        int accent = accent();
        g.fill(x, y, x + w, y + h, Cyber.alpha(-16315368, focused ? 0.85F : 0.7F));
        Draw.outline(g, x, y, x + w, y + h, Cyber.alpha(accent, focused ? 0.95F : 0.4F), 2);
        if (focused) {
            Draw.halo(g, x, y, x + w, y + h, accent, 2, 0.9F);
            int run = Math.min(36, w / 2);
            float lap = (float)(now % 2200L) / 2200.0F;
            int rx = x + Math.round(lap * (w + run)) - run;
            int from = Math.max(x + 2, rx);
            int to = Math.min(x + w - 2, rx + run);
            if (to - from > 3) {
                int centre = (from + to) / 2;
                Draw.gradientH(g, from, y + h - 1, centre, y + h, Cyber.alpha(accent, 0.0F), Cyber.alpha(accent, 0.95F));
                Draw.gradientH(g, centre, y + h - 1, to, y + h, Cyber.alpha(accent, 0.95F), Cyber.alpha(accent, 0.0F));
            }
        }
    }

    public static void checkbox(GuiGraphics g, int x, int y, int size, boolean selected, boolean highlighted, long now) {
        int accent = accent();
        g.fill(x, y, x + size, y + size, Cyber.alpha(-16315368, 0.8F));
        Draw.outline(g, x, y, x + size, y + size, Cyber.alpha(accent, highlighted ? 0.95F : 0.55F), 2);
        if (highlighted) {
            Draw.halo(g, x, y, x + size, y + size, accent, 2, 0.8F);
        }

        if (selected) {
            int inset = Math.max(3, size / 4);
            float p = 0.85F + 0.15F * pulse(now, 500.0);
            g.fill(x + inset, y + inset, x + size - inset, y + size - inset, Cyber.alpha(accent, p));
        }
    }

    public static void tab(GuiGraphics g, int x, int y, int w, int h, boolean selected, boolean highlighted, long now) {
        int accent = accent();
        g.fill(x, y, x + w, y + h, Cyber.alpha(-16315368, selected ? 0.8F : 0.5F));
        float edge = selected ? 0.9F : (highlighted ? 0.6F : 0.25F);
        g.fill(x, y, x + w, y + 1, Cyber.alpha(accent, edge));
        g.fill(x, y, x + 1, y + h, Cyber.alpha(accent, edge * 0.7F));
        g.fill(x + w - 1, y, x + w, y + h, Cyber.alpha(accent, edge * 0.7F));
        if (selected) {
            g.fill(x + 1, y + 1, x + w - 1, y + 3, Cyber.alpha(accent, 0.16F + 0.06F * pulse(now, 600.0)));
        } else if (highlighted) {
            g.fill(x + 1, y + 1, x + w - 1, y + h, Cyber.alpha(accent, 0.07F));
        }
    }

    public static void glass(GuiGraphics g, int x1, int y1, int x2, int y2, float alpha) {
        g.fill(x1, y1, x2, y2, Cyber.alpha(-16315368, alpha));
        Draw.outline(g, x1, y1, x2, y2, Cyber.alpha(accent(), 0.4F), 0);
    }

    public static void chatLine(GuiGraphics g, int x1, int y1, int x2, int y2, int vanillaColor) {
        int a = vanillaColor >>> 24;
        int glass = Math.min(255, a * 6 / 5);
        g.fill(x1, y1, x2, y2, glass << 24 | 461848);
        g.fill(x1, y1, x1 + 1, y2, Math.min(255, a * 2) << 24 | accent() & 16777215);
    }

    public static void tabCell(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.fill(x1, y1, x2, y2, Cyber.alpha(accent(), 0.1F));
        g.fill(x1, y2 - 1, x2, y2, Cyber.alpha(accent(), 0.1F));
    }

    public static void sidebarTitle(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.fill(x1, y1, x2, y2, Cyber.alpha(-16315368, 0.78F));
        g.fill(x1, y2 - 1, x2, y2, Cyber.alpha(accent(), 0.85F));
        g.fill(x1, y1, x1 + 1, y2, Cyber.alpha(accent(), 0.85F));
    }

    public static void sidebarBody(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.fill(x1, y1, x2, y2, Cyber.alpha(-16315368, 0.58F));
        g.fill(x1, y1, x1 + 1, y2, Cyber.alpha(accent(), 0.85F));
    }

    private static int barColor(String name) {
        if (name.contains("pink")) {
            return -41784;
        } else if (name.contains("blue")) {
            return -12805121;
        } else if (name.contains("red")) {
            return -47546;
        } else if (name.contains("green")) {
            return -12130696;
        } else if (name.contains("yellow")) {
            return -9156;
        } else {
            return name.contains("purple") ? -5612801 : -1314561;
        }
    }

    public static void bossBar(GuiGraphics g, String sprite, int x, int y, int w, int h) {
        if (sprite.contains("notched")) {
            int parts = sprite.contains("notched_20") ? 20 : (sprite.contains("notched_12") ? 12 : (sprite.contains("notched_10") ? 10 : 6));

            for (int i = 1; i < parts; i++) {
                int tx = x + i * 182 / parts;
                if (tx < x + w) {
                    g.fill(tx, y, tx + 1, y + h, Cyber.alpha(-16447214, 0.75F));
                }
            }
        } else if (sprite.contains("background")) {
            g.fill(x, y, x + 182, y + h, Cyber.alpha(-16315368, 0.85F));
            Draw.outline(g, x - 1, y - 1, x + 183, y + h + 1, Cyber.alpha(accent(), 0.45F), 0);
        } else {
            int c = barColor(sprite);
            g.fill(x, y, x + w, y + h, c);
            g.fill(x, y, x + w, y + 1, Cyber.alpha(-1, 0.4F));
            if (w > 2) {
                g.fill(x + w - 1, y - 1, x + w, y + h + 1, Cyber.alpha(-1, 0.85F));
            }
        }
    }

    public static void xpBar(GuiGraphics g, int x, int y, int w, int h, boolean progress) {
        if (!progress) {
            g.fill(x, y, x + 182, y + h, Cyber.alpha(-16315368, 0.85F));
            Draw.outline(g, x - 1, y - 1, x + 183, y + h + 1, Cyber.alpha(accent(), 0.45F), 0);

            for (int i = 1; i < 10; i++) {
                g.fill(x + i * 182 / 10, y, x + i * 182 / 10 + 1, y + h, Cyber.alpha(accent(), 0.1F));
            }
        } else {
            g.fill(x, y, x + w, y + h, -7536806);
            g.fill(x, y, x + w, y + 1, Cyber.alpha(-1, 0.45F));
            if (w > 2) {
                g.fill(x + w - 1, y - 1, x + w, y + h + 1, Cyber.alpha(-1, 0.85F));
            }
        }
    }

    public static void toast(GuiGraphics g, int w, int h, long now) {
        int accent = accent();
        g.fill(0, 0, w, h, Cyber.alpha(-16315368, 0.9F));
        Draw.outline(g, 0, 0, w, h, Cyber.alpha(accent, 0.75F), 3);
        g.fill(1, 3, 3, h - 3, Cyber.alpha(accent, 0.7F + 0.3F * pulse(now, 500.0)));
        Draw.halo(g, 0, 0, w, h, accent, 2, 0.6F);
    }

    public static void updateNotice(GuiGraphics g, Font font, String text, int right, int bottom, long now) {
        int accent = accent();
        int w = font.width(text) + 26;
        int x1 = right - w;
        int y1 = bottom - 16;
        float p = pulse(now, 500.0);
        g.fill(x1, y1, right, bottom, Cyber.alpha(-16315368, 0.88F));
        Draw.halo(g, x1, y1, right, bottom, accent, 2, 0.7F);
        Draw.outline(g, x1, y1, right, bottom, Cyber.alpha(accent, 0.55F + 0.35F * p), 3);
        g.fill(x1 + 7, y1 + 6, x1 + 11, y1 + 10, Cyber.alpha(accent, 0.45F + 0.55F * p));
        g.drawString(font, text, x1 + 17, y1 + 4, opaque(ThemeManager.current().text));
    }

    public static void containerFrame(GuiGraphics g, int x, int y, int w, int h, long now) {
        int accent = accent();
        g.fill(x, y, x + w, y + h, Cyber.alpha(-15985104, 0.24F));
        g.fill(x, y, x + w, y + h, Cyber.alpha(accent, 0.04F));
        Draw.halo(g, x, y, x + w, y + h, accent, 4, 0.7F);
        Draw.outline(g, x - 1, y - 1, x + w + 1, y + h + 1, Cyber.alpha(accent, 0.55F), 0);
        Draw.brackets(g, x - 4, y - 4, x + w + 4, y + h + 4, Cyber.alpha(accent, 0.9F), 8 + Math.round(2.0F * pulse(now, 1400.0)));
        int run = 56;
        float lap = (float)(now % 3600L) / 3600.0F;
        int rx = x + Math.round(lap * (w + run)) - run;
        int from = Math.max(x + 2, rx);
        int to = Math.min(x + w - 2, rx + run);
        if (to - from > 3) {
            int centre = (from + to) / 2;
            Draw.gradientH(g, from, y - 1, centre, y, Cyber.alpha(accent, 0.0F), Cyber.alpha(accent, 0.95F));
            Draw.gradientH(g, centre, y - 1, to, y, Cyber.alpha(accent, 0.95F), Cyber.alpha(accent, 0.0F));
        }
    }
}

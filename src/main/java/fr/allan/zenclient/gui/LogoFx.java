package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

public final class LogoFx {
    private static final List<int[]> CELLS = PixelFont.cells("ZEN // CLIENT");
    private static final long OUT_MS = 220L;
    private static final long BACK_MS = 1100L;
    private static long burstAt;
    private static float burstX;
    private static float burstY;
    private static boolean wasDown;

    private LogoFx() {
    }

    public static void burst(float x, float y) {
        burstAt = System.currentTimeMillis();
        burstX = x;
        burstY = y;
    }

    public static void draw(GuiGraphics g, int centerX, int y, int cell, float alpha) {
        if (fr.allan.zenclient.module.modules.Ghost.shouldSilenceTitleArt()) return;
        long now = System.currentTimeMillis();
        int w = PixelFont.width("ZEN // CLIENT", cell);
        int h = 7 * cell;
        int x0 = centerX - w / 2;
        boolean interact = Modules.interfaceModule == null || Modules.interfaceModule.interactiveBackground();
        float[] m = Cyber.mouse();
        boolean over = interact && m[0] >= x0 && m[0] < x0 + w && m[1] >= y && m[1] < y + h;
        boolean down = interact && Cyber.mouseDown();
        if (down && !wasDown && over) {
            burst(m[0], m[1]);
        }

        wasDown = down;
        long age = now - burstAt;
        if (burstAt != 0L && age < 1320L) {
            drawBurst(g, x0, y, cell, age, alpha);
        } else {
            Theme t = ThemeManager.current();
            float lx = CyberBackground.leanX();
            float ly = CyberBackground.leanY();
            PixelFont.draw(
                g,
                "ZEN // CLIENT",
                x0 - Math.round(lx * 10.0F),
                y - Math.round(ly * 6.0F),
                cell,
                new int[]{Cyber.alpha(t.accent2 | 0xFF000000, alpha * 0.18F)},
                Integer.MAX_VALUE
            );
            Splash.drawLogo(g, centerX + Math.round(lx * 4.0F), y + Math.round(ly * 3.0F), cell, alpha, 1.0F, now, over ? 450L : 2300L);
        }
    }

    private static void drawBurst(GuiGraphics g, int x0, int y, int cell, long age, float alpha) {
        Theme t = ThemeManager.current();
        int[] colors = Splash.logoColors(t, 1.0F);
        float out = age < 220L ? 1.0F - (1.0F - (float)age / 220.0F) * (1.0F - (float)age / 220.0F) : 1.0F;
        float back = age < 220L ? 0.0F : (float)(age - 220L) / 1100.0F;
        float spring = age < 220L ? out : (float)(Math.exp(-6.0F * back) * Math.cos(10.0F * back));

        for (int k = 0; k < CELLS.size(); k++) {
            int[] c = CELLS.get(k);
            float tx = x0 + c[0] * cell + cell / 2.0F;
            float ty = y + c[1] * cell + cell / 2.0F;
            float dx = tx - burstX;
            float dy = ty - burstY;
            float d = (float)Math.sqrt(dx * dx + dy * dy) + 0.01F;
            float dist = (25.0F + Cyber.random(k * 11 + 5) * 60.0F) * 120.0F / (60.0F + d);
            float px = tx + dx / d * dist * spring + (Cyber.random(k * 11 + 6) - 0.5F) * 20.0F * spring;
            float py = ty + dy / d * dist * spring + (Cyber.random(k * 11 + 7) - 0.5F) * 20.0F * spring;
            int color = colors[Math.min(c[2], colors.length - 1)];
            if (age < 220L) {
                Cyber.line(g, tx, ty, px, py, cell * 0.5F, 0, Cyber.alpha(color, alpha * 0.6F));
            }

            Cyber.dot(g, px, py, cell, Cyber.alpha(color, alpha));
        }
    }
}

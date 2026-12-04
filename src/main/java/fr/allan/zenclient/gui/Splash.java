package fr.allan.zenclient.gui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

public final class Splash {
    public static final String LOGO = "ZEN // CLIENT";
    private static long firstFrame = -1L;
    private static Object overlay;
    private static final List<int[]> CELLS = PixelFont.cells("ZEN // CLIENT");
    private static final String[] BOOT = new String[]{
        "> BOOTING RENDER CORE", "> LOADING MODULES", "> CALIBRATING HUD", "> SYNCING THEMES", "> LINKING NEURAL NET", "> SYSTEM READY"
    };
    private static final long ASSEMBLE_AT = 250L;
    private static final long FLY_MS = 900L;
    private static final long SPREAD_MS = 600L;
    private static final int SEGMENTS = 24;
    private static final long[] SHOWN_AT = new long[BOOT.length];
    private static final List<Splash.Packet> PACKETS = new ArrayList<>();
    private static int litSegments;
    private static boolean locked;
    private static String version;

    private Splash() {
    }

    static int[] logoColors(Theme t, float alpha) {
        int a = Draw.fade(t.accent | 0xFF000000, alpha);
        int b = Draw.fade(t.accent2 | 0xFF000000, alpha);
        int c = Draw.fade(-1, alpha);
        return new int[]{a, a, a, a, b, b, c, c, c, c, c, c, c};
    }

    public static void drawLogo(GuiGraphics g, int centerX, int y, int cell, float alpha, float reveal, long time) {
        drawLogo(g, centerX, y, cell, alpha, reveal, time, 2300L);
    }

    public static void drawLogo(GuiGraphics g, int centerX, int y, int cell, float alpha, float reveal, long time, long glitchEvery) {
        Theme t = ThemeManager.current();
        int width = PixelFont.width("ZEN // CLIENT", cell);
        int x = centerX - width / 2;
        int columns = Math.round(PixelFont.columns("ZEN // CLIENT") * Mth.clamp(reveal, 0.0F, 1.0F));
        float pulse = 0.18F + 0.08F * (float)Math.sin(time / 420.0);
        int glow = Draw.fade(t.accent | 0xFF000000, alpha * pulse);
        int[] glowColors = new int[]{glow};
        int spread = Math.max(1, cell / 2);
        PixelFont.draw(g, "ZEN // CLIENT", x - spread, y, cell, glowColors, columns);
        PixelFont.draw(g, "ZEN // CLIENT", x + spread, y, cell, glowColors, columns);
        PixelFont.draw(g, "ZEN // CLIENT", x, y - spread, cell, glowColors, columns);
        PixelFont.draw(g, "ZEN // CLIENT", x, y + spread, cell, glowColors, columns);
        PixelFont.draw(g, "ZEN // CLIENT", x, y, cell, logoColors(t, alpha), columns);
        long phase = time % glitchEvery;
        if (reveal >= 1.0F && phase < 160L) {
            int seed = (int)(time / glitchEvery);
            int first = Math.floorMod(seed * 31 + 7, 5);
            int shift = cell * (1 + Math.floorMod(seed, 3));

            for (int row = first; row < first + 2; row++) {
                PixelFont.drawRow(g, "ZEN // CLIENT", x, y, cell, row, Draw.fade(t.accent2 | 0xFF000000, alpha * 0.8F), shift);
                PixelFont.drawRow(g, "ZEN // CLIENT", x, y, cell, row, Draw.fade(t.accent | 0xFF000000, alpha * 0.8F), -shift);
            }
        }
    }

    public static void draw(GuiGraphics g, float alpha, float progress, boolean showBar, Object loadingScreen) {
        long now = System.currentTimeMillis();
        if (loadingScreen != overlay || firstFrame < 0L) {
            overlay = loadingScreen;
            firstFrame = now;
            Arrays.fill(SHOWN_AT, 0L);
            PACKETS.clear();
            litSegments = 0;
            locked = false;
        }

        if (version == null) {
            version = WhatsNewScreen.newest();
        }

        long elapsed = now - firstFrame;
        Theme t = ThemeManager.current();
        int a1 = t.accent | 0xFF000000;
        int a2 = t.accent2 | 0xFF000000;
        int w = g.guiWidth();
        int h = g.guiHeight();
        g.nextStratum();
        CyberBackground.draw(g, w, h, alpha, Math.min(1.0F, (float)elapsed / 1600.0F), false);
        long assembled = 1750L;
        float shake = elapsed >= assembled && elapsed < assembled + 350L ? (1.0F - (float)(elapsed - assembled) / 350.0F) * 3.0F : 0.0F;
        g.pose().pushMatrix();
        g.pose().translate((float)Math.sin(now * 0.09) * shake, (float)Math.cos(now * 0.11) * shake);
        int cell = Math.max(2, Math.min(w / 90, h / 30));
        int logoW = PixelFont.width("ZEN // CLIENT", cell);
        int x0 = (w - logoW) / 2;
        int y0 = h / 2 - 7 * cell - cell * 2;
        float cx = w / 2.0F;
        float cy = y0 + 7 * cell / 2.0F;
        float zoom = showBar ? 1.0F : 1.0F + (1.0F - alpha) * 0.8F;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(zoom, zoom);
        g.pose().translate(-cx, -cy);
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(1.0F, 0.22F);
        float ring = Cyber.smooth((float)elapsed, 200.0F, 1200.0F);
        if (elapsed >= assembled && !locked) {
            locked = true;
            CyberBackground.pulse(cx, cy, 2.5F);
        }

        Cyber.dashedRing(g, 0.0F, 0.0F, logoW * 0.62F, 36, 0.6F, now / 2500.0, 2.0F, Cyber.alpha(a1, alpha * ring * 0.6F));
        Cyber.dashedRing(g, 0.0F, 0.0F, logoW * 0.7F, 10, 0.25F, -now / 1800.0, 3.0F, Cyber.alpha(a2, alpha * ring * 0.5F));
        g.pose().popMatrix();
        if (elapsed < assembled) {
            int[] colors = logoColors(t, 1.0F);

            for (int k = 0; k < CELLS.size(); k++) {
                int[] c = CELLS.get(k);
                float delay = Cyber.random(k * 7 + 3) * 600.0F;
                float tt = Math.min(1.0F, Math.max(0.0F, ((float)(elapsed - 250L) - delay) / 900.0F));
                if (!(tt <= 0.0F)) {
                    float e = 1.0F - (1.0F - tt) * (1.0F - tt) * (1.0F - tt);
                    float sx = Cyber.random(k * 7 + 1) * w;
                    float sy = Cyber.random(k * 7 + 2) * h;
                    float tx = x0 + c[0] * cell;
                    float ty = y0 + c[1] * cell;
                    float px = sx + (tx - sx) * e;
                    float py = sy + (ty - sy) * e;
                    int color = colors[Math.min(c[2], colors.length - 1)];
                    if (tt < 1.0F) {
                        float back = 0.12F * (1.0F - e);
                        Cyber.line(
                            g,
                            px + cell / 2.0F,
                            py + cell / 2.0F,
                            px - (tx - sx) * back + cell / 2.0F,
                            py - (ty - sy) * back + cell / 2.0F,
                            cell * 0.6F,
                            Cyber.alpha(color, alpha),
                            0
                        );
                    }

                    Cyber.dot(g, px + cell / 2.0F, py + cell / 2.0F, cell, Cyber.alpha(color, alpha * (0.4F + 0.6F * tt)));
                }
            }
        } else {
            drawLogo(g, w / 2, y0, cell, alpha, 1.0F, now);
            long since = elapsed - assembled;
            if (since < 350L) {
                float flash = 1.0F - (float)since / 350.0F;
                g.fill(x0 - cell * 2, y0 - cell * 2, x0 + logoW + cell * 2, y0 + 7 * cell + cell * 2, Cyber.alpha(-1, alpha * flash * 0.7F));
            }
        }

        g.pose().popMatrix();
        if (showBar) {
            drawBar(g, x0, y0 + 7 * cell + cell * 5, logoW, cell, progress, now, a1, a2, t, alpha);
        }

        drawBootLog(g, h, cell, progress, showBar, now, a1, t, alpha);
        g.pose().popMatrix();
        drawPowerOn(g, w, h, elapsed, alpha);
    }

    private static void drawPowerOn(GuiGraphics g, int w, int h, long elapsed, float alpha) {
        if (elapsed < 450L) {
            float cy = h / 2.0F;
            int black = Cyber.alpha(-16777216, alpha);
            if (elapsed < 150L) {
                g.fill(0, 0, w, h, black);
                float half = w / 2.0F * Cyber.smooth((float)elapsed, 0.0F, 150.0F);
                Cyber.glowLine(g, w / 2.0F - half, cy, w / 2.0F + half, cy, 2.0F, Cyber.alpha(-1, alpha));
            } else {
                float open = Cyber.smooth((float)elapsed, 150.0F, 450.0F);
                int band = Math.round(h / 2.0F * open);
                g.fill(0, 0, w, Math.round(cy) - band, black);
                g.fill(0, Math.round(cy) + band, w, h, black);
                int edge = Cyber.alpha(-1, alpha * (1.0F - open));
                Cyber.glowLine(g, 0.0F, cy - band, w, cy - band, 1.5F, edge);
                Cyber.glowLine(g, 0.0F, cy + band, w, cy + band, 1.5F, edge);
            }
        }
    }

    private static void drawBar(GuiGraphics g, int x, int y, int width, int cell, float progress, long now, int a1, int a2, Theme t, float alpha) {
        float p = Mth.clamp(progress, 0.0F, 1.0F);
        int gap = Math.max(1, cell / 2);
        float segW = (width - gap * 23) / 24.0F;
        int barH = cell * 2;
        float lit = p * 24.0F;
        float shine = (float)(now % 1400L) / 1400.0F * 30.0F - 3.0F;
        int whole = (int)lit;
        int sw = g.guiWidth();
        int sh = g.guiHeight();

        for (int i = litSegments; i < whole; i++) {
            float tx = x + i * (segW + gap) + segW / 2.0F;

            for (int k = 0; k < 2; k++) {
                float r = (float)Math.random();
                float fx = r < 0.5F ? (float)Math.random() * sw : (r < 0.75F ? 0 : sw);
                float fy = r < 0.5F ? (Math.random() < 0.5 ? 0 : sh) : (float)Math.random() * sh;
                PACKETS.add(new Splash.Packet(fx, fy, tx, y + cell, now + k * 60));
            }
        }

        litSegments = Math.max(litSegments, whole);
        PACKETS.removeIf(pkx -> now - pkx.at() > 450L);

        for (Splash.Packet pk : PACKETS) {
            float f = Math.max(0.0F, Math.min(1.0F, (float)(now - pk.at()) / 450.0F));
            float e = f * f;
            float px = pk.fromX() + (pk.toX() - pk.fromX()) * e;
            float py = pk.fromY() + (pk.toY() - pk.fromY()) * e;
            float back = Math.max(0.0F, e - 0.12F);
            Cyber.line(g, pk.fromX() + (pk.toX() - pk.fromX()) * back, pk.fromY() + (pk.toY() - pk.fromY()) * back, px, py, 1.5F, 0, Cyber.alpha(a2, alpha));
            Cyber.dot(g, px, py, 2.0F, Cyber.alpha(-1, alpha));
        }

        for (int i = 0; i < 24; i++) {
            int sx = Math.round(x + i * (segW + gap));
            int ex = Math.round(x + i * (segW + gap) + segW);
            int color;
            if (i + 1 <= lit) {
                color = Draw.lerp(a1, a2, i / 23.0F);
                float glint = Math.max(0.0F, 1.0F - Math.abs(i - shine) / 2.0F);
                color = Draw.lerp(color, -1, glint * 0.6F);
            } else if (i < lit) {
                color = Cyber.alpha(a1, 0.35F + 0.5F * (float)Math.abs(Math.sin(now / 60.0)));
            } else {
                color = Cyber.alpha(t.track | 0xFF000000, 0.7F);
            }

            g.fill(sx, y, ex, y + barH, Cyber.alpha(color, alpha));
        }

        int bc = Cyber.alpha(a1, alpha * 0.8F);
        g.fill(x - cell * 2, y - cell / 2, x - cell, y + barH + cell / 2, bc);
        g.fill(x + width + cell, y - cell / 2, x + width + cell * 2, y + barH + cell / 2, bc);
        int small = Math.max(1, cell / 2);
        String percent = String.format("%03d%%", Math.round(p * 100.0F));
        PixelFont.draw(
            g, percent, x + width - PixelFont.width(percent, small), y + barH + cell * 2, small, new int[]{Cyber.alpha(a1, alpha)}, Integer.MAX_VALUE
        );
        long dots = now / 400L % 4L;
        PixelFont.draw(
            g, "LOADING" + ".".repeat((int)dots), x, y + barH + cell * 2, small, new int[]{Cyber.alpha(t.textDim | 0xFF000000, alpha)}, Integer.MAX_VALUE
        );
    }

    private static void drawBootLog(GuiGraphics g, int h, int cell, float progress, boolean loading, long now, int a1, Theme t, float alpha) {
        int small = 1;
        int lineH = 7 * small + small * 3;
        int count = 0;

        for (int i = 0; i < BOOT.length; i++) {
            boolean last = i == BOOT.length - 1;
            boolean due = last ? progress >= 0.99F || !loading : progress >= (float)i / (BOOT.length - 1) && now - firstFrame > 200L + i * 300L;
            if (due && SHOWN_AT[i] == 0L) {
                SHOWN_AT[i] = now;
            }

            if (SHOWN_AT[i] != 0L) {
                count++;
            }
        }

        int x = cell * 3;
        int y = h - cell * 3 - (count + 1) * lineH;
        PixelFont.draw(g, "ZENCLIENT CORE " + version, x, y, small, new int[]{Cyber.alpha(a1, alpha)}, Integer.MAX_VALUE);
        int row = 1;

        for (int i = 0; i < BOOT.length; i++) {
            if (SHOWN_AT[i] != 0L) {
                int ly = y + row * lineH;
                row++;
                int typed = (int)((now - SHOWN_AT[i]) / 14L);
                PixelFont.draw(g, BOOT[i], x, ly, small, new int[]{Cyber.alpha(t.textDim | 0xFF000000, alpha)}, typed);
                boolean done = i + 1 < BOOT.length && SHOWN_AT[i + 1] != 0L || i == BOOT.length - 1;
                if (done && typed >= PixelFont.columns(BOOT[i])) {
                    int okX = x + PixelFont.width(BOOT[i], small) + small * 6;
                    PixelFont.draw(g, "[OK]", okX, ly, small, new int[]{Cyber.alpha(a1, alpha)}, Integer.MAX_VALUE);
                } else if (now / 300L % 2L == 0L) {
                    int cx = x + Math.min(typed, PixelFont.columns(BOOT[i])) * small + small;
                    g.fill(cx, ly, cx + small * 4, ly + 7 * small, Cyber.alpha(a1, alpha * 0.8F));
                }
            }
        }
    }

    private record Packet(float fromX, float fromY, float toX, float toY, long at) {
    }
}

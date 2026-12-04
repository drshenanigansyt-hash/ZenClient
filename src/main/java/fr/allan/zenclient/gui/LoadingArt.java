package fr.allan.zenclient.gui;

import com.mojang.logging.LogUtils;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.util.JoinWatch;
import fr.allan.zenclient.util.Lang;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.GenericWaitingScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;

public final class LoadingArt {
    private static final int RINGS = 16;
    private static final int STREAKS = 70;
    private static long lastFrame;
    private static float travel;
    private static float speed = 1.0F;
    private static float steerX;
    private static float steerY;
    private static boolean wasDown;
    private static long pulseAt;
    // the start-up intro drives the warp speed itself (0 = the mouse does)
    private static float forcedWarp;
    private static long exitAt;
    private static float exitT;
    private static long exitLast;
    private static boolean exitFromWhite;
    private static final float EXIT_S = 0.8F;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static long holdStart;
    private static long flashStart;
    private static final long FLASH_IN_MS = 260L;
    private static final long STALL_MIN_NS = 40000000L;
    private static final long CALM_MS = 400L;
    private static final long WAIT_MAX_MS = 3000L;
    private static long lastFrameNs;
    private static double emaNs;
    private static long lastStallMs;
    private static long waitedMs;
    private static int holdStalls;
    private static long holdWorstNs;
    private static boolean reveal;
    private static int revealFrames;
    private static int revealStalls;
    private static long revealWorstNs;
    private static long switchGapNs;
    private static final StringBuilder REVEAL_GAPS = new StringBuilder();

    private LoadingArt() {
    }

    public static boolean enabled() {
        return Modules.interfaceModule != null && Modules.interfaceModule.loadingAnimation();
    }

    public static boolean isLoadingScreen(Screen screen) {
        return screen instanceof ConnectScreen
            || screen instanceof GenericMessageScreen
            || screen instanceof ProgressScreen
            || screen instanceof GenericWaitingScreen
            || screen instanceof LevelLoadingScreen;
    }

    private static int[] colors(LoadingArt.Palette palette) {
        Theme t = ThemeManager.current();

        return switch (palette) {
            case NETHER -> new int[]{-5222913, -45614, -15596260};
            case END -> new int[]{-11665454, -13726721, -16576497};
            default -> new int[]{t.accent | 0xFF000000, t.accent2 | 0xFF000000, -16448500};
        };
    }

    private static float[] centre(int w, int h) {
        return new float[]{w / 2.0F + steerX * w * 0.18F, h / 2.0F + steerY * h * 0.18F};
    }

    public static void drawTunnel(GuiGraphics g, int w, int h, LoadingArt.Palette palette) {
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0L ? 0.0F : Math.min(0.1F, (float)(now - lastFrame) / 1000.0F);
        lastFrame = now;
        boolean interact = Modules.interfaceModule == null || Modules.interfaceModule.interactiveBackground();
        float[] mouse = Cyber.mouse();
        boolean inside = interact && mouse[0] >= 0.0F && mouse[0] <= w && mouse[1] >= 0.0F && mouse[1] <= h;
        steerX = steerX + ((inside ? mouse[0] / w - 0.5F : 0.0F) - steerX) * Math.min(1.0F, dt * 2.0F);
        steerY = steerY + ((inside ? mouse[1] / h - 0.5F : 0.0F) - steerY) * Math.min(1.0F, dt * 2.0F);
        boolean down = interact && Cyber.mouseDown();
        if (down && !wasDown) {
            pulseAt = now;
        }

        wasDown = down;
        float wanted = forcedWarp > 0.0F ? forcedWarp : down ? 4.5F : 1.0F;
        speed = speed + (wanted - speed) * Math.min(1.0F, dt * 3.0F);
        travel = travel + dt * speed * 1.4F;
        float boost = Math.max(0.0F, Math.min(1.0F, (speed - 1.0F) / 3.5F));
        int[] c = colors(palette);
        float[] centre = centre(w, h);
        float cx = centre[0] + (Cyber.random((int)(now / 30L)) - 0.5F) * boost * 6.0F;
        float cy = centre[1] + (Cyber.random((int)(now / 30L) + 77) - 0.5F) * boost * 6.0F;
        float reach = (float)Math.sqrt(w * w + h * h) * 0.6F;
        g.fill(0, 0, w, h, c[2]);

        for (int i = 3; i >= 1; i--) {
            Cyber.disc(g, cx, cy, i * 9.0F, Cyber.alpha(c[0], 0.06F));
        }

        for (int i = 0; i < 70; i++) {
            double angle = Cyber.random(i * 3 + 1) * Math.PI * 2.0;
            float z = 1.0F - (travel * (0.5F + Cyber.random(i * 3 + 2)) + Cyber.random(i * 3 + 3)) % 1.0F;
            float d1 = reach * 0.04F / Math.max(0.03F, z);
            float d2 = reach * 0.04F / Math.max(0.03F, z + 0.03F * speed);
            float near = 1.0F - z;
            float x1 = cx + (float)Math.cos(angle) * d1;
            float y1 = cy + (float)Math.sin(angle) * d1;
            float x2 = cx + (float)Math.cos(angle) * d2;
            float y2 = cy + (float)Math.sin(angle) * d2;
            int color = i % 5 == 0 ? c[1] : -1;
            Cyber.line(g, x2, y2, x1, y1, 0.5F + near * 1.5F, 0, Cyber.alpha(color, 0.2F + 0.8F * near));
            if (boost > 0.1F) {
                Cyber.line(g, x2 + 2.0F, y2, x1 + 2.0F, y1, 0.5F + near, 0, Cyber.alpha(c[1], boost * 0.5F * near));
                Cyber.line(g, x2 - 2.0F, y2, x1 - 2.0F, y1, 0.5F + near, 0, Cyber.alpha(c[0], boost * 0.5F * near));
            }
        }

        float[][][] corners = new float[16][][];
        float[] fade = new float[16];
        Integer[] order = new Integer[16];
        float[] depth = new float[16];

        for (int i = 0; i < 16; i++) {
            order[i] = i;
            float z = 1.0F - (travel * 0.25F + i / 16.0F) % 1.0F;
            depth[i] = z;
            float r = reach * 0.05F / Math.max(0.04F, z);
            float near = 1.0F - z;
            fade[i] = Cyber.smooth(near, 0.12F, 0.5F) * (1.0F - Cyber.smooth(near, 0.85F, 1.0F)) * 0.8F;
            double turn = i * 0.4 + now / 3000.0;
            corners[i] = new float[6][];

            for (int k = 0; k < 6; k++) {
                double a = turn + k * Math.PI / 3.0;
                corners[i][k] = new float[]{cx + (float)Math.cos(a) * r, cy + (float)Math.sin(a) * r};
            }

            if (!(r > reach * 1.2F)) {
                int color = Cyber.alpha(i % 2 == 0 ? c[0] : c[1], fade[i]);
                Cyber.polygon(g, cx, cy, r, 6, turn, 1.0F + near * 2.0F, color);
                if (i % 3 == 0) {
                    Cyber.dashedRing(g, cx, cy, r * 0.92F, 12, 0.5F, -turn, 1.0F, Cyber.alpha(c[1], fade[i] * 0.6F));
                }
            }
        }

        Arrays.sort(order, (p, q) -> Float.compare(depth[q], depth[p]));

        for (int n = 0; n + 1 < 16; n++) {
            int far = order[n];
            int nearer = order[n + 1];
            float a = Math.min(fade[far], fade[nearer]) * 0.65F;
            if (!(a <= 0.01F)) {
                for (int k = 0; k < 6; k++) {
                    Cyber.line(g, corners[far][k][0], corners[far][k][1], corners[nearer][k][0], corners[nearer][k][1], 1.0F, Cyber.alpha(c[0], a));
                }
            }
        }

        float pulse = (float)(now - pulseAt) / 500.0F;
        if (pulseAt != 0L && pulse < 1.0F) {
            Cyber.polygon(g, cx, cy, reach * 0.05F + reach * pulse * pulse, 6, now / 3000.0, 3.0F, Cyber.alpha(-1, 1.0F - pulse));
        }

        if (boost > 0.0F) {
            int edge = Math.round(Math.min(w, h) * 0.3F * boost);
            Draw.gradientH(g, 0, 0, edge, h, Cyber.alpha(-16777216, boost * 0.8F), 0);
            Draw.gradientH(g, w - edge, 0, w, h, 0, Cyber.alpha(-16777216, boost * 0.8F));
        }
    }

    private static long holdMs() {
        return Modules.interfaceModule == null ? 0L : Modules.interfaceModule.loadingHold();
    }

    private static long flashMs(long hold) {
        return Math.min(260L, hold / 2L);
    }

    public static void onFrame() {
        long nowNs = System.nanoTime();
        long gap = lastFrameNs == 0L ? 0L : nowNs - lastFrameNs;
        lastFrameNs = nowNs;
        if (gap > 0L) {
            if (gap > 5000000000L) {
                emaNs = 0.0;
            } else {
                boolean stall = emaNs > 0.0 && gap > Math.max(40000000L, (long)(emaNs * 3.0));
                if (holdStart != 0L || reveal) {
                    if (gap >= 60000000L) {
                        JoinWatch.stall(reveal ? "in the reveal" : "while the world was loading", gap / 1000000L);
                    } else {
                        JoinWatch.frame();
                    }
                }

                if (gap < 1000000000L) {
                    emaNs = emaNs == 0.0 ? gap : emaNs * 0.9 + gap * 0.1;
                }

                if (stall) {
                    lastStallMs = System.currentTimeMillis();
                    if (holdStart != 0L && flashStart == 0L) {
                        holdStalls++;
                        holdWorstNs = Math.max(holdWorstNs, gap);
                    }
                }

                if (reveal) {
                    if (revealFrames == 0) {
                        switchGapNs = gap;
                    }

                    revealFrames++;
                    revealWorstNs = Math.max(revealWorstNs, gap);
                    if (gap >= 30000000L) {
                        revealStalls++;
                        if (REVEAL_GAPS.length() < 160) {
                            REVEAL_GAPS.append(" #").append(revealFrames).append(':').append(gap / 1000000L).append("ms");
                        }
                    }
                }
            }
        }
    }

    public static boolean levelReady(boolean vanillaReady) {
        long hold = enabled() ? holdMs() : 0L;
        if (!vanillaReady) {
            holdStart = 0L;
            flashStart = 0L;
            return false;
        }

        if (hold <= 0L) {
            return true;
        }

        long now = System.currentTimeMillis();
        if (holdStart == 0L) {
            holdStart = now;
            holdStalls = 0;
            holdWorstNs = 0L;
            lastStallMs = 0L;
        }

        long flash = flashMs(hold);
        if (flashStart == 0L) {
            long held = now - holdStart;
            boolean calm = now - Math.max(holdStart, lastStallMs) >= 400L;
            if (held >= hold - flash && calm || held >= hold + 3000L) {
                flashStart = now;
                waitedMs = held;
            }
        }

        return flashStart != 0L && now - flashStart >= flash;
    }

    public static boolean flashOpaque() {
        long hold = holdMs();
        return flashStart != 0L && hold > 0L && System.currentTimeMillis() - flashStart >= flashMs(hold);
    }

    public static void drawHoldFlash(GuiGraphics g, int w, int h) {
        long hold = enabled() ? holdMs() : 0L;
        if (flashStart != 0L && hold > 0L) {
            float p = (float)(System.currentTimeMillis() - flashStart) / (float)Math.max(1L, flashMs(hold));
            p = Math.max(0.0F, Math.min(1.0F, p));
            g.fill(0, 0, w, h, Cyber.alpha(-1, p * p));
        }
    }

    public static void startExit() {
        boolean held = holdStart != 0L;
        boolean flashedNow = flashStart != 0L;
        if (held && enabled()) {
            LOGGER.info(
                "[ZenClient] Loading screen: world ready, waited {} ms before the flash ({} stalls while waiting, worst {} ms)",
                new Object[]{waitedMs, holdStalls, holdWorstNs / 1000000L}
            );
        }

        holdStart = 0L;
        flashStart = 0L;
        if (enabled()) {
            exitAt = System.currentTimeMillis();
            exitT = 0.0F;
            exitLast = 0L;
            exitFromWhite = flashedNow;
            reveal = true;
            revealFrames = 0;
            revealStalls = 0;
            revealWorstNs = 0L;
            switchGapNs = 0L;
            REVEAL_GAPS.setLength(0);
        }
    }

    private static void finishReveal() {
        if (reveal) {
            reveal = false;
            Minecraft mc = Minecraft.getInstance();
            String limit = "?";

            try {
                limit = mc.getFramerateLimitTracker().getFramerateLimit() + " fps (" + mc.getFramerateLimitTracker().getThrottleReason() + ")";
            } catch (RuntimeException var3) {
            }

            LOGGER.info(
                "[ZenClient] Reveal: switch frame {} ms, {} frames, worst {} ms, {} frames over 30 ms, frame rate cap {}{}",
                new Object[]{switchGapNs / 1000000L, revealFrames, revealWorstNs / 1000000L, revealStalls, limit, REVEAL_GAPS}
            );
        }
    }

    public static boolean exitRunning() {
        return exitAt != 0L && exitT < 0.8F && System.currentTimeMillis() - exitAt < 4000L;
    }

    public static void drawExit(GuiGraphics g, int w, int h) {
        if (exitRunning() && Minecraft.getInstance().screen == null) {
            onFrame();
            Theme th = ThemeManager.current();
            long now = System.currentTimeMillis();
            exitT = exitT + (exitLast == 0L ? 0.0F : Math.min(0.1F, (float)(now - exitLast) / 1000.0F));
            exitLast = now;
            if (exitT >= 0.8F) {
                finishReveal();
            }

            float t = Math.min(1.0F, exitT / 0.8F);
            float fade = 1.0F - t;
            float cx = w / 2.0F;
            float cy = h / 2.0F;
            float reach = (float)Math.sqrt(w * w + h * h) * 0.6F;
            g.fill(0, 0, w, h, Cyber.alpha(-1, fade * fade * (exitFromWhite ? 1.0F : 0.8F)));

            for (int i = 0; i < 48; i++) {
                double a = Cyber.random(i * 3 + 1) * Math.PI * 2.0;
                float inner = reach * (0.15F + t * (0.6F + Cyber.random(i * 3 + 2) * 0.5F));
                float outer = inner + reach * 0.35F * fade;
                int color = i % 3 == 0 ? th.accent2 | 0xFF000000 : th.accent | 0xFF000000;
                Cyber.line(
                    g,
                    cx + (float)Math.cos(a) * inner,
                    cy + (float)Math.sin(a) * inner,
                    cx + (float)Math.cos(a) * outer,
                    cy + (float)Math.sin(a) * outer,
                    1.0F + 2.0F * fade,
                    0,
                    Cyber.alpha(color, fade)
                );
            }

            Cyber.polygon(g, cx, cy, reach * (0.3F + t * 1.3F), 6, t, 4.0F * fade, Cyber.alpha(th.accent | 0xFF000000, fade));
            Cyber.polygon(g, cx, cy, reach * (0.2F + t * 1.0F), 6, -t, 2.0F * fade, Cyber.alpha(th.accent2 | 0xFF000000, fade * 0.7F));
        }
    }

    public static float speed() {
        return speed;
    }

    /** Sets the tunnel's target warp speed (1 = cruising); 0 gives it back to the mouse. */
    public static void warp(float target) {
        forcedWarp = target;
    }

    public static void drawRing(GuiGraphics g, float cx, float cy, float r, float progress, String caption) {
        Theme t = ThemeManager.current();
        long now = System.currentTimeMillis();
        int a1 = t.accent | 0xFF000000;
        int a2 = t.accent2 | 0xFF000000;
        Cyber.disc(g, cx, cy, r + 12.0F, -804977648);
        Cyber.arc(g, cx, cy, r + 12.0F, 0.0, Math.PI * 2, 48, 1.0F, Cyber.alpha(a1, 0.35F));
        int segments = 40;
        double step = (Math.PI * 2) / segments;

        for (int i = 0; i < segments; i++) {
            boolean lit;
            if (progress < 0.0F) {
                double head = now / 900.0 % 1.0 * segments;
                double behind = (head - i + segments) % segments;
                lit = behind < segments * 0.3;
            } else {
                lit = i < progress * segments;
            }

            int color = lit ? Draw.lerp(a1, a2, (float)i / segments) : Cyber.alpha(t.track | 0xFF000000, 0.8F);
            double a = (-Math.PI / 2) + i * step;
            Cyber.arc(g, cx, cy, r, a, step * 0.7, 2, 3.0F, color);
        }

        Cyber.dashedRing(g, cx, cy, r + 7.0F, 6, 0.4F, now / 1200.0, 1.0F, Cyber.alpha(a1, 0.6F));
        Cyber.dashedRing(g, cx, cy, r - 6.0F, 24, 0.5F, -now / 900.0, 1.0F, Cyber.alpha(a2, 0.4F));
        Font font = Minecraft.getInstance().font;
        String middle = progress < 0.0F ? "" : Math.round(Math.min(1.0F, progress) * 100.0F) + "%";
        if (!middle.isEmpty()) {
            g.drawCenteredString(font, middle, Math.round(cx), Math.round(cy) - 4, -1);
        } else {
            float pulse = 0.5F + 0.5F * (float)Math.sin(now / 200.0);
            Cyber.dot(g, cx, cy, 3.0F + pulse * 2.0F, Cyber.alpha(a1, 0.6F + 0.4F * pulse));
        }

        if (caption != null && !caption.isEmpty()) {
            int cw = font.width(caption);
            int capY = Math.round(cy + r + 18.0F);
            g.fill(Math.round(cx) - cw / 2 - 4, capY - 2, Math.round(cx) + cw / 2 + 4, capY + 10, -1073413104);
            g.drawCenteredString(font, caption, Math.round(cx), capY, t.text);
        }
    }

    public static void drawHint(GuiGraphics g, int w, int h, boolean tips) {
        Theme t = ThemeManager.current();
        Font font = Minecraft.getInstance().font;
        if (tips) {
            String[] all = TitleArt.tips();
            long now = System.currentTimeMillis();
            String tip = Lang.t(all[(int)(now / 4500L % all.length)]);
            float shown = Math.min(1.0F, (float)Math.min(now % 4500L, 4500L - now % 4500L) / 400.0F);
            g.drawCenteredString(font, tip, w / 2, h - 28, Cyber.alpha(t.text | 0xFF000000, 0.15F + 0.75F * shown));
        }

        if (Modules.interfaceModule == null || Modules.interfaceModule.interactiveBackground()) {
            if (speed > 1.2F) {
                String warp = Lang.f("WARP %.1fx", speed);
                g.drawCenteredString(
                    font, warp, w / 2, h - 14, Cyber.alpha(t.accent2 | 0xFF000000, 0.6F + 0.4F * (float)Math.sin(System.currentTimeMillis() / 80.0))
                );
            } else {
                String hint = Lang.t("Hold the click to warp faster");
                g.drawCenteredString(font, hint, w / 2, h - 14, Cyber.alpha(t.textDim | 0xFF000000, 0.7F));
            }
        }
    }

    public enum Palette {
        THEME,
        NETHER,
        END;
    }
}

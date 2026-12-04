package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.util.Lang;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

public final class CyberBackground {
    private static final int POINTS = 80;
    private static final float LINK = 64.0F;
    private static final float REACH = 95.0F;
    private static final long TRAIL_MS = 350L;
    private static final long CHARGE_MS = 1200L;
    private static final double PHI = (1.0 + Math.sqrt(5.0)) / 2.0;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final double[][] CORNERS = new double[][]{
        {0.0, 1.0, PHI},
        {0.0, -1.0, PHI},
        {0.0, 1.0, -PHI},
        {0.0, -1.0, -PHI},
        {1.0, PHI, 0.0},
        {-1.0, PHI, 0.0},
        {1.0, -PHI, 0.0},
        {-1.0, -PHI, 0.0},
        {PHI, 0.0, 1.0},
        {-PHI, 0.0, 1.0},
        {PHI, 0.0, -1.0},
        {-PHI, 0.0, -1.0}
    };
    private static final int[][] EDGES = edges();
    private static final float[] PX = new float[80];
    private static final float[] PY = new float[80];
    private static final float[] VX = new float[80];
    private static final float[] VY = new float[80];
    private static final float[] DEPTH = new float[80];
    private static final List<CyberBackground.Wave> WAVES = new ArrayList<>();
    private static final List<CyberBackground.Spark> SPARKS = new ArrayList<>();
    private static final List<CyberBackground.TrailPoint> TRAIL = new ArrayList<>();
    private static boolean started;
    private static long lastFrame;
    private static float leanX;
    private static float leanY;
    private static boolean wasDown;
    private static long chargeStart;
    private static float coreX;
    private static float coreY;
    private static float coreR;
    private static long coreHitAt;
    private static float coreHeat;

    private CyberBackground() {
    }

    private static int[][] edges() {
        List<int[]> out = new ArrayList<>();

        for (int i = 0; i < CORNERS.length; i++) {
            for (int j = i + 1; j < CORNERS.length; j++) {
                double dx = CORNERS[i][0] - CORNERS[j][0];
                double dy = CORNERS[i][1] - CORNERS[j][1];
                double dz = CORNERS[i][2] - CORNERS[j][2];
                if (Math.abs(dx * dx + dy * dy + dz * dz - 4.0) < 0.01) {
                    out.add(new int[]{i, j});
                }
            }
        }

        return out.toArray(new int[0][]);
    }

    private static void start() {
        started = true;

        for (int i = 0; i < 80; i++) {
            PX[i] = Cyber.random(i * 5 + 1);
            PY[i] = Cyber.random(i * 5 + 2);
            double a = Cyber.random(i * 5 + 3) * Math.PI * 2.0;
            float speed = 0.006F + Cyber.random(i * 5 + 4) * 0.012F;
            VX[i] = (float)Math.cos(a) * speed;
            VY[i] = (float)Math.sin(a) * speed;
            DEPTH[i] = 0.3F + Cyber.random(i * 5 + 5) * 0.7F;
        }
    }

    private static boolean interactive() {
        return Modules.interfaceModule == null || Modules.interfaceModule.interactiveBackground();
    }

    public static float leanX() {
        return leanX;
    }

    public static float leanY() {
        return leanY;
    }

    public static void pulse(float x, float y) {
        pulse(x, y, 1.0F);
    }

    public static void pulse(float x, float y, float strength) {
        WAVES.add(new CyberBackground.Wave(x, y, System.currentTimeMillis(), strength));
        if (WAVES.size() > 6) {
            WAVES.remove(0);
        }

        float dx = x - coreX;
        float dy = y - coreY;
        if (coreR > 0.0F && dx * dx + dy * dy < coreR * coreR * 2.0F) {
            coreHitAt = System.currentTimeMillis();
        }
    }

    public static void draw(GuiGraphics g, int w, int h, float alpha, float power) {
        draw(g, w, h, alpha, power, true);
    }

    public static void draw(GuiGraphics g, int w, int h, float alpha, float power, boolean menu) {
        if (!started) {
            start();
        }

        long now = System.currentTimeMillis();
        float dt = lastFrame == 0L ? 0.0F : Math.min(0.1F, (float)(now - lastFrame) / 1000.0F);
        lastFrame = now;
        Theme t = ThemeManager.current();
        int a1 = t.accent | 0xFF000000;
        int a2 = t.accent2 | 0xFF000000;
        boolean interact = interactive();
        float[] mouse = Cyber.mouse();
        boolean inside = interact && mouse[0] >= 0.0F && mouse[0] <= w && mouse[1] >= 0.0F && mouse[1] <= h;
        leanX = leanX + ((inside ? mouse[0] / w - 0.5F : 0.0F) - leanX) * Math.min(1.0F, dt * 3.0F);
        leanY = leanY + ((inside ? mouse[1] / h - 0.5F : 0.0F) - leanY) * Math.min(1.0F, dt * 3.0F);
        handleClicks(now, mouse, inside, interact);
        WAVES.removeIf(wave -> (float)(now - wave.at()) > 1600.0F + 600.0F * wave.strength());
        if (inside) {
            moveTrail(now, dt, mouse);
        }

        Draw.gradientV(g, 0, 0, w, h, Cyber.alpha(-16514294, alpha), Cyber.alpha(Draw.lerp(-16120040, a1, 0.08F), alpha));
        float horizon = h * (0.6F - leanY * 0.06F);
        float vanishX = w * (0.5F - leanX * 0.12F);
        float grid = Cyber.smooth(power, 0.05F, 0.45F);
        float coreOn = Cyber.smooth(power, 0.3F, 0.75F);
        float net = Cyber.smooth(power, 0.15F, 0.6F);
        drawStars(g, w, horizon, now, alpha * net);
        drawStreams(g, w, h, now, Cyber.alpha(a1, alpha * net * 0.35F));
        drawGrid(g, w, h, horizon, vanishX, now, a1, a2, alpha * grid);
        if (menu) {
            drawCore(g, vanishX, horizon - h * 0.2F, h * 0.15F, now, dt, mouse, inside, a1, a2, alpha * coreOn);
        } else {
            coreR = 0.0F;
        }

        drawNetwork(g, w, h, dt, now, mouse, inside, a1, a2, alpha * net);
        drawWaves(g, now, a1, a2, alpha);
        drawTrail(g, now, dt, a1, a2, alpha);
        long sweep = now % 7000L;
        if (sweep < 1400L) {
            float y = (float)(h * sweep) / 1400.0F;
            Draw.gradientV(g, 0, Math.round(y) - 18, w, Math.round(y), 0, Cyber.alpha(a1, alpha * 0.12F));
            g.fill(0, Math.round(y), w, Math.round(y) + 1, Cyber.alpha(a1, alpha * 0.35F));
        }

        for (int y = 0; y < h; y += 3) {
            g.fill(0, y, w, y + 1, Cyber.alpha(-16777216, alpha * 0.12F));
        }

        int edge = Math.min(w, h) / 4;
        Draw.gradientH(g, 0, 0, edge, h, Cyber.alpha(-1073741824, alpha), 0);
        Draw.gradientH(g, w - edge, 0, w, h, 0, Cyber.alpha(-1073741824, alpha));
        Draw.gradientV(g, 0, h - edge / 2, w, h, 0, Cyber.alpha(-1610612736, alpha));
        if (menu) {
            drawHud(g, w, h, now, a1, a2, alpha);
        }

        if (inside) {
            drawReticle(g, mouse[0], mouse[1], now, a1, a2, alpha);
        }
    }

    private static void handleClicks(long now, float[] mouse, boolean inside, boolean interact) {
        boolean down = interact && Cyber.mouseDown();
        if (down && !wasDown && inside) {
            chargeStart = now;
        }

        if (!down && wasDown && chargeStart != 0L) {
            float charge = Math.min(1.0F, (float)(now - chargeStart) / 1200.0F);
            if (inside) {
                pulse(mouse[0], mouse[1], 1.0F + charge * 2.0F);
            }

            chargeStart = 0L;
        }

        wasDown = down;
    }

    private static void moveTrail(long now, float dt, float[] mouse) {
        CyberBackground.TrailPoint last = TRAIL.isEmpty() ? null : TRAIL.get(TRAIL.size() - 1);
        if (last == null || Math.abs(last.x() - mouse[0]) + Math.abs(last.y() - mouse[1]) > 1.5F) {
            TRAIL.add(new CyberBackground.TrailPoint(mouse[0], mouse[1], now));
            if (last != null && dt > 0.0F) {
                float vx = (mouse[0] - last.x()) / dt;
                float vy = (mouse[1] - last.y()) / dt;
                float speed = (float)Math.sqrt(vx * vx + vy * vy);
                if (speed > 500.0F && SPARKS.size() < 70) {
                    for (int i = 0; i < 2; i++) {
                        double a = Math.random() * Math.PI * 2.0;
                        float s = 30.0F + (float)Math.random() * 90.0F;
                        SPARKS.add(new CyberBackground.Spark(mouse[0], mouse[1], (float)Math.cos(a) * s - vx * 0.05F, (float)Math.sin(a) * s - vy * 0.05F, now));
                    }
                }
            }
        }

        TRAIL.removeIf(p -> now - p.at() > 350L);
    }

    private static void drawTrail(GuiGraphics g, long now, float dt, int a1, int a2, float alpha) {
        TRAIL.removeIf(px -> now - px.at() > 350L);

        for (int i = 1; i < TRAIL.size(); i++) {
            CyberBackground.TrailPoint p = TRAIL.get(i - 1);
            CyberBackground.TrailPoint q = TRAIL.get(i);
            float life = Math.max(0.0F, Math.min(1.0F, 1.0F - (float)(now - q.at()) / 350.0F));
            Cyber.glowLine(g, p.x(), p.y(), q.x(), q.y(), 1.0F + life * 1.5F, Cyber.alpha(Draw.lerp(a2, a1, life), alpha * life));
        }

        Iterator<CyberBackground.Spark> it = SPARKS.iterator();

        while (it.hasNext()) {
            CyberBackground.Spark s = it.next();
            float life = 1.0F - (float)(now - s.born) / 500.0F;
            if (life <= 0.0F) {
                it.remove();
            } else {
                s.x = s.x + s.vx * dt;
                s.y = s.y + s.vy * dt;
                s.vx *= 0.94F;
                s.vy *= 0.94F;
                Cyber.dot(g, s.x, s.y, 1.0F + life * 1.5F, Cyber.alpha(life > 0.6F ? -1 : a2, alpha * life));
            }
        }

        if (chargeStart != 0L) {
            float[] mouse = Cyber.mouse();
            float charge = Math.min(1.0F, (float)(now - chargeStart) / 1200.0F);
            float r = 6.0F + charge * 22.0F;

            for (int i = 0; i < 10; i++) {
                double a = i * Math.PI / 5.0 + now / 150.0;
                float d = r * (1.6F - ((float)now / 400.0F + i * 0.1F) % 1.0F);
                Cyber.dot(g, mouse[0] + (float)Math.cos(a) * d, mouse[1] + (float)Math.sin(a) * d, 1.5F, Cyber.alpha(a2, alpha * charge));
            }

            Cyber.arc(g, mouse[0], mouse[1], r, -Math.PI / 2, (Math.PI * 2) * charge, 32, 2.0F, Cyber.alpha(charge >= 1.0F ? -1 : a2, alpha));
            Cyber.disc(g, mouse[0], mouse[1], 2.0F + charge * 4.0F, Cyber.alpha(a1, alpha * (0.3F + 0.5F * charge)));
        }
    }

    private static void drawStars(GuiGraphics g, int w, float horizon, long now, float alpha) {
        if (!(alpha <= 0.0F)) {
            for (int layer = 0; layer < 3; layer++) {
                float depth = 0.3F + layer * 0.35F;

                for (int i = 0; i < 35; i++) {
                    int seed = layer * 1000 + i;
                    float x = (Cyber.random(seed * 3 + 1) * w + (float)now / 1000.0F * 4.0F * depth - leanX * 30.0F * depth) % w;
                    if (x < 0.0F) {
                        x += w;
                    }

                    float y = Cyber.random(seed * 3 + 2) * horizon * 0.95F - leanY * 15.0F * depth;
                    float twinkle = 0.4F + 0.6F * (0.5F + 0.5F * (float)Math.sin(now / 700.0 + seed));
                    Cyber.dot(g, x, y, 0.6F + depth, Cyber.alpha(-1, alpha * twinkle * depth));
                }
            }
        }
    }

    private static void drawGrid(GuiGraphics g, int w, int h, float horizon, float vanishX, long now, int a1, int a2, float alpha) {
        if (!(alpha <= 0.0F)) {
            float floor = h - horizon;
            Draw.gradientV(g, 0, Math.round(horizon) - 30, w, Math.round(horizon), 0, Cyber.alpha(a2, alpha * 0.25F));
            Cyber.glowLine(g, 0.0F, horizon, w, horizon, 1.0F, Cyber.alpha(a1, alpha));
            float scroll = (float)(now % 1600L) / 1600.0F;

            for (int k = 1; k < 26; k++) {
                float z = k - scroll;
                if (!(z < 0.25F)) {
                    float y = horizon + floor * 0.55F / z;
                    if (!(y >= h)) {
                        float near = Math.min(1.0F, (y - horizon) / floor * 2.2F);
                        float bend = 0.0F;

                        for (CyberBackground.Wave wave : WAVES) {
                            float radius = (float)(now - wave.at()) / 1000.0F * 260.0F * (float)Math.sqrt(wave.strength());
                            float d = Math.abs(Math.abs(y - wave.y()) - radius);
                            bend = Math.max(bend, Math.max(0.0F, 1.0F - d / 25.0F) * (1.0F - (float)(now - wave.at()) / 2000.0F));
                        }

                        int color = Draw.lerp(a2, -1, bend * 0.6F);
                        Cyber.line(g, 0.0F, y, w, y, 0.6F + near + bend * 1.5F, Cyber.alpha(color, alpha * (0.1F + 0.55F * near + 0.4F * bend)));
                    }
                }
            }

            for (int k = -16; k <= 16; k++) {
                float bottomX = w / 2.0F + k * w / 7.5F;
                Cyber.line(g, vanishX, horizon, bottomX, h, 1.0F, Cyber.alpha(a2, alpha * 0.05F), Cyber.alpha(a2, alpha * 0.7F));
            }

            for (int i = 0; i < 6; i++) {
                int k = Math.round((Cyber.random(i * 13 + 7) - 0.5F) * 20.0F);
                float period = 1800.0F + Cyber.random(i * 13 + 8) * 2200.0F;
                float p = (float)((now + i * 977) % (long)period) / period;
                float along = p * p;
                float bottomX = w / 2.0F + k * w / 7.5F;
                float x = vanishX + (bottomX - vanishX) * along;
                float y = horizon + floor * along;
                Cyber.dot(g, x, y, 1.5F + along * 3.0F, Cyber.alpha(-1, alpha * (0.4F + 0.6F * along)));
                Cyber.line(g, vanishX + (bottomX - vanishX) * along * 0.85F, horizon + floor * along * 0.85F, x, y, 1.0F, 0, Cyber.alpha(a1, alpha));
            }
        }
    }

    private static void drawCore(GuiGraphics g, float cx, float cy, float r, long now, float dt, float[] mouse, boolean inside, int a1, int a2, float alpha) {
        coreX = cx;
        coreY = cy;
        coreR = r;
        if (!(alpha <= 0.0F)) {
            float dmx = mouse[0] - cx;
            float dmy = mouse[1] - cy;
            boolean near = inside && dmx * dmx + dmy * dmy < r * r * 3.2F;
            coreHeat = coreHeat + ((near ? 1.0F : 0.0F) - coreHeat) * Math.min(1.0F, dt * 4.0F);
            float overload = Math.max(0.0F, 1.0F - (float)(now - coreHitAt) / 900.0F);
            double spin = now / 4000.0 * (1.0F + coreHeat * 2.0F) + overload * 2.0F;
            double yaw = spin + leanX * 1.2;
            double pitch = 0.35 + leanY * 0.9 + Math.sin(spin * 0.7) * 0.15;
            float[][] p = new float[CORNERS.length][3];
            double cosY = Math.cos(yaw);
            double sinY = Math.sin(yaw);
            double cosP = Math.cos(pitch);
            double sinP = Math.sin(pitch);
            float breathe = (1.0F + 0.04F * (float)Math.sin(now / 700.0)) * (1.0F + overload * 0.35F);

            for (int i = 0; i < CORNERS.length; i++) {
                double x = CORNERS[i][0] * cosY - CORNERS[i][2] * sinY;
                double z = CORNERS[i][0] * sinY + CORNERS[i][2] * cosY;
                double y = CORNERS[i][1] * cosP - z * sinP;
                z = CORNERS[i][1] * sinP + z * cosP;
                double scale = 4.0 / (4.0 + z * 0.6);
                p[i][0] = cx + (float)(x * scale) * r / 1.9F * breathe;
                p[i][1] = cy + (float)(y * scale) * r / 1.9F * breathe;
                p[i][2] = (float)z;
            }

            int hot = Draw.lerp(a1, -1, Math.max(coreHeat * 0.3F, overload));
            Cyber.dashedRing(g, cx, cy, r * 1.55F, 24, 0.55F, now / 3000.0, 1.0F, Cyber.alpha(a1, alpha * (0.35F + coreHeat * 0.3F)));
            Cyber.dashedRing(g, cx, cy, r * 1.75F, 8, 0.3F, -now / 2200.0 * (1.0F + coreHeat), 1.5F, Cyber.alpha(a2, alpha * 0.3F));
            if (overload > 0.0F) {
                Cyber.arc(g, cx, cy, r * (1.2F + (1.0F - overload) * 1.5F), 0.0, Math.PI * 2, 48, 2.0F, Cyber.alpha(-1, alpha * overload));
            }

            for (int[] e : EDGES) {
                float depth = 0.5F - (p[e[0]][2] + p[e[1]][2]) / 6.0F;
                int color = Draw.lerp(a2, hot, Math.max(0.0F, Math.min(1.0F, depth)));
                Cyber.glowLine(g, p[e[0]][0], p[e[0]][1], p[e[1]][0], p[e[1]][1], 1.0F, Cyber.alpha(color, alpha * (0.35F + 0.5F * depth + coreHeat * 0.15F)));
            }

            for (float[] c : p) {
                Cyber.dot(g, c[0], c[1], 2.5F + coreHeat, Cyber.alpha(-1, alpha * 0.8F));
            }

            if (coreHeat > 0.3F) {
                long flicker = now / 70L;

                for (int k = 0; k < 2; k++) {
                    float[] from = p[(int)(Cyber.random((int)flicker * 7 + k) * p.length) % p.length];
                    drawBolt(g, from[0], from[1], mouse[0], mouse[1], (int)flicker * 13 + k * 101, Cyber.alpha(k == 0 ? a1 : a2, alpha * coreHeat));
                }
            }
        }
    }

    private static void drawBolt(GuiGraphics g, float x1, float y1, float x2, float y2, int seed, int color) {
        int pieces = 7;
        float nx = -(y2 - y1);
        float ny = x2 - x1;
        float len = (float)Math.sqrt(nx * nx + ny * ny);
        if (!(len < 1.0F)) {
            nx /= len;
            ny /= len;
            float px = x1;
            float py = y1;

            for (int i = 1; i <= pieces; i++) {
                float f = (float)i / pieces;
                float jitter = i == pieces ? 0.0F : (Cyber.random(seed + i) - 0.5F) * 18.0F;
                float qx = x1 + (x2 - x1) * f + nx * jitter;
                float qy = y1 + (y2 - y1) * f + ny * jitter;
                Cyber.glowLine(g, px, py, qx, qy, 1.0F, color);
                px = qx;
                py = qy;
            }
        }
    }

    private static void drawNetwork(GuiGraphics g, int w, int h, float dt, long now, float[] mouse, boolean inside, int a1, int a2, float alpha) {
        if (!(alpha <= 0.0F)) {
            float[] sx = new float[80];
            float[] sy = new float[80];

            for (int i = 0; i < 80; i++) {
                float x = PX[i] * w;
                float y = PY[i] * h;
                float pushX = 0.0F;
                float pushY = 0.0F;
                if (inside) {
                    float dx = x - mouse[0];
                    float dy = y - mouse[1];
                    float d = (float)Math.sqrt(dx * dx + dy * dy);
                    if (d < 152.0F && d > 1.0F) {
                        float f = (1.0F - d / 152.0F) * 60.0F;
                        pushX += -dy / d * f - dx / d * f * 0.25F;
                        pushY += dx / d * f - dy / d * f * 0.25F;
                    }
                }

                for (CyberBackground.Wave wave : WAVES) {
                    float radius = (float)(now - wave.at()) / 1000.0F * 260.0F * (float)Math.sqrt(wave.strength());
                    float dx = x - wave.x();
                    float dy = y - wave.y();
                    float d = (float)Math.sqrt(dx * dx + dy * dy);
                    if (d > 1.0F && Math.abs(d - radius) < 30.0F) {
                        float f = (1.0F - Math.abs(d - radius) / 30.0F) * 900.0F * wave.strength();
                        pushX += dx / d * f;
                        pushY += dy / d * f;
                    }
                }

                float[] var10000 = PX;
                var10000[i] += (VX[i] + pushX / w) * dt;
                var10000 = PY;
                var10000[i] += (VY[i] + pushY / h) * dt;
                PX[i] = PX[i] - (float)Math.floor(PX[i]);
                PY[i] = PY[i] - (float)Math.floor(PY[i]);
                sx[i] = PX[i] * w - leanX * 40.0F * DEPTH[i];
                sy[i] = PY[i] * h - leanY * 25.0F * DEPTH[i];
            }

            for (int i = 0; i < 80; i++) {
                for (int j = i + 1; j < 80; j++) {
                    float dx = sx[i] - sx[j];
                    float dy = sy[i] - sy[j];
                    float d2 = dx * dx + dy * dy;
                    if (d2 < 4096.0F) {
                        float f = 1.0F - (float)Math.sqrt(d2) / 64.0F;
                        Cyber.line(g, sx[i], sy[i], sx[j], sy[j], 0.7F, Cyber.alpha(a1, alpha * f * 0.45F));
                    }
                }

                if (inside) {
                    float dx = sx[i] - mouse[0];
                    float dy = sy[i] - mouse[1];
                    float d = (float)Math.sqrt(dx * dx + dy * dy);
                    if (d < 95.0F) {
                        Cyber.line(g, mouse[0], mouse[1], sx[i], sy[i], 1.0F, Cyber.alpha(a2, alpha * (1.0F - d / 95.0F)), Cyber.alpha(a1, alpha * 0.2F));
                    }
                }

                float twinkle = 0.6F + 0.4F * (float)Math.sin(now / 500.0 + i);
                Cyber.dot(g, sx[i], sy[i], 1.0F + DEPTH[i] * 2.0F, Cyber.alpha(i % 4 == 0 ? a2 : -1, alpha * twinkle * (0.4F + 0.6F * DEPTH[i])));
            }
        }
    }

    private static void drawWaves(GuiGraphics g, long now, int a1, int a2, float alpha) {
        for (CyberBackground.Wave wave : WAVES) {
            float age = (float)(now - wave.at()) / 1000.0F;
            float life = 1.6F + 0.6F * wave.strength();
            float radius = age * 260.0F * (float)Math.sqrt(wave.strength());
            float fade = Math.max(0.0F, 1.0F - age / life);
            int color = wave.strength() > 2.5F ? Draw.lerp(a2, -1, fade * 0.5F) : a2;
            Cyber.arc(g, wave.x(), wave.y(), radius, 0.0, Math.PI * 2, 56, (2.0F * fade + 0.5F) * wave.strength(), Cyber.alpha(color, alpha * fade));
            Cyber.arc(g, wave.x(), wave.y(), radius * 0.8F, 0.0, Math.PI * 2, 40, 1.0F, Cyber.alpha(a1, alpha * fade * 0.4F));
            if (wave.strength() > 1.5F) {
                Cyber.dashedRing(g, wave.x(), wave.y(), radius * 0.6F, 12, 0.4F, age * 3.0F, 1.0F, Cyber.alpha(a1, alpha * fade * 0.5F));
            }
        }
    }

    private static void drawStreams(GuiGraphics g, int w, int h, long now, int color) {
        for (int i = 0; i < 14; i++) {
            float side = Cyber.random(i * 17 + 3);
            float x = side < 0.5F ? side * w * 0.36F : w - (side - 0.5F) * w * 0.36F;
            float speed = 40.0F + Cyber.random(i * 17 + 4) * 70.0F;
            float head = ((float)now / 1000.0F * speed + Cyber.random(i * 17 + 5) * h) % (h + 80);

            for (int k = 0; k < 10; k++) {
                float y = head - k * 6;
                if (!(y < 0.0F) && !(y > h) && !(Cyber.random((int)(now / 120L) + i * 31 + k * 7) < 0.25F)) {
                    g.fill(Math.round(x), Math.round(y), Math.round(x) + 2, Math.round(y) + 4, Cyber.alpha(color, k == 0 ? 1.0F : 1.0F - k / 10.0F));
                }
            }
        }
    }

    private static void drawHud(GuiGraphics g, int w, int h, long now, int a1, int a2, float alpha) {
        Font font = Minecraft.getInstance().font;
        int c = Cyber.alpha(a1, alpha * (0.55F + 0.15F * (float)Math.sin(now / 900.0)));
        int len = 16;
        int in = 6;
        g.fill(in, in, in + len, in + 1, c);
        g.fill(in, in, in + 1, in + len, c);
        g.fill(w - in - len, in, w - in, in + 1, c);
        g.fill(w - in - 1, in, w - in, in + len, c);
        g.fill(in, h - in - 1, in + len, h - in, c);
        g.fill(in, h - in - len, in + 1, h - in, c);
        g.fill(w - in - len, h - in - 1, w - in, h - in, c);
        g.fill(w - in - 1, h - in - len, w - in, h - in, c);
        float rx = w - 26;
        float ry = 28.0F;
        float rr = 16.0F;
        Cyber.disc(g, rx, ry, rr, Cyber.alpha(-16514294, alpha * 0.7F));
        Cyber.arc(g, rx, ry, rr, 0.0, Math.PI * 2, 32, 1.0F, Cyber.alpha(a1, alpha * 0.7F));
        Cyber.arc(g, rx, ry, rr * 0.5F, 0.0, Math.PI * 2, 20, 0.6F, Cyber.alpha(a1, alpha * 0.3F));
        double sweep = now / 700.0 % (Math.PI * 2);

        for (int k = 0; k < 6; k++) {
            double a = sweep - k * 0.08;
            Cyber.line(g, rx, ry, rx + (float)Math.cos(a) * rr, ry + (float)Math.sin(a) * rr, 1.0F, Cyber.alpha(a1, alpha * (0.8F - k * 0.13F)));
        }

        for (int i = 0; i < 80; i += 4) {
            double a = Math.atan2(PY[i] - 0.5, PX[i] - 0.5);
            float d = (float)Math.min(1.0, Math.hypot(PX[i] - 0.5, PY[i] - 0.5) * 1.6) * rr;
            double behind = (sweep - a + (Math.PI * 4)) % (Math.PI * 2);
            float lit = (float)Math.max(0.0, 1.0 - behind / 2.5);
            Cyber.dot(g, rx + (float)Math.cos(a) * d, ry + (float)Math.sin(a) * d, 1.5F, Cyber.alpha(a2, alpha * lit));
        }

        float temp = 38.5F + 2.5F * (float)Math.sin(now / 2300.0) + coreHeat * 24.0F;
        String[] lines = new String[]{
            LocalTime.now().format(CLOCK), Lang.t("LINK ONLINE"), "FPS " + Minecraft.getInstance().getFps(), Lang.f("CORE %.1f°C", temp)
        };
        g.pose().pushMatrix();
        g.pose().scale(0.75F, 0.75F);

        for (int i = 0; i < lines.length; i++) {
            int tw = font.width(lines[i]);
            int color = i == 3 && coreHeat > 0.5F ? Cyber.alpha(a2, alpha) : Cyber.alpha(i == 0 ? a1 : -4669224, alpha * 0.85F);
            g.drawString(font, lines[i], Math.round((w - 10) / 0.75F) - tw, Math.round((ry + rr + 6.0F + i * 8) / 0.75F), color, false);
        }

        g.pose().popMatrix();
    }

    private static void drawReticle(GuiGraphics g, float x, float y, long now, int a1, int a2, float alpha) {
        double turn = now / 600.0;
        Cyber.dashedRing(g, x, y, 11.0F, 4, 0.5F, turn, 1.0F, Cyber.alpha(a1, alpha * 0.8F));
        Cyber.dashedRing(g, x, y, 16.0F, 3, 0.2F, -turn * 1.5, 1.0F, Cyber.alpha(a2, alpha * 0.5F));
    }

    private static final class Spark {
        float x;
        float y;
        float vx;
        float vy;
        final long born;

        Spark(float x, float y, float vx, float vy, long born) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.born = born;
        }
    }

    private record TrailPoint(float x, float y, long at) {
    }

    private record Wave(float x, float y, long at, float strength) {
    }
}

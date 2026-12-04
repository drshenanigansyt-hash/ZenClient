package fr.allan.zenclient.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;

public final class MenuFx {
    private final Map<Object, float[]> springs = new HashMap<>();
    private final List<MenuFx.Spark> sparks = new ArrayList<>();
    private static final String[] POINTER = new String[]{
        "o.........",
        "oo........",
        "o#o.......",
        "o##o......",
        "o###o.....",
        "o####o....",
        "o#####o...",
        "o######o..",
        "o####ooooo",
        "o#oo#o....",
        "oo..o#o...",
        ".....oo..."
    };

    public float spring(Object key, boolean target, float dt) {
        float[] s = this.springs.computeIfAbsent(key, k -> new float[]{target ? 1.0F : 0.0F, 0.0F});
        float goal = target ? 1.0F : 0.0F;
        int steps = Math.max(1, (int)Math.ceil(dt / 0.004F));
        float h = dt / steps;

        for (int i = 0; i < steps; i++) {
            float force = (goal - s[0]) * 260.0F - s[1] * 18.0F;
            s[1] += force * h;
            s[0] += s[1] * h;
        }

        return s[0];
    }

    public void burst(float x, float y, Theme t) {
        for (int i = 0; i < 14; i++) {
            MenuFx.Spark s = new MenuFx.Spark();
            double angle = Math.random() * Math.PI * 2.0;
            float speed = 40.0F + (float)Math.random() * 90.0F;
            s.x = x;
            s.y = y;
            s.vx = (float)Math.cos(angle) * speed;
            s.vy = (float)Math.sin(angle) * speed - 30.0F;
            s.life = 0.45F + (float)Math.random() * 0.35F;
            s.color = i % 2 == 0 ? t.accent | 0xFF000000 : t.accent2 | 0xFF000000;
            this.sparks.add(s);
        }
    }

    public void drawSparks(GuiGraphics g, float dt) {
        Iterator<MenuFx.Spark> it = this.sparks.iterator();

        while (it.hasNext()) {
            MenuFx.Spark s = it.next();
            s.life -= dt;
            if (s.life <= 0.0F) {
                it.remove();
            } else {
                s.vy += 220.0F * dt;
                s.x = s.x + s.vx * dt;
                s.y = s.y + s.vy * dt;
                int x = Math.round(s.x);
                int y = Math.round(s.y);
                g.fill(x, y, x + 2, y + 2, Draw.fade(s.color, Math.min(1.0F, s.life * 2.5F)));
            }
        }
    }

    public static void hoverLight(GuiGraphics g, int x1, int y1, int x2, int y2, int mx, int my, int color) {
        int reach = 34;
        int cx = Math.max(x1, Math.min(x2, mx));
        int cy = Math.max(y1, Math.min(y2, my));

        for (int d = -reach; d <= reach; d += 2) {
            float f = 1.0F - (float)Math.abs(d) / reach;
            int c = Draw.fade(color, f * f);
            int x = cx + d;
            if (x >= x1 && x < x2) {
                g.fill(x, y1, x + 2, y1 + 1, c);
                g.fill(x, y2 - 1, x + 2, y2, c);
            }

            int y = cy + d / 2;
            if (y >= y1 && y < y2) {
                g.fill(x1, y, x1 + 1, y + 1, c);
                g.fill(x2 - 1, y, x2, y + 1, c);
            }
        }
    }

    public static void drawPointer(GuiGraphics g, int mx, int my, Theme t) {
        for (int row = 0; row < POINTER.length; row++) {
            for (int col = 0; col < POINTER[row].length(); col++) {
                char c = POINTER[row].charAt(col);
                if (c != '.') {
                    int color = c == 'o' ? -16448502 : Draw.lerp(t.accent | 0xFF000000, t.accent2 | 0xFF000000, (float)row / POINTER.length);
                    g.fill(mx + col, my + row, mx + col + 1, my + row + 1, color);
                }
            }
        }
    }

    public static void glitch(GuiGraphics g, int x, int y, int w, int h, float strength, long seed, Theme t) {
        for (int i = 0; i < 4; i++) {
            int sliceY = y + Math.floorMod(seed * 31L + i * 97L, Math.max(1, h));
            int sliceH = 2 + (int)Math.floorMod(seed + i * 13L, 6L);
            int shift = (int)((float)(Math.floorMod(seed * 7L + i * 5L, 21L) - 10L) * strength);
            g.fill(x + shift, sliceY, x + w + shift, sliceY + sliceH, Draw.fade(i % 2 == 0 ? t.accent | 0xFF000000 : t.accent2 | 0xFF000000, 0.35F * strength));
        }
    }

    private static final class Spark {
        float x;
        float y;
        float vx;
        float vy;
        float life;
        int color;
    }
}

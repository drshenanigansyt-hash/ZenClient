package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.GuiGraphics;

public final class NeonWidgets {
    private static final Map<Object, float[]> LIT = new WeakHashMap<>();
    private static final Map<Object, Long> LAST_FRAME = new WeakHashMap<>();
    private static final Map<Object, Long> HOVER_START = new WeakHashMap<>();

    private NeonWidgets() {
    }

    public static boolean enabled() {
        return Modules.interfaceModule != null && Modules.interfaceModule.neonButtons();
    }

    private static float lit(Object widget, boolean hovered) {
        long now = System.currentTimeMillis();
        Long last = LAST_FRAME.put(widget, now);
        float dt = last == null ? 0.0F : Math.min(0.1F, (float)(now - last) / 1000.0F);
        float[] s = LIT.computeIfAbsent(widget, k -> new float[1]);
        s[0] += ((hovered ? 1.0F : 0.0F) - s[0]) * Math.min(1.0F, dt * 12.0F);
        if (hovered) {
            HOVER_START.putIfAbsent(widget, now);
        } else {
            HOVER_START.remove(widget);
        }

        return s[0];
    }

    public static void drawButton(GuiGraphics g, Object widget, int x, int y, int w, int h, boolean active, boolean hovered, float alpha) {
        Theme t = ThemeManager.current();
        int a1 = t.accent | 0xFF000000;
        int a2 = t.accent2 | 0xFF000000;
        long now = System.currentTimeMillis();
        float lit = active ? lit(widget, hovered) : 0.0F;
        int cut = Math.max(2, h / 4);
        Draw.chamfer(g, x, y, x + w, y + h, Cyber.alpha(Draw.lerp(-16119530, Draw.lerp(-16119530, a1, 0.18F), lit), alpha * (active ? 0.82F : 0.55F)), cut);
        Draw.gradientV(g, x + cut, y + 1, x + w - cut, y + h / 2, Cyber.alpha(-1, alpha * (0.04F + 0.05F * lit)), 0);
        int edge = active ? Draw.lerp(Cyber.alpha(t.border | 0xFF000000, 0.9F), a1, 0.35F + 0.65F * lit) : Cyber.alpha(-12961208, 0.8F);
        edge = Cyber.alpha(edge, alpha);
        float x1 = x;
        float y1 = y;
        float x2 = x + w - 1;
        float y2 = y + h - 1;
        Cyber.line(g, x1 + cut, y1 + 0.5F, x2 - cut + 1.0F, y1 + 0.5F, 1.0F, edge);
        Cyber.line(g, x1 + cut, y2 + 0.5F, x2 - cut + 1.0F, y2 + 0.5F, 1.0F, edge);
        Cyber.line(g, x1 + 0.5F, y1 + cut, x1 + 0.5F, y2 - cut + 1.0F, 1.0F, edge);
        Cyber.line(g, x2 + 0.5F, y1 + cut, x2 + 0.5F, y2 - cut + 1.0F, 1.0F, edge);
        Cyber.line(g, x1 + cut, y1 + 0.5F, x1 + 0.5F, y1 + cut, 1.0F, edge);
        Cyber.line(g, x2 - cut + 1.0F, y1 + 0.5F, x2 + 0.5F, y1 + cut, 1.0F, edge);
        Cyber.line(g, x1 + 0.5F, y2 - cut + 1.0F, x1 + cut, y2 + 0.5F, 1.0F, edge);
        Cyber.line(g, x2 + 0.5F, y2 - cut + 1.0F, x2 - cut + 1.0F, y2 + 0.5F, 1.0F, edge);
        if (lit > 0.01F) {
            int glow = Cyber.alpha(a1, alpha * lit * 0.25F);
            Cyber.line(g, x1 + cut, y1 - 0.5F, x2 - cut + 1.0F, y1 - 0.5F, 2.0F, glow);
            Cyber.line(g, x1 + cut, y2 + 1.5F, x2 - cut + 1.0F, y2 + 1.5F, 2.0F, glow);
            int barH = Math.round((h - 6) * lit);
            g.fill(x + 3, y + h / 2 - barH / 2, x + 5, y + h / 2 + (barH + 1) / 2, Cyber.alpha(a2, alpha * lit));
            float in = (1.0F - lit) * 6.0F;
            int bc = Cyber.alpha(a2, alpha * lit);
            int len = 5;
            Cyber.line(g, x1 - 2.0F - in, y1 - 2.0F - in, x1 - 2.0F - in + len, y1 - 2.0F - in, 1.0F, bc);
            Cyber.line(g, x1 - 2.0F - in, y1 - 2.0F - in, x1 - 2.0F - in, y1 - 2.0F - in + len, 1.0F, bc);
            Cyber.line(g, x2 + 3.0F + in, y2 + 3.0F + in, x2 + 3.0F + in - len, y2 + 3.0F + in, 1.0F, bc);
            Cyber.line(g, x2 + 3.0F + in, y2 + 3.0F + in, x2 + 3.0F + in, y2 + 3.0F + in - len, 1.0F, bc);
        }

        Long start = HOVER_START.get(widget);
        if (start != null && active) {
            float run = (float)(now - start) / 450.0F;
            if (run < 1.0F) {
                float sx = x + (w + h) * run - h;
                g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
                Cyber.line(g, sx, y + h, sx + h * 0.6F, y, 6.0F, Cyber.alpha(-1, alpha * 0.25F * (1.0F - run)));
                g.disableScissor();
            }
        }
    }

    public static void drawSlider(GuiGraphics g, Object widget, int x, int y, int w, int h, double value, boolean active, boolean hovered, float alpha) {
        Theme t = ThemeManager.current();
        int a1 = t.accent | 0xFF000000;
        int a2 = t.accent2 | 0xFF000000;
        float lit = active ? lit(widget, hovered) : 0.0F;
        int cut = Math.max(2, h / 4);
        Draw.chamfer(g, x, y, x + w, y + h, Cyber.alpha(-16119530, alpha * 0.82F), cut);
        int fill = Math.round((w - 4) * (float)Math.max(0.0, Math.min(1.0, value)));
        Draw.gradientH(g, x + 2, y + h - 4, x + 2 + fill, y + h - 2, Cyber.alpha(a1, alpha * 0.9F), Cyber.alpha(a2, alpha * 0.9F));
        g.fill(x + 2, y + 2, x + 2 + fill, y + h - 4, Cyber.alpha(a1, alpha * (0.08F + 0.08F * lit)));
        int edge = Cyber.alpha(Draw.lerp(t.border | 0xFF000000, a1, 0.3F + 0.6F * lit), alpha);
        g.fill(x + cut, y, x + w - cut, y + 1, edge);
        g.fill(x + cut, y + h - 1, x + w - cut, y + h, edge);
        g.fill(x, y + cut, x + 1, y + h - cut, edge);
        g.fill(x + w - 1, y + cut, x + w, y + h - cut, edge);
        int hx = x + (int)(value * (w - 8)) + 3;
        g.fill(hx - 2, y + 1, hx + 4, y + h - 1, Cyber.alpha(a2, alpha * (0.15F + 0.25F * lit)));
        g.fill(hx, y + 2, hx + 2, y + h - 2, Cyber.alpha(Draw.lerp(a2, -1, lit * 0.5F), alpha));
    }
}

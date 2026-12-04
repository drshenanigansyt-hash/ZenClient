package fr.allan.zenclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

public final class Cyber {
    private Cyber() {
    }

    public static void line(GuiGraphics g, float x1, float y1, float x2, float y2, float thickness, int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float)Math.sqrt(dx * dx + dy * dy);
        if (!(len < 0.3F) && color >>> 24 != 0 && thickness > 0.0F && !(thickness > 64.0F) && Float.isFinite(len)) {
            Matrix3x2fStack pose = g.pose();
            pose.pushMatrix();
            pose.translate(x1, y1);
            pose.rotate((float)Math.atan2(dy, dx));
            pose.scale(len, thickness);
            pose.translate(0.0F, -0.5F);
            g.fill(0, 0, 1, 1, color);
            pose.popMatrix();
        }
    }

    public static void line(GuiGraphics g, float x1, float y1, float x2, float y2, float thickness, int from, int to) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float)Math.sqrt(dx * dx + dy * dy);
        if (!(len < 0.3F) && thickness > 0.0F && !(thickness > 64.0F) && Float.isFinite(len)) {
            Matrix3x2fStack pose = g.pose();
            pose.pushMatrix();
            pose.translate(x1, y1);
            pose.rotate((float)(Math.atan2(dy, dx) - (Math.PI / 2)));
            pose.scale(thickness, len);
            pose.translate(-0.5F, 0.0F);
            g.fillGradient(0, 0, 1, 1, from, to);
            pose.popMatrix();
        }
    }

    public static void glowLine(GuiGraphics g, float x1, float y1, float x2, float y2, float thickness, int color) {
        line(g, x1, y1, x2, y2, thickness * 3.5F, alpha(color, 0.2F));
        line(g, x1, y1, x2, y2, thickness, color);
    }

    public static void arc(GuiGraphics g, float cx, float cy, float r, double start, double sweep, int segments, float thickness, int color) {
        for (int i = 0; i < segments; i++) {
            double a1 = start + sweep * i / segments;
            double a2 = start + sweep * (i + 1) / segments;
            line(g, cx + (float)Math.cos(a1) * r, cy + (float)Math.sin(a1) * r, cx + (float)Math.cos(a2) * r, cy + (float)Math.sin(a2) * r, thickness, color);
        }
    }

    public static void dashedRing(GuiGraphics g, float cx, float cy, float r, int dashes, float fill, double turn, float thickness, int color) {
        double step = (Math.PI * 2) / dashes;
        int pieces = Math.max(2, (int)(r * step * fill / 6.0));

        for (int i = 0; i < dashes; i++) {
            arc(g, cx, cy, r, turn + i * step, step * fill, pieces, thickness, color);
        }
    }

    public static void polygon(GuiGraphics g, float cx, float cy, float r, int sides, double turn, float thickness, int color) {
        arc(g, cx, cy, r, turn, Math.PI * 2, sides, thickness, color);
    }

    public static void disc(GuiGraphics g, float cx, float cy, float r, int color) {
        int top = Math.round(cy - r);
        int bottom = Math.round(cy + r);

        for (int y = top; y < bottom; y++) {
            float dy = y + 0.5F - cy;
            float half = (float)Math.sqrt(Math.max(0.0F, r * r - dy * dy));
            g.fill(Math.round(cx - half), y, Math.round(cx + half), y + 1, color);
        }
    }

    public static void dot(GuiGraphics g, float x, float y, float size, int color) {
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(x - size / 2.0F, y - size / 2.0F);
        pose.scale(size, size);
        g.fill(0, 0, 1, 1, color);
        pose.popMatrix();
    }

    public static int alpha(int color, float factor) {
        int a = Math.round((color >>> 24) * Math.max(0.0F, Math.min(1.0F, factor)));
        return a << 24 | color & 16777215;
    }

    public static float[] mouse() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getWindow() != null && mc.mouseHandler != null
            ? new float[]{(float)mc.mouseHandler.getScaledXPos(mc.getWindow()), (float)mc.mouseHandler.getScaledYPos(mc.getWindow())}
            : new float[]{-1.0F, -1.0F};
    }

    public static boolean mouseDown() {
        Minecraft mc = Minecraft.getInstance();
        return mc.getWindow() != null && GLFW.glfwGetMouseButton(mc.getWindow().handle(), 0) == 1;
    }

    public static float random(int seed) {
        int x = seed * 73244475;
        x = (x >>> 16 ^ x) * 73244475;
        x = x >>> 16 ^ x;
        return (x & 65535) / 65535.0F;
    }

    public static float smooth(float value, float from, float to) {
        float t = Math.max(0.0F, Math.min(1.0F, (value - from) / (to - from)));
        return t * t * (3.0F - 2.0F * t);
    }
}

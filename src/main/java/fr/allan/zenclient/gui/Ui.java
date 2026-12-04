package fr.allan.zenclient.gui;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

/**
 * Draws at the screen's real pixel resolution: the caller sets the pose to physical pixels (1 / gui scale) and every
 * coordinate given here is in "design pixels" (CSS-like px), multiplied by {@link #u}.
 *
 * Fast: rounded corners, outlines and glows come from small anti-aliased alpha textures made once per size and cached
 * (a rounded rectangle is 4 corner blits + 3 fills, a glow 8 blits), tinted by the vertex colour. Text uses bundled
 * Noto Sans TTF fonts whose glyph atlas matches the physical size, so nothing is stretched or pixelated.
 */
public final class Ui {
    /** Design px to physical px. One of these, so the fonts' oversample matches it exactly. */
    public static final float[] SCALES = {0.75F, 1.0F, 1.25F, 1.5F, 1.75F, 2.0F};
    private static final String[] SCALE_KEYS = {"075", "100", "125", "150", "175", "200"};
    private static final Map<String, Identifier> TEXTURES = new HashMap<>();

    public enum F {
        R11, R12, M12, S10, S11, S14, B15, B22, I15, I22, B54, N11, N12, N10B, N12B, N14B, N22B, I36
    }

    /** Per-style font swap: remap[f] is drawn instead of f (a style can turn the whole menu monospace, for example). */
    public final F[] remap = F.values().clone();

    public void resetRemap() {
        for (F f : F.values()) {
            this.remap[f.ordinal()] = f;
        }
    }

    public GuiGraphics g;
    public Font font;
    public float u = 1.0F;
    private int scaleIndex = 1;
    /** Multiplies the alpha of everything drawn (fades). */
    public float alpha = 1.0F;
    /** Offsets added to every coordinate (row entrance slides). */
    public float ox;
    public float oy;
    private final Style[][] styles = new Style[F.values().length][SCALES.length];

    public Ui() {
        for (F f : F.values()) {
            for (int i = 0; i < SCALES.length; i++) {
                String id = "ui/" + f.name().toLowerCase() + "_" + SCALE_KEYS[i];
                this.styles[f.ordinal()][i] = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("zenclient", id)));
            }
        }
    }

    public void begin(GuiGraphics g, int scaleIndex) {
        this.g = g;
        this.font = Minecraft.getInstance().font;
        this.scaleIndex = Math.max(0, Math.min(SCALES.length - 1, scaleIndex));
        this.u = SCALES[this.scaleIndex];
        this.alpha = 1.0F;
        this.ox = 0.0F;
        this.oy = 0.0F;
    }

    // ------------------------------------------------------------------ colours

    public static int a(int argb, float f) {
        int al = (int)((argb >>> 24) * Math.max(0.0F, Math.min(1.0F, f)));
        return al << 24 | argb & 0xFFFFFF;
    }

    public static int rgb(int rgb, float alpha) {
        return (int)(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) << 24 | rgb & 0xFFFFFF;
    }

    public static int mix(int c1, int c2, float t) {
        return Draw.lerp(c1, c2, Math.max(0.0F, Math.min(1.0F, t)));
    }

    private int c(int argb) {
        return this.alpha >= 0.999F ? argb : a(argb, this.alpha);
    }

    private int px(float design, float offset) {
        return Math.round((design + offset) * this.u);
    }

    // ------------------------------------------------------------------ generated alpha textures

    private interface AlphaFn {
        float at(float x, float y);
    }

    /** Texture sampled with linear filtering, for the ones that get stretched (gradients, glows). */
    private static final class SmoothTexture extends DynamicTexture {
        SmoothTexture(String label, NativeImage img) {
            super(() -> label, img);
            this.sampler = com.mojang.blaze3d.systems.RenderSystem.getSamplerCache().getClampToEdge(com.mojang.blaze3d.textures.FilterMode.LINEAR);
        }
    }

    private static Identifier texture(String key, int w, int h, AlphaFn fn) {
        Identifier id = TEXTURES.get(key);
        if (id != null) {
            return id;
        }
        NativeImage img = new NativeImage(Math.max(1, w), Math.max(1, h), false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                // 4 x 4 supersampling
                float sum = 0.0F;
                for (int sy = 0; sy < 4; sy++) {
                    for (int sx = 0; sx < 4; sx++) {
                        sum += fn.at(x + (sx + 0.5F) / 4.0F, y + (sy + 0.5F) / 4.0F);
                    }
                }
                int al = Math.round(Math.max(0.0F, Math.min(1.0F, sum / 16.0F)) * 255.0F);
                img.setPixel(x, y, al << 24 | 0xFFFFFF);
            }
        }
        id = Identifier.fromNamespaceAndPath("zenclient", "ui_gen/" + key);
        boolean smooth = key.startsWith("ramp") || key.startsWith("radial") || key.startsWith("glowedge");
        DynamicTexture tex = smooth ? new SmoothTexture("zenclient " + key, img) : new DynamicTexture(() -> "zenclient " + key, img);
        Minecraft.getInstance().getTextureManager().register(id, tex);
        TEXTURES.put(key, id);
        return id;
    }

    /** Filled disc of radius r (texture 2r x 2r). */
    private static Identifier disc(int r) {
        return texture("disc_" + r, 2 * r, 2 * r, (x, y) -> {
            float dx = x - r;
            float dy = y - r;
            return dx * dx + dy * dy <= (float)r * r ? 1.0F : 0.0F;
        });
    }

    /** Ring of outer radius r and thickness t. */
    private static Identifier ring(int r, int t) {
        return texture("ring_" + r + "_" + t, 2 * r, 2 * r, (x, y) -> {
            float dx = x - r;
            float dy = y - r;
            float d2 = dx * dx + dy * dy;
            float in = Math.max(0, r - t);
            return d2 <= (float)r * r && d2 >= in * in ? 1.0F : 0.0F;
        });
    }

    private static float falloff(float d, int s) {
        if (d <= 0.0F) {
            return 0.0F;
        }
        float f = 1.0F - d / s;
        return f <= 0.0F ? 0.0F : f * f;
    }

    /** Glow around a disc of radius r, spreading s px (texture 2(r+s) square, zero inside the disc). */
    private static Identifier glowCorner(int r, int s) {
        int n = r + s;
        return texture("glow_" + r + "_" + s, 2 * n, 2 * n, (x, y) -> {
            float dx = x - n;
            float dy = y - n;
            return falloff((float)Math.sqrt(dx * dx + dy * dy) - r, s);
        });
    }

    /** Glow edge strips: kind 0 = left side (near the shape on the right), 1 = right, 2 = top, 3 = bottom. */
    private static Identifier glowEdge(int s, int kind) {
        boolean horizontal = kind < 2;
        return texture("glowedge_" + s + "_" + kind, horizontal ? s : 1, horizontal ? 1 : s, (x, y) -> {
            float p = horizontal ? x : y;
            float d = kind == 0 || kind == 2 ? s - p : p;
            return falloff(d, s);
        });
    }

    private static Identifier radialTex() {
        return texture("radial", 128, 128, (x, y) -> {
            float dx = (x - 64.0F) / 64.0F;
            float dy = (y - 64.0F) / 64.0F;
            float d = (float)Math.sqrt(dx * dx + dy * dy);
            if (d >= 1.0F) {
                return 0.0F;
            }
            float f = 1.0F - d;
            return f * f * (3.0F - 2.0F * f);
        });
    }

    private static final java.util.Set<String> FAILED_ICONS = new java.util.HashSet<>();

    /** Vector icon (see {@link Icons}) of the given design size, centred, tinted, optionally rotated (degrees). */
    public void icon(String name, float cx, float cy, float size, int color, float rotation) {
        color = this.c(color);
        if ((color >>> 24) == 0) {
            return;
        }
        int s = Math.max(4, Math.round(size * this.u));
        String key = "icon_" + name.toLowerCase() + "_" + s;
        Identifier id = TEXTURES.get(key);
        if (id == null) {
            if (FAILED_ICONS.contains(key)) {
                this.circle(cx, cy, size / 6.0F, color);
                return;
            }
            NativeImage img = Icons.render(name, s);
            if (img == null) {
                FAILED_ICONS.add(key);
                return;
            }
            id = Identifier.fromNamespaceAndPath("zenclient", "ui_gen/" + key);
            Minecraft.getInstance().getTextureManager().register(id, new SmoothTexture("zenclient " + key, img));
            TEXTURES.put(key, id);
        }
        float pcx = (cx + this.ox) * this.u;
        float pcy = (cy + this.oy) * this.u;
        if (Math.abs(rotation) < 0.01F) {
            this.blit(id, Math.round(pcx - s / 2.0F), Math.round(pcy - s / 2.0F), 0, 0, s, s, s, s, color);
        } else {
            this.g.pose().pushMatrix();
            this.g.pose().translate(pcx, pcy);
            this.g.pose().rotate((float)Math.toRadians(rotation));
            this.blit(id, -s / 2, -s / 2, 0, 0, s, s, s, s, color);
            this.g.pose().popMatrix();
        }
    }

    /** Soft elliptical glow filling the given box (strongest in the centre, gone at the edge). */
    public void radial(float x, float y, float w, float h, int color) {
        color = this.c(color);
        if ((color >>> 24) == 0) {
            return;
        }
        this.blitStretched(radialTex(), this.px(x, this.ox), this.px(y, this.oy), Math.round(w * this.u), Math.round(h * this.u), 128, 128, color);
    }

    private static Identifier ramp() {
        return texture("ramp", 256, 1, (x, y) -> x / 256.0F);
    }

    private static Identifier rampBack() {
        return texture("rampback", 256, 1, (x, y) -> 1.0F - x / 256.0F);
    }

    private void blit(Identifier id, int x, int y, int u, int v, int w, int h, int texW, int texH, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        this.g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, texW, texH, color);
    }

    private void blitStretched(Identifier id, int x, int y, int w, int h, int texW, int texH, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        this.g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0.0F, 0.0F, w, h, texW, texH, texW, texH, color);
    }

    // ------------------------------------------------------------------ shapes

    private int radiusPx(float r, int x1, int y1, int x2, int y2) {
        return Math.max(0, Math.min(Math.round(r * this.u), Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
    }

    /** Filled rounded rectangle. */
    public void rect(float x, float y, float w, float h, float r, int color) {
        color = this.c(color);
        if ((color >>> 24) == 0 || w <= 0.0F || h <= 0.0F) {
            return;
        }
        int x1 = this.px(x, this.ox);
        int y1 = this.px(y, this.oy);
        int x2 = this.px(x + w, this.ox);
        int y2 = this.px(y + h, this.oy);
        if (x2 <= x1 || y2 <= y1) {
            return;
        }
        int rp = this.radiusPx(r, x1, y1, x2, y2);
        if (rp <= 0) {
            this.g.fill(x1, y1, x2, y2, color);
            return;
        }
        Identifier d = disc(rp);
        int s = 2 * rp;
        this.blit(d, x1, y1, 0, 0, rp, rp, s, s, color);
        this.blit(d, x2 - rp, y1, rp, 0, rp, rp, s, s, color);
        this.blit(d, x1, y2 - rp, 0, rp, rp, rp, s, s, color);
        this.blit(d, x2 - rp, y2 - rp, rp, rp, rp, rp, s, s, color);
        if (x2 - rp > x1 + rp) {
            this.g.fill(x1 + rp, y1, x2 - rp, y1 + rp, color);
            this.g.fill(x1 + rp, y2 - rp, x2 - rp, y2, color);
        }
        if (y2 - rp > y1 + rp) {
            this.g.fill(x1, y1 + rp, x2, y2 - rp, color);
        }
    }

    /** Rounded outline, thickness in physical pixels. */
    public void stroke(float x, float y, float w, float h, float r, int color, int thick) {
        color = this.c(color);
        if ((color >>> 24) == 0 || w <= 0.0F || h <= 0.0F) {
            return;
        }
        int x1 = this.px(x, this.ox);
        int y1 = this.px(y, this.oy);
        int x2 = this.px(x + w, this.ox);
        int y2 = this.px(y + h, this.oy);
        if (x2 - x1 < 2 || y2 - y1 < 2) {
            return;
        }
        int t = Math.max(1, thick);
        int rp = this.radiusPx(r, x1, y1, x2, y2);
        if (rp < t) {
            this.g.fill(x1, y1, x2, y1 + t, color);
            this.g.fill(x1, y2 - t, x2, y2, color);
            this.g.fill(x1, y1 + t, x1 + t, y2 - t, color);
            this.g.fill(x2 - t, y1 + t, x2, y2 - t, color);
            return;
        }
        Identifier rg = ring(rp, t);
        int s = 2 * rp;
        this.blit(rg, x1, y1, 0, 0, rp, rp, s, s, color);
        this.blit(rg, x2 - rp, y1, rp, 0, rp, rp, s, s, color);
        this.blit(rg, x1, y2 - rp, 0, rp, rp, rp, s, s, color);
        this.blit(rg, x2 - rp, y2 - rp, rp, rp, rp, rp, s, s, color);
        if (x2 - rp > x1 + rp) {
            this.g.fill(x1 + rp, y1, x2 - rp, y1 + t, color);
            this.g.fill(x1 + rp, y2 - t, x2 - rp, y2, color);
        }
        if (y2 - rp > y1 + rp) {
            this.g.fill(x1, y1 + rp, x1 + t, y2 - rp, color);
            this.g.fill(x2 - t, y1 + rp, x2, y2 - rp, color);
        }
    }

    /** Fill plus a 1px border. */
    public void box(float x, float y, float w, float h, float r, int fill, int border) {
        this.rect(x, y, w, h, r, fill);
        this.stroke(x, y, w, h, r, border, 1);
    }

    /** Soft outer glow / shadow around a rounded rectangle (nothing is drawn inside it). */
    public void glow(float x, float y, float w, float h, float r, int color, float spread, float strength) {
        color = a(this.c(color), Math.min(1.0F, strength));
        if ((color >>> 24) == 0) {
            return;
        }
        int x1 = this.px(x, this.ox);
        int y1 = this.px(y, this.oy);
        int x2 = this.px(x + w, this.ox);
        int y2 = this.px(y + h, this.oy);
        if (x2 <= x1 || y2 <= y1) {
            return;
        }
        int s = Math.max(2, Math.min(64, Math.round(spread * this.u)));
        int rp = this.radiusPx(r, x1, y1, x2, y2);
        int n = rp + s;
        Identifier gc = glowCorner(rp, s);
        int ts = 2 * n;
        this.blit(gc, x1 - s, y1 - s, 0, 0, n, n, ts, ts, color);
        this.blit(gc, x2 - rp, y1 - s, n, 0, n, n, ts, ts, color);
        this.blit(gc, x1 - s, y2 - rp, 0, n, n, n, ts, ts, color);
        this.blit(gc, x2 - rp, y2 - rp, n, n, n, n, ts, ts, color);
        int ew = x2 - x1 - 2 * rp;
        int eh = y2 - y1 - 2 * rp;
        if (ew > 0) {
            this.blitStretched(glowEdge(s, 2), x1 + rp, y1 - s, ew, s, 1, s, color);
            this.blitStretched(glowEdge(s, 3), x1 + rp, y2, ew, s, 1, s, color);
        }
        if (eh > 0) {
            this.blitStretched(glowEdge(s, 0), x1 - s, y1 + rp, s, eh, s, 1, color);
            this.blitStretched(glowEdge(s, 1), x2, y1 + rp, s, eh, s, 1, color);
        }
    }

    public void circle(float cx, float cy, float radius, int color) {
        this.rect(cx - radius, cy - radius, radius * 2.0F, radius * 2.0F, radius, color);
    }

    public void circleStroke(float cx, float cy, float radius, int color, int thick) {
        this.stroke(cx - radius, cy - radius, radius * 2.0F, radius * 2.0F, radius, color, thick);
    }

    /** Big expanding ring for effects: dots along the circle (no texture per radius). */
    public void bigRing(float cx, float cy, float radius, int color, int size) {
        color = this.c(color);
        if ((color >>> 24) == 0 || radius < 1.0F) {
            return;
        }
        float r = radius * this.u;
        float pcx = (cx + this.ox) * this.u;
        float pcy = (cy + this.oy) * this.u;
        int n = Math.max(48, Math.min(420, (int)(r * 0.5F)));
        for (int i = 0; i < n; i++) {
            double ang = Math.PI * 2.0 * i / n;
            int px = Math.round(pcx + (float)Math.cos(ang) * r);
            int py = Math.round(pcy + (float)Math.sin(ang) * r);
            this.g.fill(px, py, px + size, py + size, color);
        }
    }

    /** Vertical gradient (top to bottom). */
    public void vgrad(float x, float y, float w, float h, int top, int bottom) {
        this.g.fillGradient(this.px(x, this.ox), this.px(y, this.oy), this.px(x + w, this.ox), this.px(y + h, this.oy), this.c(top), this.c(bottom));
    }

    /** Horizontal gradient: two stretched alpha ramps. */
    public void hgrad(float x, float y, float w, float h, int left, int right) {
        int x1 = this.px(x, this.ox);
        int x2 = this.px(x + w, this.ox);
        int y1 = this.px(y, this.oy);
        int y2 = this.px(y + h, this.oy);
        if (x2 <= x1 || y2 <= y1) {
            return;
        }
        int l = this.c(left);
        int r = this.c(right);
        if ((l >>> 24) > 0) {
            this.blitStretched(rampBack(), x1, y1, x2 - x1, y2 - y1, 256, 1, l);
        }
        if ((r >>> 24) > 0) {
            this.blitStretched(ramp(), x1, y1, x2 - x1, y2 - y1, 256, 1, r);
        }
    }

    /** Straight line of a given design width, any angle. */
    public void line(float x1, float y1, float x2, float y2, float width, int color) {
        color = this.c(color);
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float)Math.sqrt(dx * dx + dy * dy);
        if (len < 0.01F || (color >>> 24) == 0) {
            return;
        }
        this.g.pose().pushMatrix();
        this.g.pose().translate((x1 + this.ox) * this.u, (y1 + this.oy) * this.u);
        this.g.pose().rotate((float)Math.atan2(dy, dx));
        int l = Math.round(len * this.u);
        float hw = width * this.u / 2.0F;
        this.g.fill(0, Math.round(-hw), l, Math.max(Math.round(-hw) + 1, Math.round(hw)), color);
        this.g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ text

    public Component comp(F f, String s) {
        return Component.literal(s).withStyle(this.styles[this.remap[f.ordinal()].ordinal()][this.scaleIndex]);
    }

    /** Advance width in design px (text is drawn scaled by u, so the font's units are design px). */
    public float width(F f, String s) {
        return this.font.width(this.comp(f, s));
    }

    /** Draws text with its baseline at y (design px). */
    public void text(F f, String s, float x, float baseline, int color) {
        color = this.c(color);
        if ((color >>> 24) < 4 || s.isEmpty()) {
            return;
        }
        this.g.pose().pushMatrix();
        this.g.pose().translate(Math.round((x + this.ox) * this.u), Math.round((baseline + this.oy - 7.0F) * this.u));
        this.g.pose().scale(this.u, this.u);
        this.g.drawString(this.font, this.comp(f, s), 0, 0, color, false);
        this.g.pose().popMatrix();
    }

    public void textRight(F f, String s, float right, float baseline, int color) {
        this.text(f, s, right - this.width(f, s), baseline, color);
    }

    public void textCenter(F f, String s, float cx, float baseline, int color) {
        this.text(f, s, cx - this.width(f, s) / 2.0F, baseline, color);
    }

    /** Text with extra letter spacing (design px), for small uppercase labels. */
    public float spaced(F f, String s, float x, float baseline, int color, float spacing) {
        float cx = x;
        for (int i = 0; i < s.length(); i++) {
            String ch = String.valueOf(s.charAt(i));
            this.text(f, ch, cx, baseline, color);
            cx += this.width(f, ch) + spacing;
        }
        return cx - x;
    }

    public String fit(F f, String s, float max) {
        if (this.width(f, s) <= max) {
            return s;
        }
        int lo = 0;
        int hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (this.width(f, s.substring(0, mid) + "...") <= max) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return s.substring(0, lo) + "...";
    }

    // ------------------------------------------------------------------ clipping (design px)

    public void clip(float x, float y, float w, float h) {
        this.g.enableScissor(this.px(x, this.ox), this.px(y, this.oy), this.px(x + w, this.ox), this.px(y + h, this.oy));
    }

    public void unclip() {
        this.g.disableScissor();
    }
}

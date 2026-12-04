package fr.allan.zenclient.gui;

import com.mojang.blaze3d.platform.InputConstants.Type;
import fr.allan.zenclient.ZenClient;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.config.Profiles;
import fr.allan.zenclient.config.Safety;
import fr.allan.zenclient.fun.Achievements;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Friends;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.ZenSounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import org.lwjgl.glfw.GLFW;

/** The frame around the content: panel lights, sidebar / rail / tabs / orbit navigation, the Island pill and the signature styles' extras. */
abstract class StyledMenu extends MenuBase {
    protected StyledMenu(Component title) {
        super(title);
    }

    abstract void drawMain(long now, float fxT);


    void drawPanel(long now) {
        Theme t = ThemeManager.current();
        int acc = this.accent();
        float x = this.px0;
        float y = this.py0;
        if (style == UiStyle.AURORA) {
            // coloured aurora lights behind the glass
            float drift = (float)Math.sin(now / 3000.0) * 30.0F;
            this.ui.radial(x - 260.0F + drift, y - 200.0F, 820.0F, 600.0F, Ui.rgb(0x2B6FFF, 0.55F));
            this.ui.radial(x + PW - 560.0F - drift, y - 220.0F, 820.0F, 620.0F, Ui.rgb(0xB44DFF, 0.5F));
            this.ui.radial(x + PW * 0.25F + drift, y + PH - 300.0F, 980.0F, 620.0F, Ui.rgb(0x00D4B0, 0.38F));
        }
        // lights behind the glass of the smooth styles
        switch (style) {
            case VELVET -> {
                float d = (float)Math.sin(now / 6000.0) * 40.0F;
                this.ui.radial(x - 200.0F + d, y - 180.0F, 820.0F, 640.0F, Ui.rgb(0x7C5CFF, 0.55F));
                this.ui.radial(x + PW - 620.0F - d, y + PH - 460.0F, 880.0F, 700.0F, Ui.rgb(0xFF5CB4, 0.35F));
            }
            case HALO -> {
                double ang = now / 16000.0 * Math.PI * 2.0;
                float hx = x + PW / 2.0F;
                float hy = y + PH / 2.0F;
                for (int k = 0; k < 2; k++) {
                    double a2 = ang + k * Math.PI;
                    float bx = hx + (float)Math.cos(a2) * 560.0F;
                    float by = hy + (float)Math.sin(a2) * 380.0F;
                    this.ui.radial(bx - 460.0F, by - 460.0F, 920.0F, 920.0F, k == 0 ? Ui.a(acc, 0.5F) : Ui.rgb(0x8A5CFF, 0.45F));
                }
            }
            case SILK -> {
                float t1 = (float)Math.sin(now / 9000.0);
                float t2 = (float)Math.cos(now / 11000.0);
                this.ui.radial(x - 380.0F + t1 * 120.0F, y - 360.0F + t2 * 60.0F, 1000.0F, 860.0F, Ui.rgb(0xFF8FB3, 0.55F));
                this.ui.radial(x + PW - 560.0F - t2 * 140.0F, y - 140.0F - t1 * 50.0F, 960.0F, 820.0F, Ui.rgb(0xFFB38A, 0.45F));
                this.ui.radial(x + 200.0F + t1 * 60.0F, y + PH - 420.0F + t2 * 90.0F, 1040.0F, 820.0F, Ui.rgb(0x9D8CFF, 0.5F));
            }
            case FROST -> {
                float br = 0.55F + 0.3F * (float)Math.sin(now / 1100.0);
                this.ui.radial(x + PW / 2.0F - 480.0F, y - 300.0F, 960.0F, 560.0F, Ui.rgb(0xA0DCFF, 0.35F * br));
            }
            case OBSIDIAN -> {
                // a gold sheen that runs around the border
                float per = 2.0F * (PW + PH);
                for (int k = 0; k < 2; k++) {
                    float d = ((now % 9000L) / 9000.0F * per + k * per / 2.0F) % per;
                    float sx;
                    float sy;
                    if (d < PW) {
                        sx = x + d;
                        sy = y;
                    } else if (d < PW + PH) {
                        sx = x + PW;
                        sy = y + d - PW;
                    } else if (d < 2.0F * PW + PH) {
                        sx = x + PW - (d - PW - PH);
                        sy = y + PH;
                    } else {
                        sx = x;
                        sy = y + PH - (d - 2.0F * PW - PH);
                    }
                    this.ui.radial(sx - 90.0F, sy - 90.0F, 180.0F, 180.0F, k == 0 ? Ui.a(acc, 0.9F) : Ui.rgb(0xFFFFFF, 0.4F));
                }
            }
            case LUMEN -> this.ui.radial(x + PW / 2.0F - 700.0F, y + PH - 300.0F, 1400.0F, 700.0F, Ui.rgb(0x0F6B60, 0.6F));
            default -> {
            }
        }
        this.ui.glow(x, y, PW, PH, R_PANEL, 0xFF000000, 26.0F, style.light() ? 0.3F : 0.55F);
        float pulse = 0.85F + 0.15F * (float)Math.sin(now / 1100.0);
        if (!style.light() && style != UiStyle.MONO) {
            this.ui.glow(x, y, PW, PH, R_PANEL, acc, 18.0F, (style == UiStyle.TERMINAL ? 0.2F : 0.12F) * pulse);
        }
        this.ui.rect(x, y, PW, PH, R_PANEL, style == UiStyle.ZEN ? t.panel : PANELBG);
        // light from the top, behind the title
        // soft radial light from the top edge, like the mockup's radial-gradient(520px 300px at 38% 0%)
        this.ui.clip(x + 1.0F, y + 1.0F, PW - 2.0F, PH - 2.0F);
        switch (style) {
            case ZEN -> this.ui.radial(x + PW * 0.38F - 520.0F, y - 300.0F, 1040.0F, 600.0F, Ui.a(acc, 0.2F));
            case AURORA -> this.ui.rect(x + 24.0F, y + 1.0F, PW - 48.0F, 1.0F, 0.0F, 0x40FFFFFF);
            case TERMINAL -> {
                for (float ly = y + 2.0F; ly < y + PH; ly += 3.0F) {
                    this.ui.rect(x, ly, PW, 1.0F, 0.0F, Ui.a(acc, 0.025F));
                }
            }
            case DAYLIGHT -> this.ui.radial(x + PW * 0.3F - 500.0F, y - 320.0F, 1000.0F, 560.0F, Ui.a(acc, 0.06F));
            case EMBER -> {
                this.ui.radial(x + PW - 520.0F, y - 260.0F, 900.0F, 640.0F, Ui.rgb(0x8A2E3E, 0.55F));
                this.ui.radial(x - 360.0F, y + PH - 300.0F, 820.0F, 600.0F, Ui.rgb(0x7A4218, 0.5F));
            }
            case NEBULA -> {
                this.ui.radial(x + PW - 600.0F, y - 280.0F, 980.0F, 700.0F, Ui.rgb(0xFF4FB4, 0.22F));
                this.ui.radial(x - 380.0F, y + PH - 340.0F, 900.0F, 680.0F, Ui.rgb(0x4F6BFF, 0.28F));
                // twinkling stars
                long seed = 9137L;
                for (int i = 0; i < 46; i++) {
                    seed = seed * 6364136223846793005L + 1442695040888963407L;
                    float sx = x + 12.0F + (float)((seed >>> 33) % 1000L) / 1000.0F * (PW - 24.0F);
                    seed = seed * 6364136223846793005L + 1442695040888963407L;
                    float sy = y + 12.0F + (float)((seed >>> 33) % 1000L) / 1000.0F * (PH - 24.0F);
                    float tw = 0.25F + 0.25F * (float)Math.sin(now / 650.0 + i * 1.7);
                    float r = i % 5 == 0 ? 1.2F : 0.7F;
                    this.ui.circle(sx, sy, r, Ui.rgb(0xFFFFFF, tw));
                }
            }
            case SAKURA -> {
                this.ui.radial(x + PW * 0.55F - 500.0F, y - 320.0F, 1000.0F, 600.0F, Ui.rgb(0xFF9EC1, 0.22F));
                this.ui.radial(x - 300.0F, y + PH - 260.0F, 760.0F, 520.0F, Ui.rgb(0xFFD1E0, 0.35F));
            }
            case FOREST -> {
                this.ui.radial(x + PW * 0.35F - 500.0F, y - 320.0F, 1000.0F, 600.0F, Ui.rgb(0xC9A227, 0.12F));
                this.ui.radial(x + PW - 420.0F, y + PH - 300.0F, 820.0F, 600.0F, Ui.rgb(0x2E7D4F, 0.3F));
            }
            case OCEAN -> {
                float drift = (float)Math.sin(now / 2600.0) * 60.0F;
                this.ui.radial(x - 300.0F + drift, y + PH - 320.0F, 1000.0F, 640.0F, Ui.rgb(0x0EA5A5, 0.3F));
                this.ui.radial(x + PW - 500.0F - drift, y - 300.0F, 900.0F, 600.0F, Ui.rgb(0x1E6FD9, 0.25F));
            }
            case SYNTHWAVE -> {
                // sunset glow and a moving neon grid at the bottom
                float horizon = y + PH - 170.0F;
                this.ui.radial(x + PW / 2.0F - 420.0F, horizon - 300.0F, 840.0F, 600.0F, Ui.rgb(0xFF7A3D, 0.2F));
                this.ui.radial(x + PW / 2.0F - 600.0F, horizon - 200.0F, 1200.0F, 500.0F, Ui.rgb(0xFF4FD8, 0.16F));
                float phase = (now % 1200L) / 1200.0F;
                for (int k = 0; k < 9; k++) {
                    float gt = (k + phase) / 9.0F;
                    float ly = horizon + gt * gt * 170.0F;
                    this.ui.rect(x, ly, PW, 1.0F, 0.0F, Ui.rgb(0x00E5FF, 0.08F + 0.14F * gt));
                }
                float vp = x + PW / 2.0F;
                for (int i = -12; i <= 12; i++) {
                    this.ui.line(vp + i * 14.0F, horizon, vp + i * 95.0F, y + PH, 1.0F, Ui.rgb(0x00E5FF, 0.14F));
                }
            }
            case CRIMSON -> {
                this.ui.radial(x - 300.0F, y - 320.0F, 900.0F, 640.0F, Ui.rgb(0xFF2D3F, 0.2F));
                this.ui.radial(x + PW - 400.0F, y + PH - 280.0F, 800.0F, 560.0F, Ui.rgb(0x8A1020, 0.3F));
            }
            case FROST -> {
                // a shimmer that sweeps across the glass
                float p = (now % 7000L) / 7000.0F;
                if (p < 0.6F) {
                    float sx = x - 220.0F + (p / 0.6F) * (PW + 440.0F);
                    this.ui.hgrad(sx, y, 110.0F, PH, Ui.rgb(0xFFFFFF, 0.0F), Ui.rgb(0xFFFFFF, 0.07F));
                    this.ui.hgrad(sx + 110.0F, y, 110.0F, PH, Ui.rgb(0xFFFFFF, 0.07F), Ui.rgb(0xFFFFFF, 0.0F));
                }
                this.ui.rect(x + 28.0F, y + 1.0F, PW - 56.0F, 1.0F, 0.0F, 0x40FFFFFF);
            }
            case VELVET, HALO, SILK -> this.ui.rect(x + R_PANEL, y + 1.0F, PW - 2.0F * R_PANEL, 1.0F, 0.0F, 0x1FFFFFFF);
            case ORBIT -> {
                this.ui.radial(x - 240.0F, y - 120.0F, 760.0F, 700.0F, Ui.a(acc, 0.2F));
                this.ui.radial(x + PW - 520.0F, y + PH - 380.0F, 900.0F, 700.0F, Ui.rgb(0x1B2F6B, 0.45F));
            }
            case DECK -> {
                this.ui.radial(x + PW / 2.0F - 520.0F, y + PH - 420.0F, 1040.0F, 820.0F, Ui.rgb(0xB0306A, 0.34F));
                this.ui.radial(x - 300.0F, y - 320.0F, 800.0F, 600.0F, Ui.rgb(0x5A1F6E, 0.3F));
            }
            case PULSE -> {
                float beat = this.heartbeat(now);
                this.ui.radial(x - 320.0F, y - 380.0F, 1000.0F, 800.0F, Ui.rgb(0x0E6B58, 0.38F + 0.14F * beat));
            }
            case PRESETS -> {
                int target = this.lastPreset >= 0 ? PRESET_COLORS[this.lastPreset] : acc;
                this.bloom = this.bloom == 0 || !animations() ? target : Ui.mix(this.bloom, target, 1.0F - (float)Math.exp(-this.dt * 3.0F));
                this.ui.radial(x - 320.0F, y - 320.0F, 1000.0F, 900.0F, Ui.a(this.bloom, 0.24F));
                this.ui.radial(x + PW - 520.0F, y + PH - 380.0F, 900.0F, 700.0F, Ui.rgb(0x24184A, 0.5F));
            }
            case TILT -> {
                // dot grid, and a soft light that follows the mouse
                for (float gy = y + 14.0F; gy < y + PH; gy += 28.0F) {
                    for (float gx = x + 14.0F; gx < x + PW; gx += 28.0F) {
                        this.ui.rect(gx, gy, 1.3F, 1.3F, 0.0F, 0x16FFFFFF);
                    }
                }
                if (this.over(x, y, PW, PH)) {
                    this.ui.radial(this.mouseX - 280.0F, this.mouseY - 280.0F, 560.0F, 560.0F, Ui.a(acc, 0.1F));
                }
            }
            case PREVIEW -> this.ui.radial(x + PW * 0.6F - 520.0F, y - 260.0F, 1040.0F, 700.0F, Ui.rgb(0x1E3A6E, 0.5F));
            case ISLAND -> this.ui.radial(x + PW / 2.0F - 480.0F, y - 380.0F, 960.0F, 640.0F, Ui.a(acc, 0.22F));
            case FOCUS -> this.ui.radial(x + PW - 760.0F, y - 260.0F, 1100.0F, 940.0F, Ui.a(acc, 0.08F + 0.18F * this.focusGlow));
            case LIQUID -> {
                // light caught in the top of the glass, two slow caustics drifting inside, a darker lip at the bottom
                this.ui.vgrad(x, y, PW, 110.0F, Ui.rgb(0xFFFFFF, 0.16F), Ui.rgb(0xFFFFFF, 0.0F));
                float d1 = (float)Math.sin(now / 5200.0);
                float d2 = (float)Math.cos(now / 6900.0);
                this.ui.radial(x + PW * 0.25F + d1 * 140.0F - 360.0F, y + PH * 0.35F + d2 * 60.0F - 260.0F, 720.0F, 520.0F, Ui.rgb(0xBFEFFF, 0.07F));
                this.ui.radial(x + PW * 0.7F - d2 * 160.0F - 320.0F, y + PH * 0.65F + d1 * 70.0F - 240.0F, 640.0F, 480.0F, Ui.a(acc, 0.08F));
                this.ui.vgrad(x, y + PH - 60.0F, PW, 60.0F, Ui.rgb(0x000000, 0.0F), Ui.rgb(0x000000, 0.18F));
                this.ui.rect(x + R_PANEL, y + 1.0F, PW - 2.0F * R_PANEL, 1.0F, 0.0F, 0x80FFFFFF);
            }
            default -> {
            }
        }
        this.ui.unclip();
        this.ui.stroke(x, y, PW, PH, R_PANEL, PANELLINE, 1);
        if (style == UiStyle.LIQUID) {
            this.ui.stroke(x + 1.5F, y + 1.5F, PW - 3.0F, PH - 3.0F, R_PANEL - 1.5F, 0x1AFFFFFF, 1); // inner rim: the glass has a thickness
        }
    }

    // ------------------------------------------------------------------ sidebar

    /** Aurora Glass: a slim rail of icons instead of the sidebar (names show as tooltips). */
    void drawRail() {
        int acc = this.accent();
        float x = this.px0 + 12.0F;
        float y = this.py0 + 12.0F;
        float h = PH - 24.0F;
        this.ui.box(x, y, NAV_W, h, R_NAV, NAVBG, NAVLINE);
        float cx = x + NAV_W / 2.0F;
        this.ui.glow(cx - 20.0F, y + 18.0F, 40.0F, 40.0F, 13.0F, acc, 10.0F, 0.4F);
        this.ui.rect(cx - 20.0F, y + 18.0F, 40.0F, 40.0F, 13.0F, acc);
        this.ui.hgrad(cx - 20.0F, y + 18.0F, 40.0F, 40.0F, Ui.a(0xFFB44DFF, 0.0F), Ui.a(0xFFB44DFF, 0.0F));
        this.ui.icon("LOTUS", cx, y + 38.0F, 20.0F, 0xFFFFFFFF, 0.0F);
        Category[] cats = Category.values();
        View[] gen = {View.SETTINGS, View.THEME, View.CONFIGS, View.FRIENDS, View.KEYBINDS};
        String[] names = {"Settings", "Theme", "Configs", "Friends", "Keybinds"};
        int active = view == View.MODULES && this.query.isEmpty() ? tab.ordinal() : -1;
        for (int i = 0; i < gen.length; i++) {
            if (view == gen[i]) {
                active = cats.length + i;
            }
        }
        float top = y + 78.0F;
        float step = cats.length > 9 ? 33.0F : cats.length > 8 ? 35.0F : 38.0F;
        float target = active < 0 ? Float.NaN : top + active * step + (active >= cats.length ? 14.0F : 0.0F);
        if (!Float.isNaN(target)) {
            this.pillCat = Float.isNaN(this.pillCat) || !animations() ? target : this.pillCat + (target - this.pillCat) * (1.0F - (float)Math.exp(-this.dt * 13.0F));
        }
        float vis = this.approach("rail_vis", active >= 0, 10.0F);
        if (vis > 0.01F && !Float.isNaN(this.pillCat)) {
            this.ui.rect(cx - 22.0F, this.pillCat, 44.0F, 34.0F, 12.0F, Ui.rgb(0xFFFFFF, 0.16F * vis));
            this.ui.rect(cx - 16.0F, this.pillCat + 1.0F, 32.0F, 1.0F, 0.0F, Ui.rgb(0xFFFFFF, 0.3F * vis));
        }
        for (int i = 0; i < cats.length + gen.length; i++) {
            boolean isCat = i < cats.length;
            float iy = top + i * step + (isCat ? 0.0F : 14.0F);
            if (i == cats.length) {
                this.ui.rect(cx - 18.0F, iy - 10.0F, 36.0F, 1.0F, 0.0F, NAVLINE);
            }
            boolean hover = this.over(cx - 22.0F, iy, 44.0F, 34.0F);
            float hv = this.approach("rail_h" + i, hover && i != active, 14.0F);
            if (hv > 0.01F) {
                this.ui.rect(cx - 22.0F, iy, 44.0F, 34.0F, 12.0F, Ui.rgb(0xFFFFFF, 0.07F * hv));
            }
            float act = this.approach("rail_a" + i, i == active, 10.0F);
            String icon = isCat ? cats[i].name() : names[i - cats.length].toUpperCase(Locale.ROOT);
            this.drawIcon(icon, cx, iy + 17.0F, Ui.mix(Ui.mix(ICON, 0xFFFFFFFF, hv), 0xFFFFFFFF, act));
            if (isCat) {
                this.hit(Kind.NAV_CAT, cx - 22.0F, iy, 44.0F, 34.0F, cats[i], i, false);
            } else {
                this.hit(Kind.NAV_GEN, cx - 22.0F, iy, 44.0F, 34.0F, gen[i - cats.length], i - cats.length, false);
            }
            if (hover) {
                this.hoverTip = isCat ? Lang.t(cats[i].title) : Lang.t(names[i - cats.length]);
            }
        }
    }

    void drawNav(long now) {
        if (style.nav() == 1) {
            this.drawRail();
            return;
        }
        if (style.nav() == 4) {
            this.drawOrbit(now);
            return;
        }
        if (style.nav() >= 2) {
            return; // top tabs are drawn by drawMain
        }
        int acc = this.accent();
        float x = this.px0 + 12.0F;
        float y = this.py0 + 12.0F;
        float h = PH - 24.0F;
        this.ui.box(x, y, NAV_W, h, R_NAV, NAVBG, NAVLINE);
        // brand
        float bx = x + 18.0F;
        float by = y + 18.0F;
        this.ui.glow(bx, by + 2.0F, 18.0F, 18.0F, 9.0F, acc, 6.0F, 0.35F);
        this.drawLotus(bx + 9.0F, by + 11.0F, acc);
        this.ui.text(Ui.F.B15, "Zen", bx + 28.0F, by + 13.0F, TEXT);
        this.ui.text(Ui.F.I15, "Client", bx + 28.0F + this.ui.width(Ui.F.B15, "Zen "), by + 13.0F, acc);
        this.ui.spaced(Ui.F.S10, (Lang.t("Release") + " " + VERSION).toUpperCase(Locale.ROOT), bx + 28.0F, by + 26.0F, MUTED, 0.6F);

        float ly = y + 74.0F;
        this.ui.spaced(Ui.F.S10, Lang.t("Modules").toUpperCase(Locale.ROOT), x + 18.0F, ly, MUTED, 0.8F);
        float rowY = ly + 10.0F;
        Category[] cats = Category.values();
        int active = view == View.MODULES && this.query.isEmpty() ? tab.ordinal() : -1;
        this.pillCat = this.drawPill(x + 10.0F, rowY, cats.length, active, this.pillCat, "pill_cat");
        for (int i = 0; i < cats.length; i++) {
            Category c = cats[i];
            List<Module> mods = Modules.in(c);
            long on = mods.stream().filter(Module::isActive).count();
            this.navRow(x + 10.0F, rowY + i * 32.0F, "cat" + i, c.name(), Lang.t(c.title), on + "/" + mods.size(), on > 0, i == active);
            this.hit(Kind.NAV_CAT, x + 10.0F, rowY + i * 32.0F, NAV_W - 20.0F, 30.0F, c, i, false);
        }
        float divY = rowY + cats.length * 32.0F + 8.0F;
        this.ui.rect(x + 18.0F, divY, NAV_W - 36.0F, 1.0F, 0.0F, NAVLINE);
        this.navGeneral(x, divY + 22.0F);
    }

    /** The General section of the sidebar (Settings, Theme, Configs, Friends, Keybinds) with its label at gy. */
    void navGeneral(float x, float gy) {
        this.ui.spaced(Ui.F.S10, Lang.t("General").toUpperCase(Locale.ROOT), x + 18.0F, gy, MUTED, 0.8F);
        float grow = gy + 10.0F;
        View[] gen = {View.SETTINGS, View.THEME, View.CONFIGS, View.FRIENDS, View.KEYBINDS};
        String[] names = {"Settings", "Theme", "Configs", "Friends", "Keybinds"};
        int gActive = -1;
        for (int i = 0; i < gen.length; i++) {
            if (view == gen[i]) {
                gActive = i;
            }
        }
        this.pillGen = this.drawPill(x + 10.0F, grow, gen.length, gActive, this.pillGen, "pill_gen");
        for (int i = 0; i < gen.length; i++) {
            String badge = i == 3 ? String.valueOf(Friends.list().size()) : (i == 2 ? String.valueOf(this.profiles().size()) : "");
            this.navRow(x + 10.0F, grow + i * 32.0F, "gen" + i, names[i].toUpperCase(Locale.ROOT), Lang.t(names[i]), badge, false, i == gActive);
            this.hit(Kind.NAV_GEN, x + 10.0F, grow + i * 32.0F, NAV_W - 20.0F, 30.0F, gen[i], i, false);
        }
    }

    /** The highlight that slides between rows; returns its animated position. */
    float drawPill(float x, float top, int count, int active, float current, String key) {
        int acc = this.accent();
        float target = active < 0 ? (Float.isNaN(current) ? top : current) : top + active * 32.0F;
        float pos;
        if (Float.isNaN(current) || !animations()) {
            pos = target;
        } else {
            pos = current + (target - current) * (1.0F - (float)Math.exp(-this.dt * 13.0F));
        }
        float vis = this.approach(key + "_vis", active >= 0, 10.0F);
        if (vis > 0.01F) {
            float w = NAV_W - 20.0F;
            this.ui.glow(x, pos, w, 30.0F, 8.0F, acc, 8.0F, 0.12F * vis);
            this.ui.rect(x, pos, w, 30.0F, 8.0F, Ui.a(acc, 0.1F * vis));
            this.ui.hgrad(x + 6.0F, pos + 1.0F, w * 0.6F, 28.0F, Ui.a(acc, 0.1F * vis), Ui.a(acc, 0.0F));
            this.ui.stroke(x, pos, w, 30.0F, 8.0F, Ui.a(acc, 0.22F * vis), 1);
        }
        return pos;
    }

    void navRow(float x, float y, String key, String icon, String label, String count, boolean anyOn, boolean active) {
        int acc = this.accent();
        float w = NAV_W - 20.0F;
        boolean hover = this.over(x, y, w, 30.0F);
        float hv = this.approach(key + "_h", hover && !active, 14.0F);
        float act = this.approach(key + "_a", active, 10.0F);
        if (hv > 0.01F) {
            this.ui.rect(x, y, w, 30.0F, 8.0F, Ui.rgb(HOVER, 0.04F * hv));
        }
        this.drawIcon(icon, x + 17.0F, y + 15.0F, Ui.mix(ICON, acc, act));
        int tc = Ui.mix(Ui.mix(SOFT, BRIGHT, hv), BRIGHT, act);
        this.ui.text(Ui.F.M12, this.ui.fit(Ui.F.M12, label, w - 70.0F), x + 32.0F, y + 19.5F, tc);
        if (!count.isEmpty()) {
            this.ui.textRight(Ui.F.S10, count, x + w - 10.0F, y + 19.0F, anyOn ? Ui.mix(MUTED, acc, 0.85F) : MUTED);
        }
    }

    /** Halo / Lumen: categories in a top tab bar (sliding glass pill or glowing underline), the general pages as icons on the right. */
    void drawTabs(float x, float y, float w) {
        int acc = this.accent();
        boolean pills = style.nav() == 2;
        View[] gen = {View.SETTINGS, View.THEME, View.CONFIGS, View.FRIENDS, View.KEYBINDS};
        String[] names = {"Settings", "Theme", "Configs", "Friends", "Keybinds"};
        float genW = gen.length * 40.0F;
        float tw = w - genW - 12.0F;
        Category[] cats = Category.values();
        float cell = (tw - 10.0F) / cats.length;
        int active = view == View.MODULES && this.query.isEmpty() ? tab.ordinal() : -1;
        if (pills) {
            this.ui.box(x, y, tw, 42.0F, 18.0F, Ui.rgb(0xFFFFFF, 0.05F), Ui.rgb(0xFFFFFF, 0.07F));
        } else {
            this.ui.rect(x, y + 41.0F, tw, 1.0F, 0.0F, LINE);
        }
        float target = x + 5.0F + Math.max(0, active) * cell;
        this.pillCat = Float.isNaN(this.pillCat) || !animations() ? target : this.pillCat + (target - this.pillCat) * (1.0F - (float)Math.exp(-this.dt * 12.0F));
        float vis = this.approach("tabs_vis", active >= 0, 10.0F);
        if (vis > 0.01F) {
            if (pills) {
                this.ui.glow(this.pillCat, y + 5.0F, cell, 32.0F, 13.0F, acc, 10.0F, 0.18F * vis);
                this.ui.rect(this.pillCat, y + 5.0F, cell, 32.0F, 13.0F, Ui.rgb(0xFFFFFF, 0.13F * vis));
                this.ui.rect(this.pillCat + 8.0F, y + 6.0F, cell - 16.0F, 1.0F, 0.0F, Ui.rgb(0xFFFFFF, 0.25F * vis));
                this.ui.stroke(this.pillCat, y + 5.0F, cell, 32.0F, 13.0F, Ui.rgb(0xFFFFFF, 0.18F * vis), 1);
            } else {
                this.ui.glow(this.pillCat + 10.0F, y + 39.0F, cell - 20.0F, 2.0F, 1.0F, acc, 8.0F, 0.6F * vis);
                this.ui.rect(this.pillCat + 10.0F, y + 39.0F, cell - 20.0F, 2.0F, 1.0F, Ui.a(acc, vis));
            }
        }
        for (int i = 0; i < cats.length; i++) {
            float cx = x + 5.0F + i * cell;
            boolean hover = this.over(cx, y, cell, 42.0F);
            float hv = this.approach("tab_h" + i, hover && i != active, 14.0F);
            float act = this.approach("tab_a" + i, i == active, 10.0F);
            int c = Ui.mix(Ui.mix(DIM, TEXT, hv), BRIGHT, act);
            String name = this.ui.fit(Ui.F.M12, Lang.t(cats[i].title), cell - 8.0F);
            this.ui.textCenter(Ui.F.M12, name, cx + cell / 2.0F, y + 25.5F, c);
            this.hit(Kind.NAV_CAT, cx, y, cell, 42.0F, cats[i], i, false);
        }
        for (int i = 0; i < gen.length; i++) {
            float gx = x + tw + 12.0F + i * 40.0F;
            boolean on = view == gen[i];
            boolean hover = this.over(gx, y + 3.0F, 36.0F, 36.0F);
            float a = this.approach("tabg" + i, on, 10.0F);
            float hv = this.approach("tabgh" + i, hover, 14.0F);
            this.ui.rect(gx, y + 3.0F, 36.0F, 36.0F, 12.0F, Ui.mix(Ui.rgb(0xFFFFFF, 0.04F + 0.05F * hv), Ui.a(acc, 0.2F), a));
            this.drawIcon(names[i].toUpperCase(Locale.ROOT), gx + 18.0F, y + 21.0F, Ui.mix(Ui.mix(ICON, 0xFFFFFFFF, hv), acc, a));
            this.hit(Kind.NAV_GEN, gx, y + 3.0F, 36.0F, 36.0F, gen[i], i, false);
            if (hover) {
                this.hoverTip = Lang.t(names[i]);
            }
        }
    }

    void drawAllOffFx(float ft) {
        int acc = this.accent();
        boolean restore = this.fxRestore;
        float x = this.px0;
        float y = this.py0;
        this.ui.clip(x, y, PW, PH);
        float tint = ft < 0.18F ? ft / 0.18F : Math.max(0.0F, 1.0F - (ft - 0.18F));
        if (restore) {
            this.ui.vgrad(x, y, PW, PH, Ui.a(acc, 0.16F * tint), Ui.a(acc, 0.03F * tint));
        } else {
            this.ui.vgrad(x, y, PW, PH, Ui.rgb(0xFF5A46, 0.26F * tint), Ui.rgb(0x3A0610, 0.3F * tint));
            float scan = Math.max(0.0F, 1.0F - ft / 0.9F);
            float off = (ft * 48.0F) % 4.0F;
            for (float ly = y + off; ly < y + PH; ly += 4.0F) {
                this.ui.rect(x, ly, PW, 1.0F, 0.0F, Ui.rgb(0xFFFFFF, 0.06F * scan));
            }
        }
        float maxR = (float)Math.hypot(PW, PH);
        int ring = restore ? acc : CORAL;
        for (int k = 0; k < 2; k++) {
            float rt = (ft - k * 0.14F) / 1.1F;
            if (rt > 0.0F && rt < 1.0F) {
                float e = 1.0F - (float)Math.pow(2.0, -9.0 * rt);
                float r = maxR * (k == 0 ? 1.0F : 0.66F) * e;
                float a = (1.0F - rt) * (k == 0 ? 0.95F : 0.6F);
                this.ui.bigRing(this.fxX, this.fxY, r, Ui.a(ring, a), Math.max(2, Math.round(3.0F * this.ui.u)));
                this.ui.bigRing(this.fxX, this.fxY, Math.max(1.0F, r - 6.0F), Ui.a(ring, a * 0.3F), Math.max(2, Math.round(4.0F * this.ui.u)));
            }
        }
        if (restore && ft < 1.0F) {
            float sp = smooth(ft);
            float band = PW * 0.45F;
            float bx = x - band + (PW + band * 2.0F) * sp - band / 2.0F;
            float a = ft < 0.15F ? ft / 0.15F : 1.0F - sp;
            this.ui.hgrad(bx, y, band / 2.0F, PH, Ui.a(acc, 0.0F), Ui.a(acc, 0.32F * a));
            this.ui.hgrad(bx + band / 2.0F, y, band / 2.0F, PH, Ui.a(acc, 0.32F * a), Ui.a(acc, 0.0F));
        }
        float tt = ft / 1.4F;
        if (tt < 1.0F) {
            float alpha = tt < 0.25F ? tt / 0.25F : (tt > 0.75F ? (1.0F - tt) / 0.25F : 1.0F);
            float spacing = tt < 0.25F ? 30.0F - 20.0F * (tt / 0.25F) : 10.0F - 4.0F * ((tt - 0.25F) / 0.75F);
            String word = Lang.t(restore ? "RESTORED" : "ALL OFF");
            float total = 0.0F;
            for (int i = 0; i < word.length(); i++) {
                total += this.ui.width(Ui.F.B54, String.valueOf(word.charAt(i))) + (i < word.length() - 1 ? spacing : 0.0F);
            }
            float wx = x + (PW - total) / 2.0F;
            float base = y + PH / 2.0F + 18.0F;
            int glow = restore ? acc : 0xFFFF5A46;
            this.ui.glow(wx - 30.0F, base - 54.0F, total + 60.0F, 70.0F, 35.0F, glow, 24.0F, 0.35F * alpha);
            float sa = this.ui.alpha;
            this.ui.alpha = sa * alpha;
            float cx = wx;
            for (int i = 0; i < word.length(); i++) {
                String ch = String.valueOf(word.charAt(i));
                this.ui.text(Ui.F.B54, ch, cx + 1.5F, base + 1.5F, Ui.a(glow, 0.5F));
                this.ui.text(Ui.F.B54, ch, cx, base, restore ? 0xFFFFFFFF : 0xFFFFD9D2);
                cx += this.ui.width(Ui.F.B54, ch) + spacing;
            }
            this.ui.alpha = sa;
        }
        this.ui.unclip();
    }

    // ================================================================== signature styles

    float orbitRot = Float.NaN;
    String lastToggle = "";
    long lastToggleAt;
    int lastPreset = -1;
    int bloom;
    float focusGlow;
    static String focusName;
    long focusSince;
    int focusDir = 1;
    float focusScroll;
    float focusScrollTarget;
    float focusScrollMax;
    float focusPill = Float.NaN;
    float[] focusList;

    record Pending(Module m, boolean on, long at) {
    }

    final List<Pending> pending = new ArrayList<>();
    final Map<Module, Long> flashAt = new HashMap<>();

    static final String[] PRESET_NAMES = {"PvP", "Mining", "Base hunt", "AFK farm"};
    static final String[] PRESET_DESC = {"Totem, crystals, anchors, armour and safe holes", "Find ores, keep your tools and food topped up",
        "Base finds, sus chunks, stashes; a clean screen", "Sell your farm loot, eat and stay alive"};
    static final String[] PRESET_ICONS = {"COMBAT", "BUILD", "RENDER", "UTILITY"};
    static final int[] PRESET_COLORS = {0xFFFF6B8B, 0xFFFFB03D, 0xFF3DF5C8, 0xFF7CC8FF};
    static final String[][] PRESET_MODS = {
        {"Player ESP", "Hole ESP", "Auto Totem", "Crystal Aura", "Anchor Aura", "Auto Armor", "Auto Eat", "Combat HUD"},
        {"Block Search", "Auto Tool", "Auto Eat", "Waypoints", "Light Overlay", "Cave Finder"},
        {"Base Finder", "Sus Chunks", "Stash Finder", "Storage ESP", "Player ESP", "Logout Spots", "Waypoints", "Radar"},
        {"Auto Sell", "Auto Eat", "Auto Totem", "Auto Respawn", "AFK Warning"}
    };
    static Map<String, Module> byNameCache;

    static Module byName(String name) {
        if (byNameCache == null || byNameCache.size() != Modules.ALL.size()) {
            Map<String, Module> map = new HashMap<>();
            for (Module m : Modules.ALL) {
                map.put(m.name, m);
            }
            byNameCache = map;
        }
        return byNameCache.get(name);
    }

    /** Pulse: a double heartbeat, 0..1. */
    float heartbeat(long now) {
        float p = (now % 1100L) / 1100.0F;
        float a = (p - 0.08F) / 0.045F;
        float b = (p - 0.25F) / 0.045F;
        return Math.max((float)Math.exp(-a * a), 0.6F * (float)Math.exp(-b * b));
    }

    // ------------------------------------------------------------------ Orbit: categories on a ring

    void drawOrbit(long now) {
        int acc = this.accent();
        float x = this.px0 + 12.0F;
        float y = this.py0 + 12.0F;
        float h = PH - 24.0F;
        this.ui.box(x, y, NAV_W, h, R_NAV, NAVBG, NAVLINE);
        float bx = x + 18.0F;
        float by = y + 18.0F;
        this.ui.glow(bx, by + 2.0F, 18.0F, 18.0F, 9.0F, acc, 6.0F, 0.35F);
        this.drawLotus(bx + 9.0F, by + 11.0F, acc);
        this.ui.text(Ui.F.B15, "Zen", bx + 28.0F, by + 13.0F, TEXT);
        this.ui.text(Ui.F.I15, "Client", bx + 28.0F + this.ui.width(Ui.F.B15, "Zen "), by + 13.0F, acc);
        this.ui.spaced(Ui.F.S10, (Lang.t("Release") + " " + VERSION).toUpperCase(Locale.ROOT), bx + 28.0F, by + 26.0F, MUTED, 0.6F);

        Category[] cats = Category.values();
        int n = cats.length;
        float step = 360.0F / n;
        int active = view == View.MODULES && this.query.isEmpty() ? tab.ordinal() : -1;
        float target = active >= 0 ? -active * step : (Float.isNaN(this.orbitRot) ? 0.0F : this.orbitRot);
        if (!Float.isNaN(this.orbitRot)) {
            while (target - this.orbitRot > 180.0F) {
                target -= 360.0F;
            }
            while (target - this.orbitRot < -180.0F) {
                target += 360.0F;
            }
        }
        this.orbitRot = Float.isNaN(this.orbitRot) || !animations() ? target : this.orbitRot + (target - this.orbitRot) * (1.0F - (float)Math.exp(-this.dt * 6.5F));
        float ocx = x + NAV_W / 2.0F;
        float ocy = y + 172.0F;
        float rad = 68.0F;
        int th = Math.max(1, Math.round(this.ui.u));
        this.ui.bigRing(ocx, ocy, rad, Ui.a(acc, 0.28F), th);
        this.ui.bigRing(ocx, ocy, rad + 16.0F, Ui.a(acc, 0.1F), th);
        // the breathing core shows the current category
        float br = 0.5F + 0.5F * (float)Math.sin(now / 700.0);
        this.ui.radial(ocx - 64.0F, ocy - 64.0F, 128.0F, 128.0F, Ui.a(acc, 0.22F + 0.14F * br));
        this.ui.glow(ocx - 31.0F, ocy - 31.0F, 62.0F, 62.0F, 31.0F, acc, 12.0F, 0.18F + 0.2F * br);
        this.ui.circle(ocx, ocy, 31.0F, Ui.mix(KEYBG, acc, 0.16F));
        this.ui.circleStroke(ocx, ocy, 31.0F, Ui.a(acc, 0.5F), th);
        if (active >= 0) {
            List<Module> mods = Modules.in(cats[active]);
            long on = mods.stream().filter(Module::isActive).count();
            this.ui.textCenter(Ui.F.S11, this.ui.fit(Ui.F.S11, Lang.t(cats[active].title), 56.0F), ocx, ocy + 1.0F, TEXT);
            this.ui.textCenter(Ui.F.S10, on + "/" + mods.size(), ocx, ocy + 14.0F, acc);
        } else {
            this.drawLotus(ocx, ocy, acc);
        }
        for (int i = 0; i < n; i++) {
            double ang = Math.toRadians(i * step + this.orbitRot - 90.0F);
            float nx = ocx + (float)Math.cos(ang) * rad;
            float ny = ocy + (float)Math.sin(ang) * rad;
            boolean hover = this.over(nx - 16.0F, ny - 16.0F, 32.0F, 32.0F);
            float a = this.approach("orb_a" + i, i == active, 9.0F);
            float hv = this.approach("orb_h" + i, hover && i != active, 14.0F);
            float r = 14.0F + 3.0F * a + 1.5F * hv;
            if (a > 0.01F) {
                this.ui.glow(nx - r, ny - r, 2.0F * r, 2.0F * r, r, acc, 10.0F, 0.55F * a);
            }
            this.ui.circle(nx, ny, r, Ui.mix(Ui.mix(KEYBG, KEYBG_H, hv), acc, a));
            this.ui.circleStroke(nx, ny, r, Ui.mix(NAVLINE, acc, Math.max(a, 0.6F * hv)), th);
            this.drawIcon(cats[i].name(), nx, ny, Ui.mix(Ui.mix(ICON, BRIGHT, hv), ONACC, a));
            this.hit(Kind.NAV_CAT, nx - 17.0F, ny - 17.0F, 34.0F, 34.0F, cats[i], i, false);
            if (hover) {
                List<Module> mods = Modules.in(cats[i]);
                this.hoverTip = Lang.t(cats[i].title) + " · " + mods.stream().filter(Module::isActive).count() + "/" + mods.size();
            }
        }
        float divY = y + 282.0F;
        this.ui.rect(x + 18.0F, divY, NAV_W - 36.0F, 1.0F, 0.0F, NAVLINE);
        this.navGeneral(x, divY + 22.0F);
    }

    // ------------------------------------------------------------------ Island: the menu lives in a pill

    void drawIslandMorph(long now, float p, float fxT) {
        int acc = this.accent();
        float pw = outBack(Math.min(1.0F, p * 1.2F));
        float ph = outBack(p);
        float w = 240.0F + (PW - 240.0F) * pw;
        float h = 34.0F + (PH - 34.0F) * ph;
        float x = this.px0 + (PW - w) / 2.0F;
        float y = this.py0 + 14.0F * (1.0F - Math.min(1.0F, ph));
        float r = Math.min(h / 2.0F, 17.0F + (R_PANEL - 17.0F) * Math.min(1.0F, ph));
        this.ui.glow(x, y, w, h, r, 0xFF000000, 26.0F, 0.55F * Math.min(1.0F, ph + 0.3F));
        this.ui.glow(x, y, w, h, r, acc, 16.0F, 0.2F);
        this.ui.rect(x, y, w, h, r, PANELBG);
        this.ui.stroke(x, y, w, h, r, PANELLINE, 1);
        float sa = this.ui.alpha;
        float pa = 1.0F - smooth(p / 0.28F);
        if (pa > 0.01F) {
            this.ui.alpha = sa * pa;
            float tw = this.ui.width(Ui.F.S11, "ZenClient");
            this.ui.circle(x + w / 2.0F - tw / 2.0F - 10.0F, y + 17.0F, 6.0F, acc);
            this.ui.text(Ui.F.S11, "ZenClient", x + w / 2.0F - tw / 2.0F + 4.0F, y + 21.0F, TEXT);
        }
        float ca = smooth((p - 0.42F) / 0.58F);
        if (ca > 0.01F) {
            this.ui.clip(x, y, w, h);
            this.ui.alpha = sa * ca;
            this.drawNav(now);
            this.drawMain(now, fxT);
            this.ui.unclip();
        }
        this.ui.alpha = sa;
    }

    /** The pill at the top of the Island menu: how many modules are on, or what you just switched. */
    void drawIsland(long now) {
        int acc = this.accent();
        boolean recent = !this.lastToggle.isEmpty() && now - this.lastToggleAt < 2200L;
        String s = recent ? this.lastToggle : Lang.f("%d modules on", Modules.ALL.stream().filter(Module::isActive).count());
        float brand = this.ui.width(Ui.F.S11, "ZenClient");
        float w = this.approach("isl_w", brand + this.ui.width(Ui.F.M12, s) + 58.0F, 9.0F);
        float h = 34.0F;
        float cx = this.px0 + PW / 2.0F;
        float x = cx - w / 2.0F;
        float y = this.py0 + 14.0F;
        float bump = recent ? 1.0F - (now - this.lastToggleAt) / 2200.0F : 0.0F;
        this.ui.glow(x, y, w, h, 17.0F, acc, 12.0F, 0.15F + 0.4F * bump * bump);
        this.ui.box(x, y, w, h, 17.0F, 0xF2080A12, Ui.rgb(0xFFFFFF, 0.1F + 0.15F * bump));
        this.ui.clip(x, y, w, h);
        float b = 0.6F + 0.4F * (float)Math.sin(now / 480.0);
        this.ui.glow(x + 12.0F, y + 11.0F, 12.0F, 12.0F, 6.0F, acc, 6.0F, 0.55F * b);
        this.ui.circle(x + 18.0F, y + 17.0F, 6.0F, acc);
        this.ui.text(Ui.F.S11, "ZenClient", x + 32.0F, y + 21.0F, TEXT);
        this.ui.text(Ui.F.M12, s, x + 40.0F + brand, y + 21.5F, recent ? acc : DIM);
        this.ui.unclip();
    }

    // ------------------------------------------------------------------ Pulse: a live heartbeat on every module that runs

    void pulseWave(Module m, float x, float y, float w, float h, float k) {
        int acc = this.accent();
        int seed = m.name.hashCode() * 0x9E3779B1;
        float speed = 60.0F + (seed >>> 3 & 3) * 16.0F;
        float period = 120.0F;
        float off = (System.currentTimeMillis() % 1000000L) / 1000.0F * speed % period;
        float base = y + h * 0.58F;
        this.ui.clip(x + 1.0F, y + 1.0F, w - 2.0F, h - 2.0F);
        for (float sx = x - off; sx < x + w; sx += period) {
            for (int j = 0; j < 8; j++) {
                float bx = sx + j * 15.0F;
                if (bx > x + w || bx + 15.0F < x) {
                    continue;
                }
                float fade = Math.max(0.0F, Math.min(1.0F, Math.min(bx + 7.5F - x, x + w - bx - 7.5F) / 60.0F));
                int c = Ui.a(acc, 0.55F * k * fade);
                int v = seed >>> j * 4 & 15;
                float amp = v < 7 ? 0.0F : (v - 6) * 2.0F;
                if (amp == 0.0F) {
                    this.ui.line(bx, base, bx + 15.0F, base, 1.3F, c);
                    continue;
                }
                this.ui.line(bx, base, bx + 5.0F, base, 1.3F, c);
                this.ui.line(bx + 5.0F, base, bx + 8.0F, base - amp, 1.3F, c);
                this.ui.line(bx + 8.0F, base - amp, bx + 11.0F, base + amp * 0.5F, 1.3F, c);
                this.ui.line(bx + 11.0F, base + amp * 0.5F, bx + 15.0F, base, 1.3F, c);
            }
        }
        this.ui.unclip();
    }

    // ------------------------------------------------------------------ Presets: one-click loadouts that switch in a wave

    void drawPresets(float x, float y, float w) {
        int n = PRESET_NAMES.length;
        float cw = (w - 10.0F * (n - 1)) / n;
        for (int i = 0; i < n; i++) {
            float bx = x + i * (cw + 10.0F);
            int total = 0;
            int onN = 0;
            for (String name : PRESET_MODS[i]) {
                Module m = byName(name);
                if (m != null) {
                    total++;
                    if (m.isActive()) {
                        onN++;
                    }
                }
            }
            int pc = PRESET_COLORS[i];
            float a = this.approach("pre_a" + i, total > 0 && onN == total, 8.0F);
            boolean hover = this.over(bx, y, cw, 50.0F);
            float hv = this.approach("pre_h" + i, hover, 14.0F);
            if (a > 0.01F) {
                this.ui.glow(bx, y, cw, 50.0F, 14.0F, pc, 12.0F, 0.3F * a);
            }
            this.ui.box(bx, y - hv, cw, 50.0F, 14.0F, Ui.mix(FIELD, Ui.a(pc, 0.18F), Math.max(a, 0.35F * hv)),
                Ui.mix(FIELD_LINE, Ui.a(pc, 0.75F), Math.max(a, 0.5F * hv)));
            this.ui.rect(bx + 10.0F, y + 10.0F - hv, 30.0F, 30.0F, 10.0F, Ui.mix(Ui.a(pc, 0.16F), pc, a));
            this.drawIcon(PRESET_ICONS[i], bx + 25.0F, y + 25.0F - hv, Ui.mix(pc, 0xFF0B0814, a));
            this.ui.text(Ui.F.S14, this.ui.fit(Ui.F.S14, Lang.t(PRESET_NAMES[i]), cw - 60.0F), bx + 50.0F, y + 23.0F - hv, TEXT);
            this.ui.text(Ui.F.R11, onN + "/" + total + " " + Lang.t("on"), bx + 50.0F, y + 39.0F - hv, Ui.mix(DIM, pc, Math.max(a, 0.4F)));
            this.hit(Kind.PRESET, bx, y, cw, 50.0F, null, i, false);
            if (hover) {
                this.hoverTip = Lang.t(PRESET_DESC[i]);
            }
        }
    }

    void loadPreset(int i) {
        this.flushPending();
        if (i == 2) {
            // Base hunt: the full "Base Hunt" config (ranges, labels, tracers, HUD), not just switches
            fr.allan.zenclient.config.Profiles.names(); // writes the built-in configs if missing
            if (fr.allan.zenclient.config.Profiles.load("Base Hunt")) {
                fr.allan.zenclient.config.Config.save();
                this.lastPreset = i;
                this.toast(Lang.t(PRESET_NAMES[i]) + ": " + Lang.t("Base Hunt config loaded"));
                sound(ZenSounds.CLICK);
                return;
            }
        }
        long now = System.currentTimeMillis();
        List<Module> want = new ArrayList<>();
        List<Module> order = new ArrayList<>();
        for (String name : PRESET_MODS[i]) {
            Module m = byName(name);
            if (m != null) {
                want.add(m);
                if (!m.isActive() && !order.contains(m)) {
                    order.add(m);
                }
            }
        }
        for (String[] p : PRESET_MODS) {
            for (String name : p) {
                Module m = byName(name);
                if (m != null && !want.contains(m) && m.isActive() && !order.contains(m)) {
                    order.add(m);
                }
            }
        }
        for (int k = 0; k < order.size(); k++) {
            this.pending.add(new Pending(order.get(k), want.contains(order.get(k)), now + 90L + k * 85L));
        }
        this.lastPreset = i;
        this.toast(Lang.t(PRESET_NAMES[i]) + ": " + (order.isEmpty() ? Lang.t("already loaded") : Lang.f("%d modules switched", order.size())));
        sound(ZenSounds.CLICK);
    }

    void runPending(long now) {
        if (this.pending.isEmpty()) {
            return;
        }
        boolean sounds = settingOn("Toggle sounds");
        java.util.Iterator<Pending> it = this.pending.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (p.at() <= now) {
                if (p.m().isActive() != p.on()) {
                    p.m().setActive(p.on());
                }
                this.flashAt.put(p.m(), now);
                if (sounds) {
                    ZenSounds.play(p.on() ? ZenSounds.TOGGLE_ON : ZenSounds.TOGGLE_OFF, 0.22F);
                }
                it.remove();
            }
        }
        if (this.pending.isEmpty()) {
            Config.save();
        }
    }

    void flushPending() {
        if (this.pending.isEmpty()) {
            return;
        }
        for (Pending p : this.pending) {
            if (p.m().isActive() != p.on()) {
                p.m().setActive(p.on());
            }
        }
        this.pending.clear();
        Config.save();
    }

    // ------------------------------------------------------------------ Live Preview: a little scene that shows what the ESPs draw

    void drawPreview(float x, float y, float w, float h) {
        long now = System.currentTimeMillis();
        int acc = this.accent();
        String[] names = {"Storage ESP", "Player ESP", "Tracers", "Hole ESP", "Trajectories"};
        int[] cols = {0xFFFFB03D, 0xFFFF5C7A, acc, 0xFF3DF5C8, 0xFFFFFFFF};
        Module[] ms = new Module[names.length];
        float[] on = new float[names.length];
        for (int i = 0; i < names.length; i++) {
            ms[i] = byName(names[i]);
            on[i] = this.approach("pv_" + i, ms[i] != null && ms[i].isActive(), 8.0F);
        }
        this.ui.glow(x, y, w, h, R_CARD, 0xFF000000, 14.0F, 0.4F);
        this.ui.box(x, y, w, h, R_CARD, BASE, LINE);
        float sx = x + 5.0F;
        float sy = y + 5.0F;
        float sw = w - 10.0F;
        float sh = h - 10.0F;
        this.ui.clip(sx, sy, sw, sh);
        float hz = sy + sh * 0.5F;
        this.ui.vgrad(sx, sy, sw, hz - sy, 0xFF2A3F6E, 0xFF8FB4D8);
        this.ui.vgrad(sx, hz, sw, sy + sh - hz, 0xFF3F6A33, 0xFF1D3318);
        this.ui.rect(sx, hz - 8.0F, sw, 8.0F, 0.0F, Ui.rgb(0x2C4A3A, 0.55F));
        // a stone wall with chests behind it
        float wx = sx + sw * 0.36F;
        float ww = sw * 0.28F;
        float wy = sy + sh * 0.22F;
        float wh = sh * 0.52F;
        this.ui.rect(wx, wy, ww, wh, 0.0F, 0xFF6D6D72);
        for (int r = 0; r < 4; r++) {
            float ry = wy + r * wh / 4.0F;
            if (r > 0) {
                this.ui.rect(wx, ry, ww, 1.0F, 0.0F, 0xFF58585D);
            }
            for (float bxl = wx + (r % 2 == 0 ? ww / 4.0F : ww / 8.0F); bxl < wx + ww - 1.0F; bxl += ww / 4.0F) {
                this.ui.rect(bxl, ry, 1.0F, wh / 4.0F, 0.0F, 0xFF58585D);
            }
        }
        float cy = wy + wh * 0.5F;
        float[] cxs = {wx + ww * 0.08F, wx + ww * 0.4F, wx + ww * 0.72F};
        int[] cc = {0xFFFFB03D, 0xFFFFB03D, 0xFFD36BFF};
        if (on[0] > 0.01F) {
            for (int k = 0; k < 3; k++) {
                this.ui.box(cxs[k], cy, ww * 0.2F, wh * 0.38F, 2.0F, Ui.a(cc[k], 0.22F * on[0]), Ui.a(cc[k], on[0]));
            }
            this.ui.textCenter(Ui.F.S10, "2 chests · 1 shulker", wx + ww / 2.0F, wy - 6.0F, Ui.rgb(0xFFD38A, on[0]));
        }
        // holes in the ground
        float h1x = sx + sw * 0.1F;
        float h1y = sy + sh * 0.78F;
        float h1w = sw * 0.09F;
        float h1h = sh * 0.1F;
        float h2x = sx + sw * 0.66F;
        float h2y = sy + sh * 0.85F;
        float h2w = sw * 0.08F;
        float h2h = sh * 0.09F;
        this.ui.rect(h1x, h1y, h1w, h1h, 0.0F, 0xFF141414);
        this.ui.rect(h2x, h2y, h2w, h2h, 0.0F, 0xFF141414);
        if (on[3] > 0.01F) {
            this.ui.box(h1x, h1y, h1w, h1h, 1.0F, Ui.rgb(0x3DF5C8, 0.25F * on[3]), Ui.rgb(0x3DF5C8, on[3]));
            this.ui.box(h2x, h2y, h2w, h2h, 1.0F, Ui.rgb(0xFFD36B, 0.22F * on[3]), Ui.rgb(0xFFD36B, on[3]));
            this.ui.textCenter(Ui.F.S10, Lang.t("bedrock"), h1x + h1w / 2.0F, h1y - 4.0F, Ui.rgb(0xBFFFEE, on[3]));
            this.ui.textCenter(Ui.F.S10, Lang.t("obsidian"), h2x + h2w / 2.0F, h2y - 4.0F, Ui.rgb(0xFFF0BF, on[3]));
        }
        // a player
        float bob = (float)Math.sin(now / 420.0) * 1.5F;
        float pX = sx + sw * 0.86F;
        float feet = sy + sh * 0.82F + bob;
        this.ui.rect(pX - 4.5F, feet - 39.0F, 9.0F, 9.0F, 1.5F, 0xFFD9A878);
        this.ui.rect(pX - 6.0F, feet - 30.0F, 12.0F, 16.0F, 0.0F, 0xFF3A6FD1);
        this.ui.rect(pX - 6.0F, feet - 14.0F, 5.5F, 14.0F, 0.0F, 0xFF2D3A5C);
        this.ui.rect(pX + 0.5F, feet - 14.0F, 5.5F, 14.0F, 0.0F, 0xFF2D3A5C);
        if (on[1] > 0.01F) {
            this.ui.stroke(pX - 10.0F, feet - 43.0F, 20.0F, 45.0F, 2.0F, Ui.rgb(0xFF5C7A, on[1]), Math.max(1, Math.round(1.5F * this.ui.u)));
            String tag = "Steve  18 HP";
            float tw = this.ui.width(Ui.F.S10, tag) + 12.0F;
            this.ui.rect(pX - tw / 2.0F, feet - 62.0F, tw, 15.0F, 5.0F, Ui.rgb(0x0A0A14, 0.75F * on[1]));
            this.ui.textCenter(Ui.F.S10, tag, pX, feet - 51.0F, Ui.rgb(0xFFFFFF, on[1]));
        }
        // tracers from your feet
        float ox0 = sx + sw / 2.0F;
        float oy0 = sy + sh;
        if (on[2] > 0.01F) {
            int tc = Ui.a(acc, on[2]);
            this.dashed(ox0, oy0, pX, feet - 20.0F, tc, now);
            this.dashed(ox0, oy0, cxs[0] + ww * 0.1F, cy + 8.0F, tc, now);
            this.dashed(ox0, oy0, cxs[2] + ww * 0.1F, cy + 8.0F, tc, now);
        }
        // where a pearl would land
        if (on[4] > 0.01F) {
            float ex = h1x + h1w / 2.0F;
            float ey = h1y + h1h / 2.0F;
            float qx = sx + sw * 0.3F;
            float qy = sy - sh * 0.6F;
            for (int k = 0; k <= 22; k++) {
                float t = k / 22.0F;
                float px = (1 - t) * (1 - t) * ox0 + 2 * (1 - t) * t * qx + t * t * ex;
                float py = (1 - t) * (1 - t) * (oy0 - 4.0F) + 2 * (1 - t) * t * qy + t * t * ey;
                this.ui.circle(px, py, 1.3F, Ui.rgb(0xFFFFFF, 0.9F * on[4]));
            }
            this.ui.circleStroke(ex, ey, 7.0F, Ui.rgb(0xFFFFFF, on[4]), Math.max(1, Math.round(1.5F * this.ui.u)));
        }
        // crosshair
        this.ui.rect(ox0 - 6.0F, sy + sh / 2.0F - 0.6F, 12.0F, 1.2F, 0.0F, 0xCCFFFFFF);
        this.ui.rect(ox0 - 0.6F, sy + sh / 2.0F - 6.0F, 1.2F, 12.0F, 0.0F, 0xCCFFFFFF);
        this.ui.unclip();
        // label + one chip per module (click to switch it)
        int drawing = 0;
        for (float v : on) {
            if (v > 0.5F) {
                drawing++;
            }
        }
        String lbl = Lang.t("LIVE PREVIEW") + " · " + drawing;
        float lw = this.ui.width(Ui.F.S10, lbl) + 30.0F;
        this.ui.rect(sx + 8.0F, sy + 8.0F, lw, 20.0F, 10.0F, Ui.rgb(0x05070C, 0.62F));
        float pb = 0.6F + 0.4F * (float)Math.sin(now / 500.0);
        this.ui.circle(sx + 18.0F, sy + 18.0F, 3.5F, Ui.a(acc, drawing > 0 ? pb : 0.4F));
        this.ui.text(Ui.F.S10, lbl, sx + 26.0F, sy + 21.5F, 0xFFEEF3FF);
        float lx = sx + sw - 8.0F;
        for (int i = names.length - 1; i >= 0; i--) {
            if (ms[i] == null) {
                continue;
            }
            String label = Lang.t(names[i]);
            float cw = this.ui.width(Ui.F.S10, label) + 26.0F;
            lx -= cw;
            boolean hover = this.over(lx, sy + 8.0F, cw, 20.0F);
            this.ui.rect(lx, sy + 8.0F, cw, 20.0F, 10.0F, Ui.rgb(0x05070C, 0.62F + (hover ? 0.18F : 0.0F)));
            if (on[i] > 0.01F) {
                this.ui.stroke(lx, sy + 8.0F, cw, 20.0F, 10.0F, Ui.a(cols[i], 0.8F * on[i]), 1);
            }
            this.ui.circle(lx + 11.0F, sy + 18.0F, 3.5F, Ui.a(cols[i], 0.35F + 0.65F * on[i]));
            this.ui.text(Ui.F.S10, label, lx + 19.0F, sy + 21.5F, Ui.mix(0xFFB8C0D8, 0xFFFFFFFF, on[i]));
            this.hit(Kind.ROW_TOGGLE, lx, sy + 8.0F, cw, 20.0F, ms[i], 0, false);
            if (hover) {
                this.hoverTip = Lang.t("Click to switch it on or off");
            }
            lx -= 6.0F;
        }
        // the objects in the scene are switches too
        if (ms[0] != null) {
            this.hit(Kind.ROW_TOGGLE, wx, wy, ww, wh, ms[0], 0, false);
        }
        if (ms[1] != null) {
            this.hit(Kind.ROW_TOGGLE, pX - 12.0F, feet - 45.0F, 24.0F, 48.0F, ms[1], 0, false);
        }
        if (ms[3] != null) {
            this.hit(Kind.ROW_TOGGLE, h1x - 4.0F, h1y - 4.0F, h1w + 8.0F, h1h + 8.0F, ms[3], 0, false);
            this.hit(Kind.ROW_TOGGLE, h2x - 4.0F, h2y - 4.0F, h2w + 8.0F, h2h + 8.0F, ms[3], 0, false);
        }
    }

    void dashed(float x1, float y1, float x2, float y2, int c, long now) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float)Math.sqrt(dx * dx + dy * dy);
        if (len < 1.0F) {
            return;
        }
        dx /= len;
        dy /= len;
        float phase = (now % 1000L) / 1000.0F * 14.0F;
        for (float d = -14.0F + phase; d < len; d += 14.0F) {
            float a = Math.max(0.0F, d);
            float b = Math.min(len, d + 7.0F);
            if (b > a) {
                this.ui.line(x1 + dx * a, y1 + dy * a, x1 + dx * b, y1 + dy * b, 1.6F, c);
            }
        }
    }

    // ------------------------------------------------------------------ Focus: one module at a time, big

    void drawFocus(float x, float top, float w, float bottom, float fxT) {
        int acc = this.accent();
        long now = System.currentTimeMillis();
        List<Module> mods = this.visibleModules();
        if (mods.isEmpty()) {
            this.focusList = null;
            this.ui.text(Ui.F.R12, this.emptyText(), x, top + 20.0F, SUB);
            return;
        }
        int ci = 0;
        for (int i = 0; i < mods.size(); i++) {
            if (mods.get(i).name.equals(focusName)) {
                ci = i;
            }
        }
        Module cur = mods.get(ci);
        focusName = cur.name;
        // the list on the left
        float lw = 200.0F;
        float listH = bottom - top;
        this.focusList = new float[]{x, top, lw, listH};
        this.focusScrollMax = Math.max(0.0F, mods.size() * 30.0F + 8.0F - listH);
        this.focusScrollTarget = Math.max(0.0F, Math.min(this.focusScrollMax, this.focusScrollTarget));
        this.focusScroll = animations() ? this.focusScroll + (this.focusScrollTarget - this.focusScroll) * (1.0F - (float)Math.exp(-this.dt * 16.0F)) : this.focusScrollTarget;
        this.ui.box(x, top, lw, listH, R_CARD, BASE, LINE);
        this.ui.clip(x + 1.0F, top + 1.0F, lw - 2.0F, listH - 2.0F);
        float pt = top + 4.0F + ci * 30.0F - this.focusScroll;
        this.focusPill = Float.isNaN(this.focusPill) || !animations() ? pt : this.focusPill + (pt - this.focusPill) * (1.0F - (float)Math.exp(-this.dt * 13.0F));
        this.ui.glow(x + 4.0F, this.focusPill, lw - 8.0F, 28.0F, 9.0F, acc, 8.0F, 0.15F);
        this.ui.box(x + 4.0F, this.focusPill, lw - 8.0F, 28.0F, 9.0F, Ui.a(acc, 0.16F), Ui.a(acc, 0.4F));
        for (int i = 0; i < mods.size(); i++) {
            float ry = top + 4.0F + i * 30.0F - this.focusScroll;
            if (ry + 28.0F < top || ry > bottom) {
                continue;
            }
            Module m = mods.get(i);
            boolean on = m.isActive();
            boolean hover = this.over(x + 4.0F, ry, lw - 8.0F, 28.0F) && this.mouseY >= top && this.mouseY < bottom;
            float hv = this.approach("fl_h" + m.name, hover && i != ci, 14.0F);
            if (hv > 0.01F) {
                this.ui.rect(x + 4.0F, ry, lw - 8.0F, 28.0F, 9.0F, Ui.rgb(HOVER, 0.05F * hv));
            }
            if (on) {
                this.ui.glow(x + 14.5F, ry + 10.5F, 7.0F, 7.0F, 3.5F, acc, 5.0F, 0.5F);
            }
            this.ui.circle(x + 18.0F, ry + 14.0F, 3.5F, on ? acc : Ui.a(MUTED, 0.45F));
            this.ui.text(Ui.F.M12, this.ui.fit(Ui.F.M12, Lang.t(m.name), lw - 44.0F), x + 30.0F, ry + 18.5F, i == ci ? BRIGHT : Ui.mix(SOFT, BRIGHT, hv));
            float t1 = Math.max(ry, top);
            float t2 = Math.min(ry + 28.0F, bottom);
            if (t2 > t1) {
                this.hits.add(new Hit(Kind.FOCUS_PICK, x + 4.0F, t1, x + lw - 4.0F, t2, m, i));
            }
        }
        this.ui.unclip();
        if (this.focusScrollMax > 1.0F) {
            float thumb = Math.max(30.0F, (listH - 8.0F) * listH / (listH + this.focusScrollMax));
            float ty = top + 4.0F + (listH - 8.0F - thumb) * (this.focusScroll / this.focusScrollMax);
            this.ui.rect(x + lw - 5.0F, ty, 3.0F, thumb, 1.5F, SCROLL);
        }
        // the module itself, big
        float hx = x + lw + 26.0F;
        float hw = w - lw - 26.0F;
        this.focusGlow = this.approach("focus_glow", cur.isActive(), 4.0F);
        float e = animations() ? outCubic((now - this.focusSince) / 480.0F) : 1.0F;
        float y0 = this.beginScroll(hx, top, hw, bottom);
        float sa = this.ui.alpha;
        this.ui.alpha = sa * e;
        this.ui.ox = (1.0F - e) * 50.0F * this.focusDir;
        float yy = y0 + 6.0F;
        String cat = Lang.t(cur.category.title).toUpperCase(Locale.ROOT);
        float tw = this.ui.width(Ui.F.S10, cat) + cat.length() * 1.2F + 22.0F;
        this.ui.box(hx, yy, tw, 22.0F, 11.0F, Ui.a(acc, 0.14F), Ui.a(acc, 0.45F));
        this.ui.spaced(Ui.F.S10, cat, hx + 11.0F, yy + 15.0F, acc, 1.2F);
        this.ui.textRight(Ui.F.S11, String.format("%02d / %02d", ci + 1, mods.size()), hx + hw - 12.0F, yy + 15.0F, DIM);
        yy += 36.0F;
        this.ui.text(Ui.F.B54, this.ui.fit(Ui.F.B54, Lang.t(cur.name), hw - 12.0F), hx, yy + 42.0F, TEXT);
        yy += 62.0F;
        for (String line : this.wrap(Lang.t(cur.description), hw - 70.0F)) {
            this.ui.text(Ui.F.R12, line, hx, yy + 13.0F, SOFT);
            yy += 19.0F;
        }
        yy += 16.0F;
        float on = this.switchValue(cur, fxT);
        float onC = Math.max(0.0F, Math.min(1.0F, on));
        String bl = Lang.t(cur.isActive() ? "Running" : "Switch on");
        float bw = this.ui.width(Ui.F.S14, bl) + 82.0F;
        boolean bh = this.over(hx, yy, bw, 46.0F);
        float bhv = this.approach("focus_bh", bh, 14.0F);
        if (onC > 0.01F) {
            this.ui.glow(hx, yy, bw, 46.0F, 23.0F, acc, 16.0F, 0.4F * onC);
        }
        this.ui.rect(hx, yy, bw, 46.0F, 23.0F, Ui.mix(Ui.rgb(HOVER, 0.05F + 0.05F * bhv), acc, onC));
        this.ui.stroke(hx, yy, bw, 46.0F, 23.0F, Ui.mix(FIELD_LINE_H, acc, Math.max(onC, 0.5F * bhv)), 1);
        float kr = 13.0F + 2.0F * onC;
        this.ui.circle(hx + 23.0F, yy + 23.0F, kr, Ui.mix(Ui.rgb(0xFFFFFF, 0.28F), ONACC, onC));
        this.ui.text(Ui.F.S14, bl, hx + 46.0F, yy + 28.5F, Ui.mix(TEXT, ONACC, onC));
        this.hit(Kind.ROW_TOGGLE, hx, yy, bw, 46.0F, cur, 0, true);
        this.ui.text(Ui.F.R11, Lang.t("Arrow keys: next / previous module"), hx + bw + 18.0F, yy + 27.0F, DIM);
        yy += 46.0F + 26.0F;
        this.ui.rect(hx, yy, hw - 12.0F, 1.0F, 0.0F, DIVLINE);
        yy += 18.0F;
        for (Setting<?> s : cur.settings) {
            this.settingRow(s, hx, yy, hw - 12.0F, true);
            yy += 34.0F;
        }
        this.bindRow(cur, hx, yy, hw - 12.0F, true);
        yy += 34.0F;
        this.ui.ox = 0.0F;
        this.ui.alpha = sa;
        this.endScroll(hx, hw - 12.0F, yy - y0 + 8.0F);
    }

    void setFocus(Module m, int idx) {
        if (m.name.equals(focusName)) {
            return;
        }
        List<Module> mods = this.visibleModules();
        int cur = -1;
        for (int i = 0; i < mods.size(); i++) {
            if (mods.get(i).name.equals(focusName)) {
                cur = i;
            }
        }
        this.focusDir = idx >= cur ? 1 : -1;
        focusName = m.name;
        this.focusSince = System.currentTimeMillis();
        this.scrollTarget = 0.0F;
        this.scroll = 0.0F;
        float[] fb = this.focusList;
        if (fb != null) {
            float ry = 4.0F + idx * 30.0F;
            if (ry < this.focusScrollTarget) {
                this.focusScrollTarget = ry - 4.0F;
            } else if (ry + 32.0F > this.focusScrollTarget + fb[3]) {
                this.focusScrollTarget = ry + 32.0F - fb[3];
            }
            this.focusScrollTarget = Math.max(0.0F, Math.min(this.focusScrollMax, this.focusScrollTarget));
        }
    }
}

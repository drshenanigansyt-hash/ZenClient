package fr.allan.zenclient.gui;

import com.mojang.logging.LogUtils;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.Updater;
import fr.allan.zenclient.util.ZenSounds;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;

/**
 * The start-up intro, shown once before the title screen: the warp tunnel speeds up while a ring fills and ZenClient's
 * start-up report types out line by line (real facts: modules, what is on, theme, Fabric API, the Companion), then the
 * logo lands and a hexagon burst opens onto the title screen. A click or any key skips it.
 */
public class IntroScreen extends Screen {
    private static final float LINE_EVERY = 0.2F;
    private static final float LINES_FROM = 0.25F;
    private static final float LAND = 2.0F;
    private static final float BURST = 2.75F;
    private static final float END = 3.5F;
    private static final Logger LOGGER = LogUtils.getLogger();
    private final Screen next;
    private int frames;
    private final List<String> report = new ArrayList<>();
    private long start;
    private int typed;
    private boolean landed;
    private boolean done;

    public IntroScreen(Screen next) {
        super(Component.literal("ZenClient"));
        this.next = next;
        long on = Modules.ALL.stream().filter(Module::isActive).count();
        this.report.add(Lang.f("%d modules loaded", Modules.ALL.size()));
        this.report.add(Lang.f("%d switched on", on));
        this.report.add(Lang.f("Theme: %s", ThemeManager.current().name));
        FabricLoader.getInstance().getModContainer("fabric-api").ifPresent(c -> this.report.add("Fabric API " + c.getMetadata().getVersion().getFriendlyString()));
        if (Modules.companion != null && Modules.companion.isActive()) {
            this.report.add(Lang.f("Companion on port %s", Modules.companion.info()));
        }
        this.report.add(Lang.t("Settings loaded"));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        if (fr.allan.zenclient.module.modules.Ghost.shouldSilenceTitleArt()) { this.finish(); return; }
        try {
            this.draw(g);
        } catch (RuntimeException e) {
            // never let the intro stand between the player and the title screen
            LOGGER.warn("[ZenClient] Start-up intro failed, skipping it", e);
            this.finish();
        }
    }

    private void draw(GuiGraphics g) {
        long now = System.currentTimeMillis();
        if (this.start == 0L) {
            this.start = now;
            if (Modules.interfaceModule.startupSound()) {
                ZenSounds.play(ZenSounds.STARTUP, 0.8F);
            }
        }
        this.frames++;
        float t = (now - this.start) / 1000.0F;
        if (t >= END) {
            this.finish();
            return;
        }
        Theme th = ThemeManager.current();
        int a1 = th.accent | 0xFF000000;
        int a2 = th.accent2 | 0xFF000000;
        int w = this.width;
        int h = this.height;
        float cx = w / 2.0F;
        float cy = h / 2.0F;

        // speeds up while loading, settles as the logo lands
        LoadingArt.warp(t < LAND ? 1.0F + 4.0F * Cyber.smooth(t, 0.3F, 1.6F) : 1.2F);
        LoadingArt.drawTunnel(g, w, h, LoadingArt.Palette.THEME);

        float r = Math.min(w, h) * 0.11F;
        if (t < LAND + 0.15F) {
            float fade = 1.0F - Cyber.smooth(t, LAND, LAND + 0.15F);
            if (fade > 0.02F) {
                LoadingArt.drawRing(g, cx, cy, r, Cyber.smooth(t, 0.2F, LAND - 0.1F), null);
            }
        }

        // the start-up report, typed out in the bottom left
        int shown = Math.min(this.report.size(), (int)Math.floor((t - LINES_FROM) / LINE_EVERY) + 1);
        if (t >= LINES_FROM) {
            if (shown > this.typed) {
                this.typed = shown;
                ZenSounds.play(ZenSounds.CLICK, 0.25F);
            }
            int y = h - 18 - this.report.size() * 11;
            float fadeOut = 1.0F - Cyber.smooth(t, BURST, END);
            for (int i = 0; i < shown; i++) {
                float age = t - LINES_FROM - i * LINE_EVERY;
                String line = this.report.get(i);
                int chars = Math.min(line.length(), (int)(age * 90.0F));
                int x = 12;
                g.drawString(this.font, "[", x, y + i * 11, Cyber.alpha(th.textDim | 0xFF000000, fadeOut));
                g.drawString(this.font, " OK ", x + this.font.width("["), y + i * 11, Cyber.alpha(a1, fadeOut));
                int after = x + this.font.width("[ OK ");
                g.drawString(this.font, "]", after, y + i * 11, Cyber.alpha(th.textDim | 0xFF000000, fadeOut));
                g.drawString(this.font, line.substring(0, chars) + (chars < line.length() && (now / 80L) % 2L == 0L ? "_" : ""), after + 10, y + i * 11, Cyber.alpha(th.text | 0xFF000000, fadeOut));
            }
        }

        // the logo lands: big, with a short colour-split glitch
        if (t >= LAND) {
            if (!this.landed) {
                this.landed = true;
                ZenSounds.play(ZenSounds.TOGGLE_ON, 0.7F);
            }
            float in = Cyber.smooth(t, LAND, LAND + 0.25F);
            float out = 1.0F - Cyber.smooth(t, BURST + 0.2F, END);
            float scale = (5.0F - 1.8F * in) * Math.min(w, h) / 360.0F;
            float glitch = (1.0F - Cyber.smooth(t, LAND, LAND + 0.35F)) * 4.0F;
            String name = "ZENCLIENT";
            String version = "V" + Updater.currentRelease();
            for (int pass = 0; pass < 3; pass++) {
                int color = pass == 0 ? Cyber.alpha(a2, 0.8F * in * out) : pass == 1 ? Cyber.alpha(a1, 0.8F * in * out) : Cyber.alpha(-1, in * out);
                float dx = pass == 0 ? -glitch : pass == 1 ? glitch : 0.0F;
                if (pass < 2 && glitch < 0.1F) {
                    continue;
                }
                g.pose().pushMatrix();
                g.pose().translate(cx + dx, cy - 6.0F);
                g.pose().scale(scale, scale);
                g.drawCenteredString(this.font, name, 0, -4, color);
                g.pose().popMatrix();
            }
            g.pose().pushMatrix();
            g.pose().translate(cx, cy + 6.0F + 4.0F * scale);
            g.pose().scale(scale * 0.45F, scale * 0.45F);
            g.drawCenteredString(this.font, version, 0, 0, Cyber.alpha(a2, in * out));
            g.pose().popMatrix();
        }

        // the burst that opens onto the title screen
        if (t >= BURST) {
            float p = Cyber.smooth(t, BURST, END);
            float fade = 1.0F - p;
            float reach = (float)Math.sqrt(w * w + h * h) * 0.6F;
            g.fill(0, 0, w, h, Cyber.alpha(-1, fade * fade * 0.55F * Cyber.smooth(t, BURST, BURST + 0.08F)));
            for (int i = 0; i < 48; i++) {
                double a = Cyber.random(i * 3 + 1) * Math.PI * 2.0;
                float inner = reach * (0.15F + p * (0.6F + Cyber.random(i * 3 + 2) * 0.5F));
                float outer = inner + reach * 0.35F * fade;
                Cyber.line(g, cx + (float)Math.cos(a) * inner, cy + (float)Math.sin(a) * inner, cx + (float)Math.cos(a) * outer, cy + (float)Math.sin(a) * outer,
                    1.0F + 2.0F * fade, 0, Cyber.alpha(i % 3 == 0 ? a2 : a1, fade));
            }
            Cyber.polygon(g, cx, cy, reach * (0.3F + p * 1.3F), 6, p, 4.0F * fade, Cyber.alpha(a1, fade));
            Cyber.polygon(g, cx, cy, reach * (0.2F + p * 1.0F), 6, -p, 2.0F * fade, Cyber.alpha(a2, fade * 0.7F));
        }

        g.drawString(this.font, Lang.t("Click to skip"), w - 12 - this.font.width(Lang.t("Click to skip")), h - 14, Cyber.alpha(th.textDim | 0xFF000000, 0.6F));
    }

    private void finish() {
        if (!this.done) {
            this.done = true;
            LoadingArt.warp(0.0F);
            LOGGER.info("[ZenClient] Start-up intro: {} frames in {} ms{}", this.frames, System.currentTimeMillis() - this.start, this.typed < this.report.size() ? " (skipped)" : "");
            this.minecraft.setScreen(this.next);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        this.finish();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        this.finish();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        this.finish();
    }
}

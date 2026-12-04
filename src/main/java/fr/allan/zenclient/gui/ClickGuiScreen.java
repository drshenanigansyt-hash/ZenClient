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

/**
 * The ClickGUI, drawn at the screen's real resolution with {@link Ui} (anti-aliased shapes, TTF text): a navy glass
 * panel with a sidebar (module categories + Settings, Theme, Configs, Friends, Keybinds), module rows that unfold their
 * settings, and smooth time-based animations everywhere. All sizes are design px (1000 x 640 panel), like the mockup.
 */
public class ClickGuiScreen extends StyledMenu {
    PrefSlider prefSliding;

    public ClickGuiScreen() {
        super(Component.literal("ZenClient"));
    }

    // ================================================================== lifecycle

    @Override
    protected void init() {
        Achievements.unlock(Achievements.HELLO);
        if (this.openedAt == 0L) {
            this.openedAt = System.currentTimeMillis();
            this.viewSince = this.openedAt;
            sound(ZenSounds.OPEN);
            logDisplay();
            if (!Config.tutorialDone) {
                Config.tutorialDone = true;
                Config.save();
            }
        }
        this.lastFrame = System.currentTimeMillis();
        // the real system cursor here: the neon pixel pointer would look blocky next to this menu
    }

    static boolean displayLogged;

    /** One line in the game log the first time the menu opens: what resolution it really draws at, and whether the fonts loaded. */
    void logDisplay() {
        if (displayLogged) {
            return;
        }
        displayLogged = true;
        try {
            var w = this.minecraft.getWindow();
            int[] winW = new int[1];
            int[] winH = new int[1];
            GLFW.glfwGetWindowSize(w.handle(), winW, winH);
            float[] sx = new float[1];
            float[] sy = new float[1];
            GLFW.glfwGetWindowContentScale(w.handle(), sx, sy);
            long mon = GLFW.glfwGetPrimaryMonitor();
            var mode = mon == 0L ? null : GLFW.glfwGetVideoMode(mon);
            float fit = Math.min(w.getWidth() / 1030.0F, w.getHeight() / 655.0F) * scale;
            int idx = 0;
            for (int i = 0; i < Ui.SCALES.length; i++) {
                if (Ui.SCALES[i] <= fit + 0.001F) {
                    idx = i;
                }
            }
            this.ui.begin(null, idx);
            float ttf = this.ui.width(Ui.F.S14, "Modules");
            int pixel = this.minecraft.font.width("Modules");
            org.slf4j.LoggerFactory.getLogger("ZenClient").info(
                "[ZenClient] Menu display: window {}x{}, framebuffer {}x{}, monitor {}, content scale {}, gui scale {}, menu scale {}, fonts {} (Inter width {} vs pixel font {}), animations {}",
                winW[0], winH[0], w.getWidth(), w.getHeight(), mode == null ? "?" : mode.width() + "x" + mode.height(), sx[0], w.getGuiScale(),
                Ui.SCALES[idx], Math.abs(ttf - pixel) > 0.5F ? "OK" : "MISSING", ttf, pixel, animations() ? "on" : "off");
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("ZenClient").info("[ZenClient] Menu display check failed: {}", t.toString());
        }
    }

    @Override
    public void removed() {
        this.flushPending();
        GLFW.glfwSetInputMode(this.minecraft.getWindow().handle(), 208897, 212993);
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        this.flushPending();
        Config.save();
        sound(ZenSounds.CLOSE);
        super.onClose();
    }

    public static void selectForTest(Module module) {
        view = View.MODULES;
        tab = module.category;
        openModule = module.name;
    }

    public boolean tutorialShowing() {
        return false;
    }

    // dev self-test (GuiSelfTest, only with ZC_GUITEST=1)
    public static long testRenderNanos;
    public static int testRenderCount;

    public static void testSet(String name, String extra) {
        switch (name) {
            case "settings" -> view = View.SETTINGS;
            case "theme" -> view = View.THEME;
            case "configs" -> view = View.CONFIGS;
            case "friends" -> view = View.FRIENDS;
            case "keybinds" -> view = View.KEYBINDS;
            default -> view = View.MODULES;
        }
        tab = Category.RENDER;
        String want = System.getenv("ZC_GUITEST_TAB"); // dev self-test: which category to show
        if (want != null) {
            try {
                tab = Category.valueOf(want);
            } catch (IllegalArgumentException ignored) {
            }
        }
        Config.listView = extra.equals("grid");
        openModule = extra.equals("open") || extra.equals("grid") ? Modules.in(tab).get(0).name : null;
    }

    // ================================================================== render

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        long t0 = System.nanoTime();
        this.renderMenu(g, mx, my);
        testRenderNanos += System.nanoTime() - t0;
        testRenderCount++;
    }

    void renderMenu(GuiGraphics g, int mx, int my) {
        long now = System.currentTimeMillis();
        this.dt = Math.min(0.1F, (now - this.lastFrame) / 1000.0F);
        this.lastFrame = now;
        double gs = this.minecraft.getWindow().getGuiScale();
        int pw = this.minecraft.getWindow().getWidth();
        int ph = this.minecraft.getWindow().getHeight();
        float fit = Math.min(pw / 1030.0F, ph / 655.0F) * scale;
        int idx = 0;
        for (int i = 0; i < Ui.SCALES.length; i++) {
            if (Ui.SCALES[i] <= fit + 0.001F) {
                idx = i;
            }
        }
        if (style == UiStyle.LIQUID && this.minecraft.level != null) {
            try {
                g.blurBeforeThisStratum(); // the frosting, even with the game's menu blur set to 0
            } catch (IllegalStateException alreadyBlurred) {
            }
        }
        g.pose().pushMatrix();
        g.pose().scale((float)(1.0 / gs), (float)(1.0 / gs));
        this.ui.begin(g, idx);
        this.applySkin();
        float u = this.ui.u;
        this.mouseX = (float)(mx * gs / u);
        this.mouseY = (float)(my * gs / u);
        this.px0 = Math.round((pw / u - PW) / 2.0F);
        this.py0 = Math.round((ph / u - PH) / 2.0F);
        this.hits.clear();
        this.hoverTip = "";

        this.runPending(now);
        float open = animations() ? outCubic((now - this.openedAt) / 600.0F) : 1.0F;
        float morph = 1.0F;
        if (style == UiStyle.ISLAND && animations()) {
            // Island: the menu grows out of the pill instead of zooming in
            morph = Math.min(1.0F, (now - this.openedAt) / 820.0F);
            open = 1.0F;
        }
        float zoom = 0.965F + 0.035F * open;
        float fxT = this.fxTime();
        float shakeX = 0.0F;
        float shakeY = 0.0F;
        if (fxT >= 0.0F && !this.fxRestore && fxT < 0.55F) {
            float d = 1.0F - fxT / 0.55F;
            shakeX = (float)Math.sin(fxT * 95.0F) * 5.0F * d;
            shakeY = (float)Math.cos(fxT * 77.0F) * 3.0F * d;
        } else if (fxT >= 0.0F && this.fxRestore && fxT < 0.6F) {
            zoom *= 1.0F + 0.012F * (float)Math.sin(Math.PI * fxT / 0.6F);
        }
        float cx = (this.px0 + PW / 2.0F) * u;
        float cy = (this.py0 + PH / 2.0F) * u;
        g.pose().pushMatrix();
        g.pose().translate(cx + shakeX * u, cy + shakeY * u + (1.0F - open) * 14.0F * u);
        g.pose().scale(zoom, zoom);
        g.pose().translate(-cx, -cy);
        this.ui.alpha = open;

        if (morph < 1.0F) {
            this.drawIslandMorph(now, morph, fxT);
        } else {
            this.drawPanel(now);
            this.drawNav(now);
            this.drawMain(now, fxT);
        }
        this.drawToast(now);
        if (fxT >= 0.0F) {
            this.drawAllOffFx(fxT);
        }
        g.pose().popMatrix();
        this.drawTooltip(now);
        g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ main column

    void drawMain(long now, float fxT) {
        int acc = this.accent();
        float x = this.px0 + 12.0F + NAV_W + 12.0F + 4.0F;
        float w = PW - 24.0F - NAV_W - 12.0F - 10.0F;
        float y = this.py0 + 12.0F + 8.0F;
        String[] title = this.title();
        if (style == UiStyle.TERMINAL) {
            title = new String[]{"~/", (view == View.MODULES ? "modules/" : "") + (title[0] + (view == View.MODULES ? "" : "/" + title[1])).toLowerCase(Locale.ROOT)};
        }
        float hp = animations() ? outCubic((now - this.viewSince) / 400.0F) : 1.0F;
        float saved = this.ui.alpha;
        this.ui.alpha = saved * hp;
        this.ui.ox = -(1.0F - hp) * 8.0F;
        this.ui.text(Ui.F.I22, title[0], x, y + 22.0F, acc);
        this.ui.text(Ui.F.B22, " " + title[1], x + this.ui.width(Ui.F.I22, title[0]), y + 22.0F, TEXT);
        String sub = this.subtitle();
        this.ui.text(Ui.F.R12, sub, x, y + 42.0F, SUB);
        this.ui.ox = 0.0F;
        this.ui.alpha = saved;
        // a newer ZenClient is waiting: it installs when the game closes
        int ready = fr.allan.zenclient.util.Updater.readyRelease();
        if (ready > fr.allan.zenclient.util.Updater.currentRelease()) {
            String badge = Lang.f("V%d ready · installs when you close the game", ready);
            float bx = x + this.ui.width(Ui.F.R12, sub) + 12.0F;
            float bw = this.ui.width(Ui.F.S10, badge) + 26.0F;
            float pulse = 0.5F + 0.5F * (float)Math.sin(now / 600.0);
            this.ui.glow(bx, y + 30.0F, bw, 18.0F, 9.0F, acc, 8.0F, 0.2F + 0.2F * pulse);
            this.ui.box(bx, y + 30.0F, bw, 18.0F, 9.0F, Ui.a(acc, 0.16F), Ui.a(acc, 0.5F));
            this.ui.circle(bx + 10.0F, y + 39.0F, 3.0F, acc);
            this.ui.text(Ui.F.S10, badge, bx + 18.0F, y + 42.5F, acc);
        }

        // search box
        float sw = 230.0F;
        float sx = x + w - sw;
        boolean typing = this.focus == Field.SEARCH || !this.query.isEmpty();
        float sf = this.approach("search_f", typing, 10.0F);
        if (sf > 0.01F) {
            this.ui.glow(sx, y, sw, 34.0F, 8.0F, acc, 8.0F, 0.18F * sf);
        }
        this.ui.box(sx, y, sw, 34.0F, 8.0F, FIELD, Ui.mix(FIELD_LINE, Ui.a(acc, 0.55F), sf));
        this.ui.icon("SEARCH", sx + 19.0F, y + 17.0F, 14.0F, ICON, 0.0F);
        if (this.query.isEmpty()) {
            this.ui.text(Ui.F.R12, Lang.t("Search modules"), sx + 32.0F, y + 21.5F, PLACE);
        } else {
            String shown = this.ui.fit(Ui.F.R12, this.query, sw - 46.0F);
            this.ui.text(Ui.F.R12, shown, sx + 32.0F, y + 21.5F, TEXT);
            if (now / 500L % 2L == 0L) {
                float cw = sx + 33.0F + this.ui.width(Ui.F.R12, shown);
                this.ui.rect(cw, y + 10.0F, 1.0F, 15.0F, 0.0F, acc);
            }
        }
        this.hit(Kind.SEARCH, sx, y, sw, 34.0F, null, 0, false);

        if (style.tabs()) {
            this.drawTabs(x, y + 54.0F, w);
        }
        if (style == UiStyle.ISLAND) {
            this.drawIsland(now);
        }
        float top = y + (style.tabs() ? 108.0F : 56.0F);
        float bottom = this.py0 + PH - 12.0F;
        switch (view) {
            case MODULES -> this.drawModules(x, top, w, bottom, fxT);
            case SETTINGS, THEME -> this.drawPrefs(x, top, w, bottom);
            case CONFIGS -> this.drawConfigs(x, top, w, bottom);
            case FRIENDS -> this.drawFriends(x, top, w, bottom);
            case KEYBINDS -> this.drawKeybinds(x, top, w, bottom);
        }
    }

    String[] title() {
        if (view == View.MODULES) {
            if (this.query.isEmpty() && chip == 2) {
                return new String[]{Lang.t("Your"), Lang.t("Favourites")};
            }
            if (this.query.isEmpty() && chip == 3) {
                return new String[]{Lang.t("Recently"), Lang.t("Switched")};
            }
            return new String[]{this.query.isEmpty() ? Lang.t(tab.title) : Lang.t("Search"), Lang.t("Modules")};
        }
        return switch (view) {
            case SETTINGS -> new String[]{Lang.t("Client"), Lang.t("Settings")};
            case THEME -> new String[]{Lang.t("Your"), Lang.t("Theme")};
            case CONFIGS -> new String[]{Lang.t("Saved"), Lang.t("Configs")};
            case FRIENDS -> new String[]{Lang.t("Your"), Lang.t("Friends")};
            default -> new String[]{Lang.t("All"), Lang.t("Keybinds")};
        };
    }

    String subtitle() {
        return switch (view) {
            case MODULES -> {
                List<Module> pool = this.pool();
                yield Lang.f("%d modules · %d enabled", pool.size(), pool.stream().filter(Module::isActive).count());
            }
            case SETTINGS -> Lang.t("How ZenClient behaves");
            case THEME -> Lang.t("Colours and look of the menu");
            case CONFIGS -> Lang.f("%d saved · click Load to switch", this.profiles().size());
            case FRIENDS -> Lang.f("%d friends · never targeted by combat modules", Friends.list().size());
            case KEYBINDS -> Lang.f("%d keys bound · click one, then press a key (Esc clears)", Modules.ALL.stream().filter(m -> m.keybind >= 0).count());
        };
    }

    // ------------------------------------------------------------------ modules view

    void drawModules(float x, float top, float w, float bottom, float fxT) {
        int acc = this.accent();
        if (style == UiStyle.PRESETS) {
            this.drawPresets(x, top, w);
            top += 62.0F;
        }
        // chips: All / Enabled / Favourites / Recent, then ALL OFF and the list / grid switch
        float cy = top;
        float cx = x;
        String[] chips = {Lang.t("All"), Lang.t("Enabled"), Lang.t("Favourites"), Lang.t("Recent")};
        for (int i = 0; i < chips.length; i++) {
            boolean on = i == chip;
            float iconW = i == 2 ? 16.0F : 0.0F;
            float cw = this.ui.width(Ui.F.R11, chips[i]) + 24.0F + iconW;
            float a = this.approach("chip" + i, on, 12.0F);
            boolean hv = this.over(cx, cy, cw, 28.0F);
            this.ui.box(cx, cy, cw, 28.0F, 7.0F, Ui.mix(FIELD, Ui.a(acc, 0.14F), a), Ui.mix(hv ? FIELD_LINE_H : FIELD_LINE, Ui.a(acc, 0.35F), a));
            if (i == 2) {
                this.drawIcon("STYLE", cx + 17.0F, cy + 14.0F, Ui.mix(GOLD, BRIGHT, a * 0.3F));
            }
            this.ui.text(Ui.F.R11, chips[i], cx + 12.0F + iconW, cy + 18.0F, Ui.mix(SOFT, BRIGHT, a));
            this.hit(Kind.CHIP, cx, cy, cw, 28.0F, null, i, false);
            cx += cw + 8.0F;
        }
        float right = x + w;
        // grid / list buttons
        for (int i = 1; i >= 0; i--) {
            boolean grid = i == 1;
            float bx = right - 28.0F;
            boolean on = Config.listView == grid;
            float a = this.approach("viewbtn" + i, on, 12.0F);
            boolean hv = this.over(bx, cy, 28.0F, 28.0F);
            this.ui.rect(bx, cy, 28.0F, 28.0F, 7.0F, Ui.mix(hv ? Ui.rgb(HOVER, 0.06F) : 0, Ui.a(acc, 0.14F), a));
            int ic = Ui.mix(ICON, acc, a);
            this.ui.icon(grid ? "GRID" : "LIST", bx + 14.0F, cy + 14.0F, 14.0F, ic, 0.0F);
            this.hit(Kind.VIEW_MODE, bx, cy, 28.0F, 28.0F, null, i, false);
            right -= 32.0F;
        }
        // ALL OFF / RESTORE
        boolean restore = !switchedOff.isEmpty();
        String label = Lang.t(restore ? "RESTORE" : "ALL OFF");
        float aw = this.ui.width(Ui.F.S11, label) + 26.0F;
        float ax = right - 8.0F - aw;
        boolean ah = this.over(ax, cy, aw, 28.0F);
        float av = this.approach("alloff_h", ah, 14.0F);
        if (restore) {
            this.ui.glow(ax, cy, aw, 28.0F, 7.0F, acc, 10.0F, 0.35F + 0.15F * av);
            this.ui.rect(ax, cy, aw, 28.0F, 7.0F, Ui.mix(acc, 0xFFFFFFFF, 0.12F * av));
            this.ui.text(Ui.F.S11, label, ax + 13.0F, cy + 18.5F, ONACC);
        } else {
            this.ui.box(ax, cy, aw, 28.0F, 7.0F, Ui.rgb(0xFF6E5A, 0.12F + 0.08F * av), Ui.a(CORAL, 0.45F + 0.35F * av));
            this.ui.text(Ui.F.S11, label, ax + 13.0F, cy + 18.5F, CORAL_TEXT);
        }
        this.hit(Kind.ALL_OFF, ax, cy, aw, 28.0F, null, 0, false);
        if (ah) {
            this.hoverTip = Lang.t(restore ? "Switch back on the modules the button switched off" : "Switch every module off. Click again to switch the same ones back on");
        }

        float listTop = top + 40.0F;
        if (style == UiStyle.FOCUS && !Config.listView) {
            this.drawFocus(x, listTop, w, bottom, fxT);
            return;
        }
        if (style == UiStyle.PREVIEW && this.query.isEmpty() && tab == Category.RENDER && chip < 2) {
            this.drawPreview(x, listTop, w, 156.0F);
            listTop += 166.0F;
        }
        List<Module> mods = this.visibleModules();
        float y0 = this.beginScroll(x, listTop, w, bottom);
        int cols = Config.listView ? (style.cols() > 0 ? style.cols() : 2) : 1;
        float colW = (w - 8.0F * (cols - 1)) / cols;
        float gap = style == UiStyle.DECK ? 18.0F : 8.0F;
        float y = y0 + 2.0F;
        float contentH = 2.0F;
        for (int i = 0; i < mods.size(); i += cols) {
            float rowH = 0.0F;
            for (int c = 0; c < cols && i + c < mods.size(); c++) {
                Module m = mods.get(i + c);
                float h = this.moduleRow(m, x + c * (colW + 8.0F), y, colW, i + c, fxT);
                rowH = Math.max(rowH, h);
            }
            y += rowH + gap;
            contentH += rowH + gap;
        }
        if (mods.isEmpty()) {
            this.ui.text(Ui.F.R12, this.emptyText(), x, y0 + 20.0F, SUB);
        }
        this.endScroll(x, w, contentH + 12.0F);
    }

    int settingRows(Module m) {
        return m.settings.size() + 1;
    }

    float moduleRow(Module m, float x, float y, float w, int index, float fxT) {
        int acc = this.accent();
        String key = "m_" + m.name;
        boolean isOpen = m.name.equals(openModule);
        float op = smooth(this.approach(key + "_open", isOpen, 9.0F));
        int k = this.settingRows(m);
        float drawerH = 28.0F + k * 22.0F + (k - 1) * 12.0F;
        float h = 63.0F + drawerH * op;
        if (!this.inView(y, h)) {
            return h;
        }
        float in = this.enter(index);
        float savedA = this.ui.alpha;
        this.ui.alpha = savedA * in;
        this.ui.oy = (1.0F - in) * 10.0F;
        boolean hover = this.over(x, y, w, h) && this.mouseY >= this.viewTop && this.mouseY < this.viewBottom;
        float hv = this.approach(key + "_h", hover, 14.0F);
        float lift = -hv;
        float on = this.switchValue(m, fxT);
        float onC = Math.max(0.0F, Math.min(1.0F, on));
        if (style == UiStyle.DECK) {
            // every card is a little stack; the one under the mouse lifts off it
            lift = -hv * 7.0F;
            float spread = 4.0F + 3.0F * hv;
            int layer = Ui.mix(NAVLINE, acc, 0.12F + 0.2F * onC);
            this.ui.rect(x + 14.0F, y + h - 8.0F + spread * 2.0F, w - 28.0F, 10.0F, 6.0F, Ui.a(layer, 0.55F));
            this.ui.rect(x + 7.0F, y + h - 8.0F + spread, w - 14.0F, 10.0F, 8.0F, Ui.a(layer, 0.85F));
        }
        this.ui.oy += lift;
        if (style == UiStyle.TILT && hv > 0.01F) {
            // the card leans towards the cursor
            float dx = Math.max(-1.0F, Math.min(1.0F, (this.mouseX - (x + w / 2.0F)) / (w / 2.0F)));
            float dy = Math.max(-1.0F, Math.min(1.0F, (this.mouseY - (y + 31.0F)) / 31.0F));
            this.ui.ox += dx * 3.0F * hv;
            this.ui.oy += dy * 2.0F * hv;
            this.ui.glow(x, y + 4.0F, w, h, R_CARD, 0xFF000000, 18.0F, 0.5F * hv);
        }
        if (style == UiStyle.DECK && hv > 0.01F) {
            this.ui.glow(x, y + 6.0F, w, h, R_CARD, 0xFF000000, 20.0F, 0.5F * hv);
            this.ui.glow(x, y, w, h, R_CARD, acc, 14.0F, 0.3F * hv);
        }
        // card
        this.ui.rect(x, y, w, h, R_CARD, Ui.mix(BASE, Ui.mix(BASE, acc, 0.07F), onC));
        if (style == UiStyle.DECK) {
            this.ui.vgrad(x + R_CARD * 0.5F, y + 1.0F, w - R_CARD, Math.min(h, 63.0F) - 2.0F, Ui.a(acc, (0.05F + 0.12F * onC) * (0.6F + 0.4F * hv)), Ui.a(acc, 0.0F));
        }
        if (style == UiStyle.TILT && hv > 0.01F) {
            this.ui.clip(x, y, w, h);
            this.ui.radial(this.mouseX - 160.0F, this.mouseY - 160.0F, 320.0F, 320.0F, Ui.a(acc, 0.3F * hv));
            this.ui.unclip();
        }
        if (style == UiStyle.PULSE && onC > 0.01F) {
            this.pulseWave(m, x, y, w, 63.0F, onC);
        }
        if (onC > 0.01F && style == UiStyle.LUMEN) {
            // Lumen: modules that are on glow from underneath
            this.ui.clip(x, y, w, h);
            this.ui.radial(x - w * 0.2F, y + h - 60.0F, w * 1.4F, 160.0F, Ui.a(acc, 0.32F * onC));
            this.ui.unclip();
        }
        if (onC > 0.01F) {
            if (style == UiStyle.AURORA || style == UiStyle.FROST || style == UiStyle.HALO || style == UiStyle.LIQUID) {
                this.ui.vgrad(x + R_CARD * 0.5F, y + 1.0F, w - R_CARD, h - 2.0F, Ui.rgb(0xFFFFFF, 0.12F * onC), Ui.rgb(0xFFFFFF, 0.03F * onC));
            } else {
                this.ui.hgrad(x + 1.0F, y + 1.0F, w * 0.6F, h - 2.0F, Ui.a(acc, 0.06F * onC), Ui.a(acc, 0.0F));
            }
        }
        int border = Ui.mix(LINE, Ui.a(acc, 0.25F), onC);
        border = Ui.mix(border, Ui.a(acc, 0.4F), hv);
        this.ui.stroke(x, y, w, h, R_CARD, border, 1);
        if (style == UiStyle.TILT && hv > 0.01F) {
            // the rim lights up next to the cursor
            this.ui.clip(this.mouseX - 70.0F, this.mouseY - 70.0F, 140.0F, 140.0F);
            this.ui.stroke(x, y, w, h, R_CARD, Ui.a(acc, 0.95F * hv), Math.max(1, Math.round(1.5F * this.ui.u)));
            this.ui.unclip();
        }
        if (style == UiStyle.PRESETS) {
            Long fa = this.flashAt.get(m);
            float ft = fa == null ? 1.0F : (System.currentTimeMillis() - fa) / 650.0F;
            if (ft < 1.0F) {
                int pc = this.lastPreset >= 0 ? PRESET_COLORS[this.lastPreset] : acc;
                float fk = 1.0F - ft;
                this.ui.glow(x, y, w, h, R_CARD, pc, 12.0F, 0.5F * fk);
                this.ui.rect(x, y, w, h, R_CARD, Ui.a(pc, 0.22F * fk));
            }
        }
        // name + description
        float textW = w - 32.0F - 34.0F - 14.0F - 28.0F - 14.0F - 30.0F;
        this.ui.text(Ui.F.S14, this.ui.fit(Ui.F.S14, Lang.t(m.name), textW), x + 16.0F, y + 27.5F, TEXT);
        this.ui.text(Ui.F.R11, this.ui.fit(Ui.F.R11, Lang.t(m.description), textW), x + 16.0F, y + 46.0F, DIM);
        this.hit(Kind.ROW, x, y, w - 16.0F - 34.0F - 8.0F, 63.0F, m, 0, true);
        // chevron
        float chx = x + w - 16.0F - 34.0F - 14.0F - 28.0F;
        boolean chHover = this.over(chx, y + 17.5F, 28.0F, 28.0F);
        if (chHover) {
            this.ui.rect(chx, y + 17.5F, 28.0F, 28.0F, 7.0F, Ui.rgb(HOVER, 0.06F));
        }
        this.chevron(chx + 14.0F, y + 31.5F, op, ICON);
        // favourite star: gold when pinned, otherwise only shows while the card is hovered
        float stx = chx - 30.0F;
        boolean stHover = this.over(stx, y + 17.5F, 28.0F, 28.0F);
        float fav = this.approach(key + "_fav", m.favorite, 12.0F);
        float starA = Math.max(fav, hv * 0.8F);
        if (starA > 0.01F) {
            if (stHover) {
                this.ui.rect(stx, y + 17.5F, 28.0F, 28.0F, 7.0F, Ui.rgb(HOVER, 0.06F));
            }
            if (fav > 0.01F) {
                this.ui.glow(stx + 8.0F, y + 25.5F, 12.0F, 12.0F, 6.0F, GOLD, 6.0F, 0.35F * fav);
            }
            this.drawIcon("STYLE", stx + 14.0F, y + 31.5F, Ui.a(Ui.mix(stHover ? BRIGHT : MUTED, GOLD, fav), starA));
        }
        this.hit(Kind.STAR, stx, y + 17.5F, 28.0F, 28.0F, m, 0, true);
        if (stHover) {
            this.hoverTip = Lang.t(m.favorite ? "Remove from Favourites" : "Add to Favourites");
        }
        // switch
        float swx = x + w - 16.0F - 34.0F;
        this.toggle(swx, y + 22.5F, 34.0F, 18.0F, on);
        this.hit(Kind.ROW_TOGGLE, swx - 6.0F, y + 14.0F, 46.0F, 35.0F, m, 0, true);
        if (hover && this.mouseY < y + 63.0F && !stHover) {
            this.hoverTip = "";
        }
        // ALL OFF wave flash
        float f = this.cardFx(m, fxT);
        if (f > 0.01F) {
            this.ui.rect(x, y, w, h, 10.0F, Ui.a(this.fxRestore ? acc : 0xFFFFFFFF, (this.fxRestore ? 0.28F : 0.22F) * f));
            if (this.fxRestore) {
                this.ui.glow(x, y, w, h, 10.0F, acc, 10.0F, 0.45F * f);
            }
        } else if (f < -0.01F) {
            this.ui.rect(x, y, w, h, 10.0F, Ui.rgb(0x02030A, 0.6F * -f));
        }
        // drawer
        if (op > 0.01F) {
            float dTop = y + 63.0F;
            float visH = drawerH * op;
            float clipTop = Math.max(dTop, this.viewTop);
            float clipBottom = Math.min(dTop + visH, this.viewBottom);
            if (clipBottom > clipTop) {
                this.ui.clip(x, clipTop, w, clipBottom - clipTop);
                float aSaved = this.ui.alpha;
                this.ui.alpha = aSaved * op;
                this.ui.rect(x + 16.0F, dTop, w - 32.0F, 1.0F, 0.0F, DIVLINE);
                float ry = dTop + 14.0F;
                for (Setting<?> s : m.settings) {
                    this.settingRow(s, x + 16.0F, ry, w - 32.0F, isOpen);
                    ry += 34.0F;
                }
                this.bindRow(m, x + 16.0F, ry, w - 32.0F, isOpen);
                this.ui.alpha = aSaved;
                this.ui.unclip();
            }
        }
        this.ui.oy = 0.0F;
        this.ui.ox = 0.0F;
        this.ui.alpha = savedA;
        return h;
    }

    // ------------------------------------------------------------------ settings / theme views

    interface Pref {
    }

    record PrefBool(String name, String desc, BooleanSupplier get, Runnable flip) implements Pref {
    }

    record PrefChoice(String name, String desc, Supplier<String> get, Runnable next) implements Pref {
    }

    record PrefSlider(String name, String desc, float min, float max, Supplier<Float> get, Consumer<Float> set, String unit) implements Pref {
    }

    record PrefAction(String name, String desc, String button, Runnable run) implements Pref {
    }

    List<Pref> prefs() {
        List<Pref> list = new ArrayList<>();
        if (view == View.SETTINGS) {
            list.add(new PrefChoice("Language", "Language of the menus and messages", () -> Lang.current() == Lang.Language.FRENCH ? "Français" : "English", () -> {
                Lang.cycle();
                Config.save();
            }));
            list.add(new PrefChoice("Menu size", "Size of this menu on your screen", () -> Lang.t(SIZE_NAMES[sizeIndex()]), () -> {
                scale = SIZES[(sizeIndex() + 1) % SIZES.length];
                Config.save();
            }));
            for (String[] b : new String[][]{
                {"Menu animations", "Everything in the menu moves smoothly (off: instant)"},
                {"Interface sounds", "Soft clicks and swooshes in the menu"},
                {"Toggle sounds", "A rising note when a module switches on, a falling one when it switches off"},
                {"Custom cursor", "A neon mouse pointer in the menu"}
            }) {
                Setting.Bool s = interfaceBool(b[0]);
                if (s != null) {
                    list.add(new PrefBool(b[0], b[1], () -> (Boolean)s.get(), () -> {
                        s.set(!(Boolean)s.get());
                        Config.save();
                    }));
                }
            }
            list.add(new PrefBool("Safeguards", "Self-protection checks in Auto Sell, Anchor Aura and Crystal Aura", Safety::isOn, () -> {
                Safety.set(!Safety.isOn());
                Config.save();
                this.toast(Lang.t(Safety.isOn() ? "Safeguards ON" : "Safeguards OFF: be careful"));
            }));
            list.add(new PrefBool("Module list", "List the modules that are on, at the top right of the screen", () -> Modules.moduleList.isActive(), () -> {
                Modules.moduleList.toggle();
                Config.save();
            }));
            list.add(new PrefAction("HUD layout", "Drag, resize and snap every HUD element on screen", Lang.t("Edit"),
                () -> this.minecraft.setScreen(new HudEditorScreen(this))));
            Setting.Bool auto = interfaceBool("Auto update");
            if (auto != null) {
                list.add(new PrefBool("Auto update", "Install a newer ZenClient from the update folder when you close the game", () -> (Boolean)auto.get(), () -> {
                    auto.set(!(Boolean)auto.get());
                    Config.save();
                }));
            }
            list.add(new PrefAction("Updates", Lang.f("You run V%d. Looks in the update folder for a newer jar", fr.allan.zenclient.util.Updater.currentRelease()), Lang.t("Check now"), () -> {
                fr.allan.zenclient.util.Updater.checkAsync();
                this.toast(Lang.t("Checking the update folder... the answer shows in chat"));
            }));
            list.add(new PrefAction("Reload", "Reload ZenClient's files (themes, lists, waypoints)", Lang.t("Reload"), () -> {
                ZenClient.reloadAll();
                this.toast(Lang.t("Reloaded"));
            }));
        } else {
            Theme t = ThemeManager.current();
            list.add(new PrefChoice("Interface style", "The whole look of this menu: click to try the next style", () -> Lang.t(style.label), () -> {
                setStyle(UiStyle.values()[(style.ordinal() + 1) % UiStyle.values().length]);
                this.pillCat = Float.NaN;
                this.pillGen = Float.NaN;
                this.changed();
                this.toast(Lang.t("Interface style") + ": " + Lang.t(style.label));
            }));
            list.add(new PrefSlider("Panel opacity", "How much of the game shows through the menu", 60.0F, 100.0F,
                () -> (t.panel >>> 24) / 255.0F * 100.0F, v -> {
                    t.panel = Math.round(v / 100.0F * 255.0F) << 24 | t.panel & 0xFFFFFF;
                }, "%"));
            list.add(new PrefChoice("Theme preset", "Switch between the saved themes", () -> ThemeManager.current().name, ThemeManager::cycle));
            list.add(new PrefAction("Edit colours", "Change every colour of the current theme", Lang.t("Open"), () -> this.minecraft.setScreen(new ThemeEditorScreen(this))));
        }
        return list;
    }

    static int sizeIndex() {
        int best = 1;
        for (int i = 0; i < SIZES.length; i++) {
            if (Math.abs(SIZES[i] - scale) < Math.abs(SIZES[best] - scale)) {
                best = i;
            }
        }
        return best;
    }

    void drawPrefs(float x, float top, float w, float bottom) {
        int acc = this.accent();
        float y0 = this.beginScroll(x, top, w, bottom);
        float y = y0 + 4.0F;
        int i = 0;
        if (view == View.THEME) {
            float in = this.enter(0);
            float sa = this.ui.alpha;
            this.ui.alpha = sa * in;
            this.ui.oy = (1.0F - in) * 10.0F;
            this.ui.box(x, y, w, 116.0F, 10.0F, BASE, LINE);
            this.ui.text(Ui.F.S14, Lang.t("Accent colour"), x + 16.0F, y + 27.5F, TEXT);
            this.ui.text(Ui.F.R11, Lang.t("Used for highlights, switches, sliders and the glow"), x + 16.0F, y + 46.0F, DIM);
            for (int s = 0; s < SWATCHES.length; s++) {
                float sx = x + 16.0F + s * 44.0F;
                float sy = y + 64.0F;
                boolean sel = (ThemeManager.current().accent | 0xFF000000) == SWATCHES[s];
                float a = this.approach("sw" + s, sel, 12.0F);
                boolean hv = this.over(sx, sy, 34.0F, 34.0F);
                float grow = this.approach("swh" + s, hv, 16.0F);
                float r = 17.0F + 1.4F * a + 1.0F * grow;
                if (a > 0.01F) {
                    this.ui.glow(sx + 17.0F - r, sy + 17.0F - r, r * 2.0F, r * 2.0F, r, SWATCHES[s], 10.0F, 0.6F * a);
                    this.ui.circle(sx + 17.0F, sy + 17.0F, r + 4.0F * a, Ui.a(SWATCHES[s], 0.25F * a));
                    this.ui.circle(sx + 17.0F, sy + 17.0F, r + 2.0F * a, Ui.a(0xFFFFFFFF, a));
                }
                this.ui.circle(sx + 17.0F, sy + 17.0F, r, SWATCHES[s]);
                this.hit(Kind.SWATCH, sx, sy, 34.0F, 34.0F, null, s, true);
                if (hv) {
                    this.hoverTip = Lang.t(SWATCH_NAMES[s]);
                }
            }
            this.ui.alpha = sa;
            this.ui.oy = 0.0F;
            y += 124.0F;
            i = 1;
        }
        List<Pref> prefs = this.prefs();
        for (int p = 0; p < prefs.size(); p++) {
            Pref pref = prefs.get(p);
            float in = this.enter(i + p);
            float sa = this.ui.alpha;
            this.ui.alpha = sa * in;
            this.ui.oy = (1.0F - in) * 10.0F;
            boolean hover = this.over(x, y, w, 63.0F);
            float hv = this.approach("pref" + view + p, hover, 14.0F);
            this.ui.oy -= hv;
            this.ui.box(x, y, w, 63.0F, 10.0F, BASE, Ui.mix(LINE, Ui.a(acc, 0.4F), hv));
            String name;
            String desc;
            float right = x + w - 16.0F;
            float midY = y + 31.5F;
            if (pref instanceof PrefBool b) {
                name = b.name();
                desc = b.desc();
                this.toggle(right - 34.0F, midY - 9.0F, 34.0F, 18.0F, this.spring("pb_" + name, b.get().getAsBoolean()));
                this.hit(Kind.PREF, x, y, w, 63.0F, pref, 0, true);
            } else if (pref instanceof PrefChoice c) {
                name = c.name();
                desc = c.desc();
                String v = c.get().get();
                float cw = this.ui.width(Ui.F.S11, v) + 24.0F;
                this.ui.box(right - cw, midY - 13.0F, cw, 26.0F, 7.0F, Ui.a(acc, 0.1F + 0.08F * hv), Ui.a(acc, 0.25F + 0.3F * hv));
                this.ui.text(Ui.F.S11, v, right - cw + 12.0F, midY + 4.0F, acc);
                this.hit(Kind.PREF, x, y, w, 63.0F, pref, 0, true);
            } else if (pref instanceof PrefSlider s) {
                name = s.name();
                desc = s.desc();
                float v = s.get().get();
                String vt = Math.round(v) + s.unit();
                this.ui.textRight(Ui.F.S11, vt, right, midY + 4.0F, acc);
                float tR = right - 62.0F;
                float tL = tR - 180.0F;
                this.slider(tL, tR, midY, (v - s.min()) / (s.max() - s.min()), "ps_" + name, hover);
                this.sliderBounds.put("pref:" + name, new float[]{tL, tR});
                this.hit(Kind.PREF_SLIDER, tL - 8.0F, y, tR - tL + 16.0F, 63.0F, pref, 0, true);
            } else {
                PrefAction a = (PrefAction)pref;
                name = a.name();
                desc = a.desc();
                float cw = this.ui.width(Ui.F.S11, a.button()) + 28.0F;
                this.ui.box(right - cw, midY - 14.0F, cw, 28.0F, 7.0F, Ui.a(acc, 0.12F + 0.1F * hv), Ui.a(acc, 0.3F + 0.3F * hv));
                this.ui.text(Ui.F.S11, a.button(), right - cw + 14.0F, midY + 4.0F, acc);
                this.hit(Kind.PREF, x, y, w, 63.0F, pref, 0, true);
            }
            this.ui.text(Ui.F.S14, Lang.t(name), x + 16.0F, y + 27.5F, TEXT);
            this.ui.text(Ui.F.R11, this.ui.fit(Ui.F.R11, Lang.t(desc), w - 300.0F), x + 16.0F, y + 46.0F, DIM);
            this.ui.alpha = sa;
            this.ui.oy = 0.0F;
            y += 71.0F;
        }
        this.endScroll(x, w, y - y0 + 8.0F);
    }

    // ------------------------------------------------------------------ configs

    void inputBox(float x, float y, float w, String value, String placeholder, Field field, Kind kind) {
        int acc = this.accent();
        boolean focused = this.focus == field;
        float f = this.approach("in_" + field, focused, 12.0F);
        if (f > 0.01F) {
            this.ui.glow(x, y, w, 36.0F, 8.0F, acc, 8.0F, 0.2F * f);
        }
        this.ui.box(x, y, w, 36.0F, 8.0F, FIELD, Ui.mix(FIELD_LINE, Ui.a(acc, 0.6F), f));
        if (value.isEmpty()) {
            this.ui.text(Ui.F.R12, placeholder, x + 12.0F, y + 22.5F, PLACE);
        } else {
            this.ui.text(Ui.F.R12, this.ui.fit(Ui.F.R12, value, w - 24.0F), x + 12.0F, y + 22.5F, TEXT);
        }
        if (focused && System.currentTimeMillis() / 500L % 2L == 0L) {
            float cx = x + 13.0F + this.ui.width(Ui.F.R12, value);
            this.ui.rect(cx, y + 10.0F, 1.0F, 16.0F, 0.0F, acc);
        }
        this.hit(kind, x, y, w, 36.0F, null, 0, false);
    }

    void primaryButton(float x, float y, String label, Kind kind) {
        int acc = this.accent();
        float w = this.ui.width(Ui.F.S11, label) + 32.0F;
        boolean hv = this.over(x, y, w, 36.0F);
        float a = this.approach("pb_" + label, hv, 14.0F);
        this.ui.glow(x, y, w, 36.0F, 8.0F, acc, 10.0F, 0.3F + 0.2F * a);
        this.ui.rect(x, y, w, 36.0F, 8.0F, Ui.mix(acc, 0xFFFFFFFF, 0.15F * a));
        this.ui.text(Ui.F.S11, label, x + 16.0F, y + 22.5F, ONACC);
        this.hit(kind, x, y, w, 36.0F, null, 0, false);
    }

    float primaryWidth(String label) {
        return this.ui.width(Ui.F.S11, label) + 32.0F;
    }

    void drawConfigs(float x, float top, float w, float bottom) {
        int acc = this.accent();
        String save = Lang.t("Save current");
        String[] share = {Lang.t("Copy code"), Lang.t("Paste code")};
        Kind[] shareKinds = {Kind.CONFIG_COPY, Kind.CONFIG_PASTE};
        String[] shareTips = {"Copy your whole setup as a code to send to a friend", "Apply a config code a friend sent you (from the clipboard)"};
        float bw = this.primaryWidth(save);
        float sw0 = this.ui.width(Ui.F.S11, share[0]) + 28.0F;
        float sw1 = this.ui.width(Ui.F.S11, share[1]) + 28.0F;
        this.inputBox(x, top, w - bw - sw0 - sw1 - 24.0F, this.configName, Lang.t("Name a new config"), Field.CONFIG, Kind.INPUT_CONFIG);
        this.primaryButton(x + w - bw - sw0 - sw1 - 16.0F, top, save, Kind.CONFIG_SAVE);
        float mx = x + w - sw0 - sw1 - 8.0F;
        for (int i = 0; i < 2; i++) {
            float mw = i == 0 ? sw0 : sw1;
            boolean mh = this.over(mx, top, mw, 36.0F);
            float a = this.approach("share" + i, mh, 14.0F);
            this.ui.box(mx, top, mw, 36.0F, 8.0F, Ui.a(acc, 0.1F + 0.1F * a), Ui.a(acc, 0.3F + 0.25F * a));
            this.ui.text(Ui.F.S11, share[i], mx + 14.0F, top + 22.5F, acc);
            this.hit(shareKinds[i], mx, top, mw, 36.0F, null, i, false);
            if (mh) {
                this.hoverTip = Lang.t(shareTips[i]);
            }
            mx += mw + 8.0F;
        }

        List<String> names = this.profiles();
        float y0 = this.beginScroll(x, top + 48.0F, w, bottom);
        float y = y0 + 2.0F;
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            boolean active = name.equals(activeProfile);
            float in = this.enter(i);
            float sa = this.ui.alpha;
            this.ui.alpha = sa * in;
            this.ui.oy = (1.0F - in) * 10.0F;
            boolean hover = this.over(x, y, w, 60.0F);
            float hv = this.approach("cfg_" + name, hover, 14.0F);
            this.ui.oy -= hv;
            float on = this.approach("cfga_" + name, active, 10.0F);
            this.ui.rect(x, y, w, 60.0F, 10.0F, Ui.mix(BASE, Ui.mix(BASE, acc, 0.07F), on));
            this.ui.stroke(x, y, w, 60.0F, 10.0F, Ui.mix(Ui.mix(LINE, Ui.a(acc, 0.25F), on), Ui.a(acc, 0.4F), hv), 1);
            this.drawIcon("CONFIGS", x + 26.0F, y + 30.0F, Ui.mix(ICON, acc, on));
            this.ui.text(Ui.F.S14, this.ui.fit(Ui.F.S14, name, w - 280.0F), x + 46.0F, y + 26.0F, TEXT);
            this.ui.text(Ui.F.R11, Lang.t(active ? "Loaded this session" : "Saved config"), x + 46.0F, y + 44.0F, DIM);
            float right = x + w - 14.0F;
            // delete
            boolean dh = this.over(right - 32.0F, y + 14.0F, 32.0F, 32.0F);
            if (dh) {
                this.ui.rect(right - 32.0F, y + 14.0F, 32.0F, 32.0F, 8.0F, Ui.rgb(0xFF6E5A, 0.14F));
            }
            int dc = dh ? CORAL_TEXT : SOFT;
            this.ui.icon("TRASH", right - 16.0F, y + 30.0F, 15.0F, dc, 0.0F);
            this.hit(Kind.CONFIG_DELETE, right - 32.0F, y + 14.0F, 32.0F, 32.0F, name, 0, true);
            // load
            String load = Lang.t("Load");
            float lw = this.ui.width(Ui.F.S11, load) + 28.0F;
            float lx = right - 40.0F - lw;
            boolean lh = this.over(lx, y + 15.0F, lw, 30.0F);
            this.ui.box(lx, y + 15.0F, lw, 30.0F, 7.0F, Ui.a(acc, lh ? 0.22F : 0.1F), Ui.a(acc, lh ? 0.6F : 0.25F));
            this.ui.text(Ui.F.S11, load, lx + 14.0F, y + 34.0F, acc);
            this.hit(Kind.CONFIG_LOAD, lx, y + 15.0F, lw, 30.0F, name, 0, true);
            if (active) {
                String tag = Lang.t("Active");
                float tw = this.ui.width(Ui.F.S10, tag) + 18.0F;
                float tx = lx - 10.0F - tw;
                this.ui.box(tx, y + 19.0F, tw, 22.0F, 11.0F, Ui.a(acc, 0.12F), Ui.a(acc, 0.3F));
                this.ui.text(Ui.F.S10, tag, tx + 9.0F, y + 33.5F, acc);
            }
            this.ui.alpha = sa;
            this.ui.oy = 0.0F;
            y += 68.0F;
        }
        if (names.isEmpty()) {
            this.ui.text(Ui.F.R12, Lang.t("No config saved yet. Name one above and press Save current."), x, y0 + 20.0F, SUB);
        }
        this.endScroll(x, w, y - y0 + 8.0F);
    }

    // ------------------------------------------------------------------ friends

    void drawFriends(float x, float top, float w, float bottom) {
        int acc = this.accent();
        String add = Lang.t("Add friend");
        float bw = this.primaryWidth(add);
        this.inputBox(x, top, w - bw - 8.0F, this.friendName, Lang.t("Player name"), Field.FRIEND, Kind.INPUT_FRIEND);
        this.primaryButton(x + w - bw, top, add, Kind.FRIEND_ADD);
        List<String> names = Friends.list();
        float y0 = this.beginScroll(x, top + 48.0F, w, bottom);
        float colW = (w - 8.0F) / 2.0F;
        float y = y0 + 2.0F;
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            float fx = x + (i % 2) * (colW + 8.0F);
            float fy = y + (i / 2) * 66.0F;
            float in = this.enter(i);
            float sa = this.ui.alpha;
            this.ui.alpha = sa * in;
            this.ui.oy = (1.0F - in) * 10.0F;
            boolean hover = this.over(fx, fy, colW, 58.0F);
            float hv = this.approach("fr_" + name, hover, 14.0F);
            this.ui.oy -= hv;
            this.ui.box(fx, fy, colW, 58.0F, 10.0F, BASE, Ui.mix(LINE, Ui.a(acc, 0.4F), hv));
            this.ui.rect(fx + 14.0F, fy + 12.0F, 34.0F, 34.0F, 9.0F, Friends.COLOR);
            this.ui.vgrad(fx + 14.0F, fy + 29.0F, 34.0F, 15.0F, Ui.a(acc, 0.0F), Ui.a(acc, 0.6F));
            this.ui.textCenter(Ui.F.B15, name.substring(0, 1).toUpperCase(Locale.ROOT), fx + 31.0F, fy + 34.5F, 0xFF07131C);
            this.ui.text(Ui.F.S14, this.ui.fit(Ui.F.S14, name, colW - 110.0F), fx + 60.0F, fy + 25.0F, TEXT);
            this.ui.text(Ui.F.R11, Lang.t("Never targeted · green in Player ESP"), fx + 60.0F, fy + 42.0F, DIM);
            boolean xh = this.over(fx + colW - 42.0F, fy + 14.0F, 30.0F, 30.0F);
            if (xh) {
                this.ui.rect(fx + colW - 42.0F, fy + 14.0F, 30.0F, 30.0F, 8.0F, Ui.rgb(HOVER, 0.07F));
            }
            int xc = xh ? BRIGHT : SOFT;
            this.ui.icon("CLOSE", fx + colW - 27.0F, fy + 29.0F, 14.0F, xc, 0.0F);
            this.hit(Kind.FRIEND_REMOVE, fx + colW - 42.0F, fy + 14.0F, 30.0F, 30.0F, name, 0, true);
            this.ui.alpha = sa;
            this.ui.oy = 0.0F;
        }
        if (names.isEmpty()) {
            this.ui.text(Ui.F.R12, Lang.t("No friends yet. Add one above, or type /friend add <name> in chat."), x, y0 + 20.0F, SUB);
        }
        this.endScroll(x, w, ((names.size() + 1) / 2) * 66.0F + 10.0F);
    }

    // ------------------------------------------------------------------ keybinds

    void drawKeybinds(float x, float top, float w, float bottom) {
        int acc = this.accent();
        float y0 = this.beginScroll(x, top, w, bottom);
        float colW = (w - 8.0F) / 2.0F;
        float y = y0 + 4.0F;
        List<Module> all = new ArrayList<>();
        for (Category c : Category.values()) {
            all.addAll(Modules.in(c));
        }
        for (int i = 0; i < all.size(); i++) {
            Module m = all.get(i);
            float kx = x + (i % 2) * (colW + 8.0F);
            float ky = y + (i / 2) * 56.0F;
            if (!this.inView(ky, 48.0F)) {
                continue;
            }
            float in = this.enter(i);
            float sa = this.ui.alpha;
            this.ui.alpha = sa * in;
            this.ui.oy = (1.0F - in) * 10.0F;
            boolean bound = m.keybind >= 0;
            boolean hover = this.over(kx, ky, colW, 48.0F);
            float hv = this.approach("kb_" + m.name, hover, 14.0F);
            this.ui.oy -= hv;
            this.ui.rect(kx, ky, colW, 48.0F, 10.0F, Ui.mix(BASE, Ui.mix(BASE, acc, 0.06F), bound ? 1.0F : 0.0F));
            this.ui.stroke(kx, ky, colW, 48.0F, 10.0F, Ui.mix(bound ? Ui.a(acc, 0.25F) : LINE, Ui.a(acc, 0.4F), hv), 1);
            this.ui.text(Ui.F.S11, this.ui.fit(Ui.F.S11, Lang.t(m.name), colW - 150.0F), kx + 14.0F, ky + 21.0F, TEXT);
            this.ui.text(Ui.F.R11, Lang.t(m.category.title), kx + 14.0F, ky + 37.0F, DIM);
            boolean waiting = this.binding == m;
            String key = waiting ? Lang.t("Press a key...") : (bound ? keyLabel(m) : Lang.t("None"));
            this.keyChip(this.ui.fit(Ui.F.S11, key, 120.0F), kx + colW - 12.0F, ky + 12.0F, waiting, bound, true, m);
            this.ui.alpha = sa;
            this.ui.oy = 0.0F;
        }
        this.endScroll(x, w, ((all.size() + 1) / 2) * 56.0F + 10.0F);
    }

    // ------------------------------------------------------------------ overlays

    void drawToast(long now) {
        if (this.toast.isEmpty()) {
            return;
        }
        float t = (now - this.toastAt) / 1900.0F;
        if (t >= 1.0F) {
            this.toast = "";
            return;
        }
        float a = t < 0.12F ? t / 0.12F : (t > 0.8F ? (1.0F - t) / 0.2F : 1.0F);
        float lift = t < 0.12F ? (1.0F - t / 0.12F) * 10.0F : 0.0F;
        int acc = this.accent();
        float tw = this.ui.width(Ui.F.S11, this.toast) + 32.0F;
        float tx = this.px0 + 12.0F + NAV_W + 12.0F + (PW - 24.0F - NAV_W - 12.0F - tw) / 2.0F;
        float ty = this.py0 + PH - 54.0F + lift;
        float sa = this.ui.alpha;
        this.ui.alpha = sa * a;
        this.ui.glow(tx, ty, tw, 34.0F, 9.0F, acc, 12.0F, 0.3F);
        this.ui.box(tx, ty, tw, 34.0F, 9.0F, TOASTBG, Ui.a(acc, 0.35F));
        this.ui.text(Ui.F.S11, this.toast, tx + 16.0F, ty + 21.5F, TEXT);
        this.ui.alpha = sa;
    }

    void drawTooltip(long now) {
        if (!this.hoverTip.equals(this.lastTip)) {
            this.lastTip = this.hoverTip;
            this.tipSince = now;
        }
        if (this.hoverTip.isEmpty() || now - this.tipSince < 380L) {
            return;
        }
        float a = Math.min(1.0F, (now - this.tipSince - 380L) / 150.0F);
        List<String> lines = this.wrap(this.hoverTip, 300.0F);
        float w = 0.0F;
        for (String l : lines) {
            w = Math.max(w, this.ui.width(Ui.F.R11, l));
        }
        w += 22.0F;
        float h = lines.size() * 15.0F + 14.0F;
        float x = Math.min(this.mouseX + 14.0F, this.px0 + PW - w - 4.0F);
        float y = this.mouseY + 18.0F;
        if (y + h > this.py0 + PH) {
            y = this.mouseY - h - 8.0F;
        }
        this.ui.alpha = a;
        this.ui.glow(x, y, w, h, 8.0F, 0xFF000000, 10.0F, 0.4F);
        this.ui.box(x, y, w, h, 8.0F, TIPBG, Ui.a(this.accent(), 0.3F));
        for (int i = 0; i < lines.size(); i++) {
            this.ui.text(Ui.F.R11, lines.get(i), x + 11.0F, y + 18.0F + i * 15.0F, TIPTEXT);
        }
        this.ui.alpha = 1.0F;
    }

    public static void switchAll() {
        if (switchedOff.isEmpty()) {
            for (Module m : Modules.ALL) {
                if (m.isActive() && m != Modules.interfaceModule) { // the menu's own look stays
                    switchedOff.add(m);
                    m.setActive(false);
                }
            }
        } else {
            for (Module m : switchedOff) {
                m.setActive(true);
            }
            switchedOff.clear();
        }
        Config.save();
    }

    void allOff(float bx, float by) {
        boolean restore = !switchedOff.isEmpty();
        List<Module> visible = this.visibleModules();
        this.fxOrder.clear();
        for (int i = 0; i < visible.size(); i++) {
            this.fxOrder.put(visible.get(i), i);
        }
        this.fxChanged.clear();
        if (restore) {
            this.fxChanged.addAll(switchedOff);
        } else {
            Modules.ALL.stream().filter(m -> m.isActive() && m != Modules.interfaceModule).forEach(this.fxChanged::add);
        }
        switchAll();
        this.fxStart = System.currentTimeMillis();
        this.fxRestore = restore;
        this.fxX = bx;
        this.fxY = by;
        this.toast(Lang.t(restore ? "Modules restored" : "All modules off. RESTORE brings them back"));
        if (settingOn("Toggle sounds")) {
            ZenSounds.play(restore ? ZenSounds.TOGGLE_ON : ZenSounds.TOGGLE_OFF, 0.55F);
        }
    }

    // ================================================================== input

    float designX(double guiX) {
        return (float)(guiX * this.minecraft.getWindow().getGuiScale() / this.ui.u);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        float mx = this.designX(event.x());
        float my = this.designX(event.y());
        int button = event.button();
        if (this.binding != null) {
            this.binding = null;
        }
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            Hit h = this.hits.get(i);
            if (mx >= h.x1() && mx < h.x2() && my >= h.y1() && my < h.y2()) {
                if (h.kind() != Kind.SEARCH && h.kind() != Kind.INPUT_CONFIG && h.kind() != Kind.INPUT_FRIEND) {
                    this.focus = Field.NONE;
                }
                this.handle(h, button, mx);
                return true;
            }
        }
        this.focus = Field.NONE;
        return super.mouseClicked(event, doubleClick);
    }

    void handle(Hit h, int button, float mx) {
        switch (h.kind()) {
            case NAV_CAT -> {
                tab = (Category)h.ref();
                if (chip >= 2) {
                    chip = 0; // Favourites / Recent span every category: picking one goes back to it
                }
                this.query = "";
                view = View.MODULES;
                this.changed();
                sound(ZenSounds.CLICK);
            }
            case NAV_GEN -> {
                this.query = "";
                this.go((View)h.ref());
            }
            case SEARCH -> this.focus = Field.SEARCH;
            case CHIP -> {
                if (chip != h.index()) {
                    chip = h.index();
                    this.changed();
                }
                sound(ZenSounds.CLICK);
            }
            case VIEW_MODE -> {
                boolean grid = h.index() == 1;
                if (Config.listView != grid) {
                    Config.listView = grid;
                    Config.save();
                    this.changed();
                }
                sound(ZenSounds.CLICK);
            }
            case ALL_OFF -> {
                if (button == 0) {
                    this.allOff((h.x1() + h.x2()) / 2.0F, (h.y1() + h.y2()) / 2.0F);
                }
            }
            case ROW -> {
                Module m = (Module)h.ref();
                if (button == 2) {
                    this.binding = m;
                } else if (button == 1) {
                    this.toggleModule(m);
                } else {
                    openModule = m.name.equals(openModule) ? null : m.name;
                    sound(ZenSounds.CLICK);
                }
            }
            case ROW_TOGGLE -> {
                if (button == 0) {
                    this.toggleModule((Module)h.ref());
                }
            }
            case SET_SLIDER -> {
                Setting.Number n = (Setting.Number)h.ref();
                if (button == 1) {
                    n.reset();
                    Config.save();
                } else if (button == 0) {
                    float[] b = this.sliderBounds.get(n);
                    if (b != null) {
                        this.sliding = n;
                        this.slideL = b[0];
                        this.slideR = b[1];
                        this.slideTo(mx);
                    }
                }
            }
            case SET_TYPE -> {
                if (button == 1) {
                    ((Setting<?>)h.ref()).reset();
                    Config.save();
                } else {
                    this.minecraft.setScreen(new TextEditScreen(this, (Setting.Number)h.ref()));
                }
            }
            case SET_CLICK -> this.clickSetting((Setting<?>)h.ref(), button);
            case BIND -> {
                Module m = (Module)h.ref();
                if (button == 1) {
                    m.keybind = -1;
                    m.keyMods = 0;
                    Config.save();
                } else {
                    this.binding = m;
                }
            }
            case PREF -> {
                Object p = h.ref();
                if (p instanceof PrefBool b) {
                    b.flip().run();
                } else if (p instanceof PrefChoice c) {
                    c.next().run();
                } else if (p instanceof PrefAction a) {
                    a.run().run();
                }
                sound(ZenSounds.CLICK);
            }
            case PREF_SLIDER -> {
                this.prefSliding = (PrefSlider)h.ref();
                this.slidePref(mx);
            }
            case SWATCH -> {
                Theme t = ThemeManager.current();
                t.accent = SWATCHES[h.index()];
                t.accent2 = Ui.mix(SWATCHES[h.index()], 0xFFFFFFFF, 0.45F);
                t.hover = 0x14000000 | t.accent & 0xFFFFFF;
                ThemeManager.saveCurrent();
                Config.save();
                sound(ZenSounds.CLICK);
            }
            case INPUT_CONFIG -> this.focus = Field.CONFIG;
            case INPUT_FRIEND -> this.focus = Field.FRIEND;
            case CONFIG_SAVE -> this.saveConfig();
            case CONFIG_MORE -> this.minecraft.setScreen(new ProfilesScreen(this));
            case CONFIG_COPY -> {
                String code = Profiles.shareCode();
                this.minecraft.keyboardHandler.setClipboard(code);
                this.toast(code.isEmpty() ? Lang.t("Could not make a code") : Lang.t("Config code copied: paste it to a friend"));
                sound(ZenSounds.CLICK);
            }
            case CONFIG_PASTE -> {
                boolean ok = Profiles.applyShareCode(this.minecraft.keyboardHandler.getClipboard());
                this.toast(Lang.t(ok ? "Config code applied" : "No config code in the clipboard (they start with ZEN1:)"));
                sound(ZenSounds.CLICK);
            }
            case STAR -> {
                Module m = (Module)h.ref();
                m.favorite = !m.favorite;
                Config.save();
                this.toast(Lang.t(m.name) + ": " + Lang.t(m.favorite ? "added to Favourites" : "removed from Favourites"));
                sound(ZenSounds.CLICK);
            }
            case CONFIG_LOAD -> {
                String name = (String)h.ref();
                if (Profiles.load(name)) {
                    activeProfile = name;
                    this.toast(Lang.t("Loaded") + " " + name);
                } else {
                    this.toast(Lang.t("Could not load") + " " + name);
                }
            }
            case CONFIG_DELETE -> {
                String name = (String)h.ref();
                Profiles.delete(name);
                this.refreshProfiles();
                if (name.equals(activeProfile)) {
                    activeProfile = "";
                }
                this.toast(Lang.t("Deleted") + " " + name);
            }
            case PRESET -> {
                if (button == 0) {
                    this.loadPreset(h.index());
                }
            }
            case FOCUS_PICK -> {
                Module m = (Module)h.ref();
                if (button == 1) {
                    this.toggleModule(m);
                } else if (button == 2) {
                    this.binding = m;
                } else {
                    this.setFocus(m, h.index());
                    sound(ZenSounds.CLICK);
                }
            }
            case FRIEND_ADD -> this.addFriend();
            case FRIEND_REMOVE -> {
                Friends.remove((String)h.ref());
                sound(ZenSounds.CLICK);
            }
        }
    }

    void toggleModule(Module m) {
        m.toggle();
        this.lastToggle = Lang.t(m.name) + " " + Lang.t(m.isActive() ? "on" : "off");
        this.lastToggleAt = System.currentTimeMillis();
        Config.save();
        if (settingOn("Toggle sounds")) {
            ZenSounds.play(m.isActive() ? ZenSounds.TOGGLE_ON : ZenSounds.TOGGLE_OFF, 0.4F);
        }
    }

    void clickSetting(Setting<?> s, int button) {
        if (button == 1) {
            s.reset();
        } else if (button == 0) {
            if (s instanceof Setting.BlockList list) {
                this.minecraft.setScreen(new BlockPickerScreen(this, list));
            } else if (s instanceof Setting.Text text) {
                this.minecraft.setScreen(new TextEditScreen(this, text));
            } else if (s instanceof Setting.Action action) {
                action.run();
            } else if (s instanceof Setting.Bool b) {
                b.set(!(Boolean)b.get());
            } else if (s instanceof Setting.Choice<?> c) {
                c.cycle();
            } else if (s instanceof Setting.Color c) {
                c.cycle();
            }
            sound(ZenSounds.CLICK);
        } else {
            return;
        }
        Config.save();
    }

    void saveConfig() {
        String name = this.configName.trim();
        if (name.isEmpty()) {
            this.focus = Field.CONFIG;
            return;
        }
        Profiles.saveCurrent(name);
        this.refreshProfiles();
        activeProfile = name;
        this.configName = "";
        this.focus = Field.NONE;
        this.toast(Lang.t("Saved") + " " + name);
    }

    void addFriend() {
        String name = this.friendName.trim();
        if (name.isEmpty()) {
            this.focus = Field.FRIEND;
            return;
        }
        if (Friends.add(name)) {
            this.toast(Lang.f("%s is now a friend", name));
        } else {
            this.toast(Lang.f("%s was already a friend", name));
        }
        this.friendName = "";
    }

    void slideTo(float mx) {
        this.sliding.setRatio((mx - this.slideL) / Math.max(1.0F, this.slideR - this.slideL));
    }

    void slidePref(float mx) {
        float[] b = this.sliderBounds.get("pref:" + this.prefSliding.name());
        if (b == null) {
            return;
        }
        float r = Math.max(0.0F, Math.min(1.0F, (mx - b[0]) / Math.max(1.0F, b[1] - b[0])));
        this.prefSliding.set().accept(this.prefSliding.min() + (this.prefSliding.max() - this.prefSliding.min()) * r);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        float mx = this.designX(event.x());
        if (this.sliding != null) {
            this.slideTo(mx);
            return true;
        }
        if (this.prefSliding != null) {
            this.slidePref(mx);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.sliding != null || this.prefSliding != null) {
            if (this.prefSliding != null) {
                ThemeManager.saveCurrent();
            }
            Config.save();
        }
        this.sliding = null;
        this.prefSliding = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        float[] fb = this.focusList;
        if (style == UiStyle.FOCUS && fb != null && this.mouseX >= fb[0] && this.mouseX < fb[0] + fb[2] && this.mouseY >= fb[1] && this.mouseY < fb[1] + fb[3]) {
            this.focusScrollTarget = Math.max(0.0F, Math.min(this.focusScrollMax, this.focusScrollTarget - (float)vertical * 60.0F));
            return true;
        }
        this.scrollTarget = Math.max(0.0F, Math.min(this.maxScroll, this.scrollTarget - (float)vertical * 60.0F));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (this.binding != null) {
            boolean modifier = key == 340 || key == 344 || key == 341 || key == 345 || key == 342 || key == 346;
            this.binding.keybind = key == 256 || key == 259 ? -1 : key;
            this.binding.keyMods = key != 256 && key != 259 && !modifier ? event.modifiers() & 7 : 0;
            this.binding = null;
            Config.save();
            return true;
        }
        if (style == UiStyle.FOCUS && view == View.MODULES && !Config.listView && (this.focus == Field.NONE || this.focus == Field.SEARCH)
            && key >= 262 && key <= 265) {
            // Focus: arrow keys swipe to the next / previous module
            List<Module> mods = this.visibleModules();
            if (!mods.isEmpty()) {
                int cur = 0;
                for (int i = 0; i < mods.size(); i++) {
                    if (mods.get(i).name.equals(focusName)) {
                        cur = i;
                    }
                }
                int next = key == 262 || key == 264 ? cur + 1 : cur - 1;
                next = (next + mods.size()) % mods.size();
                this.setFocus(mods.get(next), next);
                sound(ZenSounds.CLICK);
            }
            return true;
        }
        if (key == 256) {
            if (this.focus != Field.NONE && this.focus != Field.SEARCH) {
                this.focus = Field.NONE;
            } else if (!this.query.isEmpty()) {
                this.query = "";
                this.focus = Field.NONE;
                this.changed();
            } else {
                this.onClose();
            }
            return true;
        }
        if (key == 259) {
            switch (this.focus) {
                case CONFIG -> this.configName = chop(this.configName);
                case FRIEND -> this.friendName = chop(this.friendName);
                default -> {
                    if (!this.query.isEmpty()) {
                        this.query = chop(this.query);
                        if (this.query.isEmpty()) {
                            this.changed();
                        }
                    }
                }
            }
            return true;
        }
        if (key == 257 || key == 335) {
            if (this.focus == Field.CONFIG) {
                this.saveConfig();
            } else if (this.focus == Field.FRIEND) {
                this.addFriend();
            }
            return true;
        }
        if (key == 258) {
            Modules.interfaceModule.setLibraryMenu(true);
            Config.save();
            this.minecraft.setScreen(new LibraryScreen());
            return true;
        }
        if (this.focus == Field.NONE && ZenClient.isGuiKey(event)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    static String chop(String s) {
        return s.isEmpty() ? s : s.substring(0, s.length() - 1);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (this.binding != null) {
            return true;
        }
        int cp = event.codepoint();
        if (cp < 32 || cp == 127) {
            return super.charTyped(event);
        }
        String ch = event.codepointAsString();
        switch (this.focus) {
            case CONFIG -> {
                if (this.configName.length() < 32) {
                    this.configName += ch;
                }
            }
            case FRIEND -> {
                if (this.friendName.length() < 16 && ch.matches("[A-Za-z0-9_]")) {
                    this.friendName += ch;
                }
            }
            default -> {
                // type anywhere: goes to the search
                if (this.query.length() < 24) {
                    boolean was = this.query.isEmpty();
                    this.query += ch;
                    this.focus = Field.SEARCH;
                    if (view != View.MODULES || was) {
                        view = View.MODULES;
                        this.changed();
                    }
                }
            }
        }
        return true;
    }
}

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

/** Shared state, colours and skins, animation helpers, icons and widgets of the ClickGUI (see ClickGuiScreen). */
abstract class MenuBase extends Screen {
    protected MenuBase(Component title) {
        super(title);
    }

    static final float PW = 1000.0F;
    static final float PH = 640.0F;
    float NAV_W = 200.0F;
    // colours of the current interface style (set by applySkin() every frame)
    int BASE = 0xF20F1326;
    int LINE = 0xFF1B2142;
    int FIELD = 0xE6101428;
    int FIELD_LINE = 0xFF1D2343;
    int FIELD_LINE_H = 0xFF2A3260;
    int TEXT = 0xFFE8ECFA;
    int SOFT = 0xFFC9CFE6;
    int DIM = 0xFF8F98BD;
    int MUTED = 0xFF8790B4;
    int ICON = 0xFFAAB2D4;
    int TRACK = 0xFF1D2343;
    int BRIGHT = 0xFFFFFFFF;
    int HOVER = 0xFFFFFF;
    int SUB = 0xFF9AA3C7;
    int PLACE = 0xFF7F88AD;
    int ONACC = 0xFF06121C;
    int NAVBG = 0xE60D1022;
    int NAVLINE = 0xFF191E3A;
    int PANELBG = 0xF0090B18;
    int PANELLINE = 0xFF1B2040;
    int SCROLL = 0xFF232A50;
    int SCROLL_H = 0xFF2E3766;
    int DIVLINE = 0xFF1D2343;
    int KEYLINE = 0xFF262D52;
    int KEYBG = 0xFF1A2042;
    int KEYBG_H = 0xFF222A52;
    int KEYTXT = 0xFFDFE4F7;
    int SLTRACK = 0xFF1F2547;
    int SWATCHRING = 0xFF2A3156;
    int TOASTBG = 0xF714183A;
    int TIPBG = 0xF70C0F22;
    int TIPTEXT = 0xFFDDE2F5;
    float R_PANEL = 18.0F;
    float R_NAV = 12.0F;
    float R_CARD = 10.0F;
    static final int GOLD = 0xFFFFC94D;
    static final int CORAL = 0xFFFF7A64;
    static final int CORAL_TEXT = 0xFFFF9B8A;
    static final int[] SWATCHES = {0xFF3DBBFF, 0xFF7CC8FF, 0xFFA8B4FF, 0xFF6EE7D8, 0xFFFFB4D9, 0xFFFFC97A};
    static final String[] SWATCH_NAMES = {"Electric", "Sky", "Periwinkle", "Mint", "Rose", "Amber"};
    static final float[] SIZES = {0.8F, 1.0F, 1.25F, 1.6F};
    static final String[] SIZE_NAMES = {"Small", "Normal", "Large", "Huge"};
    static final long FX_MS = 1500L;
    static final String VERSION = FabricLoader.getInstance().getModContainer("zenclient")
        .map(c -> {
            String[] parts = c.getMetadata().getVersion().getFriendlyString().split("\\.");
            return parts.length >= 2 ? "V" + parts[1] : "";
        })
        .orElse("");

    /** Menu size multiplier (saved in the config as guiScale). */
    public static float scale = 1.0F;
    public static final float MIN_SCALE = 0.2F;

    enum View { MODULES, SETTINGS, THEME, CONFIGS, FRIENDS, KEYBINDS }

    enum Field { NONE, SEARCH, CONFIG, FRIEND }

    static View view = View.MODULES;
    static Category tab = Category.RENDER;
    /** Module filter chips: 0 All, 1 Enabled, 2 Favourites (every category), 3 Recent (switched this session). */
    static int chip;
    static String openModule;
    static String activeProfile = "";
    static final List<Module> switchedOff = new ArrayList<>();

    final Ui ui = new Ui();
    final List<Hit> hits = new ArrayList<>();
    final Map<String, Float> anim = new HashMap<>();
    String query = "";
    String configName = "";
    String friendName = "";
    Field focus = Field.NONE;
    Module binding;
    Setting.Number sliding;
    float slideL;
    float slideR;
    long openedAt;
    long lastFrame;
    float dt;
    long viewSince;
    int tick;
    float scroll;
    float scrollTarget;
    float maxScroll;
    float viewTop;
    float viewBottom;
    float mouseX;
    float mouseY;
    float pillCat = Float.NaN;
    float pillGen = Float.NaN;
    String hoverTip = "";
    String lastTip = "";
    long tipSince;
    String toast = "";
    long toastAt;
    long fxStart;
    boolean fxRestore;
    float fxX;
    float fxY;
    final Map<Module, Integer> fxOrder = new HashMap<>();
    final Set<Module> fxChanged = new HashSet<>();
    float px0;
    float py0;

    static void sound(SoundEvent sound) {
        if (Modules.interfaceModule != null && settingOn("Interface sounds")) {
            ZenSounds.play(sound, 0.35F);
        }
    }

    List<String> profileCache;
    long profileCacheAt;

    /** Profile names, read from disk at most every 2 s (not every frame). */
    List<String> profiles() {
        long now = System.currentTimeMillis();
        if (this.profileCache == null || now - this.profileCacheAt > 2000L) {
            this.profileCache = Profiles.names();
            this.profileCacheAt = now;
        }
        return this.profileCache;
    }

    void refreshProfiles() {
        this.profileCache = null;
    }

    static boolean settingOn(String name) {
        Setting.Bool s = Modules.interfaceModule == null ? null : interfaceBool(name);
        return s == null || (Boolean)s.get();
    }

    /** Menu animations follow Settings > Menu animations, even when the Interface module itself is off (ALL OFF used to switch it off). */
    static boolean animations() {
        Setting.Bool s = Modules.interfaceModule == null ? null : interfaceBool("Menu animations");
        return s == null || (Boolean)s.get();
    }

    void go(View v) {
        if (view != v) {
            view = v;
            this.changed();
        }
        this.focus = Field.NONE;
        sound(ZenSounds.CLICK);
    }

    /** Something replaced the content: replay the cascade and go back to the top. */
    void changed() {
        this.tick++;
        this.viewSince = System.currentTimeMillis();
        this.scrollTarget = 0.0F;
        this.scroll = 0.0F;
    }

    void toast(String text) {
        this.toast = text;
        this.toastAt = System.currentTimeMillis();
    }

    // ================================================================== animation helpers

    /** Eases towards target with an exponential approach; speed ~ 1/seconds. */
    float approach(String key, float target, float speed) {
        Float v = this.anim.get(key);
        if (v == null || !animations()) {
            this.anim.put(key, target);
            return target;
        }
        float nv = v + (target - v) * (1.0F - (float)Math.exp(-this.dt * speed));
        if (Math.abs(nv - target) < 0.001F) {
            nv = target;
        }
        this.anim.put(key, nv);
        return nv;
    }

    float approach(String key, boolean target, float speed) {
        return this.approach(key, target ? 1.0F : 0.0F, speed);
    }

    static float outCubic(float p) {
        p = Math.max(0.0F, Math.min(1.0F, p));
        float q = 1.0F - p;
        return 1.0F - q * q * q;
    }

    static float smooth(float p) {
        p = Math.max(0.0F, Math.min(1.0F, p));
        return p * p * (3.0F - 2.0F * p);
    }

    /** Entrance of item i in the current view: 0 = not there yet, 1 = in place. */
    float enter(int i) {
        if (!animations()) {
            return 1.0F;
        }
        float t = (System.currentTimeMillis() - this.viewSince - Math.min(i, 14) * 32L) / 460.0F;
        return outCubic(t);
    }

    boolean over(float x, float y, float w, float h) {
        return this.mouseX >= x && this.mouseX < x + w && this.mouseY >= y && this.mouseY < y + h;
    }

    boolean inView(float y, float h) {
        return y + h > this.viewTop && y < this.viewBottom;
    }

    void hit(Kind kind, float x, float y, float w, float h, Object ref, int index, boolean scrolled) {
        if (scrolled) {
            float top = Math.max(y, this.viewTop);
            float bottom = Math.min(y + h, this.viewBottom);
            if (bottom <= top) {
                return;
            }
            this.hits.add(new Hit(kind, x, top, x + w, bottom, ref, index));
        } else {
            this.hits.add(new Hit(kind, x, y, x + w, y + h, ref, index));
        }
    }

    int accent() {
        return ThemeManager.current().accent | 0xFF000000;
    }

    public static UiStyle style = UiStyle.ZEN;

    static void setStyle(UiStyle next) {
        style = next;
        Theme t = ThemeManager.current();
        t.accent = next.accent;
        t.accent2 = Ui.mix(next.accent, 0xFFFFFFFF, 0.45F);
        ThemeManager.saveCurrent();
        Config.listView = next.cols() > 0; // card styles show modules as cards
        Config.save();
    }

    /** Dev self-test only: switch style the same way the Theme setting does. */
    public static void testStyle(String name) {
        try {
            setStyle(UiStyle.valueOf(name));
        } catch (IllegalArgumentException ignored) {
        }
    }

    /** Sets the dark-style colours in one go (cards, lines, fields, text, nav, panel, keys, toasts). */
    void dark(int base, int line, int field, int fieldLine, int fieldLineH, int text, int soft, int dim, int muted, int icon, int navBg, int navLine,
                      int panelBg, int panelLine, int keyBg, int keyBgH, int keyTxt) {
        BASE = base; LINE = line; FIELD = field; FIELD_LINE = fieldLine; FIELD_LINE_H = fieldLineH; TEXT = text; SOFT = soft; DIM = dim; MUTED = muted;
        ICON = icon; TRACK = fieldLine; SUB = Ui.mix(dim, soft, 0.35F); PLACE = Ui.mix(muted, panelBg | 0xFF000000, 0.25F); NAVBG = navBg; NAVLINE = navLine;
        PANELBG = panelBg; PANELLINE = panelLine; SCROLL = fieldLine; SCROLL_H = fieldLineH; DIVLINE = line; KEYLINE = fieldLineH; KEYBG = keyBg;
        KEYBG_H = keyBgH; KEYTXT = keyTxt; SLTRACK = fieldLine; SWATCHRING = fieldLine; TOASTBG = Ui.mix(field, 0xF7000000, 0.0F) | 0xF7000000;
        TIPBG = navBg | 0xF7000000; TIPTEXT = text;
    }

    /** Translucent "glass" palette: white-tinted cards and fields over a see-through panel. */
    void glass(int base, int line, int field, int fieldLine, int fieldLineH, int text, int soft, int dim, int muted, int icon, int navBg, int navLine,
                       int panelBg, int panelLine) {
        BASE = base; LINE = line; FIELD = field; FIELD_LINE = fieldLine; FIELD_LINE_H = fieldLineH; TEXT = text; SOFT = soft; DIM = dim; MUTED = muted;
        ICON = icon; TRACK = 0x26FFFFFF; SUB = dim; PLACE = muted; NAVBG = navBg; NAVLINE = navLine; PANELBG = panelBg; PANELLINE = panelLine;
        SCROLL = fieldLine; SCROLL_H = fieldLineH; DIVLINE = line; KEYLINE = fieldLineH; KEYBG = 0x14FFFFFF; KEYBG_H = 0x22FFFFFF; KEYTXT = text;
        SLTRACK = 0x1FFFFFFF; SWATCHRING = fieldLine; TOASTBG = panelBg | 0xF7000000; TIPBG = panelBg | 0xF7000000; TIPTEXT = text;
    }

    int KNOB_ON = 0xFFFFFFFF;

    static int tone(int base, int hue, float t, int alpha) {
        return alpha << 24 | Ui.mix(base, hue | 0xFF000000, t) & 0xFFFFFF;
    }

    /** A dark palette tinted towards one hue (the signature styles). */
    void tint(int hue) {
        this.dark(tone(0xFF0F1119, hue, 0.10F, 0xF2), tone(0xFF1D2030, hue, 0.18F, 0xFF), tone(0xFF0F111A, hue, 0.08F, 0xE6),
            tone(0xFF22263A, hue, 0.2F, 0xFF), tone(0xFF30354F, hue, 0.3F, 0xFF), tone(0xFFF3F5FB, hue, 0.05F, 0xFF), tone(0xFFCDD1E1, hue, 0.12F, 0xFF),
            tone(0xFF9399B0, hue, 0.16F, 0xFF), tone(0xFF888EA6, hue, 0.16F, 0xFF), tone(0xFFADB2C8, hue, 0.16F, 0xFF), tone(0xFF0A0C14, hue, 0.08F, 0xE6),
            tone(0xFF1A1D2B, hue, 0.16F, 0xFF), tone(0xFF07080E, hue, 0.08F, 0xF0), tone(0xFF1F2232, hue, 0.24F, 0xFF), tone(0xFF151826, hue, 0.12F, 0xFF),
            tone(0xFF1E2234, hue, 0.16F, 0xFF), tone(0xFFE6E9F5, hue, 0.08F, 0xFF));
    }

    void applySkin() {
        KNOB_ON = 0xFFFFFFFF;
        Ui.F[] f = Ui.F.values();
        this.ui.resetRemap();
        BASE = 0xF20F1326; LINE = 0xFF1B2142; FIELD = 0xE6101428; FIELD_LINE = 0xFF1D2343; FIELD_LINE_H = 0xFF2A3260;
        TEXT = 0xFFE8ECFA; SOFT = 0xFFC9CFE6; DIM = 0xFF8F98BD; MUTED = 0xFF8790B4; ICON = 0xFFAAB2D4; TRACK = 0xFF1D2343;
        BRIGHT = 0xFFFFFFFF; HOVER = 0xFFFFFF; SUB = 0xFF9AA3C7; PLACE = 0xFF7F88AD; ONACC = 0xFF06121C;
        NAVBG = 0xE60D1022; NAVLINE = 0xFF191E3A; PANELBG = 0xF0090B18; PANELLINE = 0xFF1B2040;
        SCROLL = 0xFF232A50; SCROLL_H = 0xFF2E3766; DIVLINE = 0xFF1D2343; KEYLINE = 0xFF262D52; KEYBG = 0xFF1A2042; KEYBG_H = 0xFF222A52;
        KEYTXT = 0xFFDFE4F7; SLTRACK = 0xFF1F2547; SWATCHRING = 0xFF2A3156; TOASTBG = 0xF714183A; TIPBG = 0xF70C0F22; TIPTEXT = 0xFFDDE2F5;
        R_PANEL = 18.0F; R_NAV = 12.0F; R_CARD = 10.0F; NAV_W = 200.0F;
        switch (style) {
            case AURORA -> {
                BASE = 0x14FFFFFF; LINE = 0x22FFFFFF; FIELD = 0x1AFFFFFF; FIELD_LINE = 0x29FFFFFF; FIELD_LINE_H = 0x40FFFFFF;
                TEXT = 0xFFF2F5FF; SOFT = 0xFFD9DEF2; DIM = 0xFFB3BAD6; MUTED = 0xFFA9B0CF; ICON = 0xFFC9CFE6; TRACK = 0x2EFFFFFF;
                NAVBG = 0x10FFFFFF; NAVLINE = 0x1FFFFFFF; PANELBG = 0xB00B0D22; PANELLINE = 0x40FFFFFF; DIVLINE = 0x1FFFFFFF;
                KEYBG = 0x1AFFFFFF; KEYBG_H = 0x29FFFFFF; KEYLINE = 0x26FFFFFF; SLTRACK = 0x2EFFFFFF; SCROLL = 0x29FFFFFF; SCROLL_H = 0x40FFFFFF;
                R_PANEL = 28.0F; R_NAV = 20.0F; R_CARD = 20.0F; NAV_W = 84.0F;
            }
            case TERMINAL -> {
                BASE = 0xF0071214; LINE = 0xFF1D3B33; FIELD = 0xF0071214; FIELD_LINE = 0xFF1D3B33; FIELD_LINE_H = 0xFF2E5C50;
                TEXT = 0xFFE8FFF6; SOFT = 0xFF9FD8C4; DIM = 0xFF7FB3A2; MUTED = 0xFF5E9483; ICON = 0xFF7FB3A2; TRACK = 0xFF1D3B33;
                SUB = 0xFF6FAE98; PLACE = 0xFF4F7F70; ONACC = 0xFF04070A; NAVBG = 0xF0050C0D; NAVLINE = 0xFF1D3B33; PANELBG = 0xF5061011;
                PANELLINE = 0xFF1D3B33; SCROLL = 0xFF1D3B33; SCROLL_H = 0xFF2E5C50; DIVLINE = 0xFF1D3B33; KEYLINE = 0xFF1D3B33; KEYBG = 0xFF0B1A18;
                KEYBG_H = 0xFF12302A; KEYTXT = 0xFFC8F7E6; SLTRACK = 0xFF1D3B33; SWATCHRING = 0xFF1D3B33; TOASTBG = 0xF7071214; TIPBG = 0xF7071214;
                TIPTEXT = 0xFFC8F7E6; R_PANEL = 6.0F; R_NAV = 4.0F; R_CARD = 4.0F;
                Ui.F[] mono = {Ui.F.N11, Ui.F.N12, Ui.F.N12, Ui.F.N10B, Ui.F.N12B, Ui.F.N14B, Ui.F.N14B, Ui.F.N22B, Ui.F.N14B, Ui.F.N22B};
                Ui.F[] from = {Ui.F.R11, Ui.F.R12, Ui.F.M12, Ui.F.S10, Ui.F.S11, Ui.F.S14, Ui.F.B15, Ui.F.B22, Ui.F.I15, Ui.F.I22};
                for (int i = 0; i < from.length; i++) {
                    this.ui.remap[from[i].ordinal()] = mono[i];
                }
            }
            case DAYLIGHT -> {
                BASE = 0xFFFFFFFF; LINE = 0xFFE6EBF2; FIELD = 0xFFF4F6FA; FIELD_LINE = 0xFFE2E8F0; FIELD_LINE_H = 0xFFCBD5E1;
                TEXT = 0xFF0F172A; SOFT = 0xFF334155; DIM = 0xFF5B6B80; MUTED = 0xFF5B6B80; ICON = 0xFF475569; TRACK = 0xFFD7DEE8;
                BRIGHT = 0xFF0F172A; HOVER = 0x0F172A; SUB = 0xFF5B6B80; PLACE = 0xFF94A3B8; ONACC = 0xFFFFFFFF;
                NAVBG = 0xFFF4F6FA; NAVLINE = 0xFFE6EBF2; PANELBG = 0xFFFAFBFD; PANELLINE = 0xFFE2E8F0; SCROLL = 0xFFCBD5E1; SCROLL_H = 0xFF94A3B8;
                DIVLINE = 0xFFE6EBF2; KEYLINE = 0xFFE2E8F0; KEYBG = 0xFFF1F4F9; KEYBG_H = 0xFFE8EDF5; KEYTXT = 0xFF334155; SLTRACK = 0xFFE2E8F0;
                SWATCHRING = 0xFFE2E8F0; TOASTBG = 0xFFFFFFFF; TIPBG = 0xFA0F172A; TIPTEXT = 0xFFF1F5F9; R_PANEL = 22.0F; R_NAV = 14.0F; R_CARD = 14.0F;
            }
            case EMBER -> {
                BASE = 0xF2241517; LINE = 0x29FFBE96; FIELD = 0xE62A191B; FIELD_LINE = 0x33FFBE96; FIELD_LINE_H = 0x55FFBE96;
                TEXT = 0xFFFFF3EA; SOFT = 0xFFE9CDBD; DIM = 0xFFB89A8C; MUTED = 0xFFA8897B; ICON = 0xFFCBB3A6; TRACK = 0xFF3A2422;
                SUB = 0xFFCBB3A6; PLACE = 0xFF8A6C60; NAVBG = 0xE61A0F11; NAVLINE = 0x26FFBE96; PANELBG = 0xEB1E1214; PANELLINE = 0x33FFBE96;
                DIVLINE = 0x29FFBE96; KEYBG = 0xFF2A191B; KEYBG_H = 0xFF3A2224; KEYLINE = 0x40FFBE96; KEYTXT = 0xFFE9CDBD; SLTRACK = 0xFF3A2422;
                SWATCHRING = 0x40FFBE96; TOASTBG = 0xF72A191B; TIPBG = 0xF71A0F11; TIPTEXT = 0xFFF6EBE4; R_PANEL = 24.0F; R_NAV = 14.0F; R_CARD = 12.0F;
                this.ui.remap[Ui.F.S14.ordinal()] = Ui.F.I15;
                this.ui.remap[Ui.F.I22.ordinal()] = Ui.F.I36;
            }
            case NEBULA -> {
                this.dark(0xF2170F2A, 0xFF2A1F45, 0xE61A1230, 0xFF2E2350, 0xFF42326E, 0xFFF1ECFF, 0xFFD6CCF2, 0xFFA597C8, 0xFF9A8CC0, 0xFFC2B6E6,
                    0xE6120B22, 0xFF261C40, 0xF00E0819, 0xFF2C2148, 0xFF1E1536, 0xFF2A1E4A, 0xFFE6DDFF);
                R_PANEL = 20.0F; R_NAV = 14.0F; R_CARD = 12.0F;
            }
            case SAKURA -> {
                BASE = 0xFFFFFFFF; LINE = 0xFFF5DDE6; FIELD = 0xFFFFF5F8; FIELD_LINE = 0xFFF2D5E0; FIELD_LINE_H = 0xFFE8B8CB;
                TEXT = 0xFF3A1E2A; SOFT = 0xFF5C3546; DIM = 0xFF7E5263; MUTED = 0xFF7E5263; ICON = 0xFF7E5263; TRACK = 0xFFF2D5E0;
                BRIGHT = 0xFF3A1E2A; HOVER = 0x3A1E2A; SUB = 0xFF7E5263; PLACE = 0xFFB98FA0; ONACC = 0xFFFFFFFF;
                NAVBG = 0xFFFFF0F4; NAVLINE = 0xFFF5DDE6; PANELBG = 0xFFFFF9FB; PANELLINE = 0xFFF2D5E0; SCROLL = 0xFFF0C9D7; SCROLL_H = 0xFFE0A3BA;
                DIVLINE = 0xFFF5DDE6; KEYLINE = 0xFFF2D5E0; KEYBG = 0xFFFFF0F4; KEYBG_H = 0xFFFCE4EC; KEYTXT = 0xFF5C3546; SLTRACK = 0xFFF2D5E0;
                SWATCHRING = 0xFFF2D5E0; TOASTBG = 0xFFFFFFFF; TIPBG = 0xFA3A1E2A; TIPTEXT = 0xFFFFF0F4; R_PANEL = 24.0F; R_NAV = 16.0F; R_CARD = 16.0F;
            }
            case FOREST -> {
                this.dark(0xF2101A14, 0xFF1F3326, 0xE6122017, 0xFF24402F, 0xFF325A42, 0xFFEAF6EC, 0xFFC6DECB, 0xFF94B39C, 0xFF8AAA92, 0xFFA9C7B0,
                    0xE60B140E, 0xFF1C2E22, 0xF0091109, 0xFF203A28, 0xFF15261A, 0xFF1C3324, 0xFFD8EEDC);
                R_PANEL = 16.0F; R_NAV = 12.0F; R_CARD = 10.0F;
            }
            case OCEAN -> {
                this.dark(0xF20A1A24, 0xFF16303D, 0xE60B1D29, 0xFF1A3A4A, 0xFF24536A, 0xFFE6F6FA, 0xFFC0DDE6, 0xFF8CB0BD, 0xFF82A6B4, 0xFFA3C4CF,
                    0xE6071521, 0xFF132B38, 0xF0051019, 0xFF16303D, 0xFF0E2431, 0xFF143143, 0xFFD5EEF5);
                R_PANEL = 20.0F; R_NAV = 14.0F; R_CARD = 12.0F;
            }
            case MONO -> {
                this.dark(0xFF111111, 0xFF2A2A2A, 0xFF141414, 0xFF2E2E2E, 0xFF4A4A4A, 0xFFF5F5F5, 0xFFCFCFCF, 0xFF9A9A9A, 0xFF8C8C8C, 0xFFB5B5B5,
                    0xFF0C0C0C, 0xFF242424, 0xFA080808, 0xFF2A2A2A, 0xFF1A1A1A, 0xFF242424, 0xFFE5E5E5);
                ONACC = 0xFF000000; KNOB_ON = 0xFF000000; R_PANEL = 8.0F; R_NAV = 6.0F; R_CARD = 6.0F;
            }
            case SYNTHWAVE -> {
                this.dark(0xF21A0B2A, 0xFF3A1A55, 0xE61E0D33, 0xFF4A2270, 0xFF6A3399, 0xFFFFF0FB, 0xFFF0CCEB, 0xFFC49BC8, 0xFFB98EC0, 0xFFE0B6E6,
                    0xE6140822, 0xFF3A1A55, 0xF00F0619, 0xFF5A2A88, 0xFF24103D, 0xFF33175A, 0xFFFFE0F7);
                R_PANEL = 10.0F; R_NAV = 8.0F; R_CARD = 8.0F;
                this.ui.remap[Ui.F.B22.ordinal()] = Ui.F.N22B;
                this.ui.remap[Ui.F.I22.ordinal()] = Ui.F.N22B;
            }
            case CRIMSON -> {
                this.dark(0xF2180A0D, 0xFF34151B, 0xE61C0B0F, 0xFF3F1820, 0xFF5C2230, 0xFFFFEEF0, 0xFFEBC7CC, 0xFFB98F96, 0xFFAD858C, 0xFFD3A9AF,
                    0xE6120709, 0xFF2E1217, 0xF00C0507, 0xFF3A161D, 0xFF220D11, 0xFF2E1217, 0xFFFFDDE1);
                R_PANEL = 12.0F; R_NAV = 10.0F; R_CARD = 8.0F;
            }
            case VELVET -> {
                this.glass(0x0CFFFFFF, 0x12FFFFFF, 0x10FFFFFF, 0x1FFFFFFF, 0x38FFFFFF, 0xFFEEEAFF, 0xFFD8D1F5, 0xFFA79FC9, 0xFF9A92BE, 0xFFB9B0DE,
                    0x0AFFFFFF, 0x12FFFFFF, 0xC2140F26, 0x2EC7B8FF);
                R_PANEL = 26.0F; R_NAV = 18.0F; R_CARD = 16.0F;
            }
            case HALO -> {
                this.glass(0x0FFFFFFF, 0x14FFFFFF, 0x10FFFFFF, 0x1FFFFFFF, 0x38FFFFFF, 0xFFECF6FF, 0xFFCADBEE, 0xFF8EA6C4, 0xFF8EA6C4, 0xFFA9BDD6,
                    0x0DFFFFFF, 0x14FFFFFF, 0xCC0A1020, 0x338FE3FF);
                R_PANEL = 34.0F; R_NAV = 18.0F; R_CARD = 22.0F; NAV_W = 0.0F;
            }
            case SILK -> {
                this.glass(0x08FFFFFF, 0x16FFFFFF, 0x12FFFFFF, 0x22FFFFFF, 0x40FFFFFF, 0xFFFBF3F6, 0xFFEBD9E2, 0xFFD7C3CF, 0xFFC9B4C2, 0xFFD7C3CF,
                    0x00000000, 0x16FFFFFF, 0xA8180E1E, 0x26FFFFFF);
                R_PANEL = 30.0F; R_NAV = 0.0F; R_CARD = 14.0F;
                this.ui.remap[Ui.F.I22.ordinal()] = Ui.F.I36;
            }
            case FROST -> {
                this.glass(0x0CFFFFFF, 0x1AFFFFFF, 0x12FFFFFF, 0x26FFFFFF, 0x45FFFFFF, 0xFFEEF8FF, 0xFFCFE6F5, 0xFFA9C9DE, 0xFF9CC0D8, 0xFFB4D2E6,
                    0x0DFFFFFF, 0x1AFFFFFF, 0xC70A1A2B, 0x3DC8EBFF);
                R_PANEL = 28.0F; R_NAV = 20.0F; R_CARD = 20.0F; NAV_W = 84.0F;
            }
            case OBSIDIAN -> {
                this.dark(0xFF0E0D0C, 0xFF1F1D1A, 0xFF121110, 0xFF2A2723, 0xFF3D3830, 0xFFF6F1E6, 0xFFE0D7C6, 0xFF9A9284, 0xFF8F877A, 0xFFB4AB9B,
                    0xFF0B0A0A, 0xFF1F1D1A, 0xFA0A0A0A, 0xFF2A2620, 0xFF161514, 0xFF1F1D1B, 0xFFF1E6CF);
                R_PANEL = 24.0F; R_NAV = 12.0F; R_CARD = 10.0F; ONACC = 0xFF0A0A0A; KNOB_ON = 0xFF0A0A0A;
                this.ui.remap[Ui.F.I22.ordinal()] = Ui.F.I36;
            }
            case LUMEN -> {
                this.glass(0x09FFFFFF, 0x12FFFFFF, 0x0DFFFFFF, 0x1AFFFFFF, 0x33FFFFFF, 0xFFE9FBF6, 0xFFC4E6DE, 0xFF9CC4BB, 0xFF7FA39B, 0xFF9CC4BB,
                    0x00000000, 0x12FFFFFF, 0xD6091618, 0x2B7FF5D9);
                R_PANEL = 30.0F; R_NAV = 0.0F; R_CARD = 22.0F; NAV_W = 0.0F; ONACC = 0xFF062019; KNOB_ON = 0xFF062019;
            }
            case ORBIT -> {
                this.tint(0xFF4FB6FF);
                R_PANEL = 22.0F; R_NAV = 16.0F; R_CARD = 14.0F;
            }
            case DECK -> {
                this.tint(0xFFFF5CB8);
                R_PANEL = 24.0F; R_NAV = 14.0F; R_CARD = 16.0F; ONACC = 0xFF1A0714;
            }
            case PULSE -> {
                this.tint(0xFF3DF5B0);
                R_PANEL = 20.0F; R_NAV = 12.0F; R_CARD = 14.0F; ONACC = 0xFF04110D; KNOB_ON = 0xFF04110D;
            }
            case PRESETS -> {
                this.tint(0xFF9B7BFF);
                R_PANEL = 24.0F; R_NAV = 14.0F; R_CARD = 14.0F;
            }
            case TILT -> {
                this.tint(0xFF8FA0C0);
                R_PANEL = 22.0F; R_NAV = 14.0F; R_CARD = 18.0F; ONACC = 0xFF07080D;
            }
            case PREVIEW -> {
                this.tint(0xFF5B9DFF);
                R_PANEL = 20.0F; R_NAV = 12.0F; R_CARD = 12.0F;
            }
            case ISLAND -> {
                this.glass(0x0FFFFFFF, 0x14FFFFFF, 0x10FFFFFF, 0x1FFFFFFF, 0x38FFFFFF, 0xFFF5F7FF, 0xFFD2D9EC, 0xFFA8B3CF, 0xFF98A3C0, 0xFFB3BDD6,
                    0x0DFFFFFF, 0x14FFFFFF, 0xE6080A12, 0x2EFFFFFF);
                R_PANEL = 34.0F; R_NAV = 18.0F; R_CARD = 18.0F; NAV_W = 0.0F; ONACC = 0xFF06121A; KNOB_ON = 0xFF06121A;
            }
            case FOCUS -> {
                this.tint(0xFFB08CFF);
                R_PANEL = 26.0F; R_NAV = 14.0F; R_CARD = 16.0F; ONACC = 0xFF06060B;
            }
            case LIQUID -> {
                // a thin tint only: the game's blur behind the menu is the frosting
                this.glass(0x12FFFFFF, 0x1CFFFFFF, 0x14FFFFFF, 0x2AFFFFFF, 0x4DFFFFFF, 0xFFF4FBFF, 0xFFD6E9F5, 0xFFAFC8DA, 0xFFA3BDD0, 0xFFC2DAEA,
                    0x0FFFFFFF, 0x1FFFFFFF, 0x700A1420, 0x59FFFFFF);
                R_PANEL = 32.0F; R_NAV = 22.0F; R_CARD = 20.0F; NAV_W = 84.0F; ONACC = 0xFF06141C; KNOB_ON = 0xFF06141C;
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ icons (stroke drawings, 15 px)

    void drawLotus(float cx, float cy, int c) {
        this.ui.icon("LOTUS", cx, cy, 18.0F, c, 0.0F);
    }

    void drawIcon(String name, float cx, float cy, int c) {
        if (Icons.has(name)) {
            this.ui.icon(name, cx, cy, 15.0F, c, 0.0F);
            return;
        }
        float s = 1.6F;
        int th = Math.max(1, Math.round(1.5F * this.ui.u));
        switch (name) {
            case "RENDER" -> {
                this.ui.stroke(cx - 7.0F, cy - 4.5F, 14.0F, 9.0F, 4.5F, c, th);
                this.ui.circle(cx, cy, 2.2F, c);
            }
            case "CAMERA" -> {
                this.ui.stroke(cx - 7.0F, cy - 4.0F, 14.0F, 10.0F, 2.0F, c, th);
                this.ui.rect(cx - 3.0F, cy - 6.0F, 6.0F, 2.5F, 1.0F, c);
                this.ui.circleStroke(cx, cy + 1.0F, 2.6F, c, th);
            }
            case "HUD" -> {
                this.ui.stroke(cx - 7.0F, cy - 5.5F, 14.0F, 9.0F, 1.5F, c, th);
                this.ui.line(cx - 3.5F, cy + 6.0F, cx + 3.5F, cy + 6.0F, s, c);
                this.ui.line(cx, cy + 3.5F, cx, cy + 6.0F, s, c);
            }
            case "TRAINING" -> {
                this.ui.stroke(cx - 4.5F, cy - 6.0F, 9.0F, 8.5F, 4.0F, c, th);
                this.ui.line(cx, cy + 2.5F, cx, cy + 5.0F, s, c);
                this.ui.line(cx - 4.0F, cy + 6.0F, cx + 4.0F, cy + 6.0F, s, c);
            }
            case "BUILD" -> {
                this.ui.line(cx - 5.5F, cy + 5.5F, cx + 2.0F, cy - 2.0F, s * 1.1F, c);
                this.ui.rect(cx - 0.5F, cy - 7.0F, 8.0F, 5.0F, 1.0F, c);
            }
            case "STYLE" -> this.star(cx, cy, 7.0F, c, s);
            case "COMBAT" -> {
                this.ui.line(cx - 6.0F, cy + 6.0F, cx + 6.0F, cy - 6.0F, s, c);
                this.ui.line(cx - 6.0F, cy + 1.5F, cx - 1.5F, cy + 6.0F, s, c);
                this.ui.line(cx + 6.0F, cy - 6.0F, cx + 3.0F, cy - 6.0F, s, c);
                this.ui.line(cx + 6.0F, cy - 6.0F, cx + 6.0F, cy - 3.0F, s, c);
            }
            case "UTILITY" -> {
                this.ui.circleStroke(cx, cy, 3.6F, c, th);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * i / 4.0;
                    this.ui.line(cx + (float)Math.cos(a) * 5.0F, cy + (float)Math.sin(a) * 5.0F, cx + (float)Math.cos(a) * 7.0F, cy + (float)Math.sin(a) * 7.0F, s, c);
                }
            }
            case "SETTINGS" -> {
                for (int i = -1; i <= 1; i++) {
                    this.ui.line(cx - 6.5F, cy + i * 4.5F, cx + 6.5F, cy + i * 4.5F, s, c);
                }
            }
            case "THEME" -> {
                this.ui.circleStroke(cx, cy, 6.5F, c, th);
                this.ui.circle(cx - 2.5F, cy - 2.0F, 1.2F, c);
                this.ui.circle(cx + 2.0F, cy - 2.5F, 1.2F, c);
                this.ui.circle(cx - 3.0F, cy + 2.0F, 1.2F, c);
            }
            case "CONFIGS" -> {
                this.ui.stroke(cx - 7.0F, cy - 4.0F, 14.0F, 10.0F, 2.0F, c, th);
                this.ui.rect(cx - 7.0F, cy - 6.0F, 6.0F, 3.0F, 1.0F, c);
            }
            case "FRIENDS" -> {
                this.ui.circleStroke(cx - 2.5F, cy - 3.0F, 2.8F, c, th);
                this.ui.stroke(cx - 7.0F, cy + 1.5F, 9.0F, 7.0F, 3.5F, c, th);
                this.ui.circleStroke(cx + 4.0F, cy - 3.5F, 2.4F, c, th);
            }
            case "KEYBINDS" -> {
                this.ui.stroke(cx - 7.5F, cy - 5.0F, 15.0F, 10.0F, 2.0F, c, th);
                this.ui.rect(cx - 4.5F, cy - 2.0F, 1.6F, 1.6F, 0.4F, c);
                this.ui.rect(cx - 0.8F, cy - 2.0F, 1.6F, 1.6F, 0.4F, c);
                this.ui.rect(cx + 2.9F, cy - 2.0F, 1.6F, 1.6F, 0.4F, c);
                this.ui.line(cx - 4.0F, cy + 2.2F, cx + 4.0F, cy + 2.2F, s, c);
            }
            default -> this.ui.circle(cx, cy, 2.5F, c);
        }
    }

    void star(float cx, float cy, float r, int c, float w) {
        float[] px = new float[10];
        float[] py = new float[10];
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2.0 + Math.PI * i / 5.0;
            float rr = i % 2 == 0 ? r : r * 0.45F;
            px[i] = cx + (float)Math.cos(a) * rr;
            py[i] = cy + (float)Math.sin(a) * rr;
        }
        for (int i = 0; i < 10; i++) {
            this.ui.line(px[i], py[i], px[(i + 1) % 10], py[(i + 1) % 10], w, c);
        }
    }

    void chevron(float cx, float cy, float turn, int c) {
        if (Icons.has("CHEVRON")) {
            this.ui.icon("CHEVRON", cx, cy, 14.0F, c, turn * 90.0F);
            return;
        }
        double a = Math.PI / 2.0 * turn;
        float cos = (float)Math.cos(a);
        float sin = (float)Math.sin(a);
        float[][] p = {{-2.0F, -4.0F}, {2.0F, 0.0F}, {-2.0F, 4.0F}};
        float[] xs = new float[3];
        float[] ys = new float[3];
        for (int i = 0; i < 3; i++) {
            xs[i] = cx + p[i][0] * cos - p[i][1] * sin;
            ys[i] = cy + p[i][0] * sin + p[i][1] * cos;
        }
        this.ui.line(xs[0], ys[0], xs[1], ys[1], 1.8F, c);
        this.ui.line(xs[1], ys[1], xs[2], ys[2], 1.8F, c);
    }

    List<Module> pool() {
        if (this.query.isEmpty()) {
            return switch (chip) {
                case 2 -> Modules.ALL.stream().filter(m -> m.favorite).sorted(java.util.Comparator.comparing((Module m) -> Lang.t(m.name))).toList();
                case 3 -> List.copyOf(Modules.RECENT);
                default -> Modules.in(tab);
            };
        }
        String q = this.query.toLowerCase(Locale.ROOT);
        List<Module> found = new ArrayList<>();
        for (Module m : Modules.ALL) {
            if (m.name.toLowerCase(Locale.ROOT).contains(q) || Lang.t(m.name).toLowerCase(Locale.ROOT).contains(q)
                || Lang.t(m.description).toLowerCase(Locale.ROOT).contains(q)) {
                found.add(m);
            }
        }
        return found;
    }

    List<Module> visibleModules() {
        List<Module> list = this.pool();
        if (chip == 1) {
            list = list.stream().filter(Module::isActive).toList();
        } else if (chip == 2 && !this.query.isEmpty()) {
            list = list.stream().filter(m -> m.favorite).toList();
        } else if (chip == 3 && !this.query.isEmpty()) {
            list = list.stream().filter(Modules.RECENT::contains).toList();
        }
        return list;
    }

    String emptyText() {
        return Lang.t(switch (chip) {
            case 1 -> "Nothing on here yet. Flip a switch under All.";
            case 2 -> this.query.isEmpty() ? "No favourites yet: click the star on a module to pin it here." : "No favourite matches that search.";
            case 3 -> this.query.isEmpty() ? "Nothing switched yet this session." : "No recent module matches that search.";
            default -> "No module matches that search.";
        });
    }

    /** Starts a scrolling area; returns the content's top y (already scrolled). */
    float beginScroll(float x, float top, float w, float bottom) {
        this.viewTop = top;
        this.viewBottom = bottom;
        this.scroll = animations() ? this.scroll + (this.scrollTarget - this.scroll) * (1.0F - (float)Math.exp(-this.dt * 16.0F)) : this.scrollTarget;
        this.ui.clip(x - 14.0F, top, w + 20.0F, bottom - top);
        return top - this.scroll;
    }

    void endScroll(float x, float w, float contentH) {
        this.ui.unclip();
        float viewH = this.viewBottom - this.viewTop;
        this.maxScroll = Math.max(0.0F, contentH - viewH);
        this.scrollTarget = Math.max(0.0F, Math.min(this.maxScroll, this.scrollTarget));
        if (this.maxScroll > 1.0F) {
            float trackH = viewH - 8.0F;
            float thumb = Math.max(30.0F, trackH * viewH / contentH);
            float ty = this.viewTop + 4.0F + (trackH - thumb) * (this.scroll / this.maxScroll);
            boolean hover = this.over(x + w - 2.0F, this.viewTop, 10.0F, viewH);
            this.ui.rect(x + w + 2.0F, ty, 4.0F, thumb, 2.0F, hover ? SCROLL_H : SCROLL);
        }
    }

    /** Pill switch. p = 0 off, 1 on. */
    void toggle(float x, float y, float w, float h, float p) {
        int acc = this.accent();
        float q = Math.max(0.0F, Math.min(1.0F, p));
        if (style == UiStyle.TERMINAL) {
            String s = q > 0.5F ? "[ ON ]" : "[OFF ]";
            this.ui.textCenter(Ui.F.N12B, s, x + w / 2.0F, y + h / 2.0F + 4.5F, Ui.mix(MUTED, acc, q));
            return;
        }
        if (q > 0.02F && style != UiStyle.SILK) {
            this.ui.glow(x, y, w, h, h / 2.0F, acc, 8.0F, (style == UiStyle.LUMEN ? 0.7F : 0.4F) * q);
        }
        int on = style == UiStyle.VELVET ? Ui.mix(acc, 0xFFFF5CB4, 0.35F) : (style == UiStyle.OBSIDIAN ? Ui.mix(acc, 0xFFF7E6BF, 0.3F) : acc);
        if (style == UiStyle.SILK) {
            this.ui.rect(x, y, w, h, h / 2.0F, Ui.a(acc, 0.33F * q));
            this.ui.stroke(x, y, w, h, h / 2.0F, Ui.mix(0x40FFFFFF, acc, q), 1);
        } else {
            this.ui.rect(x, y, w, h, h / 2.0F, Ui.mix(TRACK, on, q));
        }
        if (q < 0.98F) {
            this.ui.stroke(x, y, w, h, h / 2.0F, Ui.a(KEYLINE, 1.0F - q), 1);
        }
        float k = h - 6.0F;
        float pos = Math.max(-0.06F, Math.min(1.06F, p));
        float kx = x + 3.0F + (w - k - 6.0F) * pos;
        this.ui.circle(kx + k / 2.0F, y + h / 2.0F + 0.6F, k / 2.0F + 0.6F, 0x55000000);
        // some styles use a dark knob when on (Mono's white accent, Obsidian's gold, Lumen's glow)
        this.ui.circle(kx + k / 2.0F, y + h / 2.0F, k / 2.0F, Ui.mix(0xFFFFFFFF, KNOB_ON, q));
    }

    float switchValue(Module m, float fxT) {
        boolean target = m.isActive();
        Integer idx = this.fxOrder.get(m);
        if (fxT >= 0.0F && idx != null && this.fxChanged.contains(m) && fxT < (this.fxRestore ? 0.12F : 0.18F) + Math.min(idx, 24) * 0.045F) {
            target = !target;
        }
        return this.spring("sw_" + m.name, target);
    }

    /** Critically damped-ish spring with a little overshoot, for switches. */
    float spring(String key, boolean on) {
        float goal = on ? 1.0F : 0.0F;
        Float pos = this.anim.get(key);
        if (pos == null || !animations()) {
            this.anim.put(key, goal);
            this.anim.put(key + "_v", 0.0F);
            return goal;
        }
        float vel = this.anim.getOrDefault(key + "_v", 0.0F);
        int steps = Math.max(1, (int)Math.ceil(this.dt / 0.004F));
        float hstep = this.dt / steps;
        float p = pos;
        for (int i = 0; i < steps; i++) {
            float force = (goal - p) * 300.0F - vel * 26.0F;
            vel += force * hstep;
            p += vel * hstep;
        }
        if (Math.abs(p - goal) < 0.0005F && Math.abs(vel) < 0.01F) {
            p = goal;
            vel = 0.0F;
        }
        this.anim.put(key, p);
        this.anim.put(key + "_v", vel);
        return p;
    }

    void settingRow(Setting<?> s, float x, float y, float w, boolean live) {
        int acc = this.accent();
        float midY = y + 11.0F;
        boolean hover = live && this.over(x, y - 4.0F, w, 30.0F);
        this.ui.text(Ui.F.R12, this.ui.fit(Ui.F.R12, Lang.t(s.name), 126.0F), x, y + 15.0F, hover ? BRIGHT : SOFT);
        if (hover && !s.description.isEmpty()) {
            this.hoverTip = Lang.t(s.description);
        }
        float cx = x + 144.0F;
        float right = x + w;
        if (s instanceof Setting.Number n) {
            String v = n.display();
            float vw = Math.max(74.0F, this.ui.width(Ui.F.S11, v) + 4.0F);
            boolean vHover = live && this.over(right - vw, y, vw, 22.0F);
            this.ui.textRight(Ui.F.S11, v, right, y + 15.5F, vHover ? BRIGHT : acc);
            if (vHover) {
                this.ui.rect(right - this.ui.width(Ui.F.S11, v), y + 18.0F, this.ui.width(Ui.F.S11, v), 1.0F, 0.0F, Ui.a(acc, 0.7F));
                this.hoverTip = Lang.t("Click the number to type an exact value");
            }
            float tL = cx;
            float tR = right - vw - 14.0F;
            this.slider(tL, tR, midY, (float)n.ratio(), "sl_" + System.identityHashCode(n), live && (this.over(tL - 6.0F, y, tR - tL + 12.0F, 22.0F) || this.sliding == n));
            if (live) {
                this.hit(Kind.SET_SLIDER, tL - 6.0F, y, tR - tL + 12.0F, 22.0F, s, 0, true);
                this.sliderBounds.put(s, new float[]{tL, tR});
                this.hit(Kind.SET_TYPE, right - vw, y, vw, 22.0F, s, 0, true);
            }
        } else if (s instanceof Setting.Bool b) {
            float on = this.spring("b_" + System.identityHashCode(b), (Boolean)b.get());
            this.toggle(right - 30.0F, y + 3.0F, 30.0F, 16.0F, on);
            if (live) {
                this.hit(Kind.SET_CLICK, right - 40.0F, y - 2.0F, 40.0F, 26.0F, s, 0, true);
            }
        } else if (s instanceof Setting.Color col) {
            int c = (Integer)col.get() | 0xFF000000;
            this.ui.circle(right - 11.0F, midY, 10.0F, SWATCHRING);
            this.ui.circle(right - 11.0F, midY, 8.5F, c);
            if (live) {
                this.hit(Kind.SET_CLICK, right - 24.0F, y - 2.0F, 26.0F, 26.0F, s, 0, true);
            }
        } else {
            String v = s instanceof Setting.Action ? Lang.t("Run") : Lang.t(s.display());
            v = this.ui.fit(Ui.F.S11, v, 200.0F);
            float cw = this.ui.width(Ui.F.S11, v) + 24.0F;
            boolean ch = live && this.over(right - cw, y - 2.0F, cw, 26.0F);
            float a = this.approach("chipset_" + System.identityHashCode(s), ch, 14.0F);
            this.ui.box(right - cw, y - 2.0F, cw, 26.0F, 7.0F, Ui.a(acc, 0.1F + 0.08F * a), Ui.a(acc, 0.25F + 0.3F * a));
            this.ui.text(Ui.F.S11, v, right - cw + 12.0F, y + 15.0F, acc);
            if (live) {
                this.hit(Kind.SET_CLICK, right - cw, y - 2.0F, cw, 26.0F, s, 0, true);
            }
        }
    }

    final Map<Object, float[]> sliderBounds = new HashMap<>();

    void slider(float l, float r, float midY, float ratio, String key, boolean active) {
        int acc = this.accent();
        float shown = this.approach(key, ratio, 22.0F);
        float fill = l + (r - l) * shown;
        this.ui.rect(l, midY - 2.0F, r - l, 4.0F, 2.0F, SLTRACK);
        if (fill > l + 0.5F) {
            this.ui.rect(l, midY - 2.0F, fill - l, 4.0F, 2.0F, acc);
        }
        float grow = this.approach(key + "_k", active, 14.0F);
        float kr = 6.5F + 1.6F * grow;
        this.ui.circle(fill, midY, kr + 3.0F, Ui.a(acc, 0.33F));
        this.ui.circle(fill, midY, kr, 0xFFFFFFFF);
    }

    void bindRow(Module m, float x, float y, float w, boolean live) {
        int acc = this.accent();
        this.ui.text(Ui.F.R12, Lang.t("Keybind"), x, y + 15.0F, SOFT);
        boolean waiting = this.binding == m;
        String key = waiting ? Lang.t("Press a key...") : (m.keybind >= 0 ? keyLabel(m) : Lang.t("None"));
        this.keyChip(key, x + w, y - 1.0F, waiting, m.keybind >= 0, live, m);
    }

    void keyChip(String key, float right, float y, boolean waiting, boolean bound, boolean live, Module m) {
        int acc = this.accent();
        float cw = this.ui.width(Ui.F.S11, key) + 22.0F;
        float x = right - cw;
        boolean hv = live && this.over(x, y, cw, 24.0F);
        if (waiting) {
            float pulse = 0.5F + 0.5F * (float)Math.sin(System.currentTimeMillis() / 190.0);
            this.ui.glow(x, y, cw, 24.0F, 6.0F, acc, 8.0F, 0.5F * pulse);
        }
        this.ui.box(x, y, cw, 24.0F, 6.0F, waiting ? Ui.a(acc, 0.16F) : (hv ? KEYBG_H : KEYBG), waiting ? acc : (hv ? Ui.a(acc, 0.5F) : KEYLINE));
        this.ui.text(Ui.F.S11, key, x + 11.0F, y + 16.0F, waiting || bound ? Ui.mix(KEYTXT, acc, waiting ? 1.0F : 0.55F) : DIM);
        if (live) {
            this.hit(Kind.BIND, x, y, cw, 24.0F, m, 0, true);
            if (hv) {
                this.hoverTip = Lang.t("Click, then press a key. Right click clears it.");
            }
        }
    }

    static String keyLabel(Module m) {
        String mods = ((m.keyMods & 2) != 0 ? "Ctrl + " : "") + ((m.keyMods & 1) != 0 ? "Shift + " : "") + ((m.keyMods & 4) != 0 ? "Alt + " : "");
        return mods + Type.KEYSYM.getOrCreate(m.keybind).getDisplayName().getString();
    }

    static Setting.Bool interfaceBool(String name) {
        for (Setting<?> s : Modules.interfaceModule.settings) {
            if (s.name.equals(name) && s instanceof Setting.Bool b) {
                return b;
            }
        }
        return null;
    }

    List<String> wrap(String text, float max) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String test = line.isEmpty() ? word : line + " " + word;
            if (this.ui.width(Ui.F.R11, test) > max && !line.isEmpty()) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(test);
            }
        }
        if (!line.isEmpty()) {
            out.add(line.toString());
        }
        return out;
    }

    // ------------------------------------------------------------------ ALL OFF effect

    float fxTime() {
        if (this.fxStart == 0L || !animations()) {
            return -1.0F;
        }
        long e = System.currentTimeMillis() - this.fxStart;
        return e > FX_MS ? -1.0F : e / 1000.0F;
    }

    float cardFx(Module m, float fxT) {
        Integer idx = this.fxOrder.get(m);
        if (fxT < 0.0F || idx == null) {
            return 0.0F;
        }
        float lt = fxT - (this.fxRestore ? 0.08F : 0.06F) - Math.min(idx, 24) * 0.045F;
        if (lt < 0.0F || lt > 0.7F) {
            return 0.0F;
        }
        float k = lt / 0.7F;
        if (this.fxRestore) {
            return k < 0.45F ? k / 0.45F : 1.0F - (k - 0.45F) / 0.55F;
        }
        if (k < 0.3F) {
            return k / 0.3F;
        }
        if (k < 0.55F) {
            return 1.0F - 2.0F * (k - 0.3F) / 0.25F;
        }
        return -1.0F + (k - 0.55F) / 0.45F;
    }

    static float outBack(float t) {
        t = Math.max(0.0F, Math.min(1.0F, t));
        float c1 = 1.25F;
        float q = t - 1.0F;
        return 1.0F + (c1 + 1.0F) * q * q * q + c1 * q * q;
    }

    enum Kind {
        NAV_CAT, NAV_GEN, SEARCH, CHIP, VIEW_MODE, ALL_OFF, ROW, ROW_TOGGLE, SET_SLIDER, SET_TYPE, SET_CLICK, BIND, PREF, PREF_SLIDER,
        SWATCH, INPUT_CONFIG, INPUT_FRIEND, CONFIG_SAVE, CONFIG_MORE, CONFIG_LOAD, CONFIG_DELETE, FRIEND_ADD, FRIEND_REMOVE, PRESET, FOCUS_PICK, CONFIG_COPY, CONFIG_PASTE, STAR
    }

    record Hit(Kind kind, float x1, float y1, float x2, float y2, Object ref, int index) {
    }
}

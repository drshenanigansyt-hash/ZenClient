package fr.allan.zenclient.gui;

import com.mojang.blaze3d.platform.InputConstants.Type;
import com.mojang.logging.LogUtils;
import fr.allan.zenclient.ZenClient;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.Updater;
import fr.allan.zenclient.util.ZenSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.FormattedCharSequence;
import org.slf4j.Logger;

/**
 * The Library menu, in the style of the Companion window: a sidebar (All modules / Enabled / Favorites and every category
 * with its count), typing anywhere searches, the modules are cards (switch, description, settings count, favourite star)
 * and a module's settings open in a panel on the right. Interface ▸ Menu style picks it or the classic menu for Right
 * Shift; Tab switches between the two. Favourites and keybinds are the same ones the classic menu uses.
 */
public class LibraryScreen extends Screen {
    private static final int SIDE_W = 112;
    private static final int SIDE_COMPACT = 30;
    private static final int TOP_H = 26;
    private static final int STATUS_H = 15;
    private static final int CARD_H = 72;
    private static final int MIN_CARD_W = 150;
    private static final int GAP = 6;
    private static final int DRAWER_W = 196;
    private static final int PANEL = 0xFF131319;
    private static final int PANEL2 = 0xFF19191F;
    private static final int SIDE = 0xFF0E0E14;
    private static final int BG = 0xF20B0B10;
    private static final int LINE = 0x14FFFFFF;
    private static final int LINE2 = 0x26FFFFFF;
    private static final int MUTED = 0xFF9393A6;
    private static final int FAINT = 0xFF66667A;
    private static final int GOOD = 0xFF3DDC97;
    private static final int GOLD = 0xFFFFCF5C;

    private enum Filter { ALL, ENABLED, FAVORITES }

    private enum Kind { NAV, PILL, CARD, TOGGLE, OPEN, STAR, CLOSE, DRAWER, DRAWER_TOGGLE, BIND, SETTING, TYPE_VALUE, PREV, NEXT, CLASSIC }

    private record Hit(Kind kind, int x1, int y1, int x2, int y2, Module module, Setting<?> setting, Category category, Filter filter, int a, int b) {
        boolean contains(double x, double y) {
            return x >= this.x1 && x < this.x2 && y >= this.y1 && y < this.y2;
        }
    }

    // what the menu showed last time, kept while the game runs
    private static Category category;
    private static Filter filter = Filter.ALL;
    private static Module open;

    private final List<Hit> hits = new ArrayList<>();
    private String query = "";
    private String hoverText = "";
    private int gridScroll;
    private int maxGridScroll;
    private int drawerScroll;
    private int maxDrawerScroll;
    private Setting.Number sliding;
    private int slideL;
    private int slideR;
    private Module binding;
    private long openedAt;
    private int x0;
    private int y0;
    private int w;
    private int h;
    private int side;
    private boolean clipped;
    private static final Logger LOGGER = LogUtils.getLogger();

    public LibraryScreen() {
        super(Component.literal("ZenClient"));
    }

    @Override
    protected void init() {
        if (this.openedAt == 0L) {
            this.openedAt = System.currentTimeMillis();
            sound(ZenSounds.OPEN);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Config.save();
        sound(ZenSounds.CLOSE);
        super.onClose();
    }

    private static void sound(SoundEvent sound) {
        if (Modules.interfaceModule != null && Modules.interfaceModule.uiSounds()) {
            ZenSounds.play(sound, 0.35F);
        }
    }

    private static int accent() {
        return ThemeManager.current().accent | 0xFF000000;
    }

    private static int accent2() {
        return ThemeManager.current().accent2 | 0xFF000000;
    }

    private static int text() {
        return ThemeManager.current().text | 0xFF000000;
    }

    /** A rounded box: a 1px border colour around a fill. */
    private static void box(GuiGraphics g, int x1, int y1, int x2, int y2, int fill, int border) {
        Draw.round(g, x1, y1, x2, y2, border);
        Draw.round(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, fill);
    }

    private static int tint(int color, float amount) {
        return Draw.lerp(PANEL, color | 0xFF000000, amount);
    }

    private String fit(String s, int width) {
        if (this.font.width(s) <= width) {
            return s;
        }
        return this.font.plainSubstrByWidth(s, Math.max(0, width - this.font.width(".."))) + "..";
    }

    private void small(GuiGraphics g, String s, float x, float y, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.75F, 0.75F);
        g.drawString(this.font, s, 0, 0, color);
        g.pose().popMatrix();
    }

    private void big(GuiGraphics g, String s, float x, float y, int color, float size) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size, size);
        g.drawString(this.font, Component.literal(s).withStyle(ChatFormatting.BOLD), 0, 0, color);
        g.pose().popMatrix();
    }

    private static boolean inside(int mx, int my, int x1, int y1, int x2, int y2) {
        return mx >= x1 && mx < x2 && my >= y1 && my < y2;
    }

    private void add(Kind kind, int x1, int y1, int x2, int y2, Module m, Setting<?> s, Category c, Filter f, int a, int b) {
        this.hits.add(new Hit(kind, x1, y1, x2, y2, m, s, c, f, a, b));
    }

    private static String glyph(Category c) {
        if (c == null) {
            return "▦";
        }
        return switch (c) {
            case RENDER -> "◉";
            case CAMERA -> "◎";
            case HUD -> "▣";
            case TRAINING -> "✦";
            case BUILD -> "▤";
            case STYLE -> "✿";
            case COMBAT -> "⚔";
            case UTILITY -> "⚙";
            case MOVEMENT -> "➤";
            case BEDWARS -> "▬";
        };
    }

    private static List<Module> listed() {
        return Modules.ALL.stream().filter(Module::showInList).toList();
    }

    private List<Module> shown() {
        String q = this.query.toLowerCase(Locale.ROOT).trim();
        List<Module> out = new ArrayList<>();
        for (Module m : category == null ? listed() : Modules.in(category).stream().filter(Module::showInList).toList()) {
            if (filter == Filter.ENABLED && !m.isActive() || filter == Filter.FAVORITES && !m.favorite) {
                continue;
            }
            if (!q.isEmpty()) {
                StringBuilder hay = new StringBuilder(Lang.t(m.name)).append(' ').append(m.name).append(' ').append(Lang.t(m.description));
                for (Setting<?> s : m.settings) {
                    hay.append(' ').append(Lang.t(s.name));
                }
                String all = hay.toString().toLowerCase(Locale.ROOT);
                boolean every = true;
                for (String word : q.split("\\s+")) {
                    every &= all.contains(word);
                }
                if (!every) {
                    continue;
                }
            }
            out.add(m);
        }
        return out;
    }

    // ---------- drawing ----------

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        this.hits.clear();
        this.hoverText = "";
        int margin = 8;
        this.w = Math.min(this.width - margin * 2, 880);
        this.h = Math.min(this.height - margin * 2, 500);
        this.x0 = (this.width - this.w) / 2;
        this.y0 = (this.height - this.h) / 2;
        this.side = this.w < 470 ? SIDE_COMPACT : SIDE_W;
        g.fill(0, 0, this.width, this.height, 0x99000000);

        float in = Math.min(1.0F, (System.currentTimeMillis() - this.openedAt) / 160.0F);
        boolean animate = Modules.interfaceModule != null && Modules.interfaceModule.menuAnimations() && in < 1.0F;
        if (animate) {
            float s = 0.96F + 0.04F * (1.0F - (1.0F - in) * (1.0F - in));
            g.pose().pushMatrix();
            g.pose().translate(this.width / 2.0F, this.height / 2.0F);
            g.pose().scale(s, s);
            g.pose().translate(-this.width / 2.0F, -this.height / 2.0F);
        }

        try {
            box(g, this.x0, this.y0, this.x0 + this.w, this.y0 + this.h, BG, LINE2);
            this.drawSidebar(g, mx, my);
            this.drawTop(g, mx, my);
            this.drawLibrary(g, mx, my);
            if (open != null) {
                this.drawDrawer(g, mx, my);
            }
            this.drawStatus(g);
        } catch (RuntimeException e) {
            // never let this menu take the game down: back to the classic one
            LOGGER.warn("[ZenClient] Library menu failed to draw, opening the classic menu", e);
            if (this.clipped) {
                g.disableScissor();
                this.clipped = false;
            }
            open = null;
            this.minecraft.execute(this::openClassic);
        } finally {
            if (animate) {
                g.pose().popMatrix();
            }
        }
    }

    private void clip(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.enableScissor(x1, y1, x2, y2);
        this.clipped = true;
    }

    private void unclip(GuiGraphics g) {
        g.disableScissor();
        this.clipped = false;
    }

    private void drawSidebar(GuiGraphics g, int mx, int my) {
        int x1 = this.x0 + 1;
        int x2 = this.x0 + this.side;
        boolean compact = this.side == SIDE_COMPACT;
        g.fill(x1, this.y0 + 1, x2, this.y0 + this.h - 1, SIDE);
        g.fill(x2, this.y0 + 1, x2 + 1, this.y0 + this.h - 1, LINE);

        // brand
        int lx = compact ? x1 + (this.side - 18) / 2 : x1 + 9;
        int ly = this.y0 + 8;
        Draw.gradientV(g, lx, ly, lx + 18, ly + 18, accent(), accent2());
        g.drawCenteredString(this.font, Component.literal("Z").withStyle(ChatFormatting.BOLD), lx + 9, ly + 5, 0xFFFFFFFF);
        if (!compact) {
            g.drawString(this.font, Component.literal("ZenClient").withStyle(ChatFormatting.BOLD), lx + 24, ly + 1, text());
            this.small(g, Lang.t("LIBRARY"), lx + 24, ly + 11, FAINT);
        }
        g.fill(x1 + 6, this.y0 + 32, x2 - 6, this.y0 + 33, LINE);

        int y = this.y0 + 38;
        if (!compact) {
            this.small(g, Lang.t("CLIENT"), x1 + 9, y, FAINT);
        }
        y += compact ? 2 : 9;
        long on = listed().stream().filter(Module::isActive).count();
        long favs = listed().stream().filter(m -> m.favorite).count();
        y = this.navItem(g, mx, my, y, "▦", Lang.t("All modules"), listed().size(), category == null && filter == Filter.ALL, null, Filter.ALL);
        y = this.navItem(g, mx, my, y, "✔", Lang.t("Enabled"), on, category == null && filter == Filter.ENABLED, null, Filter.ENABLED);
        y = this.navItem(g, mx, my, y, "★", Lang.t("Favorites"), favs, category == null && filter == Filter.FAVORITES, null, Filter.FAVORITES);

        y += 4;
        if (!compact) {
            this.small(g, Lang.t("CATEGORIES"), x1 + 9, y, FAINT);
        }
        y += compact ? 2 : 9;
        int footTop = this.y0 + this.h - STATUS_H - 44;
        for (Category c : Category.values()) {
            long count = Modules.in(c).stream().filter(Module::showInList).count();
            if (count == 0 || y + 15 > footTop) {
                continue;
            }
            y = this.navItem(g, mx, my, y, glyph(c), Lang.t(c.title), count, category == c, c, Filter.ALL);
        }

        // foot: the classic menu, and who you are
        g.fill(x1 + 6, footTop, x2 - 6, footTop + 1, LINE);
        int cy = footTop + 4;
        boolean hover = inside(mx, my, x1 + 4, cy, x2 - 4, cy + 14);
        if (hover) {
            box(g, x1 + 4, cy, x2 - 4, cy + 14, 0xFF1C1C25, LINE);
            this.hoverText = Lang.t("Open the classic menu (Tab)");
        }
        g.drawString(this.font, "⇄", compact ? x1 + (this.side - 6) / 2 : x1 + 10, cy + 3, MUTED);
        if (!compact) {
            g.drawString(this.font, Lang.t("Classic menu"), x1 + 22, cy + 3, hover ? text() : MUTED);
            this.small(g, "Tab", x2 - 22, cy + 4, FAINT);
        }
        this.add(Kind.CLASSIC, x1 + 4, cy, x2 - 4, cy + 14, null, null, null, null, 0, 0);

        int py = cy + 18;
        box(g, x1 + 4, py, x2 - 4, py + 20, PANEL, LINE);
        String name = this.minecraft.player != null ? this.minecraft.player.getName().getString() : Lang.t("In the menus");
        int ax = compact ? x1 + (this.side - 14) / 2 : x1 + 8;
        Draw.gradientV(g, ax, py + 3, ax + 14, py + 17, accent(), accent2());
        g.drawCenteredString(this.font, name.substring(0, 1).toUpperCase(Locale.ROOT), ax + 7, py + 6, 0xFFFFFFFF);
        if (!compact) {
            g.drawString(this.font, this.fit(name, this.side - 34), ax + 19, py + 3, text());
            ServerData server = this.minecraft.getCurrentServer();
            String where = server != null ? server.ip : this.minecraft.hasSingleplayerServer() ? Lang.t("Singleplayer") : Lang.t("Not in a world");
            this.small(g, this.fit(where, (int)((this.side - 34) / 0.75F)), ax + 19, py + 12, FAINT);
        }
    }

    private int navItem(GuiGraphics g, int mx, int my, int y, String icon, String label, long count, boolean selected, Category c, Filter f) {
        int x1 = this.x0 + 5;
        int x2 = this.x0 + this.side - 4;
        boolean hover = inside(mx, my, x1, y, x2, y + 14);
        if (selected) {
            box(g, x1, y, x2, y + 14, tint(accent(), 0.16F), Draw.fade(accent(), 0.55F));
        } else if (hover) {
            box(g, x1, y, x2, y + 14, 0xFF1C1C25, 0xFF1C1C25);
        }
        boolean compact = this.side == SIDE_COMPACT;
        int ix = compact ? x1 + (x2 - x1 - this.font.width(icon)) / 2 : x1 + 5;
        g.drawString(this.font, icon, ix, y + 3, selected ? Draw.lerp(accent(), 0xFFFFFFFF, 0.4F) : MUTED);
        if (!compact) {
            g.drawString(this.font, this.fit(label, x2 - x1 - 40), x1 + 17, y + 3, selected || hover ? text() : MUTED);
            String n = String.valueOf(count);
            this.small(g, n, x2 - 5 - this.font.width(n) * 0.75F, y + 4, selected ? MUTED : FAINT);
        } else if (hover) {
            this.hoverText = label + " (" + count + ")";
        }
        this.add(Kind.NAV, x1, y, x2, y + 14, null, null, c, f, 0, 0);
        return y + 16;
    }

    private void drawTop(GuiGraphics g, int mx, int my) {
        int x1 = this.x0 + this.side + 1;
        int x2 = this.x0 + this.w - 1;
        int y = this.y0 + 1;
        g.fill(x1, y + TOP_H, x2, y + TOP_H + 1, LINE);
        String crumb = category != null ? Lang.t(category.title) : Lang.t(filter == Filter.ENABLED ? "Enabled" : filter == Filter.FAVORITES ? "Favorites" : "Modules");
        g.drawString(this.font, glyph(category), x1 + 12, y + 9, MUTED);
        g.drawString(this.font, crumb, x1 + 24, y + 9, text());

        // the search box: typing anywhere goes into it
        int sw = Math.min(170, (x2 - x1) / 2 - 10);
        int sx2 = x2 - 10;
        int sx1 = sx2 - sw;
        box(g, sx1, y + 5, sx2, y + 21, PANEL, this.query.isEmpty() ? LINE2 : Draw.fade(accent(), 0.7F));
        g.drawString(this.font, "⌕", sx1 + 6, y + 9, FAINT);
        if (this.query.isEmpty()) {
            g.drawString(this.font, this.fit(Lang.t("Type to search modules or settings"), sw - 24), sx1 + 17, y + 9, FAINT);
        } else {
            boolean caret = System.currentTimeMillis() / 500L % 2L == 0L;
            g.drawString(this.font, this.fit(this.query, sw - 26) + (caret ? "_" : ""), sx1 + 17, y + 9, text());
        }
    }

    private void drawLibrary(GuiGraphics g, int mx, int my) {
        int cx1 = this.x0 + this.side + 14;
        int cx2 = this.x0 + this.w - 14;
        int y = this.y0 + TOP_H + 10;
        List<Module> shown = this.shown();
        long on = listed().stream().filter(Module::isActive).count();

        this.small(g, Lang.t("MODULE LIBRARY"), cx1, y, FAINT);
        String title = category != null ? Lang.t(category.title)
            : Lang.t(filter == Filter.ENABLED ? "Enabled" : filter == Filter.FAVORITES ? "Favorites" : "All modules");
        this.big(g, title, cx1, y + 9, text(), 1.6F);
        int titleW = (int)(this.font.width(Component.literal(title).withStyle(ChatFormatting.BOLD)) * 1.6F);
        String sub = Lang.f("%d modules · %d enabled", listed().size(), on) + (this.query.isEmpty() ? "" : " · " + Lang.f("%d found", shown.size()));
        g.drawString(this.font, this.fit(sub, cx2 - cx1 - titleW - 10), cx1 + titleW + 10, y + 14, MUTED);

        // All / Enabled / Favorites
        int py = y + 28;
        int px = cx1;
        for (Filter f : Filter.values()) {
            String label = Lang.t(f == Filter.ALL ? "All" : f == Filter.ENABLED ? "Enabled" : "Favorites");
            int pw = this.font.width(label) + 16;
            boolean sel = filter == f;
            boolean hover = inside(mx, my, px, py, px + pw, py + 15);
            box(g, px, py, px + pw, py + 15, sel ? accent() : hover ? 0xFF1C1C25 : PANEL, sel ? accent() : LINE2);
            g.drawString(this.font, label, px + 8, py + 4, sel ? 0xFFFFFFFF : hover ? text() : MUTED);
            this.add(Kind.PILL, px, py, px + pw, py + 15, null, null, null, f, 0, 0);
            px += pw + 5;
        }

        int top = py + 22;
        int bottom = this.y0 + this.h - STATUS_H - 6;
        int cols = Math.max(1, (cx2 - cx1 + GAP) / (MIN_CARD_W + GAP));
        int cw = (cx2 - cx1 - GAP * (cols - 1)) / cols;
        int rows = (shown.size() + cols - 1) / cols;
        this.maxGridScroll = Math.max(0, rows * (CARD_H + GAP) - GAP - (bottom - top));
        this.gridScroll = Math.max(0, Math.min(this.maxGridScroll, this.gridScroll));
        if (shown.isEmpty()) {
            String empty = filter == Filter.FAVORITES && this.query.isEmpty() ? Lang.t("No favorites yet: click a card's star to add it here") : Lang.t("No module matches");
            g.drawCenteredString(this.font, empty, (cx1 + cx2) / 2, top + 30, FAINT);
            return;
        }
        this.clip(g, cx1 - 2, top, cx2 + 2, bottom);
        for (int i = 0; i < shown.size(); i++) {
            int cx = cx1 + i % cols * (cw + GAP);
            int cy = top + i / cols * (CARD_H + GAP) - this.gridScroll;
            if (cy + CARD_H >= top && cy <= bottom) {
                this.drawCard(g, shown.get(i), cx, cy, cw, mx, my, top, bottom);
            }
        }
        this.unclip(g);
        if (this.maxGridScroll > 0) {
            int track = bottom - top;
            int thumb = Math.max(16, track * track / (track + this.maxGridScroll));
            int ty = top + (track - thumb) * this.gridScroll / this.maxGridScroll;
            g.fill(cx2 + 6, top, cx2 + 8, bottom, LINE);
            g.fill(cx2 + 6, ty, cx2 + 8, ty + thumb, accent());
        }
    }

    private void drawCard(GuiGraphics g, Module m, int x, int y, int cw, int mx, int my, int clipTop, int clipBottom) {
        boolean visible = my >= clipTop && my < clipBottom;
        boolean hover = visible && inside(mx, my, x, y, x + cw, y + CARD_H);
        boolean on = m.isActive();
        int border = open == m ? accent() : on ? Draw.fade(accent(), 0.6F) : hover ? LINE2 : LINE;
        box(g, x, y, x + cw, y + CARD_H, on ? tint(accent(), 0.07F) : PANEL, border);
        // the whole card first, so its switch, settings chip and star (added after) win the click
        if (visible) {
            this.add(Kind.CARD, x, y, x + cw, y + CARD_H, m, null, null, null, 0, 0);
        }

        // icon tile, name, live info, switch
        box(g, x + 8, y + 8, x + 26, y + 26, tint(accent(), 0.2F), tint(accent(), 0.45F));
        String glyph = glyph(m.category);
        g.drawString(this.font, glyph, x + 17 - this.font.width(glyph) / 2, y + 13, Draw.lerp(accent(), 0xFFFFFFFF, 0.45F));
        int nameW = cw - 32 - 44;
        g.drawString(this.font, Component.literal(this.fit(Lang.t(m.name), nameW)).withStyle(ChatFormatting.BOLD), x + 32, y + 9, text());
        String info = m.info();
        if (info != null && !info.isEmpty()) {
            this.small(g, this.fit(info, (int)(nameW / 0.75F)), x + 32, y + 19, FAINT);
        }
        int tx = x + cw - 38;
        Draw.bigToggle(g, tx, y + 10, on ? 1.0F : 0.0F, ThemeManager.current());
        if (visible) {
            this.add(Kind.TOGGLE, tx - 2, y + 6, tx + 32, y + 28, m, null, null, null, 0, 0);
        }

        // two lines of description, the second cut with ".." when there is more
        List<FormattedCharSequence> lines = this.font.split(Component.literal(Lang.t(m.description)), cw - 16);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            if (i == 1 && lines.size() > 2) {
                String line = this.fit(plain(lines.get(1)), cw - 16 - this.font.width("..")) + "..";
                g.drawString(this.font, line.replace("....", ".."), x + 8, y + 31 + i * 10, MUTED);
            } else {
                g.drawString(this.font, lines.get(i), x + 8, y + 31 + i * 10, MUTED);
            }
        }

        // settings count and favourite star
        int fy = y + CARD_H - 18;
        int n = m.settings.size();
        String chip = n == 0 ? Lang.t("No settings") : "≡ " + (n == 1 ? Lang.t("1 setting") : Lang.f("%d settings", n)) + " ›";
        int chipW = this.font.width(chip) + 12;
        boolean chipHover = visible && n > 0 && inside(mx, my, x + 8, fy, x + 8 + chipW, fy + 13);
        box(g, x + 8, fy, x + 8 + chipW, fy + 13, PANEL2, chipHover ? Draw.fade(accent(), 0.7F) : LINE2);
        g.drawString(this.font, chip, x + 14, fy + 3, n == 0 ? FAINT : chipHover ? text() : MUTED);
        if (visible && n > 0) {
            this.add(Kind.OPEN, x + 8, fy, x + 8 + chipW, fy + 13, m, null, null, null, 0, 0);
        }
        int stx = x + cw - 22;
        boolean starHover = visible && inside(mx, my, stx, fy, stx + 14, fy + 13);
        box(g, stx, fy, stx + 14, fy + 13, PANEL2, m.favorite ? Draw.fade(GOLD, 0.5F) : starHover ? LINE2 : LINE);
        g.drawString(this.font, m.favorite ? "★" : "☆", stx + 4, fy + 3, m.favorite ? GOLD : starHover ? text() : FAINT);
        if (visible) {
            this.add(Kind.STAR, stx, fy, stx + 14, fy + 13, m, null, null, null, 0, 0);
        }
        if (hover && this.hoverText.isEmpty()) {
            this.hoverText = this.binding == m ? Lang.t("Press a key to bind it, Escape clears") : Lang.t("Click: settings · middle click: keybind");
        }
    }

    private static String plain(FormattedCharSequence line) {
        StringBuilder b = new StringBuilder();
        line.accept((index, style, cp) -> {
            b.appendCodePoint(cp);
            return true;
        });
        return b.toString();
    }

    private void drawDrawer(GuiGraphics g, int mx, int my) {
        int x1 = this.x0 + this.w - DRAWER_W;
        int x2 = this.x0 + this.w - 1;
        int y1 = this.y0 + 1;
        int y2 = this.y0 + this.h - STATUS_H;
        Module m = open;
        // dim the library behind it; a click there closes the panel
        g.fill(this.x0 + this.side + 1, y1, x1, y2, 0x88000000);
        this.add(Kind.CLOSE, this.x0 + this.side + 1, y1, x1, y2, null, null, null, null, 0, 0);
        g.fill(x1, y1, x2, y2, SIDE);
        g.fill(x1, y1, x1 + 1, y2, LINE2);
        this.add(Kind.DRAWER, x1, y1, x2, y2, null, null, null, null, 0, 0);

        // header
        box(g, x1 + 10, y1 + 10, x1 + 30, y1 + 30, tint(accent(), 0.2F), tint(accent(), 0.45F));
        String glyph = glyph(m.category);
        g.drawString(this.font, glyph, x1 + 20 - this.font.width(glyph) / 2, y1 + 16, Draw.lerp(accent(), 0xFFFFFFFF, 0.45F));
        g.drawString(this.font, Component.literal(this.fit(Lang.t(m.name), DRAWER_W - 90)).withStyle(ChatFormatting.BOLD), x1 + 36, y1 + 11, text());
        int n = m.settings.size();
        this.small(g, Lang.t(m.category.title) + " · " + (n == 1 ? Lang.t("1 setting") : Lang.f("%d settings", n)), x1 + 36, y1 + 22, FAINT);
        int tx = x2 - 58;
        Draw.bigToggle(g, tx, y1 + 13, m.isActive() ? 1.0F : 0.0F, ThemeManager.current());
        this.add(Kind.DRAWER_TOGGLE, tx - 2, y1 + 9, tx + 32, y1 + 31, m, null, null, null, 0, 0);
        boolean xHover = inside(mx, my, x2 - 22, y1 + 10, x2 - 8, y1 + 24);
        box(g, x2 - 22, y1 + 10, x2 - 8, y1 + 24, PANEL, xHover ? LINE2 : LINE);
        g.drawString(this.font, "×", x2 - 18, y1 + 13, xHover ? text() : MUTED);
        this.add(Kind.CLOSE, x2 - 22, y1 + 10, x2 - 8, y1 + 24, null, null, null, null, 0, 0);

        int y = y1 + 38;
        List<FormattedCharSequence> desc = this.font.split(Component.literal(Lang.t(m.description)), DRAWER_W - 22);
        for (int i = 0; i < Math.min(4, desc.size()); i++) {
            g.drawString(this.font, desc.get(i), x1 + 11, y, MUTED);
            y += 10;
        }
        String info = m.info();
        if (info != null && !info.isEmpty()) {
            int iw = Math.min(DRAWER_W - 22, this.font.width(info) + 10);
            box(g, x1 + 10, y + 2, x1 + 10 + iw, y + 14, PANEL2, LINE);
            g.drawString(this.font, this.fit(info, iw - 10), x1 + 15, y + 4, text());
            y += 16;
        }
        y += 4;
        g.fill(x1 + 10, y, x2 - 10, y + 1, LINE);

        // keybind and settings, scrolling
        int listTop = y + 3;
        int listBottom = y2 - 4;
        int contentH = 22;
        for (Setting<?> s : m.settings) {
            contentH += this.rowHeight(s);
        }
        this.maxDrawerScroll = Math.max(0, contentH - (listBottom - listTop));
        this.drawerScroll = Math.max(0, Math.min(this.maxDrawerScroll, this.drawerScroll));
        this.clip(g, x1 + 1, listTop, x2, listBottom);
        int ry = listTop - this.drawerScroll;
        int rx1 = x1 + 8;
        int rx2 = x2 - 10;
        boolean bindHover = inside(mx, my, rx1, Math.max(ry, listTop), rx2, Math.min(ry + 20, listBottom));
        if (bindHover) {
            Draw.round(g, rx1, ry + 1, rx2, ry + 19, 0xFF1C1C25);
            this.hoverText = Lang.t("Click, then press a key. Escape clears it");
        }
        g.drawString(this.font, Lang.t("Keybind"), rx1 + 4, ry + 6, text());
        String key = this.binding == m ? Lang.t("press a key") : m.keybind >= 0 ? keyName(m) : Lang.t("none");
        int kw = this.font.width(key) + 10;
        box(g, rx2 - kw, ry + 3, rx2, ry + 17, PANEL2, this.binding == m ? accent2() : LINE2);
        g.drawString(this.font, key, rx2 - kw + 5, ry + 6, this.binding == m ? accent2() : text());
        this.add(Kind.BIND, rx1, Math.max(ry, listTop), rx2, Math.min(ry + 20, listBottom), m, null, null, null, 0, 0);
        ry += 22;
        for (Setting<?> s : m.settings) {
            int rh = this.rowHeight(s);
            if (ry + rh > listTop && ry < listBottom) {
                this.drawSetting(g, s, rx1, ry, rx2, rh, mx, my, listTop, listBottom);
            }
            ry += rh;
        }
        this.unclip(g);
        if (this.maxDrawerScroll > 0) {
            int track = listBottom - listTop;
            int thumb = Math.max(16, track * track / (track + this.maxDrawerScroll));
            int ty = listTop + (track - thumb) * this.drawerScroll / this.maxDrawerScroll;
            g.fill(x2 - 4, listTop, x2 - 2, listBottom, LINE);
            g.fill(x2 - 4, ty, x2 - 2, ty + thumb, accent());
        }
    }

    private int rowHeight(Setting<?> s) {
        return s instanceof Setting.Number ? 32 : 22;
    }

    private void drawSetting(GuiGraphics g, Setting<?> s, int x1, int y, int x2, int rh, int mx, int my, int clipTop, int clipBottom) {
        int top = Math.max(y, clipTop);
        int bottom = Math.min(y + rh, clipBottom);
        boolean hover = inside(mx, my, x1, top, x2, bottom);
        if (hover) {
            Draw.round(g, x1, y + 1, x2, y + rh - 1, 0xFF1C1C25);
            if (!s.description.isEmpty()) {
                this.hoverText = Lang.t(s.description) + "  ·  " + Lang.t("right click resets");
            }
        }
        g.fill(x1 + 2, y + rh - 1, x2 - 2, y + rh, LINE);
        // the row first, so the controls inside it (added after) win the click
        this.add(Kind.SETTING, x1, top, x2, bottom, null, s, null, null, x1 + 6, x2 - 6);
        int labelMax = (x2 - x1) / 2 - 6;
        g.drawString(this.font, this.fit(Lang.t(s.name), labelMax + (s instanceof Setting.Bool || s instanceof Setting.Color ? 40 : 0)), x1 + 4, y + 7, text());

        if (s instanceof Setting.Bool b) {
            Draw.bigToggle(g, x2 - 34, y + 4, (Boolean)b.get() ? 1.0F : 0.0F, ThemeManager.current());
        } else if (s instanceof Setting.Color c) {
            box(g, x2 - 22, y + 4, x2 - 4, y + 18, (Integer)c.get() | 0xFF000000, LINE2);
        } else if (s instanceof Setting.Number num) {
            String value = num.display();
            int vw = this.font.width(value) + 10;
            boolean overValue = inside(mx, my, x2 - vw, Math.max(y + 3, clipTop), x2, Math.min(y + 17, clipBottom));
            box(g, x2 - vw, y + 3, x2, y + 17, PANEL2, overValue ? accent2() : LINE2);
            g.drawString(this.font, value, x2 - vw + 5, y + 6, overValue ? accent2() : text());
            if (overValue) {
                this.hoverText = Lang.t("Click the number to type an exact value");
            }
            int tl = x1 + 6;
            int tr = x2 - 6;
            int ty = y + 23;
            Draw.round(g, tl, ty, tr, ty + 4, 0xFF2A2A36);
            int fill = tl + (int)((tr - tl) * num.ratio());
            Draw.gradientH(g, tl, ty, Math.max(tl + 1, fill), ty + 4, accent(), accent2());
            Draw.round(g, fill - 3, ty - 2, fill + 3, ty + 6, 0xFFFFFFFF);
            this.add(Kind.TYPE_VALUE, x2 - vw, Math.max(y + 3, clipTop), x2, Math.min(y + 17, clipBottom), null, s, null, null, 0, 0);
        } else if (s instanceof Setting.Choice<?> ch) {
            String value = this.fit(Lang.t(ch.display()), (x2 - x1) / 2 - 24);
            int vw = this.font.width(value) + 26;
            int vx = x2 - vw;
            box(g, vx, y + 3, x2, y + 19, PANEL2, LINE2);
            boolean prev = inside(mx, my, vx, y + 3, vx + 11, y + 19);
            boolean next = inside(mx, my, x2 - 11, y + 3, x2, y + 19);
            g.drawString(this.font, "‹", vx + 4, y + 7, prev ? accent2() : MUTED);
            g.drawString(this.font, value, vx + 13, y + 7, accent());
            g.drawString(this.font, "›", x2 - 8, y + 7, next ? accent2() : MUTED);
            this.add(Kind.PREV, vx, Math.max(y + 3, clipTop), vx + 11, Math.min(y + 19, clipBottom), null, s, null, null, 0, 0);
            this.add(Kind.NEXT, vx + 11, Math.max(y + 3, clipTop), x2, Math.min(y + 19, clipBottom), null, s, null, null, 0, 0);
        } else if (s instanceof Setting.Action) {
            String label = Lang.t("Run");
            int bw = this.font.width(label) + 16;
            boolean bh = inside(mx, my, x2 - bw, y + 3, x2, y + 19);
            box(g, x2 - bw, y + 3, x2, y + 19, bh ? tint(accent(), 0.4F) : tint(accent(), 0.2F), Draw.fade(accent(), 0.7F));
            g.drawString(this.font, label, x2 - bw + 8, y + 7, 0xFFFFFFFF);
        } else {
            // text and block lists open their own editor
            String value = this.fit(Lang.t(s.display()), (x2 - x1) / 2 - 16) + (s instanceof Setting.BlockList ? " ›" : "");
            int vw = this.font.width(value) + 10;
            box(g, x2 - vw, y + 3, x2, y + 19, PANEL2, hover ? Draw.fade(accent(), 0.6F) : LINE2);
            g.drawString(this.font, value, x2 - vw + 5, y + 7, MUTED);
        }
    }

    private static String keyName(Module m) {
        String mods = ((m.keyMods & 2) != 0 ? "Ctrl + " : "") + ((m.keyMods & 1) != 0 ? "Shift + " : "") + ((m.keyMods & 4) != 0 ? "Alt + " : "");
        return mods + Type.KEYSYM.getOrCreate(m.keybind).getDisplayName().getString();
    }

    private void drawStatus(GuiGraphics g) {
        int y1 = this.y0 + this.h - STATUS_H;
        g.fill(this.x0 + 1, y1, this.x0 + this.w - 1, y1 + 1, LINE);
        g.fill(this.x0 + 1, y1 + 1, this.x0 + this.w - 1, this.y0 + this.h - 1, SIDE);
        int ty = y1 + 4;
        g.fill(this.x0 + 9, ty + 1, this.x0 + 13, ty + 5, GOOD);
        this.small(g, Lang.t("Client active"), this.x0 + 17, ty, FAINT);
        String right = "ZenClient V" + Updater.currentRelease();
        float rw = this.font.width(right) * 0.75F;
        this.small(g, right, this.x0 + this.w - 9 - rw, ty, FAINT);
        long on = listed().stream().filter(Module::isActive).count();
        String middle = this.hoverText.isEmpty() ? Lang.f("%d modules enabled", on) : this.hoverText;
        int room = (int)((this.w - 200) / 0.75F);
        String shown = this.fit(middle, room);
        this.small(g, shown, this.x0 + this.w / 2.0F - this.font.width(shown) * 0.375F, ty, this.hoverText.isEmpty() ? FAINT : MUTED);
    }

    // ---------- input ----------

    private void toggle(Module m) {
        m.toggle();
        Config.save();
        if (Modules.interfaceModule.toggleSounds()) {
            ZenSounds.play(m.isActive() ? ZenSounds.TOGGLE_ON : ZenSounds.TOGGLE_OFF, 0.4F);
        }
    }

    private void openClassic() {
        Modules.interfaceModule.setLibraryMenu(false);
        Config.save();
        this.minecraft.setScreen(new ClickGuiScreen());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        int button = event.button();
        this.binding = null;
        Hit hit = null;
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            if (this.hits.get(i).contains(mx, my)) {
                hit = this.hits.get(i);
                break;
            }
        }
        if (hit == null) {
            return super.mouseClicked(event, doubleClick);
        }
        switch (hit.kind) {
            case NAV -> {
                category = hit.category;
                filter = hit.filter;
                this.gridScroll = 0;
                sound(ZenSounds.CLICK);
            }
            case PILL -> {
                filter = hit.filter;
                this.gridScroll = 0;
                sound(ZenSounds.CLICK);
            }
            case TOGGLE, DRAWER_TOGGLE -> this.toggle(hit.module);
            case OPEN -> this.openDrawer(hit.module);
            case CARD -> {
                if (button == 2) {
                    this.binding = hit.module;
                } else if (button == 0) {
                    this.openDrawer(hit.module);
                }
            }
            case STAR -> {
                hit.module.favorite = !hit.module.favorite;
                Config.save();
                sound(ZenSounds.CLICK);
            }
            case CLOSE -> {
                open = null;
                sound(ZenSounds.CLOSE);
            }
            case BIND -> this.binding = button == 1 ? null : hit.module;
            case TYPE_VALUE -> this.minecraft.setScreen(new TextEditScreen(this, (Setting.Number)hit.setting));
            case PREV, NEXT -> {
                Setting.Choice<?> c = (Setting.Choice<?>)hit.setting;
                if (button == 1) {
                    c.reset();
                } else {
                    int count = c.get().getDeclaringClass().getEnumConstants().length;
                    for (int i = 0; i < (hit.kind == Kind.NEXT ? 1 : count - 1); i++) {
                        c.cycle();
                    }
                }
                Config.save();
                sound(ZenSounds.CLICK);
            }
            case SETTING -> this.clickSetting(hit, button, mx);
            case CLASSIC -> this.openClassic();
            case DRAWER -> {
            }
        }
        return true;
    }

    private void openDrawer(Module m) {
        open = m;
        this.drawerScroll = 0;
        sound(ZenSounds.OPEN);
    }

    private void clickSetting(Hit hit, int button, double mx) {
        Setting<?> s = hit.setting;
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
            } else if (s instanceof Setting.Color c) {
                c.cycle();
            } else if (s instanceof Setting.Choice<?> c) {
                c.cycle();
            } else if (s instanceof Setting.Number n) {
                this.sliding = n;
                this.slideL = hit.a;
                this.slideR = hit.b;
                n.setRatio((mx - this.slideL) / (this.slideR - this.slideL));
                return;
            }
        } else {
            return;
        }
        Config.save();
        sound(ZenSounds.CLICK);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.sliding != null) {
            this.sliding.setRatio((event.x() - this.slideL) / (this.slideR - this.slideL));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.sliding != null) {
            this.sliding = null;
            Config.save();
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int step = (int)(-Math.signum(vertical)) * 24;
        if (open != null && x >= this.x0 + this.w - DRAWER_W) {
            this.drawerScroll = Math.max(0, Math.min(this.maxDrawerScroll, this.drawerScroll + step));
        } else {
            this.gridScroll = Math.max(0, Math.min(this.maxGridScroll, this.gridScroll + step));
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (this.binding != null) {
            boolean modifier = key == 340 || key == 344 || key == 341 || key == 345 || key == 342 || key == 346;
            this.binding.keybind = key == 256 ? -1 : key;
            this.binding.keyMods = key != 256 && !modifier ? event.modifiers() & 7 : 0;
            this.binding = null;
            Config.save();
            return true;
        }
        if (key == 256) {
            if (open != null) {
                open = null;
            } else if (!this.query.isEmpty()) {
                this.query = "";
            } else {
                this.onClose();
            }
            return true;
        }
        if (key == 259 && !this.query.isEmpty()) {
            this.query = this.query.substring(0, this.query.length() - 1);
            this.gridScroll = 0;
            return true;
        }
        if (key == 258) {
            this.openClassic();
            return true;
        }
        if (ZenClient.isGuiKey(event)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        int cp = event.codepoint();
        if (this.binding == null && cp >= 32 && cp != 127 && this.query.length() < 24) {
            this.query = this.query + event.codepointAsString();
            this.gridScroll = 0;
            return true;
        }
        return super.charTyped(event);
    }
}

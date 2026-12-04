package fr.allan.zenclient.gui;

import fr.allan.zenclient.ZenClient;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.config.Profiles;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public class CommandBarScreen extends Screen {
    private static final int WIDTH = 260;
    private String query = "";
    private int chosen;

    public CommandBarScreen() {
        super(Component.literal("ZenClient"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<CommandBarScreen.Entry> entries() {
        String q = this.query.trim().toLowerCase(Locale.ROOT);
        List<CommandBarScreen.Entry> list = new ArrayList<>();

        for (Module m : Modules.ALL) {
            String name = Lang.t(m.name);
            if (q.isEmpty() || m.name.toLowerCase(Locale.ROOT).contains(q) || name.toLowerCase(Locale.ROOT).contains(q)) {
                list.add(new CommandBarScreen.Entry(name, m.isActive() ? Lang.t("ON") : Lang.t("OFF"), () -> {
                    m.toggle();
                    Config.save();
                }));
            }
        }

        for (String profile : Profiles.names()) {
            if (!q.isEmpty() && profile.toLowerCase(Locale.ROOT).contains(q)) {
                list.add(new CommandBarScreen.Entry(profile, Lang.t("profile"), () -> Profiles.load(profile)));
            }
        }

        if (!q.isEmpty() && (Lang.t("ALL OFF").toLowerCase(Locale.ROOT).contains(q) || "all off".contains(q))) {
            list.add(new CommandBarScreen.Entry(Lang.t("ALL OFF"), "", ClickGuiScreen::switchAll));
        }

        if (!q.isEmpty() && (Lang.t("RELOAD").toLowerCase(Locale.ROOT).contains(q) || "reload".contains(q))) {
            list.add(new CommandBarScreen.Entry(Lang.t("RELOAD"), "", ZenClient::reloadAll));
        }

        return list;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        int x = (this.width - 260) / 2;
        int y = this.height / 4;
        List<CommandBarScreen.Entry> list = this.entries();
        this.chosen = Math.max(0, Math.min(this.chosen, list.size() - 1));
        int shown = Math.min(7, list.size());
        int h = 26 + shown * 14 + (shown > 0 ? 4 : 0);
        Draw.glow(g, x, y, x + 260, y + h, t.accent, 4, 0.5F);
        Draw.bordered(g, x, y, x + 260, y + h, t.panel, t.accent);
        g.drawString(this.font, ">", x + 8, y + 9, t.accent2 | 0xFF000000);
        if (this.query.isEmpty()) {
            g.drawString(this.font, Lang.t("type a module, a profile..."), x + 18, y + 9, t.textDim);
        } else {
            g.drawString(this.font, this.query, x + 18, y + 9, t.headerText);
            if (System.currentTimeMillis() / 450L % 2L == 0L) {
                g.fill(x + 19 + this.font.width(this.query), y + 8, x + 20 + this.font.width(this.query), y + 18, t.accent);
            }
        }

        int first = Math.max(0, Math.min(this.chosen - 3, list.size() - shown));

        for (int i = 0; i < shown; i++) {
            CommandBarScreen.Entry e = list.get(first + i);
            int ry = y + 26 + i * 14;
            if (first + i == this.chosen) {
                g.fill(x + 3, ry - 2, x + 260 - 3, ry + 11, Draw.fade(t.accent, 0.25F));
            }

            g.drawString(this.font, e.label(), x + 18, ry, first + i == this.chosen ? t.headerText : t.text);
            g.drawString(this.font, e.note(), x + 260 - 10 - this.font.width(e.note()), ry, t.textDim);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == 256) {
            this.onClose();
            return true;
        }

        if (key == 264) {
            this.chosen++;
            return true;
        }

        if (key == 265) {
            this.chosen = Math.max(0, this.chosen - 1);
            return true;
        }

        if (key == 259 && !this.query.isEmpty()) {
            this.query = this.query.substring(0, this.query.length() - 1);
            this.chosen = 0;
            return true;
        }

        if (key != 257 && key != 335) {
            return super.keyPressed(event);
        }

        List<CommandBarScreen.Entry> list = this.entries();
        if (!list.isEmpty()) {
            this.onClose();
            list.get(Math.min(this.chosen, list.size() - 1)).action().run();
        }

        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        int cp = event.codepoint();
        if (cp >= 32 && cp != 127 && this.query.length() < 30) {
            String var10001 = this.query;
            this.query = var10001 + event.codepointAsString();
            this.chosen = 0;
            return true;
        } else {
            return super.charTyped(event);
        }
    }

    private record Entry(String label, String note, Runnable action) {
    }
}

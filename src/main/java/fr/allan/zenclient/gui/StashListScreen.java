package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.StashFinder;
import fr.allan.zenclient.util.Lang;
import java.util.List;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class StashListScreen extends Screen {
    private static final int ROW_H = 22;
    private static final int WIDTH = 270;
    private final Screen parent;
    private int scroll;

    public StashListScreen(Screen parent) {
        super(Component.literal("Stashes"));
        this.parent = parent;
    }

    private String dimension() {
        return this.minecraft.level == null ? "" : this.minecraft.level.dimension().identifier().toString();
    }

    private List<StashFinder.Stash> stashes() {
        return Modules.stashFinder.sorted(this.dimension());
    }

    private int left() {
        return (this.width - 270) / 2;
    }

    private int windowHeight() {
        return Math.min(230, this.height - 16);
    }

    private int top() {
        return Math.max(8, (this.height - this.windowHeight()) / 2);
    }

    private int listTop() {
        return this.top() + 24;
    }

    private int visibleRows() {
        return Math.max(1, (this.top() + this.windowHeight() - 18 - this.listTop()) / 22);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        List<StashFinder.Stash> list = this.stashes();
        int x = this.left();
        Draw.window(g, this.font, t, x, this.top(), 270, this.windowHeight(), Lang.t("STASH FINDER"));
        String count = Lang.f("%d in this dimension", list.size());
        g.drawString(this.font, count, x + 270 - this.font.width(count) - 8, this.top() + 5, t.accent);
        if (list.isEmpty()) {
            g.drawString(this.font, Lang.t("Nothing found yet. Walk around."), x + 10, this.listTop() + 6, t.textDim);
        }

        double px = this.minecraft.player == null ? 0.0 : this.minecraft.player.getX();
        double pz = this.minecraft.player == null ? 0.0 : this.minecraft.player.getZ();
        int rows = this.visibleRows();

        for (int i = 0; i < rows && i + this.scroll < list.size(); i++) {
            StashFinder.Stash s = list.get(i + this.scroll);
            int y = this.listTop() + i * 22;
            boolean hover = mx >= x + 6 && mx < x + 270 - 6 && my >= y && my < y + 22;
            if (hover) {
                g.fill(x + 6, y, x + 270 - 6, y + 22 - 1, t.hover);
            }

            g.fill(x + 8, y + 3, x + 10, y + 22 - 4, t.accent2);
            long dist = Math.round(Math.hypot(s.centerX() - px, s.centerZ() - pz));
            Font var10001 = this.font;
            Object[] var10003 = new Object[]{s.total, null};
            int var10006 = s.centerX();
            var10003[1] = var10006 + " " + s.centerY() + " " + s.centerZ();
            g.drawString(var10001, Lang.f("%d storage   %s", var10003), x + 15, y + 3, t.headerText);
            String saved = Modules.stashFinder.hasSnapshot(s) ? "  -  " + Lang.t("snapshot") : "";
            g.drawString(this.font, this.font.plainSubstrByWidth(s.summary() + "  -  " + dist + "m" + saved, 246), x + 15, y + 12, t.textDim);
        }

        g.drawString(this.font, Lang.t("L: copy   M: view in Freecam   R: forget"), x + 8, this.top() + this.windowHeight() - 13, t.textDim);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        List<StashFinder.Stash> list = this.stashes();
        int row = ((int)event.y() - this.listTop()) / 22;
        if (event.x() >= this.left() + 6
            && event.x() < this.left() + 270 - 6
            && event.y() >= this.listTop()
            && row < this.visibleRows()
            && row + this.scroll < list.size()) {
            StashFinder.Stash s = list.get(row + this.scroll);
            if (event.button() == 0) {
                KeyboardHandler var10000 = this.minecraft.keyboardHandler;
                int var10001 = s.centerX();
                var10000.setClipboard(var10001 + " " + s.centerY() + " " + s.centerZ());
            } else if (event.button() == 1) {
                Modules.stashFinder.remove(s);
            } else if (event.button() == 2) {
                Modules.stashFinder.view(s);
            }

            return true;
        } else {
            return super.mouseClicked(event, doubleClick);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int max = Math.max(0, this.stashes().size() - this.visibleRows());
        this.scroll = Math.max(0, Math.min(max, this.scroll - (int)Math.signum(vertical)));
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}

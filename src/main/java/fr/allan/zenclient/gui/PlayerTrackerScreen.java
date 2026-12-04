package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.PlayerTracker;
import fr.allan.zenclient.util.Lang;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class PlayerTrackerScreen extends Screen {
    private static final int ROW_H = 22;
    private static final int WIDTH = 300;
    private final Screen parent;
    private EditBox filterBox;
    private int scroll;

    public PlayerTrackerScreen(Screen parent) {
        super(Component.literal("Player Tracker"));
        this.parent = parent;
    }

    private int left() {
        return (this.width - 300) / 2;
    }

    private int windowHeight() {
        return Math.min(260, this.height - 16);
    }

    private int top() {
        return Math.max(8, (this.height - this.windowHeight()) / 2);
    }

    private int listTop() {
        return this.top() + 44;
    }

    private int visibleRows() {
        return Math.max(1, (this.top() + this.windowHeight() - 18 - this.listTop()) / 22);
    }

    @Override
    protected void init() {
        this.filterBox = new EditBox(this.font, this.left() + 10, this.top() + 26, 280, 12, Component.literal("Filter"));
        this.filterBox.setBordered(false);
        this.filterBox.setMaxLength(32);
        this.filterBox.setHint(Component.literal(Lang.t("filter by name")));
        this.filterBox.setResponder(s -> this.scroll = 0);
        this.addRenderableWidget(this.filterBox);
        this.setInitialFocus(this.filterBox);
    }

    private List<PlayerTracker.Seen> shown() {
        String f = this.filterBox == null ? "" : this.filterBox.getValue().trim().toLowerCase(Locale.ROOT);
        List<PlayerTracker.Seen> all = Modules.playerTracker.all();
        if (!f.isEmpty()) {
            all.removeIf(s -> !s.name.toLowerCase(Locale.ROOT).contains(f));
        }

        return all;
    }

    private String dimension() {
        return this.minecraft.level == null ? "" : this.minecraft.level.dimension().identifier().toString();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        List<PlayerTracker.Seen> list = this.shown();
        int x = this.left();
        int top = this.top();
        Draw.window(g, this.font, t, x, top, 300, this.windowHeight(), Lang.t("PLAYER TRACKER"));
        String count = Lang.f("%d seen", list.size());
        g.drawString(this.font, count, x + 300 - this.font.width(count) - 8, top + 5, t.accent);
        g.fill(x + 6, top + 22, x + 300 - 6, top + 38, t.settingBg);
        g.fill(x + 6, top + 37, x + 300 - 6, top + 38, t.accent);
        if (this.filterBox.getValue().isEmpty()) {
            g.drawString(this.font, Lang.t("filter by name"), x + 10, top + 28, t.textDim);
        }

        if (list.isEmpty()) {
            g.drawString(this.font, Lang.t("Nobody seen yet on this server."), x + 10, this.listTop() + 6, t.textDim);
        }

        double px = this.minecraft.player == null ? 0.0 : this.minecraft.player.getX();
        double py = this.minecraft.player == null ? 0.0 : this.minecraft.player.getY();
        double pz = this.minecraft.player == null ? 0.0 : this.minecraft.player.getZ();
        String dim = this.dimension();
        int rows = this.visibleRows();
        this.scroll = Math.max(0, Math.min(this.scroll, Math.max(0, list.size() - rows)));

        for (int i = 0; i < rows && i + this.scroll < list.size(); i++) {
            PlayerTracker.Seen s = list.get(i + this.scroll);
            int y = this.listTop() + i * 22;
            if (mx >= x + 6 && mx < x + 300 - 6 && my >= y && my < y + 22) {
                g.fill(x + 6, y, x + 300 - 6, y + 22 - 1, t.hover);
            }

            boolean now = Modules.playerTracker.isInSight(s.id);
            g.fill(x + 9, y + 5, x + 13, y + 9, now ? -9508960 : -11181958);
            g.drawString(this.font, s.name, x + 17, y + 3, t.headerText);
            String when = now ? Lang.t("in range now") : PlayerTracker.ago(s.time);
            g.drawString(this.font, when, x + 300 - 10 - this.font.width(when), y + 3, now ? -9508960 : t.textDim);
            String where = (long)Math.floor(s.x) + " " + (long)Math.floor(s.y) + " " + (long)Math.floor(s.z);
            if (s.dimension.equals(dim)) {
                double dx = s.x - px;
                double dz = s.z - pz;
                where = where + "  -  " + Math.round(Math.sqrt(dx * dx + Math.pow(s.y - py, 2.0) + dz * dz)) + "m " + PlayerTracker.compass(dx, dz);
            } else {
                where = where + "  -  " + s.dimension.replace("minecraft:", "");
            }

            g.drawString(this.font, where, x + 17, y + 12, t.textDim);
        }

        g.drawString(this.font, Lang.t("L: waypoint   R: forget   M: copy   Esc: back"), x + 8, top + this.windowHeight() - 13, t.textDim);
        super.render(g, mx, my, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }

        List<PlayerTracker.Seen> list = this.shown();
        int row = ((int)event.y() - this.listTop()) / 22;
        if (event.x() >= this.left() + 6
            && event.x() < this.left() + 300 - 6
            && event.y() >= this.listTop()
            && row < this.visibleRows()
            && row + this.scroll < list.size()) {
            PlayerTracker.Seen s = list.get(row + this.scroll);
            switch (event.button()) {
                case 0:
                    if (s.dimension.equals(this.dimension()) && Modules.waypoints != null) {
                        Modules.waypoints.addAt(s.name, s.x, s.y, s.z);
                    } else if (this.minecraft.player != null) {
                        this.minecraft
                            .player
                            .displayClientMessage(Component.literal("[Player Tracker] " + Lang.t("Go to that dimension to make a waypoint there")), true);
                    }
                    break;
                case 1:
                    Modules.playerTracker.forget(s.id);
                    break;
                case 2:
                    this.minecraft.keyboardHandler.setClipboard((long)Math.floor(s.x) + " " + (long)Math.floor(s.y) + " " + (long)Math.floor(s.z));
            }

            return true;
        } else {
            return false;
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int max = Math.max(0, this.shown().size() - this.visibleRows());
        this.scroll = Math.max(0, Math.min(max, this.scroll - (int)Math.signum(vertical)));
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}

package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.BaseFinder;
import fr.allan.zenclient.module.modules.PlayerTracker;
import fr.allan.zenclient.util.Lang;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class BaseFinderScreen extends Screen {
    private static final int ROW_H = 22;
    private static final int WIDTH = 320;
    private final Screen parent;
    private final BaseFinderScreen.Source source;
    private int scroll;
    public static final BaseFinderScreen.Source BASES = new BaseFinderScreen.Source() {
        @Override
        public String title() {
            return Lang.t("BASE FINDER");
        }

        @Override
        public String name() {
            return "Base Finder";
        }

        @Override
        public String emptyText() {
            return Lang.t("Nothing found yet. Travel around with Base Finder on.");
        }

        @Override
        public List<? extends BaseFinder.Found> all() {
            return Modules.baseFinder.all();
        }

        @Override
        public void forget(BaseFinder.Found f) {
            Modules.baseFinder.forget(f);
        }

        @Override
        public String waypointName(BaseFinder.Found f) {
            return Lang.f("Base? %d", Math.round(f.score));
        }

        @Override
        public String badge(BaseFinder.Found f) {
            return String.valueOf(Math.round(f.score));
        }

        @Override
        public int badgeColor(BaseFinder.Found f) {
            return f.score >= 60.0 ? -43674 : (f.score >= 35.0 ? -24512 : -10934);
        }
    };

    public BaseFinderScreen(Screen parent) {
        this(parent, BASES);
    }

    public BaseFinderScreen(Screen parent, BaseFinderScreen.Source source) {
        super(Component.literal(source.name()));
        this.parent = parent;
        this.source = source;
    }

    private int left() {
        return (this.width - 320) / 2;
    }

    private int windowHeight() {
        return Math.min(260, this.height - 16);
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

    private String dimension() {
        return this.minecraft.level == null ? "" : this.minecraft.level.dimension().identifier().toString();
    }

    private String fit(String text, int width) {
        if (this.font.width(text) <= width) {
            return text;
        }

        while (text.length() > 0 && this.font.width(text + "...") > width) {
            text = text.substring(0, text.length() - 1);
        }

        return text + "...";
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        List<? extends BaseFinder.Found> list = this.source.all();
        int x = this.left();
        int top = this.top();
        Draw.window(g, this.font, t, x, top, 320, this.windowHeight(), this.source.title());
        String count = Lang.f("%d found", list.size());
        g.drawString(this.font, count, x + 320 - this.font.width(count) - 8, top + 5, t.accent);
        if (list.isEmpty()) {
            g.drawString(this.font, this.source.emptyText(), x + 10, this.listTop() + 6, t.textDim);
        }

        double px = this.minecraft.player == null ? 0.0 : this.minecraft.player.getX();
        double pz = this.minecraft.player == null ? 0.0 : this.minecraft.player.getZ();
        String dim = this.dimension();
        int rows = this.visibleRows();
        this.scroll = Math.max(0, Math.min(this.scroll, Math.max(0, list.size() - rows)));

        for (int i = 0; i < rows && i + this.scroll < list.size(); i++) {
            BaseFinder.Found f = list.get(i + this.scroll);
            int y = this.listTop() + i * 22;
            if (mx >= x + 6 && mx < x + 320 - 6 && my >= y && my < y + 22) {
                g.fill(x + 6, y, x + 320 - 6, y + 22 - 1, t.hover);
            }

            String score = this.source.badge(f);
            int badge = this.source.badgeColor(f);
            g.fill(x + 8, y + 3, x + 30, y + 18, Draw.fade(badge, 0.25F));
            g.fill(x + 8, y + 17, x + 30, y + 18, badge);
            g.drawString(this.font, score, x + 19 - this.font.width(score) / 2, y + 7, badge);
            String where = (long)Math.floor(f.centerX()) + " " + (long)Math.floor(f.centerY()) + " " + (long)Math.floor(f.centerZ());
            if (f.dimension.equals(dim)) {
                double dx = f.centerX() - px;
                double dz = f.centerZ() - pz;
                where = where + "  -  " + Math.round(Math.sqrt(dx * dx + dz * dz)) + "m " + PlayerTracker.compass(dx, dz);
            } else {
                where = where + "  -  " + f.dimension.replace("minecraft:", "");
            }

            g.drawString(this.font, where, x + 36, y + 3, t.headerText);
            String ago = PlayerTracker.ago(f.time);
            g.drawString(this.font, ago, x + 320 - 10 - this.font.width(ago), y + 3, t.textDim);
            g.drawString(this.font, this.fit(f.reasons, 274), x + 36, y + 12, t.textDim);
        }

        g.drawString(this.font, Lang.t("L: waypoint   R: forget   M: copy   Esc: back"), x + 8, top + this.windowHeight() - 13, t.textDim);
        super.render(g, mx, my, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }

        List<? extends BaseFinder.Found> list = this.source.all();
        int row = ((int)event.y() - this.listTop()) / 22;
        if (event.x() >= this.left() + 6
            && event.x() < this.left() + 320 - 6
            && event.y() >= this.listTop()
            && row < this.visibleRows()
            && row + this.scroll < list.size()) {
            BaseFinder.Found f = list.get(row + this.scroll);
            switch (event.button()) {
                case 0:
                    if (f.dimension.equals(this.dimension()) && Modules.waypoints != null) {
                        Modules.waypoints.addAt(this.source.waypointName(f), f.centerX(), f.centerY(), f.centerZ());
                    } else if (this.minecraft.player != null) {
                        this.minecraft
                            .player
                            .displayClientMessage(
                                Component.literal("[" + this.source.name() + "] " + Lang.t("Go to that dimension to make a waypoint there")), true
                            );
                    }
                    break;
                case 1:
                    this.source.forget(f);
                    break;
                case 2:
                    this.minecraft
                        .keyboardHandler
                        .setClipboard((long)Math.floor(f.centerX()) + " " + (long)Math.floor(f.centerY()) + " " + (long)Math.floor(f.centerZ()));
            }

            return true;
        } else {
            return false;
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int max = Math.max(0, this.source.all().size() - this.visibleRows());
        this.scroll = Math.max(0, Math.min(max, this.scroll - (int)Math.signum(vertical)));
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    public interface Source {
        String title();

        String name();

        String emptyText();

        List<? extends BaseFinder.Found> all();

        void forget(BaseFinder.Found found);

        String waypointName(BaseFinder.Found found);

        String badge(BaseFinder.Found found);

        int badgeColor(BaseFinder.Found found);
    }
}

package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.Waypoints;
import fr.allan.zenclient.util.Coords;
import fr.allan.zenclient.util.Lang;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

public class WaypointListScreen extends Screen {
    private static final int ROW_H = 22;
    private static final int WIDTH = 270;
    private static final int BAD = -43674;
    private final Screen parent;
    private final boolean focusCoords;
    private EditBox nameBox;
    private EditBox coordBox;
    private int scroll;
    private long errorUntil;

    public WaypointListScreen(Screen parent) {
        this(parent, false);
    }

    public WaypointListScreen(Screen parent, boolean focusCoords) {
        super(Component.literal("Waypoints"));
        this.parent = parent;
        this.focusCoords = focusCoords;
    }

    private int left() {
        return (this.width - 270) / 2;
    }

    private int windowHeight() {
        return Math.min(248, this.height - 16);
    }

    private int top() {
        return Math.max(8, (this.height - this.windowHeight()) / 2);
    }

    private int listTop() {
        return this.top() + 64;
    }

    private int visibleRows() {
        return Math.max(1, (this.top() + this.windowHeight() - 18 - this.listTop()) / 22);
    }

    private int addX() {
        return this.left() + 270 - 46;
    }

    @Override
    protected void init() {
        this.nameBox = new EditBox(this.font, this.left() + 10, this.top() + 26, 204, 12, Component.literal("Name"));
        this.nameBox.setBordered(false);
        this.nameBox.setMaxLength(40);
        this.nameBox.setHint(Component.literal(Lang.t("name for a waypoint here")));
        this.addRenderableWidget(this.nameBox);
        this.coordBox = new EditBox(this.font, this.left() + 10, this.top() + 44, 128, 12, Component.literal("Coordinates"));
        this.coordBox.setBordered(false);
        this.coordBox.setMaxLength(64);
        this.coordBox.setHint(Component.literal(Lang.t("X Y Z (empty: here)")));
        this.addRenderableWidget(this.coordBox);
        this.setInitialFocus(this.focusCoords ? this.coordBox : this.nameBox);
    }

    private Vec3 origin() {
        if (Modules.freecam != null && Modules.freecam.isActive()) {
            return Modules.freecam.getPos(1.0F);
        } else {
            return this.minecraft.player == null ? Vec3.ZERO : this.minecraft.player.position();
        }
    }

    private double[] typedCoords() {
        Vec3 o = this.origin();
        return Coords.parse(this.coordBox.getValue(), o.x, o.y, o.z);
    }

    private void add() {
        if (this.coordBox.getValue().isBlank()) {
            Modules.waypoints.addHere(this.nameBox.getValue());
        } else {
            double[] at = this.typedCoords();
            if (at == null) {
                this.errorUntil = System.currentTimeMillis() + 2500L;
                this.setFocused(this.coordBox);
                return;
            }

            Modules.waypoints.addAt(this.nameBox.getValue(), at[0], at[1], at[2]);
            this.coordBox.setValue("");
        }

        this.nameBox.setValue("");
    }

    private String dimension() {
        return this.minecraft.level == null ? "" : this.minecraft.level.dimension().identifier().toString();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        List<Waypoints.Waypoint> list = Modules.waypoints.all();
        int x = this.left();
        int top = this.top();
        Draw.window(g, this.font, t, x, top, 270, this.windowHeight(), Lang.t("WAYPOINTS"));
        String count = Lang.f("%d saved", list.size());
        g.drawString(this.font, count, x + 270 - this.font.width(count) - 8, top + 5, t.accent);
        g.fill(x + 6, top + 22, x + 270 - 52, top + 38, t.settingBg);
        g.fill(x + 6, top + 37, x + 270 - 52, top + 38, t.accent);
        if (this.nameBox.getValue().isEmpty()) {
            g.drawString(this.font, Lang.t("name for a waypoint here"), x + 10, top + 28, t.textDim);
        }

        String typed = this.coordBox.getValue();
        double[] at = typed.isBlank() ? null : this.typedCoords();
        boolean bad = !typed.isBlank() && at == null;
        g.fill(x + 6, top + 40, x + 270 - 52, top + 56, t.settingBg);
        g.fill(x + 6, top + 55, x + 270 - 52, top + 56, bad ? -43674 : t.accent);
        if (typed.isEmpty()) {
            g.drawString(this.font, Lang.t("X Y Z (empty: here)"), x + 10, top + 46, t.textDim);
        } else {
            String preview = bad ? Lang.t("not X Y Z") : "> " + Coords.format(at);
            int px = x + 270 - 56 - this.font.width(preview);
            if (px >= x + 10 + Math.min(128, this.font.width(typed)) + 6) {
                g.drawString(this.font, preview, px, top + 46, bad ? -43674 : t.textDim);
            }
        }

        boolean hoverAdd = mx >= this.addX() && mx < this.addX() + 40 && my >= top + 22 && my < top + 56;
        Draw.bordered(g, this.addX(), top + 22, this.addX() + 40, top + 56, hoverAdd ? Draw.fade(t.accent, 0.3F) : t.header, hoverAdd ? t.accent : t.border);
        String addLabel = Lang.t("ADD");
        g.drawString(this.font, addLabel, this.addX() + 20 - this.font.width(addLabel) / 2, top + 35, t.headerText);
        if (list.isEmpty()) {
            g.drawString(this.font, Lang.t("No waypoints yet. Press B in game."), x + 10, this.listTop() + 6, t.textDim);
        }

        double px = this.minecraft.player == null ? 0.0 : this.minecraft.player.getX();
        double py = this.minecraft.player == null ? 0.0 : this.minecraft.player.getY();
        double pz = this.minecraft.player == null ? 0.0 : this.minecraft.player.getZ();
        String dim = this.dimension();
        int rows = this.visibleRows();

        for (int i = 0; i < rows && i + this.scroll < list.size(); i++) {
            Waypoints.Waypoint w = list.get(i + this.scroll);
            int y = this.listTop() + i * 22;
            if (mx >= x + 6 && mx < x + 270 - 6 && my >= y && my < y + 22) {
                g.fill(x + 6, y, x + 270 - 6, y + 22 - 1, t.hover);
            }

            float alpha = w.visible ? 1.0F : 0.35F;
            g.fill(x + 8, y + 3, x + 12, y + 22 - 4, Draw.fade(w.color | 0xFF000000, alpha));
            g.drawString(this.font, Lang.t(w.name), x + 17, y + 3, w.visible ? t.headerText : t.textDim);
            String where;
            if (w.dimension.equals(dim)) {
                where = Math.round(Math.sqrt(Math.pow(w.x - px, 2.0) + Math.pow(w.y - py, 2.0) + Math.pow(w.z - pz, 2.0))) + "m";
            } else {
                where = w.dimension.replace("minecraft:", "");
            }

            g.drawString(
                this.font,
                (long)w.x + " " + (long)w.y + " " + (long)w.z + "  -  " + where + (w.visible ? "" : "  " + Lang.t("(hidden)")),
                x + 17,
                y + 12,
                t.textDim
            );
        }

        if (System.currentTimeMillis() < this.errorUntil) {
            g.drawString(this.font, Lang.t("Type X Y Z or X Z, or leave it empty for here"), x + 8, top + this.windowHeight() - 13, -43674);
        } else {
            g.drawString(this.font, Lang.t("L: show/hide   R: delete   M: copy   Esc: back"), x + 8, top + this.windowHeight() - 13, t.textDim);
        }

        super.render(g, mx, my, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }

        if (event.button() == 0 && event.x() >= this.addX() && event.x() < this.addX() + 40 && event.y() >= this.top() + 22 && event.y() < this.top() + 56) {
            this.add();
            return true;
        }

        List<Waypoints.Waypoint> list = Modules.waypoints.all();
        int row = ((int)event.y() - this.listTop()) / 22;
        if (event.x() >= this.left() + 6
            && event.x() < this.left() + 270 - 6
            && event.y() >= this.listTop()
            && row < this.visibleRows()
            && row + this.scroll < list.size()) {
            Waypoints.Waypoint w = list.get(row + this.scroll);
            switch (event.button()) {
                case 0:
                    w.visible = !w.visible;
                    Modules.waypoints.changed();
                    break;
                case 1:
                    Modules.waypoints.remove(w);
                    break;
                case 2:
                    this.minecraft.keyboardHandler.setClipboard((long)w.x + " " + (long)w.y + " " + (long)w.z);
            }

            return true;
        } else {
            return false;
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() != 257 || !this.nameBox.isFocused() && !this.coordBox.isFocused()) {
            return super.keyPressed(event);
        }

        this.add();
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int max = Math.max(0, Modules.waypoints.all().size() - this.visibleRows());
        this.scroll = Math.max(0, Math.min(max, this.scroll - (int)Math.signum(vertical)));
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}

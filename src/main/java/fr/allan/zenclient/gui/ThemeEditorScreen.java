package fr.allan.zenclient.gui;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.util.Lang;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class ThemeEditorScreen extends Screen {
    private static final int W = 360;
    private static final int H = 226;
    private static final List<ThemeEditorScreen.Slot> SLOTS = List.of(
        new ThemeEditorScreen.Slot("Accent", t -> t.accent, (t, c) -> t.accent = c),
        new ThemeEditorScreen.Slot("Accent 2", t -> t.accent2, (t, c) -> t.accent2 = c),
        new ThemeEditorScreen.Slot("Panel", t -> t.panel, (t, c) -> t.panel = c),
        new ThemeEditorScreen.Slot("Header", t -> t.header, (t, c) -> t.header = c),
        new ThemeEditorScreen.Slot("Card background", t -> t.settingBg, (t, c) -> t.settingBg = c),
        new ThemeEditorScreen.Slot("Border", t -> t.border, (t, c) -> t.border = c),
        new ThemeEditorScreen.Slot("Text", t -> t.text, (t, c) -> t.text = c),
        new ThemeEditorScreen.Slot("Text dim", t -> t.textDim, (t, c) -> t.textDim = c),
        new ThemeEditorScreen.Slot("Title text", t -> t.headerText, (t, c) -> t.headerText = c),
        new ThemeEditorScreen.Slot("Hover", t -> t.hover, (t, c) -> t.hover = c),
        new ThemeEditorScreen.Slot("Slider track", t -> t.track, (t, c) -> t.track = c),
        new ThemeEditorScreen.Slot("Screen dim", t -> t.dim, (t, c) -> t.dim = c)
    );
    private static final int[] PALETTE = new int[]{
        -16718337, -12976364, -6656, -26052, -53609, -5157633, -11764481, -41892, -1, -3544846, -7562584, -10584692, -13944248, -15644582, -15985635, -16777216
    };
    private static final String[] CHANNELS = new String[]{"A", "R", "G", "B"};
    private static final int[] SHIFTS = new int[]{24, 16, 8, 0};
    private static int selectedSlot;
    private final Screen parent;
    private EditBox nameBox;
    private int draggingChannel = -1;
    private String message = "";

    public ThemeEditorScreen(Screen parent) {
        super(Component.literal("Theme editor"));
        this.parent = parent;
    }

    private int x0() {
        return (this.width - 360) / 2;
    }

    private int y0() {
        return Math.max(4, (this.height - 226) / 2);
    }

    private Theme theme() {
        return ThemeManager.current();
    }

    private int color() {
        return SLOTS.get(selectedSlot).get().apply(this.theme());
    }

    private void setColor(int argb) {
        SLOTS.get(selectedSlot).set().accept(this.theme(), argb);
    }

    @Override
    protected void init() {
        this.nameBox = new EditBox(this.font, this.x0() + 12, this.y0() + 226 - 22, 96, 12, Component.literal("New theme name"));
        this.nameBox.setBordered(false);
        this.nameBox.setMaxLength(24);
        this.addRenderableWidget(this.nameBox);
    }

    private int listX() {
        return this.x0() + 8;
    }

    private int listY() {
        return this.y0() + 28;
    }

    private int rightX() {
        return this.x0() + 136;
    }

    private int sliderY(int channel) {
        return this.y0() + 76 + channel * 20;
    }

    private int sliderL() {
        return this.rightX() + 24;
    }

    private int sliderR() {
        return this.x0() + 360 - 52;
    }

    private int paletteY() {
        return this.y0() + 164;
    }

    private int buttonY() {
        return this.y0() + 226 - 26;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = this.theme();
        g.fill(0, 0, this.width, this.height, t.dim);
        int x0 = this.x0();
        int y0 = this.y0();
        Draw.glow(g, x0, y0, x0 + 360, y0 + 226, t.accent, 4, 0.45F);
        Font var10001 = this.font;
        String var10007 = Lang.t("THEME EDITOR");
        Draw.window(g, var10001, t, x0, y0, 360, 226, var10007 + "  -  " + t.name.toUpperCase());

        for (int i = 0; i < SLOTS.size(); i++) {
            ThemeEditorScreen.Slot s = SLOTS.get(i);
            int ry = this.listY() + i * 13;
            boolean sel = i == selectedSlot;
            boolean hover = mx >= this.listX() && mx < this.listX() + 120 && my >= ry && my < ry + 12;
            if (sel) {
                Draw.chamfer(g, this.listX(), ry, this.listX() + 120, ry + 12, Draw.fade(t.accent, 0.2F), 2);
                g.fill(this.listX(), ry + 1, this.listX() + 2, ry + 11, t.accent);
            } else if (hover) {
                g.fill(this.listX(), ry, this.listX() + 120, ry + 12, t.hover);
            }

            int c = s.get().apply(t);
            g.fill(this.listX() + 6, ry + 2, this.listX() + 18, ry + 10, -16777216);
            g.fill(this.listX() + 7, ry + 3, this.listX() + 17, ry + 9, c | 0xFF000000);
            g.drawString(this.font, Lang.t(s.label()), this.listX() + 24, ry + 2, sel ? t.headerText : t.text);
        }

        int c = this.color();
        int rx = this.rightX();
        g.drawString(this.font, Lang.t(SLOTS.get(selectedSlot).label()).toUpperCase(), rx, y0 + 28, t.accent);
        g.fill(rx, y0 + 40, rx + 40, y0 + 62, t.border);

        for (int cy = 0; cy < 20; cy += 5) {
            for (int cx = 0; cx < 38; cx += 5) {
                g.fill(rx + 1 + cx, y0 + 41 + cy, rx + 6 + cx, y0 + 46 + cy, (cx + cy) / 5 % 2 == 0 ? -12961212 : -14013902);
            }
        }

        g.fill(rx + 1, y0 + 41, rx + 39, y0 + 61, c);
        g.drawString(this.font, String.format("#%08X", c), rx + 48, y0 + 45, t.headerText);
        g.drawString(this.font, Lang.t("alpha, red, green, blue"), rx + 48, y0 + 55, t.textDim);

        for (int ch = 0; ch < 4; ch++) {
            int y = this.sliderY(ch);
            int v = c >>> SHIFTS[ch] & 0xFF;
            g.drawString(this.font, CHANNELS[ch], rx + 4, y - 1, t.text);
            int l = this.sliderL();
            int r = this.sliderR();
            int lowColor = c & ~(255 << SHIFTS[ch]) | 0xFF000000;
            int highColor = c | 255 << SHIFTS[ch] | 0xFF000000;
            if (ch == 0) {
                lowColor = -15066590;
                highColor = c | 0xFF000000;
            } else {
                lowColor = c & 16777215 & ~(255 << SHIFTS[ch]) | 0xFF000000;
            }

            g.fill(l - 1, y - 1, r + 1, y + 7, t.border);
            Draw.gradientH(g, l, y, r, y + 6, lowColor, highColor);
            int knob = l + (r - l) * v / 255;
            g.fill(knob - 2, y - 3, knob + 2, y + 9, t.headerText);
            g.drawString(this.font, String.valueOf(v), r + 8, y - 1, t.accent);
        }

        g.drawString(this.font, Lang.t("QUICK COLOURS"), rx, this.paletteY() - 11, t.textDim);

        for (int i = 0; i < PALETTE.length; i++) {
            int px = rx + i % 8 * 20;
            int py = this.paletteY() + i / 8 * 20;
            boolean hover = mx >= px && mx < px + 17 && my >= py && my < py + 17;
            g.fill(px, py, px + 17, py + 17, hover ? t.accent : t.border);
            g.fill(px + 1, py + 1, px + 16, py + 16, PALETTE[i]);
        }

        this.drawButtons(g, t, mx, my);
        if (!this.message.isEmpty()) {
            g.drawString(this.font, this.message, x0 + 12, y0 + 226 - 38, t.accent2);
        }

        g.fill(x0 + 8, y0 + 226 - 25, x0 + 112, y0 + 226 - 9, t.settingBg);
        g.fill(x0 + 8, y0 + 226 - 10, x0 + 112, y0 + 226 - 9, t.accent);
        if (this.nameBox.getValue().isEmpty()) {
            g.drawString(this.font, Lang.t("new theme name"), x0 + 12, y0 + 226 - 22, t.textDim);
        }

        super.render(g, mx, my, partialTick);
    }

    private void button(GuiGraphics g, Theme t, int x, int y, int w, String label, int mx, int my) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + 16;
        Draw.bordered(g, x, y, x + w, y + 16, hover ? Draw.fade(t.accent, 0.35F) : t.header, hover ? t.accent : t.border);
        g.drawString(this.font, label, x + (w - this.font.width(label)) / 2, y + 4, hover ? t.headerText : t.text);
    }

    private int newX() {
        return this.x0() + 118;
    }

    private int saveX() {
        return this.x0() + 360 - 190;
    }

    private int resetX() {
        return this.x0() + 360 - 134;
    }

    private int backX() {
        return this.x0() + 360 - 78;
    }

    private void drawButtons(GuiGraphics g, Theme t, int mx, int my) {
        this.button(g, t, this.newX(), this.buttonY(), 40, Lang.t("NEW"), mx, my);
        this.button(g, t, this.saveX(), this.buttonY(), 50, Lang.t("SAVE"), mx, my);
        this.button(g, t, this.resetX(), this.buttonY(), 50, Lang.t("RESET"), mx, my);
        this.button(g, t, this.backX(), this.buttonY(), 66, Lang.t("DONE"), mx, my);
    }

    private boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }

        double mx = event.x();
        double my = event.y();
        if (event.button() != 0) {
            return false;
        }

        for (int i = 0; i < SLOTS.size(); i++) {
            if (this.inside(mx, my, this.listX(), this.listY() + i * 13, 120, 12)) {
                selectedSlot = i;
                return true;
            }
        }

        for (int ch = 0; ch < 4; ch++) {
            if (this.inside(mx, my, this.sliderL() - 4, this.sliderY(ch) - 4, this.sliderR() - this.sliderL() + 8, 16)) {
                this.draggingChannel = ch;
                this.dragTo(mx);
                return true;
            }
        }

        for (int i = 0; i < PALETTE.length; i++) {
            if (this.inside(mx, my, this.rightX() + i % 8 * 20, this.paletteY() + i / 8 * 20, 17, 17)) {
                this.setColor(this.color() & 0xFF000000 | PALETTE[i] & 16777215);
                return true;
            }
        }

        if (this.inside(mx, my, this.newX(), this.buttonY(), 40, 16)) {
            String name = this.nameBox.getValue().trim();
            if (name.isEmpty()) {
                this.message = Lang.t("Type a name for the new theme first");
            } else {
                ThemeManager.createCopy(name);
                this.nameBox.setValue("");
                this.message = Lang.f("Saved as %s", name);
            }

            return true;
        } else if (this.inside(mx, my, this.saveX(), this.buttonY(), 50, 16)) {
            ThemeManager.saveCurrent();
            Config.save();
            this.message = Lang.f("Saved %s", this.theme().name);
            return true;
        } else if (this.inside(mx, my, this.resetX(), this.buttonY(), 50, 16)) {
            ThemeManager.resetCurrent();
            this.message = Lang.t("Back to the saved colours");
            return true;
        } else if (this.inside(mx, my, this.backX(), this.buttonY(), 66, 16)) {
            this.onClose();
            return true;
        } else {
            return false;
        }
    }

    private void dragTo(double mx) {
        if (this.draggingChannel >= 0) {
            int l = this.sliderL();
            int r = this.sliderR();
            int v = (int)Math.round(Math.max(0.0, Math.min(1.0, (mx - l) / (r - l))) * 255.0);
            int shift = SHIFTS[this.draggingChannel];
            this.setColor(this.color() & ~(255 << shift) | v << shift);
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.draggingChannel >= 0) {
            this.dragTo(event.x());
            return true;
        } else {
            return super.mouseDragged(event, dx, dy);
        }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.draggingChannel = -1;
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    private record Slot(String label, Function<Theme, Integer> get, BiConsumer<Theme, Integer> set) {
    }
}

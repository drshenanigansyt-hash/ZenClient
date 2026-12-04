package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.module.modules.SchematicBuilder;
import fr.allan.zenclient.util.Lang;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class MaterialsScreen extends Screen {
    private static final int ROW_H = 13;
    private static final int WIDTH = 280;
    private final Screen parent;
    private List<SchematicBuilder.Material> materials = List.of();
    private int scroll;

    public MaterialsScreen(Screen parent) {
        super(Component.literal("Materials"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.materials = Modules.schematicBuilder.materials();
    }

    private int left() {
        return (this.width - 280) / 2;
    }

    private int windowHeight() {
        return Math.min(240, this.height - 16);
    }

    private int top() {
        return Math.max(8, (this.height - this.windowHeight()) / 2);
    }

    private int rows() {
        return Math.max(1, (this.windowHeight() - 62) / 13);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        int x = this.left();
        Draw.window(g, this.font, t, x, this.top(), 280, this.windowHeight(), Lang.t("MATERIALS"));
        long needed = 0L;
        long missing = 0L;

        for (SchematicBuilder.Material m : this.materials) {
            needed += m.needed();
            missing += m.missing();
        }

        String total = Lang.f("%d still missing of %d", missing, needed);
        g.drawString(this.font, total, x + 280 - this.font.width(total) - 8, this.top() + 5, missing == 0L ? -10682502 : t.accent);
        int listTop = this.top() + 36;
        g.drawString(this.font, Lang.t("BLOCK"), x + 10, this.top() + 24, t.textDim);
        g.drawString(this.font, Lang.t("NEEDED"), x + 280 - 110, this.top() + 24, t.textDim);
        g.drawString(this.font, Lang.t("MISSING"), x + 280 - 56, this.top() + 24, t.textDim);
        if (this.materials.isEmpty()) {
            g.drawString(this.font, Lang.t("Load a schematic first."), x + 10, listTop + 4, t.textDim);
        }

        for (int i = 0; i < this.rows() && i + this.scroll < this.materials.size(); i++) {
            SchematicBuilder.Material m = this.materials.get(i + this.scroll);
            int y = listTop + i * 13;
            if (mx >= x + 6 && mx < x + 280 - 6 && my >= y && my < y + 13) {
                g.fill(x + 6, y, x + 280 - 6, y + 13 - 1, t.hover);
            }

            g.drawString(this.font, this.font.plainSubstrByWidth(m.block().getName().getString(), 150), x + 10, y + 2, t.headerText);
            String need = String.valueOf(m.needed());
            g.drawString(this.font, need, x + 280 - 64 - this.font.width(need), y + 2, t.text);
            String miss = String.valueOf(m.missing());
            g.drawString(this.font, miss, x + 280 - 10 - this.font.width(miss), y + 2, m.missing() == 0L ? -10682502 : -26052);
        }

        g.drawString(this.font, Lang.t("Missing counts what your client sees. Esc: back"), x + 8, this.top() + this.windowHeight() - 13, t.textDim);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int max = Math.max(0, this.materials.size() - this.rows());
        this.scroll = Math.max(0, Math.min(max, this.scroll - (int)Math.signum(vertical) * 2));
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}

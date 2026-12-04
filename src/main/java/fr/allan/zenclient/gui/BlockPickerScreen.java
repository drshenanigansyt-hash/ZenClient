package fr.allan.zenclient.gui;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public class BlockPickerScreen extends Screen {
    private static final int ROW_H = 13;
    private static final int WIDTH = 232;
    private final Screen parent;
    private final Setting.BlockList setting;
    private EditBox search;
    private final List<Identifier> matches = new ArrayList<>();
    private int scroll;

    public BlockPickerScreen(Screen parent, Setting.BlockList setting) {
        super(Component.literal(setting instanceof Setting.ItemList ? "Choose items" : "Choose blocks"));
        this.parent = parent;
        this.setting = setting;
        this.items = setting instanceof Setting.ItemList;
    }

    // An item list picks from every item instead of every block
    private final boolean items;

    private String hint() {
        return Lang.t(this.items ? "search an item: diamond, elytra..." : "search a block: diamond, spawner...");
    }

    private static ItemStack icon(Identifier id, boolean items) {
        try {
            return items ? new ItemStack(BuiltInRegistries.ITEM.getValue(id)) : new ItemStack(BuiltInRegistries.BLOCK.getValue(id).asItem());
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }

    private int left() {
        return (this.width - 232) / 2;
    }

    private int top() {
        return Math.max(8, (this.height - this.windowHeight()) / 2);
    }

    private int windowHeight() {
        return Math.min(230, this.height - 16);
    }

    private int listTop() {
        return this.top() + 44;
    }

    private int visibleRows() {
        return Math.max(1, (this.top() + this.windowHeight() - 20 - this.listTop()) / 13);
    }

    @Override
    protected void init() {
        this.search = new EditBox(this.font, this.left() + 10, this.top() + 26, 212, 12, Component.literal("Search"));
        this.search.setBordered(false);
        this.search.setHint(Component.literal(this.hint()));
        this.search.setResponder(text -> this.refresh());
        this.addRenderableWidget(this.search);
        this.setInitialFocus(this.search);
        this.refresh();
    }

    private void refresh() {
        String q = this.search.getValue().trim().toLowerCase().replace(' ', '_');
        this.matches.clear();

        for (Identifier id : this.items ? BuiltInRegistries.ITEM.keySet() : BuiltInRegistries.BLOCK.keySet()) {
            if (id.getPath().contains(q) && !id.getPath().equals("air")) {
                this.matches.add(id);
            }
        }

        this.matches.sort((a, b) -> {
            boolean sa = ((Set)this.setting.get()).contains(a.toString());
            boolean sb = ((Set)this.setting.get()).contains(b.toString());
            return sa != sb ? (sa ? -1 : 1) : a.getPath().compareTo(b.getPath());
        });
        this.scroll = 0;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        int x = this.left();
        Draw.window(g, this.font, t, x, this.top(), 232, this.windowHeight(), Lang.t(this.items ? "ITEM SEARCH" : "BLOCK SEARCH"));
        String selectedText = Lang.f("%d selected", ((Set)this.setting.get()).size());
        g.drawString(this.font, selectedText, x + 232 - this.font.width(selectedText) - 8, this.top() + 5, t.accent);
        g.fill(x + 6, this.top() + 22, x + 232 - 6, this.top() + 38, t.settingBg);
        g.fill(x + 6, this.top() + 37, x + 232 - 6, this.top() + 38, t.accent);
        if (this.search.getValue().isEmpty()) {
            g.drawString(this.font, this.hint(), x + 10, this.top() + 28, t.textDim);
        }

        int rows = this.visibleRows();
        int listTop = this.listTop();

        for (int i = 0; i < rows && i + this.scroll < this.matches.size(); i++) {
            Identifier id = this.matches.get(i + this.scroll);
            int y = listTop + i * 13;
            boolean selected = ((Set)this.setting.get()).contains(id.toString());
            boolean hover = mx >= x + 6 && mx < x + 232 - 6 && my >= y && my < y + 13;
            if (selected) {
                Draw.chamfer(g, x + 6, y, x + 232 - 6, y + 13 - 1, Draw.fade(t.accent, 0.18F), 2);
            } else if (hover) {
                g.fill(x + 6, y, x + 232 - 6, y + 13 - 1, t.hover);
            }

            Draw.led(g, x + 11, y + 4, selected, t);
            ItemStack stack = icon(id, this.items);
            if (!stack.isEmpty()) {
                // 16 px icon drawn at 0.75 to fit the 13 px row
                g.pose().pushMatrix();
                g.pose().translate(x + 20, y);
                g.pose().scale(0.75F, 0.75F);
                g.renderItem(stack, 0, 0);
                g.pose().popMatrix();
            }

            g.drawString(this.font, id.getPath(), x + 35, y + 3, selected ? t.headerText : t.text);
        }

        String info = Lang.f("%d shown   -   scroll for more   -   Esc: back", this.matches.size());
        g.drawString(this.font, info, x + 8, this.top() + this.windowHeight() - 13, t.textDim);
        super.render(g, mx, my, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }

        int x = this.left();
        int row = ((int)event.y() - this.listTop()) / 13;
        if (event.x() >= x + 6 && event.x() < x + 232 - 6 && event.y() >= this.listTop() && row < this.visibleRows() && row + this.scroll < this.matches.size()
            )
         {
            String id = this.matches.get(row + this.scroll).toString();
            if (!((Set)this.setting.get()).remove(id)) {
                ((Set)this.setting.get()).add(id);
            }

            Config.save();
            return true;
        } else {
            return false;
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        this.scroll = Math.max(0, Math.min(Math.max(0, this.matches.size() - this.visibleRows()), this.scroll - (int)Math.signum(vertical) * 3));
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}

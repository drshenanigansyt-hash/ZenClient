package fr.allan.zenclient.gui;

import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.util.Lang;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class SchematicPickerScreen extends Screen {
    private static final int ROW_H = 20;
    private static final int WIDTH = 300;
    private final Screen parent;
    private List<Path> files = List.of();
    private final List<Path> shown = new ArrayList<>();
    private EditBox search;
    private int scroll;

    public SchematicPickerScreen(Screen parent) {
        super(Component.literal("Schematics"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.files = Modules.schematicBuilder.listFiles();
        this.search = new EditBox(this.font, this.left() + 10, this.top() + 26, 280, 12, Component.literal("Search"));
        this.search.setBordered(false);
        this.search.setResponder(text -> this.refresh());
        this.addRenderableWidget(this.search);
        this.setInitialFocus(this.search);
        this.refresh();
    }

    private void refresh() {
        String[] words = this.search.getValue().trim().toLowerCase().split("\\s+");
        this.shown.clear();

        for (Path f : this.files) {
            String name = Modules.schematicBuilder.displayName(f).toLowerCase();
            boolean match = true;

            for (String word : words) {
                match &= name.contains(word);
            }

            if (match) {
                this.shown.add(f);
            }
        }

        this.scroll = 0;
    }

    public int shownCount() {
        return this.shown.size();
    }

    private int left() {
        return (this.width - 300) / 2;
    }

    private int windowHeight() {
        return Math.min(240, this.height - 16);
    }

    private int top() {
        return Math.max(8, (this.height - this.windowHeight()) / 2);
    }

    private int listTop() {
        return this.top() + 54;
    }

    private int rows() {
        return Math.max(1, (this.top() + this.windowHeight() - 18 - this.listTop()) / 20);
    }

    private static String size(Path file) {
        try {
            long bytes = Files.size(file);
            return bytes >= 1048576L ? String.format("%.1f MB", bytes / 1048576.0) : Math.max(1L, bytes / 1024L) + " KB";
        } catch (IOException var3) {
            return "?";
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        int x = this.left();
        Draw.window(g, this.font, t, x, this.top(), 300, this.windowHeight(), Lang.t("SCHEMATICS"));
        String count = Lang.f("%d files", this.shown.size());
        g.drawString(this.font, count, x + 300 - this.font.width(count) - 8, this.top() + 5, t.accent);
        g.fill(x + 6, this.top() + 22, x + 300 - 6, this.top() + 38, t.settingBg);
        g.fill(x + 6, this.top() + 37, x + 300 - 6, this.top() + 38, t.accent);
        if (this.search.getValue().isEmpty()) {
            g.drawString(this.font, Lang.t("search a schematic: name or folder..."), x + 10, this.top() + 28, t.textDim);
        }

        List<Path> roots = Modules.schematicBuilder.roots();
        g.drawString(this.font, this.font.plainSubstrByWidth(roots.getFirst().toString(), 284), x + 8, this.top() + 42, t.textDim);
        if (this.shown.isEmpty()) {
            g.drawString(
                this.font,
                Lang.t(this.files.isEmpty() ? "No .litematic file found in these folders." : "No schematic matches this search."),
                x + 10,
                this.listTop() + 6,
                t.textDim
            );
        }

        for (int i = 0; i < this.rows() && i + this.scroll < this.shown.size(); i++) {
            Path f = this.shown.get(i + this.scroll);
            int y = this.listTop() + i * 20;
            boolean hover = mx >= x + 6 && mx < x + 300 - 6 && my >= y && my < y + 20;
            if (hover) {
                g.fill(x + 6, y, x + 300 - 6, y + 20 - 1, t.hover);
            }

            g.fill(x + 8, y + 3, x + 10, y + 20 - 4, t.accent2);
            String path = Modules.schematicBuilder.displayName(f);
            String name = path.substring(path.lastIndexOf(47) + 1);
            String folder = path.contains("/") ? path.substring(0, path.lastIndexOf(47)) : "";
            g.drawString(this.font, this.font.plainSubstrByWidth(name, 210), x + 15, y + 3, t.headerText);
            g.drawString(this.font, this.font.plainSubstrByWidth(folder.isEmpty() ? "/" : folder, 210), x + 15, y + 11, t.textDim);
            String sz = size(f);
            g.drawString(this.font, sz, x + 300 - 10 - this.font.width(sz), y + 7, t.text);
        }

        g.drawString(this.font, Lang.t("Click a file to load it. Enter: first one. Esc: back"), x + 8, this.top() + this.windowHeight() - 13, t.textDim);
        super.render(g, mx, my, partialTick);
    }

    private void load(Path file) {
        Modules.schematicBuilder.loadPath(file);
        this.onClose();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int row = ((int)event.y() - this.listTop()) / 20;
        if (event.button() == 0
            && event.x() >= this.left() + 6
            && event.x() < this.left() + 300 - 6
            && event.y() >= this.listTop()
            && row < this.rows()
            && row + this.scroll < this.shown.size()) {
            this.load(this.shown.get(row + this.scroll));
            return true;
        } else {
            return super.mouseClicked(event, doubleClick);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if ((event.key() == 257 || event.key() == 335) && !this.shown.isEmpty()) {
            this.load(this.shown.getFirst());
            return true;
        } else {
            return super.keyPressed(event);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int max = Math.max(0, this.shown.size() - this.rows());
        this.scroll = Math.max(0, Math.min(max, this.scroll - (int)Math.signum(vertical)));
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}

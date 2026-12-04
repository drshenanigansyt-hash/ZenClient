package fr.allan.zenclient.gui;

import fr.allan.zenclient.fun.Achievements;
import fr.allan.zenclient.module.modules.PhotoMode;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class PhotoModeScreen extends Screen {
    private final PhotoMode module;
    private final List<PhotoModeScreen.Control> controls = new ArrayList<>();
    private final Random grain = new Random();
    private boolean savedHideGui;
    private boolean hidden;
    private int capture;
    private long flashAt;
    private boolean closing;

    public PhotoModeScreen(PhotoMode module) {
        super(Component.literal("Photo mode"));
        this.module = module;
    }

    @Override
    protected void init() {
        this.savedHideGui = this.minecraft.options.hideGui;
        this.minecraft.options.hideGui = true;
    }

    @Override
    public void removed() {
        this.closing = true;
        this.minecraft.options.hideGui = this.savedHideGui;
        if (this.module.isActive()) {
            this.module.setActive(false);
        }

        super.removed();
    }

    public boolean closing() {
        return this.closing;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partialTick) {
    }

    private void drawFilter(GuiGraphics g) {
        Theme t = ThemeManager.current();
        switch ((PhotoMode.Filter)this.module.filter.get()) {
            case WARM:
                g.fill(0, 0, this.width, this.height, 822053424);
                break;
            case COLD:
                g.fill(0, 0, this.width, this.height, 808094975);
                break;
            case NOIR:
                g.fill(0, 0, this.width, this.height, 1611665434);
                break;
            case VINTAGE:
                g.fill(0, 0, this.width, this.height, 1084258368);

                for (int i = 0; i < 400; i++) {
                    int x = this.grain.nextInt(Math.max(1, this.width));
                    int y = this.grain.nextInt(Math.max(1, this.height));
                    g.fill(x, y, x + 1, y + 1, this.grain.nextBoolean() ? 822083583 : 805306368);
                }
                break;
            case DREAM:
                Draw.gradientV(g, 0, 0, this.width, this.height, 905916055, 897342719);
                break;
            case NEON:
                Draw.gradientV(g, 0, 0, this.width, this.height, Draw.fade(t.accent | 0xFF000000, 0.2F), Draw.fade(t.accent2 | 0xFF000000, 0.2F));
        }

        boolean dark = this.module.filter.get() == PhotoMode.Filter.NOIR || this.module.filter.get() == PhotoMode.Filter.VINTAGE;
        if ((Boolean)this.module.vignette.get() || dark) {
            int edge = Math.min(this.width, this.height) / 3;
            int c = dark ? -1073741824 : -1879048192;
            Draw.gradientV(g, 0, 0, this.width, edge, c, 0);
            Draw.gradientV(g, 0, this.height - edge, this.width, this.height, 0, c);
            Draw.gradientH(g, 0, 0, edge, this.height, c, 0);
            Draw.gradientH(g, this.width - edge, 0, this.width, this.height, 0, c);
        }

        if ((Boolean)this.module.letterbox.get()) {
            int bar = this.height / 8;
            g.fill(0, 0, this.width, bar, -16777216);
            g.fill(0, this.height - bar, this.width, this.height, -16777216);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        this.drawFilter(g);
        if (this.capture == 1) {
            this.capture = 2;
        } else if (this.capture != 2) {
            if ((Boolean)this.module.grid.get()) {
                for (int i = 1; i <= 2; i++) {
                    g.fill(this.width * i / 3, 0, this.width * i / 3 + 1, this.height, 1627389951);
                    g.fill(0, this.height * i / 3, this.width, this.height * i / 3 + 1, 1627389951);
                }
            }

            long age = System.currentTimeMillis() - this.flashAt;
            if (this.flashAt != 0L && age < 400L) {
                g.fill(0, 0, this.width, this.height, Math.round((1.0F - (float)age / 400.0F) * 200.0F) << 24 | 16777215);
            }

            if (this.flashAt != 0L && age < 2500L) {
                String saved = Lang.t("Photo saved in the screenshots folder");
                g.drawCenteredString(this.font, saved, this.width / 2, 12, -10682502);
            }

            if (!this.hidden) {
                Theme t = ThemeManager.current();
                this.controls.clear();
                String[] var10000 = new String[]{Lang.f("Filter: %s", Lang.t(this.module.filter.get().toString())), "filter"};
                String[] var10001 = new String[2];
                String var10004 = Lang.t("Vignette");
                var10001[0] = var10004 + (this.module.vignette.get() ? " ✔" : "");
                var10001[1] = "vignette";
                String[] var10002 = new String[2];
                String var10005 = Lang.t("Cinema bars");
                var10002[0] = var10005 + (this.module.letterbox.get() ? " ✔" : "");
                var10002[1] = "letterbox";
                String[] var10003 = new String[2];
                String var10006 = Lang.t("Grid");
                var10003[0] = var10006 + (this.module.grid.get() ? " ✔" : "");
                var10003[1] = "grid";
                List<String[]> buttons = List.of(
                    var10000, var10001, var10002, var10003, new String[]{Lang.t("PHOTO"), "photo"}, new String[]{Lang.t("Exit"), "exit"}
                );
                int total = -4;

                for (String[] b : buttons) {
                    total += this.font.width(b[0]) + 16 + 4;
                }

                int x = (this.width - total) / 2;
                int y = this.height - 26;
                g.fill(x - 6, y - 4, x + total + 6, y + 20, -1072689128);

                for (String[] b : buttons) {
                    int w = this.font.width(b[0]) + 16;
                    boolean hover = mx >= x && mx < x + w && my >= y && my < y + 16;
                    boolean photo = b[1].equals("photo");
                    int fill = photo ? Draw.fade(t.accent2 | 0xFF000000, hover ? 0.9F : 0.6F) : (hover ? t.hover | 1073741824 : 1073741824);
                    Draw.bordered(g, x, y, x + w, y + 16, fill, photo ? t.accent2 | 0xFF000000 : t.border | 0xFF000000);
                    g.drawString(this.font, b[0], x + 8, y + 4, photo ? -1 : t.text);
                    this.controls.add(new PhotoModeScreen.Control(b[1], () -> this.act(b[1]), x, y, x + w, y + 16));
                    x += w + 4;
                }

                String help = Lang.t("Wheel: zoom   Right drag: look around   Space: photo   H: hide   Esc: leave");
                g.drawCenteredString(this.font, help, this.width / 2, this.height - 40, -1056964609);
            }
        }
    }

    private void act(String id) {
        switch (id) {
            case "filter":
                this.module.filter.cycle();
                break;
            case "vignette":
                this.module.vignette.set(!(Boolean)this.module.vignette.get());
                break;
            case "letterbox":
                this.module.letterbox.set(!(Boolean)this.module.letterbox.get());
                break;
            case "grid":
                this.module.grid.set(!(Boolean)this.module.grid.get());
                break;
            case "photo":
                this.capture = 1;
                break;
            case "exit":
                this.onClose();
        }
    }

    @Override
    public void tick() {
        if (this.capture == 2) {
            this.capture = 0;
            Screenshot.grab(
                this.minecraft.gameDirectory,
                this.minecraft.getMainRenderTarget(),
                message -> this.minecraft.execute(() -> this.minecraft.gui.getChat().addMessage(message))
            );
            this.flashAt = System.currentTimeMillis();
            Achievements.unlock(Achievements.PHOTOGRAPHER);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (PhotoModeScreen.Control c : this.controls) {
            if (c.contains(event.x(), event.y()) && event.button() == 0) {
                c.action().run();
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.minecraft.player != null) {
            this.minecraft.player.turn(dx * 4.0, dy * 4.0);
        }

        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical != 0.0) {
            this.module.zoom(vertical);
        }

        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 32) {
            this.capture = 1;
            return true;
        } else if (event.key() == 72) {
            this.hidden = !this.hidden;
            return true;
        } else {
            return super.keyPressed(event);
        }
    }

    private record Control(String label, Runnable action, int x1, int y1, int x2, int y2) {
        boolean contains(double mx, double my) {
            return mx >= this.x1 && mx < this.x2 && my >= this.y1 && my < this.y2;
        }
    }
}

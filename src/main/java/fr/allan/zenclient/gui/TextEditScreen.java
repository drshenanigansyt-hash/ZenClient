package fr.allan.zenclient.gui;

import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

public class TextEditScreen extends Screen {
    private static final int WIDTH = 280;
    private static final int HEIGHT = 74;
    private final Screen parent;
    private final Setting<?> setting;
    private EditBox box;

    public TextEditScreen(Screen parent, Setting.Text setting) {
        this(parent, (Setting<?>)setting);
    }

    public TextEditScreen(Screen parent, Setting.Number setting) {
        this(parent, (Setting<?>)setting);
    }

    private TextEditScreen(Screen parent, Setting<?> setting) {
        super(Component.literal(setting.name));
        this.parent = parent;
        this.setting = setting;
    }

    private int left() {
        return (this.width - 280) / 2;
    }

    private int top() {
        return (this.height - 74) / 2;
    }

    private static String plain(double value) {
        return value == Math.rint(value) && Math.abs(value) < 1.0E15 ? String.valueOf((long)value) : String.valueOf(value);
    }

    @Override
    protected void init() {
        this.box = new EditBox(this.font, this.left() + 10, this.top() + 30, 260, 12, Component.literal(this.setting.name));
        this.box.setBordered(false);
        this.box.setMaxLength(1024);
        EditBox var10000 = this.box;
        String var10001;
        if (this.setting instanceof Setting.Number n) {
            var10001 = plain((Double)n.get());
        } else {
            var10001 = ((Setting.Text)this.setting).get();
        }

        var10000.setValue(var10001);
        this.addRenderableWidget(this.box);
        this.setInitialFocus(this.box);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        int x = this.left();
        Draw.window(g, this.font, t, x, this.top(), 280, 74, Lang.t(this.setting.name).toUpperCase());
        g.drawString(this.font, this.font.plainSubstrByWidth(Lang.t(this.setting.description), 264), x + 8, this.top() + 20 - 1, t.textDim);
        g.fill(x + 6, this.top() + 27, x + 280 - 6, this.top() + 43, t.settingBg);
        g.fill(x + 6, this.top() + 42, x + 280 - 6, this.top() + 43, t.accent);
        String hint = Lang.t("Enter or Esc to save");
        if (this.setting instanceof Setting.Number n) {
            hint = hint + "   " + Lang.f("From %s to %s", plain(n.min), plain(n.max));
        }

        g.drawString(this.font, hint, x + 8, this.top() + 74 - 14, t.textDim);
        super.render(g, mx, my, partialTick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() != 257 && event.key() != 335) {
            return super.keyPressed(event);
        }

        this.onClose();
        return true;
    }

    @Override
    public void onClose() {
        if (this.setting instanceof Setting.Number n) {
            try {
                n.set(Double.parseDouble(this.box.getValue().trim().replace(',', '.')));
            } catch (NumberFormatException var4) {
            }
        } else {
            ((Setting.Text)this.setting).set(this.box.getValue());
        }

        Config.save();
        this.minecraft.setScreen(this.parent);
    }
}

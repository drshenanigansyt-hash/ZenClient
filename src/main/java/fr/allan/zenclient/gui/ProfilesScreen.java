package fr.allan.zenclient.gui;

import fr.allan.zenclient.config.Profiles;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class ProfilesScreen extends Screen {
    private static final int WIDTH = 280;
    private static final int ROW_H = 20;
    private final Screen parent;
    private final Setting.Text newName = new Setting.Text("Profile name", "Name of the new profile", "");
    private boolean waitingForName;
    private List<String> names = List.of();
    private String message = "";
    private long messageAt;
    private int scroll;

    public ProfilesScreen(Screen parent) {
        super(Component.literal("Profiles"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (this.waitingForName) {
            this.waitingForName = false;
            if (!((String)this.newName.get()).isBlank()) {
                Profiles.saveCurrent(((String)this.newName.get()).trim());
                this.say(Lang.f("Saved as %s", ((String)this.newName.get()).trim()));
            }
        }

        this.names = Profiles.names();
    }

    private void say(String text) {
        this.message = text;
        this.messageAt = System.currentTimeMillis();
    }

    private int windowHeight() {
        return Math.min(250, this.height - 16);
    }

    private int left() {
        return (this.width - 280) / 2;
    }

    private int top() {
        return (this.height - this.windowHeight()) / 2;
    }

    private int rows() {
        return Math.max(1, (this.windowHeight() - 76) / 20);
    }

    private String[] buttons() {
        return new String[]{Lang.t("SAVE CURRENT"), Lang.t("COPY CODE"), Lang.t("PASTE CODE")};
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        int x = this.left();
        int y = this.top();
        int h = this.windowHeight();
        Draw.window(g, this.font, t, x, y, 280, h, Lang.t("PROFILES"));
        int listTop = y + 24;

        for (int i = 0; i < this.rows() && i + this.scroll < this.names.size(); i++) {
            int ry = listTop + i * 20;
            boolean hover = mx >= x + 6 && mx < x + 280 - 6 && my >= ry && my < ry + 20;
            if (hover) {
                g.fill(x + 6, ry, x + 280 - 6, ry + 20 - 1, t.hover);
            }

            g.fill(x + 8, ry + 4, x + 10, ry + 20 - 5, t.accent2 | 0xFF000000);
            g.drawString(this.font, this.names.get(i + this.scroll), x + 16, ry + 6, t.headerText);
            if (hover) {
                String hint = Lang.t("click: switch   right click: delete");
                g.drawString(this.font, hint, x + 280 - 10 - this.font.width(hint), ry + 6, t.textDim);
            }
        }

        String[] labels = this.buttons();
        int bx = x + 8;
        int by = y + h - 44;

        for (String label : labels) {
            int bw = this.font.width(label) + 14;
            boolean hover = mx >= bx && mx < bx + bw && my >= by && my < by + 16;
            Draw.bordered(g, bx, by, bx + bw, by + 16, hover ? Draw.fade(t.accent, 0.35F) : t.header, hover ? t.accent : t.border);
            g.drawString(this.font, label, bx + 7, by + 4, hover ? t.headerText : t.text);
            bx += bw + 6;
        }

        if (!this.message.isEmpty() && System.currentTimeMillis() - this.messageAt < 4000L) {
            g.drawString(this.font, this.message, x + 10, y + h - 22, t.accent | 0xFF000000);
        } else {
            g.drawString(this.font, Lang.t("A share code holds every module and setting, not your keys"), x + 10, y + h - 22, t.textDim);
        }

        g.drawString(this.font, Lang.t("Esc: back"), x + 10, y + h - 11, t.textDim);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        int x = this.left();
        int listTop = this.top() + 24;
        int row = (int)((my - listTop) / 20.0);
        if (mx >= x + 6 && mx < x + 280 - 6 && my >= listTop && row < this.rows() && row + this.scroll < this.names.size()) {
            String name = this.names.get(row + this.scroll);
            if (event.button() == 1) {
                Profiles.delete(name);
                this.names = Profiles.names();
                this.say(Lang.f("Deleted %s", name));
            } else if (Profiles.load(name)) {
                this.say(Lang.f("Switched to %s", name));
            }

            return true;
        } else {
            String[] labels = this.buttons();
            int bx = x + 8;
            int by = this.top() + this.windowHeight() - 44;

            for (int i = 0; i < labels.length; i++) {
                int bw = this.font.width(labels[i]) + 14;
                if (mx >= bx && mx < bx + bw && my >= by && my < by + 16) {
                    switch (i) {
                        case 0:
                            this.newName.set("");
                            this.waitingForName = true;
                            this.minecraft.setScreen(new TextEditScreen(this, this.newName));
                            break;
                        case 1:
                            this.minecraft.keyboardHandler.setClipboard(Profiles.shareCode());
                            this.say(Lang.t("Share code copied"));
                            break;
                        default:
                            this.say(
                                Profiles.applyShareCode(this.minecraft.keyboardHandler.getClipboard())
                                    ? Lang.t("Setup taken from the share code")
                                    : Lang.t("The clipboard holds no share code")
                            );
                    }

                    return true;
                }

                bx += bw + 6;
            }

            return super.mouseClicked(event, doubleClick);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        this.scroll = Math.max(0, Math.min(Math.max(0, this.names.size() - this.rows()), this.scroll - (int)Math.signum(vertical)));
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}

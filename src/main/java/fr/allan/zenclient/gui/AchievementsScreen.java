package fr.allan.zenclient.gui;

import fr.allan.zenclient.fun.Achievements;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class AchievementsScreen extends Screen {
    private static final int CARD_W = 150;
    private static final int CARD_H = 30;
    private static final int GAP = 6;
    private final Screen parent;
    private int scroll;

    public AchievementsScreen(Screen parent) {
        super(Component.literal("Achievements"));
        this.parent = parent;
    }

    private int columns() {
        return Math.max(1, Math.min(3, (this.width - 40) / 156));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        int cols = this.columns();
        int winW = cols * 156 - 6 + 20;
        int winH = Math.min(this.height - 16, 300);
        int x = (this.width - winW) / 2;
        int y = (this.height - winH) / 2;
        Draw.window(g, this.font, t, x, y, winW, winH, Lang.f("ACHIEVEMENTS  %d / %d", Achievements.count(), Achievements.ALL.size()));
        int top = y + 26;
        int bottom = y + winH - 18;
        int rows = (Achievements.ALL.size() + cols - 1) / cols;
        int visibleRows = Math.max(1, (bottom - top) / 36);
        this.scroll = Math.max(0, Math.min(Math.max(0, rows - visibleRows), this.scroll));
        long now = System.currentTimeMillis();

        for (int i = 0; i < Achievements.ALL.size(); i++) {
            int row = i / cols - this.scroll;
            if (row >= 0 && row < visibleRows) {
                Achievements.Achievement a = Achievements.ALL.get(i);
                boolean done = Achievements.has(a);
                int cx = x + 10 + i % cols * 156;
                int cy = top + row * 36;
                int border = done
                    ? Draw.lerp(t.accent | 0xFF000000, t.accent2 | 0xFF000000, 0.5F + 0.5F * (float)Math.sin(now / 600.0 + i))
                    : t.border | 0xFF000000;
                Draw.bordered(g, cx, cy, cx + 150, cy + 30, done ? t.settingBg | 0xFF000000 : -15461856, border);
                String icon = String.valueOf(a.icon());
                int iconColor = done ? t.accent2 | 0xFF000000 : t.textDim | 0xFF000000;
                g.fill(cx + 4, cy + 4, cx + 26, cy + 30 - 4, done ? Draw.fade(t.accent | 0xFF000000, 0.25F) : 1073741824);
                g.drawString(this.font, icon, cx + 15 - this.font.width(icon) / 2, cy + 11, iconColor);
                g.drawString(this.font, Lang.t(a.title()), cx + 31, cy + 5, done ? t.headerText : t.textDim | 0xFF000000);
                String desc = Lang.t(a.description());

                while (this.font.width(desc) > 114 && desc.length() > 4) {
                    String var10000 = desc.substring(0, desc.length() - 4);
                    desc = var10000 + "...";
                }

                g.drawString(this.font, desc, cx + 31, cy + 17, done ? t.text : -9804160);
            }
        }

        g.drawString(this.font, Lang.t("Click or Esc to close"), x + 10, y + winH - 13, t.textDim | 0xFF000000);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        this.scroll = this.scroll - (int)Math.signum(vertical);
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        this.onClose();
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}

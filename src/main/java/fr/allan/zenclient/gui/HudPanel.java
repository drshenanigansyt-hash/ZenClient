package fr.allan.zenclient.gui;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** The small titled panel the HUD modules share: a title, then label / value rows. Movable with HudLayout under {@code id}. */
public final class HudPanel {
    private HudPanel() {
    }

    /** Draws it at (x, y), its default place; returns its height. */
    public static int draw(GuiGraphics g, String id, int x, int y, String title, List<String[]> rows, int valueColor) {
        Theme t = ThemeManager.current();
        Font font = Minecraft.getInstance().font;
        int w = Math.max(80, font.width(title) + 10);
        for (String[] r : rows) {
            w = Math.max(w, font.width(r[0]) + font.width(r[1]) + 16);
        }
        int h = 14 + rows.size() * 10 + 2;
        HudLayout.push(g, id, x, y, w, h);
        g.fill(x, y, x + w, y + h, 0xA0101018);
        g.fill(x, y, x + 1, y + h, t.accent);
        g.drawString(font, title, x + 5, y + 3, t.accent2, false);
        int row = 0;
        for (String[] r : rows) {
            int ry = y + 14 + row++ * 10;
            g.drawString(font, r[0], x + 5, ry, t.headerText, false);
            g.drawString(font, r[1], x + w - 5 - font.width(r[1]), ry, valueColor, false);
        }
        HudLayout.pop(g);
        return h;
    }

    public static String time(long ms) {
        long s = ms / 1000L;
        return s >= 3600L ? String.format("%d:%02d:%02d", s / 3600L, s / 60L % 60L, s % 60L) : String.format("%d:%02d", s / 60L, s % 60L);
    }
}

package fr.allan.zenclient.gui;

import fr.allan.zenclient.fun.SessionStats;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class SessionRecapScreen extends Screen {
    private static final int WIDTH = 260;
    private final Screen parent;
    private final SessionStats.Recap recap;
    private final long opened = System.currentTimeMillis();

    public SessionRecapScreen(Screen parent, SessionStats.Recap recap) {
        super(Component.literal("Session recap"));
        this.parent = parent;
        this.recap = recap;
    }

    private static String time(long seconds) {
        return seconds >= 3600L
            ? String.format("%dh %02dmin", seconds / 3600L, seconds / 60L % 60L)
            : String.format("%dmin %02ds", seconds / 60L, seconds % 60L);
    }

    private static String distance(double blocks) {
        return blocks >= 1000.0 ? String.format("%.2f km", blocks / 1000.0) : Math.round(blocks) + " m";
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        long age = System.currentTimeMillis() - this.opened;
        List<String[]> rows = new ArrayList<>();
        float[] p = new float[9];

        for (int i = 0; i < p.length; i++) {
            float f = Math.max(0.0F, Math.min(1.0F, (float)(age - i * 120) / 700.0F));
            p[i] = 1.0F - (1.0F - f) * (1.0F - f) * (1.0F - f);
        }

        rows.add(new String[]{Lang.t("Time played"), time(Math.round((float)this.recap.seconds() * p[0]))});
        rows.add(new String[]{Lang.t("Distance travelled"), distance(this.recap.distance() * p[1])});
        rows.add(new String[]{Lang.t("Blocks broken"), String.valueOf(Math.round(this.recap.broken() * p[2]))});
        rows.add(new String[]{Lang.t("Blocks placed"), String.valueOf(Math.round(this.recap.placed() * p[3]))});
        rows.add(new String[]{Lang.t("Creatures defeated"), String.valueOf(Math.round(this.recap.kills() * p[4]))});
        rows.add(new String[]{Lang.t("Deaths"), String.valueOf(Math.round(this.recap.deaths() * p[5]))});
        String[] var10001 = new String[]{Lang.t("Damage taken"), null};
        Object[] var10005 = new Object[]{this.recap.damage() * p[6] / 2.0F};
        var10001[1] = String.format("%.0f", var10005) + " ❤";
        rows.add(var10001);
        rows.add(new String[]{Lang.t("Top speed"), String.format("%.1f b/s", this.recap.topSpeed() * p[7])});
        var10001 = new String[]{Lang.t("Highest / lowest"), null};
        int var10004 = Math.round(this.recap.highest() * p[8]);
        var10001[1] = var10004 + " / " + Math.round(this.recap.lowest() * p[8]);
        rows.add(var10001);
        int h = 44 + rows.size() * 14 + 20;
        int x = (this.width - 260) / 2;
        int y = (this.height - h) / 2;
        Draw.glow(g, x, y, x + 260, y + h, t.accent, 4, 0.5F);
        Draw.window(g, this.font, t, x, y, 260, h, Lang.t("SESSION RECAP"));
        String where = this.recap.server().isEmpty() ? Lang.t("Singleplayer") : this.recap.server();
        g.drawCenteredString(this.font, where, x + 130, y + 24, t.accent2 | 0xFF000000);

        for (int i = 0; i < rows.size(); i++) {
            int ry = y + 40 + i * 14;
            float shown = p[i];
            if (i % 2 == 0) {
                g.fill(x + 8, ry - 2, x + 260 - 8, ry + 11, 553648127);
            }

            g.drawString(this.font, rows.get(i)[0], x + 14, ry, Draw.fade(t.text | 0xFF000000, 0.4F + 0.6F * shown));
            String value = rows.get(i)[1];
            g.drawString(this.font, value, x + 260 - 14 - this.font.width(value), ry, Draw.fade(t.headerText | 0xFF000000, 0.3F + 0.7F * shown));
        }

        g.drawString(this.font, Lang.t("Click or Esc to close"), x + 10, y + h - 13, t.textDim | 0xFF000000);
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

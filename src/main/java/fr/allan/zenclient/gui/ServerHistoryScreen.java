package fr.allan.zenclient.gui;

import fr.allan.zenclient.fun.ServerHistory;
import fr.allan.zenclient.util.Lang;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

public class ServerHistoryScreen extends Screen {
    private static final int WIDTH = 320;
    private static final int ROW = 26;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());
    private final Screen parent;
    private int scroll;

    public ServerHistoryScreen(Screen parent) {
        super(Component.literal("Server history"));
        this.parent = parent;
    }

    private int top() {
        return (this.height - this.windowHeight()) / 2;
    }

    private int windowHeight() {
        return Math.min(this.height - 16, 280);
    }

    private int visibleRows() {
        return Math.max(1, (this.windowHeight() - 44) / 26);
    }

    private static String time(long seconds) {
        return seconds >= 3600L ? String.format("%dh %02dmin", seconds / 3600L, seconds / 60L % 60L) : String.format("%dmin", seconds / 60L);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        Theme t = ThemeManager.current();
        g.fill(0, 0, this.width, this.height, t.dim);
        int x = (this.width - 320) / 2;
        int y = this.top();
        int h = this.windowHeight();
        Draw.window(g, this.font, t, x, y, 320, h, Lang.t("SERVER HISTORY"));
        List<ServerHistory.Entry> all = ServerHistory.all();
        if (all.isEmpty()) {
            g.drawCenteredString(this.font, Lang.t("No server joined yet"), x + 160, y + h / 2 - 4, t.textDim | 0xFF000000);
        }

        int rows = this.visibleRows();
        this.scroll = Math.max(0, Math.min(Math.max(0, all.size() - rows), this.scroll));

        for (int i = 0; i < rows && i + this.scroll < all.size(); i++) {
            ServerHistory.Entry e = all.get(i + this.scroll);
            int ry = y + 24 + i * 26;
            boolean hover = mx >= x + 8 && mx < x + 320 - 8 && my >= ry && my < ry + 26 - 2;
            Draw.bordered(
                g, x + 8, ry, x + 320 - 8, ry + 26 - 2, hover ? t.settingBg | 0xFF000000 : 1073741824, hover ? t.accent | 0xFF000000 : t.border | 0xFF000000
            );
            g.drawString(this.font, e.name.isBlank() ? e.ip : e.name, x + 14, ry + 3, t.headerText);
            g.drawString(this.font, e.ip, x + 14, ry + 13, t.textDim | 0xFF000000);
            String stats = Lang.f("%s  -  %d visits", time(e.seconds), e.joins);
            g.drawString(this.font, stats, x + 320 - 14 - this.font.width(stats), ry + 3, t.accent | 0xFF000000);
            String last = DATE.format(Instant.ofEpochMilli(e.lastSeen));
            g.drawString(this.font, last, x + 320 - 14 - this.font.width(last), ry + 13, t.textDim | 0xFF000000);
        }

        String help = this.minecraft.level == null ? "Click: join   Right click: forget   Esc: back" : "Leave the world to join a server   Right click: forget";
        g.drawString(this.font, Lang.t(help), x + 10, y + h - 13, t.textDim | 0xFF000000);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int x = (this.width - 320) / 2;
        int y = this.top();
        List<ServerHistory.Entry> all = ServerHistory.all();

        for (int i = 0; i < this.visibleRows() && i + this.scroll < all.size(); i++) {
            int ry = y + 24 + i * 26;
            if (event.x() >= x + 8 && event.x() < x + 320 - 8 && event.y() >= ry && event.y() < ry + 26 - 2) {
                ServerHistory.Entry e = all.get(i + this.scroll);
                if (event.button() == 1) {
                    ServerHistory.remove(e);
                } else if (this.minecraft.level == null) {
                    ConnectScreen.startConnecting(
                        this, this.minecraft, ServerAddress.parseString(e.ip), new ServerData(e.name, e.ip, Type.OTHER), false, (TransferState)null
                    );
                }

                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        this.scroll = this.scroll - (int)Math.signum(vertical);
        return true;
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}

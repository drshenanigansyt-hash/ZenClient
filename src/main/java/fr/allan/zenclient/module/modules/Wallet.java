package fr.allan.zenclient.module.modules;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.allan.zenclient.config.Config;
import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.FlipText;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.PriceBook;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Money HUD: the balance read from the server's sidebar (the line with Money / Balance / $), how much it changed this
 * session and per hour, progress to a daily goal (balance gained since the first one seen today, kept per server in
 * config/zenclient/wallet.json), and what the inventory is worth at AH prices (PriceBook).
 */
public class Wallet extends Module {
    private final Setting.Bool balance = this.add(new Setting.Bool("Balance", "Read your balance from the server's sidebar and show how it changes", true));
    private final Setting.Text balanceWord = this.add(new Setting.Text("Balance word", "Word on the sidebar line that has your money", "money"));
    private final Setting.Text goal = this.add(new Setting.Text("Daily goal", "Money to gain today, e.g. 5M (empty: no goal)", "1M"));
    private final Setting.Bool inventory = this.add(new Setting.Bool("Inventory worth", "What your inventory is worth at AH prices", true));
    private double sessionStart = Double.NaN;
    private long sessionTime;
    private double current = Double.NaN;
    private double dayStart = Double.NaN;
    private String dayKey = "";
    private double worth;
    private int unknown;
    private long ticks;

    public Wallet() {
        super("Wallet", "Your balance from the sidebar, money made this session and per hour, a daily goal, and what your inventory is worth at AH prices.", Category.HUD);
    }

    @Override
    public void onDisable() {
        this.sessionStart = Double.NaN;
        this.current = Double.NaN;
    }

    /** The money on the sidebar: the line with the Balance word (else any line with a $ amount). NaN when none. */
    private double readBalance() {
        Scoreboard sb = MC.level.getScoreboard();
        Objective objective = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) {
            return Double.NaN;
        }
        List<String> lines = new ArrayList<>();
        for (PlayerScoreEntry e : sb.listPlayerScores(objective)) {
            if (e.isHidden()) {
                continue;
            }
            PlayerTeam team = sb.getPlayersTeam(e.owner());
            String line = PlayerTeam.formatNameForTeam(team, e.ownerName()).getString();
            if (e.display() != null) {
                line += " " + e.display().getString();
            }
            lines.add(line);
        }
        double v = FlipText.priceOn(lines, this.balanceWord.get());
        return Double.isNaN(v) ? FlipText.firstMoney(lines) : v;
    }

    private static Path file() {
        return Config.directory().resolve("wallet.json");
    }

    /** The first balance seen today on this server, kept so the goal counts from the start of the day, not the session. */
    private void loadDay(String server, double now) {
        String key = server + "|" + LocalDate.now();
        if (key.equals(this.dayKey)) {
            return;
        }
        this.dayKey = key;
        JsonObject root;
        try {
            root = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            root = new JsonObject();
        }
        if (root.has(key)) {
            this.dayStart = root.get(key).getAsDouble();
        } else {
            this.dayStart = now;
            JsonObject keep = new JsonObject();
            keep.addProperty(key, now);
            try {
                Files.createDirectories(file().getParent());
                Files.writeString(file(), keep.toString());
            } catch (IOException ignored) {
            }
        }
    }

    @Override
    public void onTick() {
        if (MC.player == null || MC.level == null || ++this.ticks % 20L != 0L) {
            return;
        }
        if (this.balance.get()) {
            double b = this.readBalance();
            if (!Double.isNaN(b)) {
                this.current = b;
                if (Double.isNaN(this.sessionStart)) {
                    this.sessionStart = b;
                    this.sessionTime = System.currentTimeMillis();
                }
                String server = ServerProfiles.serverKey();
                this.loadDay(server == null ? "singleplayer" : server, b);
            }
        }
        if (this.inventory.get()) {
            int[] missing = {0};
            double total = 0.0;
            for (ItemStack stack : MC.player.getInventory().getNonEquipmentItems()) {
                total += PriceBook.value(stack, missing);
            }
            this.worth = total;
            this.unknown = missing[0];
        }
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.options.hideGui || MC.player == null) {
            return;
        }
        List<String[]> rows = new ArrayList<>();
        double goalValue = FlipText.money("$" + this.goal.get().trim());
        double gained = this.current - this.dayStart;
        if (this.balance.get() && !Double.isNaN(this.current)) {
            rows.add(new String[]{Lang.t("Balance"), FlipText.format(this.current)});
            double session = this.current - this.sessionStart;
            double hours = Math.max(1.0 / 60.0, (System.currentTimeMillis() - this.sessionTime) / 3_600_000.0);
            rows.add(new String[]{Lang.t("This session"), (session >= 0 ? "+" : "") + FlipText.format(session)});
            rows.add(new String[]{Lang.t("Per hour"), (session >= 0 ? "+" : "") + FlipText.format(session / hours)});
            if (!Double.isNaN(goalValue) && goalValue > 0 && !Double.isNaN(gained)) {
                rows.add(new String[]{Lang.t("Today"), FlipText.format(gained) + " / " + FlipText.format(goalValue)});
            }
        }
        if (this.inventory.get()) {
            rows.add(new String[]{Lang.t("Inventory"), FlipText.format(this.worth) + (this.unknown > 0 ? " +?" : "")});
        }
        if (rows.isEmpty()) {
            return;
        }
        Theme t = ThemeManager.current();
        Font font = MC.font;
        int w = 120;
        for (String[] r : rows) {
            w = Math.max(w, font.width(r[0]) + font.width(r[1]) + 16);
        }
        boolean bar = !Double.isNaN(goalValue) && goalValue > 0 && !Double.isNaN(gained) && this.balance.get();
        int h = 14 + rows.size() * 10 + (bar ? 5 : 0) + 2;
        int x = 6;
        int y = 120;
        HudLayout.push(g, "Wallet", x, y, w, h);
        g.fill(x, y, x + w, y + h, 0xA0101018);
        g.fill(x, y, x + 1, y + h, t.accent);
        g.drawString(font, Lang.t("Wallet"), x + 5, y + 3, t.accent2, false);
        int row = 0;
        for (String[] r : rows) {
            int ry = y + 14 + row++ * 10;
            g.drawString(font, r[0], x + 5, ry, t.headerText, false);
            g.drawString(font, r[1], x + w - 5 - font.width(r[1]), ry, r[1].startsWith("-") ? 0xFFE04848 : 0xFF5CE07A, false);
        }
        if (bar) {
            int by = y + 14 + rows.size() * 10 + 1;
            double p = Math.max(0.0, Math.min(1.0, gained / goalValue));
            g.fill(x + 5, by, x + w - 5, by + 3, 0x60FFFFFF);
            g.fill(x + 5, by, x + 5 + (int)((w - 10) * p), by + 3, p >= 1.0 ? 0xFF5CE07A : t.accent);
        }
        HudLayout.pop(g);
    }

    @Override
    public String info() {
        return Double.isNaN(this.current) ? "" : FlipText.format(this.current);
    }
}

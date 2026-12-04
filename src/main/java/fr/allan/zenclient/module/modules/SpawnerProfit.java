package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudLayout;
import fr.allan.zenclient.gui.Theme;
import fr.allan.zenclient.gui.ThemeManager;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.FlipText;
import fr.allan.zenclient.util.Lang;
import fr.allan.zenclient.util.PriceBook;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * What the spawners around you earn per hour: mob kills per hour per spawner (a setting, as servers differ) times the
 * stack size Spawner Finder reads, times each mob's average drops, at AH prices from PriceBook. A drop with no price
 * yet counts as 0 and is flagged with "?".
 */
public class SpawnerProfit extends Module {
    // average drops per kill (looting 0)
    private static final Map<String, Object[][]> DROPS = Map.ofEntries(
        Map.entry("skeleton", new Object[][]{{"bone", 1.0}, {"arrow", 1.0}}),
        Map.entry("stray", new Object[][]{{"bone", 1.0}, {"arrow", 1.0}}),
        Map.entry("wither_skeleton", new Object[][]{{"bone", 1.0}, {"coal", 0.33}}),
        Map.entry("zombie", new Object[][]{{"rotten_flesh", 1.0}}),
        Map.entry("husk", new Object[][]{{"rotten_flesh", 1.0}}),
        Map.entry("drowned", new Object[][]{{"rotten_flesh", 1.0}}),
        Map.entry("zombified_piglin", new Object[][]{{"rotten_flesh", 1.0}, {"gold_nugget", 0.5}}),
        Map.entry("creeper", new Object[][]{{"gunpowder", 1.0}}),
        Map.entry("spider", new Object[][]{{"string", 1.0}, {"spider_eye", 0.33}}),
        Map.entry("cave_spider", new Object[][]{{"string", 1.0}, {"spider_eye", 0.33}}),
        Map.entry("blaze", new Object[][]{{"blaze_rod", 0.5}}),
        Map.entry("enderman", new Object[][]{{"ender_pearl", 0.5}}),
        Map.entry("slime", new Object[][]{{"slime_ball", 1.0}}),
        Map.entry("magma_cube", new Object[][]{{"magma_cream", 0.25}}),
        Map.entry("witch", new Object[][]{{"redstone", 0.6}, {"glowstone_dust", 0.6}, {"sugar", 0.6}, {"gunpowder", 0.6}}),
        Map.entry("guardian", new Object[][]{{"prismarine_shard", 1.0}, {"cod", 0.4}}),
        Map.entry("iron_golem", new Object[][]{{"iron_ingot", 4.0}, {"poppy", 1.0}}),
        Map.entry("pig", new Object[][]{{"porkchop", 2.0}}),
        Map.entry("cow", new Object[][]{{"beef", 2.0}, {"leather", 1.0}}),
        Map.entry("chicken", new Object[][]{{"chicken", 1.0}, {"feather", 1.0}}),
        Map.entry("sheep", new Object[][]{{"mutton", 1.5}, {"white_wool", 1.0}}),
        Map.entry("rabbit", new Object[][]{{"rabbit", 0.5}, {"rabbit_hide", 0.5}}),
        Map.entry("squid", new Object[][]{{"ink_sac", 2.0}}),
        Map.entry("glow_squid", new Object[][]{{"glow_ink_sac", 2.0}})
    );
    private final Setting.Number perHour = this.add(
        new Setting.Number("Kills per hour", "Mobs one spawner gives per hour (vanilla is about 360; set your server's rate)", 360.0, 10.0, 5000.0).curved(2.0)
    );
    private final Setting.Number range = this.add(new Setting.Number("Range", "Count spawners this many blocks around you", 64.0, 8.0, 256.0));
    private final Setting.Choice<Notifications.Corner> corner = this.add(
        new Setting.Choice<>("Position", "Where the panel sits on the screen", Notifications.Corner.BOTTOM_LEFT)
    );
    private final List<String[]> rows = new ArrayList<>();
    private String header = "";
    private long ticks;

    public SpawnerProfit() {
        super("Spawner Profit", "What the spawners around you earn per hour at AH prices, per mob type and in total.", Category.HUD);
    }

    @Override
    public void onTick() {
        if (MC.player == null || ++this.ticks % 40L != 0L) return;
        double r = (Double)this.range.get();
        Map<String, int[]> byMob = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (SpawnerFinder.Spawner s : SpawnerFinder.scan()) {
            if (s.mobId().isEmpty() || s.pos().getCenter().distanceToSqr(MC.player.position()) > r * r) continue;
            int[] c = byMob.computeIfAbsent(s.mobId(), k -> new int[2]);
            c[0]++;
            c[1] += s.stack();
            names.put(s.mobId(), s.mob());
        }
        this.rows.clear();
        double total = 0;
        boolean anyUnknown = false;
        for (Map.Entry<String, int[]> e : byMob.entrySet()) {
            double kills = e.getValue()[1] * (Double)this.perHour.get();
            double money = 0;
            boolean unknown = false;
            Object[][] drops = DROPS.get(e.getKey());
            if (drops == null) {
                unknown = true;
            } else {
                for (Object[] d : drops) {
                    double p = PriceBook.price((String)d[0]);
                    if (Double.isNaN(p)) unknown = true;
                    else money += p * kills * (Double)d[1];
                }
            }
            total += money;
            anyUnknown |= unknown;
            this.rows.add(new String[]{
                names.get(e.getKey()) + " ×" + e.getValue()[1] + (e.getValue()[0] > 1 ? " (" + e.getValue()[0] + ")" : ""),
                FlipText.format(money) + Lang.t("/h") + (unknown ? " ?" : "")
            });
        }
        this.header = byMob.isEmpty() ? "" : Lang.f("Spawners: %s/h", FlipText.format(total) + (anyUnknown ? " ?" : ""));
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || this.header.isEmpty() || MC.options.hideGui || MC.player == null) return;
        Theme t = ThemeManager.current();
        Font font = MC.font;
        int w = 150;
        for (String[] r : this.rows) w = Math.max(w, font.width(r[0]) + font.width(r[1]) + 16);
        int h = 14 + this.rows.size() * 10 + 2;
        Notifications.Corner c = this.corner.get();
        boolean right = c == Notifications.Corner.TOP_RIGHT || c == Notifications.Corner.BOTTOM_RIGHT;
        boolean bottom = c == Notifications.Corner.BOTTOM_RIGHT || c == Notifications.Corner.BOTTOM_LEFT;
        int x = right ? g.guiWidth() - w - 6 : 6;
        int y = bottom ? g.guiHeight() - h - 48 : 52;
        HudLayout.push(g, "Spawner Profit", x, y, w, h);
        g.fill(x, y, x + w, y + h, -1609560040);
        g.fill(x, y, x + 1, y + h, t.accent);
        g.drawString(font, this.header, x + 5, y + 3, t.accent2, false);
        int row = 0;
        for (String[] r : this.rows) {
            int ry = y + 14 + row++ * 10;
            g.drawString(font, r[0], x + 5, ry, t.headerText, false);
            g.drawString(font, r[1], x + w - 5 - font.width(r[1]), ry, 0xFF5CE07A, false);
        }
        HudLayout.pop(g);
    }
}

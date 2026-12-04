package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.Items;

/** What your resources buy right now at the usual (Hypixel) shop prices: how many of each key item you can afford. */
public class ShopCalculator extends BwModule {
    // name, currency (0 iron, 1 gold, 2 emerald), price
    private static final Object[][] SHOP = {
        {"Wool x16", 0, 4}, {"End stone x12", 0, 24}, {"Wood x16", 1, 4}, {"Obsidian x4", 2, 4},
        {"Stone sword", 0, 10}, {"Iron sword", 1, 7}, {"Diamond sword", 2, 4},
        {"Chain armour", 0, 24}, {"Iron armour", 1, 12}, {"Diamond armour", 2, 6},
        {"Fireball", 0, 40}, {"TNT", 1, 8}, {"Golden apple", 1, 3}, {"Ender pearl", 2, 4}
    };

    public ShopCalculator() {
        super("Shop Calculator", "How many wool, swords, armour, fireballs, TNT and pearls your resources can buy right now.");
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (!Bedwars.showPanels() || MC.player == null) {
            return;
        }
        int[] have = {Bedwars.count(Items.IRON_INGOT), Bedwars.count(Items.GOLD_INGOT), Bedwars.count(Items.EMERALD)};
        List<String[]> rows = new ArrayList<>();
        for (Object[] item : SHOP) {
            int n = have[(Integer)item[1]] / (Integer)item[2];
            if (n > 0) {
                rows.add(new String[]{Lang.t((String)item[0]), "×" + n});
            }
        }
        if (rows.isEmpty()) {
            rows.add(new String[]{Lang.t("Nothing yet: go farm"), ""});
        }
        HudPanel.draw(g, "Shop Calculator", 110, 60, Lang.t("You can buy"), rows, 0xFF7CC8FF);
    }
}

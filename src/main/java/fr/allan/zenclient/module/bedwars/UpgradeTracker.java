package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;

/** Your team's upgrades and traps, collected from the "X purchased Y" chat lines, with who bought them. */
public class UpgradeTracker extends BwModule {
    private static final String[] KNOWN = {
        "Sharpened Swords", "Reinforced Armor", "Maniac Miner", "Iron Forge", "Golden Forge", "Emerald Forge", "Molten Forge", "Heal Pool",
        "Dragon Buff", "Cushioned Boots", "It's a trap!", "Counter-Offensive Trap", "Alarm Trap", "Miner Fatigue Trap"
    };
    private final Map<String, String> bought = new LinkedHashMap<>();

    public UpgradeTracker() {
        super("Upgrade Tracker", "Your team's upgrades and traps this game, and who bought them.");
    }

    @Override
    public void onGameStart() {
        this.bought.clear();
    }

    @Override
    public void onChat(String text) {
        int i = text.indexOf(" purchased ");
        if (i <= 0) {
            return;
        }
        String who = text.substring(0, i).trim();
        String what = text.substring(i + " purchased ".length()).trim();
        for (String k : KNOWN) {
            if (what.startsWith(k)) {
                this.bought.remove(what); // re-bought tier: move it to the end
                this.bought.put(what, who);
                return;
            }
        }
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (!Bedwars.showPanels()) {
            return;
        }
        List<String[]> rows = new ArrayList<>();
        this.bought.forEach((what, who) -> rows.add(new String[]{what, who}));
        if (rows.isEmpty()) {
            rows.add(new String[]{Lang.t("No upgrade yet"), ""});
        }
        HudPanel.draw(g, "Upgrade Tracker", 110, 160, Lang.t("Team upgrades"), rows, 0xFFC08BFF);
    }
}

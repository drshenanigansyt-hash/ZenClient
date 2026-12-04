package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** How long the game has run, and the next event on the sidebar (generator upgrades, beds breaking, sudden death). */
public class GameTimer extends BwModule {
    public GameTimer() {
        super("Game Timer", "Time since the game started and the next event from the sidebar (upgrades, bed gone, sudden death).");
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (!Bedwars.showPanels()) {
            return;
        }
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{Lang.t("Game time"), Bedwars.inGame ? HudPanel.time(System.currentTimeMillis() - Bedwars.gameStart) : "-"});
        for (String line : Bedwars.sidebar) {
            int i = line.indexOf(" in ");
            if (i > 0 && line.matches(".*\\d+:\\d\\d.*")) {
                rows.add(new String[]{line.substring(0, i).trim(), line.substring(i + 4).trim()});
                break;
            }
        }
        HudPanel.draw(g, "Game Timer", 110, 120, Lang.t("Game"), rows, 0xFFFFFFFF);
    }
}

package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** Every team at a glance from the sidebar: bed alive, bed gone with N players left, or eliminated. */
public class TeamStatus extends BwModule {
    public TeamStatus() {
        super("Team Status", "Every team's bed and players left, read from the sidebar, in one small panel.");
    }

    static String describe(String status) {
        if (status.isEmpty()) {
            return Lang.t("out");
        }
        if (status.contains("✓") || status.contains("✔")) {
            return Lang.t("bed alive");
        }
        String digits = status.replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) {
            return Lang.f("no bed · %s left", digits);
        }
        return Lang.t("out");
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (!Bedwars.showPanels()) {
            return;
        }
        List<String[]> rows = new ArrayList<>();
        int alive = 0;
        for (Bedwars.Team t : Bedwars.teams()) {
            String d = describe(t.status());
            if (!d.equals(Lang.t("out"))) {
                alive++;
            }
            rows.add(new String[]{Lang.t(t.name()) + (t.you() ? " (" + Lang.t("you") + ")" : ""), d});
        }
        if (rows.isEmpty()) {
            rows.add(new String[]{Lang.t("No teams on the sidebar"), ""});
        }
        HudPanel.draw(g, "Team Status", 6, 360, Lang.f("Teams · %d in", alive), rows, 0xFFB8F5C8);
    }
}

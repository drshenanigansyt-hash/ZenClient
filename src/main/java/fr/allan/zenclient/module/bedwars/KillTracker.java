package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.util.Lang;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Kills, final kills, deaths and beds broken this game, counted from the chat. Kill lines name the victim first and the
 * killer last ("Steve was knocked into the void by Alex. FINAL KILL!"), which is how yours are told apart.
 */
public class KillTracker extends BwModule {
    private int kills;
    private int finals;
    private int deaths;
    private int beds;

    public KillTracker() {
        super("Kill Tracker", "Your kills, final kills, deaths and beds broken this game, from the chat.");
    }

    @Override
    public void onGameStart() {
        this.kills = 0;
        this.finals = 0;
        this.deaths = 0;
        this.beds = 0;
    }

    @Override
    public void onChat(String text) {
        if (MC.player == null) {
            return;
        }
        String me = MC.player.getName().getString();
        String t = text.trim();
        if (t.contains("BED DESTRUCTION")) {
            if (t.contains(me)) {
                this.beds++;
            }
            return;
        }
        boolean finalKill = t.contains("FINAL KILL");
        boolean killLine = t.contains(" by ") || t.contains(" was ") || finalKill;
        if (!killLine || t.contains(":")) {
            return; // ignore players talking
        }
        if (t.startsWith(me + " ")) {
            this.deaths++;
        } else if (t.contains(me) && t.indexOf(me) > 0) {
            if (finalKill) {
                this.finals++;
            } else {
                this.kills++;
            }
        }
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (Bedwars.showPanels()) {
            String kd = this.deaths == 0 ? String.valueOf(this.kills + this.finals) : String.format("%.2f", (this.kills + this.finals) / (double)this.deaths);
            HudPanel.draw(g, "Kill Tracker", 6, 420, Lang.t("This game"), List.of(
                new String[]{Lang.t("Kills"), String.valueOf(this.kills)},
                new String[]{Lang.t("Final kills"), String.valueOf(this.finals)},
                new String[]{Lang.t("Beds"), String.valueOf(this.beds)},
                new String[]{Lang.t("Deaths"), String.valueOf(this.deaths)},
                new String[]{"K/D", kd}
            ), 0xFFFF7AB8);
        }
    }
}

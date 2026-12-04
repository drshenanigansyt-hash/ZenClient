package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** Seconds until the nearest diamond and emerald generators drop, and when they upgrade (from the sidebar). */
public class GeneratorTimers extends BwModule {
    private List<String[]> rows = List.of();
    private long ticks;

    public GeneratorTimers() {
        super("Generator Timers", "Seconds until the nearest diamond and emerald drops, and when the generators upgrade.");
    }

    @Override
    public void onTick() {
        if (MC.player == null || ++this.ticks % 5L != 0L) {
            return;
        }
        List<String[]> out = new ArrayList<>();
        for (boolean diamond : new boolean[]{true, false}) {
            Bedwars.Generator best = null;
            for (Bedwars.Generator gen : Bedwars.generators) {
                if (gen.diamond() == diamond && gen.seconds() >= 0 && (best == null || gen.pos().distanceTo(MC.player.position()) < best.pos().distanceTo(MC.player.position()))) {
                    best = gen;
                }
            }
            if (best != null) {
                out.add(new String[]{Lang.t(diamond ? "Diamond" : "Emerald") + (best.tier().isEmpty() ? "" : " " + best.tier()), best.seconds() + "s"});
            }
        }
        for (String line : Bedwars.sidebar) {
            if ((line.contains("Diamond") || line.contains("Emerald")) && line.contains(" in ")) {
                int i = line.indexOf(" in ");
                out.add(new String[]{line.substring(0, i).trim(), line.substring(i + 4).trim()});
            }
        }
        if (out.isEmpty()) {
            out.add(new String[]{Lang.t("No generator in sight"), ""});
        }
        this.rows = out;
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (Bedwars.showPanels()) {
            HudPanel.draw(g, "Generator Timers", 6, 240, Lang.t("Generators"), this.rows, GeneratorEsp.DIAMOND);
        }
    }
}

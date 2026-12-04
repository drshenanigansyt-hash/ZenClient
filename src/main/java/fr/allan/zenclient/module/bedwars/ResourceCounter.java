package fr.allan.zenclient.module.bedwars;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.util.Lang;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.Items;

/** Your iron, gold, diamonds and emeralds, always on screen. */
public class ResourceCounter extends BwModule {
    public ResourceCounter() {
        super("Resource Counter", "Your iron, gold, diamonds and emeralds on screen, so you never open your inventory to count.");
    }

    @Override
    public void renderHud(GuiGraphics g) {
        if (!Bedwars.showPanels() || MC.player == null) {
            return;
        }
        HudPanel.draw(g, "Resource Counter", 6, 60, Lang.t("Resources"), List.of(
            new String[]{Lang.t("Iron"), String.valueOf(Bedwars.count(Items.IRON_INGOT))},
            new String[]{Lang.t("Gold"), String.valueOf(Bedwars.count(Items.GOLD_INGOT))},
            new String[]{Lang.t("Diamonds"), String.valueOf(Bedwars.count(Items.DIAMOND))},
            new String[]{Lang.t("Emeralds"), String.valueOf(Bedwars.count(Items.EMERALD))}
        ), 0xFFFFD34D);
    }
}

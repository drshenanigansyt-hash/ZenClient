package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.gui.HudPanel;
import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;

/**
 * Building pace: blocks you placed, per minute over the last minute, and a build timer that runs while you place
 * (it pauses after the idle time without a block).
 */
public class BuildStats extends Module {
    private final Setting.Number idle = this.add(new Setting.Number("Pause after", "Seconds without placing after which the timer pauses", 30.0, 5.0, 300.0));
    private final Setting.Action reset = this.add(new Setting.Action("Reset", "Start counting from zero", this::resetAll));
    private final ArrayDeque<Long> recent = new ArrayDeque<>();
    private int placed;
    private long building;
    private long last;

    public BuildStats() {
        super("Build Stats", "Blocks placed, blocks per minute and a build timer that only runs while you are placing.", Category.BUILD);
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (this.isActive() && world.isClientSide() && player == MC.player && player.getItemInHand(hand).getItem() instanceof BlockItem) {
                long now = System.currentTimeMillis();
                if (this.last > 0L && now - this.last < this.idle.get() * 1000.0) {
                    this.building += now - this.last;
                }
                this.last = now;
                this.placed++;
                this.recent.addLast(now);
            }
            return InteractionResult.PASS;
        });
    }

    private void resetAll() {
        this.placed = 0;
        this.building = 0L;
        this.last = 0L;
        this.recent.clear();
    }

    public void renderHud(GuiGraphics g, DeltaTracker tracker) {
        if (!this.isActive() || MC.player == null || MC.options.hideGui || this.placed == 0) {
            return;
        }
        long now = System.currentTimeMillis();
        while (!this.recent.isEmpty() && now - this.recent.peekFirst() > 60_000L) {
            this.recent.removeFirst();
        }
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{Lang.t("Placed"), String.valueOf(this.placed)});
        rows.add(new String[]{Lang.t("Per minute"), String.valueOf(this.recent.size())});
        rows.add(new String[]{Lang.t("Building for"), HudPanel.time(this.building)});
        HudPanel.draw(g, "Build Stats", 6, 360, Lang.t("Build"), rows, 0xFF5CE07A);
    }
}

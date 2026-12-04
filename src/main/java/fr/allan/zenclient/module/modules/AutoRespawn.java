package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.Component;

/** Respawns by itself after a short wait on the death screen, and writes where you died in chat (only to you). */
public class AutoRespawn extends Module {
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Seconds on the death screen before respawning", 1.0, 0.0, 10.0));
    private final Setting.Bool coords = this.add(new Setting.Bool("Death coordinates", "Write where you died in chat", true));
    private int ticks;
    private boolean told;

    public AutoRespawn() {
        super("Auto Respawn", "Respawns for you after a short wait when you die, and tells you where you died.", Category.UTILITY);
    }

    @Override
    public void onTick() {
        if (MC.player == null || !(MC.screen instanceof DeathScreen)) {
            this.ticks = 0;
            this.told = false;
            return;
        }
        if (!this.told && this.coords.get()) {
            this.told = true;
            MC.player.displayClientMessage(
                Component.literal(
                    "[Auto Respawn] "
                        + Lang.f("You died at %d %d %d (%s)", MC.player.getBlockX(), MC.player.getBlockY(), MC.player.getBlockZ(), MC.level.dimension().identifier().getPath())
                ),
                false
            );
        }
        if (++this.ticks >= this.delay.get() * 20.0) {
            MC.player.respawn();
            MC.setScreen(null);
            this.ticks = 0;
        }
    }
}

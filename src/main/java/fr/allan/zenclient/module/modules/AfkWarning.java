package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import fr.allan.zenclient.util.Lang;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Warns you (sound and chat) when you have not moved or looked around for a while, before a server's AFK kick, and
 * when you take damage while away. It never moves for you.
 */
public class AfkWarning extends Module {
    private final Setting.Number minutes = this.add(new Setting.Number("After", "Minutes without moving before the warning", 4.0, 1.0, 30.0));
    private final Setting.Bool hurt = this.add(new Setting.Bool("Hurt alarm", "Ring when something hurts you while you are away", true));
    private double x;
    private double z;
    private float yaw;
    private float pitch;
    private long still;
    private boolean warned;
    private float health = -1.0F;

    public AfkWarning() {
        super("AFK Warning", "Rings and writes in chat when you have been still for a while (before an AFK kick), and when you get hurt while away.", Category.UTILITY);
    }

    @Override
    public void onTick() {
        if (MC.player == null) {
            this.still = 0L;
            return;
        }
        boolean moved = Math.abs(MC.player.getX() - this.x) > 0.05 || Math.abs(MC.player.getZ() - this.z) > 0.05
            || Math.abs(MC.player.getYRot() - this.yaw) > 0.5F || Math.abs(MC.player.getXRot() - this.pitch) > 0.5F;
        this.x = MC.player.getX();
        this.z = MC.player.getZ();
        this.yaw = MC.player.getYRot();
        this.pitch = MC.player.getXRot();
        long now = System.currentTimeMillis();
        if (moved || this.still == 0L) {
            this.still = now;
            this.warned = false;
        }
        boolean away = now - this.still >= this.minutes.get() * 60_000.0;
        if (away && !this.warned) {
            this.warned = true;
            MC.player.displayClientMessage(Component.literal("[AFK] " + Lang.f("You have been still for %d minutes", this.minutes.get().intValue())), false);
            MC.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 1.0F);
        }
        float hp = MC.player.getHealth();
        if (this.hurt.get() && away && this.health >= 0.0F && hp < this.health) {
            MC.player.displayClientMessage(Component.literal("[AFK] " + Lang.t("You are being hurt while away!")), false);
            MC.player.playSound(SoundEvents.ANVIL_LAND, 1.0F, 1.5F);
        }
        this.health = hp;
    }
}

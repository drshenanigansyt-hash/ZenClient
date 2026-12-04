package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * S-tap: right after your hit, the back key is held for a few ticks. With forward still held you stop dead, so the
 * knockback opens a gap instead of you running back into their reach, and their counter-hit falls short while your
 * own swing recharges. Then the key is let go and you walk back in.
 */
public class STap extends Module {
    private final Setting.Number ticks = this.add(new Setting.Number("Ticks", "How long the back key is held after a hit", 3.0, 1.0, 10.0));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Ticks after the hit before tapping back", 0.0, 0.0, 5.0));
    private int startIn = -1;
    private int holding;

    public STap() {
        super("S-Tap", "Taps back for a moment after each of your hits, to keep your spacing while your swing recharges (Sword, SMP).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** Called by the attack hook for every hit you make. */
    public void onAttack(Entity target) {
        if (this.isActive() && target instanceof LivingEntity && MC.player != null && MC.player.onGround()) {
            this.startIn = this.delay.get().intValue();
        }
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null) {
            return;
        }
        if (this.holding > 0) {
            if (--this.holding == 0 || MC.screen != null) {
                this.holding = 0;
                CombatUtil.release(MC.options.keyDown);
            } else {
                MC.options.keyDown.setDown(true);
            }
            return;
        }
        if (this.startIn >= 0 && this.startIn-- == 0 && MC.screen == null) {
            this.holding = this.ticks.get().intValue();
            MC.options.keyDown.setDown(true);
        }
    }

    @Override
    public void onDisable() {
        if (this.holding > 0) {
            CombatUtil.release(MC.options.keyDown);
        }
        this.holding = 0;
        this.startIn = -1;
    }
}

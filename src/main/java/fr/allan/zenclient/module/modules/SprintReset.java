package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * W-tap / sprint reset: a sprinting hit gives extra knockback but ends your sprint, so the next hit is a weak one unless
 * you let go of forward and press it again. This starts the sprint again by itself right after each hit (after "Delay"
 * ticks, 1 = the classic W-tap), as long as you are still walking forwards, so every hit keeps its sprint knockback.
 */
public class SprintReset extends Module {
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Ticks without sprint after a hit (1 = a quick W-tap)", 1.0, 1.0, 6.0));
    private int resprintIn = -1;

    public SprintReset() {
        super("Sprint Reset", "W-taps for you: sprints again right after each hit, so every hit gets the sprint knockback.", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** Called by the attack hook for every hit you make. */
    public void onAttack(Entity target) {
        LocalPlayer p = MC.player;
        if (this.isActive() && p != null && target instanceof LivingEntity && p.isSprinting()) {
            this.resprintIn = this.delay.get().intValue();
        }
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (this.resprintIn < 0 || p == null) {
            return;
        }
        // the "let go of W" part: no sprint during the gap (a knockback hit already ended it)
        if (p.isSprinting()) {
            p.setSprinting(false);
        }
        if (--this.resprintIn > 0) {
            return;
        }
        // the "press W again" part
        this.resprintIn = -1;
        boolean food = p.getFoodData().getFoodLevel() > 6 || p.getAbilities().mayfly;
        if (p.input.hasForwardImpulse() && food && !p.isShiftKeyDown() && !p.isUsingItem() && !p.horizontalCollision) {
            p.setSprinting(true);
        }
    }
}

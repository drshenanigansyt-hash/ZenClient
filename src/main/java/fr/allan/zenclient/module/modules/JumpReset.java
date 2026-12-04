package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.player.LocalPlayer;

/**
 * Jump reset: jumping the moment a hit lands on you cancels a large part of its knockback (the jump's own motion
 * replaces the push), so you stay in range to hit back instead of being comboed away. This jumps on the first tick
 * of each hit you take from a fight (an enemy close by), while you are on the ground.
 */
public class JumpReset extends Module {
    private final Setting.Number chance = this.add(new Setting.Number("Chance", "How often it jumps on a hit, in %", 100.0, 10.0, 100.0));
    private final Setting.Number range = this.add(new Setting.Number("Enemy range", "Only when an enemy or hostile mob is this close, in blocks", 6.0, 2.0, 12.0));
    private int lastHurt;

    public JumpReset() {
        super("Jump Reset", "Jumps the instant you get hit, cancelling most of the knockback so you stay in the fight (Sword, SMP).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null) {
            return;
        }
        int hurt = p.hurtTime;
        boolean newHit = hurt > this.lastHurt; // hurtTime jumps back to its max on each new hit
        this.lastHurt = hurt;
        if (!newHit || !p.onGround() || p.isInWater() || p.isShiftKeyDown() || p.onClimbable() || MC.screen != null) {
            return;
        }
        if (!CombatUtil.threatNear(this.range.get())) {
            return; // fall damage, cactus...: nothing to reset against
        }
        if (ThreadLocalRandom.current().nextDouble(100.0) < this.chance.get()) {
            p.jumpFromGround();
        }
    }
}

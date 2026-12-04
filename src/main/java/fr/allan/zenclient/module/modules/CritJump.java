package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Crit timing: a hit while you are falling is a critical (x1.5 damage). When an enemy is under your crosshair in reach
 * and your swing is almost charged, this jumps, so your hit lands on the way down. Pair it with Trigger Bot's "Crits
 * only" (it then waits for the fall) or time your own click on the way down.
 */
public class CritJump extends Module {
    private final Setting.Number charge = this.add(new Setting.Number("Charge", "Jump once the swing is this charged, in % (the fall takes ~6 ticks)", 75.0, 30.0, 100.0));
    private final Setting.Number reach = this.add(new Setting.Number("Reach", "Only with the enemy this close, in blocks", 3.2, 2.0, 4.0));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also for hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));

    public CritJump() {
        super("Crit Jump", "Jumps when an enemy is in reach and your swing is almost charged, so you hit on the way down for a critical.", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** Situations where a jump cannot make a crit: water, ladders, cobwebs, riding, blindness, levitation, flying. */
    public static boolean critBlocked(LocalPlayer p) {
        return p.isInWater() || p.isInLava() || p.onClimbable() || p.isPassenger() || p.hasEffect(MobEffects.BLINDNESS)
            || p.hasEffect(MobEffects.LEVITATION) || p.getAbilities().flying || p.isFallFlying()
            || MC.level.getBlockState(p.blockPosition()).is(net.minecraft.world.level.block.Blocks.COBWEB);
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.screen != null || !p.onGround() || p.isShiftKeyDown() || critBlocked(p)) {
            return;
        }
        if (!(MC.hitResult instanceof EntityHitResult hit)) {
            return;
        }
        Entity e = hit.getEntity();
        boolean target = e instanceof Player pl ? CombatUtil.enemy(pl) : (Boolean)this.mobs.get() && CombatUtil.hostile(e);
        if (target && p.distanceTo(e) <= this.reach.get() && p.getAttackStrengthScale(0.0F) * 100.0F >= this.charge.get()) {
            p.jumpFromGround();
        }
    }
}

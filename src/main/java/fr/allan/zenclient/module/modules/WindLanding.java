package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;

/**
 * Wind charge landing (Mace kits): a wind burst resets fall damage, so on a big fall with nobody to slam under you, a
 * wind charge goes at the ground just before you land and you walk away. When an enemy is close below, it stays out of
 * the way: the mace hit is the landing (Auto Mace).
 */
public class WindLanding extends Module {
    private final Setting.Number minFall = this.add(new Setting.Number("Min fall", "Only for falls at least this high, in blocks", 8.0, 4.0, 60.0));
    private final Setting.Number slamRange = this.add(new Setting.Number("Slam range", "Leave the landing to your mace when an enemy is this close, in blocks (0 = never)", 4.0, 0.0, 8.0));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));
    private int cooldown;

    public WindLanding() {
        super("Wind Landing", "Throws a wind charge at the ground just before you land a big fall: the burst cancels the fall damage (Mace kits).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (this.cooldown > 0) {
            this.cooldown--;
        }
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || this.cooldown > 0 || p.onGround() || p.isInWater()
            || p.isFallFlying() || p.getAbilities().flying || p.hasEffect(MobEffects.SLOW_FALLING) || CombatUtil.looking()) {
            return;
        }
        double speed = -p.getDeltaMovement().y;
        if (p.fallDistance < this.minFall.get() || speed < 0.3) {
            return;
        }
        if (this.slamRange.get() > 0.0 && CombatUtil.nearestTarget(this.slamRange.get(), true) != null) {
            return; // someone to slam: Auto Mace's hit is the landing
        }
        int wind = CombatUtil.hotbarOrRefill(s -> s.is(Items.WIND_CHARGE));
        if (wind < 0 || p.getCooldowns().isOnCooldown(p.getInventory().getItem(wind))) {
            return;
        }
        // the charge flies down ~1.5 blocks a tick and we fall `speed` a tick: throw so the burst comes just before we land
        double height = CombatUtil.heightAboveGround(10.0);
        if (height <= Math.max(2.0, speed * 1.6) && height > 0.2) {
            CombatUtil.useDown(wind, (Boolean)this.switchBack.get());
            this.cooldown = 10;
        }
    }
}

package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.module.Modules;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Arrow block (UHC): when an arrow is flying at you (its path passes through you within the next few ticks), raises the
 * shield in your offhand by holding use, and lowers it once nothing is coming. It never holds the shield while you are
 * drawing a bow or eating, and stays out of the way when your main hand holds something usable.
 */
public class AutoShield extends Module {
    private final Setting.Number warn = this.add(new Setting.Number("Warning time", "Raise the shield this many ticks before the arrow arrives", 8.0, 2.0, 20.0));
    private final Setting.Number hold = this.add(new Setting.Number("Hold", "Keep it up this many ticks after the last arrow", 4.0, 1.0, 20.0));
    private int up = -1;

    public AutoShield() {
        super("Auto Shield", "Raises the shield in your offhand when an arrow is flying at you, then lowers it (UHC).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    /** True when some arrow will pass through you within the warning time. */
    private boolean incoming(LocalPlayer p) {
        AABB me = p.getBoundingBox().inflate(0.4);
        int ticks = this.warn.get().intValue();
        for (AbstractArrow a : MC.level.getEntitiesOfClass(AbstractArrow.class, p.getBoundingBox().inflate(48.0))) {
            if (a.getOwner() == p) {
                continue;
            }
            Vec3 v = a.getDeltaMovement();
            if (v.lengthSqr() < 0.04) {
                continue; // stuck in a wall or the ground
            }
            Vec3 from = a.position();
            Vec3 to = from.add(v.scale(ticks));
            if (me.clip(from, to).isPresent() || me.contains(from)) {
                return true;
            }
        }
        return false;
    }

    private void lower(LocalPlayer p) {
        if (this.up >= 0) {
            CombatUtil.release(MC.options.keyUse);
            if (p != null && p.isUsingItem() && p.getUseItem().is(Items.SHIELD) && MC.gameMode != null) {
                MC.gameMode.releaseUsingItem(p);
            }
        }
        this.up = -1;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.screen != null || !p.getOffhandItem().is(Items.SHIELD)) {
            this.lower(p);
            return;
        }
        boolean otherUse = p.isUsingItem() && !p.getUseItem().is(Items.SHIELD);
        if (otherUse || Modules.autoEat != null && Modules.autoEat.isEating()) {
            this.lower(p);
            return;
        }
        if (this.incoming(p)) {
            this.up = this.hold.get().intValue();
        } else if (this.up >= 0 && --this.up < 0) {
            this.up = 0;
            this.lower(p);
            return;
        }
        if (this.up >= 0) {
            MC.options.keyUse.setDown(true); // the main hand holds a sword (no use): the offhand shield goes up
        }
    }

    @Override
    public void onDisable() {
        this.lower(MC.player);
    }
}

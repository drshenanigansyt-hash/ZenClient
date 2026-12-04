package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Lava drain (UHC tech): pour your lava on the enemy's feet and pick it straight back up a tick or two later. Touching
 * lava sets them on fire for seconds (and burns through their regen-less health), but no lava stays: nothing to block
 * your path, nothing for them to use against you, and your bucket is full again. The head stays on the spot for the
 * pour and the scoop, then comes back.
 */
public class LavaDrain extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Reach to the enemy's feet, in blocks", 4.0, 3.0, 4.5));
    private final Setting.Number drainAfter = this.add(new Setting.Number("Drain after", "Ticks between the pour and the pick-up (1-2: they catch fire, no lava stays)", 2.0, 1.0, 10.0));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Seconds between two drains", 4.0, 1.0, 30.0));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private int step = -1;
    private int slot;
    private Vec3 spot;
    private float yaw;
    private float pitch;
    private int back;
    private long last;

    public LavaDrain() {
        super("Lava Drain", "Pours lava on the enemy's feet and picks it straight back up: they burn, no lava stays (UHC tech).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private void aim(LocalPlayer p) {
        float[] a = CombatUtil.anglesTo(this.spot);
        p.setYRot(a[0]);
        p.setXRot(a[1]);
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null) {
            return;
        }
        if (this.step >= 0) {
            this.step++;
            var inv = p.getInventory();
            if (this.step < this.drainAfter.get().intValue()) {
                this.aim(p); // keep looking at the lava
                CombatUtil.acted();
                return;
            }
            if (this.step == this.drainAfter.get().intValue()) {
                // the bucket in that slot is empty now: scoop the lava back
                this.aim(p);
                if (inv.getItem(this.slot).is(Items.BUCKET)) {
                    inv.setSelectedSlot(this.slot);
                    MC.gameMode.useItem(p, InteractionHand.MAIN_HAND);
                    p.swing(InteractionHand.MAIN_HAND);
                }
                CombatUtil.acted();
                return;
            }
            p.setYRot(this.yaw);
            p.setXRot(this.pitch);
            inv.setSelectedSlot(this.back);
            this.step = -1;
            return;
        }
        long now = System.currentTimeMillis();
        if (MC.screen != null || now - this.last < this.delay.get() * 1000.0 || CombatUtil.busy() || p.isInLava()) {
            return;
        }
        LivingEntity t = CombatUtil.nearestTarget(this.range.get() + 1.0, (Boolean)this.mobs.get());
        if (t == null || !t.onGround() || t.isInWater() || t.isInLava() || t.hasEffect(MobEffects.FIRE_RESISTANCE) || p.distanceTo(t) < 2.0F) {
            return;
        }
        BlockPos feet = t.blockPosition();
        if (!MC.level.getBlockState(feet).canBeReplaced() || MC.level.getBlockState(feet.below()).canBeReplaced()) {
            return;
        }
        Vec3 floorTop = new Vec3(feet.getX() + 0.5, feet.getY() + 0.01, feet.getZ() + 0.5);
        if (p.getEyePosition().distanceTo(floorTop) > this.range.get()) {
            return;
        }
        int lava = CombatUtil.hotbarOrRefill(s -> s.is(Items.LAVA_BUCKET));
        if (lava < 0) {
            return;
        }
        var inv = p.getInventory();
        this.yaw = p.getYRot();
        this.pitch = p.getXRot();
        this.back = inv.getSelectedSlot();
        this.slot = lava;
        this.spot = floorTop;
        this.aim(p);
        inv.setSelectedSlot(lava);
        MC.gameMode.useItem(p, InteractionHand.MAIN_HAND); // pour
        p.swing(InteractionHand.MAIN_HAND);
        CombatUtil.acted();
        this.step = 0;
        this.last = now;
    }
}

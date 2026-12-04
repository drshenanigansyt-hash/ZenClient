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
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;

/**
 * UHC lava bucket: pours your lava on the closest enemy's feet (they burn, and in UHC nothing heals that back for free),
 * then scoops it back up with the bucket a moment later so it is ready again and does not burn you. The head turns to
 * the spot for the pour and the scoop (buckets go where you look), then comes back. Never within 2 blocks of you, and
 * not on players with Fire Resistance.
 */
public class AutoLava extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Reach to the enemy's feet, in blocks", 4.0, 3.0, 4.5));
    private final Setting.Number pickUp = this.add(new Setting.Number("Pick up after", "Ticks before taking the lava back (0 = leave it)", 20.0, 0.0, 100.0));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Seconds between two pours", 6.0, 2.0, 30.0));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private BlockPos poured;
    private int age;
    private long last;
    private float restoreYaw = Float.NaN;
    private float restorePitch;
    private int back = -1;

    public AutoLava() {
        super("Auto Lava", "Pours your lava bucket on the closest enemy's feet, then scoops it back up (UHC).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private void use(LocalPlayer p, int slot, Vec3 at) {
        if (Float.isNaN(this.restoreYaw)) {
            this.restoreYaw = p.getYRot();
            this.restorePitch = p.getXRot();
            this.back = p.getInventory().getSelectedSlot();
        }
        float[] a = CombatUtil.anglesTo(at);
        p.setYRot(a[0]);
        p.setXRot(a[1]);
        p.getInventory().setSelectedSlot(slot);
        MC.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        p.swing(InteractionHand.MAIN_HAND);
        CombatUtil.acted();
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null) {
            return;
        }
        if (!Float.isNaN(this.restoreYaw)) {
            // a tick after a pour or a scoop: head and slot back
            p.setYRot(this.restoreYaw);
            p.setXRot(this.restorePitch);
            if (this.back >= 0) {
                p.getInventory().setSelectedSlot(this.back);
            }
            this.restoreYaw = Float.NaN;
            this.back = -1;
            return;
        }
        if (this.poured != null) {
            boolean source = MC.level.getFluidState(this.poured).isSourceOfType(Fluids.LAVA);
            if (!source || this.pickUp.get() <= 0.0) {
                this.poured = null;
            } else if (++this.age >= this.pickUp.get() && !CombatUtil.busy()) {
                int bucket = CombatUtil.hotbar(s -> s.is(Items.BUCKET));
                if (bucket >= 0 && p.getEyePosition().distanceTo(Vec3.atCenterOf(this.poured)) <= p.blockInteractionRange()) {
                    this.use(p, bucket, Vec3.atCenterOf(this.poured));
                }
                this.poured = null;
            }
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
        this.use(p, lava, floorTop);
        this.poured = feet;
        this.age = 0;
        this.last = now;
    }
}

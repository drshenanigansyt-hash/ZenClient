package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

/**
 * Water bucket clutch (UHC kit). A bucket reaches 4.5 blocks from your eyes, so water can only be placed once the ground
 * is within ~2.8 blocks of your feet; this measures the exact height every tick and places as soon as the ground is in
 * reach (never too late on a fast fall), then picks the water back up once you have landed in it. It goes first among
 * the kit modules, brings a water bucket into the hotbar as soon as a fall starts, and can put out fire.
 */
public class MlgWater extends Module {
    private static final double REACH_BELOW_FEET = 4.5 - 1.62 - 0.1;
    private final Setting.Number minFall = this.add(new Setting.Number("Min fall", "Only for falls at least this high, in blocks (3 already hurts)", 4.0, 3.0, 40.0));
    private final Setting.Bool pickUp = this.add(new Setting.Bool("Pick back up", "Take the water back into the bucket after landing", true));
    private final Setting.Bool fire = this.add(new Setting.Bool("Put out fire", "Also use the water when you burn (not with Fire Resistance)", false));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));
    private BlockPos placed;
    private int placedAge;
    private int cooldown;

    public MlgWater() {
        super("MLG Water", "Places your water bucket just before you hit the ground on a big fall, then picks it back up (UHC kit).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null || p.isCreative() || p.isSpectator()) {
            return;
        }
        if (this.cooldown > 0) {
            this.cooldown--;
        }
        // picking the water back up once we stand in it (or after 3 s, whatever happened)
        if (this.placed != null) {
            this.placedAge++;
            boolean landed = p.onGround() || p.isInWater();
            boolean source = MC.level.getFluidState(this.placed).isSourceOfType(Fluids.WATER);
            if (!source || this.placedAge > 60) {
                this.placed = null;
            } else if ((Boolean)this.pickUp.get() && landed && p.fallDistance < 0.1 && this.placedAge >= 2 && !CombatUtil.looking()) {
                int empty = CombatUtil.hotbar(s -> s.is(Items.BUCKET));
                if (empty >= 0) {
                    CombatUtil.useDown(empty, (Boolean)this.switchBack.get());
                }
                this.placed = null;
            }
            return;
        }
        if (this.cooldown > 0 || CombatUtil.looking() || p.isInWater() || p.getAbilities().flying || p.isFallFlying()
            || p.hasEffect(MobEffects.SLOW_FALLING)) {
            return;
        }
        boolean falling = !p.onGround() && p.getDeltaMovement().y < -0.3;
        boolean bigFall = falling && p.fallDistance >= this.minFall.get() - 1.0;
        boolean burning = (Boolean)this.fire.get() && p.isOnFire() && !p.hasEffect(MobEffects.FIRE_RESISTANCE) && p.onGround();
        if (!bigFall && !burning) {
            return;
        }
        // a long fall gives time to bring the bucket up from the inventory
        int water = CombatUtil.hotbarOrRefill(s -> s.is(Items.WATER_BUCKET));
        if (water < 0) {
            return;
        }
        double height = CombatUtil.heightAboveGround(8.0);
        if (burning || height <= REACH_BELOW_FEET && height > 0.05) {
            CombatUtil.useDown(water, (Boolean)this.switchBack.get());
            this.cooldown = 8;
            this.placed = burning ? p.blockPosition() : BlockPos.containing(p.getX(), p.getY() - height - 0.01, p.getZ()).above();
            this.placedAge = 0;
        }
    }
}

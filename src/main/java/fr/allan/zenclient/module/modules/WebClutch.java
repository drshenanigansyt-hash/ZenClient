package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Web clutch (UHC tech): landing in a cobweb cancels fall damage, like water. On a big fall it places a cobweb on the
 * ground right under you just before you land (once the ground is in reach). It leaves the job to MLG Water when that
 * is on and you have a water bucket, and works when you do not (or in the Nether, where water cannot be placed).
 */
public class WebClutch extends Module {
    private static final double REACH_BELOW_FEET = 4.5 - 1.62 - 0.1;
    private final Setting.Number minFall = this.add(new Setting.Number("Min fall", "Only for falls at least this high, in blocks (3 already hurts)", 5.0, 3.0, 60.0));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));
    private int cooldown;

    public WebClutch() {
        super("Web Clutch", "Places a cobweb under you just before you land a big fall: the web cancels the fall damage (UHC tech).", Category.COMBAT);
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
        if (p.fallDistance < this.minFall.get() - 1.0 || p.getDeltaMovement().y > -0.3) {
            return;
        }
        var mlg = fr.allan.zenclient.module.Modules.ALL.stream().filter(m -> m instanceof MlgWater).findFirst().orElse(null);
        boolean water = CombatUtil.hotbar(s -> s.is(Items.WATER_BUCKET)) >= 0 && MC.level.dimension() != net.minecraft.world.level.Level.NETHER;
        if (mlg != null && mlg.isActive() && water) {
            return; // MLG Water has it
        }
        int web = CombatUtil.hotbarOrRefill(s -> s.is(Items.COBWEB));
        if (web < 0) {
            return;
        }
        double height = CombatUtil.heightAboveGround(8.0);
        if (height > REACH_BELOW_FEET || height < 0.05) {
            return;
        }
        BlockPos ground = BlockPos.containing(p.getX(), p.getY() - height - 0.01, p.getZ());
        if (!MC.level.getBlockState(ground.above()).canBeReplaced()) {
            return;
        }
        Vec3 top = new Vec3(ground.getX() + 0.5, ground.getY() + 1.0, ground.getZ() + 0.5);
        var inv = p.getInventory();
        int prev = inv.getSelectedSlot();
        inv.setSelectedSlot(web);
        if (MC.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(top, Direction.UP, ground, false)).consumesAction()) {
            p.swing(InteractionHand.MAIN_HAND);
            CombatUtil.acted();
            this.cooldown = 10;
        }
        if ((Boolean)this.switchBack.get()) {
            inv.setSelectedSlot(prev);
        }
    }
}

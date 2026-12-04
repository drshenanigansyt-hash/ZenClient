package fr.allan.zenclient.module.modules;

import fr.allan.zenclient.module.Category;
import fr.allan.zenclient.module.CombatUtil;
import fr.allan.zenclient.module.Module;
import fr.allan.zenclient.setting.Setting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * UHC cobweb trap. A web on an enemy who is coming at you kills their sprint and their combo; a web where they stood a
 * tick ago is wasted. So this webs the block they are about to step into (their position plus their motion), only when
 * they are closing in (or standing still in reach), never on someone already stuck in one, and never on your own feet.
 */
public class AutoWeb extends Module {
    private final Setting.Number range = this.add(new Setting.Number("Range", "Reach to the enemy's feet, in blocks", 4.0, 2.0, 5.0));
    private final Setting.Number delay = this.add(new Setting.Number("Delay", "Ticks between two webs", 20.0, 2.0, 100.0));
    private final Setting.Bool approaching = this.add(new Setting.Bool("Only when they rush", "Only web enemies moving towards you (or standing in reach)", true));
    private final Setting.Bool mobs = this.add(new Setting.Bool("Mobs", "Also web hostile mobs (monsters, the Practice dummy); never animals, villagers or pets", false));
    private final Setting.Bool switchBack = this.add(new Setting.Bool("Switch back", "Go back to the slot you held", true));
    private int wait;

    public AutoWeb() {
        super("Auto Web", "Places a cobweb on the closest enemy's feet when they come in reach (UHC kit).", Category.COMBAT);
        this.restoreOnLoad = false;
    }

    private boolean webbable(BlockPos feet, LocalPlayer me) {
        BlockPos below = feet.below();
        return MC.level.getBlockState(feet).canBeReplaced() && !MC.level.getBlockState(below).canBeReplaced()
            && !feet.equals(me.blockPosition()) && !feet.equals(me.blockPosition().above());
    }

    @Override
    public void onTick() {
        LocalPlayer p = MC.player;
        if (p == null || MC.level == null || MC.gameMode == null || MC.screen != null) {
            return;
        }
        if (this.wait > 0) {
            this.wait--;
            return;
        }
        if (CombatUtil.busy()) {
            return;
        }
        net.minecraft.world.entity.LivingEntity target = CombatUtil.nearestTarget(this.range.get() + 2.0, (Boolean)this.mobs.get());
        if (target == null || MC.level.getBlockState(target.blockPosition()).is(Blocks.COBWEB)) {
            return;
        }
        Vec3 motion = target.getDeltaMovement().multiply(1.0, 0.0, 1.0);
        Vec3 toMe = p.position().subtract(target.position()).multiply(1.0, 0.0, 1.0);
        boolean rushing = motion.lengthSqr() > 0.0025 && toMe.lengthSqr() > 0.01 && motion.normalize().dot(toMe.normalize()) > 0.3;
        boolean still = motion.lengthSqr() <= 0.0025;
        if ((Boolean)this.approaching.get() && !rushing && !still) {
            return;
        }
        // where they will be next tick (a sprinting player covers ~0.3 blocks a tick)
        Vec3 next = target.position().add(motion.scale(2.0));
        BlockPos feet = BlockPos.containing(next.x, target.getY() + 0.1, next.z);
        if (!this.webbable(feet, p)) {
            feet = target.blockPosition();
            if (!this.webbable(feet, p)) {
                return;
            }
        }
        BlockPos below = feet.below();
        Vec3 hit = new Vec3(below.getX() + 0.5, below.getY() + 1.0, below.getZ() + 0.5);
        if (p.getEyePosition().distanceTo(hit) > this.range.get()) {
            return;
        }
        int web = CombatUtil.hotbarOrRefill(s -> s.is(Items.COBWEB));
        if (web < 0) {
            return;
        }
        var inv = p.getInventory();
        int prev = inv.getSelectedSlot();
        inv.setSelectedSlot(web);
        if (MC.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, below, false)).consumesAction()) {
            p.swing(InteractionHand.MAIN_HAND);
            this.wait = this.delay.get().intValue();
            CombatUtil.acted();
        }
        if ((Boolean)this.switchBack.get()) {
            inv.setSelectedSlot(prev);
        }
    }
}
